-- 第54章：统一日志上下文实战

CREATE DATABASE IF NOT EXISTS lcx_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE lcx_db;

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

CREATE TABLE IF NOT EXISTS biz_order (
    id          BIGINT        PRIMARY KEY AUTO_INCREMENT,
    order_no    VARCHAR(50)   NOT NULL,
    amount      DECIMAL(10,2) NOT NULL,
    create_time DATETIME      NOT NULL
) COMMENT ='订单表';
