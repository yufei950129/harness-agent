import { fileURLToPath, URL } from 'node:url'
import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

export default defineConfig({
  base: '/h5/',
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    port: 5174,
    host: '0.0.0.0',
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
  preview: {
    port: 5176,
    host: '0.0.0.0',
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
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
