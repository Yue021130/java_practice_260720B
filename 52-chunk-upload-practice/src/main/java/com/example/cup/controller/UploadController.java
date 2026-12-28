package com.example.cup.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.cup.common.Result;
import com.example.cup.entity.FileRecord;
import com.example.cup.upload.UploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/**
 * 分片上传接口：init / chunk / complete 三协议 + 列表 + 下载。
 */
@Tag(name = "分片上传")
@RestController
@RequestMapping("/api/upload")
public class UploadController {

    private final UploadService uploadService;

    public UploadController(UploadService uploadService) {
        this.uploadService = uploadService;
    }

    @Operation(summary = "初始化：秒传判定 + 续传状态（返回已传分片索引）")
    @PostMapping("/init")
    public Result<UploadService.InitResult> init(@RequestParam String fileName,
                                                 @RequestParam long size,
                                                 @RequestParam String fileHash,
                                                 @RequestParam(defaultValue = "10485760") int chunkSize) {
        return Result.ok(uploadService.init(fileName, size, fileHash, chunkSize, "admin"));
    }

    @Operation(summary = "上传分片（幂等：已存在跳过）")
    @PostMapping("/chunk")
    public Result<String> chunk(@RequestParam String uploadId,
                                @RequestParam int chunkIndex,
                                @RequestParam MultipartFile file) throws IOException {
        try (InputStream in = file.getInputStream()) {
            uploadService.chunk(uploadId, chunkIndex, in);
        }
        return Result.ok("分片 " + chunkIndex + " 已接收");
    }

    @Operation(summary = "合并完成：分片齐全校验 → 合并 → hash 校验 → 原子落库")
    @PostMapping("/complete")
    public Result<Long> complete(@RequestParam String uploadId) throws IOException {
        return Result.ok(uploadService.complete(uploadId));
    }

    @Operation(summary = "已完成文件列表")
    @GetMapping("/files")
    public Result<List<FileRecord>> files() {
        return Result.ok(uploadService.listFiles());
    }

    @Operation(summary = "下载已完成文件")
    @GetMapping("/files/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id) throws IOException {
        FileRecord record = uploadService.listFiles().stream()
                .filter(f -> f.getId().equals(id)).findFirst().orElse(null);
        if (record == null || !Files.exists(Paths.get(record.getPath()))) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        byte[] bytes = Files.readAllBytes(Paths.get(record.getPath()));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDispositionFormData("attachment",
                URLEncoder.encode(record.getFileName(), StandardCharsets.UTF_8));
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }
}
