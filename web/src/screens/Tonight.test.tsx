import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import { Tonight } from './Tonight'
import type { Progress, Recommendation } from '../api'

// Made-up answers from the API: an MSR and a piobaireachd.
const recommendation: Recommendation = {
  plan: { id: 1, name: 'Plan A' },
  lengthSeconds: 1800,
  totalSeconds: 645,
  items: [
    {
      kind: 'FORMAT', format: 'msr', type: null, fixedSetId: null, name: 'MSR', lengthSeconds: 225,
      tunes: [
        { id: 1, name: '2/4 March A', type: 'MARCH_2_4', lengthSeconds: 110 },
        { id: 3, name: 'Strathspey A', type: 'STRATHSPEY', lengthSeconds: 65 },
        { id: 5, name: 'Reel A', type: 'REEL', lengthSeconds: 50 },
      ],
    },
    {
      kind: 'TYPE', format: null, type: 'PIOBAIREACHD', fixedSetId: null, name: 'Piobaireachd', lengthSeconds: 420,
      tunes: [{ id: 7, name: 'Piobaireachd A', type: 'PIOBAIREACHD', lengthSeconds: 420 }],
    },
  ],
  notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null,
  streaks: { current: 2, longest: 5 },
}

const progressAfter: Progress = {
  streaks: { current: 3, longest: 5 }, nextPlan: { id: 2, name: 'Plan B' }, tunes: [], fixedSets: [],
}

/** Every call the app made: method and path. */
let calls: string[]
/** Tonight's sessions as the log has them. */
let loggedTonight: unknown[]
/** If set, the answer about tonight's sessions waits for this. */
let sessionsAnswer: Promise<void> | null
/** How many of the next session starts fail, as the network or the server might. */
let failingStarts: number
/** Whether writes of ticks fail. */
let failingTicks: boolean
/** If set, writes of ticks are refused with this status and sentence instead. */
let refusingTicks: { status: number; detail: string } | null

beforeEach(() => {
  calls = []
  loggedTonight = []
  sessionsAnswer = null
  failingStarts = 0
  failingTicks = false
  refusingTicks = null
  localStorage.clear()
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    calls.push(`${init?.method ?? 'GET'} ${path}${init?.body && init.method === 'PATCH' ? ` ${String(init.body)}` : ''}`)
    if (path === '/api/sessions/recommend') return Response.json(recommendation)
    if (path.startsWith('/api/sessions?')) {
      await sessionsAnswer
      return Response.json(loggedTonight)
    }
    if (path === '/api/sessions' && failingStarts > 0) {
      failingStarts--
      return Response.json({ detail: 'The server is busy' }, { status: 503 })
    }
    if (path === '/api/sessions') {
      // The log echoes what it was given, as the API does.
      const body = JSON.parse(String(init?.body)) as { date: string; items: unknown[] }
      return Response.json({ id: 42, date: body.date, items: body.items }, { status: 201 })
    }
    if (path.startsWith('/api/sessions/42/') && refusingTicks !== null) {
      return Response.json({ detail: refusingTicks.detail }, { status: refusingTicks.status })
    }
    if (path.startsWith('/api/sessions/42/') && failingTicks) {
      return Response.json({ detail: 'The server is busy' }, { status: 503 })
    }
    if (path.startsWith('/api/sessions/42/')) return Response.json({ id: 42 })
    if (path.startsWith('/api/progress')) return Response.json(progressAfter)
    if (path === '/api/tune-types') return Response.json([])
    throw new Error(`Unexpected call to ${path}`)
  }))
})

const writes = () => calls.filter((call) => !call.startsWith('GET') && !call.includes('/recommend'))

test('opened with a length and plan the assistant proposed, Tonight asks the engine for those, and keeps nothing for offline', async () => {
  render(<Tonight date="2026-12-05" onFocus={vi.fn()} asked={{ minutes: 25, planId: 3 }} />)
  expect(await screen.findByRole('button', { name: 'Start playing' })).toBeInTheDocument()

  const bodies = (fetch as unknown as { mock: { calls: [string, RequestInit | undefined][] } }).mock.calls
    .filter(([path]) => path === '/api/sessions/recommend')
    .map(([, init]) => JSON.parse(String(init?.body)) as { minutes?: number; sessionPlanId?: number })
  expect(bodies[0]).toEqual({ date: '2026-12-05', minutes: 25, sessionPlanId: 3 })
  // Only the usual session is kept for opening offline.
  expect(localStorage.getItem('birl.recommendation')).toBeNull()
})

