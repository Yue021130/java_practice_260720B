import request from './request'

/** 触发矩阵组合：返回 {mode, httpResult, outcome{orderPersisted,recordCount,asyncMode}, note} */
export function triggerMode(mode) {
  return request.post(`/lab/trigger/${mode}`)
}
