// Birl's service worker: keeps the app itself (its page, scripts, styles, fonts and icons) so an
// installed app opens without a connection. The API is never cached here: what to play comes
// from the log, and keeping tonight's ticks while offline is the app's own job (release 2).
//
// - The page: from the network when there is one, so a new version arrives; else the last kept.
// - Built files (/assets/): their names carry a content hash, so a kept copy is always right.
// - Everything else of the app's own (icons, the manifest): kept, and refreshed in the background.
const CACHE = 'birl-app-v1'
const SHELL = ['/', '/manifest.webmanifest', '/icon.svg', '/icon-192.png', '/icon-512.png']

// On install, keep the shell and the built files the page names (its script and stylesheet),
// which the first visit loaded before this worker was in charge.
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then(async (cache) => {
    await cache.addAll(SHELL)
    const page = await (await fetch('/')).text()
    const built = [...page.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map((match) => match[1])
    await cache.addAll(built)
  }))
})

// Old versions' caches go once this one is in charge.
self.addEventListener('activate', (event) => {
  event.waitUntil(caches.keys().then((names) =>
    Promise.all(names.filter((name) => name !== CACHE).map((name) => caches.delete(name)))))
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin || url.pathname.startsWith('/api/')) {
    return
  }
  if (request.mode === 'navigate') {
    event.respondWith(fetch(request)
      .then((response) => {
        const copy = response.clone()
        caches.open(CACHE).then((cache) => cache.put('/', copy))
        return response
      })
      .catch(() => caches.match('/')))
    return
  }
  if (url.pathname.startsWith('/assets/')) {
    event.respondWith(caches.match(request).then((kept) => kept ?? fetch(request).then((response) => {
      const copy = response.clone()
      caches.open(CACHE).then((cache) => cache.put(request, copy))
      return response
    })))
    return
  }
  event.respondWith(caches.match(request).then((kept) => {
    const fresh = fetch(request).then((response) => {
      const copy = response.clone()
      caches.open(CACHE).then((cache) => cache.put(request, copy))
      return response
    })
    return kept ?? fresh
  }))
})
