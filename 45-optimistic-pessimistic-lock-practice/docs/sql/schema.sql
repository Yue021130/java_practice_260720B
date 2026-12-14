-- 第45章：乐观锁 vs 悲观锁实战
-- 主题：MyBatis-Plus @Version 用法及 ABA 问题

CREATE DATABASE IF NOT EXISTS lkp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE lkp_db;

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

-- 库存表：丢更新问题的观测对象
CREATE TABLE IF NOT EXISTS stock (
    id           BIGINT       PRIMARY KEY AUTO_INCREMENT,
    product_name VARCHAR(100) NOT NULL,
    stock        INT          NOT NULL COMMENT '库存件数',
    version      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本号（@Version）',
    update_time  DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_product_name (product_name)
) COMMENT ='库存表';

-- 演示数据：库存 1000，版本 0
INSERT INTO stock (product_name, stock, version)
VALUES ('演示商品-手机', 1000, 0)
ON DUPLICATE KEY UPDATE product_name = VALUES(product_name);
