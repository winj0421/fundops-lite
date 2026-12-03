import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// 后端 Spring Boot 默认地址
const BACKEND = 'http://localhost:8080'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5173,
    open: true,
    proxy: {
      // 业务接口
      '/api': {
        target: BACKEND,
        changeOrigin: true
      },
      // Actuator 健康检查 / Prometheus 指标
      '/actuator': {
        target: BACKEND,
        changeOrigin: true
      }
    }
  }
})
