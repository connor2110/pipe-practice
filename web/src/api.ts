// The API's shapes and calls. The app reaches the API under /api (Vite proxies it in
// development). Errors are Problem Details: their `detail` is a sentence a person can act on.

export type TuneType =
  | 'MARCH_2_4' | 'MARCH_3_4' | 'MARCH_4_4' | 'MARCH_6_8' | 'MARCH_9_8' | 'MARCH_12_8' | 'STRATHSPEY' | 'REEL'
  | 'HORNPIPE' | 'JIG_6_8' | 'JIG_9_8' | 'JIG_12_8' | 'SLOW_AIR' | 'PIOBAIREACHD'

export interface ItemTune {
  id: number
  name: string
  type: TuneType
  lengthSeconds: number
}

/**
 * An item of tonight's session. TIMED is a warm-up or the like (with Advanced on): no tunes, its
 * name is the piper's and its length is its minutes. It isn't logged.
 */
export interface Item {
  kind: 'FORMAT' | 'TYPE' | 'FIXED_SET' | 'TIMED'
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
  /** Only in the 14 days up to a date: for the session with the length suggestion taken, if any. */
  dateReport: DateReport | null
  /** The same for the plan as planned, for a piper who declines the length suggestion. */
  dateReportAsPlanned: DateReport | null
  streaks: Streaks
  /** The rest between every two items (0 for none); `totalSeconds` includes them. Missing from a kept copy made before rests. */
  restSeconds?: number
}

export interface DateReport {
  targetDate: string
  targetName: string | null
  daysLeft: number
  offeredAdditions: Item[]
  tunesStillToPlay: number[]
  fixedSetsStillToPlay: number[]
  fitsInTimeLeft: boolean
  /** The next date after this one when it falls inside the same fortnight, and its name (builder note 54). Missing from a kept copy made before several dates. */
  nextDate?: string | null
  nextName?: string | null
}

/** A date to be ready for (builder note 54): a name and a day, added, changed and removed one at a time. */
export interface ReadyDate {
  id: number
  name: string
  day: string
  version: number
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
  /** The usual length a new tune starts with; null for a piobaireachd. */
  defaultLengthSeconds: number | null
  /** A piobaireachd's short, medium and long. */
  /** The parts its usual length assumes; null for a piobaireachd. */
  usualParts?: number | null
  lengthChoices?: { size: string; lengthSeconds: number }[]
}

export interface PlanBlock {
  kind: 'FORMAT' | 'TYPE' | 'ANY_FIXED_SET' | 'FIXED_SET' | 'TIMED'
  format: string | null
  type: TuneType | null
  size: number | null
  fixedSetId: number | null
  count: number
  /** For TIMED: the piper's name for it, such as Warm-up. */
  label?: string | null
  /** For TIMED: how long, in minutes. */
  minutes?: number | null
}

export interface SessionPlan {
  /** Its version (builder note 50): sent back with a change, so one made on another device first isn't overwritten. */
  version?: number
  id: number
  name: string
  rotationOrder: number
  blocks: PlanBlock[]
}

export interface Format {
  /** Its version (builder note 50): sent back with a change, so one made on another device first isn't overwritten. */
  version?: number | null
  id: string
  name: string
  slots: TuneType[]
  builtIn: boolean
}

export interface Tune {
  /** Its version (builder note 50): sent back with a change, so one made on another device first isn't overwritten. */
  version?: number
  id: number
  name: string
  type: TuneType
  lengthSeconds: number
  /** Null for a piobaireachd, and for a tune added before parts were stored. */
  parts: number | null
  notes: string
  inRotation: boolean
  /** A focus tune: about twice as often as the rest of its type, while Advanced is on. */
  focus: boolean
  /** Its key, if the piper has said (Tune keys, under Advanced). */
  key?: TuneKey | null
}

/** A tune to add or change: leave the length out for the type's usual length. */
export interface TuneChange {
  name: string
  type: TuneType
  lengthSeconds?: number
  piobaireachdLength?: 'SHORT' | 'MEDIUM' | 'LONG'
  parts?: number
  notes?: string
  inRotation?: boolean
  /** Left out, a new tune isn't a focus tune and a changed one stays as it was. */
  focus?: boolean
  /** Left out, a new tune has none and a changed one keeps its own; NONE takes it off. */
  key?: TuneKey | 'NONE'
}

