import request from './request'

/** 当前库存 */
export function getStock(id) {
  return request.get(`/stock/${id}`)
}

/** 单扣三方式 */
export function deductNone(id) {
  return request.post(`/stock/${id}/deduct-none`)
}
export function deductOptimistic(id) {
  return request.post(`/stock/${id}/deduct-optimistic`)
}
export function deductPessimistic(id) {
  return request.post(`/stock/${id}/deduct-pessimistic`)
}

/** 并发实证：返回 {mode, threads, success, failed, finalStock, costMs} */
export function concurrentDeduct(mode, threads, stockId) {
  return request.post('/stock/deduct/concurrent', null, { params: { mode, threads, stockId } })
}

/** ABA 演示文本 */
export function abaDemo(id) {
  return request.post(`/stock/${id}/aba-demo`)
}
