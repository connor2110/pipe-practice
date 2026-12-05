# Design brief

Decided with Connor on 4 Dec 2026. Every section is signed off by him; none is a draft. For release 1 (the web app). Not needed for release 0.

The wireframes are on a design canvas, private to Connor's Claude account:
https://claude.ai/artifact/49Nty2vFcPiM5qa2yFnSzL
If you can't open it, everything needed is described below. The wireframes show
layout and colour, not final spacing; use judgement on the details.

## The idea

A modern, plain app whose one distinctive feature is that **tune names are set in a
serif borrowed from printed music**. Everything around them stays quiet. It must not
look like a generic generated app.

It's used one-handed on a phone propped on a music stand, often in the evening. So:
large type for tune names, tap targets at least 44px, nothing that needs precision.

## Type

- **Tune names, and screen titles:** Fraunces (Google Fonts), weights 400 and 500.
- **Everything else:** Instrument Sans (Google Fonts), weights 400, 500 and 600.
- Tune names are 19-20px in lists and about 34px on the playing screen. Screen titles
  are about 40px.
- Times and counts use tabular figures so they line up.
- Sentence case everywhere. No all-caps labels.

## Colour: "loch blue"

| Role | Value | Used for |
|---|---|---|
| Background | `#F5F8FB` | every screen; no separate card colour |
| Text | `#0E1626` | body text, tune names |
| Secondary text | `#54606F` | times, counts, played tunes, hints |
| Accent | `#123E7C` | buttons, links, block labels, ticks, the active tab |
| Text on accent | `#FFFFFF` | |
| Hairline | `#DDE4EC` | dividers between rows and blocks |
| Border | `#C3CDD8` | outlined buttons and chips |
| Strong border | `#8591A0` | empty tick circles, drag grips |
| Gold | `#F2B84B` | see below |

**Gold has one job: "this needs your attention".** It marks what is current (the item
now playing, the block up next) and what is behind (a tune that has fallen behind its
type). Gold is only ever a filled shape with `#0E1626` text on it. Never gold text: it
is too faint on the pale background.

Keep these as CSS variables (or theme tokens) from the start. A dark version is likely
later, probably navy `#0E1626` background with the same gold.

## Screens

Four tabs along the bottom: **Tonight, Repertoire, Plans, Progress.**

1. **Tonight (overview).** Title "Tonight" with the date above it. Chips for the
   session plan in use, the length, and "Add item". Then the session as a running
   order: each block has a small accent label (3/4 marches, MSR, Piobaireachd) with its
   total time on the right, and one row per tune with its own tick. Played tunes turn
   secondary grey with a filled tick. The first unplayed block carries a gold "Up next"
   tag. At the bottom: "28:50 of 30:00 planned" and a full-width "Start playing" button.
2. **Tonight (while playing).** One item at a time, opened by "Start playing". A
   segmented strip at the top, one segment per item: done in accent, current in gold.
   "Whole session" link back to the overview, and time played and to go. The current
   item fills the middle: its kind and time with a gold "Now playing" tag, then each
   tune very large with its slot (March, Strathspey, Reel) in small text above it.
   "Swap a tune" link. Buttons: "Played" (large, accent), then "Part played" and "Skip"
   (outlined). A short "Up next" list at the bottom.
3. **Repertoire.** Tunes grouped by type. Each row: the tune name, and on the right its
   plays in the last 4 weeks and when it was last played ("4, 2 days ago"). A tune that
   is two or more plays behind gets a gold "Behind" tag. A paused tune is grey and says "Paused". Filter
   chips by type, and an "Add tune" button.
4. **Session plans.** The piper's plans as tabs (Plan A, B, C), with a line saying
   which is next in the rotation. Each plan is an ordered list of blocks: a drag grip,
   the block's name, a line of detail ("Set of 3, about 3:30 each"), and a minus/plus
   stepper for how many. "Add block" below. At the bottom, the usual length against the
   plan's rough total.
5. **Progress.** Plays in the last 4 weeks, grouped by type, one horizontal bar per
   tune with the count beside it. Bars of behind tunes are gold. With a date set, a
   box at the top says how many tunes still need a play before it and offers to add
   them to tonight.

