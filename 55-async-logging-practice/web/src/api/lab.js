import request from './request'

/** 压测 */
export function runBenchmark(params) {
  return request.post('/lab/benchmark', null, { params })
}

/** 当前日志模式 */
export function getMode() {
  return request.get('/lab/mode')
}