test('ticking a tune logs it at once, starting the session first', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))

  expect(screen.getByRole('button', { name: 'Strathspey A: played' })).toHaveAttribute('aria-pressed', 'true')
  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
  ]))
})

test('playing through the session: played, skipped, then done for tonight', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  // The playing screen, with the tabs out of the way.
  const now = screen.getByRole('region', { name: 'Now playing' })
  expect(within(now).getByText('Now playing')).toBeInTheDocument()
  expect(within(now).getByText('2/4 March A')).toBeInTheDocument()
  expect(screen.queryByRole('navigation', { name: 'Screens' })).not.toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  expect(within(screen.getByRole('region', { name: 'Now playing' })).getByText('Piobaireachd A')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  expect(screen.getByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(screen.getByText('3 of 4')).toBeInTheDocument()
  expect(screen.getByText('3:45')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'MSR: played. Tap to change' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Piobaireachd: skipped. Tap to change' })).toBeInTheDocument()
  // Once the ticks are logged, the streak includes tonight and the next plan shows.
  expect(await screen.findByText('Next time: Plan B')).toBeInTheDocument()
  expect(screen.getByText('3')).toBeInTheDocument()
  expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/0 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ])
})

test('part played: the piper ticks just the tunes they played', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  await userEvent.click(screen.getByRole('button', { name: 'Part played' }))
  await userEvent.click(screen.getByRole('button', { name: '2/4 March A: not played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Next item' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  expect(screen.getByRole('button', { name: 'MSR: part played. Tap to change' })).toHaveTextContent(
    'Played 2/4 March A; not Strathspey A, Reel A')
})

test('a correction at the end goes straight to the log', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  await userEvent.click(screen.getByRole('button', { name: 'Piobaireachd: skipped. Tap to change' }))
  const sheet = screen.getByRole('dialog', { name: 'Piobaireachd' })
  expect(within(sheet).getByRole('status')).toHaveTextContent('Logged as not played.')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Played' }))
  expect(within(sheet).getByRole('status')).toHaveTextContent('Logged as played.')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Done' }))

  expect(screen.getByRole('button', { name: 'Piobaireachd: played. Tap to change' })).toBeInTheDocument()
  await waitFor(() => expect(writes()).toContain('PATCH /api/sessions/42/items/1/tunes/0 {"played":true}'))
  await userEvent.click(screen.getByRole('button', { name: 'Done' }))
  expect(screen.getByRole('navigation', { name: 'Screens' })).toBeInTheDocument()
})

test('a correction can mark part of an item, tune by tune', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  await userEvent.click(screen.getByRole('button', { name: 'MSR: played. Tap to change' }))
  const sheet = screen.getByRole('dialog', { name: 'MSR' })
  await userEvent.click(within(sheet).getByRole('button', { name: 'Reel A: played' }))
  expect(within(sheet).getByRole('status')).toHaveTextContent('Logged as part played')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Done' }))

  expect(screen.getByRole('button', { name: 'MSR: part played. Tap to change' })).toBeInTheDocument()
  expect(screen.getByText(/Played 2\/4 March A, Strathspey A; not Reel A/)).toBeInTheDocument()
  await waitFor(() => expect(writes()).toContain('PATCH /api/sessions/42/items/0/tunes/2 {"played":false}'))
})

