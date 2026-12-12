import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from './App'
import type { Account } from './api'
import { Root } from './Root'
import { Settings } from './screens/Settings'

// Made-up accounts.
const signedOut: Account = { signInRequired: true, providers: ['google'], signedIn: false, provider: null, email: null, name: null }
const signedIn: Account = { signInRequired: true, providers: ['google'], signedIn: true, provider: 'GOOGLE',
  email: 'piper@example.com', name: 'A Piper', id: 42 }

let account: Account | 'unreachable' | 'missing'
let plans: number
let sessions: number
let requests: { method: string; path: string; headers: Record<string, string> }[]
let sharedLists: number

beforeEach(() => {
  account = signedIn
  plans = 200
  sessions = 201
  requests = []
  sharedLists = 0
  localStorage.clear()
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  window.history.replaceState(null, '', '/')
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    requests.push({ method, path, headers: (init?.headers ?? {}) as Record<string, string> })
    if (path === '/api/account' && method === 'DELETE') return new Response(null, { status: 204 })
    if (path === '/api/account') {
      if (account === 'unreachable') throw new TypeError('Failed to fetch')
      // A server from before sign-in has no /account.
      if (account === 'missing') return Response.json({ detail: 'No such page' }, { status: 404 })
      return Response.json(account)
    }
    if (path === '/api/session-plans') {
      if (plans !== 401) return Response.json([])
      // The session has gone: the server now says no one is signed in.
      account = signedOut
      return new Response(null, { status: 401 })
    }
    if (path === '/api/sessions' && method === 'POST') {
      return sessions === 201 ? Response.json({ id: 7, items: [] }, { status: 201 }) : new Response(null, { status: sessions })
    }
    if (path === '/api/sign-out') return new Response(null, { status: 204 })
    if (path === '/api/assistant/shared-lists' && method === 'DELETE') {
      const deleted = sharedLists
      sharedLists = 0
      return Response.json({ deleted })
    }
    if (path === '/api/assistant') return Response.json({ enabled: true, allowance: null, sharedLists })
    if (path === '/api/settings') {
      return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 } })
    }
    if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: null, tunes: [], fixedSets: [] })
    return Response.json([])
  }))
})

test('with sign-in on and no one signed in, the landing page comes first, with sign-in on it', async () => {
  account = signedOut
  render(<App date="2026-12-05" />)

  // The landing page (Connor, 10 Dec 2026): what Birl is, and Google's button at its top and foot.
  expect(await screen.findByRole('heading', { level: 1, name: 'Practise everything, evenly.' })).toBeInTheDocument()
  const buttons = screen.getAllByRole('link', { name: 'Continue with Google' })
  expect(buttons).toHaveLength(2)
  const google = buttons[0] as HTMLElement
  expect(google).toHaveAttribute('href', '/api/oauth2/authorization/google')
  // Google's own button: its G (no words of its own, so the link reads "Continue with Google").
  expect(google).toHaveClass('google-button')
  expect(google.querySelector('img')).toHaveAttribute('alt', '')
  expect(screen.queryByRole('link', { name: 'Continue with Apple' })).not.toBeInTheDocument()
  expect(screen.queryByRole('navigation', { name: 'Screens' })).not.toBeInTheDocument()
  // Nothing of the piper's is asked for before they sign in.
  expect(requests.map((r) => r.path)).toEqual(['/api/account'])
  // The privacy notice is a link away, before signing in.
  expect(screen.getByRole('link', { name: 'Privacy notice' })).toHaveAttribute('href', '/privacy')
})

test('at /privacy the notice shows, with nothing asked of the server; anywhere else, the app', async () => {
  account = signedOut
  window.history.replaceState(null, '', '/privacy')
  const notice = render(<Root />)
  expect(screen.getByRole('heading', { level: 1, name: 'Privacy notice' })).toBeInTheDocument()
  expect(requests).toEqual([])
  notice.unmount()

  window.history.replaceState(null, '', '/')
  const app = render(<Root />)
  expect((await screen.findAllByRole('link', { name: 'Continue with Google' }))[0]).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Privacy notice' })).not.toBeInTheDocument()
  app.unmount()

  // /about is the landing page for anyone, with nothing asked of the server; from the app,
  // its buttons go back to it.
  requests = []
  window.history.replaceState(null, '', '/about')
  const about = render(<Root />)
  expect(screen.getByRole('heading', { level: 1, name: 'Practise everything, evenly.' })).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: 'Continue with Google' })).toHaveLength(2)
  // Who it's for, with no name on it (Connor, 11 Dec 2026).
  expect(screen.getByRole('region', { name: "Who it's for" })).toHaveTextContent('Made by pipers, for pipers.')
  // The demo: not played or fetched until asked for, with the browser's controls (DESIGN.md).
  const video = document.querySelector('video')
  // WebM first, then the MP4 for browsers without WebM (older iPhones); both from npm run demo.
  expect([...document.querySelectorAll('video source')].map((s) => [s.getAttribute('src'), s.getAttribute('type')]))
    .toEqual([['/demo/birl-demo.webm', 'video/webm'], ['/demo/birl-demo.mp4', 'video/mp4']])
  expect(video).toHaveAttribute('poster', '/demo/poster.jpg')
  expect(video).toHaveAttribute('preload', 'none')
  expect(video).toHaveAttribute('controls')
  expect(video).not.toHaveAttribute('autoplay')
  expect(requests).toEqual([])
  about.unmount()
  window.history.replaceState(null, '', '/about?from=app')
  render(<Root />)
  expect(screen.getAllByRole('link', { name: 'Open Birl' })[0]).toHaveAttribute('href', '/')
  expect(screen.queryByRole('link', { name: 'Continue with Google' })).not.toBeInTheDocument()
  expect(requests).toEqual([])
})