export interface TuneNameSuggestion {
  name: string
  type: TuneType
  /** The key pipers agree it's in, if they do. */
  key?: TuneKey
}

/** A tune's key as pipers name it (Tune keys, under Advanced). */
export type TuneKey = 'A' | 'D' | 'B_MINOR' | 'G'

export const TUNE_KEYS: { key: TuneKey; name: string }[] = [
  { key: 'A', name: 'A' }, { key: 'D', name: 'D' }, { key: 'B_MINOR', name: 'B minor' }, { key: 'G', name: 'G' },
]

/** A name pipers added that the catalogue doesn't have: as first typed, how often and when last. */
export interface UnlistedName {
  name: string
  type: TuneType
  /** All its spellings together. */
  times: number
  lastAdded: string
  /** Other spellings pipers used for the same tune, most added first. */
  alsoTyped?: string[]
  /** The types the catalogue has this name under already, if any. */
  catalogueTypes?: TuneType[]
}

export interface FixedSet {
  /** Its version (builder note 50): sent back with a change, so one made on another device first isn't overwritten. */
  version?: number
  id: number
  name: string
  tuneIds: number[]
  inRotation: boolean
  /** Its tunes' total, archived ones left out. */
  lengthSeconds: number
  /** Its tunes that are archived: they keep their place, and the set is played without them. */
  archivedTunes?: { id: number; name: string }[]
}

/** What can be archived, as the API names it in its paths. */
export type ArchiveKind = 'tunes' | 'fixed-sets' | 'formats' | 'plans'

/** Something archived, for "Archived": a tune has its type. */
export interface ArchivedItem {
  id: number
  name: string
  type?: TuneType | null
}

export interface Archived {
  tunes: ArchivedItem[]
  fixedSets: ArchivedItem[]
  formats: ArchivedItem[]
  plans: ArchivedItem[]
}

export interface FixedSetChange {
  name: string
  tuneIds: number[]
  inRotation: boolean
}

/** A plan to add or change: its name and blocks (the API keeps its place in the rotation). */
export interface PlanChange {
  name: string
  blocks: PlanBlock[]
}

export interface Settings {
  /** Its version (builder note 50): sent back with a change, so one made on another device first isn't overwritten. */
  version?: number
  usualMinutes: number
  targetDate: string | null
  targetName: string | null
  usualLengths: Partial<Record<TuneType, number>>
  /** A short, medium and long piobaireachd's length in seconds: what a new one starts with. */
  piobaireachdLengths: Partial<Record<PiobaireachdSize, number>>
  /** Focus tunes, timed blocks, and the Tune keys setting. Left out of a save, it stays as it is. */
  advanced?: boolean
  /** Under Advanced: tunes have keys, and an item prefers different keys. */
  tuneKeys?: boolean
  /** The rest between every two items, 0 to 600 seconds in half minutes; 0 for none. Left out of a save, it stays. */
  restSeconds?: number
  /**
   * In a save: the dates are changed one at a time (/dates), so the date fields above are left alone.
   * The app always sends it; without it, the server takes them as an app from before several dates.
   */
  datesSeparately?: boolean
}

export type PiobaireachdSize = 'SHORT' | 'MEDIUM' | 'LONG'

export interface PlayedTune {
  tuneId: number
  played: boolean
}

export interface PlayedItem {
  fixedSetId: number | null
  tunes: PlayedTune[]
}

/** Progress's calendar: one month's practised dates (the streak's rule). */
export interface PracticeCalendar {
  /** "2026-12". */
  month: string
  practised: string[]
  /** The first date ever practised, the furthest back the calendar goes; null before any. */
  firstPractised: string | null
}

export interface LoggedSession {
  id: number
  date: string
  lengthMinutes: number | null
  sessionPlanId: number | null
  items: PlayedItem[]
}

/** What to fill in: a format, tunes of one type, or a fixed set (any, or one). */
export type FillKind =
  | { kind: 'FORMAT'; format: string }
  | { kind: 'TYPE'; type: TuneType; size: number }
  | { kind: 'FIXED_SET'; fixedSetId?: number }

