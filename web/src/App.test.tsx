import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from './App'
import type { Progress, Recommendation, TuneTypeInfo } from './api'

// Made-up answers from the API.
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
      kind: 'TYPE', format: null, type: 'PIOBAIREACHD', fixedSetId: null, name: 'piobaireachd', lengthSeconds: 420,
      tunes: [{ id: 7, name: 'Piobaireachd A', type: 'PIOBAIREACHD', lengthSeconds: 420 }],
    },
  ],
  notices: ['No jigs in rotation, so the Hornpipe & Jig was left out.'],
  suggestion: null,
  longerThanSession: [],
  dateReport: null, dateReportAsPlanned: null,
  streaks: { current: 3, longest: 5 },
}

const progress: Progress = {
  streaks: { current: 3, longest: 5 },
  nextPlan: { id: 2, name: 'Plan B' },
  tunes: [
    { id: 5, name: 'Reel A', type: 'REEL', inRotation: true, plays: 4, lastPlayed: '2026-12-03', behind: false },
    { id: 6, name: 'Reel B', type: 'REEL', inRotation: true, plays: 2, lastPlayed: '2026-11-30', behind: true },
    { id: 8, name: 'Reel C', type: 'REEL', inRotation: false, plays: 0, lastPlayed: null, behind: false },
  ],
  fixedSets: [],
}

const tuneTypes: TuneTypeInfo[] = [{ type: 'REEL', name: 'reel', defaultLengthSeconds: 50 }]

function answer(path: string): unknown {
  if (path.startsWith('/api/sessions/recommend')) return recommendation
  if (path.startsWith('/api/progress')) return progress
  if (path.startsWith('/api/tune-types')) return tuneTypes
  if (path.startsWith('/api/session-plans')) return [{ id: 1, name: 'Plan A', rotationOrder: 1, blocks: [] }]
  if (path === '/api/fixed-sets' || path === '/api/tunes') return []
  if (path === '/api/settings') return { usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, piobaireachdLengths: {} }
  throw new Error(`Unexpected call to ${path}`)
}

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn(async (path: string) => new Response(JSON.stringify(answer(path)), { status: 200 })))
})

test('Tonight shows the date, the streak and the running order', async () => {
  render(<App date="2026-12-05" />)

  // The heading shows while Tonight is worked out; the date comes with the session.
  expect(await screen.findByRole('heading', { name: 'Tonight' })).toBeInTheDocument()
  expect(await screen.findByText('Saturday 5 December')).toBeInTheDocument()
  expect(screen.getByText('3 nights in a row')).toBeInTheDocument()
  expect(screen.getByText('Reel A')).toBeInTheDocument()
  expect(screen.getByText('Up next')).toBeInTheDocument()
  expect(screen.getByText('10:45 of 30:00 planned')).toBeInTheDocument()
  expect(screen.getByText('No jigs in rotation, so the Hornpipe & Jig was left out.')).toBeInTheDocument()
})

test('Tonight asks for today in the piper\'s own date', async () => {
  render(<App date="2026-12-05" />)
  await screen.findByRole('heading', { name: 'Tonight' })

  // Waited for: the heading shows while Tonight loads, so under load it can come before the
  // request is sent (it failed about one run in fifteen, 11 Dec 2026).
  const init = await waitFor(() => {
    const call = vi.mocked(fetch).mock.calls.find(([path]) => path === '/api/sessions/recommend')
    expect(call).toBeDefined()
    return call?.[1]
  })
  expect(JSON.parse(String(init?.body))).toEqual({ date: '2026-12-05' })
})

test('Repertoire marks a tune behind in words as well as gold, and a paused one as paused', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Repertoire' }))

  const reels = await screen.findByRole('region', { name: 'Reels' })
  const rows = within(reels).getAllByRole('listitem')
  expect(rows[0]).toHaveTextContent('Reel A4, 2 days ago')
  expect(rows[1]).toHaveTextContent('Behind')
  expect(rows[2]).toHaveTextContent('Paused')
  expect(screen.getByRole('button', { name: 'Repertoire' })).toHaveAttribute('aria-current', 'page')
})

test('Progress shows the streak and a bar per tune in rotation', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Progress' }))

  expect(await screen.findByText('nights in a row')).toBeInTheDocument()
  expect(screen.getByText('longest run')).toBeInTheDocument()
  const reels = screen.getByRole('region', { name: 'Reels' })
  expect(within(reels).getAllByRole('listitem')).toHaveLength(2)
})

test('A refusal from the API is shown in plain words', async () => {
  vi.stubGlobal('fetch', vi.fn(async () =>
    new Response(JSON.stringify({ detail: 'A request needs at least one session plan' }), { status: 400 })))

  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('alert')).toHaveTextContent('A request needs at least one session plan')
})

test('on a wide screen the tabs are a sidebar, with the name above and Settings at the bottom', async () => {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: query === '(min-width: 900px)', addEventListener: () => {}, removeEventListener: () => {},
  }))
  render(<App date="2026-12-05" />)

  const sidebar = await screen.findByRole('navigation', { name: 'Screens' })
  expect(within(sidebar).getByText('Birl')).toBeInTheDocument()
  await userEvent.click(within(sidebar).getByRole('button', { name: 'Settings' }))

  expect(await screen.findByRole('heading', { name: 'Settings' })).toBeInTheDocument()
  expect(within(sidebar).getByRole('button', { name: 'Settings' })).toHaveAttribute('aria-current', 'page')
  await userEvent.click(screen.getByRole('button', { name: 'Back to Tonight' }))
  expect(await screen.findByRole('heading', { name: 'Tonight' })).toBeInTheDocument()
})

test('on a phone there is no sidebar name or Settings tab: Settings opens from Progress', async () => {
  render(<App date="2026-12-05" />)

  const tabs = await screen.findByRole('navigation', { name: 'Screens' })
  expect(within(tabs).queryByText('Birl')).not.toBeInTheDocument()
  expect(within(tabs).queryByRole('button', { name: 'Settings' })).not.toBeInTheDocument()
})

// Builder note 48: tunes added from a file at the first run, then the app left before choosing a
// plan. Tonight can't be worked out without one, so the piper goes back to choosing a plan, in
// plain words, rather than seeing the engine's "A request needs at least one session plan".
test('a piper with tunes but no session plan is taken to choosing one, not to Tonight', async () => {
  const tunes = progress.tunes.map((tune) => ({ id: tune.id, name: tune.name, type: tune.type, inRotation: true }))
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    if (path.startsWith('/api/session-plans')) return new Response('[]', { status: 200 })
    if (path === '/api/tunes') return new Response(JSON.stringify(tunes), { status: 200 })
    return new Response(JSON.stringify(answer(path)), { status: 200 })
  }))
  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('heading', { name: 'What does a session look like?' })).toBeInTheDocument()
  expect(screen.getByText('Step 2 of 3')).toBeInTheDocument()
  expect(screen.getByText('You have tunes but no session plan yet, and Tonight needs one to work from.')).toBeInTheDocument()
  expect(screen.queryByText(/at least one session plan/)).not.toBeInTheDocument()
  expect(vi.mocked(fetch).mock.calls.some(([path]) => String(path).startsWith('/api/sessions/recommend'))).toBe(false)
})
