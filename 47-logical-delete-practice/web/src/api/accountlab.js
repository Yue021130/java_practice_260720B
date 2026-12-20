import request from './request'

/** 活账号列表（MP 方法链自动过滤） */
export function listAccounts() {
  return request.get('/account/list')
}

export function createAccount(username, nickname) {
  return request.post('/account/create', null, { params: { username, nickname } })
}

export function deleteAccount(id) {
  return request.post(`/account/${id}/delete`)
}

/** 回收站（手写 SQL 才能查到已删数据） */
export function recycleBin() {
  return request.get('/account/recycle-bin')
}

export function restoreAccount(id) {
  return request.post(`/account/${id}/restore`)
}

/** 坑①演示：错误设计删后重建同名 */
export function demoUniqueIndex(username) {
  return request.post('/account/demo/unique-index-pitfall', null, { params: { username } })
}

/** 坑②演示：MP 自动过滤 vs 手写 SQL */
export function demoAutoFilter() {
  return request.post('/account/demo/auto-filter')
}
