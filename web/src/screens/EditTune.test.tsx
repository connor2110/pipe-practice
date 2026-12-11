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
        { name: 'Glenside Made-up March', type: 'MARCH_2_4', key: 'D' },
      ])
    }
    if (path === '/api/archive/tunes/7' && method === 'POST') {
      return new Response(null, { status: 204 })
    }
    if (path === '/api/archive/tunes/8' && method === 'POST') {
      return Response.json({ detail: 'Reel B is the only tune left in Practice Medley: archive the set too, or pause the tune instead' },
        { status: 409 })
    }
    if (path === '/api/tunes/8') {
      // Six parts, stored: 50 / 4 × 6 = 75 seconds.
      return Response.json({ id: 8, name: 'Reel B', type: 'REEL', lengthSeconds: 75, parts: 6, notes: '', inRotation: true })
    }
    if (path === '/api/tunes/11') {
      // Added at 0:48 with four parts, when the piper's usual reel was 0:48; the usual is now 0:50.
      return Response.json({ id: 11, name: 'Reel E', type: 'REEL', lengthSeconds: 48, parts: 4, notes: '', inRotation: true })
    }
    if (path === '/api/tunes/10') {
      // Set by hand at 1:10, which no whole number of a reel's 12.5-second parts makes.
      return Response.json({ id: 10, name: 'Reel C', type: 'REEL', lengthSeconds: 70, parts: null,
        notes: 'Made-up notes', inRotation: true })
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

test('editing a tune keeps its length set by hand and its notes, and saves once', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={10} types={types} date="2026-12-05" onClose={onClose} />)

  expect(await screen.findByRole('textbox', { name: 'Length, minutes and seconds' })).toHaveValue('1:10')
  const name = screen.getByRole('combobox', { name: 'Name' })
  await userEvent.clear(name)
  await userEvent.type(name, 'Reel D')
  await userEvent.dblClick(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()).toEqual([{ method: 'PUT', path: '/api/tunes/10',
    body: { name: 'Reel D', type: 'REEL', inRotation: true, notes: 'Made-up notes', lengthSeconds: 70 } }])
})

