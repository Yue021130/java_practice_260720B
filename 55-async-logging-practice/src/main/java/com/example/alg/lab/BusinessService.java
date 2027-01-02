package com.example.alg.lab;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 业务模拟：处理过程打 N 行日志 + sleep 模拟业务耗时。
 *
 * <p>日志路径的开销在同步模式下全在业务线程上——
 * 每行日志一次 IO 系统调用 + 可能的锁竞争。异步模式下业务线程
 * 只入队，IO 由后台线程承担。两者差异就是压测要对照的东西。</p>
 */
@Slf4j
@Service
public class BusinessService {

    /**
     * 处理一次请求：打 logLines 行日志 + sleep workMs 模拟业务。
     */
    public void process(int logLines, long workMs) {
        for (int i = 0; i < logLines; i++) {
            log.info("处理步骤 {} 完成", i);
        }
        if (workMs > 0) {
            try {
                TimeUnit.MILLISECONDS.sleep(workMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
