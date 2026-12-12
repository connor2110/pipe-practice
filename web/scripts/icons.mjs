// Draws the app's PNG icons, at the sizes an installed app needs: 192 and 512 for Android and the
// manifest, 180 for an iPhone's home screen.
// - From public/icon.svg, the square: the maskable icons, which a phone cuts to its own shape (the
//   SVG keeps everything inside the central circle a maskable icon keeps), and the iPhone's, which
//   it rounds itself and would show see-through corners on as black.
// - From public/icon-round.svg, the circle (builder note 58): the "any" icons, shown as drawn on a
//   Windows or Mac desktop, so their corners are see-through.
//
// Run it after changing either SVG: `node scripts/icons.mjs` (from web/). It uses the Playwright
// that the end-to-end test already installs; pass a browser channel (such as msedge) to use an
// installed browser instead of Playwright's own.
import { chromium } from '@playwright/test'
import { readFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

const publicDir = fileURLToPath(new URL('../public/', import.meta.url))
const square = await readFile(`${publicDir}icon.svg`, 'utf8')
const round = await readFile(`${publicDir}icon-round.svg`, 'utf8')
const channel = process.argv[2]

const browser = await chromium.launch(channel ? { channel } : {})
for (const [svg, size, name, seeThrough] of [
  [square, 192, 'icon-192.png', false], [square, 512, 'icon-512.png', false], [square, 180, 'apple-touch-icon.png', false],
  [round, 192, 'icon-round-192.png', true], [round, 512, 'icon-round-512.png', true],
]) {
  const page = await browser.newPage({ viewport: { width: size, height: size } })
  await page.setContent(`<body style="margin:0">${svg.replace('<svg ', `<svg width="${size}" height="${size}" `)}</body>`)
  await page.screenshot({ path: `${publicDir}${name}`, clip: { x: 0, y: 0, width: size, height: size },
    omitBackground: seeThrough })
  await page.close()
}
await browser.close()
