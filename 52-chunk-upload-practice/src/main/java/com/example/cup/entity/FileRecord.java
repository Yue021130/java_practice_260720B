package com.example.cup.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 已完成文件记录：秒传的去重键就是 fileHash。
 */
@Data
@TableName("file_record")
public class FileRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String fileName;

    /** 整文件 SHA-256 */
    private String fileHash;

    private Long size;

    /** 正式存储路径 */
    private String path;

    private String username;

    private LocalDateTime createTime;
}
