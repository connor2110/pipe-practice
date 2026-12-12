# Design brief

Decided with Connor on 4 Dec 2026. Every section is signed off by him; none is a draft. For release 1 (the web app). Not needed for release 0.

The wireframes are on a design canvas, private to Connor's Claude account:
https://claude.ai/artifact/49Nty2vFcPiM5qa2yFnSzL
If you can't open it, everything needed is described below. The wireframes show
layout and colour, not final spacing; use judgement on the details.

## The idea

A modern, plain app in one clean typeface, where **tune names are the heaviest thing
on the screen**. Everything around them stays quiet. It must not
look like a generic generated app.

It's used one-handed on a phone propped on a music stand, often in the evening. So:
large type for tune names, tap targets at least 44px, nothing that needs precision.

**Solo only, for now** (Connor, 5 Dec 2026). A piper keeps their own practice and
their band practice apart, so the app never mixes them in a session. Everything in
this brief is for the piper's own material. Band material comes later as a separate
space with its own tunes, plans and progress. Fixed sets in these screens are the
piper's own (a competition MSR, a recital medley), not band sets.

## Type

- **One typeface throughout:** Geist (Google Fonts), weights 400, 500, 600 and 700.
  Decided by Connor (5 Dec 2026). It replaces Fraunces and Instrument Sans, which
  read as old-fashioned.
- **Tune names:** weight 600. **Screen titles and large figures:** weight 700.
  **Everything else:** 400, or 500 and 600 for labels and buttons. With no serif,
  weight is what sets tune names apart.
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
- On Progress, as two large numbers (weight 700) above everything else: the current run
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
- **Swap a tune.** Opened from the playing screen, and from the Tonight overview by
  a swap button on each tune's row (Connor, 5 Dec 2026): a small line icon of two
  arrows (Lucide `arrow-left-right`), in secondary grey, just left of the tick
  circle, with a touch area of at least 44px and the label "Swap" plus the tune's
  name for screen readers. Lists the piper's other tunes of that
  type, fewest plays first, with the same plays and last-played figures as Repertoire.
  A tune already in tonight's session says so, and picking it trades the two. Paused
  tunes are shown grey and can't be picked. Only tonight changes, never the plan.

## End of session

Shown after the last item on the playing screen, or when the piper ends early. Title
"Done for tonight". No tabs showing.
- Three large figures (weight 700): the streak including tonight (in accent), time played,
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
  "Archive this tune" as a plain underlined link, and "Save". For a piobaireachd the
  parts stepper is replaced by short, medium or long. The tune remembers its parts.
- **Repertoire, fixed sets.** A "Fixed sets" filter chip beside the type chips. Each
  set is a row: its name, its tunes (or a count and length when there are many), and
  the same plays and last-played figures as a tune. "Behind" and "Paused" work as they
  do for tunes, but a set is only ever compared with other sets.
- **Edit a fixed set.** Name, then its tunes in playing order, each with a drag grip
  and "Remove", then "Add a tune from your repertoire" (opens a tune list like the
  swap screen). The total length shows beside the heading. Its own "In rotation"
  switch, "Archive this set", and "Save".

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

## Several dates to be ready for (11 Dec 2026)

Asked for by Connor (11 Dec 2026): pipers "should be able to upload a calendar to the
agent where it's all of the events they're building towards and it'll make sure they
play everything in the two weeks leading up to each of these. rather than building
towards one single event". This replaces the single date above; the fortnight rule
itself does not change.

