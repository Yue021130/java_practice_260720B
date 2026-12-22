import request from './request'

/** 跑三种方式完整对比（同步返回，万级约秒级~十秒级） */
export function runBenchmark(count) {
  return request.post('/batch/benchmark', null, { params: { count } })
}

/** 最近一次对比结果 */
export function getBenchStats() {
  return request.get('/batch/stats')
}

/** 单跑一种方式 */
export function runMode(mode, count) {
  return request.post(`/batch/${mode}`, null, { params: { count } })
}
