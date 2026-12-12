import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { Item, Recommendation } from '../api'
import { itemsNotIn, listNames, thenLine } from './Choices'

// Made-up items.
const msr = (n: number): Item => ({
  kind: 'FORMAT', format: 'msr', type: null, fixedSetId: null, name: 'MSR', lengthSeconds: 225,
  tunes: [
    { id: 10 + n, name: `2/4 March ${n}`, type: 'MARCH_2_4', lengthSeconds: 110 },
    { id: 20 + n, name: `Strathspey ${n}`, type: 'STRATHSPEY', lengthSeconds: 65 },
    { id: 30 + n, name: `Reel ${n}`, type: 'REEL', lengthSeconds: 50 },
  ],
})
const piobaireachd: Item = {
  kind: 'TYPE', format: null, type: 'PIOBAIREACHD', fixedSetId: null, name: 'Piobaireachd', lengthSeconds: 420,
  tunes: [{ id: 40, name: 'Piobaireachd A', type: 'PIOBAIREACHD', lengthSeconds: 420 }],
}
const jigs: Item = {
  kind: 'TYPE', format: null, type: 'JIG_6_8', fixedSetId: null, name: 'Jigs', lengthSeconds: 130,
  tunes: [{ id: 50, name: 'Jig A', type: 'JIG_6_8', lengthSeconds: 65 }, { id: 51, name: 'Jig B', type: 'JIG_6_8', lengthSeconds: 65 }],
}

/** A made-up recommendation; the date's report for the plan as planned is the same unless given. */
function recommendation(change: Partial<Recommendation>): Recommendation {
  return {
    plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 870, items: [msr(1), msr(2), piobaireachd],
    notices: [], suggestion: null, longerThanSession: [], dateReport: null, streaks: { current: 0, longest: 0 },
    dateReportAsPlanned: change.dateReport ?? null,
    ...change,
  }
}

const shorter = recommendation({
  lengthSeconds: 720,
  suggestion: { changes: [{ blockIndex: 0, from: 2, to: 1 }], items: [msr(1), piobaireachd], totalSeconds: 645 },
})

let answer: Recommendation
let asked: unknown[]

beforeEach(() => {
  asked = []
  localStorage.clear()
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/sessions/recommend') {
      asked.push(JSON.parse(String(init?.body)))
      return Response.json(answer)
    }
    if ((init?.method ?? 'GET') === 'GET') {
      if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: null, tunes: [], fixedSets: [] })
      if (path === '/api/session-plans') return Response.json([{ id: 1, name: 'Plan A', rotationOrder: 1, blocks: [] }])
      return Response.json([])
    }
    return Response.json({ id: 42 }, { status: 201 })
  }))
})

test('a shorter night suggests whole items to drop, and nothing changes until the piper answers', async () => {
  answer = shorter
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Shorter night' })
  expect(within(choice).getByText('Over by 2:30')).toBeInTheDocument()
  expect(choice).toHaveTextContent('Drop MSR, to make it 10:45 of 12:00. MSR and Piobaireachd stay.')
  expect(screen.getAllByText('(suggested for dropping)')).toHaveLength(1)
  // The answer is the primary button while it's pending; "Start playing" waits.
  expect(screen.getByRole('button', { name: 'Start playing' })).not.toHaveClass('primary-button')

  await userEvent.click(within(choice).getByRole('button', { name: 'Drop it' }))

  expect(screen.queryByRole('region', { name: 'Shorter night' })).not.toBeInTheDocument()
  expect(screen.getByText('10:45 of 12:00 planned')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Start playing' })).toHaveClass('primary-button')
})

test('"Keep it all" keeps the plan as it is', async () => {
  answer = shorter
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Keep it all' }))

  expect(screen.getByText('14:30 of 12:00 planned')).toBeInTheDocument()
  expect(screen.queryByText('(suggested for dropping)')).not.toBeInTheDocument()
})

test('a longer night offers whole items that fit', async () => {
  answer = recommendation({
    lengthSeconds: 2700,
    suggestion: { changes: [], items: [msr(1), msr(2), jigs, piobaireachd], totalSeconds: 1000 },
  })
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Longer night' })
  expect(within(choice).getByText('Room for 30:30 more')).toBeInTheDocument()
  expect(choice).toHaveTextContent('JigsJig A, Jig B')
  await userEvent.click(within(choice).getByRole('button', { name: 'Add it' }))

  expect(screen.getByText('Jig A')).toBeInTheDocument()
})

test('before a date, what still needs a play is offered; "Not tonight" leaves the plan alone', async () => {
  answer = recommendation({
    dateReport: {
      targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
      tunesStillToPlay: [33], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
    },
  })
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Date coming' })
  expect(within(choice).getByText('7 days to Winter competition')).toBeInTheDocument()
  expect(choice).toHaveTextContent("2 still need a play and aren't in tonight's plan. 1 more comes up in the sessions before then.")
  // "Start playing" stays the one primary button.
  expect(screen.getByRole('button', { name: 'Start playing' })).toHaveClass('primary-button')
  await userEvent.click(within(choice).getByRole('button', { name: 'Add the other 2' }))

  expect(screen.getByText('Jig B')).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Date coming' })).not.toBeInTheDocument()
})

// Builder note 54: another date inside the same fortnight gets one small line under the tag.
test('a second date inside the fortnight is named under the first', async () => {
  answer = recommendation({
    dateReport: {
      targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
      tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
      nextDate: '2026-12-15', nextName: 'Christmas concert',
    },
  })
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Date coming' })
  expect(within(choice).getByText('Then Christmas concert, 3 days later.')).toBeInTheDocument()
  expect(thenLine('Burns night', '2027-01-24', '2027-01-25')).toBe('Then Burns night, 1 day later.')
})

test('with no second date, or a copy kept from before several dates, there is no line', async () => {
  answer = recommendation({
    dateReport: {
      targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
      tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
    },
  })
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Date coming' })
  expect(within(choice).queryByText(/^Then /)).not.toBeInTheDocument()
})

test('tonight\'s length can be changed, and the session is recommended again', async () => {
  answer = recommendation({})
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: '30:00' }))
  await userEvent.click(screen.getByRole('button', { name: '45 min' }))

  await screen.findByRole('heading', { name: 'Tonight' })
  expect(asked).toEqual([{ date: '2026-12-05' }, { date: '2026-12-05', minutes: 45 }])
})

