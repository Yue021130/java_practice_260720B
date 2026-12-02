-- =====================================================================
-- 第39章：生产级延迟队列实战 —— MySQL 8.0 建库建表脚本
-- 使用方法：登录 MySQL 后执行本脚本（或 source 本文件），再启动后端
-- 默认账号：admin / 123456（密码为 BCrypt 哈希，由 PasswordUtil 生成）
-- =====================================================================

CREATE DATABASE IF NOT EXISTS dqp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE dqp_db;

-- ---------- 系统用户表（登录用，结构对齐第33章） ----------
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

-- ---------- 订单表（本章业务表：延迟队列超时自动取消的演练对象） ----------
DROP TABLE IF EXISTS biz_order;

CREATE TABLE biz_order (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no    VARCHAR(64)   NOT NULL COMMENT '订单号（业务唯一）',
    amount      DECIMAL(10,2) NOT NULL COMMENT '订单金额（元）',
    status      VARCHAR(20)   NOT NULL COMMENT '状态：PENDING_PAY 待支付 / PAID 已支付 / CANCELLED 已取消',
    username    VARCHAR(50)   NOT NULL COMMENT '下单人用户名',
    expire_at   DATETIME      NOT NULL COMMENT '到期时间：超过未支付自动取消',
    pay_time    DATETIME      DEFAULT NULL COMMENT '支付时间，未支付为 NULL',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_order_no (order_no),
    KEY idx_status (status),
    -- 补偿扫描靠它：expire_at <= now 且 status = PENDING_PAY 的兜底取消走这个索引
    KEY idx_expire_at (expire_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单表';

-- 初始化用户（admin 密码为 123456 的 BCrypt 哈希）
INSERT INTO sys_user (username, password, nickname, email, status)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '超级管理员', 'admin@example.com', 1);
