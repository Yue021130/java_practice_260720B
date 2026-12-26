-- 第51章：敏感操作与日志异常实时告警实战

CREATE DATABASE IF NOT EXISTS sal_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE sal_db;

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

CREATE TABLE IF NOT EXISTS biz_order (
    id          BIGINT        PRIMARY KEY AUTO_INCREMENT,
    order_no    VARCHAR(50)   NOT NULL,
    amount      DECIMAL(10,2) NOT NULL,
    create_time DATETIME      NOT NULL
) COMMENT ='订单表（敏感操作载体）';

-- 告警记录：推送留痕（未配置 webhook 时也能验证链路）
CREATE TABLE IF NOT EXISTS alert_record (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    source      VARCHAR(30)  NOT NULL COMMENT 'LOG_ERROR / SENSITIVE_OP',
    channel     VARCHAR(30)  NOT NULL,
    title       VARCHAR(200) NOT NULL,
    content     TEXT,
    success     TINYINT      NOT NULL DEFAULT 0,
    error       VARCHAR(300) DEFAULT NULL,
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_source (source)
) COMMENT ='告警记录表';
