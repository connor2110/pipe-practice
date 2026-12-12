// The load test's pipers (deploy/loadtest/README.md): each virtual user is one made-up piper, signed
// in as their own account (loadtest-<n>, seeded by seed.sql), doing what the app does on a practice
// night, request for request (web/src/api.ts, App.tsx, Tonight.tsx, useSessionLog.ts, Done.tsx,
// Progress.tsx, Repertoire.tsx): open the app, open Tonight, play the session ticking each tune,
// finish, look at Progress and Repertoire, and come back for another night. No assistant calls.
//
// run.sh runs it once per step: k6 run -e VUS=50 -e DURATION=5m pipers.js. On its own:
//   k6 run -e BASE_URL=https://localhost -e VUS=10 -e DURATION=2m deploy/loadtest/pipers.js

import http from 'k6/http'
import { check, sleep } from 'k6'
import exec from 'k6/execution'
import { Counter, Trend } from 'k6/metrics'

// The API as the app reaches it, through Caddy and nginx; API_URL points at an API directly instead.
const BASE = __ENV.API_URL || (__ENV.BASE_URL || 'https://localhost') + '/api'
const VUS = Number(__ENV.VUS || 10)
const PIPERS = Number(__ENV.PIPERS || 200)
// Seconds between two ticks. A real piper ticks a tune every minute or two; the default plays about
// four times as fast, so a step of a few minutes sees whole nights. Each piper still makes only a
// handful of requests a minute (the summary's per_piper_per_minute), far under the 120 limit.
const TICK_MIN = Number(__ENV.TICK_MIN || 10)
const TICK_MAX = Number(__ENV.TICK_MAX || 30)

export const options = {
  scenarios: {
    pipers: { executor: 'constant-vus', vus: VUS, duration: __ENV.DURATION || '5m', gracefulStop: '30s' },
  },
  // Caddy's certificate for "localhost" is its own, not a public one.
  insecureSkipTLSVerify: true,
  // A piper stays signed in from one night to the next.
  noCookiesReset: true,
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  // Thresholds only so the summary has these sub-metrics; run.sh decides when to stop.
  thresholds: {
    'http_req_duration{name:recommend}': ['max>=0'],
  },
}

const rateLimited = new Counter('status_429')
const serverErrors = new Counter('status_5xx')
const refused = new Counter('status_4xx_other')

if (VUS > PIPERS) {
  throw new Error(`VUS (${VUS}) is more than the pipers seeded (PIPERS=${PIPERS})`)
}

// Per virtual user (each has its own copy of this module): signed in yet, and the CSRF token.
let signedIn = false
let xsrf = null

function between(low, high) {
  return low + Math.random() * (high - low)
}

function noted(response) {
  if (response.status === 429) rateLimited.add(1)
  else if (response.status >= 500 || response.status === 0) serverErrors.add(1)
  else if (response.status >= 400) refused.add(1)
  check(response, { 'answered 2xx': (r) => r.status >= 200 && r.status < 300 })
  return response
}

function params(name, extraHeaders) {
  const headers = { 'Content-Type': 'application/json', ...(extraHeaders || {}) }
  return { headers, tags: { name } }
}

function get(path, name) {
  return noted(http.get(BASE + path, params(name)))
}

/** A change, with the CSRF token the app sends back (api.ts, csrfHeader). */
function change(method, path, body, name, extraHeaders) {
  const headers = { 'X-XSRF-TOKEN': xsrf || '', ...(extraHeaders || {}) }
  return noted(http.request(method, BASE + path, body === undefined ? null : JSON.stringify(body), params(name, headers)))
}

/** Several GETs at once, as the app's Promise.all. */
function getAll(requests) {
  return http.batch(requests.map(([path, name]) => ['GET', BASE + path, null, params(name)])).map(noted)
}

function day(offset) {
  const date = new Date(Date.now() + offset * 86400000)
  return date.toISOString().slice(0, 10)
}

function json(response) {
  try {
    return response.json()
  } catch (e) {
    return null
  }
}

/** The test-only sign-in (LoadTestSignIn): the same session a Google sign-in would leave. */
function signIn() {
  const subject = `loadtest-${exec.vu.idInTest}`
  const response = noted(http.post(`${BASE}/loadtest/sign-in?subject=${subject}`, null, { tags: { name: 'sign-in' } }))
  signedIn = response.status === 204
}

/** The app opening: the account first (it sets the CSRF cookie), then plans and progress. */
function openApp(date) {
  get('/account', 'account')
  const cookies = http.cookieJar().cookiesForURL(BASE)
  xsrf = cookies['XSRF-TOKEN'] ? cookies['XSRF-TOKEN'][0] : null
  getAll([['/session-plans', 'session-plans'], [`/progress?date=${date}`, 'progress']])
}

