package com.example.dst.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.dst.entity.ScheduledTask;
import com.example.dst.entity.TaskRunLog;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import com.example.dst.lock.DistributedLock;
import com.example.dst.mapper.ScheduledTaskMapper;
import com.example.dst.mapper.TaskRunLogMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 执行模板单测：抢锁成功/失败两条路径，日志与状态回写。
 * executeTask 是包级可见，本测试同包直接调用（跳过 Trigger 调度）。
 */
class DynamicSchedulerExecuteTest {

    private ScheduledTaskMapper scheduledTaskMapper;
    private TaskRunLogMapper taskRunLogMapper;
    private TaskRegistry taskRegistry;
    private DistributedLock lock;
    private DynamicScheduler scheduler;

    @BeforeAll
    static void initMpLambdaCache() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ScheduledTask.class);
    }

    @BeforeEach
    void setUp() {
        scheduledTaskMapper = mock(ScheduledTaskMapper.class);
        taskRunLogMapper = mock(TaskRunLogMapper.class);
        taskRegistry = new TaskRegistry();
        lock = mock(DistributedLock.class);
        scheduler = new DynamicScheduler(scheduledTaskMapper, taskRunLogMapper, taskRegistry, lock);
    }

    @Test
    @DisplayName("抢到锁：任务执行、日志落两条状态、last_run 回写 SUCCESS")
    void executeWithLock() {
        when(lock.tryLock(anyString(), anyString(), anyLong(), anyLong())).thenReturn(true);
        AtomicBoolean ran = new AtomicBoolean(false);
        taskRegistry.register("jobA", () -> ran.set(true));

        scheduler.executeTask("jobA");

        assertTrue(ran.get(), "任务体应执行");
        verify(taskRunLogMapper).insert(any(TaskRunLog.class));
        verify(taskRunLogMapper).updateById(any(TaskRunLog.class));
        verify(scheduledTaskMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
        verify(lock).unlock(eq("lock:task:jobA"), anyString());
        scheduler.shutdown();
    }

    @Test
    @DisplayName("业务抛异常：日志记 FAILED，锁照常释放（finally）")
    void executeWithFailure() {
        when(lock.tryLock(anyString(), anyString(), anyLong(), anyLong())).thenReturn(true);
        taskRegistry.register("jobB", () -> {
            throw new IllegalStateException("下游超时");
        });

        scheduler.executeTask("jobB");

        ArgumentCaptor<TaskRunLog> captor = ArgumentCaptor.forClass(TaskRunLog.class);
        verify(taskRunLogMapper).updateById(captor.capture());
        assertEquals(0, captor.getValue().getSuccess().intValue());
        assertEquals("下游超时", captor.getValue().getMessage());
        verify(lock).unlock(anyString(), anyString());
        scheduler.shutdown();
    }

    @Test
    @DisplayName("抢不到锁：任务体不执行、记 SKIPPED_BY_LOCK、不插执行日志")
    void skippedByLock() {
        when(lock.tryLock(anyString(), anyString(), anyLong(), anyLong())).thenReturn(false);
        AtomicBoolean ran = new AtomicBoolean(false);
        taskRegistry.register("jobC", () -> ran.set(true));

        scheduler.executeTask("jobC");

        assertFalse(ran.get(), "未持锁绝不能执行任务体");
        verify(taskRunLogMapper, never()).insert(any(TaskRunLog.class));
        verify(scheduledTaskMapper).update(isNull(), any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
        scheduler.shutdown();
    }
}
