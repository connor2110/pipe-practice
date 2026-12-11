# Birl

A practice planner for solo pipers. Each night it says what to play so that, over time, every
tune gets about the same practice and plays in varied combinations, rather than the same
favourites over and over.

<p>
  <img src="docs/screenshots/tonight-light.png" alt="Tonight: the session as a running order, with the streak" width="260">
  <img src="docs/screenshots/playing-light.png" alt="Playing: the current MSR, its tunes large, with Played, Part played and Skip" width="260">
  <img src="docs/screenshots/tonight-dark.png" alt="Tonight in dark mode" width="260">
</p>

*Screenshots use made-up tune names.*

**Status: release 2.** The engine, a REST API with PostgreSQL, and the web app, running together
in Docker Compose. The app installs on a phone and works offline: tonight's session is kept on the
phone and sent when there's a signal. See [`docs/PLAN.md`](docs/PLAN.md) for the plan and the rules, and
[`docs/DESIGN.md`](docs/DESIGN.md) for the design.

## How it decides

The piper sets up session plans: ordered blocks such as "three 3/4 marches, two MSRs, a
piobaireachd". The plans take turns, A, B, C, A... For each block, the engine picks tunes in this
order of preference:

1. With a date to be ready for, in its final 14 days: anything not yet played in them.
2. Fewest plays in the last 4 weeks, compared only with tunes of the same type.
3. Among tunes with equal plays, the one paired least often with the tunes already in the item.
4. The longest since last played, then the order of the repertoire, so the result is repeatable.

With **Advanced** on in Settings, three more things come in, for pipers who want them:

- **Focus tunes**: a tune being polished comes up about twice as often as the rest of its type
  (its plays count half).
- **Timed blocks**: a warm-up or technique block in a plan, named by the piper. It counts towards
  the session's time with a countdown while playing, but isn't logged.
- **Tune keys**: tunes can have a key (A, D, B minor or G). In a set of one type, such as two 6/8
  marches, a tune in a key the set hasn't got comes first among tunes equally behind. MSRs and
  other formats are left as they are. Keys are learnt from what pipers enter, and suggested for a
  tune name once they agree.

Tunes picked tonight count as played, so a tune comes round twice in one session only when every
other tune of its type is already in it. A fixed set (a medley, or another group of the piper's
own tunes always played together) is balanced against other sets, and playing it counts for each
of its tunes too. Band practice is left out of release 1; it will be a space of its own.

If tonight is shorter than the plan, it suggests whole items to drop, keeping at least one MSR,
piobaireachd and fixed set while anything else can go. If tonight is longer than usual, it suggests
whole items to add. It never shortens an item, and it never pads a session. Recommendations come
only from the log of what was actually played, which the app writes as the piper goes. The engine
also works out the streak: nights in a row with a tune played.

## Layout

```
engine/   The recommender: plain Java, no dependencies, no clock (the date is always passed in).
          Example tests and jqwik property tests for every rule in PLAN.md section 5.
cli/      A command line over the engine, on JSON files: recommend, edit and log a session.
api/      Spring Boot REST API over the engine, with PostgreSQL (JPA, Flyway). OpenAPI at /docs.
web/      The app: React and TypeScript on Vite, following DESIGN.md, light or dark with the phone.
android/  Birl for Google Play: the website in an app (a Trusted Web Activity), built with Bubblewrap.
samples/  A made-up repertoire and log for the command line.
```

## How it's hosted

```mermaid
flowchart TB
    piper["Piper's phone or laptop<br/>(the installed web app, or the Android app)"]
    subgraph server["One Lightsail server (2 GB, London)"]
        caddy["Caddy<br/>HTTPS, the only open ports"]
        web["Web (nginx)<br/>serves the React app, passes /api on"]
        api["API (Spring Boot, Java 25)<br/>the features and the assistant,<br/>with the engine as a library inside it"]
        db[("PostgreSQL 18<br/>practice data, sign-in sessions, proposals")]
        caddy --> web --> api --> db
    end
    piper -->|HTTPS| caddy
    api --> google["Google sign-in"]
    api --> claude["Claude Haiku 5.5<br/>(the assistant)"]
    db --> s3["S3 backups<br/>nightly at 03:15, kept 35 days"]
    server --> cloudwatch["CloudWatch<br/>alarms by email"]
    actions["GitHub Actions<br/>tests, builds the images"] -.->|"the server pulls them"| server
```

