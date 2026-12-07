package com.example.bwp.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bwp.common.BusinessException;
import com.example.bwp.dto.BatchSubmitDTO;
import com.example.bwp.dto.BatchTaskVO;
import com.example.bwp.entity.BatchTask;
import com.example.bwp.mapper.BatchTaskMapper;
import com.example.bwp.progress.BatchStage;
import com.example.bwp.progress.BatchTaskEngine;
import com.example.bwp.progress.ProgressPushService;
import com.example.bwp.progress.ProgressSnapshot;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

/**
 * 批量任务 Service：提交任务、回写统计、分页/详情查询。
 *
 * <p>进度统计由引擎驱动，落库为最终事实，二者由事件监听最终一致：</p>
 * <ol>
 *   <li>submit：任务交给引擎异步执行，只同步落一条 RUNNING 记录（统计先置 0）；</li>
 *   <li>引擎执行过程中发布进度事件（ProgressPushService 推 WebSocket）；</li>
 *   <li>批次结束时事件监听调用 syncStatsToDb 把最终统计回写 batch_task。</li>
 * </ol>
 *
 * <p>引擎自己不管 DB：执行与存储解耦，引擎可独立复用、可单测，DB 抖动不影响任务执行。</p>
 */
@Slf4j
@Service
public class BatchTaskService {

    private final BatchTaskMapper batchTaskMapper;
    private final BatchTaskEngine engine;
    private final ProgressPushService progressPushService;

    public BatchTaskService(BatchTaskMapper batchTaskMapper,
                            BatchTaskEngine engine,
                            ProgressPushService progressPushService) {
        this.batchTaskMapper = batchTaskMapper;
        this.engine = engine;
        this.progressPushService = progressPushService;
    }

    /**
     * 提交批量任务：交给引擎异步执行，并同步落一条 RUNNING 记录。
     *
     * @return batchId，前端用它订阅 WebSocket 进度并查询实时快照
     */
    public Long submit(BatchSubmitDTO dto, String username) {
        Long batchId = engine.submit(dto.getBatchType(), dto.getTotal(),
                dto.getPerItemMs(), dto.getFailRatePermille());

        BatchTask task = new BatchTask();
        task.setId(batchId);
        task.setBatchType(dto.getBatchType());
        task.setStatus("RUNNING");
        task.setTotal(dto.getTotal());
        task.setSuccess(0);
        task.setFailed(0);
        task.setUsername(username);
        task.setCreateTime(LocalDateTime.now());
        batchTaskMapper.insert(task);
        log.info("用户 [{}] 提交批量任务 [{}]，batchId={}，total={}",
                username, dto.getBatchType(), batchId, dto.getTotal());
        return batchId;
    }

    /**
     * 把引擎内存快照回写到 batch_task，供事件监听在批次结束时调用。
     *
     * <p>引擎只负责执行与发事件，不了解 DB 结构（解耦）；本方法负责"最终事实"落库。
     * 快照可能因过期被清理，为 null 时仅告警不抛异常，避免事件监听线程崩溃。</p>
     */
    public void syncStatsToDb(Long batchId) {
        ProgressSnapshot snapshot = progressPushService.getSnapshot(batchId);
        if (snapshot == null) {
            log.warn("批量任务统计回写跳过：batchId={} 快照不存在或已过期", batchId);
            return;
        }

        BatchTask task = new BatchTask();
        task.setId(batchId);
        task.setStatus(BatchStage.DONE.equals(snapshot.getStage()) ? "DONE" : "RUNNING");
        task.setSuccess(snapshot.getSuccess());
        task.setFailed(snapshot.getFailed());
        if (BatchStage.DONE.equals(snapshot.getStage())) {
            task.setFinishTime(LocalDateTime.now());
        }
        batchTaskMapper.updateById(task);
        log.info("批量任务统计回写完成：batchId={}，status={}，success={}，failed={}",
                batchId, task.getStatus(), snapshot.getSuccess(), snapshot.getFailed());
    }

    /**
     * 分页查询批量任务，status 可选过滤，按 id 倒序。
     */
    public Page<BatchTaskVO> page(long current, long size, String status) {
        Page<BatchTask> page = new Page<>(current, size);
        LambdaQueryWrapper<BatchTask> wrapper = new LambdaQueryWrapper<BatchTask>()
                .eq(status != null && !status.isEmpty(), BatchTask::getStatus, status)
                .orderByDesc(BatchTask::getId);
        batchTaskMapper.selectPage(page, wrapper);

        Page<BatchTaskVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return voPage;
    }

    /**
     * 批量任务详情，不存在抛业务异常（由全局异常处理转 Result）。
     */
    public BatchTaskVO detail(Long id) {
        BatchTask task = batchTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(404, "批量任务不存在");
        }
        return toVO(task);
    }

    private BatchTaskVO toVO(BatchTask task) {
        BatchTaskVO vo = new BatchTaskVO();
        BeanUtils.copyProperties(task, vo);
        return vo;
    }
}
