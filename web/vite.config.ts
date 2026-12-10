/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import pkg from './package.json' with { type: 'json' }

// In development the API runs on :8080; the app calls it under /api.
export default defineConfig({
  plugins: [react()],
  // The version Settings shows, from package.json.
  define: { __APP_VERSION__: JSON.stringify(pkg.version) },
  server: {
    // The app's folder, and docs/ beyond it, where a test reads the privacy notice the app keeps a copy
    // of. The folder, not the one file: Vite's check of a single file failed on Windows (it held on Linux).
    fs: { allow: ['.', '../docs'] },
    proxy: {
      '/api': { target: 'http://localhost:8080', rewrite: (path) => path.replace(/^\/api/, '') },
    },
  },
  test: {
    // The end-to-end tests in e2e/ run with Playwright against the whole stack, not here.
    include: ['src/**/*.test.{ts,tsx}'],
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test-setup.ts'],
  },
})