**Streaks.** The app tracks how many nights in a row the piper has practised, with no
action from them. It appears in two places:
- On the Tonight overview, top right, level with the date: "12 nights in a row", in
  accent. Plain text, not gold: a streak isn't something that needs attention.
- On Progress, as two large Fraunces numbers above everything else: the current run
  ("nights in a row") and the longest run, the second in secondary grey.

How it's counted (for the engine, worked out from the log like everything else):
- A night counts if at least one tune was logged as played on that date.
- The streak is the run of consecutive dates ending today, or ending yesterday if
  nothing is logged yet today. So it doesn't drop to zero just because tonight's
  session hasn't happened yet.
- The longest run is the longest such run anywhere in the log.
- Any missed date breaks the streak, including a planned rest day (decided by Connor,
  4 Dec 2026).

**Both ways of marking played are kept:** the "Played" button on the playing screen for
logging as you go, and the per-tune ticks on the overview for corrections and partial
runs.

## Rules

- One background, flat. Rows separated by hairlines, not boxed in cards.
- One primary (filled accent) button per screen.
- Motion only in response to the piper's action. No entrance animations.
- Real `<button>`, `<a>` and `<input>` elements, visible keyboard focus, and labels on
  icon-only buttons.
- Text contrast at least 4.5:1. The secondary grey above passes; don't go lighter.
- Never rely on colour alone: "Behind" and "Up next" are words as well as gold.
- Respect the reduced-motion setting.

## Avoid (these make it look generated)

- Inter, Roboto, Arial or system fonts.
- Gradients, glows, drop shadows on everything, purple on white.
- Rows of identical rounded cards.
- Emoji as icons. Use a proper icon set, sparingly.
- Decorative labels and tags that don't mean anything. Every tag here states a fact.

## First run

Three steps, no tabs showing, one primary button each:
1. **Add your tunes.** Type chips, a name box and "Add". The default parts and length
   for the type show under the box. Added tunes list below, grouped by type.
2. **What does a session look like?** A few starter plans as radio rows, plus "Build my
   own". A plan that needs a type the piper hasn't added is greyed out and says why.
3. **How long do you usually play?** 20, 30, 45, 60 min or another length. It says how
   much the tunes added so far will fill; the app never pads a session.
Then "Make tonight's session" opens the Tonight overview.

## Suggestions and swaps

All appear on the Tonight overview as a block between hairlines, above the running
order. Nothing changes until the piper answers.
- **Shorter night.** Gold "Over by 8:50" tag, one sentence naming the whole items to
  drop and the new total, and saying what stays. Then one primary button to accept
  ("Drop those three"), "Drop something else" and "Keep it all". The dropped items are
  struck through in the list below.
  Drop order, decided by Connor (4 Dec 2026). MSRs, piobaireachd and fixed sets are
  what pipers protect: a session keeps at least one of each that the plan has.
  1. First, where the plan has two or more of a protected kind, drop the extras (two
     MSRs become one). This comes first because pipers use 6/8s and 3/4s as warm-ups:
     a good short session is those plus one MSR and one piobaireachd.
  2. Then drop the other blocks (3/4s, 6/8s, hornpipe and jig and so on).
  3. Last of all, the final MSR, piobaireachd or fixed set.
  Within a step, the item whose tunes least need a play goes first; ties go to the
  later item in the plan. Stop as soon as the session fits. This is an engine rule
  too: record it in PLAN.md.
- **Longer night.** "Room for 16:10 more" in accent (not gold), then the suggested
  items, each with its tunes and an "Add" button, the total with them, "Add both" and
  "No thanks".
- **Item longer than tonight.** Gold "Longer than tonight" tag, then three choices:
  play it anyway, play a shorter one of the same type, or leave that type out tonight.
- **Swap a tune.** Opened from the playing screen. Lists the piper's other tunes of that
  type, fewest plays first, with the same plays and last-played figures as Repertoire.
  A tune already in tonight's session says so, and picking it trades the two. Paused
  tunes are shown grey and can't be picked. Only tonight changes, never the plan.

