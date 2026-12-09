import { App } from './App'
import { Privacy } from './screens/Privacy'

/** What the page shows: the privacy notice at /privacy (readable without signing in), else the app. */
export function Root() {
  return window.location.pathname === '/privacy' ? <Privacy /> : <App />
}
