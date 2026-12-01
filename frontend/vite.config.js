import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 独立构建：npm run build 产物在 frontend/dist，与后端 Maven 构建完全分离
// 开发模式：/api 代理到本地 Spring Boot 8806 端口
export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://localhost:8806',
        changeOrigin: true
      }
    }
  },
  build: {
    outDir: 'dist'
  }
})
