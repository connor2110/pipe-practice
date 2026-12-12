import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { ReadyDate, TuneTypeInfo } from '../api'
import { daysBefore, daysBetween, Settings } from './Settings'

const types: TuneTypeInfo[] = [
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'PIOBAIREACHD', name: 'piobaireachd', defaultLengthSeconds: null },
]

let saved: unknown[]
/** The dates the made-up server keeps, and each change asked of it (method, path, body, If-Match). */
let kept: ReadyDate[]
let dateCalls: [string, string, unknown, string | null][]

beforeEach(() => {
  saved = []
  kept = []
  dateCalls = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path.startsWith('/api/dates')) {
      const method = init?.method ?? 'GET'
      if (method === 'GET') return Response.json(kept)
      const body = init?.body ? JSON.parse(String(init.body)) : null
      dateCalls.push([method, path, body, new Headers(init?.headers).get('If-Match')])
      const id = Number(path.split('/')[3])
      if (method === 'POST') {
        const added = { id: 100 + kept.length, version: 0, ...body }
        kept = [...kept, added]
        return Response.json(added, { status: 201 })
      }
      if (method === 'PUT') {
        kept = kept.map((date) => date.id === id ? { ...date, ...body, version: date.version + 1 } : date)
        return Response.json(kept.find((date) => date.id === id))
      }
      kept = kept.filter((date) => date.id !== id)
      return new Response(null, { status: 204 })
    }
    if (path === '/api/settings' && init?.method === 'PUT') {
      saved.push(JSON.parse(String(init.body)))
      return Response.json(JSON.parse(String(init.body)))
    }
    if (path === '/api/settings') {
      return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: { REEL: 50 },
        piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 } })
    }
    if (path === '/api/tune-types') return Response.json(types)
    throw new Error(`Unexpected call to ${path}`)
  }))
})

// Builder note 54: the Dates tab is the list, soonest first, each with its days away; a date that
// has passed isn't shown; a row opens it to change or remove; each change saves itself.
test('the Dates tab lists the dates still to come, soonest first, with their days away', async () => {
  kept = [
    { id: 1, name: 'Spring competition', day: '2027-03-14', version: 0 },
    { id: 2, name: 'Last year\'s games', day: '2026-08-01', version: 0 },
    { id: 3, name: 'Christmas concert', day: '2026-12-06', version: 2 },
    { id: 4, name: 'Today\'s games', day: '2026-12-05', version: 0 },
  ]
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  const rows = await screen.findAllByRole('button', { name: /games|concert|competition/ })
  expect(rows.map((row) => row.textContent)).toEqual([
    "Today's gamesSaturday 5 December, today",
    'Christmas concertSunday 6 December, tomorrow',
    'Spring competitionSunday 14 March, 99 days away',
  ])
  expect(screen.queryByText(/Last year/)).not.toBeInTheDocument()
  // No Save on the list: each change saves itself.
  expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
})

test('a date is added with a name and a day, and says how far off its fortnight is', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  expect(await screen.findByText(/None yet\./)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Add a date' }))
  await userEvent.type(screen.getByLabelText('Date'), '2026-12-12')
  expect(screen.getByText('Give the date a name.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Add the date' })).toBeDisabled()
  expect(screen.getByText(/7 days away\. Its fortnight began on Sunday 29 November\./)).toBeInTheDocument()

  await userEvent.type(screen.getByLabelText('Name'), ' Winter competition ')
  await userEvent.click(screen.getByRole('button', { name: 'Add the date' }))

  expect(await screen.findByRole('button', { name: /Winter competition/ })).toHaveTextContent('7 days away')
  expect(dateCalls).toEqual([['POST', '/api/dates', { name: 'Winter competition', day: '2026-12-12' }, null]])
})

