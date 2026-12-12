# Birl (pipe-practice) — working notes

The app is called **Birl**; the repository and folder stay `pipe-practice`.

A practice planner for a solo piper: a general "practise everything evenly" app, not a
competition planner.
- The piper enters their tunes and sets.
- They pick a session length (30, 45, 60 minutes or any).
- The app recommends what to play to fill it: varied combinations such as MSRs, fixed
  sets and single tunes.
- The piper edits that freely, plays, and logs what they actually played.

Over time, every tune gets even practice in varied combinations, rather than the same
favourite over and over. A date (a competition, say) is optional: if one is set,
everything gets played at least once in the fortnight before it.

**Read [`docs/PLAN.md`](docs/PLAN.md) first.** It holds the version 1 scope, the
scheduling rules, the data model and the release order. [`docs/DESIGN.md`](docs/DESIGN.md)
is the design for release 1, signed off by Connor: follow it for anything visual.

**Where things stand (11 Dec 2026):** Birl is live at usebirl.co.uk, with sign-in, accounts
and the assistant; each merge to `main` deploys itself (`deploy/README.md`). PLAN.md §9
records every decision, and PLAN.md §8 the release order. The open questions left in PLAN.md §10 don't block it. When Connor
answers one, record it in §9 (Decided) and delete the question. Items marked PROVISIONAL
in §9 are the planning agent's calls, not yet confirmed by Connor.

**Building:** `./gradlew build` runs everything (Gradle 9.9, Java 25 toolchain). JUnit
stays on 5.x while jqwik 1.x needs JUnit Platform 1.x. The order for dropping and adding
items lives in one class behind `LengthFitter` (`ProtectedKindsFitter`), so it is easy to
change once Connor has tried it.

## Who this is for
- **Owner:** Connor Jardine, a software engineer with 6 years at JP Morgan and Barclays
  (mostly Python, React, AWS). He's a Grade 1 piper, so ask him about piping terms
  instead of guessing.
- **First user:** a piper friend of Connor's, who had the idea. Get him using version 1
  before building anything more.
- **Why Java:** this is Connor's public **Java / Spring Boot** project for his CV.
  - His other Java work, a backtester in a private repo, is offline only.
  - This repo is the code recruiters and interviewers can read.
  - So build it to a senior standard, and keep it something he can explain line by line.

## Decisions already made (don't reopen them without asking)
- **Single person only.** No bands, pipe majors, groups or sharing.
- **Solo and band practice are separate.** A piper practises their own material in a block,
  then their band's; the app never mixes the two. Version 1 is solo only. Band practice
  comes later as its own space, never balanced or paired with solo material.
- **A web app first,** installable on a phone as a PWA. iOS and Android apps come later,
  only once people use it.
- **Paid, maybe, later:** a couple of pounds a month to cover running costs. Stripe on
  the web. Not in version 1.
- **The repo is public with no licence.** It's all rights reserved, and the README says
  so. Connor's reasoning: pipers aren't technical, the community is small, and a copy
  would look bad on whoever made it. Because the code is public:
  - Secrets never go in the repo. Use `.env` (gitignored) locally and AWS Secrets
    Manager or Parameter Store when it's deployed. Accepted exception (Connor, 11 Dec 2026:
    "Yes, keep the file"): the server keeps its secrets in `/opt/birl/.env` (root only,
    mode 600), until the hosting next changes (a managed database or a second server), when
    it's looked at again. Don't move them or add a secret store until asked.
    `deploy/README.md`, "The server's secrets", names what it holds.
  - Turn on GitHub secret scanning and push protection.
- **Migrations only add** (builder note 53, A): each one must leave the previous release able to
  run, so a deploy can be undone. Add a column or table before the code uses it. Drop one only in
  a release after the code stopped using it. A column the old release writes stays nullable or
  keeps a default. API changes stay additive for at least one release too: a piper who pressed
  "Later" on the new-version prompt runs the old app against the new API. CI's production-stack
  job checks the release before starts on the new schema.
  - Test and seed data are made up. Never commit a real person's practice log.
  - Security comes from checks on who is signed in and who owns each record, never from
    the code being hidden.

## Stack (check the current versions when starting)
- **Back end:** Java (current LTS), Spring Boot, Gradle (Kotlin DSL).
- **Database:** PostgreSQL, with Flyway for migrations.
- **Tests:** JUnit 5, jqwik for property tests, Testcontainers for integration tests.
- **Front end:** React + TypeScript + Vite, as a PWA.
- **Deployment:** Docker, GitHub Actions (CI from the first commit, Dependabot on). AWS
  with Terraform once it's hosted.
- **Sign-in when hosted:** Google and Apple sign-in. No passwords stored, ever.
- **The scheduling engine is a plain Java module with no Spring in it** (see the plan).
  It's the most interesting code in the repo, so keep it pure, deterministic and heavily
  tested.

## How Connor likes to work
- Answers are short and plain English, matter-of-fact. No preamble.
- Commit and push only when asked. Use small PRs into `main`, each with a clear
  description.
- **drone reviews and merges PRs** (set up 4 Dec 2026). It is the Surface's agent for this
  repo, on the same engine as simpson and snagger (betfair-notifier's SIMPSON.md). It
  reviews every PR into `main` from connor2110 or Dependabot and squash-merges it once
  the review approves, CI is green and the branch is up to date with `main`. A merge is live
  on usebirl.co.uk about 20 minutes later (`deploy/README.md`). Keep a PR out with draft or
  the `do-not-merge` label.
  - [`docs/REVIEWING.md`](docs/REVIEWING.md) is drone's guidance for this repository:
    severity, what is already decided, and what has been worth catching. drone reads it from
    `main`. Add to it when a review shows drone is missing context.
  - The session that opens a PR watches for the review (a comment ending in
    `<!-- drone-review sha=... verdict=approve|changes -->`).
  - On `changes`, judge each finding on its merits: fix the genuine ones, with tests. For
    one that isn't genuine, don't change the code to placate it: reply on the PR with the
    evidence and `<!-- drone-reply -->`, once per head.
- **What's new** (builder note 59): a PR that changes something a piper would notice adds one
  plain sentence at the top of `web/src/whats-new.ts`, in the app's voice (what they can now do,
  not what was built), with a new `id` and the date; one that doesn't, adds none.
- **Work comes as GitHub issues** (Connor, 12 Dec 2026; issue #189). The planning agent writes
  them, from the template in `.github/ISSUE_TEMPLATE/work.md`.
  - The builder takes the oldest open issue labelled `ready` that has no pull request. The pull
    request says `Closes #n`, so merging it closes the issue.
  - A question goes as a comment on the issue, with `needs-connor` added and `ready` removed; the
    builder moves to the next issue and comes back once it's answered.
  - `blocked` means waiting on something named in the issue. `live-check` means the planning agent
    checks it on the live site after it merges.
  - Nothing private in an issue or a pull request: no server addresses or paths, nothing about
    keys, no real tune lists, no email addresses. A task that needs those says "see the private
    note".
  - `docs/DESIGN.md` here is the only copy of the design; each issue says what to change in it.
    The old builder note is closed: its numbered sections stay as the record of earlier decisions,
    so "builder note 53" in a comment still means that section.
- Don't invent figures or claims. If a piping rule is unclear, ask Connor, or ask him to
  ask his friend.
- Never type passwords or enter payment details. Connor does those himself.
