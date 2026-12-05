import { vi } from 'vitest'
import type { Recommendation } from '../api'
import { leftovers, sendLeftovers, type InProgress } from './tonightInProgress'

// A made-up earlier night, kept on the phone and never sent.
const earlier: InProgress = {
  date: '2026-12-01',
  recommendation: {
    plan: { id: 1, name: 'Plan A' }, lengthSeconds: 1800, totalSeconds: 110,
    items: [{ kind: 'TYPE', format: null, type: 'MARCH_2_4', fixedSetId: null, name: '2/4 march', lengthSeconds: 110,
      tunes: [{ id: 1, name: '2/4 March A', type: 'MARCH_2_4', lengthSeconds: 110 }] }],
    notices: [], suggestion: null, longerThanSession: [], dateReport: null, dateReportAsPlanned: null,
    streaks: { current: 0, longest: 0 },
  } as Recommendation,
  sessionId: null, startKey: 'made-up-key', played: [[true]], unsent: [],
}

/** Web Locks as a browser has them across tabs: one holder of a name at a time, in order. */
function fakeLocks() {
  const queues = new Map<string, Promise<unknown>>()
  const locks = {
    request: vi.fn((name: string, work: () => Promise<unknown>) => {
      const run = (queues.get(name) ?? Promise.resolve()).then(work)
      queues.set(name, run.catch(() => {}))
      return run
    }),
  }
  vi.stubGlobal('navigator', Object.assign(Object.create(navigator) as Navigator, { locks }))
  return locks
}

test('another tab sending the same leftovers first: this one finds them gone, and sends nothing', async () => {
  localStorage.setItem('birl.tonight', JSON.stringify(earlier))
  expect(leftovers('2026-12-05')).toHaveLength(1)
  const fetch = vi.fn(async (_path: string, init?: RequestInit) =>
    Response.json({ id: 7, items: (JSON.parse(String(init?.body)) as { items: unknown }).items }, { status: 201 }))
  vi.stubGlobal('fetch', fetch)
  const locks = fakeLocks()

  // The other tab holds the lock and sends them (it empties the list) while this one asks.
  let release: () => void = () => {}
  let holding: () => void = () => {}
  const held = new Promise<void>((resolve) => { holding = resolve })
  const otherTab = locks.request('birl.unsent', () => new Promise<void>((resolve) => {
    release = () => {
      localStorage.removeItem('birl.unsent')
      resolve()
    }
    holding()
  }))
  await held
  const ours = sendLeftovers('2026-12-05')
  release()
  await otherTab

  expect(await ours).toEqual([])
  expect(locks.request).toHaveBeenLastCalledWith('birl.unsent', expect.any(Function))
  expect(fetch).not.toHaveBeenCalled()
})

test('without Web Locks, leftovers are still sent, with their start key', async () => {
  localStorage.setItem('birl.tonight', JSON.stringify(earlier))
  const fetch = vi.fn(async (_path: string, init?: RequestInit) =>
    Response.json({ id: 7, items: (JSON.parse(String(init?.body)) as { items: unknown }).items }, { status: 201 }))
  vi.stubGlobal('fetch', fetch)

  expect(await sendLeftovers('2026-12-05')).toEqual([])
  expect(fetch).toHaveBeenCalledOnce()
  expect((fetch.mock.calls[0]?.[1]?.headers as Record<string, string>)['Idempotency-Key']).toBe('made-up-key')
  expect(localStorage.getItem('birl.unsent')).toBeNull()
})
