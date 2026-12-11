import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { App } from '../App'
import type { Item, Progress, Recommendation, Tune } from '../api'
import { swapTune } from './swapTune'

// Made-up session: an MSR and two single reels, from a repertoire of three reels.
const t = (id: number, name: string, type: Item['tunes'][number]['type'], lengthSeconds: number) => ({ id, name, type, lengthSeconds })
const msr: Item = {
  kind: 'FORMAT', format: 'msr', type: null, fixedSetId: null, name: 'MSR', lengthSeconds: 225,
  tunes: [t(1, '2/4 March A', 'MARCH_2_4', 110), t(2, 'Strathspey A', 'STRATHSPEY', 65), t(3, 'Reel A', 'REEL', 50)],
}
const reel = (tune: Item['tunes'][number]): Item =>
  ({ kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reel', lengthSeconds: tune.lengthSeconds, tunes: [tune] })
const recommendation: Recommendation = {
  plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 330,
  items: [msr, reel(t(4, 'Reel B', 'REEL', 55))],
  notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null, streaks: { current: 0, longest: 0 },
}
const tunes: Tune[] = [
  { id: 3, name: 'Reel A', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true, focus: false },
  { id: 4, name: 'Reel B', type: 'REEL', lengthSeconds: 55, parts: 4, notes: '', inRotation: true, focus: false },
  { id: 5, name: 'Reel C', type: 'REEL', lengthSeconds: 60, parts: 4, notes: '', inRotation: true, focus: false },
  { id: 6, name: 'Reel D', type: 'REEL', lengthSeconds: 45, parts: 4, notes: '', inRotation: false, focus: false },
]
const progress: Progress = {
  streaks: { current: 0, longest: 0 }, nextPlan: null, fixedSets: [],
  tunes: tunes.map((tune) => ({ id: tune.id, name: tune.name, type: tune.type, inRotation: tune.inRotation,
    plays: tune.id === 5 ? 0 : 2, lastPlayed: null, behind: false })),
}

let writes: { method: string; path: string; body: unknown }[]
/** How many of the next item changes fail, as the network might. */
let failingReplaces: number
/** How many of the next session starts fail. */
let failingStarts: number
/** What the engine recommends tonight. */
let answer: Recommendation

beforeEach(() => {
  writes = []
  failingReplaces = 0
  failingStarts = 0
  answer = recommendation
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path === '/api/sessions/recommend') return Response.json(answer)
    if (method === 'POST' && path === '/api/sessions' && failingStarts > 0) {
      failingStarts--
      writes.push({ method, path: `${path} (failed)`, body: JSON.parse(String(init?.body)) })
      return Response.json({ detail: 'The server is busy' }, { status: 503 })
    }
    if (path === '/api/sessions/recommend/fill') return Response.json({ item: reel(t(5, 'Reel C', 'REEL', 60)) })
    if (method === 'PUT' && path === '/api/sessions/42/items' && failingReplaces > 0) {
      failingReplaces--
      writes.push({ method, path: `${path} (failed)`, body: JSON.parse(String(init?.body)) })
      return Response.json({ detail: 'The server is busy' }, { status: 503 })
    }
    if (method !== 'GET') {
      const body = JSON.parse(String(init?.body)) as { items?: unknown }
      writes.push({ method, path, body })
      // A start is echoed back, as the API does.
      return Response.json({ id: 42, items: body.items }, { status: method === 'POST' ? 201 : 200 })
    }
    if (path.startsWith('/api/progress')) return Response.json(progress)
    // A piper with tunes has a plan (with none, the app asks for one first: builder note 48).
    if (path.startsWith('/api/session-plans')) return Response.json([{ id: 1, name: 'Plan A', rotationOrder: 1, blocks: [] }])
    if (path === '/api/tunes') return Response.json(tunes)
    if (path === '/api/formats') return Response.json([{ id: 'msr', name: 'MSR', slots: [], builtIn: true }])
    if (path === '/api/tune-types') return Response.json([{ type: 'REEL', name: 'reel', defaultLengthSeconds: 50 }])
    return Response.json([])
  }))
})

test('picking a tune already in tonight\'s session trades the two places', () => {
  const played = [[true, false, false], [false]]
  const swapped = swapTune(recommendation.items, played, 0, 2, t(4, 'Reel B', 'REEL', 55))

  expect(swapped.items[0]?.tunes.map((tune) => tune.name)).toEqual(['2/4 March A', 'Strathspey A', 'Reel B'])
  expect(swapped.items[1]?.tunes.map((tune) => tune.name)).toEqual(['Reel A'])
  expect(swapped.items[0]?.lengthSeconds).toBe(230)
  expect(swapped.played).toEqual(played)
})

