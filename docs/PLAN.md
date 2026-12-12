# Version 1 plan: Birl

The app is called **Birl** (decided 4 Dec 2026); the repository stays `pipe-practice`.
The design for release 1 is in [`DESIGN.md`](DESIGN.md).

Drafted 3 Dec 2026, then updated the same day with Connor's answers. The open questions
are at the bottom.

## 1. The problem

A piper has many tunes in each category. For example, a March, Strathspey and Reel (MSR)
uses one tune of each kind, but a piper may have six marches, six strathspeys and six
reels. In a practice session they only get through some of them.

Left alone, people play their favourites and neglect the rest, and always pair the same
tunes together.

**What the app is:** a general "practise everything evenly" planner. It isn't built
around competitions. Each session it recommends what to play, so that over time:
1. **Every tune gets about the same practice.**
2. **The combinations vary.** March 3 gets played with different strathspeys and reels,
   not always the same ones.
3. **It adjusts to real life.** The piper changes the plan, plays something else, or
   misses a night, and the next plan works from what was actually played.

**A date is optional.** If the piper sets one (a competition, say), the plan makes sure
everything gets played at least once in the fortnight before it. Otherwise those last
two weeks are ordinary sessions.

## 2. Piping terms (confirm with Connor)

- **Tune types:**
  - 2/4 march, 3/4 march, 6/8 march, 9/8 march, strathspey, reel, hornpipe, 6/8 jig,
    9/8 jig, 12/8 jig, slow air (jigs by time signature since 8 Dec 2026: §9)
  - A retreat march is not a type of its own: it's entered under its time signature
    (usually 3/4 or 9/8).
  - piobaireachd (ceòl mòr: one long tune, often 10 to 20 minutes)
- **A format** is a fixed shape of tune types played together, for example:
  - **MSR:** one march, one strathspey, one reel, in that order.
  - **Hornpipe & Jig:** one hornpipe, one 6/8 jig (Connor, 8 Dec 2026: "6/8 jig only").
  - **A set of 3/4 marches** (the time signature): a few 3/4 marches played together.
- **Fixed sets:** a fixed list of the piper's own tunes, always played in a fixed order.
  A band's sets are band material, which version 1 leaves out (see §9, "Solo and band
  practice are separate").

## 3. How a session works

1. **The length defaults to the piper's usual session length,** set once at the start.
   They can change it for one session ("only 30 minutes tonight"). The app then
   suggests which whole items to drop, or to add if they have longer, and asks first.
2. **The shape comes from the piper's session plan:** an ordered list of blocks that
   they set up themselves, e.g. a few 3/4 marches, then a few 6/8s, then MSRs, then a
   piobaireachd. The piper decides the mix of types; the app never does.
   - They can keep several plans (one with 9/8s instead of 3/4s, one heavy on jigs).
     The app rotates through them in order (A, B, C, A...). Tonight's is the one after
     the plan last logged, so a missed day never skips a plan. The piper can pick a
     different one any night.
   - The app's job is choosing **which tunes** fill each block.
3. **The app recommends a session** from that plan and length, built from:
   - **combinations:** an MSR made of March 4 → Strathspey 1 → Reel 6, say
   - **fixed sets**
   - **single tunes:** a piobaireachd, a slow air
4. **The piper edits it.** A recommendation, never an order. They can:
   - remove an item ("not my favourite tonight")
   - add an MSR or Hornpipe & Jig (the app fills in the tunes, and they can swap any of
     them)
   - add a group of their own, such as a set of 3/4 marches
   - add a fixed set or a single tune
   - swap one tune in a combination for another of the same type

   As they edit, the running total against the chosen length updates. Going over is
   allowed, with a warning.
5. **They log as they go.** Each tune is written to the log the moment it is ticked or
   marked played, not at the end, so stopping early loses nothing. Anything only partly
   played is marked so. The end screen is a summary, and corrections there update the
   log straight away.
6. **Counting is per tune.** Playing just the march of an MSR counts for that march,
   and nothing else in the MSR.

## 4. Version 1 scope

**In:**
- **Tunes:** name, type, length in minutes and seconds (a 3/4 march might be 1:10),
  optional notes. The app adds these up, so it knows a set of three takes 3:30.
  - The length is filled in from a default for the tune's type, and the piper can
    change it for any tune.
  - A piobaireachd is added as short (7:00), medium (12:00) or long (20:00). Those are the
    defaults; the piper can change all three in Settings.
  - Default lengths for the other types. The parts are Connor's. The lengths are
    **estimates** worked out as beats ÷ tempo, not measured from recordings. They
    assume 8 bars repeated per part, except strathspeys and reels (8 bars, played once;
    Connor confirmed this for both).

    | Type | Parts | Tempo used | Default |
    |---|---|---|---|
    | 2/4 march | 4 | 66-72 bpm (found) | 1:50 |
    | 3/4 march | 2 | Connor's figure | 1:10 |
    | 4/4 march | 2 | about 82 bpm, as the 3/4 march; parts Connor's | 1:35 |
    | 6/8 march | 4 | 80-84 bpm (found) | 1:35 |
    | 9/8 march | 2 | as 3/4 march (assumed) | 1:10 |
    | 12/8 march | 2 | about 82 bpm, as the 3/4 march; parts Connor's | 1:35 |
    | Strathspey | 4 | 114-120 bpm (found) | 1:05 |
    | Reel | 4 | 76-86 bpm (found) | 0:50 |
    | Hornpipe | 4 | about 80 bpm (weak source) | 1:35 |
    | 6/8 jig | 4 | about 120 bpm (assumed) | 1:05 |
    | 9/8 jig | 4 | Connor's: "1:05 is fine for all three" | 1:05 |
    | 12/8 jig | 4 | Connor's, as the 9/8 jig | 1:05 |
    | Slow air | 2 | none found | 1:45 (a guess) |
- **Session plans:** the piper's own ordered blocks. The usual session length is one
  value in Settings; session plans don't carry a length.
- **Formats:** ship the standard ones built in; the user can add their own.
- **Fixed sets:** named, ordered lists of tunes.
- **The repertoire:** which tunes and sets are in rotation. A tune can be paused, for
  example one not being worked on this season.
- **An optional date** for the fortnight-before coverage rule.
- **Sessions:** a recommendation for a chosen length, editing, and logging (as in §3).
- **Progress:** per tune, plays and when it was last played. Which tunes are behind.
  Which pairings have been covered.
- **One user,** with no sign-in while it runs locally (sign-in arrives in release 3).
- **Solo material only.** Band practice comes later as a space of its own (§9).

**Out of version 1:** bands, sharing, payments, phone apps, reminders, AI-assisted
editing, audio, sheet music and metronomes. (Focus tunes and warm-up blocks came in with
the Advanced setting: §9.)

## 5. Recommendation rules (the engine)

A **practice item** is:
- a combination for a format (one tune per slot)
- a fixed set
- a single tune
- a group the user made (e.g. three 3/4 marches)

The engine fills the chosen length by picking items, keeping these even in this order:

1. **Tune balance.** Prefer the tunes most behind: fewest plays in the last 4 weeks.
   A focus tune's plays count half (with Advanced on, §9), so it comes up about twice as
   often. Tunes with the same number of plays, so weighed, are **equally behind**; among them, pairing
   variety (rule 2) decides first (in a set of tunes of one type with Tune keys on, a
   different key comes before it: §9), then the longest since last played (looking back over
   the whole log). Break any remaining tie by a stable order, never at random, so the
   same inputs always give the same recommendation and it can be tested.
   - Balance is **within a type only**, by number of plays: marches against the other
     marches, piobaireachd against the other piobaireachd. Types are never balanced
     against each other, by plays or by minutes.
   - In real life a gap can open up (edited or off-plan sessions). The tune furthest
     behind is simply picked up first, so a gap never keeps growing.
   - Only the last 4 weeks count, so a new or un-paused tune isn't treated as hugely
     behind, and a long break resets things. Nothing is stored beyond the log.
   - **A fixed set has its own count,** compared only with other fixed sets; it is a
     play of the set only when played in full. **Playing it also counts as a play of
     each tune played in it**, so those tunes' counts and last-played dates include it,
     a partly played set included. Its tunes never count as paired with each other.
   - **A tune in a fixed set stays in the normal rotation:** it can be picked on its own
     for a format or the piper's own group (an MSR, say), and pausing the set doesn't
     pause its tunes.
   - **A tune can repeat in one session.** Tunes already picked for tonight count as
     played while the rest of the session is filled, so the engine uses every other
     tune of the type first and only repeats one when the type runs out. The piper can
     also add a repeat by hand.
2. **Pairing variety.** For a format or one of the piper's own groups, fill one slot
   after another. Among the tunes that are equally behind (the same number of plays),
   prefer the one paired least often with the tunes already chosen in this item. This
   is a tie-breaker only. The aim is not to cover every triple
   or every pairing, just to stop the same tunes always being played together: March 1
   goes with Strathspey 3 and Reel 5 one night, and Strathspey 4 and Reel 6 another.
3. **The session plan sets the mix.** The engine does not balance types against each
   other. It takes the blocks of tonight's session plan, in order, and picks the tunes
   for each block by rules 1 and 2.