test('a sign-in that failed brings the sign-in screen back, saying so', async () => {
  account = signedOut
  window.history.replaceState(null, '', '/?sign-in=failed')
  render(<App date="2026-12-05" />)
  expect(await screen.findByText("That didn't finish. Please try again.")).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Practise everything, evenly.' })).not.toBeInTheDocument()
})

test('the landing page offers each service the server has; with no Google, sign-in goes to the sign-in screen', async () => {
  account = { ...signedOut, providers: ['apple'] }
  render(<App date="2026-12-05" />)
  expect((await screen.findAllByRole('link', { name: 'Continue with Apple' }))[0])
    .toHaveAttribute('href', '/api/oauth2/authorization/apple')
  expect(screen.queryByRole('link', { name: 'Continue with Google' })).not.toBeInTheDocument()
  // Never "/" again, which would be this page.
  for (const link of screen.getAllByRole('link', { name: 'Sign in' })) {
    expect(link).toHaveAttribute('href', '/?sign-in')
  }
})

test('the sign-in screen comes back when there is something to say: an email with the other service', async () => {
  account = { ...signedOut, providers: ['google', 'apple'] }
  window.history.replaceState(null, '', '/?sign-in=apple')
  render(<App date="2026-12-05" />)
  expect(await screen.findByText(/That email already has a Birl account through Apple/)).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Practise everything, evenly.' })).not.toBeInTheDocument()
})

test('an email already with the other service says which to use, and offers it first', async () => {
  account = { ...signedOut, providers: ['google', 'apple'] }
  window.history.replaceState(null, '', '/?sign-in=apple')
  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('alert')).toHaveTextContent('That email already has a Birl account through Apple. Continue with Apple to use it.')
  expect(screen.getByRole('link', { name: 'Continue with Apple' })).toHaveClass('primary-button')
  expect(screen.getByRole('link', { name: 'Continue with Google' })).not.toHaveClass('primary-button')
})

test('an email already with Google puts Google first', async () => {
  account = { ...signedOut, providers: ['google', 'apple'] }
  window.history.replaceState(null, '', '/?sign-in=google')
  render(<App date="2026-12-05" />)

  await screen.findByRole('alert')
  expect(screen.getAllByRole('link', { name: /^Continue with/ }).map((link) => link.textContent))
    .toEqual(['Continue with Google', 'Continue with Apple'])
})

test('a session that has gone brings the sign-in screen back', async () => {
  plans = 401
  render(<App date="2026-12-05" />)

  expect((await screen.findAllByRole('link', { name: 'Continue with Google' }))[0]).toBeInTheDocument()
  expect(localStorage.getItem('birl.signIn')).toBe('signed-out')
})

test('offline, a piper who has signed in carries on; one who has not is told sign-in needs a connection', async () => {
  account = 'unreachable'
  localStorage.setItem('birl.signIn', 'signed-out')
  const { unmount } = render(<App date="2026-12-05" />)
  expect(await screen.findByText("Couldn't reach Birl. Signing in needs a connection the first time.")).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  unmount()

  localStorage.setItem('birl.signIn', 'signed-in')
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(screen.queryByRole('link', { name: 'Continue with Google' })).not.toBeInTheDocument()
})

test("changes carry the server's CSRF token; reads don't", async () => {
  document.cookie = 'XSRF-TOKEN=made-up-token; path=/'
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Half a minute more rest' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(requests.some((r) => r.method === 'PUT')).toBe(true))
  expect(requests.find((r) => r.method === 'PUT')?.headers['X-XSRF-TOKEN']).toBe('made-up-token')
  expect(requests.find((r) => r.path === '/api/settings' && r.method === 'GET')?.headers['X-XSRF-TOKEN']).toBeUndefined()
})

