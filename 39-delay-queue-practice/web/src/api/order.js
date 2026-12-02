import request from './request'

/** 分页查询订单：返回 { records: [], total } */
export function pageOrders(params) {
  return request.get('/order/page', { params })
}

/** 创建订单并进入延迟队列：{ orderNo, amount, delaySeconds } */
export function saveOrder(data) {
  return request.post('/order', data)
}

/** 模拟支付 */
export function payOrder(id) {
  return request.post(`/order/${id}/pay`)
}