4. **Fit the time, in whole items.** Use the tunes' lengths to total the session.
   - **Shorter than the plan needs:** suggest whole items to drop ("drop the second MSR
     and the second piobaireachd, OK?"). Two MSRs can become one.
   - **Longer:** suggest whole items to add ("add another MSR and a set of 6/8s?").
   - **Never shorten an item.** A set of three 3/4 marches stays three, and an MSR
     stays a march, strathspey and reel. A plan block of several tunes of one type is one
     item (section 9), so it is dropped or kept whole.
   - **The order.** MSRs, piobaireachd and fixed sets are protected: a session keeps at
     least one of each of those kinds the plan has. Pipers use 6/8s and 3/4s as warm-ups,
     so a good short session is those plus one MSR and one piobaireachd.
     1. First, where the plan has two or more of a protected kind, drop the extras (two
        MSRs become one).
     2. Then drop the other items (3/4s, 6/8s, hornpipe and jig, and so on).
     3. Last of all, the final MSR, piobaireachd or fixed set.

     Within a step, the item whose tunes least need a play goes first, ties going to the
     later item in the plan. An item's need is how many plays (last 4 weeks) its tunes
     are short of the most-played tune of their type in rotation, added up (a fixed set:
     its own plays, against the most-played set). Stop as soon as the session fits.
     Adding mirrors it, in rounds: each round adds at most one more of each block, the
     other items first, then the protected kinds, the item that most needs a play first
     (ties to the earlier block); rounds go on until nothing more fits.
   - The piper confirms or changes the suggestion; nothing is applied unasked.
5. **A block with nothing to play** (its type has no tunes in rotation) is left out of
   that night's session, and the output names it. It is never silently dropped.

**Real life:**
- **Recommendations come from the log, never from earlier recommendations.** What was
  played is all that counts. Edits and skipped items don't matter.
- **Missed days don't cause cramming.** The session length is the cap, always.
- **With a date set:** in the last 14 days before it, any tune not yet played in that
  window is moved to the front of its type, so everything has been played at least once
  by the day.
  - If a tune's type isn't in tonight's session plan, the plan is left alone. The app
    says which tunes still need a play before the date, and offers to add an item for
    them. The piper decides.
  - If it can't all fit in the time left, say which tunes won't make it, in plain
    words.
- **Editing is the user's choice.** The engine also offers "suggest a replacement" for
  a removed item, and "fill in" for an added MSR.
- **No catch-up after a gap.** After several days without practice, the next plan in the
  rotation is used as normal: the balance rule already picks what is most behind.
- **A second session on the same night uses the next plan in the rotation,** and the
  next day uses the one after that.

**Streaks.** The engine works out how many nights in a row the piper has practised, from
the log alone (nothing stored; the date is passed in).
- A date counts if at least one tune was logged as played on it.
- The current streak is the run of consecutive dates ending today, or ending yesterday
  if nothing is logged yet today.
- The longest run is the longest such run anywhere in the log.
- Any missed date breaks the streak, including a planned rest day.

**"Behind"** (the gold tag in the design): a tune is tagged behind when it has at least
two plays fewer in the last 4 weeks than the most-played tune of its type in rotation
(Connor, 5 Dec 2026: following the recommendations keeps a type within one play, so a bar
of one tagged about half of every type). A fixed set is tagged against the other sets in
the same way. The drop and add order still count every play short.

**Engine properties to test** (jqwik property tests, on top of example tests):
- If every recommendation is followed, no tune in rotation is more than one play behind
  another of the same type while no play has yet dropped out of the 4-week window, and
  never more than three after that. Lengths don't come into it. A type is checked on the
  nights that play it. This covers the plays the engine chooses: a fixed set always plays
  the same tunes, so it can put them ahead. With focus tunes the plays are weighed, and the
  bound is in half-plays (one more allowed); it's claimed for a type with a focus tune only
  while each night plays at most one tune of it, for the reason under "Focus tunes" (§9).
- A play older than 4 weeks never changes which tune is furthest behind, except as the
  "longest since last played" tie-break.
- After off-plan sessions, the tune furthest behind in a type is in the next
  recommendation that uses that type.
- A recommendation never goes over the chosen length.
- The same inputs always produce the same recommendation.
- A combination respects its format: one tune per slot, of the right type, in order.
- Pairing variety never overrides tune balance: it only chooses among tunes that are
  equally behind.
- Following the recommendations, two tunes are not played together again while an
  equally-behind tune with fewer past pairings was available. On a 6×6×6 pool, the first
  six MSRs share no pair of tunes.
- With a date set, if the offered additions are accepted and the time allows it, every
  tune is played in the final 14 days.
- With the same log, the next session plan is always the one after the plan last logged.
- A tune appears twice in one recommendation only when every other tune of its type in
  rotation is already in it.
- Playing a fixed set counts once for each tune played in it, and as a play of the set
  only when every tune in it was played.
- A partial run counts only the tunes actually played.
- When dropping items to fit, a protected kind (MSR, piobaireachd, fixed set) the plan
  has is never dropped entirely while anything else could go instead, and its extras go
  before anything else.
- The current streak is never longer than the longest run; a date with nothing played
  ends every run that would cross it; logging another tune on a date already played
  changes neither.

## 6. Data model (first cut)

- `Tune`: id, name, type, length in seconds, parts (none for a piobaireachd), notes, in
  rotation (true / paused).
- `Format`: id, name, ordered slot types (built-in or the user's own).
- `FixedSet`: id, name, ordered tune ids, in rotation (true / paused).
- `TuneType`: name, default parts, default length in seconds. Piobaireachd has three
  defaults: short, medium and long.
- `Settings`: default session length, the usual length for each type and for a short,
  medium and long piobaireachd (what a new tune starts with), and one optional date to be ready for, with a name ("Winter
  competition"). The balance window is a fixed 4 weeks, not a setting.
- `SessionPlan`: id, name, position in the rotation, ordered blocks. A block is an item
  kind (an MSR, a set of three 3/4 marches, a fixed set, a piobaireachd) and how many
  of them (a block of tunes of one type is always one item of that many tunes; section 9).
  The count can go down to fit a session; the item itself is never cut. A
  fixed set block is either "any fixed set" or one named fixed set.
- `Session`: id, date, chosen length, session plan used, notes.
- `PlayedItem`: session, kind (combination / fixed set / single tune / own group), the
  tunes in order, each marked played or not (for partial runs; a fixed set too).
- **Later, kept in mind now:** from release 3 every record belongs to an account (an owner),
  and one day a tune, set, plan and log entry will belong to either the solo space or the
  band space. See §9.
- **Not stored, at first:** the recommendation itself. It's worked out on request from
  the repertoire and the log. Store it only if "what was suggested vs what was played"
  becomes a feature.

## 7. Code shape

```
engine/   plain Java library: the recommender. No Spring, no database, no clock.
          The date is always passed in. All the property tests live here.
api/      Spring Boot: REST API, persistence (JPA + Flyway), sign-in later.
          It calls engine/.
web/      React + TypeScript + Vite PWA.
```

The API, roughly:
- CRUD for tunes, formats, fixed sets, session plans and settings
- `POST /sessions/recommend {date, minutes?, sessionPlanId?}` → a recommendation.
  Minutes default to the usual length, and the plan to the next one in the rotation.
- `POST /sessions` → log what was played
- `POST /sessions/recommend/replace` → a replacement for one item
- `POST /sessions/recommend/fill` → tunes for an added format
- `GET /progress`

Document it with OpenAPI.

## 8. Releases

0. **The engine and a CLI.** The recommender with its tests, plus a small command line:
   "give me a 45-minute session" from a repertoire and log in JSON files, then log it.
   Prove the rules work before any UI exists. A good first public commit.
1. **Local app.** Spring Boot API, PostgreSQL and the React app, all in Docker Compose.
   The friend uses it, even if only on Connor's machine or a test server.
2. **Phone-friendly.** The PWA installs on a phone and works offline for the session
   and logging, syncing later.
3. **Hosted.** AWS (Terraform, deployed by GitHub Actions), Google and Apple sign-in, a
   privacy notice (UK GDPR: names, emails and practice logs are personal data), backups.
   One small server running the Compose stack (§9, "Hosting shape").
4. **Reminders:** a push notification on practice days.
5. **Later:** Stripe subscriptions, then the iPhone App Store and Google Play (DESIGN.md,
   "App stores, for a later release": researched 5 Dec 2026, not signed off, nothing to
   build yet). Apple and Google take a cut of subscriptions sold inside their apps, and
   Stripe alone won't be allowed inside either store app. Things that affect earlier
   work: account deletion also needs a web page that works without the app, and Google
   sign-in won't work in a wrapped web view, so keep sign-in code easy to swap for a
   native version.
6. **The AI assistant: being built now** (Connor, 6 Dec 2026: "build this now, since
   everything else is paused"; builder note 23). DESIGN.md, "AI assistant, for a later
   release", has its shape, rules and signed-off screens. A chat box that manages Birl
   for the piper; its first two jobs are importing a tune list from a Word file, PDF or
   spreadsheet, and building or changing plans on request ("a 45-minute plan with an MSR
   focus"). It replaces the earlier "edit a session by asking" idea.
   - **The rule:** the assistant never decides what is due; the engine still does.
   - **How:** Claude's Messages API with tools, through Anthropic's Java SDK, the loop
     run by Birl's API. Its tools are Birl's own operations, run as the signed-in piper:
     look-ups, and proposals. A proposal changes nothing; the piper sees it and confirms,
     and then Birl's own code makes the change, with the same checks as the screens.
     Nothing deletes; nothing touches the account, payment or the tune-name catalogue.
   - **Limits:** a monthly allowance per piper, a size and type limit on uploads (not
     kept once read), and a cap on how long one request runs. With no API key set the
     assistant is off and the rest of the app works.
   - **Order:** (1) the tools and the loop; (2) import with a preview, matched against
     the catalogue, never guessing a type; (3) the model test; (4) plans on request;
     (5) the chat box.
   - **The model test:** Claude Sonnet 5.5 against Claude Haiku 5.5 (not Opus) on a set of
     tune lists (.docx, .pdf, .xlsx, tidy and messy) and a dozen plan requests, with the
     right answers written down: right names and types, wrong ones not flagged, plans
     matching the request, tokens and cost per task, time. The cheaper model unless it
     gets noticeably more wrong. A run costs real money: Connor's go-ahead first.
     How to run it, and what it costs: docs/MODEL-TEST.md.
   - **Connor's to do:** an Anthropic API account, a key and a spending limit (the key in
     the git-ignored `.env`, never the repo or the browser); real tune lists for the
     test, kept in the private folder, never committed. Before other pipers use it, the
     privacy notice says tune lists and chat messages are sent to Anthropic.
7. **Ideas Connor likes for later** (no order yet):
   - **Learn from the names pipers type** (Connor, 5 Dec 2026): record each tune name and
     type a piper adds that isn't in the catalogue, so the most common can be checked and
     added. Once there are accounts (release 3) this is other people's data: keep only the
     name, the type and a count, never who typed it, group spellings of the same tune
     before anyone reviews them, and say so in the privacy notice.
     Started on 5 Dec 2026: each name and type added (or a tune renamed or retyped) that
     the catalogue doesn't have is counted, however it's cased or spaced, and
     `GET /tune-names/unlisted` lists them most added first. "Tune names to review", at
     the foot of Settings (an admin's alone from release 3), adds one to the catalogue,
     spelt and typed right, or dismisses it, and downloads the names added there for the
     private catalogue file. Spellings of one tune are grouped into one row, counted
     together ("The 79th's Farewell" and "79th Farewell, The": no possessive 's,
     punctuation or "The" at either end, and no spaces), and adding or dismissing the row
     covers them all.
   - **Focus tunes:** flag tunes being polished so they come up more often than the
     rest of their type, e.g. double the share. Built (5 Dec 2026): see §9, "Advanced".
   - **Warm-up and technique:** a timed block in a session plan ("Warm-up, 5 minutes")
     that counts towards the session's time but isn't tracked or balanced. Built (5 Dec
     2026): see §9, "Timed blocks".

## 9. Decided (3-5 Dec 2026)

- **The admin** (8 Dec 2026). The review of tune names pipers added, and the tune lists they
  shared, are the admin's alone: the accounts named in `BIRL_ADMIN_ACCOUNTS` on the server (their
  numbers). Unset, nobody is an admin; with sign-in off, everyone is. Anyone else gets a 403.
- **The assistant uses Claude Haiku 5.5** (`claude-haiku-5-5`; Connor, 6 Dec 2026, after the
  model test: Sonnet 5.5 passed 24 of 27 and Haiku 21 of 27, at about a sixteenth of the cost).
  The model test can still run either (`BIRL_ASSISTANT_MODEL`), to compare again later. The
  monthly allowance is 100 messages a piper (Connor, 11 Dec 2026: "make this 100"; it was a
  placeholder of 40).

- **Deploys at 6am, later** (Connor, 6 Dec 2026). Once pipers are using Birl, new versions go
  live only at 06:00 UK time. Until then, while it's Connor alone and fixes are landing, the
  5-minute timer stays. When Connor says pipers are using it:
  - change `birl-deploy.timer` to `OnCalendar=*-*-* 06:00:00 Europe/London`;
  - keep `./deploy.sh` on the server for an urgent fix by hand;
  - move the nightly backup so it finishes before 06:00, so there's always a fresh dump from just
    before a deploy.

  The last two are the planning session's suggestions.

- **Session plans rotate in order.** Tonight's is the one after the plan last logged.
- **A fixed set's own count is separate,** compared only with other fixed sets. Playing
  a set also counts as a play of each tune played in it (changed 4 Dec 2026: see below).
- **The date rule suggests, never forces.** If a tune still needs a play before the
  date and its type isn't in tonight's plan, the app offers to add an item for it.
- **A tune can repeat in one session,** but the engine only repeats one once every
  other tune of its type is already in tonight's session. The piper can pick a repeat by hand
  ("One tune of my choosing" offers tunes already tonight; Connor, 5 Dec 2026).
- **The balance window is the last 4 weeks.** Only plays in that window count towards
  which tune is behind.
- **Advanced, a setting (Connor, 5 Dec 2026),** off by default, brings in what most pipers
  won't need: focus tunes now, then warm-up and technique blocks and tune keys.
- **Focus tunes, with Advanced on** (Connor, 5 Dec 2026). A tune marked as a focus tune
  comes up about twice as often as the rest of its type: for the tune balance its plays
  count half. "Behind" measures each tune against its own share, so the rest aren't
  tagged just because a focus tune has had more. With Advanced off, every tune of a type
  gets an even share again, and the mark is kept for when it's back on. The share is
  exact where a night plays one tune of the type. Where a night plays several, a focus
  tune can't come a second time until every other tune of its type has had a turn
  (never the same tune twice in an item while another is free; use every tune of a type
  before repeating one tonight), so its share is as near twice as those nights allow.
- **Timed blocks, with Advanced on** (Connor, 5 Dec 2026). A plan can have a timed block,
  such as a warm-up or technique: the piper names it ("Warm-up" and "Technique" are
  offered) and gives its minutes (1 to 60). It counts towards the session's time but isn't
  logged or balanced. While playing it counts down from Start, can be paused, and at nought
  is marked done and moves on; "Done" moves on early and "Skip" leaves it not done. On a
  short night it may be dropped: after the other items, before the last MSR, piobaireachd
  or fixed set. A longer night never adds another.
- **Tune keys, a setting under Advanced** (Connor, 5 Dec 2026). A tune can have a key:
  A, D, B minor or G, or none. Those four cover nearly all light music (Tim Cummings'
  survey of over 1,000 tunes for Piping Today: A in its forms about 63%, D 28%, B minor
  5-6%, G 1%); a tune in another key, or one that changes key, is left without one. Keys
  count only in a set of tunes of one type, such as two 6/8 marches, never in a format's
  combination such as an MSR or a hornpipe and jig. In such a set, among tunes equally
  behind, one in a key the set hasn't got yet comes first, ahead of pairing variety
  (Connor, 5 Dec 2026: most pipers won't enter keys, so where they have, keys win). So two
  6/8s come in A and D where the balance allows; the balance still comes first, and a tune
  with no key never clashes. No list of tunes and keys exists to load (The Session matched about
  5% of the catalogue, with errors), so Birl learns them: each tune saved in a key is a
  vote for that name and type, and a catalogue name whose votes agree (two in three) is
  suggested in that key. Changing a tune's key, renaming it or deleting it takes its old
  vote back, so a correction leaves one vote. Only counts are kept, never who.
- **Tune lengths default by type,** and the piper can change any tune's length.
- **Parts per type:** 4 for a 2/4 march, 6/8 march, strathspey, reel, hornpipe and each jig
  (6/8, 9/8 and 12/8: Connor, 8 Dec 2026, "often 4 parts");
  2 for a 3/4 march, 4/4 march, 9/8 march, 12/8 march and slow air.
- **4/4 and 12/8 marches are types** (Connor, 5 Dec 2026), 2 parts at 1:35. Nothing else
  from the tune shops' lists gets a type of its own: 9/8 hornpipes are hornpipes, and
  hymns, songs, waltzes and smallpipe tunes stay out.
- **Jigs are split by time signature** (Connor, 8 Dec 2026, replacing "9/8 and 12/8 jigs
  are jigs" above: "I think we should have a different category for jigs for 6/8 9/8 and
  12/8, you generally wouldn't mix these"). So 6/8 jig, 9/8 jig and 12/8 jig are types,
  as the marches are, and a block of one never draws on another. His answers:
  - every tune or catalogue name typed "jig" before became a 6/8 jig; a piper retypes the
    9/8s and 12/8s (the assistant can), and the catalogue is corrected as it goes;
  - the built-in Hornpipe & Jig is a hornpipe and a 6/8 jig ("6/8 jig only"), so a piper
    with only 9/8 or 12/8 jigs can't fill it, and builds their own format;
  - the names are "6/8 jig", "9/8 jig" and "12/8 jig" ("keep it 9/8 jig for now"), each
    4 parts at 1:05;
  - in an imported list, a jig with no time signature is a 6/8 jig, but if the catalogue
    has the tune as a 9/8 or 12/8 jig the piper is asked which (the path for a list and
    the catalogue disagreeing).
- **Retreat march is not a type.** Retreats go under their time signature.
- **The default lengths in §4 are good enough to start with.** Adjust them once the
  app is in use.
- **A piobaireachd is short (7 minutes), medium (12) or long (20).**
- **Strathspey parts are played once** (Connor, 4 Dec 2026), so the 1:05 default for a
  4-part strathspey stands. (Was open question 3.)

- **Session length** is a default the piper sets once, and can change for any one
  session. Every tune needs a rough length.
- **The piper decides the mix of types,** through session plans: ordered blocks (a few
  3/4 marches, a few 6/8s, MSRs, a piobaireachd). They can keep several, which rotate.
  The app only picks which tunes fill each block.
- **A block is a number of tunes** ("three 3/4 marches"), never a number of minutes.
  The app works out how long it takes from the tunes' lengths.
- **"3/4 marches" means the time signature,** not three or four marches.
- **Changing a session's length adds or drops whole items,** as a suggestion the piper
  confirms. Two MSRs can become one, but a set is never shortened.
- **The recommendation can be edited:**
  - remove items
  - add formats (an MSR), own groups (a set of 3/4 marches), fixed sets or single tunes
  - swap tunes
- **A partial run counts per tune:** just the march of an MSR counts for that march.
- **No special taper.** If a date is set, the last two weeks are normal sessions, but
  everything gets played at least once in them.
- **It's a general practise-everything-evenly app,** not a competition planner.
- **Balance is by plays, within a type.** No tune should drift well behind the others of
  its type; the one furthest behind gets picked up first. Types are not balanced against
  each other.
- **Pairing variety is a tie-breaker,** not a coverage target. Don't always play the
  same tunes together; no attempt to cover every pairing or triple.
- **The march in an MSR is a 2/4 march,** never another time signature (4 Dec 2026).
- **Marches are balanced per time signature:** 2/4s against 2/4s, 6/8s against 6/8s,
  never all marches in one pool (4 Dec 2026).

**Added 4 Dec 2026.** Items marked PROVISIONAL are the planning agent's calls, not yet
confirmed by Connor; the code keeps them easy to change.
- **Tie-break order:** fewest plays in the last 4 weeks, then least paired with the tunes
  already in this item, then longest since last played, then a stable order. "Equally
  behind" means the same number of plays.
- **Order for dropping and adding:** replaced later the same day by the protected-kinds
  order below.
- **Filling spare time (PROVISIONAL):** don't fill automatically; the session plan is
  what the piper designed. Suggest additions only when tonight's length is longer than
  the usual length. Suggest drops whenever the plan comes to more than tonight's length.
  Both are suggestions the piper confirms, never applied unasked.
- **The usual session length is one value in Settings.** Session plans don't carry a
  length in version 1.
- **Fixed set blocks (PROVISIONAL):** a block is either "any fixed set", which picks the
  most-behind fixed set in rotation, or one named fixed set.
- **Pairing variety applies to the piper's own groups** (a set of 3/4 marches) as well as
  formats, as the same tie-breaker. Tunes played in a fixed set never count as a pairing.
- **Partial run:** the tunes actually played count as paired with each other. Unplayed
  tunes get no play and no pairing.
- **A partly played fixed set is not a play of the set.** It stays behind and comes round
  again, but the tunes played in it each get a play.
- **The date rule covers fixed sets in rotation as well as tunes.** Everything is played
  at least once in the 14 days.
- **Rotation:** with an empty log, start at position 1. If the piper picks a different
  plan, the rotation carries on from the plan actually logged. A session stopped before
  anything was played doesn't move it on (only what was played counts); one whose plan had
  nothing to play does, or that plan would come round every night.
- **Paused tunes need no special handling.** Old plays count only if they fall in the
  last 4 weeks, like any other play. A fixed set has its own in-rotation flag and is
  separate from the solo repertoire: pausing a tune doesn't affect any fixed set. Pause
  the set itself to stop it being recommended.
- **An item longer than the whole session is never dropped silently.** The output names
  it in plain words.
- **Property 1 allows a gap of three once plays drop out of the window** (Connor, 5 Dec
  2026; it was two). With a 4-week window, old nights drop out unevenly, and one night can
  only close a gap by so much, so a gap opens briefly. jqwik found gaps of three, and a
  survey of 20,000 runs of 70 nights found three in about one run in 1,700 and never more,
  whatever the plan (repeats in a night or not, a type played every night or not). The
  furthest-behind tune is still picked first, so it closes again. Within the first 4 weeks
  the gap never exceeds one.
- **Property 1 checks a type only on the nights that play it** (Connor, 5 Dec 2026). On a
  night without that type, old plays still drop out of the window, unevenly when a tune was
  played twice in one session, and nothing can make up for it until the type is next played.
  jqwik found a gap of three this way: four hornpipes, a plan asking for five, and the night
  the double play dropped out had no hornpipes.

**Added later on 4 Dec 2026, from the planning session with Connor** (these replace
anything above that disagrees):
- **Streaks** (new feature): nights in a row with at least one tune played, current and
  longest, worked out from the log; any missed date breaks the streak, including a
  planned rest day. The command line prints both. See §5.
- **Fixed sets:** a tune in a set can also be picked on its own, and pausing the set
  doesn't pause its tunes. Playing a set counts as a play for each tune played in it;
  the set's own count is separate, compared only with other sets.
- **A block with nothing to play** is left out of that night's session and named.
- **Drop and add order:** protected kinds (MSRs, piobaireachd, fixed sets), extras first,
  then the other items, then the last protected ones; within a step the item whose tunes
  least need a play, ties to the later item; adding mirrors it. See §5 rule 4. Settled
  with Connor in the build session: the measure of need and of "Behind", and that adding
  goes in rounds (read literally, it filled a long night with sets of 3/4s first).
- **Property 1 covers the plays the engine chooses** (Connor, build session). Now that a
  fixed set's plays count for its tunes, a set played often puts its tunes ahead; the
  engine catches the others up wherever the plan gives it a slot.
- **The name:** Birl. The repository and folder stay `pipe-practice`. The
  domain is `usebirl.co.uk`, registered by Connor at GoDaddy (he told the planning session on 6 Dec
  2026; earlier notes said `birlpractice.com`). The DNS is at GoDaddy. Connor is content with the
  name as it stands (5 Dec 2026).
- **Design:** [`DESIGN.md`](DESIGN.md), signed off by Connor, for release 1. The app
  follows the phone's light or dark setting, with no switch of its own; its colours are
  tokens for both modes. The app icon is decided; the final SVG and PWA sizes are still
  to draw.
- **Log as you go:** each tune is written to the log the moment it is ticked or marked
  played. The end screen is a summary; corrections there update the log at once.
- **No catch-up after a gap;** the next plan in the rotation is used as normal.
- **A second session on the same night uses the next plan in the rotation.**
- **One date to be ready for at a time,** with a name.
- **Pipers can customise tune lengths:** any tune's by hand, and the usual length for
  each type in Settings. Changing a type's usual length doesn't alter existing tunes.

Decided by Connor on 5 Dec 2026, going through the builder's questions:

- **Piobaireachd lengths:** 7, 12 and 20 minutes stay the defaults, and Settings lets the
  piper change short, medium and long, like the other types' usual lengths.
- **The date's name is required:** both or neither, so the piper sees what they are working
  towards ("the Cowal Gathering", "the Northern Meeting").
- **A tune remembers its parts,** so Edit tune shows them again. A new tune starts with its
  type's usual parts (nearly every 6/8 march has four).
- **"Behind" is tagged from two plays short.** See §5.
- **Starter plans** on the first run: "3/4s, 6/8s, MSRs and a Piobaireachd"
  (three 3/4 marches, three 6/8 marches, two MSRs, a piobaireachd), "MSRs and a
  Piobaireachd" (three 3/4 marches, an MSR, a piobaireachd) and "Light Music" (three 6/8
  marches, a hornpipe & jig, two MSRs). Their names take capitals (see "Capitals" below).
- **Confirmed by Connor:** pairings count over the same 4 weeks as plays; "won't make it"
  before a date assumes one session a day; a date's extra items are offered as one group
  per type; a replacement is the same kind of item and avoids the removed tunes; no tune
  comes twice in one item while another of its type is free.
- **The tune-name catalogue ships empty** in the repository; the name field still works as
  plain typing. The names stay private (Connor, 5 Dec 2026): they're kept outside the
  repository and loaded when the API starts (`BIRL_TUNE_NAMES_FILE`, README "Run it"). See §10.
- **Deleting a tune** removes it from the repertoire and from any fixed set it is in, but
  the log keeps its entries, so the nights it was played on still count towards the
  streak. Pausing is offered first (DESIGN.md, "Deleting a tune or set").
- **Sign-in, from release 3, is required:** Google and Apple only, no passwords. A piper's
  data lives in their account. Releases 0 to 2 stay single-user with no accounts. On first
  sign-in, practice already on a device moves into the account with nothing lost. Keep it
  in mind now: every record should be easy to give an owner, so adding accounts later is
  not a rewrite. DESIGN.md has the screens.
  Done first (6 Dec 2026, V16): every piper's tunes, sets, formats, plans, log, settings and
  usual lengths belong to an account, and the API sees only the current account's (Hibernate's
  `@TenantId`, `AccountScope`); a lookup by id uses a query, so another piper's isn't found.
  What was there is account 1's. Until sign-in, every request is account 1's. The tune-name
  catalogue, its key votes and the names to review stay shared: they hold no one's data.
  Then sign-in with Google (6 Dec 2026, V17): with `GOOGLE_CLIENT_ID` set, every request but
  /health and /account needs a signed-in piper; the account is found from the sign-in (the
  service and its id for the piper); sessions live in the database for 90 days; changes need
  the CSRF token. The first piper to sign in on a server takes over account 1. An email already
  signed up with the other service is refused and told which to use (linking is undecided).
  Without the client set, no sign-in: everything is account 1's. The app's sign-in screen and
  Sign out followed (sign-out sends what the phone still holds first, or warns), and the
  phone's copy belongs to one account (its number), so it is never sent into another's. Then
  "Download my data" (a JSON file of everything kept) and "Delete my account" (everything of it,
  for good; its sign-ins elsewhere end). Apple comes next.
- **Solo and band practice are separate** (Connor, 5 Dec 2026). A piper doesn't mix their
  own material and their band's in one session: their own in a block, then the band's.
  Version 1 covers solo material only, and there is no band space at all until it is built
  later, as its own space rather than more tunes in the same pool. Band sets are never
  mixed into the rotation, the plans or the balance counts, and the engine must never
  balance or pair across the two. Still one person only: no bands as users, no sharing.
- **One exception: the model test without Docker** (Connor, 8 Dec 2026). Where Docker runs, the
  model test uses the shared PostgreSQL 18 container like every other database test. Where it
  doesn't (the Surface), it uses an embedded PostgreSQL 17, because 18's Windows binaries crash
  creating a database there. The test checks the assistant, not the database.
- **PostgreSQL 18 for release 1** (Connor, 5 Dec 2026). Moving to a new major version is a
  PR of its own: the test database and Compose together, with a note on carrying existing
  data across (pg_upgrade, or a dump and restore). Dependabot holds back the majors.

- **A rest between items** (Connor, 5 Dec 2026, with the details he confirmed). A session has a
  rest between every two items, around a timed block too, and none before the first or after
  the last: always one fewer rest than items, whatever is dropped, swapped or added. One length
  for all, in plain Settings: 0 to 10 minutes in half minutes, 2 minutes unless changed, 0 for
  none. Rests count towards the session's time, so the engine's fit includes them (30 minutes
  with four items and 2-minute rests is 24 minutes of playing). A rest is never logged, never a
  play, and has no effect on the balance or the streak. On the playing screen it counts down
  like a timed block, with "Skip rest"; on Tonight it is a thin "Rest 2:00" line between items,
  and the total includes it; "time played" at the end leaves rests out. The CLI reads a `rest`
  ("m:ss") from its file's settings, 2:00 unless given.
- **Several tunes of one type are one item** (Connor, 5 Dec 2026). A plan block of three
  6/8 marches is one block on Tonight, headed "6/8 marches", with the tunes as rows inside it.
  It is one item everywhere: played one after another, dropped or kept whole on a short night,
  and a rest comes after it, never between its tunes. A TYPE block is stored as one item of
  `size` tunes with a count of 1: the API takes "2 sets of 3" as one block of 6 (at most 20),
  except piobaireachd, each an item of its own (a short night drops the second and keeps the
  first, section 5 rule 4), stored as size 1 with the count saying how many;
  migration V15 changed blocks saved before as several sets, and the CLI reads its files the
  same way, so a plan gives the same night in both.

**Follow-ups noted on 5 Dec 2026, both done in release 2:**
- **An idempotency key on starting a session** (#42). The app sends a key with
  `POST /sessions` (one per night's session, kept on the phone with it), and the server
  returns the existing session for a repeated key. A reload, a retry offline, or two tabs
  starting the same night can't log a second one.
- **The date report for the plan as planned.** The engine works out a date's report both
  for the session with the length suggestion taken and for the plan as planned
  (`dateReportAsPlanned`), and the app uses the one for the night the piper chose. A piper
  who declines a longer night is offered the tunes only the declined items held.

**From the builder notes of 5 Dec 2026 (sections 12 to 21):**
- **The web app waits for the API on start** (no more "The app's server answered 502"
  on first start): the API has a health check, and the web container starts once it's
  healthy.
- **Hosting shape for release 3** (Connor, 5 Dec 2026): one Lightsail server in London,
  2 GB (1 GB is too tight for Java, PostgreSQL and the web server), running the Compose
  stack, not Fargate, a load balancer and RDS (about $13 a month against $68, from AWS's
  London prices of 25 Nov 2026). HTTPS on the server (Caddy or similar with Let's
  Encrypt); only ports 80 and 443 open, never the database or API ports. A nightly (every 6
  hours since 11 Dec 2026; deploy/README.md, "The hosting decision")
  database dump copied to S3, with a restore actually tested: not optional. GitHub
  Actions builds and pushes the images and the server pulls them, with AWS access by a
  role (OIDC), no long-lived keys. A billing alert, and alarms from day one emailed to
  Connor (memory, CPU, disk, response time). A load test before going live, its result
  recorded here. Moving off one server is for a reason seen, not a user count: memory
  above about 80% or CPU pinned in the evenings, the 4 GB server; pipers paying, the
  database to RDS; downtime at deploys mattering, Fargate with a load balancer.
  Connor does the AWS account, billing and the Google and Apple sign-in set-up himself.
- **The load test** (builder note 64): `deploy/loadtest/run.sh`, one command on a machine with
  Docker (the main PC), never the server; `deploy/loadtest/README.md` says what it does. It runs
  `compose.prod.yaml` with its memory limits (db 512m, api 768m, web 64m, caddy 128m), the four
  containers sharing two CPUs, behind Caddy over HTTPS. Each virtual piper is their own seeded
  account (30 to 60 made-up tunes, 3 sets, 3 plans, a year of sessions) signed in through a
  test-only way in that isn't in the production image, and plays nights as the app does: Tonight,
  a tick per tune, save, Progress, Repertoire; no assistant. Time is compressed (a tick every 10 to
  30 seconds rather than 1 to 2 minutes), so read Req/s as the load and Pipers as an upper bound on
  real pipers at once. Stops at the first step with p95 over 1 second or any error.
  **Result: not run yet.** For the planning session to run and fill in:

  Run: (date), commit (…), machine (…), Docker CPUs (…), 5 minutes a step.

  | Pipers | Req/s | Req/min per piper | p50 ms | p95 ms | p99 ms | Recommend p95 ms | Errors | 429s | 5xx | API memory peak MiB (of 768) | API CPU avg / peak % | DB memory peak MiB (of 512) | DB connections busy / open, peak | API pool busy / waiting, peak |
  | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
  | 10 | | | | | | | | | | | | | | |
  | 25 | | | | | | | | | | | | | | |
  | 50 | | | | | | | | | | | | | | |
  | 100 | | | | | | | | | | | | | | |
  | 200 | | | | | | | | | | | | | | |

  Stopped at: (the step, and why). Rate limit tripped for normal use: (yes or no). What it means
  for the one 2 GB server: (…).
- **Geist throughout** (Connor, 5 Dec 2026), weights 400 to 700, replacing Fraunces and
  Instrument Sans: tune names 600, screen titles and large figures 700.
- **Loading and waiting** (DESIGN.md, signed off 5 Dec 2026): the "playing through"
  loader, placeholder rows for lists, "Saving..." on buttons, "Still working..." after
  about 5 seconds, and a plain sentence with "Try again" in place of any raw error.
- **A rest between blocks** (Connor, 5 Dec 2026; the planning session's details
  confirmed by him the same day): a rest between every two items of a session,
  including either side of a timed block, none before the first or after the last; one
  fewer rest than items, whatever is dropped, swapped or added. One length for all, in
  plain Settings, 0 to 10 minutes in half minutes, 2 by default; 0 turns rests off.
  Rests count towards the session's time, so the fitter includes them (30 minutes with
  four items is 24 of playing). Never logged, no effect on balance or the streak. While
  playing a rest counts down and moves on; "Skip rest" moves on at once. Tonight shows
  "Rest 2:00" as a thin line between items, and the total includes rests; "time played"
  at the end leaves them out.
- **Tune-name catalogue** (Connor, 5 Dec 2026): a search starting with "the" also
  searches without it, and a name with or without a leading "The" is the same tune, so
  "The Duchess of Edinburgh" matches "Duchess of Edinburgh" and is never put up for
  review. When an imported name differs from the catalogue's only by a leading "The", the
  piper's own spelling is kept, with the catalogue's type (Connor, 10 Dec 2026: "Yes, keep
  theirs"); the catalogue still corrects capitals, a misspelling or a shortened name.
  A type set on the review "instead" of the catalogue's wins (Connor, 11 Dec 2026: "If someone
  changes the type on review screen then that should win"): the name's other types go, and
  loading the file at start doesn't bring them back. "Add as another type" keeps both, as some
  tunes are rightly under two. Nothing is added to the catalogue automatically: only what an admin approves
  on the review panel. Loading the file at start makes the catalogue match it (#61): a
  name taken out of the file leaves the catalogue, while names approved on the review
  panel stay; a missing or empty file changes nothing.
- **Practice calendar on Progress** (Connor, 6 Dec 2026, with the details he confirmed): a
  month at a time, Monday first, under the streak figures (beside them on a wide screen);
  each practised date a filled accent circle, no gold; "14 of 30 days" under the month;
  arrows never past this month or before the first practised date; tapping a practised
  date opens that night's log. A date counts by the streak's own rule (at least one tune
  played), worked out by the engine (`Streaks.practisedDates`) from the log with nothing
  stored, so the calendar and the streak always agree. `GET /progress/calendar` gives a
  month's dates; the app only lays out the grid.
- **Drag to reorder** (Connor, 5 Dec 2026): plans in the rotation, the blocks in a plan
  and the tunes in a fixed set drag by their grip, with a finger or a mouse, without
  scrolling the page; the others move aside. The grip still takes focus and the arrow
  keys move the row, announced, for keyboard and screen-reader users. A failed save
  puts the row back and says so.
- **Several tunes of one type are one block** (Connor, 5 Dec 2026): a plan block of two
  or more tunes of one type is one item everywhere: one block on screen headed with the
  plural ("6/8 marches"), its time the tunes' lengths added together, played as one item,
  dropped or kept whole on a short night, a rest after it, never between its tunes.
  Its rows carry no type label; "Up next" sits on the block once; each tune can still
  be ticked and swapped on its own; a block of one tune keeps the singular heading;
  the end-of-session log shows it as one row. Piobaireachd are the exception: each is an
  item of its own, so a short night drops the second and keeps the first (section 5,
  rule 4).
- **Swap any tune from the Tonight overview** (Connor, 5 Dec 2026), by a swap button on
  its row (DESIGN.md), before or during a session, as Swap works from the playing
  screen: a ticked tune can't be swapped (untick it first), an MSR's slot keeps its
  type, a fixed set's tunes can't be swapped, and the block's time and the total update.
- **The demo is rebuildable** (Connor, 10 Dec 2026: "we should keep it rebuildable as we
  keep updating the app"): the landing page's video is made by `npm run demo` (web/demo),
  not captured by hand. It starts from an empty account on a fresh local stack, on a fixed
  date, with a few made-up nights logged first, and walks the shots at a person's pace: the
  first run in brief, Tonight shortened from 30 to 20 minutes with the suggested drop taken,
  a tune swapped, two items played, the session-done screen, Repertoire and Progress. It
  writes WebM and MP4 (for older iPhones) and a poster. CI runs it on every pull request so
  it can't fall behind the app; new video files are committed only when asked for. The
  assistant's shots (Connor, 11 Dec 2026: "can you also show some of the ai features, like
  uploading a sheet of tunes on sign up"): with `BIRL_DEMO_ASSISTANT=1`, the first run's
  tunes come from a list file read by the real assistant, and a plan is asked for in a
  sentence; its waits are shown sped up. He chose the real assistant over a replay; it needs
  the key, costs a little each run, and isn't word for word the same twice, so CI runs the
  demo without it, and each recording is looked at before it's committed. Connor watched the
  first one with the assistant (72 seconds) and approved it for the landing page: "demo looks
  good" (11 Dec 2026).
- **The demo's tunes are public** (Connor, 10 Dec 2026). He approved a list of 29
  well-known tunes for the demo, not his own repertoire, and asked "Can the list of 29 demo
  tunes go in the public repo?", answered "Yes, that's fine": it is web/demo/demo-tunes.txt.
  They are tune titles, not anyone's practice log; the rule that test and seed data are made
  up still holds for everything else, and the nights the demo logs are made up.
- **Android is a Trusted Web Activity** (Connor, 11 Dec 2026): the Google Play app is the
  website full screen in the phone's Chrome, built with Bubblewrap in android/ (its
  README). Package `uk.co.usebirl.app`. Asked three things, he chose:
  - the route: "Yes, a TWA";
  - Google's Maven allowed for android/ only, limited to Google's and Android's own
    packages (`com.android.*`, `com.google.*`, `androidx.*`), as the Android Gradle plugin
    and the browser helper are only there; everything else still from Maven Central, and
    never jcenter;
  - the licence: keep the generated files and say so. They and the Gradle wrapper are
    Google's and Gradle's, under Apache 2.0 as their headers say; the README names only
    those, and his own code stays all rights reserved.
- **Type words in a message** (Connor, 11 Dec 2026): "jig on its own is a 6/8 jig", in a
  message as in a list, so the assistant doesn't ask which kind; it asks only when the
  catalogue has that tune as a 9/8 or 12/8 jig. "6/8" on its own, with no type word, is a
  6/8 march (he confirmed), and so are "9/8" and "12/8" on their own: marches (Connor, 11 Dec
  2026: "Yes on their own means marches"), in a message as in a list.
- **A plan short of its length is filled with tunes** (Connor, 11 Dec 2026, asked "When a
  plan's tunes fall short of the time asked for, should the assistant pad it with a
  warm-up?": "No, add more tunes"). The assistant adds more blocks of tunes, of what was
  asked for or other types the piper has, and says what it added; a warm-up (a timed block)
  only when the piper asks for one. If it still falls short, it says so.
- **A change from another device isn't silently lost** (builder note 50; Connor, 11 Dec 2026,
  on the wording: "those words are fine"). Tunes, fixed sets, formats, plans and the settings
  each have a version, sent to the app and sent back with a change (If-Match). A change made
  from an older version is refused, nothing saved, and the piper sees "This was changed on
  another device. Reload to see the latest." where that screen shows any other problem: under
  Save on the tune, set and plan editors and on Settings. A plan's place in the rotation isn't
  part of it, so a reorder doesn't refuse a plan opened before it. Tonight's ticks are left as
  they were: ticking on two devices should both count. An assistant's proposal confirmed after
  a record it changes has changed is refused whole, with the same words, and nothing of it is
  done.
- **Rate limits** (builder note 51, A; Connor, 11 Dec 2026: "go with your suggestion"): 120
  requests a minute for each signed-in piper; 60 a minute for each address without sign-in (the
  account check and the sign-in start: a person opening the page uses one or two); over either,
  "Too many requests, try again in a minute." (a 429). The health check is never limited. One
  assistant message at a time for each piper: another sent while one is being answered is
  refused, and takes nothing from the month's allowance. Kept in the API's memory, which is right
  while there's one API container. Only with sign-in on, as on the server.
- **Send Feedback** (asked for by Connor, 12 Dec 2026; builder note 63). A row on the Account
  tab opens one text box (2,000 characters); it goes with the piper's account, so Connor sees
  their name and email and can reply, and the app's version, and nothing from their tunes or log.
  At most 5 a day. Kept in `feedback` (V28): in the data download, gone with the account. Connor
  reads it in the Admin tab, newest first, as plain text, and marks each done (kept, read). Nothing
  goes to the assistant or out of Birl, and no email is sent. Off (a 404, and no row in the app)
  unless BIRL_FEEDBACK is set, as the Admin tab's pipers were. The privacy notice says Birl keeps
  it (Connor approved the lines, 12 Dec 2026: "Yes, use these lines"), so it's switched on on the
  live site once that notice is live, with its What's New entry.
- **Capitals** (Connor, 12 Dec 2026, from using the live app; builder note 62; and on buttons,
  "Yes, buttons too"). A title, heading, setting name, button or chip has a capital on every word
  ("Rest Between Items", "Start Playing"), except the small joining words (a, an, the, and, or, of,
  to, in, on, for, by, at, with) unless first or last. Tune types standing alone take capitals
  ("2/4 March", "Slow Air"), and stay lower case inside a sentence. Sentences, questions, helper
  text and a piper's own words (tunes, sets, plans, dates, labels) are never changed. The rule is
  `titleCase` in web/src/format.ts and in PiperChanges for the assistant's cards; DESIGN.md,
  "Capitals".
- **Several dates to be ready for** (Connor, 11 Dec 2026: pipers "should be able to upload a
  calendar to the agent where it's all of the events they're building towards and it'll make
  sure they play everything in the two weeks leading up to each of these. rather than building
  towards one single event"). A piper has a list of dates; the one in charge on a night is the
  nearest still to come, and the 14-day rule for it is unchanged. Close together, the next
  date's fortnight has already begun, so plays since then count and nothing is asked for
  twice. Not decided, so not built: a date with its own tunes, practices counting, photos of a
  calendar (DESIGN.md, "Several dates to be ready for"; builder note 54).
  The engine came first (`Settings.dates`, `inCharge`, `DateReport.nextDate`). Then the dates
  themselves (V27): a `ready_date` table per account, with each account's one date moved in;
  `/dates` to list, add, change and remove one at a time; at most 50 still to come; the same day
  and the same name bar case and spaces is refused as a second copy. Tonight's report names the
  date in charge and the next one inside its fortnight. `settings.target_date` and `target_name`
  stay, filled with the date in charge (today, UK time), so the release before keeps working: a
  settings save from it adds its date when none is in charge and changes nothing when it's one the
  piper has, but one that would change or remove the date in charge is refused as changed on
  another device (it may have been, and the settings' version no longer moves with the dates), so
  the piper reloads. They go in a later release. The Dates tab lists them, each change saving
  itself, and Tonight says "Then Christmas concert, 3 days later" when another falls in the same
  fortnight.
  Then the assistant: `list_dates`, `propose_dates` (one card with a tick each, from words or a
  calendar; one it isn't sure of goes in unticked; the piper's own left out and counted) and
  `propose_date_change` (change or remove one), each confirmed and undone like every proposal;
  the settings tool no longer sets a date. A calendar guide goes with every file, as the import
  guide does, and .ics files are read as text. "Share this list" keeps a copy only of a file
  the answer proposed tunes and no dates from, and never a .ics: a calendar can hold other
  people's names and places. The privacy notice's "any file you send it, such as a tune list"
  already covers a calendar sent to Anthropic. Eight model-test cases (MODEL-TEST.md).

## 10. Open questions

1. **What did the friend actually say** he wants to see in a session? Ask him before
   release 1.
2. **A catalogue of tune names:** Connor's idea is to work through Pekkar's tune index
   and build a database of our own tune names and types from it, for the name suggestions.
   Started 5 Dec 2026, privately (kept outside this repository): tune shops' public
   lists give about 12,600 names in Birl's types. Pekaar's own index is a search form
   only, which bans pulling the whole database; a copy would have to come from its
   keeper by asking.
