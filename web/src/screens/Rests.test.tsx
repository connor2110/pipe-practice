import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { Item, Recommendation } from '../api'

// Made-up: three single reels, with 2-minute rests between them.
const reel = (id: number, name: string): Item => ({
  kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reel', lengthSeconds: 60,
  tunes: [{ id, name, type: 'REEL', lengthSeconds: 60 }],
})
const recommendation: Recommendation = {
  plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 420,
  items: [reel(1, 'Reel A'), reel(2, 'Reel B'), reel(3, 'Reel C')],
  notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null,
  streaks: { current: 0, longest: 0 }, restSeconds: 120,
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
    if (path === '/api/tunes') return Response.json([1, 2, 3].map((id) => ({ id, name: `Reel ${'ABC'[id - 1]}`, type: 'REEL',
      lengthSeconds: 60, parts: 4, notes: '', inRotation: true, focus: false })))
    return Response.json([])
  }))
})

afterEach(() => {
  vi.useRealTimers()
})

test('Tonight shows a thin rest line between items, none at the ends, and the total includes them', async () => {
  render(<App date="2026-12-05" />)

  await screen.findByText('Reel A')
  expect(screen.getAllByText('Rest 2:00')).toHaveLength(2)
  // Three minutes of reels and two rests.
  expect(screen.getByText('7:00 of 30:00 planned')).toBeInTheDocument()
})

test('while playing, a rest counts down between items and moves on by itself; it is never logged', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  // The rest's countdown starts as it shows, so the clock is faked first.
  vi.useFakeTimers()
  act(() => {
    screen.getByRole('button', { name: 'Played' }).click()
  })

  const rest = screen.getByRole('region', { name: 'Rest' })
  expect(within(rest).getByRole('timer')).toHaveTextContent('2:00')
  expect(within(rest).getByText('Then Reel.')).toBeInTheDocument()
  // Played leaves the rests out; what's to go has the two reels and both rests.
  expect(screen.getByText('1:00 played · 6:00 to go')).toBeInTheDocument()
  act(() => {
    vi.advanceTimersByTime(60_000)
  })
  expect(within(rest).getByRole('timer')).toHaveTextContent('1:00')
  act(() => {
    vi.advanceTimersByTime(60_000)
  })
  vi.useRealTimers()

  expect(within(screen.getByRole('region', { name: 'Now playing' })).getByText('Reel B')).toBeInTheDocument()
  await waitFor(() => expect(writes.length).toBeGreaterThan(0))
  expect(writes.every((write) => !write.includes('rest'))).toBe(true)
})

test('"Skip rest" moves on at once, and the end shows time played without the rests', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip rest' }))
  expect(within(screen.getByRole('region', { name: 'Now playing' })).getByText('Reel B')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Skip rest' }))
  // After the last item there's no rest: straight to the end.
  await userEvent.click(screen.getByRole('button', { name: 'Played' }))

  expect(screen.getByRole('heading', { name: 'Done for tonight' })).toBeInTheDocument()
  expect(screen.getByText('3:00')).toBeInTheDocument()
})
