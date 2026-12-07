import request from './request'

/**
 * 批量任务接口：
 * - submitBatch   提交批次，返回 batchId；
 * - getSnapshot   查询批次进度快照（ProgressSnapshot），批次不存在/过期时后端返回 fail；
 * - getBatchPage  分页查询历史批次。
 */
export function submitBatch(data) {
  return request.post('/batch/submit', data)
}

export function getSnapshot(batchId) {
  return request.get(`/batch/${batchId}/snapshot`)
}

export function getBatchPage(params) {
  return request.get('/batch/page', { params })
}
