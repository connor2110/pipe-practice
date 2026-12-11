import { defineConfig } from '@playwright/test'

// The landing page's demo (PLAN.md section 9, "The demo is rebuildable"): `npm run demo` walks the
// app at phone size on a fresh local stack and writes public/demo/. See demo/README.md.
export default defineConfig({
  testDir: './demo',
  retries: 0,
  reporter: 'list',
  timeout: 5 * 60_000,
  use: {
    baseURL: process.env.BIRL_URL ?? 'http://localhost:3000',
    viewport: { width: 390, height: 844 },
    colorScheme: 'light',
    locale: 'en-GB',
    timezoneId: 'Europe/London',
    video: { mode: 'on', size: { width: 390, height: 844 } },
    trace: 'off',
    actionTimeout: 15_000,
    // Another Chromium, such as Edge, where Playwright's own isn't installed.
    launchOptions: process.env.BIRL_BROWSER ? { executablePath: process.env.BIRL_BROWSER } : {},
  },
})
