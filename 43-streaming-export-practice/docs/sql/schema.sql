-- 第43章：千万级数据导出优化实战
-- 主题：游标查询 + 流式处理 + 内存友好

CREATE DATABASE IF NOT EXISTS exp_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE exp_db;

CREATE TABLE IF NOT EXISTS sys_user (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL COMMENT '登录名',
    password    VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    nickname    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_username (username)
) COMMENT ='系统用户表';

INSERT INTO sys_user (username, password, nickname)
VALUES ('admin', '$2a$10$Elov7OraQ1re/uEuZ868GOmBG8Pz0H.aJZKU3uE89OImnD4BrBfti', '管理员')
ON DUPLICATE KEY UPDATE nickname = VALUES(nickname);

-- 订单大表：导出演示载体。主键递增自增查询走聚簇索引顺序读，对游标最友好
CREATE TABLE IF NOT EXISTS biz_order (
    id          BIGINT        PRIMARY KEY AUTO_INCREMENT,
    order_no    VARCHAR(50)   NOT NULL COMMENT '订单号',
    username    VARCHAR(50)   NOT NULL COMMENT '下单用户',
    amount      DECIMAL(10,2) NOT NULL COMMENT '金额',
    status      TINYINT       NOT NULL DEFAULT 1 COMMENT '1 正常 / 0 取消',
    create_time DATETIME      NOT NULL COMMENT '创建时间',
    KEY idx_create_time (create_time)
) COMMENT ='订单表（导出演示）';
