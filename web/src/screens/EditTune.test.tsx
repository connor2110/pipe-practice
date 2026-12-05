import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { TuneTypeInfo } from '../api'
import { EditTune } from './EditTune'

// Made-up types and catalogue names.
const types: TuneTypeInfo[] = [
  { type: 'MARCH_2_4', name: '2/4 march', defaultLengthSeconds: 110, usualParts: 4 },
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50, usualParts: 4 },
  {
    type: 'PIOBAIREACHD', name: 'piobaireachd', defaultLengthSeconds: null, usualParts: null,
    lengthChoices: [
      { size: 'SHORT', lengthSeconds: 420 }, { size: 'MEDIUM', lengthSeconds: 720 }, { size: 'LONG', lengthSeconds: 1200 },
    ],
  },
]

let sent: { method: string; path: string; body: unknown }[]

beforeEach(() => {
  sent = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    sent.push({ method, path, body: init?.body ? JSON.parse(String(init.body)) : undefined })
    if (path.startsWith('/api/tune-names')) {
      return Response.json([
        { name: 'The Glen Example', type: 'REEL' },
        { name: 'Glenside Made-up March', type: 'MARCH_2_4' },
      ])
    }
    if (path === '/api/tunes/7' && method === 'DELETE') {
      return new Response(null, { status: 204 })
    }
    if (path === '/api/tunes/8' && method === 'DELETE') {
      return Response.json({ detail: 'Reel B is the only tune in Practice Medley: delete the set first, or pause the tune instead' },
        { status: 409 })
    }
    if (path === '/api/tunes/8') {
      // Six parts, stored: 50 / 4 × 6 = 75 seconds.
      return Response.json({ id: 8, name: 'Reel B', type: 'REEL', lengthSeconds: 75, parts: 6, notes: '', inRotation: true })
    }
    if (path === '/api/tunes/7') {
      return Response.json({ id: 7, name: 'Reel A', type: 'REEL', lengthSeconds: 50, notes: '', inRotation: true })
    }
    return Response.json({ id: 9 }, { status: method === 'POST' ? 201 : 200 })
  }))
})

const saves = () => sent.filter((call) => call.method === 'POST' || call.method === 'PUT')

test('typing a name suggests well-known tunes, and picking one fills in the name and type', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={null} types={types} date="2026-12-05" onClose={onClose} />)

  await userEvent.type(screen.getByRole('combobox', { name: 'Name' }), 'glen')
  await userEvent.click(await screen.findByRole('option', { name: /The Glen Example/ }))

  expect(screen.getByRole('combobox', { name: 'Name' })).toHaveValue('The Glen Example')
  expect(screen.getByRole('button', { name: 'Reel' })).toHaveAttribute('aria-pressed', 'true')
  expect(sent.some((call) => call.path === '/api/tune-names?search=glen&limit=8')).toBe(true)

  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()).toEqual([{ method: 'POST', path: '/api/tunes',
    body: { name: 'The Glen Example', type: 'REEL', inRotation: true, notes: '', lengthSeconds: 50, parts: 4 } }])
})

test('the suggestions work from the keyboard', async () => {
  render(<EditTune tuneId={null} types={types} date="2026-12-05" onClose={vi.fn()} />)

  const name = screen.getByRole('combobox', { name: 'Name' })
  await userEvent.type(name, 'glen')
  await screen.findByRole('listbox')
  await userEvent.keyboard('{ArrowDown}{ArrowDown}{Enter}')

  expect(name).toHaveValue('Glenside Made-up March')
  expect(screen.getByRole('button', { name: '2/4 march' })).toHaveAttribute('aria-pressed', 'true')
})

test('the parts stepper works out the length', async () => {
  render(<EditTune tuneId={null} types={types} date="2026-12-05" onClose={vi.fn()} />)

  expect(screen.getByText(/Takes about/)).toHaveTextContent('Takes about 1:50')
  await userEvent.click(screen.getByRole('button', { name: 'One part fewer' }))

  expect(screen.getByText(/Takes about/)).toHaveTextContent('Takes about 1:23')
})

test('a tune remembers its parts', async () => {
  render(<EditTune tuneId={8} types={types} date="2026-12-05" onClose={vi.fn()} />)

  expect(await screen.findByText(/Takes about/)).toHaveTextContent('Takes about 1:15')
  expect(screen.getByRole('group', { name: 'Parts' })).toHaveTextContent('6')
  await userEvent.click(screen.getByRole('button', { name: 'One part more' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saves()).toHaveLength(1))
  expect(saves()[0]?.body).toMatchObject({ lengthSeconds: 88, parts: 7 })
})

test('a piobaireachd is short, medium or long', async () => {
  render(<EditTune tuneId={null} types={types} date="2026-12-05" onClose={vi.fn()} />)

  await userEvent.type(screen.getByRole('combobox', { name: 'Name' }), 'Piobaireachd A')
  await userEvent.click(screen.getByRole('button', { name: 'Piobaireachd' }))
  await userEvent.click(screen.getByRole('button', { name: 'Long, 20:00' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saves()).toHaveLength(1))
  expect(saves()[0]?.body).toEqual(
    { name: 'Piobaireachd A', type: 'PIOBAIREACHD', inRotation: true, notes: '', piobaireachdLength: 'LONG' })
})

test('deleting a tune asks first in a sheet, which offers to pause it instead', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={7} types={types} inSets={['Practice Medley']} date="2026-12-05" onClose={onClose} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Delete this tune' }))
  const sheet = screen.getByRole('dialog', { name: 'Delete Reel A?' })
  expect(sheet).toHaveTextContent('It leaves your repertoire and Practice Medley.')
  expect(sheet).toHaveTextContent('still count towards your streak')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Pause it instead' }))

  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()).toEqual([{ method: 'PUT', path: '/api/tunes/7',
    body: { name: 'Reel A', type: 'REEL', lengthSeconds: 50, notes: '', inRotation: false } }])
})

test('"Delete" in the sheet deletes the tune; "Cancel" closes it', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={7} types={types} date="2026-12-05" onClose={onClose} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Delete this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Delete this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Delete' }))
  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(sent.some((call) => call.method === 'DELETE' && call.path === '/api/tunes/7')).toBe(true)
})

test("when a tune can't be deleted, the app says why", async () => {
  render(<EditTune tuneId={8} types={types} date="2026-12-05" onClose={vi.fn()} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Delete this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Delete' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('only tune in Practice Medley')
})