- **A piper has a list of dates, not one.** Each is a name and a date ("Winter
  competition", 14 February). No limit a piper would meet (50 is plenty).
- **The rule for each date is the one already there:** in the 14 days up to and
  including it, every tune and fixed set in rotation gets at least one play. Birl
  suggests and never forces.
- **One date is in charge at a time: the nearest one still to come.** Tonight works
  towards it exactly as it does for the single date today. When it passes, the next
  one takes over.
- **Dates close together.** If the next date is less than a fortnight after the one
  before, its fortnight has already begun, and plays made since it began count. So
  the day after a competition, a piper with another a week later is only asked for
  what they haven't played in the last week. Nothing is asked for twice.
- **Settings.** The "date to be ready for" row becomes "Dates to be ready for": the
  list, soonest first, each with its days away. Add, change and remove one at a time.
  A date that has passed leaves the list on its own.
- **Tonight.** The block is as now, for the date in charge. If another date falls
  inside the same fortnight, one small line names it: "Then Christmas concert, 3 days
  later."
- **From a calendar.** The piper sends the assistant a calendar and it proposes the
  dates as one card: each with its name and date, each with a tick the piper can
  clear, and what it left out said in a sentence. Nothing is saved until the piper
  confirms, and Undo takes them all back. The same works in words: "I've got the
  Worlds on 14 August".
- **What it picks out of a calendar:** competitions and performances. Not weekly
  practices, rehearsals or meetings, and not anything already past. A date with no
  year is the next time that date comes round. If it can't tell whether something is
  an event to be ready for, it leaves it in the card unticked and says so.
- **Files:** what the assistant reads today (PDF, Word, Excel, CSV, plain text) and
  calendar files (.ics), which is what phone and web calendars export. Not photos or
  screenshots for now.

Not decided, so not built (the defaults above stand until Connor says):
- A date with its own tunes (a competition that only needs the MSR, say). For now
  every date covers everything in rotation, as his words ask.
- Whether practices should ever count.
- Photos or screenshots of a calendar.

## Settings in three tabs (11 Dec 2026)

Settings has three tabs in a row under its title: **Practice**, **Dates** and **Account**.
Canvas screens: `SettingsPractice`, `SettingsDates`, `SettingsAccount`.

- **Practice:** usual session length, rest between items, usual lengths by type, Advanced
  and Tune keys. Save sits here and nowhere else.
- **Dates:** the dates to be ready for, "Add a date" and "Send a calendar". This is the
  list itself, not a row that opens a list.
- **Account:** who is signed in, sign out, download my data, privacy notice, delete my
  account, add to home screen, the version.
- Settings opens on Practice. Tonight's date block links straight to Dates.
- An unsaved change on Practice is kept while another tab is open. No warning.
- The tab row must not look like the bottom bar.

**Admin (wide screens, admins only).** A fourth tab, shown only to an admin and only in the
wide layout. Canvas screen: `SettingsAdmin`. Two columns: "Tune names to review" on the
left, "Shared tune lists" on the right, each as its own screen is today. The two admin
links at the foot of Settings go. Above them, full width, "Pipers": one plain sentence of totals (no row of figure boxes, here or on any screen) and a table of
who signed up and how much they use Birl (counts and days only, never which tunes or what
was played).

## What's new (11 Dec 2026)

After an update, Tonight's overview shows one block, styled like "A new version of Birl is
ready": "New in Birl", one plain sentence, "See what's new" and "OK". Shown once, gone after
OK, never on the playing screen. The full list is a screen of dated sentences, newest first,
also reached from the Account tab. Canvas screens: `TonightNew`, `WhatsNew`.

## Gold accent (decided 12 Dec 2026)

Gold (`#F2B84B`) is added as thin marks only. Canvas screens: `GoldAccountA`, `GoldTonightA`
and their dark versions.

- A short gold rule under the title of the five main screens.
- A gold underline on the active Settings tab; a gold bar along the top of the active
  bottom-bar tab.
- A small gold bar before group headings; a gold dot before the streak.
- Headings that were navy become the text colour.
- Never gold words on a light background. Main buttons keep their colour. "Up next" and
  "now playing" stay the only gold things with words in them. The playing screen is unchanged.

## Capitals (decided 12 Dec 2026)

A title, heading, setting name or button has a capital on every word ("Rest Between Items"), except
small joining words (a, an, the, and, or, of, to, in, on, for, by, at, with) unless first or
last. Tune types take capitals wherever they stand alone ("2/4 March", "Slow Air") and stay
lower case inside a sentence. Sentences, questions and helper text stay as sentences. A
piper's own words are never changed. Older examples in this document predate this rule.

## Send Feedback (12 Dec 2026)

A row on the Account tab opens a screen with one text box (2,000 characters), "Send Feedback"
and "Cancel". It goes with the piper's name, email and app version, and nothing from their
tunes or log. Connor reads it in the Admin tab, newest first, and marks each "Done". Canvas
screens: `Feedback`, `SettingsAccount`, `SettingsAdmin`.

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
- **Repertoire, empty.** One sentence at tune-name size and weight, a line of help and "Add a tune".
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
  the app name under it in Geist, weight 700.
- **Name.** Decided by Connor (4 Dec 2026): the app is called **Birl**. It is a piping
  movement, and in Scots it means to spin round, which is what the app does with a
  piper's tunes. The domain is `usebirl.co.uk`, registered by Connor at GoDaddy (6 Dec 2026).
  "Pipe practice" stays as the repo and folder name unless Connor says otherwise. Connor
  is content with the name as it stands (5 Dec 2026).

## Smaller screens and the wide layout

- **Sheets.** A confirmation or a quick correction slides up from the bottom over the
  dimmed screen: a strong top border, rounded top corners, no shadow.
- **Archiving a tune or set.** Decided by Connor (8 Dec 2026): the screens archive;
  nothing but the account is truly deleted. A sheet names the item, says it leaves
  the lists and recommendations, that it can be restored from "Archived", and that
  nights already played still count. (Decided by Connor: its past plays stay in the
  log, so the streak is unchanged.) The primary button is "Pause it instead";
  "Archive" and "Cancel" are outlined. The same goes for formats and plans. An
  archived tune keeps its place in its fixed sets, which are played without it, and
  the sheet says so; the last tune left in a set can't be archived until the set is.
- **Archived.** Proposed by the planning session: a link "Archived" at the foot of
  Tunes opens a list of archived tunes, sets, formats and plans, each with
  "Restore". Drawn on the canvas (8 Dec 2026): "Archived: restore", with the link "Archived (4)" at the foot of Repertoire.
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

## Practice calendar on Progress

Asked for by Connor (6 Dec 2026). The rule is his, and he confirmed the details below the
same day.

- **The rule.** Progress shows a calendar, and each date the piper practised on has
  a coloured circle.
- **Which dates count.** The same as the streak: a date counts if at least one tune
  was logged on it (confirmed by Connor, 6 Dec 2026). So the calendar and the streak
  can never disagree.
- **Where.** Directly under the two streak figures, above the tune lists.
- **Layout.** One month at a time, weeks starting on Monday, with the month and year
  as a heading and arrows to move back and forward. It can't go past the current
  month, or back before the first logged date.
- **The circles.** A practised date is a filled circle in accent with the day number
  in the on-accent colour. Other dates are plain numbers in secondary grey. Today has
  a ring in the strong border colour if not yet practised. Dates still to come are
  in the hairline colour. No gold: a missed day is not something to fix.
- **Under the month,** one line: "14 of 30 days" for that month.
- **Tapping a practised date** opens that night's log, as the end-of-session screen
  shows it. Other dates do nothing.
- **For screen readers** each date reads as "5 December, practised" or "5 December".
- **Wide screens:** the calendar sits beside the streak figures.

## Rest between blocks

Asked for by Connor (5 Dec 2026). The rule itself is his; the screen details are
proposed by the planning session and not signed off.

- **The rule.** A session has a rest between each block: 2 minutes by default,
  changed in Settings.
- **Settings.** A row "Rest between blocks", showing the length. Tapping it opens a
  sheet to set it from 0 to 10 minutes in half minutes. At 0 the row reads "Off".
- **Tonight overview.** Between two items, a thin line in secondary grey: "Rest
  2:00". It is not a card and can't be swapped or dropped on its own. The planned
  total at the bottom includes the rests.
- **Playing.** After an item is finished, the screen shows "Rest" as the title, a
  large countdown, and "Up next" with the next item's name. At nought it moves on.
  One button: "Skip rest". No gold: a rest is not something that needs attention.
- **End of session.** Rests are not rows in the log, and "time played" leaves them
  out.

## Loading and waiting

Signed off by Connor (5 Dec 2026): the loader and every waiting state below.

### The loader: "playing through"

The three drones from the app icon. Gold moves along them from the bass to the second
tenor and leaves blue behind it, then all three reset. It is the playing screen in
miniature: to come, now playing, played.

- Built as an inline SVG with a CSS animation. Not a GIF: it stays sharp, is tiny,
  follows light and dark, and can stop for reduced motion.
- Drone shapes are those in `web/public/icon.svg`, without the navy square, and the
  second tenor is solid, not an outline.
- One loop is 2.4 seconds. Each drone's colour over the loop:

  | Drone | To come | Gold (now) | Blue (played) | Reset |
  |---|---|---|---|---|
  | Bass | none | 0–30% | 36–88% | 94–100% |
  | First tenor | 0–30% | 36–62% | 68–88% | 94–100% |
  | Second tenor | 0–62% | 68–88% | none | 94–100% |

- Colours. Dark: to come `#33425A`, gold `#F2B84B`, played `#8DB4F0`. Light: to come
  `#C3CDD8`, gold `#F2B84B`, played `#123E7C`. The cut-outs take the background colour.
- This is the one place gold is used without meaning "needs attention".
- Sizes: about 96px on the opening screen, about 56px inside a screen.
- With reduced motion set on the phone, show the icon's still colours (blue, gold,
  to come) and no movement.
