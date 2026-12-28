import request from './request'
import axios from 'axios'
import { useUserStore } from '../stores/user'

/** 初始化：秒传判定 + 续传状态 */
export function initUpload(params) {
  return request.post('/upload/init', null, { params })
}

/** 完成合并 */
export function completeUpload(uploadId) {
  return request.post('/upload/complete', null, { params: { uploadId } })
}

/** 已完成文件列表 */
export function listFiles() {
  return request.get('/upload/files')
}

/**
 * 分片上传走原生 axios（绕过 request.js 的 Result 解包，
 * multipart 需要 FormData + 自定义 Content-Type）
 */
export function uploadChunk(uploadId, chunkIndex, blob, onProgress) {
  const form = new FormData()
  form.append('uploadId', uploadId)
  form.append('chunkIndex', chunkIndex)
  form.append('file', blob, `chunk-${chunkIndex}`)
  const userStore = useUserStore()
  return axios.post('/api/upload/chunk', form, {
    headers: { 'Content-Type': 'multipart/form-data', Authorization: userStore.token },
    onUploadProgress: onProgress
  })
}
