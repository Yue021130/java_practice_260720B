-- =====================================================================
-- 第40章：定时任务监控与告警实战 —— MySQL 8.0 建库建表脚本
-- 使用方法：登录 MySQL 后执行本脚本（或 source 本文件），再启动后端
-- 默认账号：admin / 123456（密码为 BCrypt 哈希，由 PasswordUtil 生成）
-- =====================================================================

CREATE DATABASE IF NOT EXISTS tam_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE tam_db;

-- ---------- 系统用户表（登录用，结构同第33章） ----------
DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    username    VARCHAR(50)  NOT NULL COMMENT '用户名',
    password    VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 哈希）',
    nickname    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    email       VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
    status      INT          NOT NULL DEFAULT 1 COMMENT '状态：1 正常，0 禁用',
    deleted     INT          NOT NULL DEFAULT 0 COMMENT '逻辑删除：0 未删，1 已删',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统用户表';

-- ---------- 告警事件表（AlertService 发送告警时逐通道落库） ----------
DROP TABLE IF EXISTS alert_event;

CREATE TABLE alert_event (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    task_name   VARCHAR(100) NOT NULL COMMENT '任务名（手动测试时为 manual-test）',
    channel     VARCHAR(50)  NOT NULL COMMENT '告警通道（企微 / 邮件等）',
    title       VARCHAR(200) NOT NULL COMMENT '告警标题',
    content     TEXT         DEFAULT NULL COMMENT '告警内容',
    level       VARCHAR(10)  NOT NULL COMMENT '告警级别：INFO / WARN / ERROR',
    success     INT          NOT NULL DEFAULT 1 COMMENT '是否发送成功：1 成功，0 失败',
    error       VARCHAR(500) DEFAULT NULL COMMENT '失败原因（成功时为 NULL）',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_task_name (task_name),
    KEY idx_level (level),
    KEY idx_channel (channel)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '告警事件表';

-- 初始化用户（admin 密码为 123456 的 BCrypt 哈希）
INSERT INTO sys_user (username, password, nickname, email, status)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '超级管理员', 'admin@example.com', 1);