test("a tune keeps its parts and length after the type's usual length changes", async () => {
  render(<EditTune tuneId={11} types={types} date="2026-12-05" onClose={vi.fn()} />)

  expect(await screen.findByText(/Takes about/)).toHaveTextContent('Takes about 0:48')
  expect(screen.getByRole('group', { name: 'Parts' })).toHaveTextContent('4')
  await userEvent.click(screen.getByRole('switch', { name: 'In rotation' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saves()).toHaveLength(1))
  expect(saves()[0]?.body).toMatchObject({ lengthSeconds: 48, parts: 4, inRotation: false })
})

test("a length typed by hand that isn't minutes and seconds yet holds Save back", async () => {
  render(<EditTune tuneId={10} types={types} date="2026-12-05" onClose={vi.fn()} />)

  const length = await screen.findByRole('textbox', { name: 'Length, minutes and seconds' })
  await userEvent.clear(length)
  await userEvent.type(length, '1:5')

  expect(screen.getByText('Type the length as minutes and seconds, like 1:05.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  await userEvent.type(length, '0')
  expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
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

test('archiving a tune asks first in a sheet, which offers to pause it instead', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={7} types={types} inSets={['Practice Medley']} date="2026-12-05" onClose={onClose} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Archive this tune' }))
  const sheet = screen.getByRole('dialog', { name: 'Archive Reel A?' })
  expect(sheet).toHaveTextContent("It leaves your repertoire and Birl's recommendations, and you can restore it from Archived")
  expect(sheet).toHaveTextContent('Practice Medley keeps its place for it, and is played without it.')
  expect(sheet).toHaveTextContent('still count towards your streak')
  await userEvent.click(within(sheet).getByRole('button', { name: 'Pause it instead' }))

  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()).toEqual([{ method: 'PUT', path: '/api/tunes/7',
    body: { name: 'Reel A', type: 'REEL', lengthSeconds: 50, notes: '', inRotation: false } }])
})

test('"Archive" in the sheet archives the tune; "Cancel" closes it', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={7} types={types} date="2026-12-05" onClose={onClose} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Archive this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Archive this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Archive' }))
  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(sent.some((call) => call.method === 'POST' && call.path === '/api/archive/tunes/7')).toBe(true)
  expect(sent.some((call) => call.method === 'DELETE')).toBe(false)
})

test("when a tune can't be archived, the app says why", async () => {
  render(<EditTune tuneId={8} types={types} date="2026-12-05" onClose={vi.fn()} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Archive this tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Archive' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('only tune left in Practice Medley')
})

test('with Advanced on, a tune can be made a focus tune; with it off, the switch is hidden and nothing changes', async () => {
  const onClose = vi.fn()
  const advanced = render(<EditTune tuneId={10} types={types} date="2026-12-05" advanced onClose={onClose} />)

  const focus = await screen.findByRole('switch', { name: 'Focus tune' })
  expect(focus).not.toBeChecked()
  expect(screen.getByText(/comes up about twice as often/)).toBeInTheDocument()
  await userEvent.click(focus)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()).toEqual([{ method: 'PUT', path: '/api/tunes/10',
    body: { name: 'Reel C', type: 'REEL', inRotation: true, notes: 'Made-up notes', lengthSeconds: 70, focus: true } }])
  advanced.unmount()
  sent = []

  render(<EditTune tuneId={10} types={types} date="2026-12-05" onClose={vi.fn()} />)
  await screen.findByRole('switch', { name: 'In rotation' })
  expect(screen.queryByRole('switch', { name: 'Focus tune' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  // Left out, so the tune stays as it was.
  await waitFor(() => expect(saves()).toHaveLength(1))
  expect(saves()[0]?.body).not.toHaveProperty('focus')
})

test('with Tune keys on, a tune gets a key, and a suggestion brings the key pipers agree on', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={null} types={types} date="2026-12-05" advanced tuneKeys onClose={onClose} />)

  await userEvent.type(screen.getByRole('combobox', { name: 'Name' }), 'Glens')
  await userEvent.click(await screen.findByRole('option', { name: /Glenside Made-up March/ }))
  const keys = screen.getByRole('group', { name: 'Key' })
  expect(within(keys).getByRole('button', { name: 'D' })).toHaveAttribute('aria-pressed', 'true')
  await userEvent.click(within(keys).getByRole('button', { name: 'A' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(onClose).toHaveBeenCalledWith(true))
  expect(saves()[0]?.body).toMatchObject({ name: 'Glenside Made-up March', type: 'MARCH_2_4', key: 'A' })
})

test('with Tune keys off, there are no key chips and no key is sent', async () => {
  const onClose = vi.fn()
  render(<EditTune tuneId={10} types={types} date="2026-12-05" advanced onClose={onClose} />)

  await screen.findByRole('switch', { name: 'Focus tune' })
  expect(screen.queryByRole('group', { name: 'Key' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saves()).toHaveLength(1))
  expect(saves()[0]?.body).not.toHaveProperty('key')
})

// Builder note 50: a change is made from the tune's version, so one saved first on another device
// isn't overwritten; the piper is told, in Connor's words, and nothing is saved.
test('a change sends the version it was made from, and one after another device\'s is refused', async () => {
  const matches: (string | null)[] = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/tunes/12' && init?.method === 'PUT') {
      matches.push(new Headers(init.headers).get('If-Match'))
      return Response.json({ detail: 'This was changed on another device. Reload to see the latest.' }, { status: 409 })
    }
    if (path === '/api/tunes/12') {
      return Response.json({ id: 12, name: 'Reel F', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true,
        version: 5 })
    }
    return Response.json([])
  }))
  const onClose = vi.fn()
  render(<EditTune tuneId={12} types={types} date="2026-12-05" onClose={onClose} />)

  const name = await screen.findByRole('combobox', { name: 'Name' })
  await userEvent.type(name, ' Two')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  expect(await screen.findByText('This was changed on another device. Reload to see the latest.')).toBeInTheDocument()
  expect(matches).toEqual(['"5"'])
  expect(onClose).not.toHaveBeenCalled()
})
