import request from './request'

/** 生成推送目标用户（返回 jobId） */
export function generateUsers(count) {
  return request.post('/push/generate-users', null, { params: { count } })
}

/** 生成进度 */
export function genProgress(jobId) {
  return request.get('/push/generate-users/progress', { params: { jobId } })
}

/** 分片推送（返回 taskId） */
export function pushSharded(title, shardSize, rateLimit) {
  return request.post('/push/sharded', null, { params: { title, shardSize, rateLimit } })
}

/** 推送进度 */
export function getPushProgress() {
  return request.get('/push/progress')
}

/** naive 全量加载对照 */
export function pushNaive(title, cap) {
  return request.post('/push/naive', null, { params: { title, cap } })
}
