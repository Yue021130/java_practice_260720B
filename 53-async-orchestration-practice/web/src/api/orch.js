import request from './request'

/** 下单编排：返回 {results:[{name,status,costMs,error}], verdict, compensationLog} */
export function placeOrder(params) {
  return request.post('/order/create', null, { params })
}

/** 订单分页 */
export function orderPage(params) {
  return request.get('/order/page', { params })
}
