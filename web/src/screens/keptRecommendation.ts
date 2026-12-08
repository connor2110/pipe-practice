import { api, ApiError, SentenceError, type Recommendation } from '../api'

/**
 * Opening Birl with no signal, before tonight's session is started (docs/PLAN.md, release 2: "works
 * offline for the session"). The phone keeps recommendations by date: the last one it saw for the
 * usual length, and, once a session reaches the log, the next night's, fetched then. A session
 * started on the phone (online or not) uses up every kept one up to its date, since the rotation
 * moves on from it. With no connection, Tonight uses tonight's if it's kept, else the latest
 * earlier one not used up; never a later date's, and never one already played.
 */
interface Kept {
  date: string
  recommendation: Recommendation
  /** A session has been started on or after this date: the rotation has moved past it. */
  used?: boolean
}

const KEY = 'birl.recommendation'
/** Enough for tonight's and the next night's. */
const MOST_KEPT = 2

function read(): Kept[] {
  try {
    const raw = localStorage.getItem(KEY)
    const kept: unknown = raw === null ? [] : JSON.parse(raw)
    return Array.isArray(kept) ? kept as Kept[] : []
  } catch {
    return []
  }
}

function write(kept: Kept[]): void {
  try {
    localStorage.setItem(KEY, JSON.stringify([...kept].sort((a, b) => a.date.localeCompare(b.date)).slice(-MOST_KEPT)))
  } catch {
    // Without storage, opening offline just says so.
  }
}

function keep(date: string, recommendation: Recommendation): void {
  write([...read().filter((kept) => kept.date !== date), { date, recommendation }])
}

/** A session was started on this date: what's kept for it, or before it, has been played. */
export function usedUpTo(date: string): void {
  const kept = read()
  if (kept.some((entry) => entry.date <= date && !entry.used)) {
    write(kept.map((entry) => (entry.date <= date ? { ...entry, used: true } : entry)))
  }
}

/** No connection, and nothing kept that can be offered for tonight. */
export class NothingKept extends SentenceError {
  constructor() {
    super("There's no connection, and this phone has no session kept for tonight. Open Birl with a signal to get tonight's session.")
  }
}

/**
 * Tonight's recommendation: from the server when it answers, else the one kept on the phone. One
 * kept from an earlier date loses what depends on the date: its date reports and its streak,
 * which may have broken since. Only the usual length is kept: another length needs the server.
 */
export async function recommendTonight(date: string, minutes?: number, planId?: number): Promise<Recommendation> {
  // Only the usual session is kept for offline: one of another length or plan was asked for now.
  const usual = minutes === undefined && planId === undefined
  try {
    const recommendation = await api.recommend(date, minutes, planId)
    if (usual) keep(date, recommendation)
    return recommendation
  } catch (error) {
    // The server answered (a 4xx or 5xx): that's not being offline.
    if (error instanceof ApiError) throw error
    if (!usual) throw new NothingKept()
    const unused = read().filter((kept) => !kept.used && kept.date <= date)
    const kept = unused[unused.length - 1]
    if (kept === undefined) throw new NothingKept()
    const { recommendation } = kept
    return kept.date === date ? recommendation : {
      ...recommendation, dateReport: null, dateReportAsPlanned: null,
      streaks: { ...recommendation.streaks, current: 0 },
    }
  }
}

/** The day after an ISO date. */
function nextDay(date: string): string {
  const day = new Date(`${date}T12:00:00Z`)
  day.setUTCDate(day.getUTCDate() + 1)
  return day.toISOString().slice(0, 10)
}

/** Once tonight's session is in the log: fetches and keeps the next night's, for opening offline. */
export function keepNextNight(date: string): void {
  const next = nextDay(date)
  api.recommend(next).then((recommendation) => keep(next, recommendation)).catch(() => {
    // Not kept this time; the next time Birl opens online keeps one.
  })
}
