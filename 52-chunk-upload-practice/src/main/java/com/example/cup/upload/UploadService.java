package com.example.cup.upload;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.cup.common.BusinessException;
import com.example.cup.entity.FileRecord;
import com.example.cup.entity.UploadSession;
import com.example.cup.mapper.FileRecordMapper;
import com.example.cup.mapper.UploadSessionMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 分片上传协议服务：init / chunk / complete 三接口。
 *
 * <p>磁盘布局：</p>
 * <pre>
 * uploads/
 *   tmp/{uploadId}/{chunkIndex}.part   （进行中；complete 后整个目录删除）
 *   files/{fileHash}.{ext}             （正式文件；hash 命名天然秒传去重）
 * </pre>
 *
 * <p>原子性：合并先写到 tmp 同目录的 .merged，校验 hash 通过后再
 * ATOMIC_MOVE 到正式目录——断点中断的合并留下的是 .merged 半成品，
 * 重跑 complete 直接覆盖重写，不会污染正式文件。</p>
 */
@Slf4j
@Service
public class UploadService {

    private final Path tmpRoot;
    private final Path fileRoot;
    private final UploadSessionMapper sessionMapper;
    private final FileRecordMapper fileRecordMapper;

    public UploadService(UploadSessionMapper sessionMapper, FileRecordMapper fileRecordMapper) {
        this.sessionMapper = sessionMapper;
        this.fileRecordMapper = fileRecordMapper;
        this.tmpRoot = Paths.get("uploads", "tmp");
        this.fileRoot = Paths.get("uploads", "files");
    }

    // ==================== init：秒传判定 → 续传状态 ====================

    @Transactional(rollbackFor = Exception.class)
    public InitResult init(String fileName, long size, String fileHash, int chunkSize, String username) {
        // ① 秒传：同 hash 已有完成文件
        FileRecord existing = fileRecordMapper.selectOne(
                new LambdaQueryWrapper<FileRecord>()
                        .eq(FileRecord::getFileHash, fileHash)
                        .eq(FileRecord::getSize, size)   // 大小+hash 双判定，再降理论碰撞面
                        .last("LIMIT 1"));
        if (existing != null) {
            log.info("秒传命中：{}（hash={}）", fileName, fileHash.length() > 12 ? fileHash.substring(0, 12) : fileHash);
            return InitResult.instant(existing.getId());
        }

        // ② 复用或新建会话（同用户同文件 hash 续传）
        int totalChunks = (int) ((size + chunkSize - 1) / chunkSize);
        UploadSession session = sessionMapper.selectOne(new LambdaQueryWrapper<UploadSession>()
                .eq(UploadSession::getFileHash, fileHash)
                .eq(UploadSession::getUsername, username)
                .eq(UploadSession::getStatus, "PENDING")
                .last("LIMIT 1"));
        if (session == null) {
            session = new UploadSession();
            session.setFileName(fileName);
            session.setFileHash(fileHash);
            session.setSize(size);
            session.setChunkSize(chunkSize);
            session.setTotalChunks(totalChunks);
            session.setStatus("PENDING");
            session.setUsername(username);
            session.setCreateTime(LocalDateTime.now());
            sessionMapper.insert(session);
        }
        // ③ 已传分片索引：断点续传的驱动数据
        return InitResult.resume(session.getUploadId(), session.getTotalChunks(),
                uploadedChunkIndexes(session.getUploadId()));
    }

    // ==================== chunk：分片写入（幂等） ====================

    public void chunk(String uploadId, int chunkIndex, InputStream in) throws IOException {
        UploadSession session = mustSession(uploadId);
        if (chunkIndex < 0 || chunkIndex >= session.getTotalChunks()) {
            throw new BusinessException("分片索引越界：" + chunkIndex);
        }
        Path part = tmpDir(uploadId).resolve(chunkIndex + ".part");
        if (Files.exists(part)) {
            // 断点幂等：重复上传同一分片直接跳过（大小一致性由 complete 时总 hash 兜底）
            return;
        }
        try (java.io.OutputStream out = Files.newOutputStream(part,
                StandardOpenOption.CREATE_NEW)) {
            in.transferTo(out);
        }
    }

    // ==================== complete：合并 + 校验 + 原子落正式目录 ====================

