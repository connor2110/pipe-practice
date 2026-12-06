import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { LoggedSession, PracticeCalendar, Progress as ProgressData } from '../api'
import { Progress } from './Progress'

// Made-up practice: three nights, one in November.
const calendars: Record<string, PracticeCalendar> = {
  '2026-12': { month: '2026-12', practised: ['2026-12-02', '2026-12-05'], firstPractised: '2026-11-28' },
  '2026-11': { month: '2026-11', practised: ['2026-11-28'], firstPractised: '2026-11-28' },
}
const progress: ProgressData = {
  streaks: { current: 0, longest: 1 }, nextPlan: null,
  tunes: [
    { id: 1, name: '2/4 March A', type: 'MARCH_2_4', inRotation: true, plays: 2, lastPlayed: '2026-12-05', behind: false },
    { id: 2, name: 'Strathspey A', type: 'STRATHSPEY', inRotation: true, plays: 1, lastPlayed: '2026-12-02', behind: false },
    { id: 3, name: 'Reel A', type: 'REEL', inRotation: true, plays: 2, lastPlayed: '2026-12-05', behind: false },
  ],
  fixedSets: [{ id: 9, name: 'Practice Medley', inRotation: true, plays: 1, lastPlayed: '2026-12-05', behind: false }],
}
const night: LoggedSession = {
  id: 7, date: '2026-12-05', lengthMinutes: 30, sessionPlanId: 1, items: [
    { fixedSetId: null, tunes: [{ tuneId: 1, played: true }, { tuneId: 2, played: false }, { tuneId: 3, played: true }] },
    { fixedSetId: 9, tunes: [{ tuneId: 1, played: true }, { tuneId: 3, played: true }] },
  ],
}

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    if (path.startsWith('/api/progress/calendar')) {
      return Response.json(calendars[new URLSearchParams(path.split('?')[1]).get('month') ?? ''])
    }
    if (path.startsWith('/api/progress')) return Response.json(progress)
    if (path.startsWith('/api/sessions?')) return Response.json([night])
    if (path === '/api/tune-types') return Response.json([])
    throw new Error(`Unexpected call to ${path}`)
  }))
})

test('the calendar shows this month, Monday first, practised dates as circles, and a count', async () => {
  render(<Progress date="2026-12-06" />)

  const calendar = await screen.findByRole('region', { name: 'Practice calendar' })
  expect(within(calendar).getByRole('heading', { name: 'December 2026' })).toBeInTheDocument()
  expect(await within(calendar).findByText('2 of 31 days')).toBeInTheDocument()
  // 1 December 2026 is a Tuesday: one blank before it.
  const days = within(calendar).getAllByRole('listitem')
  expect(days).toHaveLength(31)
  expect(within(calendar).getByRole('button', { name: '2 December, practised' })).toHaveClass('practised')
  expect(within(calendar).getByRole('button', { name: '5 December, practised' })).toBeInTheDocument()
  expect(within(calendar).getByLabelText('3 December')).not.toHaveClass('practised')
  expect(within(calendar).getByLabelText('6 December')).toHaveClass('today')
  expect(within(calendar).getByLabelText('7 December')).toHaveClass('future')
  expect(within(calendar).getByRole('button', { name: 'Next month' })).toBeDisabled()
})

test('the arrows go back to the first practised month and no further', async () => {
  render(<Progress date="2026-12-06" />)
  const calendar = await screen.findByRole('region', { name: 'Practice calendar' })
  await userEvent.click(await within(calendar).findByRole('button', { name: 'Previous month' }))

  expect(within(calendar).getByRole('heading', { name: 'November 2026' })).toBeInTheDocument()
  expect(await within(calendar).findByRole('button', { name: '28 November, practised' })).toBeInTheDocument()
  expect(within(calendar).getByText('1 of 30 days')).toBeInTheDocument()
  expect(within(calendar).getByRole('button', { name: 'Previous month' })).toBeDisabled()
  expect(within(calendar).getByRole('button', { name: 'Next month' })).toBeEnabled()
})

test("tapping a practised date opens that night's log, played, part played and sets by name", async () => {
  render(<Progress date="2026-12-06" />)
  await userEvent.click(await screen.findByRole('button', { name: '5 December, practised' }))

  expect(await screen.findByRole('heading', { name: 'Saturday 5 December' })).toBeInTheDocument()
  expect(await screen.findByRole('listitem', { name: '2/4 March A, Strathspey A, Reel A: part played' })).toHaveTextContent(
    'Played 2/4 March A, Reel A; not Strathspey A')
  expect(screen.getByRole('listitem', { name: 'Practice Medley: played' })).toHaveTextContent('2/4 March A, Reel A')
  await userEvent.click(screen.getByRole('button', { name: 'Back to Progress' }))
  expect(await screen.findByRole('region', { name: 'Practice calendar' })).toBeInTheDocument()
})
