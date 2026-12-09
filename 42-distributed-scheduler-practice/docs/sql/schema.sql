-- 第42章：分布式定时任务实战
-- 主题：分布式锁 + 动态 Cron + 故障转移

CREATE DATABASE IF NOT EXISTS dst_db CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE dst_db;

-- 系统用户（对齐前面章节结构）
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

-- 任务定义表：动态 Cron 的元数据（cron 存库，改库即生效）
CREATE TABLE IF NOT EXISTS scheduled_task (
    id               BIGINT       PRIMARY KEY AUTO_INCREMENT,
    task_name        VARCHAR(100) NOT NULL COMMENT '任务名（唯一，对应 TaskRegistry）',
    cron_expression  VARCHAR(100) NOT NULL COMMENT 'cron 表达式，每次触发前重查',
    enabled          TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用',
    description      VARCHAR(200) DEFAULT NULL COMMENT '任务描述',
    last_run_at      DATETIME     DEFAULT NULL COMMENT '上次执行时间',
    last_run_result  VARCHAR(30)  DEFAULT NULL COMMENT 'SUCCESS/FAILED/SKIPPED_BY_LOCK',
    last_run_instance VARCHAR(100) DEFAULT NULL COMMENT '上次执行实例（host@pid）',
    create_time      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_task_name (task_name)
) COMMENT ='定时任务定义表';

INSERT INTO scheduled_task (task_name, cron_expression, enabled, description)
VALUES ('orderSyncTask', '0/30 * * * * ?', 1, '订单同步（模拟 2s）'),
       ('reportTask',    '0 0/1 * * * ?',  1, '报表生成（模拟 1s）'),
       ('stockCheckTask','0 0/2 * * * ?',  1, '库存核对（50% 随机失败演示）')
ON DUPLICATE KEY UPDATE cron_expression = VALUES(cron_expression);

-- 执行日志：故障转移排查与成功率统计的事实源
CREATE TABLE IF NOT EXISTS task_run_log (
    id          BIGINT       PRIMARY KEY AUTO_INCREMENT,
    task_name   VARCHAR(100) NOT NULL COMMENT '任务名',
    instance_id VARCHAR(100) NOT NULL COMMENT '执行实例（host@pid）',
    started_at  DATETIME     NOT NULL COMMENT '开始时间',
    finished_at DATETIME     DEFAULT NULL COMMENT '结束时间',
    success     TINYINT      NOT NULL DEFAULT 0 COMMENT '1 成功 / 0 失败',
    message     TEXT         DEFAULT NULL COMMENT '结果消息/异常信息',
    create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
    KEY idx_task_name (task_name),
    KEY idx_instance (instance_id)
) COMMENT ='任务执行日志表';