## End of session

Shown after the last item on the playing screen, or when the piper ends early. Title
"Done for tonight". No tabs showing.
- Three large Fraunces figures: the streak including tonight (in accent), time played,
  and tunes played out of those planned.
- "Tonight's log": one row per item with a tick that is filled (played), half filled
  (part played) or empty (skipped). A part-played set names which tunes were played and
  which weren't. Tapping a row corrects it.
- A line saying which plan is next in the rotation.
- Each tune is written to the log the moment it is ticked or marked played (decided by
  Connor, 4 Dec 2026), so nothing is lost if the piper stops early or the phone dies.
  This screen is a summary: "Done" (primary) closes it, "Back to the session" returns
  to keep playing. Corrections made here update the log straight away.

## Tunes and fixed sets

- **Edit a tune.** Opened by tapping a tune in Repertoire; "Add tune" opens the same
  screen empty. Name, type chips, a minus/plus stepper for parts, the length ("Takes
  about 1:50", worked out from type and parts, with "Change" to set it by hand), an
  "In rotation" switch (off means paused, history kept), a line of its recent plays,
  "Delete this tune" as a plain underlined link, and "Save". For a piobaireachd the
  parts stepper is replaced by short, medium or long. The tune remembers its parts.
- **Repertoire, fixed sets.** A "Fixed sets" filter chip beside the type chips. Each
  set is a row: its name, its tunes (or a count and length when there are many), and
  the same plays and last-played figures as a tune. "Behind" and "Paused" work as they
  do for tunes, but a set is only ever compared with other sets.
- **Edit a fixed set.** Name, then its tunes in playing order, each with a drag grip
  and "Remove", then "Add a tune from your repertoire" (opens a tune list like the
  swap screen). The total length shows beside the heading. Its own "In rotation"
  switch, "Delete this set", and "Save".

Decided by Connor (4 Dec 2026): a tune in a fixed set can also be picked on its own for
the piper's other groups (an MSR, say). Being in a set doesn't take it out of the
normal rotation, and pausing the set doesn't pause its tunes. This is an engine rule
too: record it in PLAN.md.

Also decided: playing a fixed set counts as a play for each tune in it, so those tunes'
own counts, "last played" and "Behind" reflect it. The set's own count is separate and
still only compared with other sets.

## Settings and the date

- **Settings.** Opened from a "Settings" link at the top right of Progress; no tab of
  its own. Rows between hairlines: usual session length, the date to be ready for,
  usual lengths by type and of a short, medium and long piobaireachd (the defaults a new
  tune starts with), and the version.
- **A date to be ready for.** A name ("Winter competition") and a date, both required. Under the date
  it says how many days away it is and when the fortnight began. It states what the
  date covers: every tune and fixed set in rotation. "Remove the date" and "Save".
- **Tonight, with a date coming.** Only inside the fortnight. A block above the running
  order: a gold tag with the days left ("12 days to Winter competition"), one sentence
  saying how many tunes and sets haven't had a play since the fortnight began and how
  many tonight's plan already has, then "Add the other 3" and "Not tonight" (both
  outlined: "Start playing" stays the one primary button) and a "See which ones" link
  to Progress. In the running order, an item holding a tune that still needs a play
  says so in a line of small text under it.

## Empty and odd states

The tone is plain and never scolds. None of these use gold.
- **Tonight, after a gap.** The streak line becomes "Last played 9 days ago" in grey. A
  block says "Welcome back", what the last run was, and that there's nothing to catch
  up on: the next plan in the rotation is used as normal.
- **Tonight, already played.** After saving a session: "Done for tonight" with the
  tunes and time, a link to see or correct it, tomorrow's plan, and an outlined "Play
  another session" button.
- **Tonight, too few tunes.** When a block asks for more tunes than the type has in
  rotation, the repeated tune says why in small text. When a type has none, the block
  is shown greyed as "left out" with an "Add one" button. The footer says the app
  doesn't pad a session.
  Decided by Connor (4 Dec 2026): a plan block whose type has no tunes in rotation is
  left out of that night's session, and the output says so. This is an engine rule
  too: record it in PLAN.md.