/** A request the API refused, with its reason. */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

/** An error whose message is already a sentence for the piper, shown as it is. */
export class SentenceError extends Error {}

/** What to say when Birl can't be reached: no connection, or its server isn't answering. */
export const CANT_REACH = "Couldn't reach Birl. Check your connection and try again."

/**
 * One sentence a person can act on, for any failure (DESIGN.md, "Loading and waiting": never a
 * raw error such as "The app's server answered 502"). The API's own answers to a request it
 * refuses (4xx) are written for people, so they're kept; anything else is "couldn't reach Birl".
 */
export function friendlyError(error: unknown): string {
  if (error instanceof SentenceError || (error instanceof ApiError && error.status >= 400 && error.status < 500)) {
    return error.message
  }
  return CANT_REACH
}

/** Whether a piper is signed in on the server (GET /account). With sign-in off, always signed in. */
export interface Account {
  signInRequired: boolean
  /** The services to offer: "google", "apple". */
  providers: string[]
  signedIn: boolean
  provider: string | null
  email: string | null
  name: string | null
  /** The account's number, when signed in: unlike the email it never changes. */
  id?: number | null
  /** Whether this piper may do an admin's jobs: the tune-name review and shared lists. */
  admin?: boolean
  /** Whether Send Feedback is on here (builder note 63): off until the privacy notice covers it. */
  feedback?: boolean
}

/** Feedback still to read, for the admin (builder note 63): who sent it, to reply, and the words. */
export interface FeedbackList {
  unread: number
  feedback: { id: number; name: string | null; email: string | null; sentAt: string; appVersion: string | null; words: string }[]
}

/** Who signed up and how much they use Birl, for the admin (builder note 57): counts and days only. */
export interface Pipers {
  figures: { signedUp: number; newThisWeek: number; practisedThisWeek: number; assistantMessagesThisMonth: number }
  /** The assistant's monthly allowance, for "12 of 100". */
  allowance: number
  pipers: Piper[]
  /** More than were sent: "Show all" asks for them. */
  more: boolean
}

export interface Piper {
  name: string | null
  /** Null when Apple hid it behind a relay address. */
  email: string | null
  emailHidden: boolean
  signedUp: string
  service: string
  /** The last night with a tune played, or null for never. */
  lastPractised: string | null
  nightsLastFourWeeks: number
  tunes: number
  assistantMessages: number
}

/** A tune list a piper shared (the admin's view): the list, and what the assistant made of it. */
export interface SharedList {
  id: number
  sharedAt: string
  fileName: string
  /** A PDF, downloaded whole; otherwise `text` is the list as Birl read it. */
  pdf: boolean
  text: string | null
  reply: string
  /** What the assistant proposed, as JSON. */
  proposals: string
}

/** This month's assistant messages (DESIGN.md, "The message bar"). */
export interface Allowance {
  used: number
  limit: number
  left: number
  /** The day the count starts again, yyyy-mm-dd. */
  startsAgain: string
}

/** Whether the assistant is on here (the server has a key for it), and, if so, the allowance. */
export interface AssistantStatus {
  enabled: boolean
  allowance: Allowance | null
  /** How many tune lists the piper has shared (Settings offers to delete them). */
  sharedLists?: number
}

/** A turn of the conversation as the app keeps it: the words only. */
export interface AssistantTurn {
  role: 'user' | 'assistant'
  text: string
  /**
   * For an assistant turn, the proposals shown with it, and whether the piper said no to each:
   * the server tells the assistant what they were and what was done with them.
   */
  proposals?: { id: string; declined: boolean }[]
}

export interface AssistantMessage {
  history: AssistantTurn[]
  message: string
  /** A tune list: its name and its bytes as base64. Read for this message, not kept unless shared. */
  file?: { name: string; data: string }
  /** The piper ticked "Share this list to help improve Birl": the file is kept with their account. */
  share?: boolean
}

/**
 * A tune an import would add, placed by Birl: its type from the catalogue, the list, the piper,
 * or not yet. CHOOSE: the list and the catalogue disagree, and the piper picks from choices.
 */
