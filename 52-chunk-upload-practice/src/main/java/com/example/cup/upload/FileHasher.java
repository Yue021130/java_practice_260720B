package com.example.cup.upload;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 文件指纹工具：SHA-256 流式计算（DigestInputStream 边读边算，
 * 不全量进内存——这是大文件场景的底线）。
 *
 * <p>选型：SHA-256 而非 MD5——后者已被证实可碰撞；文件秒传场景
 * 碰撞=拿别人的文件，必须抗碰撞。配大小双判定可再降理论碰撞面。</p>
 */
public final class FileHasher {

    private static final int BUFFER_SIZE = 8192;

    private FileHasher() {
    }

    public static String sha256(InputStream in) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return toHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
