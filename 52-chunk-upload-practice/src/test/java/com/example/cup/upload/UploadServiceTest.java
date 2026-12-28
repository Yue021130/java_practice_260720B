package com.example.cup.upload;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.cup.entity.FileRecord;
import com.example.cup.entity.UploadSession;
import com.example.cup.mapper.FileRecordMapper;
import com.example.cup.mapper.UploadSessionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 上传协议单测：mock Mapper + 真实临时目录（测试目录下隔离）。
 */
class UploadServiceTest {

    private UploadSessionMapper sessionMapper;
    private FileRecordMapper fileRecordMapper;
    private UploadService service;
    private final Path tmpRoot = Paths.get("uploads");

    @BeforeEach
    void setUp() {
        sessionMapper = mock(UploadSessionMapper.class);
        fileRecordMapper = mock(FileRecordMapper.class);
        service = new UploadService(sessionMapper, fileRecordMapper);
    }

    @AfterEach
    void tearDown() throws IOException {
        if (Files.exists(tmpRoot)) {
            deleteRecursively(tmpRoot);
        }
    }

    private void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        List<Path> all = Files.walk(dir).sorted(java.util.Comparator.reverseOrder())
                .collect(Collectors.toList());
        for (Path p : all) {
            Files.deleteIfExists(p);
        }
    }

    private UploadSession session(String uploadId, int totalChunks) {
        UploadSession s = new UploadSession();
        s.setUploadId(uploadId);
        s.setFileName("test.bin");
        s.setFileHash("hash");
        s.setSize(3L * totalChunks);
        s.setChunkSize(3);
        s.setTotalChunks(totalChunks);
        s.setStatus("PENDING");
        s.setUsername("admin");
        return s;
    }

    @Test
    @DisplayName("init 秒传：同 hash+size 的完成文件存在 → 直接返回 fileId")
    void instantUpload() {
        FileRecord existing = new FileRecord();
        existing.setId(7L);
        existing.setFileHash("h1");
        existing.setSize(100L);
        when(fileRecordMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(existing);

        UploadService.InitResult result = service.init("a.bin", 100, "h1", 10, "admin");

        assertTrue(result.isInstant());
        assertEquals(7L, result.getFileId());
        verify(sessionMapper, never()).insert(any());
    }

    @Test
    @DisplayName("init 续传：已传分片索引从临时目录扫描返回")
    void resumeIndexes() throws IOException {
        String uploadId = UUID.randomUUID().toString();
        Path dir = Paths.get("uploads", "tmp", uploadId);
        Files.createDirectories(dir);
        Files.write(dir.resolve("0.part"), "aaa".getBytes());
        Files.write(dir.resolve("2.part"), "aaa".getBytes());

        when(fileRecordMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        UploadSession s = session(uploadId, 3);
        when(sessionMapper.selectOne(any(LambdaQueryWrapper.class))).thenReturn(s);

        UploadService.InitResult result = service.init("test.bin", 9, "h2", 3, "admin");

        assertFalse(result.isInstant());
        assertEquals(uploadId, result.getUploadId());
        assertEquals(java.util.Set.of(0, 2), result.getUploadedChunkIndexes(), "已传 0/2 号分片");
    }

    @Test
    @DisplayName("chunk 幂等：同一分片重复提交不报错、文件不重复写")
    void chunkIdempotent() throws IOException {
        String uploadId = UUID.randomUUID().toString();
        Path dir = Paths.get("uploads", "tmp", uploadId);
        Files.createDirectories(dir);
        when(sessionMapper.selectById(uploadId)).thenReturn(session(uploadId, 3));

        service.chunk(uploadId, 0, new ByteArrayInputStream("abc".getBytes()));
        long firstSize = Files.size(dir.resolve("0.part"));
        service.chunk(uploadId, 0, new ByteArrayInputStream("abc".getBytes())); // 重复
        assertEquals(firstSize, Files.size(dir.resolve("0.part")));
    }

    @Test
    @DisplayName("chunk 索引越界：抛业务异常")
    void chunkOutOfRange() {
        String uploadId = UUID.randomUUID().toString();
        when(sessionMapper.selectById(uploadId)).thenReturn(session(uploadId, 3));
        assertThrows(com.example.cup.common.BusinessException.class,
                () -> service.chunk(uploadId, 5, new ByteArrayInputStream(new byte[0])));
    }

    @Test
    @DisplayName("complete 缺分片：拒绝且列出缺失索引")
    void completeMissingChunks() throws IOException {
        String uploadId = UUID.randomUUID().toString();
        Path dir = Paths.get("uploads", "tmp", uploadId);
        Files.createDirectories(dir);
        Files.write(dir.resolve("0.part"), "aaa".getBytes());

        when(sessionMapper.selectById(uploadId)).thenReturn(session(uploadId, 3));
        com.example.cup.common.BusinessException e = assertThrows(
                com.example.cup.common.BusinessException.class,
                () -> service.complete(uploadId));
        assertTrue(e.getMessage().contains("分片不齐"));
    }

    @Test
    @DisplayName("complete 完整链路：3 片合并 → hash 校验 → 原子落正式目录")
    void completeSuccess() throws IOException {
        String uploadId = UUID.randomUUID().toString();
        Path dir = Paths.get("uploads", "tmp", uploadId);
        Files.createDirectories(dir);
        String[] parts = {"hello", " ", "world"};
        for (int i = 0; i < 3; i++) {
            Files.write(dir.resolve(i + ".part"), parts[i].getBytes(StandardCharsets.UTF_8));
        }

        String fullHash = FileHasher.sha256(
                new ByteArrayInputStream("hello world".getBytes(StandardCharsets.UTF_8)));
        UploadSession s = session(uploadId, 3);
        s.setFileHash(fullHash);
        when(sessionMapper.selectById(uploadId)).thenReturn(s);
        when(fileRecordMapper.insert(any(FileRecord.class))).thenAnswer(inv -> {
            ((FileRecord) inv.getArgument(0)).setId(42L);
            return 1;
        });

        Long fileId = service.complete(uploadId);

        assertEquals(42L, fileId);
        Path target = Paths.get("uploads", "files", fullHash + ".bin");
        assertTrue(Files.exists(target), "合并文件应落到正式目录（hash 命名）");
        assertEquals("hello world", new String(Files.readAllBytes(target)));
        assertFalse(Files.exists(dir), "临时目录应被清理");
    }
}
