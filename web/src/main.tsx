import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
// Geist, the one typeface (DESIGN.md; Connor, 5 Dec 2026), served with the app so it works offline.
import '@fontsource/geist/400.css'
import '@fontsource/geist/500.css'
import '@fontsource/geist/600.css'
import '@fontsource/geist/700.css'
import './styles.css'
import './screens.css'
import { App } from './App'
import { Privacy } from './screens/Privacy'

const root = document.getElementById('root')
if (root === null) {
  throw new Error('index.html has no #root to draw the app in')
}
createRoot(root).render(
  <StrictMode>
    {/* The privacy notice is its own page, readable without signing in. */}
    {window.location.pathname === '/privacy' ? <Privacy /> : <App />}
  </StrictMode>,
)

// The service worker keeps the app itself, so an installed app opens without a connection.
// Not in development, where it would serve stale files.
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      // Without it the app still works; it just needs a connection to open.
    })
  })
}