export interface ImportTune {
  name: string
  type: TuneType | null
  source: 'CATALOGUE' | 'LIST' | 'PIPER' | 'CHOOSE' | 'UNKNOWN'
  choices?: { type: TuneType; from: 'LIST' | 'CATALOGUE' }[]
}

/** A tune the piper has, renamed or given another type: as it is and as it would be. */
export interface TuneRetype {
  id: number
  nameBefore: string
  typeBefore: TuneType
  name: string
  type: TuneType
}

/** A change the assistant proposes: nothing is saved until the piper says yes. */
export interface Proposal {
  id: string
  kind: 'ADD_TUNES' | 'ADD_PLAN' | 'CHANGE_PLAN' | 'SET_ROTATION' | 'CHANGE_TUNES' | 'ARCHIVE' | 'PLAN_ORDER' | 'SETTINGS'
    | 'FIXED_SETS' | 'FORMATS' | 'LOG' | 'TONIGHT' | 'ADD_DATES' | 'CHANGE_DATE'
  tunes: { tunes: ImportTune[]; alreadyHave: string[] } | null
  /**
   * Dates to be ready for to add (builder note 54), each ticked unless the assistant wasn't sure it's
   * an event to be ready for; and the piper's own, left out.
   */
  dates?: { dates: { name: string; day: string; ticked: boolean }[]; alreadyHave: string[] } | null
  /** Tunes to rename or retype, each with how it is now. */
  changes?: { tunes: TuneRetype[] } | null
  /**
   * Anything else (builder note 33: archiving, the plans' order, settings): a title, the action,
   * and each thing changing, as it is and as it would be (either may be empty).
   */
  change?: { title: string; action: string; lines: { name: string; before: string; after: string }[] } | null
  /** Tonight's length and plan (null: the usual, the next): a yes opens Tonight with them. */
  tonight?: TonightAsk | null
  /** Tunes to pause (inRotation false) or unpause, by name; and any that are that way already. */
  rotation?: { inRotation: boolean; tunes: { id: number; name: string }[]; alreadySo: string[] } | null
  /** A plan to add (no planId) or a change to one, with it as it was. Blocks as Claude gave them. */
  plan: {
    planId: number | null
    plan: { name: string; blocks: Partial<PlanBlock>[] }
    before: SessionPlan | null
  } | null
}

/** Tonight as the assistant proposed it: its length and plan, null for the usual and the next. */
export interface TonightAsk {
  minutes: number | null
  planId: number | null
}

export interface AssistantReply {
  text: string
  stoppedEarly: boolean
  proposals: Proposal[]
  allowance: Allowance
}

/** What a yes, or an Undo, did: one line, and the tunes still needing a type. */
export interface ProposalDone {
  text: string
  added: number
  left: string[]
}

/** Told when the server says no one is signed in (401): the app shows the sign-in screen. */
export const SIGNED_OUT_EVENT = 'birl:signed-out'

/**
 * The CSRF token the server set (with sign-in on), sent back with every change so another site
 * can't make one in the piper's name. With sign-in off there's no cookie and nothing is sent.
 */
function csrfHeader(method: string | undefined): Record<string, string> {
  if (method === undefined || method === 'GET') return {}
  const token = /(?:^|;\s*)XSRF-TOKEN=([^;]+)/.exec(document.cookie)?.[1]
  return token === undefined ? {} : { 'X-XSRF-TOKEN': decodeURIComponent(token) }
}

/**
 * The If-Match header for a change made from this version (builder note 50): the server refuses it
 * if another device saved first ("This was changed on another device. Reload to see the latest.").
 * Without a version, nothing is checked.
 */
function ifMatch(version: number | null | undefined): Record<string, string> {
  return version === undefined || version === null ? {} : { 'If-Match': `"${version}"` }
}

async function call<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`/api${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...csrfHeader(init?.method), ...init?.headers },
  })
  if (response.status === 401) {
    window.dispatchEvent(new Event(SIGNED_OUT_EVENT))
    throw new ApiError(401, 'Sign in to carry on.')
  }
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as { detail?: string } | null
    throw new ApiError(response.status, problem?.detail ?? `The app's server answered ${response.status}`)
  }
  if (response.status === 204) {
    return null as T
  }
  // Some answers have no body (adding a tune name: 201 or 200).
  const text = await response.text()
  return (text === '' ? null : JSON.parse(text)) as T
}