test('a date is changed or removed from its row, with its version', async () => {
  kept = [{ id: 3, name: 'Christmas concert', day: '2026-12-20', version: 2 }]
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  await userEvent.click(await screen.findByRole('button', { name: /Christmas concert/ }))
  const name = screen.getByLabelText('Name')
  await userEvent.clear(name)
  await userEvent.type(name, 'Christmas games')
  await userEvent.click(screen.getByRole('button', { name: 'Save the date' }))
  await userEvent.click(await screen.findByRole('button', { name: /Christmas games/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Remove the date' }))

  expect(await screen.findByText(/None yet\./)).toBeInTheDocument()
  expect(dateCalls).toEqual([
    ['PUT', '/api/dates/3', { name: 'Christmas games', day: '2026-12-20' }, '"2"'],
    ['DELETE', '/api/dates/3', null, '"3"'],
  ])
})

test('a change the server refuses says why and keeps the date open', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/dates' && init?.method === 'POST') {
      return Response.json({ detail: 'You already have Winter competition on that day' }, { status: 400 })
    }
    return Response.json([])
  }))

  await userEvent.click(await screen.findByRole('button', { name: 'Add a date' }))
  await userEvent.type(screen.getByLabelText('Name'), 'Winter competition')
  await userEvent.type(screen.getByLabelText('Date'), '2026-12-12')
  await userEvent.click(screen.getByRole('button', { name: 'Add the date' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('You already have Winter competition on that day')
  expect(screen.getByLabelText('Name')).toHaveValue('Winter competition')
})

test('the usual length of a type, and of each piobaireachd size, can be changed', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const reel = await screen.findByLabelText('Usual length of a reel')
  await userEvent.clear(reel)
  await userEvent.type(reel, '0:55')
  const medium = screen.getByLabelText('Usual length of a medium piobaireachd')
  await userEvent.clear(medium)
  await userEvent.type(medium, '15:00')
  await userEvent.clear(screen.getByLabelText('Usual session length, in minutes'))
  await userEvent.type(screen.getByLabelText('Usual session length, in minutes'), '45')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([
    { usualMinutes: 45, targetDate: null, targetName: null, datesSeparately: true, usualLengths: { REEL: 55 },
      piobaireachdLengths: { SHORT: 420, MEDIUM: 900, LONG: 1200 }, advanced: false, tuneKeys: false, restSeconds: 120 },
  ]))
  expect(screen.getByText(/Version \d/)).toBeInTheDocument()
})

test('piobaireachd sizes must stay short, medium, long', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const short = await screen.findByLabelText('Usual length of a short piobaireachd')
  await userEvent.clear(short)
  await userEvent.type(short, '13:00')

  expect(screen.getByText(/must be shorter than a medium one/)).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
})

test('the fortnight is counted in whole calendar days, whatever the time zone', () => {
  expect(daysBefore('2026-12-12', 13)).toBe('2026-11-29')
  expect(daysBefore('2027-03-01', 1)).toBe('2027-02-28')
  expect(daysBetween('2026-12-05', '2026-12-12')).toBe(7)
  expect(daysBetween('2027-03-27', '2027-03-29')).toBe(2)
})

test('a length that isn’t minutes and seconds yet holds Save back and says how to write it', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const reel = await screen.findByLabelText('Usual length of a reel')
  await userEvent.clear(reel)
  await userEvent.type(reel, '55')

  expect(screen.getByText('Type it as minutes and seconds, like 1:05.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  await userEvent.clear(reel)
  await userEvent.type(reel, '0:55')
  expect(screen.getByRole('button', { name: 'Save' })).toBeEnabled()
})

test('"Saved." goes once the form is changed again', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const minutes = await screen.findByLabelText('Usual session length, in minutes')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Saved.')

  await userEvent.type(minutes, '5')
  expect(screen.queryByRole('status')).not.toBeInTheDocument()
})

test('Advanced is saved with the rest, and says what it brings', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const advanced = await screen.findByRole('switch', { name: 'Advanced' })
  expect(advanced).not.toBeChecked()
  expect(screen.getByText(/comes up about twice as often/)).toBeInTheDocument()
  await userEvent.click(advanced)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([expect.objectContaining({ advanced: true })]))
})

test('Tune keys shows only with Advanced on, and is saved with the rest', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  await screen.findByRole('switch', { name: 'Advanced' })
  expect(screen.queryByRole('switch', { name: 'Tune keys' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('switch', { name: 'Advanced' }))
  await userEvent.click(screen.getByRole('switch', { name: 'Tune keys' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([expect.objectContaining({ advanced: true, tuneKeys: true, restSeconds: 120 })]))
})

test('the rest between items steps by half a minute, from off to ten minutes, 2:00 to start with', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const rest = await screen.findByRole('region', { name: 'Rest between items' })
  expect(rest).toHaveTextContent('2:00')
  for (let i = 0; i < 4; i++) await userEvent.click(screen.getByRole('button', { name: 'Half a minute less rest' }))
  expect(rest).toHaveTextContent('Off')
  expect(screen.getByRole('button', { name: 'Half a minute less rest' })).toBeDisabled()
  await userEvent.click(screen.getByRole('button', { name: 'Half a minute more rest' }))
  expect(rest).toHaveTextContent('0:30')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect(saved[0]).toMatchObject({ restSeconds: 30 })
})

// Builder note 50: each save is made from the settings' version, and the next from the version the
// save gave back, so saving twice works; a save after another device's is refused, in Connor's words.
test('saves send the version they were made from, and a save after another device\'s is refused', async () => {
  const sent: (string | null)[] = []
  let stored = 3
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/settings' && init?.method === 'PUT') {
      const match = new Headers(init.headers).get('If-Match')
      sent.push(match)
      if (match !== `"${stored}"`) {
        return Response.json({ detail: 'This was changed on another device. Reload to see the latest.' }, { status: 409 })
      }
      stored++
      return Response.json({ ...JSON.parse(String(init.body)), version: stored })
    }
    if (path === '/api/settings') {
      return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: { REEL: 50 },
        piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 }, version: 3 })
    }
    if (path === '/api/tune-types') return Response.json(types)
    throw new Error(`Unexpected call to ${path}`)
  }))
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const minutes = await screen.findByLabelText('Usual session length, in minutes')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
  await userEvent.type(minutes, '5')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(sent).toEqual(['"3"', '"4"']))
  expect(await screen.findByRole('status')).toHaveTextContent('Saved.')

  // Another device saves meanwhile: this one's next save is refused, and says so.
  stored = 9
  await userEvent.type(minutes, '0')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  expect(await screen.findByText('This was changed on another device. Reload to see the latest.')).toBeInTheDocument()
})