- Only Caddy can be reached from outside: ports 80 and 443. The web app, the API and the database
  are reachable only inside the server.
- The server pulls new images from GitHub's registry every 5 minutes; GitHub never pushes to it.
- The engine is a library inside the API, not a program of its own.
- The assistant only proposes. Birl's own code makes each change, after the piper confirms it.

From `deploy/compose.prod.yaml` and `infra/`. When the hosting, the backups or the model change,
this changes in the same pull request.

## Run it

```
cp .env.example .env              # then choose a password in .env
docker compose up -d --build      # PostgreSQL 18, the API, and the app on http://localhost:3000
```

The app opens on a first run: add your tunes (names are suggested from a catalogue as you type),
pick a starter plan, and say how long you usually play. The API's docs are at
http://localhost:8080/docs.

The catalogue of tune names isn't in this repository: it ships empty, and the name field works as
plain typing. To load a list of names you have, write it as a CSV file with a `name,type` header
(the type is one of the API's tune types, such as `MARCH_2_4` or `PIOBAIREACHD`; a name with a
comma is quoted). Then add a `compose.override.yaml` beside `compose.yaml` (git ignores it):

```yaml
services:
  api:
    environment:
      BIRL_TUNE_NAMES_FILE: /tune-names/tune-names.csv
    volumes:
      - /path/to/your/folder:/tune-names:ro
```

Each time the API starts, it adds any names in the file it doesn't have yet, and logs how many.

To work on the app with hot reload, run the database and API in Docker and the app with Vite:

```
docker compose up -d db api
cd web && npm ci && npm run dev   # http://localhost:5173, the API behind /api
```

## Build and test

```
./gradlew build          # the engine, command line and API (Java 25, downloaded if needed)
cd web && npm test       # the app's unit tests (Vitest)
```

The API's database tests use Testcontainers and need Docker; without it they are skipped. CI also
builds the images, starts the whole stack, and runs a Playwright test of a new piper's first night
on a phone-sized browser (`web/e2e`).

## The command line

```
./gradlew :cli:installDist
cp samples/log.json my-log.json
cli/build/install/pipe-practice/bin/pipe-practice recommend -r samples/repertoire.json -l my-log.json -d 2026-12-04
cli/build/install/pipe-practice/bin/pipe-practice recommend -r samples/repertoire.json -l my-log.json -d 2026-12-04 -m 15
cli/build/install/pipe-practice/bin/pipe-practice log       -r samples/repertoire.json -l my-log.json -d 2026-12-04
```

- `recommend` prints tonight's session and the streak: the next plan in the rotation, at your
  usual length unless `-m` gives another.
- Both commands take edits, numbered as `recommend` prints them: `--accept-length-change`,
  `--replace 2`, `--remove 4`, and `--add msr`, `--add "3/4 march x3"`, `--add set` or
  `--add set:medley-1`.
- `log` adds tonight's session, with the same edits, to the log. `--not-played reel-a,jig-b`
  marks tunes you didn't play; `--with-date-additions` logs the items offered for a date.
- `-p B` picks plan B tonight; `-d` defaults to today.
- In the repertoire file, a tune can say `"focus": true` and `"key": "D"` (A, D, B minor or G), and
  a plan's block can be `{ "timed": "Warm-up", "minutes": 5 }`. They count as written; there's no
  Advanced switch on the command line. A timed block isn't logged.

---

© Connor Jardine. All rights reserved. The source is shown for reference and is not
licensed for reuse.

Third-party files keep their own licences, as their headers say: the Gradle wrapper
(`gradlew`, `gradlew.bat`, `gradle/wrapper/`, here and in `android/`) and the Android project
Google's Bubblewrap generated in `android/` are under the Apache License 2.0.
