package com.example.dst.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.dst.dto.TaskVO;
import com.example.dst.entity.ScheduledTask;
import com.example.dst.entity.TaskRunLog;
import com.example.dst.mapper.ScheduledTaskMapper;
import com.example.dst.mapper.TaskRunLogMapper;
import com.example.dst.schedule.DynamicScheduler;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 任务管理：定义 CRUD + 调度器重排转发。
 * 执行模板（锁/日志/状态回写）在 DynamicScheduler，本类不碰。
 */
@Service
public class TaskService {

    private final ScheduledTaskMapper scheduledTaskMapper;
    private final TaskRunLogMapper taskRunLogMapper;
    private final DynamicScheduler dynamicScheduler;

    public TaskService(ScheduledTaskMapper scheduledTaskMapper,
                       TaskRunLogMapper taskRunLogMapper,
                       DynamicScheduler dynamicScheduler) {
        this.scheduledTaskMapper = scheduledTaskMapper;
        this.taskRunLogMapper = taskRunLogMapper;
        this.dynamicScheduler = dynamicScheduler;
    }

    public List<TaskVO> list() {
        List<ScheduledTask> tasks = scheduledTaskMapper.selectList(null);
        return tasks.stream().map(task -> {
            TaskVO vo = new TaskVO();
            BeanUtils.copyProperties(task, vo);
            // 演示环境逐个 count 可接受；生产改为分组 count 一次查出
            vo.setRunCount(taskRunLogMapper.selectCount(
                    new LambdaQueryWrapper<TaskRunLog>().eq(TaskRunLog::getTaskName, task.getTaskName())));
            return vo;
        }).collect(Collectors.toList());
    }

    /** 改 cron：落库 → 通知调度器重排（下次触发即按新表达式计算） */
    public void updateCron(String taskName, String cronExpression) {
        int updated = scheduledTaskMapper.update(null,
                new LambdaUpdateWrapper<ScheduledTask>()
                        .eq(ScheduledTask::getTaskName, taskName)
                        .set(ScheduledTask::getCronExpression, cronExpression));
        if (updated == 0) {
            throw new com.example.dst.common.BusinessException("任务不存在：" + taskName);
        }
        dynamicScheduler.refresh(taskName);
    }

    public void updateEnabled(String taskName, boolean enabled) {
        int updated = scheduledTaskMapper.update(null,
                new LambdaUpdateWrapper<ScheduledTask>()
                        .eq(ScheduledTask::getTaskName, taskName)
                        .set(ScheduledTask::getEnabled, enabled ? 1 : 0));
        if (updated == 0) {
            throw new com.example.dst.common.BusinessException("任务不存在：" + taskName);
        }
        dynamicScheduler.refresh(taskName);
    }

    public IPage<TaskRunLog> runLogs(String taskName, long current, long size) {
        return taskRunLogMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<TaskRunLog>()
                        .eq(TaskRunLog::getTaskName, taskName)
                        .orderByDesc(TaskRunLog::getId));
    }

    /** 手动立即执行一次（走完整抢锁流程） */
    public void runNow(String taskName) {
        ensureExists(taskName);
        dynamicScheduler.triggerNow(taskName);
    }

    /** 故障转移演练（仅测试环境） */
    public void simulateCrash(String taskName) {
        ensureExists(taskName);
        dynamicScheduler.simulateCrash(taskName);
    }

    public String instanceId() {
        return dynamicScheduler.getInstanceId();
    }

    private void ensureExists(String taskName) {
        Long count = scheduledTaskMapper.selectCount(
                new LambdaQueryWrapper<ScheduledTask>().eq(ScheduledTask::getTaskName, taskName));
        if (count == null || count == 0) {
            throw new com.example.dst.common.BusinessException("任务不存在：" + taskName);
        }
    }
}
