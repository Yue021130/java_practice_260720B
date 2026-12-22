-- 第49章：批量插入与更新最佳实践实战
-- 主题：LOOP / FOREACH / JDBC_BATCH 三方式实测对比

CREATE DATABASE IF NOT EXISTS bip_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE bip_db;

CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(100) NOT NULL,
    nickname    VARCHAR(50)  DEFAULT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username)
) COMMENT ='系统用户表';

INSERT INTO sys_user (username, password, nickname)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '管理员')
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname);

-- 日志记录表：批量插入载体（随机 UUID 内容模拟真实行宽）
CREATE TABLE IF NOT EXISTS log_record (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    content     VARCHAR(64)  NOT NULL COMMENT '随机内容（模拟行宽）',
    create_time DATETIME     NOT NULL,
    KEY idx_create_time (create_time)
) COMMENT ='批量插入实测表';
