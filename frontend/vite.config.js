import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { VitePWA } from 'vite-plugin-pwa'

// 独立构建：npm run build 产物在 frontend/dist，与后端 Maven 构建完全分离
// 开发模式：/api 代理到本地 Spring Boot 8806 端口
export default defineConfig({
  plugins: [
    vue(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['icons/apple-touch-icon.png'],
      manifest: {
        name: 'stock-watcher 智能盯盘',
        short_name: '盯盘',
        description: 'A股智能盯盘与三阶段量化选股',
        theme_color: '#14274e',
        background_color: '#14274e',
        display: 'standalone',
        orientation: 'portrait',
        icons: [
          { src: '/icons/pwa-192.png', sizes: '192x192', type: 'image/png' },
          { src: '/icons/pwa-512.png', sizes: '512x512', type: 'image/png' },
          { src: '/icons/pwa-512.png', sizes: '512x512', type: 'image/png', purpose: 'any maskable' }
        ]
      }
    })
  ],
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