test("another tab and back keeps tonight's session: no second session is logged", async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))

  await userEvent.click(screen.getByRole('button', { name: 'Progress' }))
  await userEvent.click(screen.getByRole('button', { name: 'Tonight' }))
  expect(screen.getByRole('button', { name: 'Strathspey A: played' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
})

test('after a reload, tonight carries on with the same session', async () => {
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  first.unmount()

  render(<App date="2026-12-05" />)
  expect(await screen.findByRole('button', { name: 'Strathspey A: played' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
  // Tonight's recommendation isn't asked for again: tonight's plan has moved on in the rotation.
  // (The next night's is asked for too, kept for opening offline.)
  const asked = (fetch as unknown as { mock: { calls: [string, RequestInit | undefined][] } }).mock.calls
    .filter(([path]) => path === '/api/sessions/recommend')
    .map(([, init]) => (JSON.parse(String(init?.body)) as { date: string }).date)
  expect(asked.filter((date) => date === '2026-12-05')).toHaveLength(1)
})

test("if the session can't be started, the next tick tries again", async () => {
  failingStarts = 1
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  // The first tick, which never reached the log, goes with the second.
  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
  await waitFor(() => expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument())
})

test("a tick whose write failed is sent again with the next, and the warning stays until it is", async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: '2/4 March A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  failingTicks = true
  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()

  failingTicks = false
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/0 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
  await waitFor(() => expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument())
})

test("the end of the session shows no streak when tonight didn't all reach the log", async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  const progressAsked = () => calls.filter((call) => call.startsWith('GET /api/progress')).length
  const before = progressAsked()
  failingTicks = true
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  expect(screen.getByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()
  expect(screen.queryByText('3')).not.toBeInTheDocument()
  // The end of the session doesn't ask for progress while tonight isn't all in the log.
  expect(progressAsked()).toBe(before)
})

test("a tick that failed before a reload is sent again after it", async () => {
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  failingTicks = true
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()
  first.unmount()

  failingTicks = false
  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('button', { name: 'Reel A: played' })).toBeInTheDocument()
  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
  expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument()
})

test('with no session under way, coming back to Tonight loads it afresh', async () => {
  render(<App date="2026-12-05" />)
  await screen.findByRole('button', { name: 'Start playing' })

  await userEvent.click(screen.getByRole('button', { name: 'Progress' }))
  await userEvent.click(screen.getByRole('button', { name: 'Tonight' }))

  await waitFor(() => expect(calls.filter((call) => call.includes('/recommend'))).toHaveLength(2))
})

test('after a reload mid-session, Tonight carries on rather than saying it’s done for tonight', async () => {
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  first.unmount()
  // The log now has a tune played tonight.
  loggedTonight = [{ id: 42, date: '2026-12-05', items: [{ fixedSetId: null, tunes: [{ tuneId: 3, played: true }] }] }]

  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('button', { name: 'Strathspey A: played' })).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Done for tonight' })).not.toBeInTheDocument()
})

test('Tonight waits to know what was played tonight before offering a session to start', async () => {
  let answer = () => {}
  sessionsAnswer = new Promise((resolve) => { answer = resolve })
  loggedTonight = [{ id: 41, date: '2026-12-05', items: [{ fixedSetId: null, tunes: [{ tuneId: 3, played: true }] }] }]
  render(<App date="2026-12-05" />)

  // The recommendation is in, but nothing can be started until tonight's sessions are known.
  await waitFor(() => expect(calls.some((call) => call.includes('/recommend'))).toBe(true))
  expect(screen.queryByRole('button', { name: 'Start playing' })).not.toBeInTheDocument()
  answer()

  expect(await screen.findByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(writes()).toEqual([])
})

test('in the correction sheet, focus stays on the tick just pressed; "None of it" and "All three" work', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  await userEvent.click(screen.getByRole('button', { name: 'MSR: played. Tap to change' }))
  const sheet = screen.getByRole('dialog', { name: 'MSR' })
  const reel = within(sheet).getByRole('button', { name: 'Reel A: played' })
  reel.focus()
  await userEvent.keyboard(' ')
  await waitFor(() => expect(writes()).toContain('PATCH /api/sessions/42/items/0/tunes/2 {"played":false}'))
  expect(within(sheet).getByRole('button', { name: 'Reel A: not played' })).toHaveFocus()

  await userEvent.click(within(sheet).getByRole('button', { name: 'None of it' }))
  expect(within(sheet).getByRole('status')).toHaveTextContent('Logged as not played.')
  await userEvent.click(within(sheet).getByRole('button', { name: 'All three' }))
  expect(within(sheet).getByRole('status')).toHaveTextContent('Logged as played.')
})

/** Takes the phone off or back on line, as the browser reports it. */
function goOnline(online: boolean) {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(online)
  window.dispatchEvent(new Event(online ? 'online' : 'offline'))
}

afterEach(() => vi.restoreAllMocks())

const stored = () => JSON.parse(localStorage.getItem('birl.tonight') ?? 'null') as
  { date: string; sessionId: number | null; unsavedSince: string | null } | null

test('offline: a grey block at the top of Tonight, then briefly "Back online" when it comes back', async () => {
  render(<App date="2026-12-05" />)
  await screen.findByRole('button', { name: 'Strathspey A: not played' })
  act(() => goOnline(false))
  // Waited for, not checked at once: under load the phone's offline state can land a moment later
  // (this failed once in CI, 8 Dec 2026, as the mid-session test below once did).
  expect(await screen.findByRole('region', { name: 'Offline' })).toBeInTheDocument()
  expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument()

  act(() => goOnline(true))
  await waitFor(() => expect(screen.queryByRole('region', { name: 'Offline' })).not.toBeInTheDocument())
  expect(await screen.findByRole('status')).toHaveTextContent('Back online. Everything is saved.')
})

test('offline mid-session: no block and no error, the ticks kept on the phone and sent when back online', async () => {
  render(<App date="2026-12-05" />)
  await screen.findByRole('button', { name: 'Strathspey A: not played' })
  act(() => goOnline(false))
  failingStarts = 1
  // Waited for, not checked at once: under load the phone's offline state can land a moment later
  // (the occasional failure of this test).
  expect(await screen.findByRole('region', { name: 'Offline' })).toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toEqual(['POST /api/sessions']))
  expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument()
  // Nothing at the top mid-session (DESIGN.md): the piper carries on.
  expect(screen.queryByRole('region', { name: 'Offline' })).not.toBeInTheDocument()
  // Kept on the phone, though the log hasn't got the session yet.
  await waitFor(() => expect(stored()).toMatchObject({ date: '2026-12-05', sessionId: null }))
  expect(stored()?.unsavedSince).not.toBeNull()

  act(() => goOnline(true))
  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
  ]))
  await waitFor(() => expect(stored()).toMatchObject({ sessionId: 42, unsavedSince: null }))
})

