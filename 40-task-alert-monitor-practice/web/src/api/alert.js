import request from './request'

/** 发送测试告警：返回各通道发送结果 [{ channel, success, error }] */
export function testAlert(data) {
  return request.post('/alert/test', data)
}

/** 告警记录分页查询 */
export function getAlertRecords(params) {
  return request.get('/alert/records/page', { params })
}

/** 告警通道列表：[{ name, enabled, status }] */
export function getChannels() {
  return request.get('/alert/channels')
}
