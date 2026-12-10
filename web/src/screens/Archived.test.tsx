import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { Archived, FixedSet, Progress, TuneTypeInfo } from '../api'
import { Repertoire } from './Repertoire'

// Made-up data: one reel in use, a jig archived, and a set that holds both.
const types: TuneTypeInfo[] = [
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'JIG_6_8', name: 'jig', defaultLengthSeconds: 65 },
]
const progress: Progress = {
  streaks: { current: 0, longest: 0 }, nextPlan: null,
  tunes: [{ id: 1, name: 'Reel A', type: 'REEL', inRotation: true, plays: 1, lastPlayed: null, behind: false }],
  fixedSets: [{ id: 9, name: 'Practice Medley', inRotation: true, plays: 0, lastPlayed: null, behind: false }],
}
const medley: FixedSet = { id: 9, name: 'Practice Medley', tuneIds: [3, 1], inRotation: true, lengthSeconds: 50,
  archivedTunes: [{ id: 3, name: 'Jig A' }] }

let archived: Archived
let calls: { method: string; path: string }[]

beforeEach(() => {
  calls = []
  archived = {
    tunes: [{ id: 3, name: 'Jig A', type: 'JIG_6_8' }],
    fixedSets: [{ id: 4, name: 'Old Medley' }],
    formats: [],
    plans: [{ id: 5, name: 'Plan B' }],
  }
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    calls.push({ method, path })
    if (path === '/api/archive/tunes/3/restore') {
      archived = { ...archived, tunes: [] }
      return new Response(null, { status: 204 })
    }
    if (path === '/api/archive/fixed-sets/4/restore') {
      return Response.json({ detail: 'Every tune in Old Medley is archived: restore one of them first' }, { status: 409 })
    }
    if (path === '/api/archive') return Response.json(archived)
    if (path.startsWith('/api/progress')) return Response.json(progress)
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/fixed-sets') return Response.json([medley])
    if (path === '/api/tunes') return Response.json([])
    if (path === '/api/settings') return Response.json({})
    throw new Error(`Unexpected call to ${method} ${path}`)
  }))
})

test('"Archived", at the foot of Repertoire, lists what is archived by kind, and Restore brings one back', async () => {
  render(<Repertoire date="2026-12-08" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Archived' }))

  expect(await screen.findByRole('heading', { name: 'Archived' })).toBeInTheDocument()
  expect(within(screen.getByRole('region', { name: 'Tunes' })).getByText('Jig A')).toBeInTheDocument()
  expect(within(screen.getByRole('region', { name: 'Fixed sets' })).getByText('Old Medley')).toBeInTheDocument()
  expect(within(screen.getByRole('region', { name: 'Plans' })).getByText('Plan B')).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Formats' })).not.toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Restore Jig A' }))
  expect(calls).toContainEqual({ method: 'POST', path: '/api/archive/tunes/3/restore' })
  await waitFor(() => expect(screen.queryByRole('region', { name: 'Tunes' })).not.toBeInTheDocument())

  // One that can't come back says why.
  await userEvent.click(screen.getByRole('button', { name: 'Restore Old Medley' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('restore one of them first')

  await userEvent.click(screen.getByRole('button', { name: 'Back to Repertoire' }))
  expect(await screen.findByRole('heading', { name: 'Repertoire' })).toBeInTheDocument()
})

test('nothing archived says so', async () => {
  archived = { tunes: [], fixedSets: [], formats: [], plans: [] }
  render(<Repertoire date="2026-12-08" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Archived' }))
  expect(await screen.findByText('Nothing archived.')).toBeInTheDocument()
})

test('a set keeps an archived tune in its place, and says it is played without it', async () => {
  render(<Repertoire date="2026-12-08" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))
  expect(screen.getByText('Jig A (archived), Reel A')).toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: /Practice Medley/ }))
  expect(screen.getByText('Jig A')).toBeInTheDocument()
  expect(screen.getByText('Archived: played without it')).toBeInTheDocument()
})