    @Transactional(rollbackFor = Exception.class)
    public Long complete(String uploadId) throws IOException {
        UploadSession session = mustSession(uploadId);
        Set<Integer> uploaded = uploadedChunkIndexes(uploadId);
        if (uploaded.size() != session.getTotalChunks()) {
            throw new BusinessException("分片不齐：已传 " + uploaded.size()
                    + " / 需 " + session.getTotalChunks() + "，缺失索引 " + missing(uploaded, session.getTotalChunks()));
        }

        Path merged = tmpDir(uploadId).resolve("merged.tmp");
        try (FileChannel out = FileChannel.open(merged,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (int i = 0; i < session.getTotalChunks(); i++) {
                Path part = tmpDir(uploadId).resolve(i + ".part");
                try (FileChannel in = FileChannel.open(part, StandardOpenOption.READ)) {
                    out.transferFrom(in, out.size(), in.size());
                }
            }
        }

        // 整文件 hash 校验：与前端提交的 fileHash 比对，不一致拒绝
        String actualHash;
        try (InputStream in = Files.newInputStream(merged)) {
            actualHash = FileHasher.sha256(in);
        }
        if (!actualHash.equals(session.getFileHash())) {
            Files.deleteIfExists(merged);
            throw new BusinessException("文件校验失败：合并后 hash 与提交不一致（分片内容被篡改或传输损坏）");
        }

        // 原子落正式目录（hash 命名：同内容秒传同文件）
        String ext = session.getFileName().contains(".")
                ? session.getFileName().substring(session.getFileName().lastIndexOf('.')) : "";
        Path target = fileRoot.resolve(session.getFileHash() + ext);
        Files.createDirectories(fileRoot);
        Files.move(merged, target,
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);

        FileRecord record = new FileRecord();
        record.setFileName(session.getFileName());
        record.setFileHash(session.getFileHash());
        record.setSize(session.getSize());
        record.setPath(target.toString());
        record.setUsername(session.getUsername());
        record.setCreateTime(LocalDateTime.now());
        fileRecordMapper.insert(record);

        session.setStatus("DONE");
        sessionMapper.updateById(session);
        deleteQuietly(tmpDir(uploadId));
        log.info("上传完成：{} → {}（{} 字节）", session.getFileName(), target, session.getSize());
        return record.getId();
    }

    // ==================== 查询 ====================

    public List<FileRecord> listFiles() {
        return fileRecordMapper.selectList(
                new LambdaQueryWrapper<FileRecord>().orderByDesc(FileRecord::getId));
    }

    // ==================== 内部 ====================

    private UploadSession mustSession(String uploadId) {
        UploadSession session = sessionMapper.selectById(uploadId);
        if (session == null) {
            throw new BusinessException("上传会话不存在或已过期：" + uploadId);
        }
        return session;
    }

    /** 已传分片索引集合（扫描临时目录） */
    private Set<Integer> uploadedChunkIndexes(String uploadId) {
        Set<Integer> indexes = new TreeSet<>();
        Path dir = tmpDir(uploadId);
        if (!Files.isDirectory(dir)) {
            return indexes;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.part")) {
            for (Path p : stream) {
                String name = p.getFileName().toString();
                indexes.add(Integer.valueOf(name.substring(0, name.length() - 5)));
            }
        } catch (IOException e) {
            throw new BusinessException("读取临时目录失败：" + e.getMessage());
        }
        return indexes;
    }

    private List<Integer> missing(Set<Integer> uploaded, int total) {
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < total; i++) {
            if (!uploaded.contains(i)) {
                missing.add(i);
            }
        }
        return missing;
    }

    private Path tmpDir(String uploadId) {
        return tmpRoot.resolve(uploadId);
    }

    private void deleteQuietly(Path dir) {
        try {
            if (!Files.isDirectory(dir)) {
                return;
            }
            List<Path> all = Files.walk(dir)
                    .sorted(Comparator.reverseOrder())
                    .collect(Collectors.toList());
            for (Path p : all) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
            log.warn("清理临时目录 {} 失败：{}", dir, e.getMessage());
        }
    }

    @Value
    public static class InitResult {
        boolean instant;
        Long fileId;
        String uploadId;
        Integer totalChunks;
        Set<Integer> uploadedChunkIndexes;

        static InitResult instant(Long fileId) {
            return new InitResult(true, fileId, null, null, null);
        }

        static InitResult resume(String uploadId, int totalChunks, Set<Integer> uploaded) {
            return new InitResult(false, null, uploadId, totalChunks, uploaded);
        }
    }
}