test('Settings shows who is signed in, and Sign out clears the phone and goes back to sign-in', async () => {
  const assign = vi.fn()
  vi.stubGlobal('location', { ...window.location, assign })
  localStorage.setItem('birl.recommendation', '{}')
  localStorage.setItem('other.app', 'kept')
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const row = await screen.findByRole('region', { name: 'Account' })
  expect(row).toHaveTextContent('A Piper')
  expect(row).toHaveTextContent('piper@example.com, with Google')
  await userEvent.click(within(row).getByRole('button', { name: 'Sign out' }))

  await waitFor(() => expect(assign).toHaveBeenCalledWith('/'))
  expect(requests.some((r) => r.method === 'POST' && r.path === '/api/sign-out')).toBe(true)
  expect(localStorage.getItem('birl.recommendation')).toBeNull()
  expect(localStorage.getItem('birl.signIn')).toBe('signed-out')
  expect(localStorage.getItem('other.app')).toBe('kept')
  vi.unstubAllGlobals()
})

/** An earlier night logged offline, still on the phone. */
function anUnsentNight() {
  localStorage.setItem('birl.unsent', JSON.stringify([{
    date: '2026-12-01', recommendation: { plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, items: [] },
    sessionId: null, startKey: 'made-up-key', played: [], unsent: [], unsavedSince: '2026-12-01T20:00:00Z',
  }]))
}

test("Sign out sends practice still on the phone first, and warns if it still can't be sent", async () => {
  const assign = vi.fn()
  vi.stubGlobal('location', { ...window.location, assign })
  anUnsentNight()
  sessions = 503
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const row = await screen.findByRole('region', { name: 'Account' })
  await userEvent.click(within(row).getByRole('button', { name: 'Sign out' }))
  expect(await within(row).findByText("Some practice on this phone hasn't reached Birl yet. Signing out now loses it.")).toBeInTheDocument()
  expect(requests.some((r) => r.path === '/api/sign-out')).toBe(false)
  expect(localStorage.getItem('birl.unsent')).not.toBeNull()

  // Once it can be sent, it is, and then the piper is signed out.
  sessions = 201
  await userEvent.click(within(row).getByRole('button', { name: 'Not yet' }))
  await userEvent.click(within(row).getByRole('button', { name: 'Sign out' }))
  await waitFor(() => expect(assign).toHaveBeenCalledWith('/'))
  expect(requests.filter((r) => r.method === 'POST' && r.path === '/api/sessions')).toHaveLength(2)
  vi.unstubAllGlobals()
})

test('"Sign out anyway" signs out with practice still unsent', async () => {
  const assign = vi.fn()
  vi.stubGlobal('location', { ...window.location, assign })
  anUnsentNight()
  sessions = 503
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)
  const row = await screen.findByRole('region', { name: 'Account' })
  await userEvent.click(within(row).getByRole('button', { name: 'Sign out' }))
  await userEvent.click(await within(row).findByRole('button', { name: 'Sign out anyway' }))

  await waitFor(() => expect(assign).toHaveBeenCalledWith('/'))
  expect(localStorage.getItem('birl.unsent')).toBeNull()
  vi.unstubAllGlobals()
})

test('with sign-in off the app is as before: no sign-in screen, no Account row, nothing kept about it', async () => {
  account = { signInRequired: false, providers: [], signedIn: true, provider: null, email: null, name: null }
  localStorage.setItem('birl.signIn', 'signed-out')
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(screen.queryByRole('link', { name: 'Continue with Google' })).not.toBeInTheDocument()
  expect(localStorage.getItem('birl.signIn')).toBeNull()

  render(<Settings date="2026-12-05" onClose={vi.fn()} />)
  await screen.findByRole('region', { name: 'Rest between items' })
  // On the Account tab, with sign-in off there's no Account row.
  await userEvent.click(screen.getByRole('tab', { name: 'Account' }))
  expect(screen.getByRole('tab', { name: 'Account' })).toHaveAttribute('aria-selected', 'true')
  expect(screen.queryByRole('region', { name: 'Account' })).not.toBeInTheDocument()
})

test('a server from before sign-in (no /account) gets the app as it is today', async () => {
  account = 'missing'
  render(<App date="2026-12-05" />)

  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(screen.queryByRole('link', { name: 'Continue with Google' })).not.toBeInTheDocument()
})

test("another piper signing in on the phone never gets the last piper's unsent practice", async () => {
  localStorage.setItem('birl.owner', '7')
  anUnsentNight()
  render(<App date="2026-12-05" />)

  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(localStorage.getItem('birl.unsent')).toBeNull()
  expect(localStorage.getItem('birl.owner')).toBe('42')
  expect(localStorage.getItem('birl.signIn')).toBe('signed-in')
  expect(requests.some((r) => r.method === 'POST' && r.path === '/api/sessions')).toBe(false)
})

