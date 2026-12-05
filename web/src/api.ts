// The API's shapes and calls. The app reaches the API under /api (Vite proxies it in
// development). Errors are Problem Details: their `detail` is a sentence a person can act on.

export type TuneType =
  | 'MARCH_2_4' | 'MARCH_3_4' | 'MARCH_6_8' | 'MARCH_9_8' | 'STRATHSPEY' | 'REEL'
  | 'HORNPIPE' | 'JIG' | 'SLOW_AIR' | 'PIOBAIREACHD'

export interface ItemTune {
  id: number
  name: string
  type: TuneType
  lengthSeconds: number
}

export interface Item {
  kind: 'FORMAT' | 'TYPE' | 'FIXED_SET'
  format: string | null
  type: TuneType | null
  fixedSetId: number | null
  name: string
  tunes: ItemTune[]
  lengthSeconds: number
}

export interface Streaks {
  current: number
  longest: number
}

export interface Recommendation {
  plan: { id: number; name: string }
  lengthSeconds: number
  items: Item[]
  totalSeconds: number
  notices: string[]
  suggestion: { changes: { blockIndex: number; from: number; to: number }[]; items: Item[]; totalSeconds: number } | null
  longerThanSession: Item[]
  dateReport: {
    targetDate: string
    targetName: string | null
    daysLeft: number
    offeredAdditions: Item[]
    tunesStillToPlay: number[]
    fixedSetsStillToPlay: number[]
    fitsInTimeLeft: boolean
  } | null
  streaks: Streaks
}

export interface TuneProgress {
  id: number
  name: string
  type: TuneType
  inRotation: boolean
  plays: number
  lastPlayed: string | null
  behind: boolean
}

export interface FixedSetProgress {
  id: number
  name: string
  inRotation: boolean
  plays: number
  lastPlayed: string | null
  behind: boolean
}

export interface Progress {
  streaks: Streaks
  nextPlan: { id: number; name: string } | null
  tunes: TuneProgress[]
  fixedSets: FixedSetProgress[]
}

export interface TuneTypeInfo {
  type: TuneType
  name: string
  defaultLengthSeconds: number | null
}

export interface PlanBlock {
  kind: 'FORMAT' | 'TYPE' | 'ANY_FIXED_SET' | 'FIXED_SET'
  format: string | null
  type: TuneType | null
  size: number | null
  fixedSetId: number | null
  count: number
}

export interface SessionPlan {
  id: number
  name: string
  rotationOrder: number
  blocks: PlanBlock[]
}

export interface Format {
  id: string
  name: string
  builtIn: boolean
}

export interface PlayedTune {
  tuneId: number
  played: boolean
}

export interface PlayedItem {
  fixedSetId: number | null
  tunes: PlayedTune[]
}

export interface LoggedSession {
  id: number
  date: string
  lengthMinutes: number | null
  sessionPlanId: number | null
  items: PlayedItem[]
}

/** A request the API refused, with its reason. */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function call<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init?.headers },
  })
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as { detail?: string } | null
    throw new ApiError(response.status, problem?.detail ?? `The app's server answered ${response.status}`)
  }
  return (await response.json()) as T
}

export const api = {
  recommend: (date: string, minutes?: number) =>
    call<Recommendation>('/sessions/recommend', { method: 'POST', body: JSON.stringify({ date, minutes }) }),
  progress: (date: string) => call<Progress>(`/progress?date=${date}`),
  tuneTypes: () => call<TuneTypeInfo[]>('/tune-types'),
  plans: () => call<SessionPlan[]>('/session-plans'),
  formats: () => call<Format[]>('/formats'),
  sessionsOn: (date: string) => call<LoggedSession[]>(`/sessions?from=${date}&to=${date}`),
  startSession: (session: Omit<LoggedSession, 'id'>) =>
    call<LoggedSession>('/sessions', { method: 'POST', body: JSON.stringify(session) }),
  markPlayed: (sessionId: number, item: number, tune: number, played: boolean) =>
    call<LoggedSession>(`/sessions/${sessionId}/items/${item}/tunes/${tune}`,
      { method: 'PATCH', body: JSON.stringify({ played }) }),
}
