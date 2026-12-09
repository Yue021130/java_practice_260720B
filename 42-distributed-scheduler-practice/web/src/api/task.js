import request from './request'

/** 任务列表：TaskVO 数组 [{ taskName, cronExpression, enabled, description, lastRunAt, lastRunResult, lastRunInstance, runCount }] */
export function listTasks() {
  return request.get('/task/list')
}

/** 修改 cron 表达式（保存后立即生效，body: { cronExpression }） */
export function updateCron(taskName, cronExpression) {
  return request.put(`/task/${taskName}/cron`, { cronExpression })
}

/** 启用/停用任务（query: enabled=true|false） */
export function updateEnabled(taskName, enabled) {
  return request.put(`/task/${taskName}/enabled`, null, { params: { enabled } })
}

/** 执行历史分页：{ records: [{ id, taskName, instanceId, startedAt, finishedAt, success, message }], total } */
export function getRunLogs(taskName, params) {
  return request.get(`/task/${taskName}/runs`, { params })
}

/** 手动触发一次执行 */
export function runNow(taskName) {
  return request.post(`/task/${taskName}/run-now`)
}

/** 仅测试环境：模拟持锁实例崩溃 */
export function simulateCrash(taskName) {
  return request.post(`/task/${taskName}/simulate-crash`)
}
