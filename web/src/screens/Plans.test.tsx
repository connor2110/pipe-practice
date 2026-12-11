import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { FixedSet, Format, SessionPlan, TuneTypeInfo } from '../api'
import { nextPlanName, Plans } from './Plans'

// Made-up data.
const planA: SessionPlan = {
  id: 1, name: 'Plan A', rotationOrder: 1,
  blocks: [
    { kind: 'TYPE', format: null, type: 'MARCH_3_4', size: 3, fixedSetId: null, count: 1 },
    { kind: 'FORMAT', format: 'msr', type: null, size: null, fixedSetId: null, count: 2 },
  ],
}
const types: TuneTypeInfo[] = [
  { type: 'MARCH_2_4', name: '2/4 march', defaultLengthSeconds: 110 },
  { type: 'MARCH_3_4', name: '3/4 march', defaultLengthSeconds: 70 },
  { type: 'STRATHSPEY', name: 'strathspey', defaultLengthSeconds: 65 },
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  {
    type: 'PIOBAIREACHD', name: 'piobaireachd', defaultLengthSeconds: null,
    lengthChoices: [{ size: 'SHORT', lengthSeconds: 420 }, { size: 'MEDIUM', lengthSeconds: 720 }, { size: 'LONG', lengthSeconds: 1200 }],
  },
]
const formats: Format[] = [
  { id: 'msr', name: 'MSR', slots: ['MARCH_2_4', 'STRATHSPEY', 'REEL'], builtIn: true },
  { id: 'hornpipe-and-jig', name: 'Hornpipe & Jig', slots: ['HORNPIPE', 'JIG_6_8'], builtIn: true },
]
const fixedSets: FixedSet[] = []

let saved: { method: string; path: string; body: unknown }[]

beforeEach(() => {
  saved = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET') {
      saved.push({ method, path, body: JSON.parse(String(init?.body)) })
      return Response.json({ ...planA, id: 2 })
    }
    if (path === '/api/session-plans') return Response.json([planA])
    if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: { id: 1, name: 'Plan A' }, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json(fixedSets)
    if (path === '/api/settings') return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
    throw new Error(`Unexpected call to ${path}`)
  }))
})

test('a plan shows its blocks, their rough lengths and the total against the usual length', async () => {
  render(<Plans date="2026-12-05" />)

  const plan = await screen.findByRole('region', { name: 'Plan A' })
  expect(within(plan).getByText('3/4 marches')).toBeInTheDocument()
  // Three 3/4 marches are one block: its time is theirs added together.
  expect(within(plan).getByText('3 tunes, about 3:30')).toBeInTheDocument()
  expect(within(plan).getByText('About 3:45')).toBeInTheDocument()
  expect(within(plan).getByText('Usual length 30:00; this plan about 11:00')).toBeInTheDocument()
  expect(screen.getByText('Next in the rotation: Plan A')).toBeInTheDocument()
  // Nothing changed yet, so nothing to save.
  expect(within(plan).queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
})

test('the stepper changes how many, and Save sends the plan', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'One more MSR' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect(saved[0]).toMatchObject({ method: 'PUT', path: '/api/session-plans/1' })
  expect((saved[0]?.body as { blocks: { count: number }[] }).blocks.map((block) => block.count)).toEqual([1, 3])
})

test('a block can be moved with its grip', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Move 3/4 marches' }))
  await userEvent.click(screen.getByRole('button', { name: 'Move 3/4 marches down' }))
  // Tapping the grip again finishes moving; the stepper comes back.
  await userEvent.click(screen.getByRole('button', { name: 'Move 3/4 marches' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: { kind: string }[] }).blocks.map((block) => block.kind)).toEqual(['FORMAT', 'TYPE'])
})

/** Rows 60px tall, one under another, as a phone would lay them out. */
function laidOut() {
  return vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    const index = this.parentElement ? [...this.parentElement.children].indexOf(this) : 0
    return { top: index * 60, height: 60, bottom: index * 60 + 60, left: 0, right: 300, width: 300, x: 0, y: index * 60 } as DOMRect
  })
}