export const api = {
  recommend: (date: string, minutes?: number, sessionPlanId?: number) =>
    call<Recommendation>('/sessions/recommend', { method: 'POST', body: JSON.stringify({ date, minutes, sessionPlanId }) }),
  progress: (date: string) => call<Progress>(`/progress?date=${date}`),
  tuneTypes: () => call<TuneTypeInfo[]>('/tune-types'),
  plans: () => call<SessionPlan[]>('/session-plans'),
  formats: () => call<Format[]>('/formats'),
  fixedSets: () => call<FixedSet[]>('/fixed-sets'),
  addFixedSet: (set: FixedSetChange) => call<FixedSet>('/fixed-sets', { method: 'POST', body: JSON.stringify(set) }),
  changeFixedSet: (id: number, set: FixedSetChange, version?: number) =>
    call<FixedSet>(`/fixed-sets/${id}`, { method: 'PUT', body: JSON.stringify(set), headers: ifMatch(version) }),
  settings: () => call<Settings>('/settings'),
  dates: () => call<ReadyDate[]>('/dates'),
  addDate: (date: { name: string; day: string }) =>
    call<ReadyDate>('/dates', { method: 'POST', body: JSON.stringify(date) }),
  changeDate: (id: number, date: { name: string; day: string }, version?: number) =>
    call<ReadyDate>(`/dates/${id}`, { method: 'PUT', body: JSON.stringify(date), headers: ifMatch(version) }),
  removeDate: (id: number, version?: number) => call<null>(`/dates/${id}`, { method: 'DELETE', headers: ifMatch(version) }),
  account: () => call<Account>('/account'),
  sharedLists: () => call<SharedList[]>('/admin/shared-lists'),
  pipers: (all = false) => call<Pipers>(`/admin/pipers${all ? '?all=true' : ''}`),
  /** Send Feedback (builder note 63): the piper's words and the app's version. */
  sendFeedback: (feedback: { words: string; appVersion: string }) =>
    call<{ id: number }>('/feedback', { method: 'POST', body: JSON.stringify(feedback) }),
  /** The admin's: feedback still to read, newest first. */
  feedback: () => call<FeedbackList>('/admin/feedback'),
  feedbackDone: (id: number) => call<null>(`/admin/feedback/${id}/done`, { method: 'POST' }),
  signOut: () => call<null>('/sign-out', { method: 'POST' }),
  deleteAccount: () => call<null>('/account', { method: 'DELETE' }),
  assistant: () => call<AssistantStatus>('/assistant'),
  askAssistant: (message: AssistantMessage) =>
    call<AssistantReply>('/assistant/messages', { method: 'POST', body: JSON.stringify(message) }),
  /** `dates`: the places of the dates left ticked on a card of dates; left out, the card as proposed. */
  applyProposal: (id: string, chosen: Record<string, TuneType> = {}, dates?: number[]) =>
    call<ProposalDone>(`/assistant/proposals/${id}/apply`, { method: 'POST', body: JSON.stringify({ chosen, dates }) }),
  deleteSharedLists: () => call<{ deleted: number }>('/assistant/shared-lists', { method: 'DELETE' }),
  undoProposal: (id: string) => call<ProposalDone>(`/assistant/proposals/${id}/undo`, { method: 'POST', body: '{}' }),
  saveSettings: (settings: Settings, version = settings.version) =>
    call<Settings>('/settings', { method: 'PUT', body: JSON.stringify(settings), headers: ifMatch(version) }),
  addPlan: (plan: PlanChange) => call<SessionPlan>('/session-plans', { method: 'POST', body: JSON.stringify(plan) }),
  changePlan: (id: number, plan: PlanChange, version?: number) =>
    call<SessionPlan>(`/session-plans/${id}`, { method: 'PUT', body: JSON.stringify(plan), headers: ifMatch(version) }),
  reorderPlans: (planIds: number[]) =>
    call<SessionPlan[]>('/session-plans/order', { method: 'PUT', body: JSON.stringify({ planIds }) }),
  tunes: () => call<Tune[]>('/tunes'),
  tune: (id: number) => call<Tune>(`/tunes/${id}`),
  addTune: (tune: TuneChange) => call<Tune>('/tunes', { method: 'POST', body: JSON.stringify(tune) }),
  changeTune: (id: number, tune: TuneChange, version?: number) =>
    call<Tune>(`/tunes/${id}`, { method: 'PUT', body: JSON.stringify(tune), headers: ifMatch(version) }),
  /** Archives it (builder note 33): out of the lists and recommendations, kept whole to restore. */
  archive: (kind: ArchiveKind, id: number) => call<null>(`/archive/${kind}/${id}`, { method: 'POST' }),
  restore: (kind: ArchiveKind, id: number) => call<null>(`/archive/${kind}/${id}/restore`, { method: 'POST' }),
  archived: () => call<Archived>('/archive'),
  tuneNames: (search: string) => call<TuneNameSuggestion[]>(`/tune-names?search=${encodeURIComponent(search)}&limit=8`),
  /** Names pipers added that the catalogue doesn't have, most added first (an admin's review). */
  unlistedNames: () => call<UnlistedName[]>('/tune-names/unlisted?limit=200'),
  /** With instead, the type wins over the catalogue's others for the name (Connor, 11 Dec 2026). */
  addToCatalogue: (name: TuneNameSuggestion & { instead?: boolean }) =>
    call<null>('/tune-names', { method: 'POST', body: JSON.stringify(name) }),
  dismissUnlisted: (name: TuneNameSuggestion) =>
    call<null>('/tune-names/unlisted', { method: 'DELETE', body: JSON.stringify(name) }),
  calendar: (date: string, month: string) => call<PracticeCalendar>(`/progress/calendar?date=${date}&month=${month}`),
  sessionsOn: (date: string) => call<LoggedSession[]>(`/sessions?from=${date}&to=${date}`),
  /**
   * Starts a session in the log. The key makes a repeat of the same start (a retry after the
   * connection dropped before the answer came) get the session already started, not a second.
   */
  startSession: (session: Omit<LoggedSession, 'id'>, key?: string) =>
    call<LoggedSession>('/sessions', {
      method: 'POST', body: JSON.stringify(session), headers: key === undefined ? {} : { 'Idempotency-Key': key },
    }),
  replaceSessionItems: (sessionId: number, items: PlayedItem[]) =>
    call<LoggedSession>(`/sessions/${sessionId}/items`, { method: 'PUT', body: JSON.stringify(items) }),
  fill: (date: string, items: Item[], kind: FillKind) =>
    call<{ item: Item | null }>('/sessions/recommend/fill', { method: 'POST', body: JSON.stringify({ date, items, ...kind }) }),
  markPlayed: (sessionId: number, item: number, tune: number, played: boolean) =>
    call<LoggedSession>(`/sessions/${sessionId}/items/${item}/tunes/${tune}`,
      { method: 'PATCH', body: JSON.stringify({ played }) }),
}

/** Whether two sessions' items hold the same tunes, played the same. */
function sameItems(a: PlayedItem[], b: PlayedItem[]): boolean {
  return a.length === b.length && a.every((item, i) => {
    const other = b[i]
    return other !== undefined && item.fixedSetId === other.fixedSetId && item.tunes.length === other.tunes.length
      && item.tunes.every((tune, t) => tune.tuneId === other.tunes[t]?.tuneId && tune.played === other.tunes[t]?.played)
  })
}

/**
 * Starts a session in the log with the app's key for it. If the start had already reached the log
 * (only its answer was lost), the log has the session as it was then: anything ticked since is
 * sent with the items, so the log ends up with the session as the phone has it now.
 */
export async function startSession(session: Omit<LoggedSession, 'id'>, key: string): Promise<LoggedSession> {
  const logged = await api.startSession(session, key)
  return sameItems(logged.items, session.items) ? logged : api.replaceSessionItems(logged.id, session.items)
}

/** A new key for starting a session. */
export function newStartKey(): string {
  return crypto.randomUUID()
}
