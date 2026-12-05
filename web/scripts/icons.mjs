// Draws the app's PNG icons from public/icon.svg, at the sizes an installed app needs: 192 and 512
// for Android and the manifest, 180 for an iPhone's home screen. The SVG keeps everything inside
// the central circle a maskable icon keeps, so the same image serves as maskable too.
//
// Run it after changing icon.svg: `node scripts/icons.mjs` (from web/). It uses the Playwright
// that the end-to-end test already installs; pass a browser channel (such as msedge) to use an
// installed browser instead of Playwright's own.
import { chromium } from '@playwright/test'
import { readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

const publicDir = fileURLToPath(new URL('../public/', import.meta.url))
const svg = await readFile(`${publicDir}icon.svg`, 'utf8')
const channel = process.argv[2]

const browser = await chromium.launch(channel ? { channel } : {})
for (const [size, name] of [[192, 'icon-192.png'], [512, 'icon-512.png'], [180, 'apple-touch-icon.png']]) {
  const page = await browser.newPage({ viewport: { width: size, height: size } })
  await page.setContent(`<body style="margin:0">${svg.replace('<svg ', `<svg width="${size}" height="${size}" `)}</body>`)
  await page.screenshot({ path: `${publicDir}${name}`, clip: { x: 0, y: 0, width: size, height: size } })
  await page.close()
}
await browser.close()
