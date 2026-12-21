import request from './request'

/** 商品详情（热冷二级缓存） */
export function getProduct(id) {
  return request.get(`/product/${id}`)
}

export function pageProducts(params) {
  return request.get('/product/page', { params })
}

export function updateProduct(data) {
  return request.put('/product', data)
}

/** 缓存监控：{l1HitRate, l1Size, evictPublished, evictReceived} */
export function getCacheStats() {
  return request.get('/product/cache/stats')
}

export function warmup(topN) {
  return request.post('/product/cache/warmup', null, { params: { topN } })
}

/** 只发失效广播（演示） */
export function evictBroadcast(id) {
  return request.post(`/product/${id}/evict-broadcast`)
}
