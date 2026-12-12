import { App } from './App'
import { Landing } from './screens/Landing'
import { Privacy } from './screens/Privacy'
import { WhatsNew } from './screens/WhatsNew'

/**
 * What the page shows: the privacy notice at /privacy, what's new at /whats-new and the landing page
 * at /about, all readable without signing in and without asking the server anything; else the app.
 */
export function Root() {
  switch (window.location.pathname) {
    case '/privacy':
      return <Privacy />
    case '/whats-new':
      return <WhatsNew />
    case '/about':
      return <Landing signedIn={new URLSearchParams(window.location.search).get('from') === 'app'} />
    default:
      return <App />
  }
}
