# Reviewing a Birl pull request

Guidance for drone, the agent that reviews and merges PRs into `main` (CLAUDE.md, "How Connor
likes to work"), and for anyone else reviewing. drone reads this file from `main`, never from the
PR under review, so a PR that changes it takes effect only once it's merged.

It comes from drone's first 163 PRs (to 11 Dec 2026): what it caught that mattered, and where its
findings missed the project's context.

## What a merge does now

- Birl is live at usebirl.co.uk. CI on `main` publishes the images, and the server's `deploy.sh`
  pulls them within 5 minutes: an approval is on the live site about 20 minutes later, with real
  pipers' data behind it.
- A deploy can be undone by pinning the previous images (`deploy/README.md`, "When a deploy
  fails"). That only works because migrations only add and API changes stay additive for a
  release (CLAUDE.md, "Migrations only add"). A change that breaks that is a real finding.
- Each piper has their own account (PLAN.md §9, "Sign-in, from release 3"). Every record
  belongs to an account, and one piper must never see or change another's.
- The repository is public, all rights reserved. Recruiters read the code.

## How severe is it

**Blocker or major:** it would go wrong on the live site, and the PR's tests don't show it
doesn't. For example:
- a crash, a 500 or a request that always fails (a query with the wrong number of values);
- a piper's practice lost, overwritten, double-counted or shown to another account;
- a migration the current database can't take, or one the previous release can't run on;
- money: an assistant message charged twice, refunded after it was billed, or not limited;
- a secret, or a real person's practice log, committed;
- a route opened without the sign-in, or a check on who owns a record missing;
- an engine rule in PLAN.md §5 broken, or a property test that no longer tests its property;
- the build itself made unsafe (the bar for build files in your instructions).

**Minor:** everything else worth saying. In particular these are minor, never major:
- A decision the PR relies on that isn't yet written in PLAN.md §9 (or the doc it belongs in).
  Ask for it to be recorded there. Don't ask for Connor's sign-off: the author records what
  Connor said, with the date and his words, as §9 already does.
- Wording, comments, docs that lag a step behind the code, a missing test for something
  plainly right.

Keep the same severity for the same problem on every head. If you called it minor before and
nothing in the code changed, it's still minor.

## Decided already: not findings

PLAN.md §9 holds what Connor has decided. Before reporting something as against the rules, check
§9 for an entry that allows it. These ones have come up:
- The server's secrets live in `/opt/birl/.env` on the server (CLAUDE.md, the accepted
  exception). A `.env` that isn't in the repo is not a finding.
- Google's Maven, for `android/` only, limited to `com.android.*`, `com.google.*` and
  `androidx.*` (§9, "Android is a Trusted Web Activity"). Anything else from outside Maven
  Central still is a finding.
- Apache 2.0 headers on the Gradle wrapper and on the files Bubblewrap generated in `android/`
  (same entry). Those are Google's and Gradle's files; the repository's own code stays all
  rights reserved.
- An embedded PostgreSQL 17 for the model test where there's no Docker (§9, "One exception: the
  model test without Docker"). Everything else tests on 18.
- The 29 demo tunes in `web/demo/demo-tunes.txt` are public (§9, "The demo's tunes are
  public"). The nights the demo logs are made up.
- What Connor chose to make public (the domain, his contact address in the privacy notice) is
  his choice. His real name appears only in the privacy notice and store listings.

## Points already answered

When the author replied on an earlier head with `<!-- drone-reply -->` and you accepted it,
don't raise the same point again, as major or minor, unless the code has changed in a way that
brings it back. Say what changed if you do.

## PRs that depend on each other

A PR is reviewed against what its base branch holds now. If it says it depends on another PR,
it's merged after that one, and the gate only merges into an up-to-date `main`. So don't report
"this contradicts PLAN.md" when the PR's own diff, or the PR it names as going first, changes
PLAN.md to match: check the diff. If the PR it depends on hasn't merged, say so in the summary,
as a minor, not as a finding against this PR's code.

## PRs that close an issue

Work comes as GitHub issues (CLAUDE.md, "Work comes as GitHub issues"). A PR that says `Closes #n`
should do what that issue asks: its "What" and "Done when", and nothing its "Not included" rules
out. When you have the issue's text, a gap between the two is worth a finding (major if the PR
leaves out something the issue requires, minor otherwise).

## What has been worth the most

The findings that mattered most so far, to keep looking for:
- async and React state: cached rejected promises, stale closures, a state set to the same
  value so nothing reruns, two saves racing;
- data a piper could lose without warning: sign-out with unsent practice, records keyed on
  something that can be empty;
- code that drifts from PLAN.md §5, and tests that assert the bug;
- shell scripts that carry on after a failure (`set -e` doesn't reach inside `$(...)`);
- a fix from the previous round that breaks something else.
