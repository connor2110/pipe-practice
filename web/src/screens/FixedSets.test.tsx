import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { FixedSet, Progress, Tune, TuneTypeInfo } from '../api'
import { Repertoire } from './Repertoire'

// Made-up repertoire: two reels and a jig, and one set.
const tunes: Tune[] = [
  { id: 1, name: 'Reel A', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true, focus: false },
  { id: 2, name: 'Reel B', type: 'REEL', lengthSeconds: 55, parts: 4, notes: '', inRotation: true, focus: false },
  { id: 3, name: 'Jig A', type: 'JIG_6_8', lengthSeconds: 65, parts: 4, notes: '', inRotation: false, focus: false },
]
const medley: FixedSet = { id: 9, name: 'Practice Medley', tuneIds: [3, 1], inRotation: true, lengthSeconds: 115 }
const progress: Progress = {
  streaks: { current: 0, longest: 0 }, nextPlan: null,
  tunes: tunes.map((tune) => ({ id: tune.id, name: tune.name, type: tune.type, inRotation: tune.inRotation,
    plays: tune.id, lastPlayed: null, behind: false })),
  fixedSets: [{ id: 9, name: 'Practice Medley', inRotation: true, plays: 0, lastPlayed: null, behind: true }],
}
const types: TuneTypeInfo[] = [
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'JIG_6_8', name: 'jig', defaultLengthSeconds: 65 },
]

let saved: { method: string; path: string; body: unknown }[]

beforeEach(() => {
  saved = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET') {
      saved.push({ method, path, body: JSON.parse(String(init?.body ?? '{}')) })
      return Response.json(medley)
    }
    if (path.startsWith('/api/progress')) return Response.json(progress)
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/fixed-sets') return Response.json([medley])
    if (path === '/api/tunes') return Response.json(tunes)
    if (path.startsWith('/api/tunes/')) return Response.json(tunes.find((tune) => path === `/api/tunes/${tune.id}`))
    throw new Error(`Unexpected call to ${path}`)
  }))
})

test('the fixed sets show their tunes, figures, and Behind', async () => {
  render(<Repertoire date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))

  const sets = screen.getByRole('region', { name: 'Fixed sets' })
  expect(within(sets).getByText('Practice Medley')).toBeInTheDocument()
  expect(within(sets).getByText('Jig A, Reel A')).toBeInTheDocument()
  expect(within(sets).getByText('Behind')).toBeInTheDocument()
})

test('editing a set: reorder, add a tune from the repertoire, save', async () => {
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))
  await userEvent.click(screen.getByRole('button', { name: /Practice Medley/ }))

  expect(screen.getByRole('heading', { name: 'Edit fixed set' })).toBeInTheDocument()
  expect(screen.getByText('1:55')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Move Reel A up' }))
  await userEvent.click(screen.getByRole('button', { name: 'Add a tune from your repertoire' }))
  // Fewest plays first; a paused tune is grey but can still go in a set.
  const reels = screen.getByRole('region', { name: 'Reels' })
  expect(within(reels).getAllByRole('button').map((button) => button.textContent)).toEqual(['Reel A1, not played yet', 'Reel B2, not played yet'])
  await userEvent.click(within(reels).getByRole('button', { name: /Reel B/ }))
  expect(screen.getByText('2:50')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([{ method: 'PUT', path: '/api/fixed-sets/9',
    body: { name: 'Practice Medley', tuneIds: [1, 3, 2], inRotation: true } }]))
})

test("a set's tunes move by the grip too: its arrow keys, read out", async () => {
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))
  await userEvent.click(screen.getByRole('button', { name: /Practice Medley/ }))

  screen.getByRole('button', { name: 'Move Reel A' }).focus()
  await userEvent.keyboard('{ArrowUp}')

  expect(screen.getByText('Reel A: moved to 1 of 2')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Move Reel A' })).toHaveFocus()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toEqual([{ method: 'PUT', path: '/api/fixed-sets/9',
    body: { name: 'Practice Medley', tuneIds: [1, 3], inRotation: true } }]))
})

test('a new set needs a name and a tune before it can be saved', async () => {
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))
  await userEvent.click(screen.getByRole('button', { name: 'Add a set' }))

  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  await userEvent.type(screen.getByLabelText('Name'), 'Band Set')
  await userEvent.click(screen.getByRole('button', { name: 'Add a tune from your repertoire' }))
  await userEvent.click(screen.getByRole('button', { name: /Jig A/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([{ method: 'POST', path: '/api/fixed-sets',
    body: { name: 'Band Set', tuneIds: [3], inRotation: true } }]))
})

test('if the fixed sets don’t load, the tunes still show and only the sets say so', async () => {
  const served = fetch
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) =>
    path === '/api/fixed-sets' ? Response.json({ detail: 'The server is busy' }, { status: 503 }) : served(path, init)))
  render(<Repertoire date="2026-12-05" />)

  expect(await screen.findByText('Reel A')).toBeInTheDocument()
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Fixed sets' }))
  expect(screen.getByRole('alert')).toHaveTextContent("Couldn't load your fixed sets")
})

test('archiving a set asks first in a sheet, which offers to pause it instead', async () => {
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Fixed sets' }))
  await userEvent.click(screen.getByRole('button', { name: /Practice Medley/ }))

  await userEvent.click(screen.getByRole('button', { name: 'Archive this set' }))
  const sheet = screen.getByRole('dialog', { name: 'Archive Practice Medley?' })
  expect(sheet).toHaveTextContent('its tunes stay')
  expect(sheet).toHaveTextContent('restore it from Archived')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Pause it instead' }))

  await waitFor(() => expect(saved).toEqual([{ method: 'PUT', path: '/api/fixed-sets/9',
    body: { name: 'Practice Medley', tuneIds: [3, 1], inRotation: false } }]))
})

test('a tune\'s archive sheet names the sets that keep its place', async () => {
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: /Reel A/ }))

  await userEvent.click(await screen.findByRole('button', { name: 'Archive this tune' }))

  expect(screen.getByRole('dialog', { name: 'Archive Reel A?' })).toHaveTextContent('Practice Medley keeps its place for it, and is played without it.')
})

test("if the fixed sets didn't load, a tune's archive sheet still speaks of any set it's in", async () => {
  const served = fetch
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) =>
    path === '/api/fixed-sets' ? Response.json({ detail: 'The server is busy' }, { status: 503 }) : served(path, init)))
  render(<Repertoire date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: /Reel A/ }))

  await userEvent.click(await screen.findByRole('button', { name: 'Archive this tune' }))

  expect(screen.getByRole('dialog', { name: 'Archive Reel A?' })).toHaveTextContent("Any fixed set it's in keeps its place for it, and is played without it.")
})
