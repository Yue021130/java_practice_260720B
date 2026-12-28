-- 第52章：大文件分片上传与断点续传实战

CREATE DATABASE IF NOT EXISTS cup_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE cup_db;

CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(100) NOT NULL,
    nickname    VARCHAR(50)  DEFAULT NULL,
    email       VARCHAR(100) DEFAULT NULL,
    status      INT          NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 禁用',
    deleted     INT          NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username)
) COMMENT ='系统用户表';

INSERT INTO sys_user (username, password, nickname)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '管理员')
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname);

-- 上传会话：分片上传的元数据（断点续传的状态载体）
CREATE TABLE IF NOT EXISTS upload_session (
    upload_id     VARCHAR(36)  PRIMARY KEY COMMENT '会话 ID（UUID）',
    file_name     VARCHAR(255) NOT NULL,
    file_hash     VARCHAR(64)  NOT NULL COMMENT '整文件 SHA-256',
    size          BIGINT       NOT NULL COMMENT '总字节数',
    chunk_size    INT          NOT NULL COMMENT '分片大小（字节）',
    total_chunks  INT          NOT NULL COMMENT '总分片数',
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING 进行中 / DONE 完成',
    username      VARCHAR(50)  NOT NULL,
    create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_hash_user (file_hash, username, status)
) COMMENT ='上传会话表';

-- 已完成文件：file_hash 是秒传去重键
CREATE TABLE IF NOT EXISTS file_record (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    file_name   VARCHAR(255) NOT NULL,
    file_hash   VARCHAR(64)  NOT NULL COMMENT '整文件 SHA-256',
    size        BIGINT       NOT NULL,
    path        VARCHAR(500) NOT NULL COMMENT '正式存储路径（uploads/files/{hash}.{ext}）',
    username    VARCHAR(50)  NOT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_hash_size (file_hash, size)
) COMMENT ='已完成文件表';