test('a ticked tune takes its tick with it when it trades places', () => {
  // Reel B, the second item, was played; then the MSR's Reel A is swapped for it.
  const swapped = swapTune(recommendation.items, [[false, false, false], [true]], 0, 2, t(4, 'Reel B', 'REEL', 55))

  expect(swapped.played).toEqual([[false, false, true], [false]])
})

test('a tune brought in from outside tonight is unplayed, even in a ticked place', () => {
  const swapped = swapTune(recommendation.items, [[true, false, true], [false]], 0, 2, t(5, 'Reel C', 'REEL', 60))

  expect(swapped.items[0]?.tunes.map((tune) => tune.name)).toEqual(['2/4 March A', 'Strathspey A', 'Reel C'])
  expect(swapped.played).toEqual([[true, false, false], [false]])
})

test('swapping a tune while playing: other tunes of the type, fewest plays first; the log gets it', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Swap a tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A' }))

  const choices = (await screen.findAllByRole('button')).filter((b) => b.className.includes('row-button'))
  expect(choices.map((b) => b.textContent)).toEqual([
    'Reel C0, not played yet',
    "Reel BIn tonight's session: they'll trade places2, not played yet",
    'Reel DPaused',
  ])
  expect(screen.getByRole('button', { name: /Reel D/ })).toBeDisabled()
  await userEvent.click(screen.getByRole('button', { name: /Reel C/ }))

  const now = screen.getByRole('region', { name: 'Now playing' })
  expect(within(now).getByText('Reel C')).toBeInTheDocument()
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions', 'PUT /api/sessions/42/items']))
  expect((writes[1]?.body as { tunes: { tuneId: number }[] }[])[0]?.tunes.map((tune) => tune.tuneId)).toEqual([1, 2, 5])
})

test('"Add item" asks the engine to fill one in, counting what\'s already tonight', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  // Each row shows what the engine would pick; the reel row offers Reel C.
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  const reelRow = await within(sheet).findByRole('button', { name: /^A reel/ })
  expect(reelRow).toHaveTextContent('Reel C')
  await userEvent.click(reelRow)

  expect(await screen.findByText('Reel C')).toBeInTheDocument()
  expect(screen.getByText('5:40 of 30:00 planned')).toBeInTheDocument()
  // Nothing is logged until the session starts.
  expect(writes).toEqual([])
})

test("a swap that didn't reach the log goes again with the next tick", async () => {
  failingReplaces = 1
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Swap a tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))
  await waitFor(() => expect(writes.map((w) => w.path)).toContain('/api/sessions/42/items (failed)'))

  await userEvent.click(screen.getByRole('button', { name: 'Played' }))

  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual([
    'POST /api/sessions',
    'PUT /api/sessions/42/items (failed)',
    'PUT /api/sessions/42/items',
  ]))
  // "Played" marks the whole MSR; the items as rewritten carry those ticks, so they aren't sent on
  // their own as well.
  expect((writes[2]?.body as { tunes: { tuneId: number; played: boolean }[] }[])[0]?.tunes.map((tune) => tune.played))
    .toEqual([true, true, true])
})

test('a tick made before a failed start and then a swap: the log gets each tune as the screen has it', async () => {
  failingStarts = 1
  render(<App date="2026-12-05" />)
  // Reel B, the second item, is ticked; the session's start fails.
  await userEvent.click(await screen.findByRole('button', { name: 'Reel B: not played' }))
  await waitFor(() => expect(writes.map((w) => w.path)).toEqual(['/api/sessions (failed)']))
  // Then, playing the MSR, its Reel A is swapped for Reel B: they trade places, tick and all.
  await userEvent.click(screen.getByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Swap a tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel B/ }))

  // "Start playing" tried the start again, with Reel B ticked where it was, and sent its tick while
  // that place still held Reel B; the swap then rewrote the items. Nothing was sent against the old
  // places after the swap.
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual([
    'POST /api/sessions (failed)',
    'POST /api/sessions',
    'PATCH /api/sessions/42/items/1/tunes/0',
    'PUT /api/sessions/42/items',
  ]))
  const shown = (items: { tunes: { tuneId: number; played: boolean }[] }[]) =>
    items.map((item) => item.tunes.map((tune) => `${tune.tuneId}:${tune.played}`))
  expect(shown((writes[1]?.body as { items: { tunes: { tuneId: number; played: boolean }[] }[] }).items))
    .toEqual([['1:false', '2:false', '3:false'], ['4:true']])
  expect(shown(writes[3]?.body as { tunes: { tuneId: number; played: boolean }[] }[]))
    .toEqual([['1:false', '2:false', '4:true'], ['3:false']])
})