test('a block can be dragged by its grip to a new place', async () => {
  const layout = laidOut()
  render(<Plans date="2026-12-05" />)
  const grip = await screen.findByRole('button', { name: 'Move 3/4 marches' })

  fireEvent.pointerDown(grip, { button: 0, pointerId: 1, clientY: 30 })
  fireEvent.pointerMove(grip, { pointerId: 1, clientY: 60 })
  // While dragging, the row lifts; the one below moves aside once the row is past its middle.
  const rows = within(screen.getByRole('region', { name: 'Plan A' })).getAllByRole('listitem')
  expect(rows[0]).toHaveAttribute('data-dragging', 'true')
  expect(rows[1]).not.toHaveStyle({ transform: 'translateY(-60px)' })
  fireEvent.pointerMove(grip, { pointerId: 1, clientY: 100 })
  expect(rows[1]).toHaveStyle({ transform: 'translateY(-60px)' })
  fireEvent.pointerUp(grip, { pointerId: 1, clientY: 100 })
  fireEvent.click(grip)

  // A drag isn't a tap: the stepper stays, rather than the arrows.
  expect(screen.getByRole('group', { name: 'How many: 3/4 marches' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Move 3/4 marches down' })).not.toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: { kind: string }[] }).blocks.map((block) => block.kind)).toEqual(['FORMAT', 'TYPE'])
  layout.mockRestore()
})

test('a small wobble on the grip is a tap, not a drag', async () => {
  const layout = laidOut()
  render(<Plans date="2026-12-05" />)
  const grip = await screen.findByRole('button', { name: 'Move 3/4 marches' })

  fireEvent.pointerDown(grip, { button: 0, pointerId: 1, clientY: 30 })
  fireEvent.pointerMove(grip, { pointerId: 1, clientY: 33 })
  fireEvent.pointerUp(grip, { pointerId: 1, clientY: 33 })
  fireEvent.click(grip)

  expect(screen.getByRole('button', { name: 'Move 3/4 marches down' })).toBeInTheDocument()
  layout.mockRestore()
})

test("without a pointer, the grip's arrow keys move the block, and the move is read out", async () => {
  render(<Plans date="2026-12-05" />)
  const grip = await screen.findByRole('button', { name: 'Move 3/4 marches' })
  grip.focus()

  await userEvent.keyboard('{ArrowDown}')

  expect(screen.getByText('3/4 marches: moved to 2 of 2')).toBeInTheDocument()
  // The focus stays with the block that moved.
  expect(screen.getByRole('button', { name: 'Move 3/4 marches' })).toHaveFocus()
  await userEvent.keyboard('{ArrowDown}')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: { kind: string }[] }).blocks.map((block) => block.kind)).toEqual(['FORMAT', 'TYPE'])
})

test('after a cancelled drag, the grip still opens the arrows from the keyboard', async () => {
  const layout = laidOut()
  render(<Plans date="2026-12-05" />)
  const grip = await screen.findByRole('button', { name: 'Move 3/4 marches' })

  fireEvent.pointerDown(grip, { button: 0, pointerId: 1, clientY: 30 })
  fireEvent.pointerMove(grip, { pointerId: 1, clientY: 100 })
  fireEvent.pointerCancel(grip, { pointerId: 1 })
  grip.focus()
  await userEvent.keyboard('{Enter}')

  expect(screen.getByRole('button', { name: 'Move 3/4 marches down' })).toBeInTheDocument()
  layout.mockRestore()
})

test('a block can be taken out: for tunes of one type, one tune at a time, then the block', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'One fewer 3/4 marches' }))
  await userEvent.click(screen.getByRole('button', { name: 'One fewer 3/4 marches' }))
  await userEvent.click(screen.getByRole('button', { name: 'Take out 3/4 march' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: { kind: string }[] }).blocks.map((block) => block.kind)).toEqual(['FORMAT'])
})

test('a new plan is offered a name no plan has yet', () => {
  expect(nextPlanName(['Plan A', 'Plan C'])).toBe('Plan B')
  expect(nextPlanName(['Plan A', 'Plan B'])).toBe('Plan C')
  const allLetters = Array.from({ length: 26 }, (_, i) => `Plan ${String.fromCharCode(65 + i)}`)
  expect(nextPlanName(allLetters)).toBe('Plan 27')
  expect(nextPlanName([...allLetters, 'Plan 27'])).toBe('Plan 28')
})

test('a new plan: name it, add blocks, save', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('tab', { name: 'New plan' }))
  const plan = screen.getByRole('region', { name: 'New plan' })
  expect(within(plan).getByRole('textbox', { name: 'Name' })).toHaveValue('Plan B')
  await userEvent.click(within(plan).getByRole('button', { name: 'Add block' }))
  // The sheet's three groups; tapping a row adds it at the end and closes the sheet.
  const sheet = screen.getByRole('dialog', { name: 'Add a block' })
  expect(within(sheet).getByRole('region', { name: 'Sets the app puts together' })).toBeInTheDocument()
  expect(within(sheet).getByRole('region', { name: 'Fixed sets' })).toBeInTheDocument()
  await userEvent.click(within(within(sheet).getByRole('region', { name: 'Tunes of one type' }))
    .getByRole('button', { name: 'Piobaireachd' }))
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  expect(within(plan).getByText('Piobaireachd')).toBeInTheDocument()
  await userEvent.click(within(plan).getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect(saved[0]).toEqual({ method: 'POST', path: '/api/session-plans', body: {
    name: 'Plan B',
    blocks: [{ kind: 'TYPE', format: null, type: 'PIOBAIREACHD', size: 1, fixedSetId: null, count: 1 }],
  } })
})

