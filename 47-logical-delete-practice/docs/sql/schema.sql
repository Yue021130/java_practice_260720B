-- 第47章：MyBatis-Plus 逻辑删除的坑实战
-- 主题：唯一索引冲突 / 查询自动过滤 / 恢复数据

CREATE DATABASE IF NOT EXISTS ldp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE ldp_db;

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

-- 【正确设计】唯一索引带 deleted；deleted 存毫秒时间戳（0=未删）
-- 同一用户名删 N 次有 N 个不同 deleted 值，唯一索引永不冲突
CREATE TABLE IF NOT EXISTS account_good (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    nickname    VARCHAR(50)  DEFAULT NULL,
    deleted     BIGINT       NOT NULL DEFAULT 0 COMMENT '0=未删除；删除时=毫秒时间戳',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username_deleted (username, deleted)
) COMMENT ='账号表（时间戳删除法）';

-- 【错误设计，反面教材】唯一索引只有 username；deleted 存 0/1
-- 坑①：删除后重建同名 → uk(username) 冲突（已删行占着名字）
-- 坑②延伸：同一名字删两次后，deleted 的 0/1 两值被占完，第三次永远插不进
CREATE TABLE IF NOT EXISTS account_bad (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    nickname    VARCHAR(50)  DEFAULT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '0/1 设计——坑的载体',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username_bad (username)
) COMMENT ='账号表（错误设计，坑①演示）';
