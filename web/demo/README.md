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

The browser's clock is fixed on Friday 11 December 2026, 19:30 in London, and the engine has
no chance in it, so without the assistant it's the same every run.

## The assistant's shots

With `BIRL_DEMO_ASSISTANT=1` (what the landing page's video is made with), the AI is shown too:

- In step 1, the piper's list ("My tunes.txt", the demo tunes under plain headings) goes in
  through "Add tunes from a file": the assistant reads it, the preview is scrolled through,
  and all of it is added. The run checks every tune arrived with its type, so what follows is
  as it would be without the assistant.
- After Repertoire, a plan asked for in a sentence ("a 10 minute plan called Short night: an
  MSR and a hornpipe and jig"), shown and saved.

It needs the real assistant: the API started with `ANTHROPIC_API_KEY`. Each run costs a little
and the assistant's words differ a little each time, so look at a recording before committing
it. The waits for it are sped up in the video to about two seconds each. CI runs without it.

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
