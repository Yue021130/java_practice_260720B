import request from './request'

/** 队列统计：{ pending, submitted, completed, running } */
export function getQueueStats() {
  return request.get('/queue/stats')
}

export function pauseQueue() {
  return request.post('/queue/pause')
}

export function resumeQueue() {
  return request.post('/queue/resume')
}
