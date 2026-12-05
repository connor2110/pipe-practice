import { vi } from 'vitest'
import type { Recommendation } from '../api'
import { keepNextNight, NothingKept, recommendTonight, usedUpTo } from './keptRecommendation'

// A made-up recommendation, with a date coming.
const recommendation: Recommendation = {
  plan: { id: 2, name: 'Plan B' }, lengthSeconds: 1800, totalSeconds: 50,
  items: [{ kind: 'TYPE', format: null, type: 'REEL', fixedSetId: null, name: 'Reel', lengthSeconds: 50,
    tunes: [{ id: 5, name: 'Reel A', type: 'REEL', lengthSeconds: 50 }] }],
  notices: [], suggestion: null, longerThanSession: [], streaks: { current: 1, longest: 1 },
  dateReport: { targetDate: '2026-12-12', targetName: 'Winter competition', daysLeft: 7, offeredAdditions: [],
    tunesStillToPlay: [], fixedSetsStillToPlay: [], fitsInTimeLeft: true },
  dateReportAsPlanned: null,
}

/** The server answering every recommendation with the made-up one. */
function online() {
  const fetch = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>(async () => Response.json(recommendation))
  vi.stubGlobal('fetch', fetch)
  return fetch
}

/** No connection: fetch fails as a browser's does. */
function offline() {
  vi.stubGlobal('fetch', vi.fn(async () => {
    throw new TypeError('Failed to fetch')
  }))
}

test('offline, the recommendation the phone last saw is used', async () => {
  online()
  await recommendTonight('2026-12-05')
  offline()

  expect(await recommendTonight('2026-12-05')).toEqual(recommendation)
})

test('kept from another date, it loses its date report, which would be out of date', async () => {
  online()
  await recommendTonight('2026-12-05')
  offline()

  const tonight = await recommendTonight('2026-12-07')
  expect(tonight.items).toEqual(recommendation.items)
  expect(tonight.dateReport).toBeNull()
  // The streak may have broken since: it isn't claimed.
  expect(tonight.streaks).toEqual({ current: 0, longest: 1 })
})

test('offline with nothing kept, or another length asked for, says so', async () => {
  offline()
  await expect(recommendTonight('2026-12-05')).rejects.toBeInstanceOf(NothingKept)
  online()
  await recommendTonight('2026-12-05')
  offline()
  await expect(recommendTonight('2026-12-05', 45)).rejects.toThrow('no session kept for tonight')
})

test('a server error is not being offline: it is passed on, not covered up', async () => {
  online()
  await recommendTonight('2026-12-05')
  vi.stubGlobal('fetch', vi.fn(async () => Response.json({ detail: 'The server is busy' }, { status: 503 })))

  await expect(recommendTonight('2026-12-05')).rejects.toThrow('The server is busy')
})

test('after a session, the next night is fetched and kept for opening offline', async () => {
  const fetch = online()
  keepNextNight('2026-12-31')
  await vi.waitFor(() => expect(localStorage.getItem('birl.recommendation')).not.toBeNull())

  expect(JSON.parse(String(fetch.mock.calls[0]?.[1]?.body))).toMatchObject({ date: '2027-01-01' })
  offline()
  expect((await recommendTonight('2027-01-01')).dateReport).toEqual(recommendation.dateReport)
})

/** The server's answer for each night: plan A tonight, plan B once tonight is logged. */
function rotating() {
  vi.stubGlobal('fetch', vi.fn(async (_path: string, init?: RequestInit) => {
    const { date } = JSON.parse(String(init?.body)) as { date: string }
    return Response.json({ ...recommendation, plan: date === '2026-12-05' ? { id: 1, name: 'Plan A' } : { id: 2, name: 'Plan B' } })
  }))
}

test("once tonight's session is started, its plan is never offered again offline", async () => {
  rotating()
  await recommendTonight('2026-12-05')
  usedUpTo('2026-12-05')
  // The next night's fetch never happened (or failed): nothing to offer, rather than plan A again.
  offline()

  await expect(recommendTonight('2026-12-06')).rejects.toBeInstanceOf(NothingKept)
  await expect(recommendTonight('2026-12-05')).rejects.toBeInstanceOf(NothingKept)
})

test("the next night's is offered on that night or later, never tonight", async () => {
  rotating()
  await recommendTonight('2026-12-05')
  usedUpTo('2026-12-05')
  keepNextNight('2026-12-05')
  await vi.waitFor(() => expect(localStorage.getItem('birl.recommendation')).toContain('2026-12-06'))
  offline()

  await expect(recommendTonight('2026-12-05')).rejects.toBeInstanceOf(NothingKept)
  const nextNight = await recommendTonight('2026-12-06')
  expect(nextNight.plan.name).toBe('Plan B')
  expect(nextNight.streaks.current).toBe(1)
  const daysLater = await recommendTonight('2026-12-09')
  expect(daysLater.plan.name).toBe('Plan B')
  expect(daysLater.streaks.current).toBe(0)
  // Played offline that night: used up too.
  usedUpTo('2026-12-09')
  await expect(recommendTonight('2026-12-10')).rejects.toBeInstanceOf(NothingKept)
})