test('a session started offline survives the app being closed, and is sent when it opens again', async () => {
  failingStarts = 1
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(stored()).toMatchObject({ sessionId: null }))
  first.unmount()

  render(<App date="2026-12-05" />)
  expect(await screen.findByRole('button', { name: 'Strathspey A: played' })).toBeInTheDocument()
  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
  ]))
})

/** An earlier night's session, as the phone kept it, never sent. */
function leftFrom(date: string, sessionId: number | null, daysAgo: number) {
  localStorage.setItem('birl.tonight', JSON.stringify({
    date, recommendation, sessionId,
    played: [[true, true, false], [false]], unsent: [], itemsUnsent: sessionId !== null,
    unsavedSince: new Date(Date.now() - daysAgo * 86_400_000).toISOString(),
  }))
}

test("an earlier night's unsent session is sent, whole, when the app opens", async () => {
  leftFrom('2026-12-01', null, 4)
  render(<App date="2026-12-05" />)

  await waitFor(() => expect(writes()).toEqual(['POST /api/sessions']))
  await waitFor(() => expect(localStorage.getItem('birl.unsent')).toBeNull())
  expect(stored()).toBeNull()
  const start = (fetch as unknown as { mock: { calls: [string, RequestInit][] } }).mock.calls
    .find(([path, init]) => path === '/api/sessions' && init.method === 'POST')
  expect(JSON.parse(String(start?.[1].body))).toMatchObject({
    date: '2026-12-01', lengthMinutes: 30, sessionPlanId: 1,
    items: [
      { fixedSetId: null, tunes: [{ tuneId: 1, played: true }, { tuneId: 3, played: true }, { tuneId: 5, played: false }] },
      { fixedSetId: null, tunes: [{ tuneId: 7, played: false }] },
    ],
  })
  expect(screen.queryByText(/Not saved for/)).not.toBeInTheDocument()
})

test("an earlier night's session already in the log has its ticks sent as its items", async () => {
  leftFrom('2026-12-01', 42, 1)
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(writes()).toEqual(['PUT /api/sessions/42/items']))
  await waitFor(() => expect(localStorage.getItem('birl.unsent')).toBeNull())
})