test('the rotation order can be changed', async () => {
  const planB: SessionPlan = { ...planA, id: 2, name: 'Plan B', rotationOrder: 2 }
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET') {
      saved.push({ method, path: String(path), body: JSON.parse(String(init?.body)) })
      return Response.json([planB, planA])
    }
    if (path === '/api/session-plans') return Response.json([planA, planB])
    if (String(path).startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: { id: 1, name: 'Plan A' }, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json(fixedSets)
    return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
  })
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'Change the order' }))
  await userEvent.click(screen.getByRole('button', { name: 'Move Plan B up' }))

  // Each move is saved straight away.
  await waitFor(() => expect(saved).toEqual([{ method: 'PUT', path: '/api/session-plans/order', body: { planIds: [2, 1] } }]))
  await userEvent.click(screen.getByRole('button', { name: 'Done' }))
  expect(screen.queryByRole('region', { name: 'Rotation order' })).not.toBeInTheDocument()
})

test("a plan dragged in the rotation goes back if the order can't be saved", async () => {
  const planB: SessionPlan = { ...planA, id: 2, name: 'Plan B', rotationOrder: 2 }
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    if ((init?.method ?? 'GET') !== 'GET') return Response.json({ detail: 'The server is busy' }, { status: 503 })
    if (path === '/api/session-plans') return Response.json([planA, planB])
    if (String(path).startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: { id: 1, name: 'Plan A' }, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json(fixedSets)
    return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
  })
  const layout = laidOut()
  render(<Plans date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Change the order' }))
  const grip = screen.getByRole('button', { name: 'Move Plan A' })

  fireEvent.pointerDown(grip, { button: 0, pointerId: 1, clientY: 30 })
  fireEvent.pointerMove(grip, { pointerId: 1, clientY: 100 })
  fireEvent.pointerUp(grip, { pointerId: 1, clientY: 100 })

  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't save the new order, so Plan A is back where it was.")
  const rotation = screen.getByRole('region', { name: 'Rotation order' })
  expect(within(rotation).getAllByRole('listitem').map((row) => row.textContent)).toEqual(['1. Plan A', '2. Plan B'])
  layout.mockRestore()
})

test('a block of several tunes of one type: how many in each is set in the sheet', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('tab', { name: 'New plan' }))
  await userEvent.click(within(screen.getByRole('region', { name: 'New plan' })).getByRole('button', { name: 'Add block' }))
  const types = within(screen.getByRole('dialog', { name: 'Add a block' })).getByRole('region', { name: 'Tunes of one type' })
  await userEvent.click(within(types).getByRole('button', { name: 'One tune more' }))
  await userEvent.click(within(types).getByRole('button', { name: 'One tune more' }))
  await userEvent.click(within(types).getByRole('button', { name: '3/4 march' }))
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: unknown[] }).blocks).toEqual([
    { kind: 'TYPE', format: null, type: 'MARCH_3_4', size: 3, fixedSetId: null, count: 1 },
  ])
})

/** Settings with Advanced on, for the timed block. */
function advanced() {
  const plain = fetch as unknown as (path: string, init?: RequestInit) => Promise<Response>
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => path === '/api/settings'
    ? Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, advanced: true })
    : plain(path, init)))
}

test('with Advanced on, a timed block with the piper\'s own name can be added; it counts in the total', async () => {
  advanced()
  render(<Plans date="2026-12-05" />)

  await userEvent.click(within(await screen.findByRole('region', { name: 'Plan A' })).getByRole('button', { name: 'Add block' }))
  const timed = within(screen.getByRole('dialog', { name: 'Add a block' })).getByRole('region', { name: 'A timed block' })
  await userEvent.click(within(timed).getByRole('button', { name: 'Technique' }))
  const name = within(timed).getByRole('textbox', { name: 'Name' })
  expect(name).toHaveValue('Technique')
  await userEvent.clear(name)
  await userEvent.type(name, 'Doublings')
  await userEvent.click(within(timed).getByRole('button', { name: 'One minute more' }))
  await userEvent.click(within(timed).getByRole('button', { name: 'Add Doublings, 6 min' }))

  const plan = screen.getByRole('region', { name: 'Plan A' })
  expect(within(plan).getByText('Doublings')).toBeInTheDocument()
  expect(within(plan).getByText('6 min, not logged')).toBeInTheDocument()
  expect(within(plan).getByText('Usual length 30:00; this plan about 17:00')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))
  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: unknown[] }).blocks[2]).toEqual(
    { kind: 'TIMED', format: null, type: null, size: null, fixedSetId: null, count: 1, label: 'Doublings', minutes: 6 })
})

