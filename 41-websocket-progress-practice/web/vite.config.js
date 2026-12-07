import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      // 前端 /api 请求代理到 SpringBoot 后端，避免跨域
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      // WebSocket（SockJS）端点代理，ws:true 支持协议升级
      '/ws': {
        target: 'http://localhost:8080',
        ws: true,
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: 'dist'
  }
})
