-- 第46章：批量消息推送优化实战
-- 主题：分片 + 线程池 + 异步，百万级推送的内存控制

CREATE DATABASE IF NOT EXISTS bps_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE bps_db;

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

-- 推送目标用户（id 自增连续，范围分片效果最佳）
CREATE TABLE IF NOT EXISTS push_user (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    channel     VARCHAR(20)  NOT NULL COMMENT 'APP / SMS / MAIL',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username)
) COMMENT ='推送目标用户表';

-- 推送结果记录（500 条/批批量插入）
CREATE TABLE IF NOT EXISTS push_record (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    task_id     VARCHAR(50)  NOT NULL COMMENT '推送任务编号',
    user_id     BIGINT       NOT NULL,
    title       VARCHAR(200) NOT NULL,
    success     TINYINT      NOT NULL COMMENT '1 成功 / 0 失败',
    message     VARCHAR(200) DEFAULT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_task (task_id)
) COMMENT ='推送结果记录表';
