import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { Piper, Pipers } from '../api'
import { PipersAdmin } from './PipersAdmin'

// Builder note 57: who signed up and how much they use Birl, for the admin. Counts and days only.
// Everyone here is made up.

function piper(n: number, change: Partial<Piper> = {}): Piper {
  return { name: `Made-up Piper ${n}`, email: `piper${n}@example.com`, emailHidden: false, signedUp: '2026-12-10',
    service: 'Google', lastPractised: '2026-12-11', nightsLastFourWeeks: 3, tunes: 12, assistantMessages: 4, ...change }
}

function answer(body: Pipers | null) {
  const asked: string[] = []
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    asked.push(path)
    if (body === null) return Response.json({ detail: 'Not found' }, { status: 404 })
    return Response.json(path.endsWith('?all=true') ? { ...body, pipers: [...body.pipers, piper(7)], more: false } : body)
  }))
  return asked
}

const figures = { signedUp: 12, newThisWeek: 3, practisedThisWeek: 9, assistantMessagesThisMonth: 62 }

test('one plain sentence of totals, the number signed up by the heading, and a row per piper', async () => {
  answer({ figures, allowance: 100, more: false, pipers: [
    piper(1),
    piper(2, { name: null, email: null, emailHidden: true, service: 'Apple', lastPractised: null, nightsLastFourWeeks: 0,
      tunes: 0, assistantMessages: 0 }),
  ] })
  render(<PipersAdmin />)

  expect(await screen.findByText('3 new and 9 practised in the last 7 days. 62 assistant messages this month.')).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: /^Pipers\s*12$/ })).toBeInTheDocument()
  const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1)
  expect(rows.map((row) => within(row).getAllByRole('cell').map((cell) => cell.textContent))).toEqual([
    ['Made-up Piper 1piper1@example.com', '10 Dec 2026', 'Google', '11 Dec 2026', '3', '12', '4 of 100'],
    ['No name givenHidden by Apple', '10 Dec 2026', 'Apple', 'Never', '0', '0', '0 of 100'],
  ])
  expect(screen.queryByRole('button', { name: 'Show all' })).not.toBeInTheDocument()
})

test('six rows, then "Show all" asks for the rest', async () => {
  const asked = answer({ figures, allowance: 100, more: true, pipers: [1, 2, 3, 4, 5, 6].map((n) => piper(n)) })
  render(<PipersAdmin />)

  await userEvent.click(await screen.findByRole('button', { name: 'Show all' }))
  expect(await screen.findByText('Made-up Piper 7')).toBeInTheDocument()
  expect(asked).toEqual(['/api/admin/pipers', '/api/admin/pipers?all=true'])
})

test('nothing at all where the server has it off', async () => {
  answer(null)
  const { container } = render(<PipersAdmin />)
  await vi.waitFor(() => expect(container).toBeEmptyDOMElement())
})
