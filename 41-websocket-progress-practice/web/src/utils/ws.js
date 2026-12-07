import SockJS from 'sockjs-client'
import { Client } from '@stomp/stompjs'

/**
 * 连接 WebSocket（SockJS + STOMP）并订阅某批次的进度主题。
 *
 * 握手鉴权：token 作为查询参数拼在 SockJS 连接 URL 上（?token=xxx），
 * 与 request.js 请求头用的是同一个 Sa-Token 值。
 *
 * 重连策略：本方法只做「一次连接」，不做自动重连——断线时通过
 * onError/onClose 回调通知调用方，由调用方决定重新拉取快照再重连
 * （先快照再订阅，补偿断线期间错过的消息）。
 *
 * @param {string|number} batchId 批次 ID
 * @param {string} token Sa-Token
 * @param {{ onEvent: Function, onError: Function }} callbacks
 *        onEvent(event): 收到 /topic/progress/{batchId} 的 ProgressEvent JSON
 *        onError(err):   连接出错 / 断开（STOMP 解析失败、心跳超时等）
 * @returns {{ disconnect: Function, client: Client }}
 */
export function connectWs(batchId, token, callbacks) {
  const socket = new SockJS('/ws?token=' + token)
  const client = new Client({
    webSocketFactory: () => socket,
    reconnectDelay: 0, // 关闭自动重连，重连由调用方在断线回调里主动触发
    onConnect: () => {
      client.subscribe('/topic/progress/' + batchId, (message) => {
        try {
          callbacks.onEvent && callbacks.onEvent(JSON.parse(message.body))
        } catch (e) {
          callbacks.onError && callbacks.onError(e)
        }
      })
    },
    onStompError: (frame) => {
      callbacks.onError && callbacks.onError(new Error(frame.headers['message'] || 'STOMP 错误'))
    },
    onWebSocketClose: () => {
      callbacks.onError && callbacks.onError(new Error('连接已断开'))
    }
  })
  client.activate()
  return {
    client,
    disconnect() {
      client.deactivate()
    }
  }
}
