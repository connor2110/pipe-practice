import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { Item, LoggedSession, Progress, Recommendation } from '../api'

// Made-up: a set of three reels from a repertoire of two, so one repeats.
const reels: Item = {
  kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reels', lengthSeconds: 150,
  tunes: [
    { id: 1, name: 'Reel A', type: 'REEL', lengthSeconds: 50 },
    { id: 2, name: 'Reel B', type: 'REEL', lengthSeconds: 50 },
    { id: 1, name: 'Reel A', type: 'REEL', lengthSeconds: 50 },
  ],
}
const recommendation: Recommendation = {
  plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 150, items: [reels],
  notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null, streaks: { current: 0, longest: 4 },
}
const progress: Progress = {
  streaks: { current: 0, longest: 4 }, nextPlan: { id: 2, name: 'Plan B' }, fixedSets: [],
  tunes: [
    { id: 1, name: 'Reel A', type: 'REEL', inRotation: true, plays: 1, lastPlayed: '2026-11-26', behind: false },
    { id: 2, name: 'Reel B', type: 'REEL', inRotation: true, plays: 1, lastPlayed: '2026-11-24', behind: false },
  ],
}

let today: LoggedSession[]

beforeEach(() => {
  today = []
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    if (path === '/api/sessions/recommend') return Response.json(recommendation)
    if (path.startsWith('/api/sessions?')) return Response.json(today)
    if (path.startsWith('/api/progress')) return Response.json(progress)
    if (path === '/api/session-plans') return Response.json([{ id: 1, name: 'Plan A', rotationOrder: 1, blocks: [] }])
    if (path === '/api/tunes') {
      return Response.json([{ id: 1, name: 'Reel A', type: 'REEL', lengthSeconds: 50, notes: '', inRotation: true }])
    }
    return Response.json([])
  }))
})

test('after a gap: when the piper last played, and nothing to catch up on', async () => {
  render(<App date="2026-12-05" />)

  expect(await screen.findByText('Last played 9 days ago')).toBeInTheDocument()
  const welcome = screen.getByRole('region', { name: 'Welcome back' })
  expect(welcome).toHaveTextContent('You last played on Thursday 26 November. There\'s nothing to catch up on')
})

test('a tune that comes round again says why', async () => {
  render(<App date="2026-12-05" />)

  expect(await screen.findByText('Again: only 2 of this type in rotation')).toBeInTheDocument()
  expect(screen.getAllByText(/^Again:/)).toHaveLength(1)
})

test('after tonight\'s session: done for tonight, and another session if wanted', async () => {
  today = [{ id: 7, date: '2026-12-05', lengthMinutes: 30, sessionPlanId: 1,
    items: [{ fixedSetId: null, tunes: [{ tuneId: 1, played: true }, { tuneId: 2, played: false }] }] }]
  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(screen.getByText('1 tune played, 0:50.')).toBeInTheDocument()
  expect(screen.getByText('Next time: Plan B')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Play another session' }))

  expect(screen.getByRole('heading', { name: 'Tonight' })).toBeInTheDocument()
})
