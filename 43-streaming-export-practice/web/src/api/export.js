import request from './request'

/** 三种导出方式的最近一次耗时/峰值内存对比 */
export function getExportStats() {
  return request.get('/export/stats')
}

/** 生成测试数据（返回 jobId，用 progress 接口轮询） */
export function generateData(count, username) {
  return request.post('/export/generate', null, { params: { count, username } })
}

/** 生成进度 */
export function getGenerateProgress(jobId) {
  return request.get('/export/generate/progress', { params: { jobId } })
}

/**
 * 触发浏览器下载导出文件（不走 axios 拦截器，直接开新地址，
 * 浏览器原生处理流式响应；token 通过查询参数携带——
 * 后端导出接口可临时支持，或保持 axios blob 方式）。
 * 这里用 axios blob：响应完成即下载（流式期间浏览器边收边存）。
 */
export async function downloadExport(mode) {
  const res = await request.get(`/export/${mode}`, { responseType: 'blob' })
  const url = window.URL.createObjectURL(new Blob([res], { type: 'text/csv' }))
  const a = document.createElement('a')
  a.href = url
  a.download = `orders-${mode}.csv`
  a.click()
  window.URL.revokeObjectURL(url)
}