test('an item added before starting stays when a suggestion is answered after it', async () => {
  answer = { ...recommendation, lengthSeconds: 2400,
    suggestion: { changes: [{ blockIndex: 1, from: 1, to: 2 }], totalSeconds: 385,
      items: [...recommendation.items, reel(t(6, 'Reel D', 'REEL', 45))] } }
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  // Each row shows what the engine would pick; the reel row offers Reel C.
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  const reelRow = await within(sheet).findByRole('button', { name: /^A reel/ })
  expect(reelRow).toHaveTextContent('Reel C')
  await userEvent.click(reelRow)
  await screen.findByText('Reel C')

  await userEvent.click(screen.getByRole('button', { name: 'No thanks' }))

  expect(screen.getByText('Reel C')).toBeInTheDocument()
})

test('a swap while the session still can’t start: the start carries the swapped tunes and ticks', async () => {
  failingStarts = 2
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Reel B: not played' }))
  await userEvent.click(screen.getByRole('button', { name: 'Start playing' }))
  await waitFor(() => expect(writes.map((w) => w.path)).toEqual(['/api/sessions (failed)', '/api/sessions (failed)']))
  await userEvent.click(screen.getByRole('button', { name: 'Swap a tune' }))
  await userEvent.click(screen.getByRole('button', { name: 'Reel A' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel B/ }))

  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual([
    'POST /api/sessions (failed)',
    'POST /api/sessions (failed)',
    'POST /api/sessions',
  ]))
  const logged = (writes[2]?.body as { items: { tunes: { tuneId: number; played: boolean }[] }[] }).items
  expect(logged.map((item) => item.tunes.map((tune) => `${tune.tuneId}:${tune.played}`)))
    .toEqual([['1:false', '2:false', '4:true'], ['3:false']])
})

test('"One tune of my choosing": a tune is added on its own', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  await userEvent.click(await within(sheet).findByRole('button', { name: 'One tune of my choosing' }))

  const choose = screen.getByRole('dialog', { name: 'A tune of your choosing' })
  expect(within(choose).queryByRole('button', { name: /^Reel D/ })).not.toBeInTheDocument()
  await userEvent.click(within(choose).getByRole('button', { name: /^Reel C/ }))

  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(screen.getByText('Reel C')).toBeInTheDocument()
  expect(screen.getByText('5:40 of 30:00 planned')).toBeInTheDocument()
})

test('"One tune of my choosing": a tune already tonight can be picked again, for a deliberate repeat', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  await userEvent.click(await within(sheet).findByRole('button', { name: 'One tune of my choosing' }))

  const choose = screen.getByRole('dialog', { name: 'A tune of your choosing' })
  const reelA = within(choose).getByRole('button', { name: /^Reel A/ })
  expect(reelA).toBeEnabled()
  expect(reelA).toHaveTextContent("In tonight's session")
  await userEvent.click(reelA)

  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(screen.getAllByText('Reel A')).toHaveLength(2)
})

test('swapping the second copy of a repeated tune before the start swaps that copy', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  await userEvent.click(await within(sheet).findByRole('button', { name: 'One tune of my choosing' }))
  await userEvent.click(within(screen.getByRole('dialog', { name: 'A tune of your choosing' })).getByRole('button', { name: /^Reel A/ }))

  const swaps = screen.getAllByRole('button', { name: 'Swap Reel A' })
  expect(swaps).toHaveLength(2)
  await userEvent.click(swaps[1] as HTMLElement)
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions']))
  const started = writes[0]?.body as { items: { tunes: { tuneId: number }[] }[] }
  expect(started.items.map((item) => item.tunes.map((tune) => tune.tuneId))).toEqual([[1, 2, 3], [4], [5]])
})

test('a tune can be swapped from the overview before the session starts, and the start carries it', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Swap Reel A' }))
  // The overview said which tune, so there's no "Which one?".
  expect(screen.queryByText('Which one?')).not.toBeInTheDocument()
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))

  expect(await screen.findByText('Reel C')).toBeInTheDocument()
  expect(screen.queryByText('Reel A')).not.toBeInTheDocument()
  // The block's time and tonight's total take the new tune's length.
  expect(screen.getByText('4:50 of 30:00 planned')).toBeInTheDocument()
  expect(writes).toEqual([])

  await userEvent.click(screen.getByRole('button', { name: 'Start playing' }))
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions']))
  const started = writes[0]?.body as { items: { tunes: { tuneId: number }[] }[] }
  expect(started.items[0]?.tunes.map((tune) => tune.tuneId)).toEqual([1, 2, 5])
})