test("the same piper, or practice from before sign-in, keeps what the phone holds", async () => {
  anUnsentNight()
  sessions = 503 // So it waits on the phone, rather than being sent at once.
  render(<App date="2026-12-05" />)

  await waitFor(() => expect(localStorage.getItem('birl.owner')).toBe('42'))
  expect(localStorage.getItem('birl.unsent')).not.toBeNull()
})

test('a server without /account, even after the phone stored "signed-out", opens as before', async () => {
  account = 'missing'
  localStorage.setItem('birl.signIn', 'signed-out')
  render(<App date="2026-12-05" />)

  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(screen.queryByText(/Signing in needs a connection/)).not.toBeInTheDocument()
  expect(localStorage.getItem('birl.signIn')).toBeNull()
})

test("the same account keeps what the phone holds even with a new email, and two pipers without one stay apart", async () => {
  // A piper's email changes: still their account, so their unsent night stays.
  localStorage.setItem('birl.owner', '42')
  anUnsentNight()
  sessions = 503
  account = { ...signedIn, email: 'new-address@example.com' }
  const { unmount } = render(<App date="2026-12-05" />)
  await waitFor(() => expect(requests.some((r) => r.path === '/api/session-plans')).toBe(true))
  expect(localStorage.getItem('birl.unsent')).not.toBeNull()
  unmount()

  // Another piper, with no email either: a different account, so the night goes.
  account = { ...signedIn, email: null, id: 43 }
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(localStorage.getItem('birl.owner')).toBe('43'))
  expect(localStorage.getItem('birl.unsent')).toBeNull()
})

test('a piper who shared tune lists can delete them from Settings; with none shared, no link', async () => {
  sharedLists = 2
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const row = await screen.findByRole('region', { name: 'Account' })
  await userEvent.click(await within(row).findByRole('button', { name: "Delete the tune lists I've shared (2)" }))

  expect(await within(row).findByText('Your shared tune lists are deleted.')).toBeInTheDocument()
  expect(requests.some((r) => r.method === 'DELETE' && r.path === '/api/assistant/shared-lists')).toBe(true)
})

test('with no tune lists shared, Settings offers nothing to delete', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const row = await screen.findByRole('region', { name: 'Account' })
  await waitFor(() => expect(requests.some((r) => r.path === '/api/assistant')).toBe(true))
  expect(within(row).queryByRole('button', { name: /Delete the tune list/ })).not.toBeInTheDocument()
})

test('Settings offers the piper their data, and deleting the account asks first, offering the download', async () => {
  const assign = vi.fn()
  vi.stubGlobal('location', { ...window.location, assign })
  localStorage.setItem('birl.recommendation', '{}')
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const row = await screen.findByRole('region', { name: 'Account' })
  expect(within(row).getByRole('link', { name: 'Download my data' })).toHaveAttribute('href', '/api/account/data')
  expect(within(row).getByRole('link', { name: 'Read the privacy notice' })).toHaveAttribute('href', '/privacy')
  expect(within(row).getByRole('link', { name: 'Read about Birl' })).toHaveAttribute('href', '/about?from=app')
  // Builder note 60: one action a row, its words on the left and one button on the right.
  const rows: [string, string][] = [['Download my data', 'Download my data'], ['Privacy notice', 'Read the privacy notice'],
    ['About Birl', 'Read about Birl'], ['Delete my account', 'Delete my account']]
  for (const [words, name] of rows) {
    const item = within(row).getByText(words, { selector: '.action-words > span' }).closest('li')
    expect(item).not.toBeNull()
    const tappable = item?.querySelectorAll('a, button') ?? []
    expect(tappable).toHaveLength(1)
    expect(tappable[0]).toHaveAccessibleName(name)
  }
  await userEvent.click(within(row).getByRole('button', { name: 'Delete my account' }))

  const sheet = screen.getByRole('dialog', { name: 'Delete your account?' })
  expect(sheet).toHaveTextContent("Everything is removed from Birl's servers and from this phone")
  expect(within(sheet).getByRole('link', { name: 'Download my data first' })).toHaveClass('primary-button')
  // Cancel deletes nothing.
  await userEvent.click(within(sheet).getByRole('button', { name: 'Cancel' }))
  expect(requests.some((r) => r.method === 'DELETE')).toBe(false)

  await userEvent.click(within(row).getByRole('button', { name: 'Delete my account' }))
  await userEvent.click(within(screen.getByRole('dialog', { name: 'Delete your account?' })).getByRole('button', { name: 'Delete account' }))
  await waitFor(() => expect(assign).toHaveBeenCalledWith('/'))
  expect(requests.some((r) => r.method === 'DELETE' && r.path === '/api/account')).toBe(true)
  expect(localStorage.getItem('birl.recommendation')).toBeNull()
  vi.unstubAllGlobals()
})
