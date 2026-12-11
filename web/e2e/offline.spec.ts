import { expect, test } from '@playwright/test'

// The installed app opens without a connection: once the service worker is in charge, a reload
// with the network off still draws the app, in its own typeface.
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
  })).toEqual(expect.arrayContaining(['/', '/manifest.webmanifest', expect.stringMatching(/^\/assets\/geist-latin-400-normal-.+\.woff2$/)]))

  // The landing page's demo isn't kept: fetched through the worker, it's still not in its cache.
  expect(await page.evaluate(async () => (await fetch('/demo/poster.jpg')).status)).toBe(200)
  // The worker keeps a file after answering with it; give it the time it would take.
  await page.waitForTimeout(1000)
  expect(await page.evaluate(async () => {
    const names = await caches.keys()
    const kept = (await Promise.all(names.map(async (name) => (await caches.open(name)).keys()))).flat()
    return kept.filter((request) => new URL(request.url).pathname.startsWith('/demo/')).length
  })).toBe(0)

  await context.setOffline(true)
  await page.reload()
  await expect(page.locator('#root')).not.toBeEmpty()
  await expect(page.locator('link[rel="manifest"]')).toHaveCount(1)
  // The stylesheet came from the kept copy: the body is set in the app's typeface.
  await expect.poll(() => page.evaluate(() => getComputedStyle(document.body).fontFamily)).toContain('Geist')
  await context.setOffline(false)
})
