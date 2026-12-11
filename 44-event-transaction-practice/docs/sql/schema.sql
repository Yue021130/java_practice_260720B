-- 第44章：Spring 事件异步化与事务边界实战
-- 主题：@Async + 自定义事件 + 监听器异常导致回滚的坑（6 组合矩阵）

CREATE DATABASE IF NOT EXISTS evt_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE evt_db;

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

-- 订单表：观测「主事务是否回滚」的对象
CREATE TABLE IF NOT EXISTS biz_order (
    id          BIGINT        PRIMARY KEY AUTO_INCREMENT,
    order_no    VARCHAR(80)   NOT NULL COMMENT '唯一标记（模式-时间戳）',
    username    VARCHAR(50)   NOT NULL,
    amount      DECIMAL(10,2) NOT NULL,
    create_time DATETIME      NOT NULL,
    UNIQUE KEY uk_order_no (order_no)
) COMMENT ='订单表（矩阵实验）';

-- 事件消费记录：TX_SYNC_THROW/BEFORE_COMMIT_THROW 模式下会随主事务一起回滚
-- ——查不到记录本身就是「坑发生了」的证据
CREATE TABLE IF NOT EXISTS event_record (
    id           BIGINT      PRIMARY KEY AUTO_INCREMENT,
    mode         VARCHAR(40) NOT NULL COMMENT '矩阵模式（MatrixModes 常量）',
    listener_name VARCHAR(60) NOT NULL,
    order_no     VARCHAR(80) NOT NULL COMMENT '关联订单号',
    message      VARCHAR(200) DEFAULT NULL,
    create_time  DATETIME    DEFAULT CURRENT_TIMESTAMP,
    KEY idx_mode_order (mode, order_no)
) COMMENT ='事件消费记录表';
