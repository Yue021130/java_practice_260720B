import request from './request'

/** 制造 ERROR 日志（秒级推送） */
export function makeError() {
  return request.post('/lab/make-error')
}
export function makeErrors(count) {
  return request.post('/lab/make-errors', null, { params: { count } })
}
export function normalOp() {
  return request.post('/lab/normal-op')
}
export function deleteOrder(id) {
  return request.delete(`/lab/order/${id}`)
}
export function initOrders() {
  return request.post('/lab/order/init')
}
export function orderPage(params) {
  return request.get('/lab/order/page', { params })
}
/** 发现时效实测 */
export function getLatency() {
  return request.get('/lab/latency')
}
