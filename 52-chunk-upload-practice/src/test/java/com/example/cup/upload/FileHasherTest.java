package com.example.cup.upload;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 文件指纹工具单测。
 */
class FileHasherTest {

    @Test
    @DisplayName("同内容同指纹（确定性）")
    void deterministic() throws IOException {
        byte[] data = "hello world".getBytes(StandardCharsets.UTF_8);
        assertEquals(FileHasher.sha256(new ByteArrayInputStream(data)),
                FileHasher.sha256(new ByteArrayInputStream(data)));
    }

    @Test
    @DisplayName("不同内容不同指纹")
    void different() throws IOException {
        assertNotEquals(
                FileHasher.sha256(new ByteArrayInputStream("a".getBytes())),
                FileHasher.sha256(new ByteArrayInputStream("b".getBytes())));
    }

    @Test
    @DisplayName("大文件分块读取正确：1MB 内容的指纹与已知值一致")
    void largeContent() throws IOException {
        // 构造 1MB 的已知内容
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 65536; i++) {
            sb.append("0123456789abcdef"); // 16 bytes × 65536 = 1MB
        }
        byte[] data = sb.toString().getBytes(StandardCharsets.UTF_8);
        String hash = FileHasher.sha256(new ByteArrayInputStream(data));
        // 用 java 自带 MessageDigest 验证一次（独立实现对照）
        java.security.MessageDigest md;
        try {
            md = java.security.MessageDigest.getInstance("SHA-256");
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        byte[] expected = md.digest(data);
        StringBuilder hex = new StringBuilder();
        for (byte b : expected) {
            hex.append(String.format("%02x", b));
        }
        assertEquals(hex.toString(), hash);
    }
}
