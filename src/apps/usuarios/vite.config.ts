import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// Los servicios no tienen CORS: en local, Vite reenvía cada ruta al servicio que la atiende.
// Los puertos son los de docs/07-devops/probar-flujo-usuario-en-local.md.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api/v1/reservations': 'http://localhost:8081',
      '/api/v1/availability': 'http://localhost:8082',
      '/api/v1/rides': 'http://localhost:8083',
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
  },
})
