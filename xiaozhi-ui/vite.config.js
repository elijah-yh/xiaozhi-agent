import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    port: 5173,
    open: true,
    proxy: {
      '/xiaozhi': {
        target: 'http://localhost:8080',
        changeOrigin: true
      }
    }
  }
})