test('practice unsaved for 3 days shows a gold tag, and is sent once the phone is back online', async () => {
  leftFrom('2026-12-01', null, 4)
  failingStarts = 1
  render(<App date="2026-12-05" />)

  expect(await screen.findByText('Not saved for 4 days')).toHaveClass('tag-gold')
  expect(screen.getByText(/Open Birl somewhere with a signal/)).toBeInTheDocument()

  act(() => goOnline(true))
  await waitFor(() => expect(writes()).toEqual(['POST /api/sessions', 'POST /api/sessions']))
  await waitFor(() => expect(screen.queryByText(/Not saved for/)).not.toBeInTheDocument())
})

test("starting tonight doesn't lose an earlier night that is still waiting to be sent", async () => {
  leftFrom('2026-12-01', null, 1)
  failingStarts = 1
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(writes()).toEqual(['POST /api/sessions']))

  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(stored()).toMatchObject({ date: '2026-12-05', sessionId: 42 }))
  const left = JSON.parse(localStorage.getItem('birl.unsent') ?? '[]') as { date: string }[]
  expect(left.map((session) => session.date)).toEqual(['2026-12-01'])
})

test('Done with something unsaved keeps the phone\'s copy, which is sent when the app next opens', async () => {
  failingStarts = 99
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Done' }))
  expect(stored()).toMatchObject({ date: '2026-12-05', sessionId: null })
  first.unmount()

  failingStarts = 0
  const before = writes().length
  render(<App date="2026-12-05" />)
  await waitFor(() => expect(writes().slice(before)[0]).toBe('POST /api/sessions'))
  // Once the log has it all, the copy of a finished night goes.
  await waitFor(() => expect(stored()).toBeNull())
})

test('Done offline, then back online: the copy goes, and reopening shows "Done for tonight"', async () => {
  failingStarts = 99
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Done' }))
  expect(stored()).toMatchObject({ sessionId: null, finished: true })

  failingStarts = 0
  act(() => goOnline(true))
  await waitFor(() => expect(writes()).toContain('POST /api/sessions'))
  await waitFor(() => expect(stored()).toBeNull())
  first.unmount()
  loggedTonight = [{ id: 42, date: '2026-12-05', items: [{ fixedSetId: null, tunes: [{ tuneId: 1, played: true }] }] }]

  render(<App date="2026-12-05" />)
  expect(await screen.findByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
})

test("an earlier night is sent once, even if the connection returns while it's being sent", async () => {
  leftFrom('2026-12-01', null, 1)
  let answer: () => void = () => {}
  sessionsAnswer = null
  const held = new Promise<void>((resolve) => { answer = resolve })
  const realFetch = fetch
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/sessions' && init?.method === 'POST') await held
    return (realFetch as (path: string, init?: RequestInit) => Promise<Response>)(path, init)
  }))
  render(<App date="2026-12-05" />)
  await screen.findByRole('button', { name: 'Strathspey A: not played' })
  act(() => goOnline(true))
  answer()

  await waitFor(() => expect(localStorage.getItem('birl.unsent')).toBeNull())
  expect(writes()).toEqual(['POST /api/sessions'])
})

/** The Idempotency-Key of each start the app sent. */
function startKeys(): (string | undefined)[] {
  return (fetch as unknown as { mock: { calls: [string, RequestInit | undefined][] } }).mock.calls
    .filter(([path, init]) => path === '/api/sessions' && init?.method === 'POST')
    .map(([, init]) => (init?.headers as Record<string, string> | undefined)?.['Idempotency-Key'])
}

test('every try at starting tonight, even after a reload, sends the same key', async () => {
  failingStarts = 2
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(1))
  first.unmount()

  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Reel A: not played' }))
  await waitFor(() => expect(stored()).toMatchObject({ sessionId: 42 }))
  const keys = startKeys()
  expect(keys.length).toBeGreaterThanOrEqual(3)
  expect(new Set(keys).size).toBe(1)
  expect(keys[0]).toMatch(/^[0-9a-f-]{36}$/)
})

