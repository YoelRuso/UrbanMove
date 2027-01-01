import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const port = { port: 5174, strictPort: true }

export default defineConfig({
  plugins: [react()],
  server: port,
  preview: port,
  test: { environment: 'jsdom', setupFiles: './src/test/setup.ts' },
})
