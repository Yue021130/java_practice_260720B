import request from './request'

/**
 * 任务执行统计：
 * - getTaskStats 返回 Map<任务名, TaskStats>，
 *   TaskStats 含 executions/failures/totalDurationMs/consecutiveFailures/lastExecutedAt/lastDurationMs，
 *   以及 successRate()、avgDurationMs() 计算字段；
 * - getTaskDetail 返回单个任务的 TaskStats。
 */
export function getTaskStats() {
  return request.get('/monitor/tasks')
}

export function getTaskDetail(name) {
  return request.get(`/monitor/tasks/${name}`)
}
