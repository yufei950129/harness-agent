import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5173,
    // 允许通过临时公网隧道域名的子域名访问开发服务器
    allowedHosts: [
      '.ngrok-free.dev',
      '.loca.lt',
      '.serveousercontent.com',
      '.pinggy-free.link',
      '.free.pinggy.net',
      '.tunnelmole.net',
      '.lhr.life',
    ],
    proxy: {
      // 开发环境把 /api 代理到 Spring Boot 后端
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/browser': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/cool': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/loleaflet': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/lool': { target: 'http://127.0.0.1:9980', ws: true, changeOrigin: false },
      '/hosting': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/opentalking': {
        target: 'http://127.0.0.1:8210',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/opentalking/, ''),
      },
    },
  },
  preview: {
    port: 5175,
    host: '127.0.0.1',
    allowedHosts: [
      '.ngrok-free.dev',
      '.loca.lt',
      '.serveousercontent.com',
      '.pinggy-free.link',
      '.free.pinggy.net',
      '.tunnelmole.net',
      '.trycloudflare.com',
      '.lhr.life',
    ],
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/browser': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/cool': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/loleaflet': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/lool': { target: 'http://127.0.0.1:9980', ws: true, changeOrigin: false },
      '/hosting': { target: 'http://127.0.0.1:9980', changeOrigin: false },
      '/opentalking': {
        target: 'http://127.0.0.1:8210',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/opentalking/, ''),
      },
    },
  },
})
