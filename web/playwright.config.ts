import { defineConfig, devices } from '@playwright/test'

// End-to-end: the real app, API and database, as Docker Compose runs them (CI's image job).
export default defineConfig({
  testDir: './e2e',
  retries: 0,
  reporter: 'list',
  use: {
    baseURL: process.env.BIRL_URL ?? 'http://localhost:3000',
    trace: 'off',
  },
  projects: [{ name: 'phone', use: { ...devices['Pixel 7'] } }],
})
