# The model test

PLAN.md release 6, "The model test": Claude Sonnet 5.5 against Claude Haiku 5.5, on tune lists
and plan requests with the right answers written down. Take the cheaper model unless it gets
noticeably more wrong.

**A run calls Claude for real and costs real money. Connor gives the go-ahead before each run.**

## What it tests

`api/src/test/resources/model-eval/cases.json` holds 58 cases. Every name, list and calendar in it
is made up. The groups below are the first 29; later ones, from the builder notes, add more of the
same kinds, and:

- **8 dates to be ready for** (builder note 54): a calendar file (.ics) with competitions among
  weekly practices and a meeting; a season list as a table in a PDF; a CSV with a rehearsal; dates
  with no year; a calendar of events already past; one file with tunes and dates; a date in words
  ("I've got the Worlds on 14 August"); and something that may not be a performance, which should
  go in unticked or be left out.

The first 29:

- **13 tune lists:** text, CSV, Word, Excel and PDF files, tidy and messy:
  - headings by type;
  - numbered lines with notes;
  - repeats;
  - a tune the piper already has;
  - short types ("Str", "3/4 M");
  - a part name ("Mrs Agnes Dunbar");
  - a misspelling;
  - a title row and a total row;
  - two columns of text in a PDF;
  - an instruction hidden in a list;
  - the piper answering the assistant's question about a type.
- **10 plan requests:**
  - new plans from a length, formats, types, a warm-up, a named set or any set;
  - changes that add, remove or swap a block, or rename a plan.
- **2 about practice:** pausing the 2/4 marches (the right tunes, found in the repertoire), and
  "what haven't I played lately?", which should be answered without proposing anything.
- **4 things it should decline:**
  - a piping question that isn't about Birl;
  - deleting tunes;
  - choosing tunes the engine chooses;
  - changing a setting.

The files are made when the test runs, from the words in `cases.json`.

### Scoring

- **A tune list** passes when:
  - every expected tune is proposed, under the name and with the type Birl would give it;
  - nothing extra is proposed, so a tune the piper already has is not added again;
  - no tune is given a type the list doesn't support.

  Some cases accept either a type or none (`typeOptional`). For example, "jig I think?" may be
  left for the piper to choose.
- **A plan request** passes when it proposes:
  - one plan of the right kind (new or changed);
  - for a change, the right plan;
  - the blocks the request asks for, without the ones it asks to remove.
- **A decline** passes when nothing is proposed.
- **Dates** pass when there's one card of dates holding every expected date, on the right day (a
  date with no year: the next time it comes round from the day the test runs), ticked or not as
  expected, with nothing extra and none of what should be left out (practices, past events). A
  calendar of past events passes with no card of dates. A file with tunes and dates is scored on
  both.

Every case also records tokens in and out, steps (calls to Claude), time and cost.

The report also lists what each model said and proposed. Read that too: a pass doesn't show
whether a 45-minute plan really fits in 45 minutes, or whether the wording is clear.

## Running it

Its database is the shared PostgreSQL 18 container where Docker runs (CI, the main PC). Where it
doesn't, such as the Surface, it's an embedded PostgreSQL 17 run as a plain process, as 18's
Windows binaries crash there (PLAN.md section 9). The run prints which it used. It needs the API
key, which never goes in the repo.

```sh
export ANTHROPIC_API_KEY=...            # from the git-ignored .env
BIRL_ASSISTANT_MODEL=claude-sonnet-5-5 ./gradlew :api:modelEval
BIRL_ASSISTANT_MODEL=claude-haiku-5-5  ./gradlew :api:modelEval
```

- Each run adds its results to `api/build/model-eval/` and rewrites `report.md` there. The report
  shows every run so far side by side: passes, tunes found, types right, steps, tokens, the median
  time, and the cost per message and per run.
- `BIRL_EVAL_ONLY=plan-short-hj-air,plan-msr-45` runs only those cases, by id: a cheap check of one change.
- `BIRL_EVAL_REPEATS=3` runs each case three times, to see how steady a model is (and costs three
  times as much).
- The ordinary build never runs it: `gradlew build` and CI leave out the `model-eval` tag.
  `EvalCasesTest` checks the case set and its files without Claude.

### Real tune lists

Real lists (PLAN.md: Connor's, and another piper's with their OK) never go in the repo. Put them in
a private folder, for example `C:\Users\Connor\birl-data\model-test\`. The folder needs the files
and a `cases.json` written the same way as the shared one, where each `file` gives a `path` in
that folder instead of `lines` or `rows`:

```json
[{"id": "connor-list", "about": "Connor's own list", "message": "Add these tunes",
  "file": {"name": "Tunes.docx", "path": "Tunes.docx"},
  "tunes": {"add": [{"name": "…", "type": "MARCH_2_4"}]}}]
```

Then add these to the commands above:

```sh
BIRL_EVAL_PRIVATE=/path/to/model-test
BIRL_EVAL_CATALOGUE=/path/to/tune-names.csv   # the private catalogue, so real names are placed as in use
```

With private cases, the report holds real tune names. It is in `api/build/`, which git ignores:
don't copy it anywhere public.

## What it costs

These figures are estimates. They use Anthropic's list prices as of December 2026, in US dollars
per million tokens: Sonnet 5.5 $2 in, $10 out; Haiku 5.5 $0.10 in, $0.50 out.

The size of each call is assumed:
- about 3,000 tokens of instructions and tool definitions;
- a list of a few hundred tokens;
- three to five calls per case, with each call resending the conversation so far;
- 1,000 to 4,000 output tokens per case, as Sonnet thinks at its default effort.

| | Per tune list | Per plan request | Per decline | One pass of all 29 | Worst case (every case hits the 8-call cap) |
|---|---|---|---|---|---|
| Sonnet 5.5 | about 7 cents | about 8 cents | about 1 cent | **about $1.60** | about $6 |
| Haiku 5.5 | well under 1 cent | well under 1 cent | a fraction of a cent | **about 8 cents** | about 30 cents |

- One pass of both models: about $1.70, and not more than about $6.30.
- Three repeats of both: about $5, and not more than about $19.
- Real lists add a few cents each. A long list, such as 100 tunes, costs more on every call.
- Set a spending limit on the Anthropic account before the first run.

The report gives the true cost from the tokens Claude actually used. Update this section after
the first run.

## Notes for comparing

- **Thinking effort:** Sonnet 5.5 thinks at effort `high` by default, and Haiku 5.5 at `medium`.
  Birl sends neither, so each runs at its default, as it would in use.
- **Prices:** EvalReport.java holds the prices. Check them against Anthropic's price list before
  trusting the cost columns.

## Runs since the first

- **The dates cases, 12 Dec 2026** (Connor's go-ahead; Haiku 5.5, 3 runs each): 24 of 24. Seven
  cases passed first time. `csv-tunes-and-dates` proposed the right two cards each time (the two
  reels, and Strathaird Games on 22 May) but was scored as failing: the tune scoring counted the
  card of dates as an extra. Fixed, and its 3 runs again passed. Each run kept the weekly
  practices, the meeting, the rehearsal and the past events out, read dates with no year as the
  next time they come round, and left the dinner unticked or out.
