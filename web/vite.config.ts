import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// Vite + Vitest yapılandırması.
// Geliştirmede /api istekleri backend'e yönlendirilir: tarayıcı tek adrese (5173) konuşur, CORS gerekmez.
// Üretimde aynı işi web container'ındaki Nginx yapar (Faz 5d), böylece iki ortam aynı yolları kullanır.
export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: process.env.VITE_API_PROXY_TARGET ?? 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: false,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    restoreMocks: true,
  },
})
