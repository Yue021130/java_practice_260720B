package com.example.cup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 上传会话：一次分片上传的全部元数据。
 */
@Data
@TableName("upload_session")
public class UploadSession {

    /** 会话 ID（目录名，避免文件系统特殊字符） */
    @TableId(type = IdType.ASSIGN_UUID)
    private String uploadId;

    private String fileName;

    /** 整文件 SHA-256（秒传去重键） */
    private String fileHash;

    /** 文件总字节数 */
    private Long size;

    private Integer chunkSize;

    private Integer totalChunks;

    /** PENDING（分片进行中）/ DONE（合并完成） */
    private String status;

    private String username;

    private LocalDateTime createTime;
}
