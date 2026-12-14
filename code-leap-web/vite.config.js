import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      // 与后端 server.servlet.context-path 保持一致
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
    },
  },
})
