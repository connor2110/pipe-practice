# The load test

How many pipers practising at once the 2 GB server holds (builder note 64; docs/PLAN.md section 9,
"Hosting shape"). It runs the production Compose file with its memory limits, on any machine with
Docker, and never touches the live server.

## Run it

From the repository's root, on a machine with Docker and Docker Compose 2.24.4 or newer (on Windows,
from Git Bash):

```
deploy/loadtest/run.sh
```

Nothing else is needed: the images, the load test's jar and k6 are all built or pulled by Docker.
Ports 80, 443 and 127.0.0.1:8081 must be free. It takes about 40 minutes with the defaults: the
image builds, then a minute's warm-up and five steps of five minutes.

It prints a table, and keeps it with every log in `deploy/loadtest/results/<time>/` (not committed):
`results.md`, `k6-<pipers>.log`, `samples-<pipers>.txt` and `api.log`. The table goes into PLAN.md
section 9 ("The load test").

What it does, in order:

1. Builds the API and web images from this checkout (or pulls published ones: see Settings).
2. Starts `deploy/compose.prod.yaml` with `compose.loadtest.yaml` on top, as project `birl-loadtest`
   from an empty database. Everything in the production file stands, the memory limits too (db 512m,
   api 768m, web 64m, caddy 128m), behind Caddy with its own certificate for `localhost`, as CI's
   production-stack job does. The overlay changes only: the API image (below), sign-in on with a
   made-up Google client, the assistant off, Docker's own log files in place of the journal (Docker
   Desktop has none), and the CPUs.
3. Seeds the pipers (`seed.sql`): 200 by default, `loadtest-1` to `loadtest-200`.
4. Warms up with 10 pipers for a minute, not recorded. Any error there stops the run.
5. Steps up: 10, 25, 50, 100 and 200 pipers, five minutes each. Each step records the response times
   (p50, p95, p99, and p95 of Tonight's recommendation alone), errors (429s and 5xx counted apart),
   the API's and database's memory and CPU (`docker stats`), the database's connections
   (`pg_stat_activity`: busy and open) and the API's own pool (Hikari's busy and waiting, from its
   Actuator on 127.0.0.1:8081), sampled every few seconds.
6. Stops at the first step whose p95 passes 1 second or which has any error, and says which. If any
   429 came back, it says so: pipers behaving normally should never meet the rate limit (120 a minute
   a piper), so that's a finding.
7. Removes the stack and its volumes.

**CPUs.** All four containers share CPUs 0 and 1, to stand for the server's two; k6 gets the rest.
Lightsail's CPUs are burstable, so a long busy spell on the real server can be slower than here.
With only two CPUs for Docker, k6 shares them, which makes the figures pessimistic (it says so).

## What each piper does

Each k6 virtual user is one piper, signed in as their own account, doing what the app does
(`web/src/api.ts`, `App.tsx`, `Tonight.tsx`, `useSessionLog.ts`, `Done.tsx`, `Progress.tsx`,
`Repertoire.tsx`), request for request:

1. Signs in once (the test-only way in, below), then opens the app: `GET /account` (which sets the
   CSRF cookie), `/session-plans` and `/progress`.
2. Opens Tonight: `POST /sessions/recommend`, with `/sessions?from&to`, `/progress` and `/tunes`.
3. Plays it: a tick per tune. The first starts the session in the log (`POST /sessions` with an
   `Idempotency-Key`); each tick is `PATCH /sessions/{id}/items/{i}/tunes/{t}`. One tune in twenty
   is left unplayed.
4. Finishes: `/progress`, and tomorrow's recommendation kept for offline.
5. Progress (`/progress`, `/tune-types`, `/progress/calendar`), then Repertoire (`/progress`,
   `/tune-types`, `/fixed-sets`, `/tunes`, `/settings`), and back for another night.

No assistant calls. **Time is compressed:** a real piper ticks a tune every minute or two; these tick
every 10 to 30 seconds (`TICK_MIN`, `TICK_MAX`), so a step of five minutes sees whole nights. Each
piper still makes only a handful of requests a minute, far under the 120 limit; the table's
"Req/min per piper" shows it. So N virtual pipers make a few times the requests of N real ones in the
same minutes: read the Req/s column as the load, and the Pipers column as an upper bound on real
pipers at once.

