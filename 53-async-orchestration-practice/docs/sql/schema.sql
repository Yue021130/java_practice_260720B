-- 第53章：异步任务编排实战

CREATE DATABASE IF NOT EXISTS ao_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE ao_db;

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
    status      VARCHAR(30)   NOT NULL COMMENT 'CREATED/CONFIRMED/FAILED_ROLLED_BACK',
    create_time DATETIME      NOT NULL,
    UNIQUE KEY uk_order_no (order_no)
) COMMENT ='订单表（编排主对象）';

-- 编排结果留痕：各任务状态/耗时/失败原因 + 补偿日志（JSON）
CREATE TABLE IF NOT EXISTS orchestration_record (
    id                BIGINT      PRIMARY KEY AUTO_INCREMENT,
    order_id          BIGINT      NOT NULL,
    order_no          VARCHAR(50) NOT NULL,
    verdict           VARCHAR(30) NOT NULL COMMENT 'CONFIRMED / ROLLED_BACK',
    results_json      TEXT        COMMENT '三任务结果 [{name,status,costMs,error,startedAt}]',
    compensation_json TEXT        COMMENT '补偿动作日志',
    create_time       DATETIME    DEFAULT CURRENT_TIMESTAMP,
    KEY idx_order (order_id)
) COMMENT ='编排结果表';