- For screen readers the loader is one status element that says "Loading".

### When it shows

- **Opening the app:** on the navy opening screen, in place of the still icon, until
  the first screen is ready.
- **Working out Tonight,** and re-working it after a swap, a suggestion or a change
  of length: centred where the session will appear.
- **Nothing else.** Anything that takes under about 400ms shows no loader at all, so
  it never flashes up and vanishes.

### Other waiting states

- **Lists** (Repertoire, Plans, Progress): grey placeholder rows in the hairline
  colour, the shape of the real rows. No loader.
- **Ticking a tune** shows as done at once and saves behind the scenes. If the save
  fails, the tick stays and a quiet line says "Not saved yet. Trying again." This
  matches the offline behaviour in the release 2 section.
- **Buttons that save** (add a tune, save a plan): the button's label changes to
  "Saving…" and it can't be pressed twice. No loader.
- **Slow.** After about 5 seconds of loading, add one line under the loader: "Still
  working…".
- **Failed.** Replace the loader with one sentence saying what happened and a "Try
  again" button. Never a raw error such as "The app's server answered 502". For
  example: "Couldn't reach Birl. Check your connection and try again."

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

## App stores, for a later release

Asked for by Connor (5 Dec 2026). This is a release of its own, after Birl is hosted
with sign-in (release 3) and pipers are using it. It is not designed in detail and
nothing here is signed off. The facts were researched on 5 Dec 2026 from Apple's and
Google's own pages; store rules change often, so check each link again before starting.
"Not confirmed" means the research could not verify it.

