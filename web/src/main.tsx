import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
// The two typefaces, served with the app so it works offline.
import '@fontsource/fraunces/400.css'
import '@fontsource/fraunces/500.css'
import '@fontsource/instrument-sans/400.css'
import '@fontsource/instrument-sans/500.css'
import '@fontsource/instrument-sans/600.css'
import './styles.css'
import './screens.css'
import { App } from './App'

const root = document.getElementById('root')
if (root === null) {
  throw new Error('index.html has no #root to draw the app in')
}
createRoot(root).render(
  <StrictMode>
    <App />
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
