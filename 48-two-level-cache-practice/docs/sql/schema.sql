-- 第48章：Redis + Caffeine 二级缓存生产化实战

CREATE DATABASE IF NOT EXISTS tlc_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE tlc_db;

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

-- 商品表：view_count 即热度（预热与 TopN 的依据）
CREATE TABLE IF NOT EXISTS biz_product (
    id          BIGINT        PRIMARY KEY AUTO_INCREMENT,
    name        VARCHAR(100)  NOT NULL,
    price       DECIMAL(10,2) NOT NULL,
    view_count  BIGINT        NOT NULL DEFAULT 0 COMMENT '访问次数（热度依据）',
    create_time DATETIME      DEFAULT CURRENT_TIMESTAMP,
    KEY idx_view_count (view_count)
) COMMENT ='商品表（二级缓存载体）';

INSERT INTO biz_product (name, price, view_count)
SELECT CONCAT('商品-', n), ROUND(RAND() * 900 + 10, 2), FLOOR(RAND() * 5000)
FROM (WITH RECURSIVE seq AS (SELECT 1 n UNION ALL SELECT n+1 FROM seq WHERE n < 200) SELECT n FROM seq) t
WHERE NOT EXISTS (SELECT 1 FROM biz_product);