test('once a tune is ticked, tonight is settled and the suggestions go', async () => {
  answer = shorter
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: '2/4 March 1: not played' }))

  expect(screen.queryByRole('region', { name: 'Shorter night' })).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: '12:00' })).toBeDisabled()
})

test('after a reload, tonight keeps the items as answered, not as first suggested', async () => {
  answer = shorter
  const first = render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Drop it' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel 1: not played' }))
  // Once the session is in the log, the tab keeps its copy for a reload.
  await waitFor(() => expect(localStorage.getItem('birl.tonight')).not.toBeNull())
  first.unmount()

  render(<App date="2026-12-05" />)

  expect(await screen.findByText('10:45 of 12:00 planned')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Reel 1: played' })).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'Shorter night' })).not.toBeInTheDocument()
  expect(asked).toHaveLength(1)
})

test("answering the date first and then the length keeps the date's extras", async () => {
  answer = recommendation({
    lengthSeconds: 900,
    suggestion: { changes: [{ blockIndex: 0, from: 2, to: 1 }], items: [msr(1), piobaireachd], totalSeconds: 645 },
    dateReport: {
      targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
      tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
    },
  })
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Add the other 2' }))
  await userEvent.click(screen.getByRole('button', { name: 'Drop it' }))

  expect(screen.getByText('Jig A')).toBeInTheDocument()
  expect(screen.queryByText('Reel 2')).not.toBeInTheDocument()
  expect(screen.getByText('12:55 of 15:00 planned')).toBeInTheDocument()
})

test("keeping it all: the date's extras leave out what tonight already has", async () => {
  // Worked out as if MSR 2 were dropped, the extras include its reel; kept, it's already there.
  const reels: Item = {
    kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reels', lengthSeconds: 100,
    tunes: [{ id: 32, name: 'Reel 2', type: 'REEL', lengthSeconds: 50 }, { id: 60, name: 'Reel X', type: 'REEL', lengthSeconds: 50 }],
  }
  answer = recommendation({
    lengthSeconds: 720,
    suggestion: { changes: [{ blockIndex: 0, from: 2, to: 1 }], items: [msr(1), piobaireachd], totalSeconds: 645 },
    dateReport: {
      targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [reels],
      tunesStillToPlay: [22, 61], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
    },
  })
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Keep it all' }))
  const choice = screen.getByRole('region', { name: 'Date coming' })
  expect(choice).toHaveTextContent("1 still needs a play and isn't in tonight's plan. 1 more comes up in the sessions before then.")
  await userEvent.click(within(choice).getByRole('button', { name: 'Add the other 1' }))

  expect(screen.getAllByText('Reel 2')).toHaveLength(1)
  expect(screen.getByText('Reel X')).toBeInTheDocument()
})

