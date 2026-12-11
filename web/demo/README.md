# The landing page's demo

The video on Birl's landing page is made by a script, so it can be made again whenever the app
changes (PLAN.md section 9, "The demo is rebuildable"). `demo.spec.ts` walks the app at phone
size, at a person's pace, on a fresh local stack:

1. The first run, in brief: the five tunes the starter plan needs typed in, then the starter
   plan and a usual length of 30 minutes. The rest of `demo-tunes.txt` is loaded through the
   API behind the scenes, with a few made-up nights before the demo's date.
2. Tonight shortened to 20 minutes, taking the suggested drop; one tune swapped.
3. Two items played, the rest between them skipped; the session-done screen.
4. Repertoire, scrolled; Progress.

It's the same every run: the browser's clock is fixed on Friday 11 December 2026, 19:30 in
London, the engine has no chance in it, and there's no assistant shot (that needs an Anthropic
key and doesn't answer the same way twice).

## Make it

It needs an empty account, so a fresh stack (from the repository's root):

```sh
docker compose down -v && docker compose up -d --build --wait
cd web && npm run demo
```

It writes `public/demo/`:

- `birl-demo.webm` (VP9) and `birl-demo.mp4` (H.264, for browsers that can't play WebM,
  such as older iPhones), both silent, 390 by 844;
- `poster.jpg`, Tonight as it first opens: the still the page shows until play is pressed.

Both videos are made by ffmpeg from Playwright's recording: put it on the path, or set
`FFMPEG`. Without it the run still passes and keeps Playwright's own WebM, which is ten times
the size, and no MP4. A failed run writes nothing.

Settings, as environment variables:

- `BIRL_URL`: the app, if not `http://localhost:3000` (Vite's `http://localhost:5173` against
  an API on 8080 works too).
- `BIRL_BROWSER`: another Chromium to use, such as Edge, where Playwright's isn't installed.
- `BIRL_DEMO_SHOTS`: a folder for a screenshot at each shot, to check the run without
  watching it.

CI runs it on every pull request, so it can't fall behind the app. New video files are
committed only when asked for (a release, or Connor says so): look at the video first.

## The tunes

`demo-tunes.txt` is the 29 well-known tunes Connor approved for the demo (10 Dec 2026), and
agreed can be public. Under each `## heading` (the app's type name, as Repertoire shows it),
one tune a line. They're tune titles, not anyone's practice log; the nights the demo logs are
made up.
