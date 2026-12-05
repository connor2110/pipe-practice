import { api, ApiError, type Recommendation } from '../api'

/**
 * Opening Birl with no signal, before tonight's session is started (docs/PLAN.md, release 2: "works
 * offline for the session"). The phone keeps the last recommendation it saw for the usual length,
 * and once a session is finished it fetches and keeps the next night's. With no connection,
 * Tonight uses what's kept. The rotation only moves on when a session reaches the log, so the kept
 * one is what the server would say, unless the phone has played offline since.
 */
interface Kept {
  date: string
  recommendation: Recommendation
}

const KEY = 'birl.recommendation'

function read(): Kept | null {
  try {
    const raw = localStorage.getItem(KEY)
    return raw === null ? null : JSON.parse(raw) as Kept
  } catch {
    return null
  }
}

function keep(date: string, recommendation: Recommendation): void {
  try {
    localStorage.setItem(KEY, JSON.stringify({ date, recommendation }))
  } catch {
    // Without storage, opening offline just says so.
  }
}

/** No connection, and nothing kept to fall back on. */
export class NothingKept extends Error {
  constructor() {
    super("There's no connection, and this phone hasn't seen a session to offer yet. Open Birl once with a signal and it will be ready next time.")
  }
}

/**
 * Tonight's recommendation: from the server when it answers, else the one kept on the phone. A
 * kept one made for another date loses its date report, whose days and counts would be out of
 * date. Only the usual length is kept: another length needs the server.
 */
export async function recommendTonight(date: string, minutes?: number): Promise<Recommendation> {
  try {
    const recommendation = await api.recommend(date, minutes)
    if (minutes === undefined) keep(date, recommendation)
    return recommendation
  } catch (error) {
    // The server answered (a 4xx or 5xx): that's not being offline.
    if (error instanceof ApiError) throw error
    const kept = read()
    if (minutes !== undefined || kept === null) throw new NothingKept()
    return kept.date === date ? kept.recommendation
      : { ...kept.recommendation, dateReport: null, dateReportAsPlanned: null }
  }
}

/** The day after an ISO date. */
function nextDay(date: string): string {
  const day = new Date(`${date}T12:00:00Z`)
  day.setUTCDate(day.getUTCDate() + 1)
  return day.toISOString().slice(0, 10)
}

/** After a session reaches the log: fetches and keeps the next night's, for opening offline. */
export function keepNextNight(date: string): void {
  const next = nextDay(date)
  api.recommend(next).then((recommendation) => keep(next, recommendation)).catch(() => {
    // Not kept this time; the next time Birl opens online keeps one.
  })
}