/** Tonight: the recommendation, with what Tonight loads beside it. */
function tonight(date) {
  const response = change('POST', '/sessions/recommend', { date }, 'recommend')
  getAll([[`/sessions?from=${date}&to=${date}`, 'sessions-on'], [`/progress?date=${date}`, 'progress'], ['/tunes', 'tunes']])
  return response.status === 200 ? json(response) : null
}

/**
 * Playing: a tick per tune, a minute or two apart in life. The first tick starts the session in the
 * log (POST /sessions with an Idempotency-Key, carrying what's ticked), and each tick is a PATCH, the
 * first one too (useSessionLog.ts). One tune in twenty is left unplayed.
 */
function play(date, recommendation) {
  const items = recommendation.items.filter((item) => item.kind !== 'TIMED' && item.tunes.length > 0)
  const played = items.map((item) => item.tunes.map(() => false))
  const key = `loadtest-${exec.vu.idInTest}-${exec.vu.iterationInScenario}-${Date.now()}`
  let sessionId = null
  for (let i = 0; i < items.length; i++) {
    for (let t = 0; t < items[i].tunes.length; t++) {
      sleep(between(TICK_MIN, TICK_MAX))
      if (Math.random() < 0.05) continue
      played[i][t] = true
      if (sessionId === null) {
        const started = change('POST', '/sessions', {
          date,
          lengthMinutes: Math.round(recommendation.lengthSeconds / 60),
          sessionPlanId: recommendation.plan.id,
          items: items.map((item, n) => ({
            fixedSetId: item.fixedSetId,
            tunes: item.tunes.map((tune, m) => ({ tuneId: tune.id, played: played[n][m] })),
          })),
        }, 'session-start', { 'Idempotency-Key': key })
        const body = json(started)
        if (body === null || body.id === undefined) return
        sessionId = body.id
      }
      change('PATCH', `/sessions/${sessionId}/items/${i}/tunes/${t}`, { played: true }, 'tick')
    }
  }
  // Done: the night's figures, and tomorrow's recommendation kept for offline (Done.tsx).
  get(`/progress?date=${date}`, 'progress')
  change('POST', '/sessions/recommend', { date: day(1) }, 'recommend')
}

export default function () {
  const date = day(0)
  if (!signedIn) {
    // Not everyone at the same second: pipers sit down over the first half minute.
    sleep(between(0, 30))
    signIn()
    if (!signedIn) {
      sleep(10)
      return
    }
  }
  openApp(date)
  sleep(between(2, 6))

  const recommendation = tonight(date)
  if (recommendation !== null) play(date, recommendation)
  sleep(between(5, 15))

  // Progress, with its calendar.
  getAll([[`/progress?date=${date}`, 'progress'], ['/tune-types', 'tune-types'],
    [`/progress/calendar?date=${date}&month=${date.slice(0, 7)}`, 'calendar']])
  sleep(between(10, 30))

  // Repertoire.
  getAll([[`/progress?date=${date}`, 'progress'], ['/tune-types', 'tune-types'], ['/fixed-sets', 'fixed-sets'],
    ['/tunes', 'tunes'], ['/settings', 'settings']])
  // Until the next night (much compressed).
  sleep(between(20, 60))
}

function value(metric, stat) {
  const found = metric && metric.values ? metric.values[stat] : undefined
  return found === undefined ? 0 : found
}

/** One line run.sh reads, and a short summary for people. */
export function handleSummary(data) {
  const m = data.metrics
  const seconds = data.state.testRunDurationMs / 1000
  const requests = value(m.http_reqs, 'count')
  const result = {
    vus: VUS,
    requests,
    rps: (requests / seconds).toFixed(1),
    per_piper_per_minute: (requests / VUS / (seconds / 60)).toFixed(1),
    p50: value(m.http_req_duration, 'med').toFixed(0),
    p95: value(m.http_req_duration, 'p(95)').toFixed(0),
    p99: value(m.http_req_duration, 'p(99)').toFixed(0),
    max: value(m.http_req_duration, 'max').toFixed(0),
    recommend_p95: value(m['http_req_duration{name:recommend}'], 'p(95)').toFixed(0),
    error_pct: (value(m.http_req_failed, 'rate') * 100).toFixed(2),
    s429: value(m.status_429, 'count'),
    s5xx: value(m.status_5xx, 'count'),
    s4xx: value(m.status_4xx_other, 'count'),
  }
  const line = 'RESULT ' + Object.entries(result).map(([k, v]) => `${k}=${v}`).join(' ')
  const people = `${VUS} pipers, ${seconds.toFixed(0)} s: ${requests} requests (${result.rps}/s, ` +
    `${result.per_piper_per_minute} a minute per piper); p50 ${result.p50} ms, p95 ${result.p95} ms, ` +
    `p99 ${result.p99} ms, recommend p95 ${result.recommend_p95} ms; errors ${result.error_pct}% ` +
    `(429: ${result.s429}, 5xx: ${result.s5xx}, other 4xx: ${result.s4xx})`
  return { stdout: `\n${people}\n${line}\n` }
}