test('with Advanced off, no timed block is offered', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(within(await screen.findByRole('region', { name: 'Plan A' })).getByRole('button', { name: 'Add block' }))
  expect(within(screen.getByRole('dialog', { name: 'Add a block' })).queryByRole('region', { name: 'A timed block' }))
    .not.toBeInTheDocument()
})

test('the rotation saves one move at a time: a second move waits for the first save', async () => {
  const planB: SessionPlan = { ...planA, id: 2, name: 'Plan B', rotationOrder: 2 }
  const planC: SessionPlan = { ...planA, id: 3, name: 'Plan C', rotationOrder: 3 }
  let finish: (() => void) | null = null
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    if ((init?.method ?? 'GET') !== 'GET') {
      saved.push({ method: 'PUT', path: String(path), body: JSON.parse(String(init?.body)) })
      await new Promise<void>((resolve) => {
        finish = resolve
      })
      return Response.json([])
    }
    if (path === '/api/session-plans') return Response.json([planA, planB, planC])
    if (String(path).startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: { id: 1, name: 'Plan A' }, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json(fixedSets)
    return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
  })
  render(<Plans date="2026-12-05" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Change the order' }))

  screen.getByRole('button', { name: 'Move Plan C' }).focus()
  await userEvent.keyboard('{ArrowUp}')
  expect(screen.getByText('Plan C: moved to 2 of 3')).toBeInTheDocument()
  await userEvent.keyboard('{ArrowUp}')
  // The second waited: the arrows and Done are off while the first is saved, the ignored key
  // isn't read out, and the focus stays with Plan C.
  expect(saved.map((s) => s.body)).toEqual([{ planIds: [1, 3, 2] }])
  expect(screen.getByRole('button', { name: 'Move Plan C up' })).toBeDisabled()
  expect(screen.getByRole('button', { name: 'Done' })).toBeDisabled()
  expect(screen.queryByText('Plan C: moved to 1 of 3')).not.toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Move Plan C' })).toHaveFocus()

  await act(async () => finish?.())
  await userEvent.click(screen.getByRole('button', { name: 'Move Plan C up' }))
  expect(saved.map((s) => s.body)).toEqual([{ planIds: [1, 3, 2] }, { planIds: [3, 1, 2] }])
  await act(async () => finish?.())
})

test('stepping a block of one type changes how many tunes are in the one block', async () => {
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'One more 3/4 marches' }))
  expect(within(screen.getByRole('region', { name: 'Plan A' })).getByText('4 tunes, about 4:40')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: unknown[] }).blocks[0]).toEqual(
    { kind: 'TYPE', format: null, type: 'MARCH_3_4', size: 4, fixedSetId: null, count: 1 })
})

test('piobaireachd are each an item of their own: the stepper counts them, one tune each', async () => {
  const withPiobaireachd: SessionPlan = { ...planA, blocks: [
    { kind: 'TYPE', format: null, type: 'PIOBAIREACHD', size: 1, fixedSetId: null, count: 1 }] }
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    if ((init?.method ?? 'GET') !== 'GET') {
      saved.push({ method: init?.method ?? 'PUT', path: String(path), body: JSON.parse(String(init?.body)) })
      return Response.json(withPiobaireachd)
    }
    if (path === '/api/session-plans') return Response.json([withPiobaireachd])
    if (String(path).startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: null, tunes: [], fixedSets: [] })
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json(fixedSets)
    return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
  })
  render(<Plans date="2026-12-05" />)

  await userEvent.click(await screen.findByRole('button', { name: 'One more Piobaireachd' }))
  expect(within(screen.getByRole('region', { name: 'Plan A' })).getByText('Piobaireachd')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(saved).toHaveLength(1))
  expect((saved[0]?.body as { blocks: unknown[] }).blocks[0]).toEqual(
    { kind: 'TYPE', format: null, type: 'PIOBAIREACHD', size: 1, fixedSetId: null, count: 2 })
})
