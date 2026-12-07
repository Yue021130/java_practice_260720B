-- =====================================================================
-- 第41章：批量任务进度 WebSocket 实时推送实战 —— MySQL 8.0 建库建表脚本
-- 使用方法：登录 MySQL 后执行本脚本（或 source 本文件），再启动后端
-- 默认账号：admin / 123456（密码为 BCrypt 哈希，由 PasswordUtil 生成）
--
-- 说明：任务进度走内存引擎 + WebSocket 实时推送，batch_task 表只存
-- 提交时的初始记录与结束后的最终统计，作为批量任务的"最终事实"。
-- =====================================================================

CREATE DATABASE IF NOT EXISTS bwp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE bwp_db;

-- ---------- 系统用户表（登录用，结构对齐前序章节） ----------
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

-- ---------- 批量任务表（本章业务表：提交落 RUNNING，结束回写最终统计） ----------
DROP TABLE IF EXISTS batch_task;

CREATE TABLE batch_task (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    batch_type  VARCHAR(50) NOT NULL COMMENT '任务类型，如 IMPORT_ORDER / IMPORT_USER',
    status      VARCHAR(20) NOT NULL COMMENT '状态：RUNNING 进行中 / DONE 已完成',
    total       INT         NOT NULL DEFAULT 0 COMMENT '总条数',
    success     INT         NOT NULL DEFAULT 0 COMMENT '成功条数',
    failed      INT         NOT NULL DEFAULT 0 COMMENT '失败条数',
    username    VARCHAR(50) NOT NULL COMMENT '提交人用户名',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    finish_time DATETIME    DEFAULT NULL COMMENT '完成时间，进行中为 NULL',
    PRIMARY KEY (id),
    KEY idx_username (username),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '批量任务表';

-- 初始化用户（admin 密码为 123456 的 BCrypt 哈希）
INSERT INTO sys_user (username, password, nickname, email, status)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '超级管理员', 'admin@example.com', 1);