test('a swap made before the start is kept when an item is added afterwards', async () => {
  const fetchAll = vi.mocked(fetch).getMockImplementation()
  if (fetchAll === undefined) throw new Error('fetch is stubbed in beforeEach')
  vi.mocked(fetch).mockImplementation(async (path, init) => String(path) === '/api/sessions/recommend/fill'
    ? Response.json({ item: reel(t(7, 'Reel E', 'REEL', 40)) })
    : fetchAll(path, init))
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Swap Reel A' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Add item' }))
  const sheet = await screen.findByRole('dialog', { name: 'Add to tonight' })
  await userEvent.click(await within(sheet).findByRole('button', { name: /^A reel/ }))

  expect(await screen.findByText('Reel E')).toBeInTheDocument()
  expect(screen.getByText('Reel C')).toBeInTheDocument()
  expect(screen.queryByText('Reel A')).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Start playing' }))
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions']))
  const started = writes[0]?.body as { items: { tunes: { tuneId: number }[] }[] }
  expect(started.items.map((item) => item.tunes.map((tune) => tune.tuneId))).toEqual([[1, 2, 5], [4], [7]])
})

test('swapping from the overview during the session: back to the overview, and the log gets it', async () => {
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))
  await userEvent.click(screen.getByRole('button', { name: 'Whole session' }))
  await userEvent.click(screen.getByRole('button', { name: 'Swap Reel B' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))

  expect(await screen.findByRole('button', { name: 'Swap Reel C' })).toBeInTheDocument()
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions', 'PUT /api/sessions/42/items']))
  expect((writes[1]?.body as { tunes: { tuneId: number }[] }[])[1]?.tunes.map((tune) => tune.tuneId)).toEqual([5])
})

test('a played tune and a fixed set\'s tunes have no swap button', async () => {
  const set: Item = {
    kind: 'FIXED_SET', format: null, type: null, fixedSetId: 7, name: 'Competition set', lengthSeconds: 60,
    tunes: [t(5, 'Reel C', 'REEL', 60)],
  }
  answer = { ...recommendation, items: [...recommendation.items, set] }
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Reel B: not played' }))

  expect(screen.queryByRole('button', { name: 'Swap Reel B' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Swap Reel C' })).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Swap Reel A' })).toBeInTheDocument()
})

/** Reel A, Reel B, Reel A again (its type ran out), on a night that's too short: the suggestion drops one. */
function shortNightWithARepeat(): Recommendation {
  const items = [reel(t(3, 'Reel A', 'REEL', 50)), reel(t(4, 'Reel B', 'REEL', 55)), reel(t(3, 'Reel A', 'REEL', 50))]
  return { ...recommendation, lengthSeconds: 120, totalSeconds: 155, items,
    suggestion: { changes: [{ blockIndex: 0, from: 3, to: 2 }], items: items.slice(0, 2), totalSeconds: 105 } }
}

test('a swap before the start stays with its own item when the piper drops another copy of the tune', async () => {
  answer = shortNightWithARepeat()
  render(<App date="2026-12-05" />)
  // The third item is suggested for dropping, so only the first Reel A offers a swap.
  await userEvent.click(await screen.findByRole('button', { name: 'Swap Reel A' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))
  // Then the piper drops the first item, the one swapped, and keeps the third.
  await userEvent.click(await screen.findByRole('button', { name: 'Drop something else' }))
  await userEvent.click(screen.getAllByRole('button', { name: 'Drop Reel' })[0] as HTMLElement)
  await userEvent.click(screen.getAllByRole('button', { name: 'Keep Reel' })[1] as HTMLElement)
  await userEvent.click(screen.getByRole('button', { name: 'Drop it' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  // The swap went with its item: the third item's Reel A is untouched.
  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions']))
  const started = writes[0]?.body as { items: { tunes: { tuneId: number }[] }[] }
  expect(started.items.map((item) => item.tunes.map((tune) => tune.tuneId))).toEqual([[4], [3]])
})

test('a swap before the start is kept when the piper takes the suggested drop', async () => {
  answer = shortNightWithARepeat()
  render(<App date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Swap Reel B' }))
  await userEvent.click(await screen.findByRole('button', { name: /Reel C/ }))
  await userEvent.click(await screen.findByRole('button', { name: 'Drop it' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Start playing' }))

  await waitFor(() => expect(writes.map((w) => `${w.method} ${w.path}`)).toEqual(['POST /api/sessions']))
  const started = writes[0]?.body as { items: { tunes: { tuneId: number }[] }[] }
  expect(started.items.map((item) => item.tunes.map((tune) => tune.tuneId))).toEqual([[3], [5]])
})