- **Repertoire, empty.** One Fraunces sentence, a line of help and "Add a tune".
- **Progress, nothing logged.** Streak figures show 0 in grey, with one sentence saying
  what will appear after the first session.

## Dark version

Same layouts, with the tokens swapped. Four screens are drawn as examples.

| Role | Light | Dark |
|---|---|---|
| Background | `#F5F8FB` | `#0E1626` |
| Text | `#0E1626` | `#EEF2F7` |
| Secondary text | `#54606F` | `#9AA7B8` |
| Accent | `#123E7C` | `#8DB4F0` |
| Text on accent | `#FFFFFF` | `#0E1626` |
| Hairline | `#DDE4EC` | `#1E2A3D` |
| Border | `#C3CDD8` | `#33425A` |
| Strong border | `#8591A0` | `#6C7A8F` |
| Gold | `#F2B84B` | `#F2B84B` |

- The accent lightens to a pale blue, because the navy accent can't be seen on a navy
  background. Filled buttons and ticks become pale blue with navy text.
- Gold is unchanged and still always carries navy `#0E1626` text.
- A selected chip flips: pale fill with navy text.
- Decided by Connor (4 Dec 2026): the app follows the phone's light or dark setting
  (`prefers-color-scheme`). No switch of its own in Settings.

## Icons and the installed app

- **Tab icons.** A 24px line icon above each word, 1.75px stroke, in the tab's text
  colour. The words stay. Tonight: a moon. Repertoire: music notes. Plans: an ordered
  list. Progress: bars. The wireframes draw them in the style of the Lucide set
  (`moon`, `music`, `list`, `bar-chart`); use that set for any other icon too.
- **App icon.** Decided by Connor (4 Dec 2026): three drones on navy `#0E1626`, one
  tall bass and two shorter tenors, coloured as the three states from the playing
  screen. The bass is pale blue `#8DB4F0` (played), the first tenor is gold `#F2B84B`
  (now playing), the second tenor is an outline in `#9AA7B8` (still to come). Each
  drone has thin navy cut-outs across it (two on the bass, one on each tenor) so it
  reads as a drone. It is option D on the canvas board "App icon: B and C mixed"; the
  other options there are rejected. The final artwork still needs drawing properly as
  an SVG and exporting at the PWA icon sizes, including a maskable version.
- **Opening screen.** Navy `#0E1626` in both light and dark, the icon mark centred,
  the app name under it in Fraunces.
- **Name.** Decided by Connor (4 Dec 2026): the app is called **Birl**. It is a piping
  movement, and in Scots it means to spin round, which is what the app does with a
  piper's tunes. The intended domain is `birlpractice.com`; Connor will register it
  himself, and it was unregistered when checked on 4 Dec 2026. "Pipe practice" stays
  as the repo and folder name unless Connor says otherwise. Not yet checked: whether
  another product or trademark already uses the name.

## Smaller screens and the wide layout

- **Sheets.** A confirmation or a quick correction slides up from the bottom over the
  dimmed screen: a strong top border, rounded top corners, no shadow.
