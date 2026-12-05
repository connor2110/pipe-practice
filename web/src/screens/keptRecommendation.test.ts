import { vi } from 'vitest'
import type { Recommendation } from '../api'
import { keepNextNight, NothingKept, recommendTonight } from './keptRecommendation'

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
})

test('offline with nothing kept, or another length asked for, says so', async () => {
  offline()
  await expect(recommendTonight('2026-12-05')).rejects.toBeInstanceOf(NothingKept)
  online()
  await recommendTonight('2026-12-05')
  offline()
  await expect(recommendTonight('2026-12-05', 45)).rejects.toThrow("hasn't seen a session")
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
