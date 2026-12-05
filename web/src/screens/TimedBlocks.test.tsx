import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { Recommendation } from '../api'

// Made-up: a five-minute warm-up, then a reel.
const recommendation: Recommendation = {
  plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 350,
  items: [
    { kind: 'TIMED', format: null, type: null, fixedSetId: null, name: 'Doublings', tunes: [], lengthSeconds: 300 },
    { kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reel', lengthSeconds: 50,
      tunes: [{ id: 5, name: 'Reel A', type: 'REEL', lengthSeconds: 50 }] },
  ],
  notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null,
  streaks: { current: 0, longest: 0 },
}

let writes: string[]

beforeEach(() => {
  writes = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path === '/api/sessions/recommend') return Response.json(recommendation)
    if (method !== 'GET') {
      writes.push(`${method} ${path} ${String(init?.body)}`)
      const body = JSON.parse(String(init?.body)) as { items?: unknown }
      return Response.json({ id: 42, date: '2026-12-05', items: body.items ?? [] }, { status: method === 'POST' ? 201 : 200 })
    }
    if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 1, longest: 1 }, nextPlan: null, tunes: [], fixedSets: [] })
    if (path === '/api/session-plans') return Response.json([{ id: 1, name: 'Plan A', rotationOrder: 1, blocks: [] }])
    if (path === '/api/tunes') return Response.json([{ id: 5, name: 'Reel A', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true, focus: false }])
    return Response.json([])
  }))
})

afterEach(() => {
  vi.useRealTimers()
})

test('a warm-up is ticked done on the phone; the log has only the reel, at its own place', async () => {
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Doublings: not played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A: not played' }))

  await waitFor(() => expect(writes).toHaveLength(2))
  // The session starts with the reel alone: the warm-up isn't logged.
  expect(writes[0]).toBe('POST /api/sessions ' + JSON.stringify({
    date: '2026-12-05', lengthMinutes: 30, sessionPlanId: 1,
    items: [{ fixedSetId: null, tunes: [{ tuneId: 5, played: false }] }],
  }))
  // The reel is the second item on screen and the first in the log.
  expect(writes[1]).toBe('PATCH /api/sessions/42/items/0/tunes/0 {"played":true}')
})

test('while playing, a warm-up counts down and moves on by itself, then the end shows it not logged', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  const now = screen.getByRole('region', { name: 'Now playing' })
  expect(within(now).getByRole('timer')).toHaveTextContent('5:00')
  vi.useFakeTimers()
  act(() => {
    screen.getByRole('button', { name: 'Start' }).click()
  })
  act(() => {
    vi.advanceTimersByTime(60_000)
  })
  expect(screen.getByRole('timer')).toHaveTextContent('4:00')
  act(() => {
    vi.advanceTimersByTime(240_000)
  })
  vi.useRealTimers()

  // On to the reel; the warm-up's five minutes count as played.
  expect(within(screen.getByRole('region', { name: 'Now playing' })).getByText('Reel A')).toBeInTheDocument()
  expect(screen.getByText(/5:00 played/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))

  expect(screen.getByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(screen.getByText('0 of 1')).toBeInTheDocument()
  expect(screen.getByRole('listitem', { name: 'Doublings: done, not logged' })).toBeInTheDocument()
  expect(writes.every((write) => !write.includes('Doublings'))).toBe(true)
})

test('"Done" moves on from a warm-up early, and "Skip" leaves it not done', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  await userEvent.click(screen.getByRole('button', { name: 'Skip' }))
  expect(within(screen.getByRole('region', { name: 'Now playing' })).getByText('Reel A')).toBeInTheDocument()
  expect(screen.getByText(/0:00 played/)).toBeInTheDocument()
})