## The test-only sign-in, and how it's kept out of production

Sign-in stays on, as on the server, so every request takes the real path: the session in the
database, the CSRF token, the account lookup and the per-piper rate limit. Only Google is replaced.
`POST /api/loadtest/sign-in?subject=loadtest-7` ends where a real Google sign-in does
(`SecurityConfig.signedIn`): the account made or found by `Accounts.signIn`, and a Google OpenID
sign-in for that subject kept in a new session. It's `loadtest/` (`LoadTestSignIn`,
`LoadTestSignInAutoConfiguration`).

It can't reach production, three ways over:

1. **It isn't in the production image.** It's its own Gradle module, `loadtest/`, which nothing
   depends on. The API's image (`Dockerfile`) builds `:api:bootJar` from engine, cli and api only;
   the loadtest folder isn't even copied in, so `settings.gradle.kts` doesn't include it there.
   That image runs `java -jar /app/app.jar`, which loads only what's inside the jar.
2. **Only the load test's image loads it.** `api.Dockerfile` starts FROM the API's image, adds
   `loadtest.jar` in `/app/loadtest/`, and runs the same jar through Spring Boot's
   PropertiesLauncher with `-Dloader.path=/app/loadtest`. That image is tagged
   `birl-loadtest/api-signin:local`, built only by `compose.loadtest.yaml`, and never pushed; the
   server pulls only `ghcr.io/connor2110/pipe-practice/api`.
3. **Even loaded, it's off unless `BIRL_LOADTEST=yes`.** Only the overlay sets it. With it on, the
   API logs a warning at start ("LOAD TEST SIGN-IN IS ON").

And it signs in only subjects named `loadtest-` and a number, never a real Google subject (those are
numbers alone), with `@loadtest.invalid` emails. Tested: `LoadTestSignInAutoConfigurationTest`
(off without the switch, or with any value but `yes`), `LoadTestSignInTest`, and
`LoadTestDatabaseTest` (CI, with Docker: the seed on the real schema, then a seeded piper signs in
and plays a night through the whole app).

## The pipers' data

`seed.sql` is all made up. Each piper has 30 to 60 tunes across the types (a few piobaireachd among
them), 3 fixed sets, 3 session plans in rotation, and about a year of sessions: 4 nights in 5, 4 to 8
items each, nearly every tune ticked. 200 pipers is about 9,000 tunes, 58,000 sessions and 700,000
logged tunes; it took 29 seconds on a 2-core laptop's PostgreSQL. It writes the tables directly, so a
migration that changes them can break it: `LoadTestDatabaseTest` runs it in CI to catch that.

## Settings

All optional, as environment variables:

| Variable | Default | |
| --- | --- | --- |
| `STEPS` | `10 25 50 100 200` | Pipers at each step. The largest is how many are seeded. |
| `STEP_DURATION` | `5m` | How long each step runs. |
| `WARMUP` | `1m` | The warm-up, not recorded. |
| `P95_LIMIT_MS` | `1000` | Stop after the step whose p95 passes this. |
| `TICK_MIN`, `TICK_MAX` | `10`, `30` | Seconds between ticks (a real piper: 60 to 120). |
| `BIRL_IMAGES`, `BIRL_VERSION` | built here | Published images instead, e.g. `BIRL_IMAGES=ghcr.io/connor2110/pipe-practice BIRL_VERSION=latest`. |
| `BIRL_LOADTEST_CPUS` | `0,1` | The CPUs the stack shares. |
| `KEEP` | `0` | `1` leaves the stack running afterwards (`docker compose -p birl-loadtest down -v` removes it). |

For instance, a quick try: `STEPS="10 25" STEP_DURATION=2m deploy/loadtest/run.sh`.

## Files

| File | What it is |
| --- | --- |
| `run.sh` | The whole test, one command. |
| `pipers.js` | The pipers, for k6. |
| `seed.sql` | The made-up pipers and their year of practice. |
| `compose.loadtest.yaml` | The overlay on `compose.prod.yaml`. |
| `api.Dockerfile` | The API's image plus the test-only sign-in. |
| `../../loadtest/` | The sign-in itself, and its tests. |