// Builder note 55: three tabs, opening on Practice; the arrow keys move between them; a change
// not yet saved on Practice is kept while another tab is open; Save isn't on Account.
test('Settings has three tabs, and a change not yet saved is kept while another is open', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} />)

  const tabs = await screen.findAllByRole('tab')
  expect(tabs.map((tab) => tab.textContent)).toEqual(['Practice', 'Dates', 'Account'])
  expect(screen.getByRole('tab', { name: 'Practice' })).toHaveAttribute('aria-selected', 'true')
  expect(screen.getByRole('tablist', { name: 'Settings' })).toBeInTheDocument()

  const minutes = screen.getByRole('spinbutton', { name: 'Usual session length, in minutes' })
  await userEvent.clear(minutes)
  await userEvent.type(minutes, '45')

  await userEvent.click(screen.getByRole('tab', { name: 'Account' }))
  expect(screen.getByRole('tab', { name: 'Account' })).toHaveAttribute('aria-selected', 'true')
  expect(screen.queryByRole('spinbutton', { name: 'Usual session length, in minutes' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()

  // The arrow keys: left from Account is Dates, Home is Practice.
  await userEvent.keyboard('{ArrowLeft}')
  expect(screen.getByRole('tab', { name: 'Dates' })).toHaveAttribute('aria-selected', 'true')
  expect(screen.getByRole('tab', { name: 'Dates' })).toHaveFocus()
  expect(await screen.findByRole('button', { name: 'Add a date' })).toBeInTheDocument()
  await userEvent.keyboard('{Home}')

  expect(screen.getByRole('spinbutton', { name: 'Usual session length, in minutes' })).toHaveValue(45)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toEqual([expect.objectContaining({ usualMinutes: 45 })]))
})

// Builder note 54: the dates save themselves, so Save is on Practice alone, and a save there leaves
// the dates alone (datesSeparately), whatever was changed on the Dates tab meanwhile.
test('Save is on Practice alone, and saving there leaves the dates alone', async () => {
  vi.mocked(fetch).mockImplementationOnce(async () => Response.json({ usualMinutes: 30, targetDate: '2026-12-20',
    targetName: 'Christmas concert', usualLengths: { REEL: 50 }, piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 } }))
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  await screen.findByRole('button', { name: 'Add a date' })
  expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('tab', { name: 'Practice' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([expect.objectContaining({
    datesSeparately: true, targetDate: '2026-12-20', targetName: 'Christmas concert' })]))
})

// Builder note 54, part 3: "Send a calendar" on the Dates tab, with the assistant on, sends the file
// to the assistant, whose dates card then adds them; without the assistant it isn't offered.
test('"Send a calendar" sends the file to the assistant, and only with the assistant on', async () => {
  const sent: unknown[] = []
  const fallback = vi.mocked(fetch).getMockImplementation()
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    if (path === '/api/assistant') {
      return Response.json({ enabled: true, allowance: { used: 0, limit: 100, left: 100, startsAgain: '2027-01-01' } })
    }
    if (path === '/api/assistant/messages') {
      sent.push(JSON.parse(String(init?.body)))
      return Response.json({ text: 'I found no dates in that file.', stoppedEarly: false, proposals: [],
        allowance: { used: 1, limit: 100, left: 99, startsAgain: '2027-01-01' } })
    }
    if (fallback === undefined) throw new Error('No made-up server')
    return fallback(path as string, init)
  })
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  await userEvent.upload(await screen.findByLabelText('Calendar'),
    new File(['BEGIN:VCALENDAR\nEND:VCALENDAR'], 'season.ics', { type: 'text/calendar' }))

  expect(await screen.findByText('I found no dates in that file.')).toBeInTheDocument()
  expect(sent).toEqual([expect.objectContaining({ file: expect.objectContaining({ name: 'season.ics' }) })])
})

test('no "Send a calendar" without the assistant', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)
  await screen.findByRole('button', { name: 'Add a date' })
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([path]) => path === '/api/assistant')).toBe(true))
  expect(screen.queryByRole('button', { name: 'Send a calendar' })).not.toBeInTheDocument()
})
