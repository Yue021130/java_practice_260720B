package com.example.ao.orchestration;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 补偿注册表：任务名 → 补偿动作（Saga 的逆向动作）。
 *
 * <p>注册即契约：编排引擎按**逆序**执行补偿——后发成功的先撤。
 * 补偿动作必须幂等可重放（撤两次订单与撤一次等价）。</p>
 */
@Component
public class CompensationRegistry {

    private final Map<String, Runnable> compensations = new ConcurrentHashMap<>();

    public void register(String taskName, Runnable compensation) {
        compensations.put(taskName, compensation);
    }

    public Runnable get(String taskName) {
        return compensations.get(taskName);
    }
}