- **Deleting a tune or set.** A sheet names it, says what it leaves (the repertoire
  and any fixed set it is in) and that nights already played still count. (Decided by
  Connor: a deleted tune's past plays stay in the log, so the streak is unchanged.) The primary
  button is "Pause it instead"; "Delete" and "Cancel" are outlined.
- **Add to tonight.** Opened by the "Add item" chip. A list of kinds (an MSR, a
  piobaireachd, a fixed set, marches, hornpipe and jig, one tune of my choosing). Each
  row shows what the app would pick, furthest behind first, and its length. Only
  tonight changes, never the plan.
- **Correcting a row.** Tapping a row on the end-of-session screen opens a sheet with a
  tick per tune, plus "All three" and "None of it". It says how the result is logged.
- **Add a block to a plan.** Opened by "Add block" on Plans, and by "Build my own" in
  first run (which starts from an empty plan). Three groups: sets the app puts
  together, tunes of one type, and fixed sets (any, or a named one). The new block
  goes at the end; the piper drags it into place and sets how many on the plan screen.
- **Wide screens** (about 900px and up). The bottom tabs become a left sidebar with the
  app name above and Settings at the bottom. Content sits in a centred column about
  560px wide; it does not stretch. On Tonight, a right column holds the streak, the
  planned total and "Start playing". The playing screen stays a single centred column
  at any width.
- **Accessibility pass.** To do on the real build, not the wireframes: contrast in both
  modes, large-text settings, keyboard use, and a screen reader run-through.

## Sign-in and account, for release 3

Decided by Connor (4 Dec 2026): from release 3, **sign-in is required**. A piper's
tunes, sets, plans and log are kept in their account, so they survive a lost or
replaced phone. Releases 0 to 2 have no accounts.
- **Sign in.** The first screen a new piper sees, before adding tunes. "Continue with
  Apple" and "Continue with Google", a line saying what is kept (name, email, what the
  piper enters) with a link to the privacy notice. Signing up and signing in are the
  same step. No passwords, and no way to skip. Use each provider's official button
  artwork and follow its guidelines; the wireframe shows plain text buttons only.
  First run then continues: add tunes, pick a plan, usual length.
- **Pipers already using it.** Someone with practice on their phone from releases 1
  and 2 sees one screen: the app now keeps practice in an account, how much will move
  across, and "Sign in to continue". Nothing is lost and the streak carries on. Until
  they sign in, tonight's session still works and is saved on the phone.
- **Offline.** Once signed in, the app works offline and catches up when it is back
  online. Only the first sign-in needs a connection.
- **Data in two places.** Rare: only when a piper from before accounts signs in on a
  phone holding old practice, and their account already has data from another device:
  "Combine them" (default), "Use my account" or "Use this phone". If only one side has
  data it is kept without asking.
- **Account, in Settings.** The email and provider, when it last backed up, sign out,
  download my data, the privacy notice, and delete my account. Signing out returns to
  the sign-in screen.
- **Deleting the account.** A sheet, like deleting a tune. It says everything is
  removed from the servers and the device and cannot be undone. The primary button is
  "Download my data first"; "Delete account" and "Cancel" are outlined.
- **Problems.** Closing the provider's window shows nothing. Offline: a plain sentence
  and "Try again". Signed up the other
  way: says which provider the email is already with and offers that button. No error
  codes, and nothing that blames the piper.

Not decided: whether to link an Apple and a Google sign-in for the same person into
one account, and what the privacy notice says (it needs writing before release 3).

## Installed on a phone, for release 2

All three appear as a block between hairlines at the top of the Tonight overview, the
same pattern as the suggestions. None appears on the playing screen or mid-session.
- **Install prompt.** "Put Birl on your home screen", one sentence on why, "Add it" and
  "Not now". Shown once the piper has finished a few sessions, not on first visit;
  after "Not now" it is not shown again, but stays available in Settings. On Android
  "Add it" opens the phone's own install box. On an iPhone it opens a sheet with
  three numbered steps (Share, "Add to Home Screen", "Add"), because Safari gives a
  site no way to install itself. Not shown at all once installed.
- **Offline.** A grey "Offline" block: carry on as normal, tonight's ticks are saved
  on the phone and sent when back online. Not gold: nothing is wrong. On reconnecting
  it briefly reads "Back online. Everything is saved." then goes. Only if the phone
  has not managed to save for several days does a gold "Not saved for 3 days" tag
  appear, with a line asking the piper to open the app with a signal.
- **New version ready.** An accent-coloured line, "A new version of Birl is ready", a
  sentence of reassurance, "Update now" and "Later". The update never applies itself
  while a session is being played.

## Still to design

Nothing outstanding for version 1. Connor signed off every section above on 4 Dec
2026, including sign-in.

Not designed yet, by the release that needs it:
- Release 2: designed above.
- Release 3: sign-in is designed above. The privacy notice itself still needs writing.

For later releases: the paywall and the AI "tell me what to change" editor.
