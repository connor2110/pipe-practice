import { expect, test } from '@playwright/test'

// The installed app opens without a connection: once the service worker is in charge, a reload
// with the network off still draws the app, in its own typefaces.
test('the app opens offline once it has been opened once', async ({ page, context }) => {
  await page.goto('/')
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready
  })
  // The worker takes charge of the open page, and has kept the page, its files and its fonts.
  await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller !== null)).toBe(true)
  await expect.poll(() => page.evaluate(async () => {
    const names = await caches.keys()
    const kept = (await Promise.all(names.map(async (name) => (await caches.open(name)).keys()))).flat()
    return kept.map((request) => new URL(request.url).pathname)
  })).toEqual(expect.arrayContaining(['/', '/manifest.webmanifest', expect.stringMatching(/^\/assets\/fraunces-latin-400-normal-.+\.woff2$/)]))

  await context.setOffline(true)
  await page.reload()
  await expect(page.locator('#root')).not.toBeEmpty()
  await expect(page.locator('link[rel="manifest"]')).toHaveCount(1)
  // The stylesheet came from the kept copy: the body is set in the app's typeface.
  await expect.poll(() => page.evaluate(() => getComputedStyle(document.body).fontFamily)).toContain('Instrument Sans')
  await context.setOffline(false)
})
