import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { TuneTypeInfo } from '../api'
import { daysBefore, daysBetween, Settings } from './Settings'

const types: TuneTypeInfo[] = [
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'PIOBAIREACHD', name: 'piobaireachd', defaultLengthSeconds: null },
]

let saved: unknown[]

beforeEach(() => {
  saved = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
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

test('a date to be ready for needs a name, and says how far off its fortnight is', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  const dateField = await screen.findByLabelText('Date')
  await userEvent.type(dateField, '2026-12-12')
  expect(screen.getByText('Give the date a name.')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  expect(screen.getByText(/7 days away\. Its fortnight began on Sunday 29 November\./)).toBeInTheDocument()

  await userEvent.type(screen.getByLabelText('Name'), 'Winter competition')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([
    { usualMinutes: 30, targetDate: '2026-12-12', targetName: 'Winter competition', usualLengths: { REEL: 50 },
      piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 }, advanced: false, tuneKeys: false, restSeconds: 120 },
  ]))
  expect(screen.getByRole('status')).toHaveTextContent('Saved.')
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
    { usualMinutes: 45, targetDate: null, targetName: null, usualLengths: { REEL: 55 },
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
  expect(screen.getByRole('textbox', { name: 'Name' })).toBeInTheDocument()
  await userEvent.keyboard('{Home}')

  expect(screen.getByRole('spinbutton', { name: 'Usual session length, in minutes' })).toHaveValue(45)
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toEqual([expect.objectContaining({ usualMinutes: 45 })]))
})

// drone's review of #157: one Save covers both tabs, so a half-filled date on Dates holds Save back
// on Practice too, and Practice says why and where; once the date is whole, saving from Dates
// saves the Practice change made earlier as well.
test('Save says when it waits for the other tab, and saving from either saves both', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="dates" />)

  await userEvent.type(await screen.findByRole('textbox', { name: 'Name' }), 'Winter competition')
  await userEvent.click(screen.getByRole('tab', { name: 'Practice' }))
  const minutes = screen.getByRole('spinbutton', { name: 'Usual session length, in minutes' })
  await userEvent.clear(minutes)
  await userEvent.type(minutes, '40')

  expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
  expect(screen.getByText('Save waits for the Dates tab: the date needs a day.')).toBeVisible()

  await userEvent.click(screen.getByRole('tab', { name: 'Dates' }))
  expect(screen.queryByText(/Save waits for/)).not.toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Date'), '2027-03-14')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toEqual([expect.objectContaining({
    usualMinutes: 40, targetName: 'Winter competition', targetDate: '2027-03-14' })]))
  expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
})
