import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { TuneType, TuneTypeInfo } from '../api'

const types: TuneTypeInfo[] = [
  { type: 'MARCH_2_4', name: '2/4 march', defaultLengthSeconds: 110 },
  { type: 'MARCH_3_4', name: '3/4 march', defaultLengthSeconds: 70 },
  { type: 'MARCH_6_8', name: '6/8 march', defaultLengthSeconds: 95 },
  { type: 'STRATHSPEY', name: 'strathspey', defaultLengthSeconds: 65 },
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'HORNPIPE', name: 'hornpipe', defaultLengthSeconds: 95 },
  { type: 'JIG_6_8', name: 'jig', defaultLengthSeconds: 65 },
  {
    type: 'PIOBAIREACHD', name: 'piobaireachd', defaultLengthSeconds: null,
    lengthChoices: [{ size: 'SHORT', lengthSeconds: 420 }, { size: 'MEDIUM', lengthSeconds: 720 }, { size: 'LONG', lengthSeconds: 1200 }],
  },
]
const LENGTHS: Partial<Record<TuneType, number>> = { MARCH_2_4: 110, MARCH_3_4: 70, STRATHSPEY: 65, REEL: 50, PIOBAIREACHD: 720 }

let writes: { method: string; path: string; body: Record<string, unknown> }[]
let nextId: number

beforeEach(() => {
  writes = []
  nextId = 1
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    const body = init?.body ? JSON.parse(String(init.body)) as Record<string, unknown> : {}
    if (method !== 'GET') writes.push({ method, path, body })
    if (path === '/api/tunes' && method === 'POST') {
      return Response.json({ id: nextId++, notes: '', inRotation: true, ...body,
        lengthSeconds: LENGTHS[body.type as TuneType] ?? 60 }, { status: 201 })
    }
    if (path === '/api/session-plans' && method === 'GET') return Response.json([])
    if (path === '/api/session-plans') return Response.json({ id: 1, ...body })
    if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: null, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/settings') return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, ...body })
    if (path === '/api/sessions/recommend') return Response.json({ detail: 'No tunes in rotation yet' }, { status: 400 })
    if (path.startsWith('/api/tune-names')) return Response.json([])
    return Response.json([])
  }))
})

async function addTune(type: string, name: string) {
  await userEvent.click(screen.getByRole('button', { name: type }))
  await userEvent.type(screen.getByRole('combobox', { name: 'Name' }), name)
  await userEvent.click(screen.getByRole('button', { name: 'Add' }))
  await screen.findByText(name, { selector: '.tune-row .tune-name' })
}

test('a new piper adds tunes, picks a plan and a length, and gets tonight\'s session', async () => {
  render(<App date="2026-12-05" />)

  expect(await screen.findByRole('heading', { name: 'Add your tunes' })).toBeInTheDocument()
  expect(screen.queryByRole('navigation', { name: 'Screens' })).not.toBeInTheDocument()
  await addTune('3/4 march', '3/4 March A')
  await addTune('2/4 march', '2/4 March A')
  await addTune('Strathspey', 'Strathspey A')
  await addTune('Reel', 'Reel A')
  await addTune('Piobaireachd', 'Piobaireachd A')
  expect(within(screen.getByRole('region', { name: 'Reels' })).getByText('Reel A')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Next' }))

  // A plan needing a type not added yet is greyed out, and says why.
  expect(await screen.findByRole('heading', { name: 'What does a session look like?' })).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: /Light music/ })).toBeDisabled()
  expect(screen.getByText('Needs a 6/8 march, a hornpipe, a jig first')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('radio', { name: 'MSRs and a piobaireachd' }))
  await userEvent.click(screen.getByRole('button', { name: 'Next' }))

  expect(await screen.findByRole('heading', { name: 'How long do you usually play?' })).toBeInTheDocument()
  // 3 × 3/4 at 1:10, an MSR at 3:45, a medium piobaireachd: 19:15.
  expect(screen.getByText(/comes to about 19:15/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: '45 min' }))
  await userEvent.click(screen.getByRole('button', { name: "Make tonight's session" }))

  await waitFor(() => expect(screen.getByRole('navigation', { name: 'Screens' })).toBeInTheDocument())
  expect(writes.filter((w) => w.path === '/api/tunes')).toHaveLength(5)
  expect(writes.find((w) => w.path === '/api/tunes' && w.body.type === 'PIOBAIREACHD')?.body.piobaireachdLength).toBe('MEDIUM')
  expect(writes.find((w) => w.path === '/api/settings')?.body.usualMinutes).toBe(45)
  expect(writes.find((w) => w.path === '/api/session-plans')?.body.name).toBe('MSRs and a piobaireachd')
  expect(screen.getByRole('button', { name: 'Tonight' })).toHaveAttribute('aria-current', 'page')
})

test('"Build my own" goes to the Plans screen, with an empty plan and "Add a block" open', async () => {
  render(<App date="2026-12-05" />)

  await screen.findByRole('heading', { name: 'Add your tunes' })
  await addTune('Reel', 'Reel A')
  await userEvent.click(screen.getByRole('button', { name: 'Next' }))
  await userEvent.click(await screen.findByRole('radio', { name: 'Build my own' }))
  await userEvent.click(screen.getByRole('button', { name: 'Next' }))

  expect(await screen.findByRole('button', { name: 'Plans' })).toHaveAttribute('aria-current', 'page')
  // It starts from an empty plan, with "Add a block" open.
  expect(await screen.findByRole('dialog', { name: 'Add a block' })).toBeInTheDocument()
})
