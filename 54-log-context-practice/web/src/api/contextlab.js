import request from './request'

/** 下单（登录态：日志带身份标签） */
export function createOrder(amount) {
  return request.post('/demo/order', null, { params: { amount } })
}

/** 查订单 */
export function getOrder(id) {
  return request.get(`/demo/order/${id}`)
}
