import request from './request'

/** 产生四类演示日志 */
export function demoPlain() {
  return request.post('/log/demo/plain')
}
export function demoMdc() {
  return request.post('/log/demo/mdc')
}
export function demoFields() {
  return request.post('/log/demo/fields')
}
export function demoException() {
  return request.post('/log/demo/exception')
}

/** 检索：返回 LogEntry 数组（含 rawJson） */
export function queryLogs(params) {
  return request.get('/log/query', { params })
}

/** 文本 vs JSON 对照 */
export function getCompare() {
  return request.get('/log/compare')
}
