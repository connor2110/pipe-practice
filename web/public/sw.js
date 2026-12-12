// Birl's service worker: keeps the app itself (its page, scripts, styles, fonts and icons) so an
// installed app opens without a connection. The API is never cached here: what to play comes
// from the log, and keeping tonight's ticks while offline is the app's own job (release 2).
//
// - The page: from the network when there is one, so a new version arrives; else the last kept.
// - Built files (/assets/): their names carry a content hash, so a kept copy is always right.
//   Whenever a page is kept, the built files it needs (its script, its stylesheet and the fonts
//   that names) are kept with it, and those an earlier version needed are let go.
// - Everything else of the app's own (icons, the manifest): kept, and refreshed in the background.
//
// Only a good answer is kept: an error (a 404 mid-deploy, a proxy's 502) is passed on once, never
// kept, so it can't stand in for the real file later.
// Stamped with each build's own version (vite.config.ts), so every release's worker is new: the
// browser installs it, it waits, and the app offers "A new version of Birl is ready".
const VERSION = '__BIRL_BUILD__'
const CACHE = `birl-app-${VERSION}`
const SHELL = ['/', '/manifest.webmanifest', '/icon.svg', '/icon-192.png', '/icon-512.png', '/icon-round.svg',
  '/icon-round-192.png', '/icon-round-512.png']
// A kept file answers whatever headers the request carries: a module script asks with an Origin
// header, and a server that answers "Vary: Origin" would otherwise never match the kept copy.
const MATCH = { ignoreVary: true }

/** Whether a response is a good answer from this site, fit to keep. */
function keepable(response) {
  return response.ok && response.type === 'basic'
}

/** Keeps a good answer; anything else is only passed on. */
function keep(request, response) {
  if (keepable(response)) {
    const copy = response.clone()
    caches.open(CACHE).then((cache) => cache.put(request, copy)).catch(() => {})
  }
  return response
}

/** A kept file, or fetched now (and kept); undefined if neither works. */
async function text(cache, path) {
  const kept = await cache.match(path, MATCH)
  if (kept) return kept.text()
  const response = await fetch(path)
  if (!keepable(response)) return undefined
  await cache.put(path, response.clone())
  return response.text()
}

/**
 * Keeps the built files a page needs: the script and stylesheet it names, and the fonts each
 * stylesheet names (woff2 only: every browser that can install the app reads it). Lets go of any
 * other built file, which an earlier version needed, so the cache doesn't grow with each release.
 */
async function keepBuilt(cache, page) {
  const named = (source, pattern) => [...source.matchAll(pattern)].map((match) => match[1])
  const built = named(page, /(?:src|href)="(\/assets\/[^"]+)"/g)
  const fonts = []
  for (const path of built.filter((path) => path.endsWith('.css'))) {
    const css = await text(cache, path)
    if (css !== undefined) fonts.push(...named(css, /url\((\/assets\/[^)"']+\.woff2)\)/g))
  }
  const wanted = new Set([...built, ...fonts])
  const kept = new Set((await cache.keys()).map((request) => new URL(request.url).pathname))
  await cache.addAll([...wanted].filter((path) => !kept.has(path)))
  await Promise.all([...kept].filter((path) => path.startsWith('/assets/') && !wanted.has(path))
    .map((path) => cache.delete(path)))
}

// On install, keep the shell and the built files the page needs, which the first visit loaded
// before this worker was in charge.
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then(async (cache) => {
    await cache.addAll(SHELL.map((path) => new Request(path, { cache: 'reload' })))
    await keepBuilt(cache, await (await cache.match('/', MATCH)).text())
  }))
})

// Once in charge: old versions' caches go, and the pages already open are looked after from now
// on, so the files they ask for next are kept too.
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys()
    .then((names) => Promise.all(names.filter((name) => name !== CACHE).map((name) => caches.delete(name))))
    .then(() => self.clients.claim()))
})

// "Update now": the waiting worker takes charge; the app reloads once it has. Never by itself,
// so a session being played is never interrupted.
self.addEventListener('message', (event) => {
  if (event.data?.type === 'SKIP_WAITING') self.skipWaiting()
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  // The landing page's demo is left to the network: a video is fetched in ranges, which can't be
  // kept, and a kept copy would go on showing an old demo after a new one is out.
  if (request.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')
      || url.pathname.startsWith('/demo/')) {
    return
  }
  if (request.mode === 'navigate') {
    event.respondWith(fetch(request)
      .then((response) => {
        if (keepable(response)) {
          const copy = response.clone()
          // A new page (a new release) brings its built files with it, and lets the old ones go.
          event.waitUntil(caches.open(CACHE).then(async (cache) => {
            const page = await copy.clone().text()
            await cache.put('/', copy)
            await keepBuilt(cache, page)
          }).catch(() => {}))
        }
        return response
      })
      .catch(() => caches.match('/', MATCH)))
    return
  }
  if (url.pathname.startsWith('/assets/')) {
    event.respondWith(caches.match(request, MATCH).then((kept) => kept ?? fetch(request).then((response) => keep(request, response))))
    return
  }
  event.respondWith(caches.match(request, MATCH).then((kept) => {
    const fresh = fetch(request).then((response) => keep(request, response))
    if (kept) {
      event.waitUntil(fresh.catch(() => {}))
      return kept
    }
    return fresh
  }))
})