### What has to be true first

- The app is hosted on its own domain over HTTPS, with sign-in, account deletion and
  a privacy notice all live.
- Release 2 is done (works offline, installable). Both stores reject or downgrade
  a thin wrapper round a website.
- The paywall decision is made, because it changes what each store requires.

### How the app gets into each store

- **iPhone: Capacitor.** It wraps the existing React app in a real iPhone app, so
  there is no rewrite and the Java API is unchanged. Capacitor 9 needs Xcode 27,
  which needs macOS 26.6 or later, so check Connor's Mac can run that. A Mac is
  required for the iPhone build.
  [Capacitor set-up](https://capacitorjs.com/docs/getting-started/environment-setup)
- **Android: a Trusted Web Activity (chosen by Connor, 11 Dec 2026; android/, PLAN.md
  section 9).** The two routes that were weighed:
  - *Trusted Web Activity* (built with Bubblewrap or PWABuilder): the store app is the
    hosted web app running full-screen in Chrome. Least work, and web sign-in should
    work as it is. Needs a `/.well-known/assetlinks.json` file on the site.
  - *Capacitor*, as on iPhone: one wrapper for both stores, but sign-in and payments
    need native plugins. Builds on Windows with Android Studio.
  - Chosen: the Trusted Web Activity, the smallest step from the web app.
  [TWA quick start](https://developer.chrome.com/docs/android/trusted-web-activity/quick-start)

### What Connor does himself

| | Apple | Google |
|---|---|---|
| Account | Apple Developer Program, US$99 a year. UK price is shown at enrolment (£79 is reported elsewhere, not confirmed). | Google Play developer account, US$25 once. |
| Identity | Apple Account with two-factor sign-in, legal name, address, phone. | Government ID, a card in his legal name, and a real Android phone (Android 10 or later) to verify the account. |
| Shown publicly | His legal name, as the seller. If he is a "trader" under EU rules, an address or P.O. box, phone and email on EU store pages. Taking subscription money points towards trader. | His legal name, country and email. **If the app takes money, his full address.** |
| Before launch | Nothing extra. | A closed test with at least 12 testers opted in for 14 days running, then apply for production access. |

The public address is the item to think about before charging on Google Play. A
business address or registering as an organisation are the usual ways round it; neither
was researched.

Sources: [Apple enrolment](https://developer.apple.com/help/account/membership/program-enrollment/),
[Apple trader rules](https://developer.apple.com/help/app-store-connect/manage-compliance-information/manage-european-union-digital-services-act-trader-requirements/),
[Google account](https://support.google.com/googleplay/android-developer/answer/6112435),
[Google public details](https://support.google.com/googleplay/android-developer/answer/13628312),
[Google testing rule](https://support.google.com/googleplay/android-developer/answer/14151465).

### Rules that change the app

- **It must be more than the website.** Apple: an app should "elevate it beyond a
  repackaged website". Offline use, native sign-in and practice reminders are what we
  would point to (our reading, not Apple's list).
  [Apple guidelines](https://developer.apple.com/app-store/review/guidelines/)
- **Sign-in.** Google blocks its sign-in inside an embedded web view, so a Capacitor
  app needs native Google sign-in. Apple requires Sign in with Apple (or an
  equivalent) beside Google; already planned.
  [Google's rule](https://developers.google.com/identity/protocols/oauth2/policies)
- **Account deletion.** Apple: must be inside the app. Google: inside the app, plus a
  web page where an account can be deleted, whose address goes in the Play Console.
  The in-app screen is designed; the web page is new.
  [Google deletion rule](https://support.google.com/googleplay/android-developer/answer/13316080)
- **Privacy.** A privacy notice linked from the store page and inside the app, Apple's
  privacy labels and Google's Data safety form. All three must agree with each other.
- **Reminders.** Notifications must be optional; the app has to work with them off.
- **A demo account for the reviewers** that never expires, since sign-in is required.
- **Technical floor.** Apple: built with Xcode 26 or later. Google: target Android 16
  (API 36), uploaded as an app bundle with Play App Signing.
  [Apple](https://developer.apple.com/news/upcoming-requirements/),
  [Google](https://support.google.com/googleplay/android-developer/answer/11926878)

### Payments, if Birl charges

- **Apple.** A subscription that unlocks features must be offered as an Apple in-app
  purchase. Pipers who subscribed on the web can still use the app, but only if the
  in-app purchase is offered too. Apple's cut is 15% in its Small Business Program,
  which has to be applied for. In the UK the app may not link or point to paying on
  the web. The UK regulator was consulting on changing that; no decision was found.
- **Google.** In-app subscriptions use Play Billing. For UK users since 30 June 2026:
  a 10% service fee, plus 5% when Play Billing takes the payment. A UK programme lets
  an app offer its own payment beside Play Billing; the 10% still applies. Check the
  fee table on the live page: the research tool read it only partly.
- **So:** Stripe alone will not do inside either store app. Either the store apps are
  free to use and charging stays on the web with no mention of it in the app (Apple's
  rule 3.1.3(b) then still demands an in-app purchase option), or each store gets its
  own subscription and takes its cut. A paywall decision should cover all three
  places at once.

Sources: [Apple small business](https://developer.apple.com/app-store/small-business-program/),
[Apple UK case](https://www.gov.uk/cma-cases/apples-mobile-platform),
[Google fees](https://support.google.com/googleplay/android-developer/answer/112622),
[Google UK billing choice](https://support.google.com/googleplay/android-developer/answer/17161464).

### Screens and artwork this release adds

Not designed yet:
- Practice reminders: asking permission, choosing a time, turning them off.
- Native sign-in buttons for the wrapped app.
- A subscription screen for each store and "manage my subscription", if Birl charges.
- A web page for deleting an account without the app.
- Store listings. Apple: 1 to 10 iPhone screenshots at 1179×2556 or 1206×2622, a
  description, keywords, a support page and a privacy page. Google: a 512×512 icon, a
  1024×500 feature graphic, 2 to 8 phone screenshots, an 80-character short
  description. App name up to 30 characters on both.
- The app icon at each store's sizes. The drones icon is the starting point.

### Testing and review

- Apple: TestFlight, up to 100 internal and 10,000 outside testers. Apple says 90% of
  reviews finish within 48 hours.
- Google: the 12-tester, 14-day closed test above. Reviews for some accounts take
  "up to seven days or longer".

### Not confirmed, or still to check

- Whether "Birl" is free as an app name in each store. Apple allows a name once per
  language; Google does not require unique names.
- The UK price of Apple's programme.
- Whether a small subscription alone makes Connor a "trader" or puts his address on
  Google Play.
- The outcome of the UK regulator's work on payment links for both stores.
- Bubblewrap on Windows, and which payment and sign-in plugins are current for
  Capacitor.
- Apple's privacy manifest file and icon specification (the pages would not load).

## AI assistant, for a later release

Asked for by Connor (6 Dec 2026). This is the "AI editing" release already in the
plan, now with a shape. It comes after release 3, because it needs sign-in. Nothing
here is signed off, and the screens are not designed.

### What it is

A chat box in the corner of the app that helps the piper manage Birl. The two jobs
Connor asked for first:
1. **Import a tune list.** The piper uploads a Word file, a PDF or a spreadsheet of
   their tunes, and the assistant adds them to the repertoire.
2. **Build and manage plans.** "Build me a 45-minute plan with an MSR focus, and
   another with a piobaireachd focus."

Ideas for after those, none agreed:
- Read a photo: a handwritten list or a tune book's contents page.
- Bulk changes: "pause all my hornpipes", "make these four my focus tunes".
- Set up for a date: "I'm competing on 14 March with an MSR and a piobaireachd".
- Log by telling it: "last night I played the MSR and two jigs".
- Answer questions: "what haven't I played in a month?", "why is this in tonight's
  session?"
- Build a fixed set from named tunes.
- Take a new piper through first run by conversation.

### The rule that keeps Birl predictable

**The assistant never decides what is due.** The scheduling engine still does that,
deterministically. The assistant only changes what goes into it: tunes, fixed sets,
plans and settings.

### How it works

- The chat box talks to Birl's own API, never straight to Anthropic. The API key
  stays on the server with the other secrets.
- The API sends the conversation to Claude with a short list of tools. Each tool is
  one of Birl's own operations: list my tunes, look a name up in the catalogue, add
  tunes, create a plan, change a plan, change a setting.
- Claude asks to use a tool; Birl's code runs it as the signed-in piper and returns
  the result.
- Proposed by the planning session: Claude's Messages API with tools defined in the
  Spring API, using Anthropic's Java SDK. Birl hosts the loop, so every action runs
  inside Birl's own checks. Not agreed, and the model is not chosen (see cost).
- Imports use the catalogue: each name is matched to get its spelling and type, and
  the assistant asks about any it can't place. It never guesses a tune's type.

### Locking it down

1. **Tools are the only doors.** No web access, no running code, no direct database
   access. If there is no tool for something, it cannot happen.
2. **The piper's identity comes from their sign-in, never from the model.** Whatever
   it is told, it can reach only that piper's own data.
3. **Uploaded files are data, not instructions.** Text in a document cannot give the
   assistant any power it doesn't already have through the tools.
4. **Every change is confirmed.** The assistant shows what it will do ("Add these 35
   tunes?", with the list) and nothing is saved until the piper agrees.
5. **It archives; it never deletes.** Decided by Connor (8 Dec 2026): the assistant
   can do every action a piper can on their own tunes, sets, formats, plans,
   settings and sessions. Asked to remove something, it archives it: the item
   leaves the lists and recommendations but is kept whole and can be restored. An
   archive is shown first, naming everything affected, and happens only when the
   piper asks and confirms. It cannot touch the account, sign-in, payment, the
   admin panel or the tune-name catalogue. The screens archive in the same way.
6. **The same checks as the screens.** Each tool goes through the validation the API
   already has.
7. **It stays on the subject.** Its instructions limit it to managing Birl; anything
   else is declined.
8. **Limits.** A monthly message allowance per piper, a size and type limit on
   uploads, and a cap on how long one request can run. Uploads are not kept after
   they are read, unless the piper ticks "Share this list" (8 Dec 2026, "Sharing a list" below).
9. **A record.** What the assistant changed is logged for the piper, and can be
   undone.

### Cost

Rough estimates only, from assumed sizes and Anthropic's list prices as of November
2026. Measure real use before deciding anything.

| Model | Importing a 35-tune list | One plan request | A month (1 import, 10 requests) |
|---|---|---|---|
| Claude Opus 5.5 | about 10–15 cents | about 10–15 cents | about $1–1.50 |
| Claude Sonnet 5.5 | about 5–7 cents | about 5–8 cents | about $0.50–0.75 |
| Claude Haiku 5.5 | under 1 cent | under 1 cent | about 3–5 cents |

- Opus 5.5 would take most of a subscription of a couple of pounds.
- The model is Connor's decision. Suggested: test all three on real tune lists
  (Connor's and another piper's) and take the cheapest that gets them right.
- So the assistant belongs with the paywall decision: it is the one feature with a
  cost per use.

### What must be true first

- Sign-in is live (release 3), so there is a piper to act for.
- The privacy notice says that tune lists and chat messages are sent to Anthropic.
- Connor has an Anthropic API account and a spending limit on it; he sets those up
  himself.

### The assistant's screens

Drawn by the planning session on the design canvas (6 Dec 2026), six boards under
"AI assistant (later release)". Signed off by Connor (6 Dec 2026).

- **Closed.** A round accent button with a speech-bubble line icon, bottom right,
  just above the tab bar, on the four main screens. Not on the playing screen, first
  run or sign-in. Hidden when offline or when the assistant is switched off.
- **First run.** Decided by Connor (6 Dec 2026): a new piper can add their tunes from
  a file at step 1, "Add your tunes", instead of typing them all. Under the "Add"
  button, a text link in accent: "Add tunes from a file". It opens the assistant's
  panel straight into the import: the piper picks a file, sees the import preview
  below, and confirms. The tunes then appear in step 1's list and count towards
  "Next". The round chat button itself still stays off first run. The link shows
  only when the assistant is on and the piper is online. Drawn on the canvas (8 Dec 2026).
- **Sharing a list.** Decided by Connor (8 Dec 2026): wherever a tune list is sent (first
  run's "Add tunes from a file", or a file attached in the panel), a box "Share this list to
  help improve Birl", with a small line under it: "A copy is kept with your account so Birl's
  imports can get better. You can delete it in Settings." It's unticked until the piper ticks it,
  each time. Settings shows "Delete the tune lists I've shared (N)" while there are any.
- **Open.** A panel titled "Assistant" with "Close": a full-height sheet on a phone,
  a side panel on a wide screen. Before anything is asked it shows one sentence
  ("Ask me to change your tunes, sets, plans or settings. I'll show you every change
  before it's saved.") and four starting points: add tunes from a file, build a
  plan, pause or unpause tunes, what haven't I played lately.
- **The message bar.** A paperclip to attach a file, the text box, and a round send
  button. Under it, in small grey text, the allowance: "88 of 100 messages left this
  month". 100 a month (Connor, 11 Dec 2026).
- **Messages.** The piper's on the right in accent with white text; the assistant's
  on the left, white with a hairline border. Plain text only. No avatars, no typing
  dots: while it works, the "playing through" loader at 56px.
- **Import preview.** After a file is sent: one sentence with the counts ("I found
  36 tunes. 34 match the catalogue. 2 need a type from you. Nothing is saved yet."),
  a card "To add" with a count per type and "See all", and a card "Need a type"
  listing each tune it couldn't place with a gold "Choose type" tag. Buttons: "Add 34
  tunes" (primary), "Fix the 2 first", "Cancel". Gold is right here: those tunes
  need the piper's attention.
- **Types that disagree.** Decided by Connor (8 Dec 2026). When the piper's list gives
  a tune one type and Birl's catalogue another, the assistant suggests the catalogue's
  and asks; it never picks silently. In the import preview the tune sits in the gold
  "Need a type" card with two buttons, one per type ("Jig, from your list" and "Reel,
  from the catalogue"). The piper can also answer in the chat. The piper's answer is
  final, before confirming and after: the assistant can change the type of a tune the
  piper already has, shown before and after, confirmed, with Undo.
- **Plan preview.** Each proposed plan is a card: its name, its total time with
  rests, and its blocks. Buttons: "Save both plans", "Save one", "Change something".
- **After a change.** One line saying what was done, with "Undo" under it.
- **A change that needs a yes.** The assistant says exactly what will change, naming
  the tunes, then two buttons: the action ("Pause 3 tunes") and "Don't". It also
  says what it can't do ("I can't set a date to unpause them").
- **Off the subject.** One line: "I can only help with Birl: your tunes, sets, plans
  and settings."
- **Limits and things going wrong,** each one plain sentence: the month's messages
  used up, with the date they start again; a file it can't read, with what it does
  accept; a change it isn't allowed to make, with what the piper can do instead; the
  assistant unreachable, with "Try again" and "Nothing was changed".
- **Not drawn:** the wide-screen side panel, the dark version, and the full list
  behind "See all".

## The public landing page

Decided by Connor (10 Dec 2026): Birl has a public landing page with a video demo of
the app and information on what it does. It lives at usebirl.co.uk itself, and
signed-in pipers can see it too. The layout below is the planning session's proposal;
Connor has agreed the idea, not yet the wording. Drawn on the canvas (10 Dec 2026),
artboard "Landing page", as a first sketch he has not yet commented on.

- **Where.** Signed out, `/` shows the landing page, with sign-in on it. Signed in, `/`
  is Tonight as now. The same page is always at `/about`, signed in or not; signed-in
  pipers reach it from "About Birl" in Settings, and there its button reads "Open
  Birl" instead of "Continue with Google".
- **Top.** The Birl mark and name on the left; "Sign in" on the right.
- **Opening.** A headline, one sentence under it, and "Continue with Google". Beside
  it (below it on a phone) the demo video inside a phone outline. Proposed headline:
  "Practise everything, evenly." Proposed sentence: "Birl is a practice planner for
  solo pipers. Tell it your tunes and how long you've got, and it picks what's due."
- **The video.** Silent, about 60 to 90 seconds, at phone size. Decided by Connor
  (10 Dec 2026): it must be rebuildable as the app changes, so it is made by a script
  in the repo from a fixed set of demo tunes, not captured by hand (`npm run demo`,
  web/demo/README.md). It does not play by itself: a still frame with a play button,
  then the browser's own controls. Under it, one line saying what it shows, for
  anyone who can't watch it.
- **What it does.** Four short blocks, each a heading, two sentences and a still from
  the app:
  1. Your tunes. Type them in, or hand Birl a list as a Word, Excel, PDF or text file.
  2. Tonight. Pick 30, 45 or 60 minutes, or any length. Birl fills it with what you
     haven't played lately, in varied combinations: an MSR, a fixed set, single tunes.
  3. Play and log. Change anything, play, and tick off what you actually played.
  4. Over time. Every tune gets even practice. Set a date, a competition say, and
     everything is played at least once in the fortnight before it.
- **The assistant.** One block: ask in plain words to add tunes, build a plan or pause
  a tune; it shows every change before it is saved.
- **On your phone.** One block: add it to your home screen; it works offline and
  catches up when you're back online.
- **Who it's for.** Decided by Connor (11 Dec 2026): no name on it, "made by pipers for
  pipers". Built: "Birl is for solo pipers who want every tune they play to get its share
  of practice, from the tunes they're learning to the ones they're keeping up for the next
  competition. Made by pipers, for pipers."
- **Foot.** The privacy notice, the contact email, "Sign in".
- **Not on it, until Connor says:** a price or the word "free", figures or user counts,
  quotes from pipers, the names of real pipers.
- **Look.** The app's own colours and type (Geist, the navy and gold). Light and dark
  follow the device. One column on a phone; the opening is two columns on a wide
  screen. No sign-in is needed to read any of it.

## Buttons, not links

Decided by Connor (10 Dec 2026): Birl is mostly used on a phone, so nothing a piper taps
is an underlined or coloured text link. Every action is a button, and a second, more
muted button style is allowed. This replaces every "text link", "link in accent" and
"plain underlined link" earlier in this document. The three levels are the planning
session's design:

- **Main.** Filled navy, white text, 52px high. One per screen at most: the thing the
  piper most likely wants ("Start playing", "Save", "Add 34 tunes").
- **Second.** Outlined, 48px high. A real alternative beside or under the main one
  ("Drop something else", "Keep it all", "Archive", "Cancel" in a sheet).
- **Quiet (new).** No outline, a pale tint behind dark text, 44px high, 12px corners,
  medium weight, never underlined. Light: `#E3EAF2` behind `#0E1626`. Dark: `#2A3A52` behind
  `#EEF2F7` (the screen is `#0E1626`, cards `#1E2A3D`). Used for everything that was a
  text link: "Cancel" and "Back" at the top of a screen, "Close", "Undo", "See all",
  "Remove", "Add tunes from a file", "Archive this tune", "Archived (4)", "Swap a
  tune", "Settings" on Progress, and the landing page's "Sign in", "Privacy notice"
  and "Contact". It is as wide as its words where it sat on the left; full width where
  it sat centred under other buttons.
- Touch targets stay at 44px or more. The tab bar and rows that open a tune are not
  links and do not change.
- The one exception: a link inside a sentence of running text, such as inside the
  privacy notice itself, stays a link.
- Drawn on the canvas (10 Dec 2026) across 46 light screens, and on the dark Progress
  and one-at-a-time screens.

## Paying for Birl (ideas, not decided; do not build)

Connor raised two ideas on 10 Dec 2026. Neither is decided and nothing here is a task.

- **A paid version, about £2 a month.** The planning session's suggestion: the assistant
  is the paid feature (a small free allowance, a large paid one), since it is the only
  feature with a running cost. Tonight, the repertoire, logging, data download and
  account deletion stay free.
- **A sponsor line.** Not ad-network adverts: one piping business at a time, arranged by
  Connor, its picture served by Birl itself, with no tracking. Connor named the Piping
  Club (pipingclub.com) as the kind of sponsor he means. Places: the "Done for tonight"
  screen and the foot of the landing page. Never on Tonight or the one-at-a-time
  screen. Always labelled "Sponsored".
- Drawn on the canvas (11 Dec 2026), "Sponsor line (an idea, not decided)": two
  sketches in the Piping Club's colours and typefaces, with its name typed, not its
  logo. Nobody at the Piping Club has been asked.
- Before either: re-run the ICO fee check, and the privacy notice needs a line.

## Still to design

Nothing outstanding for version 1. Connor signed off every section above on 4 Dec
2026, including sign-in.

Not designed yet, by the release that needs it:
- Release 2: designed above.
- Release 3: sign-in is designed above. The privacy notice itself still needs writing.

For later releases: the paywall and the app store release (researched above, not
designed). The AI assistant's screens are designed above and signed off (6 Dec 2026),
apart from the wide-screen side panel, the dark version and the list behind "See all".