test("declining a longer night: the date offers what only the declined items held", async () => {
  // Worked out with the longer night taken, the jigs are in it; for the plan as planned they're not.
  const date = { targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true }
  answer = recommendation({
    lengthSeconds: 2700,
    suggestion: { changes: [], items: [msr(1), msr(2), jigs, piobaireachd], totalSeconds: 1000 },
    dateReport: { ...date, offeredAdditions: [] },
    dateReportAsPlanned: { ...date, offeredAdditions: [jigs] },
  })
  render(<App date="2026-12-05" />)
  await userEvent.click(within(await screen.findByRole('region', { name: 'Longer night' })).getByRole('button', { name: 'No thanks' }))

  const choice = screen.getByRole('region', { name: 'Date coming' })
  expect(choice).toHaveTextContent("2 still need a play and aren't in tonight's plan.")
  await userEvent.click(within(choice).getByRole('button', { name: 'Add the other 2' }))
  expect(screen.getByText('Jig A')).toBeInTheDocument()
})

test("taking a longer night: the date's report is for the night with the items added", async () => {
  const date = { targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true }
  answer = recommendation({
    lengthSeconds: 2700,
    suggestion: { changes: [], items: [msr(1), msr(2), jigs, piobaireachd], totalSeconds: 1000 },
    dateReport: { ...date, offeredAdditions: [] },
    dateReportAsPlanned: { ...date, offeredAdditions: [jigs] },
  })
  render(<App date="2026-12-05" />)
  await userEvent.click(within(await screen.findByRole('region', { name: 'Longer night' })).getByRole('button', { name: 'Add it' }))

  expect(screen.getByRole('region', { name: 'Date coming' }))
    .toHaveTextContent('Everything in rotation has had a play since the fortnight began, or will tonight.')
})

test('items alike: the later ones are the extra ones', () => {
  expect([...itemsNotIn([msr(1), msr(2), piobaireachd], [msr(1), piobaireachd])]).toEqual([1])
  expect(listNames(['MSR'])).toBe('MSR')
  expect(listNames(['MSR', '3/4 marches', 'Piobaireachd'])).toBe('MSR, 3/4 marches and Piobaireachd')
})

test('"Drop something else": the piper picks the items to leave out', async () => {
  answer = shorter
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Shorter night' })
  await userEvent.click(within(choice).getByRole('button', { name: 'Drop something else' }))
  // Start from the suggestion (the second MSR), keep it, and drop the piobaireachd instead.
  await userEvent.click(screen.getByRole('button', { name: 'Keep MSR' }))
  await userEvent.click(screen.getByRole('button', { name: 'Drop Piobaireachd' }))
  expect(choice).toHaveTextContent('that makes it 7:30 of 12:00')
  await userEvent.click(within(choice).getByRole('button', { name: 'Drop it' }))

  expect(screen.queryByText('Piobaireachd A')).not.toBeInTheDocument()
  expect(screen.getByText('7:30 of 12:00 planned')).toBeInTheDocument()
})

test('a drop the piper chose stays when the date is answered after it', async () => {
  answer = { ...shorter, dateReport: {
    targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
    tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
  } }
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Shorter night' })
  await userEvent.click(within(choice).getByRole('button', { name: 'Drop something else' }))
  await userEvent.click(screen.getByRole('button', { name: 'Keep MSR' }))
  await userEvent.click(screen.getByRole('button', { name: 'Drop Piobaireachd' }))
  await userEvent.click(within(choice).getByRole('button', { name: 'Drop it' }))
  await userEvent.click(screen.getByRole('button', { name: 'Add the other 2' }))

  expect(screen.queryByText('Piobaireachd A')).not.toBeInTheDocument()
  expect(screen.getByText('Jig A')).toBeInTheDocument()
  expect(screen.getAllByText('MSR')).toHaveLength(2)
})

test('only the plan’s items can be dropped: not the date’s extras once added', async () => {
  answer = { ...shorter, dateReport: {
    targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [jigs],
    tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true,
  } }
  render(<App date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Add the other 2' }))
  await userEvent.click(screen.getByRole('button', { name: 'Drop something else' }))

  expect(screen.getAllByRole('button', { name: /^(Drop|Keep) (MSR|Piobaireachd)$/ })).toHaveLength(3)
  expect(screen.queryByRole('button', { name: /^(Drop|Keep) Jigs$/ })).not.toBeInTheDocument()
})

test('dropping every planned item isn’t allowed', async () => {
  answer = shorter
  render(<App date="2026-12-05" />)

  const choice = await screen.findByRole('region', { name: 'Shorter night' })
  await userEvent.click(within(choice).getByRole('button', { name: 'Drop something else' }))
  for (const name of ['Drop MSR', 'Drop Piobaireachd']) {
    await userEvent.click(screen.getByRole('button', { name }))
  }

  expect(choice).toHaveTextContent('Keep at least one item to play.')
  expect(within(choice).getByRole('button', { name: /^Drop (it|those)/ })).toBeDisabled()
})
