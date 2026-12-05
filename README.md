# Birl

A practice planner for solo pipers: it says what to play each night so that, over time, every tune
gets about the same practice and plays in varied combinations, rather than the same favourites
over and over.

**Status: release 0.** The recommendation engine and a small command line. There is no app yet.
See [`docs/PLAN.md`](docs/PLAN.md) for the plan and the rules, and
[`docs/DESIGN.md`](docs/DESIGN.md) for the design of the app to come.

## How it decides

The piper sets up session plans: ordered blocks such as "three 3/4 marches, two MSRs, a
piobaireachd". The plans rotate A, B, C, A... For each block, the engine picks tunes in this order
of preference:

1. With a target date, in its final 14 days: anything not yet played in them.
2. Fewest plays in the last 4 weeks, compared only with tunes of the same type.
3. Among tunes with equal plays, the one paired least often with the tunes already in this item.
4. The longest since last played, then the order of the repertoire, so the result is repeatable.

Tunes already picked tonight count as played, so a tune comes round twice in one session only when
every other tune of its type is already in it. Fixed sets count as one thing each and are balanced
only against each other.

If tonight is shorter than the plan, it suggests whole items to drop. If tonight is longer than
usual, it suggests whole items to add. It never shortens an item. Recommendations come only from
the log of what was actually played.

## Layout

```
engine/   The recommender: plain Java, no dependencies, no clock. The date is always passed in.
          Example tests and jqwik property tests for every rule in PLAN.md section 5.
cli/      A command line over the engine: reads JSON files, prints a session, appends to the log.
samples/  A made-up repertoire and log.
```

## The API (in progress)

`api/` is a Spring Boot REST API over the engine, storing everything in PostgreSQL (JPA, with
Flyway migrations). So far: tunes, tune types, settings, and suggestions from a catalogue of
well-known tune names while a new tune's name is typed (`GET /tune-names?search=...`). To run it:

```
cp .env.example .env              # then choose a password in .env
docker compose up -d --build      # PostgreSQL 18, the API, and the app on http://localhost:3000
```

Or run only the database in Docker (`docker compose up -d db`) and the API from Gradle:
`DB_PASSWORD=... ./gradlew :api:bootRun`.

The OpenAPI docs are at http://localhost:8080/docs. The database tests use Testcontainers, so they
need Docker; without it they are skipped.

## The web app (in progress)

`web/` is the app the piper uses: React and TypeScript on Vite, following
[`docs/DESIGN.md`](docs/DESIGN.md). It follows the phone's light or dark setting. So far it shows
Tonight's running order, the repertoire, the session plans and progress; logging comes next.

```
cd web
npm ci
npm run dev        # http://localhost:5173, with the API on :8080 behind /api
npm test
```

## Build and test

Needs a JDK 21 or later to run Gradle; the build itself uses Java 25 and downloads it if needed.

```
./gradlew build
```

## Try the command line

```
./gradlew :cli:installDist
cp samples/log.json my-log.json
cli/build/install/pipe-practice/bin/pipe-practice recommend -r samples/repertoire.json -l my-log.json -d 2026-12-04
cli/build/install/pipe-practice/bin/pipe-practice recommend -r samples/repertoire.json -l my-log.json -d 2026-12-04 -m 15
cli/build/install/pipe-practice/bin/pipe-practice log       -r samples/repertoire.json -l my-log.json -d 2026-12-04
```

- `recommend` prints tonight's session: the next plan in the rotation, at your usual length unless
  `-m` gives another.
- Both commands take edits to tonight's session, numbered as `recommend` prints them:
  - `--accept-length-change` takes the suggested drops or additions.
  - `--replace 2` swaps item 2 for a suggested replacement of the same kind, avoiding its tunes.
  - `--remove 4` drops item 4.
  - `--add msr`, `--add "3/4 march x3"`, `--add piobaireachd`, `--add set` or
    `--add set:medley-1` adds an item, with its tunes filled in by the same rules.

  `recommend` prints the edited session under the recommendation, with a warning if it goes
  over tonight's length.
- `log` adds tonight's session, with the same edits, to the log as played. The engine is
  deterministic, so it recomputes exactly what `recommend` printed. Also:
  - `--with-date-additions` also logs the items offered for a target date.
  - `--not-played reel-a,jig-b` marks tunes you didn't play, for a partial run.
- `-p B` uses plan B tonight instead of the next one; the rotation carries on from B.
- `-d` defaults to today.

To try a target date, add `"targetDate": "2026-12-10"` to `settings` in the repertoire file.

---

© Connor Jardine. All rights reserved. The source is shown for reference and is not
licensed for reuse.