test('if a start reached the log but its answer was lost, what was ticked since is sent with the items', async () => {
  // The first start lands, but the answer never comes back; the repeat gets the session as logged then.
  const realFetch = fetch as (path: string, init?: RequestInit) => Promise<Response>
  let logged: unknown = null
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/sessions' && init?.method === 'POST') {
      calls.push(`POST ${path}`)
      if (logged === null) {
        logged = (JSON.parse(String(init.body)) as { items: unknown }).items
        return Response.json({ detail: 'Gateway timeout' }, { status: 504 })
      }
      return Response.json({ id: 42, date: '2026-12-05', items: logged })
    }
    return realFetch(path, init)
  }))
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(writes()).toEqual(['POST /api/sessions']))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  await waitFor(() => expect(writes()).toEqual([
    'POST /api/sessions',
    'POST /api/sessions',
    'PUT /api/sessions/42/items',
    'PATCH /api/sessions/42/items/0/tunes/1 {"played":true}',
    'PATCH /api/sessions/42/items/0/tunes/2 {"played":true}',
  ]))
})

test('opened with no signal, Tonight offers the session the phone last saw, and it can be played', async () => {
  const first = render(<App date="2026-12-05" />)
  await screen.findByRole('button', { name: 'Strathspey A: not played' })
  first.unmount()
  // The practice room has no signal.
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
  vi.stubGlobal('fetch', vi.fn(async () => {
    throw new TypeError('Failed to fetch')
  }))

  render(<App date="2026-12-05" />)
  expect(await screen.findByRole('region', { name: 'Offline' })).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  // Kept on the phone until it can be sent.
  expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument()
  await waitFor(() => expect(stored()).toMatchObject({ date: '2026-12-05', sessionId: null }))
})

test('opened with no signal and nothing kept, Tonight says what to do', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => {
    throw new TypeError('Failed to fetch')
  }))
  render(<App date="2026-12-05" />)
  expect(await screen.findByRole('alert')).toHaveTextContent('Open Birl with a signal')
})

test("a session played without reaching Done still uses up tonight's kept plan, and keeps the next night's", async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Strathspey A: not played' }))
  await waitFor(() => expect(localStorage.getItem('birl.recommendation')).toContain('2026-12-06'))

  const kept = JSON.parse(localStorage.getItem('birl.recommendation') ?? '[]') as { date: string; used?: boolean }[]
  expect(kept.map(({ date, used }) => [date, used ?? false])).toEqual([['2026-12-05', true], ['2026-12-06', false]])
})

test('a tick that failed is tried again by itself after a while', async () => {
  // Fake timers from the start, running on their own, so the retry's timer is one of them.
  vi.useFakeTimers({ shouldAdvanceTime: true })
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: '2/4 March A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  failingTicks = true
  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()

  failingTicks = false
  await act(async () => {
    await vi.advanceTimersByTimeAsync(10_000)
  })
  vi.useRealTimers()
  await waitFor(() => expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument())
  expect(writes().filter((write) => write.includes('tunes/1'))).toHaveLength(2)
})

test('a retry that fails too is tried again, until the write goes through', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: '2/4 March A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  failingTicks = true
  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))
  expect(await screen.findByText('Not saved yet. Trying again.')).toBeInTheDocument()

  // The first retry fails as well: the server is still down.
  await act(async () => {
    await vi.advanceTimersByTimeAsync(10_000)
  })
  await waitFor(() => expect(writes().filter((write) => write.includes('tunes/1'))).toHaveLength(2))
  expect(screen.getByText('Not saved yet. Trying again.')).toBeInTheDocument()

  // The second goes through.
  failingTicks = false
  await act(async () => {
    await vi.advanceTimersByTimeAsync(10_000)
  })
  vi.useRealTimers()
  await waitFor(() => expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument())
  expect(writes().filter((write) => write.includes('tunes/1'))).toHaveLength(3)
})

test("a write the API refuses says why, and isn't tried again by itself", async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: '2/4 March A: not played' }))
  await waitFor(() => expect(writes()).toHaveLength(2))
  refusingTicks = { status: 409, detail: 'This session was deleted' }
  await userEvent.click(screen.getByRole('button', { name: 'Strathspey A: not played' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('This session was deleted')
  expect(screen.queryByText('Not saved yet. Trying again.')).not.toBeInTheDocument()
  await act(async () => {
    await vi.advanceTimersByTimeAsync(30_000)
  })
  vi.useRealTimers()
  expect(writes().filter((write) => write.includes('tunes/1'))).toHaveLength(1)
})
