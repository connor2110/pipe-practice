import { execFileSync } from 'node:child_process'
import { mkdirSync, readFileSync, renameSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

// The landing page's demo (PLAN.md section 9, "The demo is rebuildable"): an empty account on a
// fresh stack, the demo tunes, a few made-up nights, then the shots at a person's pace. The same
// every run: a fixed date, the engine has no chance in it, and no assistant unless asked for.
// Writes public/demo/: birl-demo.webm and birl-demo.mp4 (made small by ffmpeg, when it's on the
// path), and poster.jpg, Tonight as it first opens. Nothing is written unless the run passes.

const here = dirname(fileURLToPath(import.meta.url))
const out = join(here, '..', 'public', 'demo')
// A Friday evening in December: the date every run is made on.
const NOW = new Date('2026-12-11T19:30:00Z')
const DAY = 24 * 60 * 60 * 1000
// With BIRL_DEMO_ASSISTANT=1, the assistant's shots too (Connor, 11 Dec 2026): the first run's
// tunes from a file, and a plan asked for in a sentence. They need the API to have the real
// assistant (ANTHROPIC_API_KEY), cost a little each run, and aren't word for word the same twice.
const assistant = process.env.BIRL_DEMO_ASSISTANT === '1'

interface TuneType { type: string, name: string }
interface Tune { id: number, name: string, type: string }

/** The demo tunes from demo-tunes.txt: under each "## type" heading, one name a line. */
function demoTunes(types: TuneType[]): { name: string, type: string }[] {
  const byName = new Map(types.map((t) => [t.name.toLowerCase(), t.type]))
  const tunes: { name: string, type: string }[] = []
  let type: string | undefined
  for (const raw of readFileSync(join(here, 'demo-tunes.txt'), 'utf8').split('\n')) {
    const line = raw.trim()
    if (line === '' || (line.startsWith('#') && !line.startsWith('## '))) continue
    if (line.startsWith('## ')) {
      type = byName.get(line.slice(3).toLowerCase())
      if (!type) throw new Error(`demo-tunes.txt: no tune type "${line.slice(3)}"`)
    } else {
      if (!type) throw new Error(`demo-tunes.txt: "${line}" is under no heading`)
      tunes.push({ name: line, type })
    }
  }
  return tunes
}

async function addTune(api: APIRequestContext, tune: { name: string, type: string }): Promise<void> {
  const body: Record<string, string> = { ...tune }
  if (tune.type === 'PIOBAIREACHD') body.piobaireachdLength = 'MEDIUM'
  expect((await api.post('/api/tunes', { data: body })).ok()).toBeTruthy()
}

/**
 * Made-up nights before the demo's date, so Tonight has something to balance and Progress isn't
 * empty. `tunes` is in demo-tunes.txt's order, whatever order they were added in.
 */
async function logPastNights(api: APIRequestContext, tunes: Tune[]): Promise<void> {
  // Days back from the demo's date, and which tunes (by place in the list) were played each night.
  const nights: [number, number[]][] = [
    [12, [0, 4, 8, 12]], [10, [1, 5, 9, 16]], [9, [2, 6, 10, 20, 26]], [7, [3, 7, 11, 13]],
    [5, [14, 17, 21, 24]], [4, [0, 5, 10, 18, 27]], [3, [15, 19, 22]], [2, [1, 6, 11, 23, 25]], [1, [2, 7, 9, 28]],
  ]
  for (const [back, picks] of nights) {
    const date = new Date(NOW.getTime() - back * DAY).toISOString().slice(0, 10)
    const items = picks.filter((i) => i < tunes.length).map((i) => ({ tunes: [{ tuneId: tunes[i].id, played: true }] }))
    expect((await api.post('/api/sessions', { data: { date, lengthMinutes: 30, items } })).ok()).toBeTruthy()
  }
}

/** The account's tunes in demo-tunes.txt's order, each with the type the list gives it. */
async function accountTunes(api: APIRequestContext, all: { name: string, type: string }[]): Promise<Tune[]> {
  const kept: Tune[] = await (await api.get('/api/tunes')).json()
  const byName = new Map(kept.map((t) => [t.name.toLowerCase(), t]))
  return all.map((tune) => {
    const found = byName.get(tune.name.toLowerCase())
    expect(found, `the account has "${tune.name}"`).toBeDefined()
    expect(found?.type, `"${tune.name}" is a ${tune.type}`).toBe(tune.type)
    return found as Tune
  })
}

/** The demo tunes as a piper's own list might be typed: a heading for each type, then its tunes. */
function tuneListFile(all: { name: string, type: string }[], types: TuneType[]): string {
  const plural = (name: string) => name === 'piobaireachd' ? name : name.endsWith('ch') ? `${name}es` : `${name}s`
  const lines = ['My tunes']
  for (const type of types) {
    const ofType = all.filter((t) => t.type === type.type)
    if (ofType.length === 0) continue
    const heading = plural(type.name)
    lines.push('', heading.charAt(0).toUpperCase() + heading.slice(1), ...ofType.map((t) => t.name))
  }
  return lines.join('\n') + '\n'
}

/** A pause long enough to read what's on screen. */
const read = (page: Page, ms = 1800) => page.waitForTimeout(ms)

async function tap(page: Page, name: string | RegExp, after = 1400): Promise<void> {
  await page.getByRole('button', { name, exact: typeof name === 'string' }).click()
  await read(page, after)
}

const shots = process.env.BIRL_DEMO_SHOTS
let shot = 0
async function look(page: Page): Promise<void> {
  if (shots) await page.screenshot({ path: join(shots, `shot-${String(shot++).padStart(2, '0')}.png`) })
}

let poster: Buffer | undefined

// The waits for the assistant, in seconds into the video: shown sped up to about two seconds
// each, so the video shows it working without a long stare at "Still working…".
let started = 0
const waits: [number, number][] = []
async function waitingFor(work: () => Promise<void>): Promise<void> {
  const from = (Date.now() - started) / 1000
  await work()
  waits.push([from, (Date.now() - started) / 1000])
}
const SHOWN_WAIT = 2

/** An ffmpeg filter that plays the video as it is, but each wait sped up to SHOWN_WAIT seconds. */
function speedUpWaits(): string {
  const parts: string[] = []
  let at = 0
  for (const [from, to] of waits) {
    if (to - from <= SHOWN_WAIT) continue
    parts.push(`trim=start=${at}:end=${from},setpts=PTS-STARTPTS`)
    parts.push(`trim=start=${from}:end=${to},setpts=(PTS-STARTPTS)*${(SHOWN_WAIT / (to - from)).toFixed(4)}`)
    at = to
  }
  parts.push(`trim=start=${at},setpts=PTS-STARTPTS`)
  const split = `[0:v]split=${parts.length}${parts.map((_, i) => `[s${i}]`).join('')}`
  return [split, ...parts.map((part, i) => `[s${i}]${part}[p${i}]`),
    `${parts.map((_, i) => `[p${i}]`).join('')}concat=n=${parts.length}:v=1:a=0[v]`].join(';')
}

test('the landing page demo', async ({ page, request }) => {
  // The video starts with the page, just before this.
  started = Date.now()
  const types: TuneType[] = await (await request.get('/api/tune-types')).json()
  expect((await (await request.get('/api/tunes')).json()) as Tune[], 'the demo starts from an empty account').toEqual([])
  const all = demoTunes(types)
  await page.clock.install({ time: NOW })

  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Add your tunes' })).toBeVisible()
  await read(page, 1500)
  if (assistant) {
    // First run: the piper's own list, read by the assistant, its preview, and all of it added.
    const file = join(test.info().outputDir, 'My tunes.txt')
    mkdirSync(test.info().outputDir, { recursive: true })
    writeFileSync(file, tuneListFile(all, types))
    const button = page.getByRole('button', { name: 'Add tunes from a file' })
    await expect(button, 'the assistant is on (ANTHROPIC_API_KEY on the API)').toBeVisible()
    const chooser = page.waitForEvent('filechooser')
    await button.click()
    await (await chooser).setFiles(file)
    const panel = page.getByRole('dialog', { name: 'Assistant' })
    const add = panel.getByRole('button', { name: /^Add \d+ tunes$/ })
    await read(page, 800)
    await waitingFor(() => expect(add).toBeVisible({ timeout: 120_000 }))
    await read(page, 1200)
    await look(page)
    // The preview, scrolled through, so the list it found can be seen.
    await page.mouse.move(195, 400)
    for (let i = 0; i < 6; i++) {
      await page.mouse.wheel(0, 140)
      await read(page, 250)
    }
    await read(page, 1200)
    await add.click()
    await expect(panel.getByText(/^Added \d+ tunes/)).toBeVisible({ timeout: 60_000 })
    await read(page, 2000)
    await panel.getByRole('button', { name: 'Close' }).click()
    await read(page, 1500)
  } else {
    // First run, in brief: the five tunes the starter plan needs, typed in; the rest arrive behind
    // the scenes (the first run's own list only knows what's typed, so these five are what step 2
    // goes by).
    const typed = ['MARCH_2_4', 'MARCH_3_4', 'STRATHSPEY', 'REEL', 'PIOBAIREACHD'].map((type) => {
      const tune = all.find((t) => t.type === type)
      if (!tune) throw new Error(`demo-tunes.txt needs a tune of type ${type}`)
      return tune
    })
    for (const tune of typed) {
      const label = types.find((t) => t.type === tune.type)?.name ?? tune.type
      await page.getByRole('button', { name: new RegExp(`^${label}$`, 'i') }).click()
      await read(page, 400)
      await page.getByRole('combobox', { name: 'Name' }).pressSequentially(tune.name, { delay: 45 })
      await read(page, 300)
      await tap(page, 'Add', 700)
    }
    for (const tune of all.filter((t) => !typed.includes(t))) await addTune(request, tune)
  }
  await look(page)
  // The same tunes, with the same types, either way: what follows doesn't depend on the assistant.
  await logPastNights(request, await accountTunes(request, all))
  await tap(page, 'Next', 1500)
  await look(page)
  await page.getByRole('radio', { name: 'MSRs and a piobaireachd', exact: true }).check()
  await read(page, 1500)
  await tap(page, 'Next', 1200)
  await tap(page, '30 min', 1000)
  await tap(page, "Make tonight's session", 0)
  // The poster: Tonight once it's drawn, not its loader.
  await expect(page.getByRole('button', { name: 'Start playing', exact: true })).toBeVisible()
  await read(page, 400)
  poster = await page.screenshot({ type: 'jpeg', quality: 80 })
  await read(page, 3000)
  await look(page)

  // Tonight, shortened to 20 minutes, taking what it suggests to drop.
  await tap(page, '30:00', 1200)
  await look(page)
  await tap(page, '20 min', 3000)
  await tap(page, /^Drop (?!something else)/, 2200)

  // One tune swapped for another of its type: the MSR's reel.
  await page.getByRole('button', { name: /^Swap / }).nth(2).click()
  await read(page, 1800)
  await page.locator('.tune-row.row-button').first().click()
  await read(page, 2200)

  // Playing: two items ticked off, the rest between them skipped, then done for tonight.
  await tap(page, 'Start playing', 2500)
  await tap(page, 'Played', 1800)
  await tap(page, 'Skip rest', 1800)
  await look(page)
  await tap(page, 'Played', 2500)
  await look(page)
  // Done for tonight's three figures side by side at 390px, none over two lines (#140, #141).
  const figures = await page.locator('.done-figures .big-figure').evaluateAll((spans) => spans.map((span) => {
    const box = span.getBoundingClientRect()
    return { top: Math.round(box.top), lines: Math.round(box.height / parseFloat(getComputedStyle(span).lineHeight)) }
  }))
  expect(figures).toHaveLength(3)
  expect(new Set(figures.map((f) => f.top)).size).toBe(1)
  expect(figures.every((f) => f.lines === 1)).toBe(true)
  await tap(page, 'Done', 2500)

  // Repertoire, scrolled through slowly; then Progress.
  await page.getByRole('button', { name: 'Repertoire', exact: true }).click()
  await read(page, 2000)
  await page.mouse.move(195, 500)
  for (let i = 0; i < 8; i++) {
    await page.mouse.wheel(0, 120)
    await read(page, 180)
  }
  await read(page, 1500)
  await look(page)

  if (assistant) {
    // The assistant builds a plan from a sentence; the piper sees it and saves it.
    await tap(page, 'Assistant', 1300)
    await page.getByLabel('Message').click()
    await page.keyboard.type('Make me a 10 minute plan called Short night: an MSR and a hornpipe and jig.', { delay: 35 })
    await read(page, 600)
    await tap(page, 'Send', 800)
    const save = page.getByRole('button', { name: /^Save / })
    await waitingFor(() => expect(save).toBeVisible({ timeout: 90_000 }))
    await read(page, 4500)
    await look(page)
    await save.click()
    await expect(page.getByText(/^Saved /).first()).toBeVisible({ timeout: 15_000 })
    await read(page, 3000)
    await page.getByRole('dialog', { name: 'Assistant' }).getByRole('button', { name: 'Close' }).click()
    await read(page, 1000)
  }

  await page.getByRole('button', { name: 'Progress', exact: true }).click()
  await read(page, 3500)
  await look(page)
})

test.afterEach(async ({ page }, info) => {
  const video = page.video()
  await page.close()
  if (!video || !poster || info.status !== 'passed') return
  mkdirSync(out, { recursive: true })
  const raw = join(info.outputDir, 'raw.webm')
  await video.saveAs(raw)
  writeFileSync(join(out, 'poster.jpg'), poster)
  const webm = join(out, 'birl-demo.webm')
  const mp4 = join(out, 'birl-demo.mp4')
  const ffmpeg = process.env.FFMPEG ?? 'ffmpeg'
  const filter = ['-filter_complex', speedUpWaits(), '-map', '[v]']
  try {
    // VP9 a tenth of Playwright's size; H.264 for the browsers that can't play WebM (older
    // iPhones), with faststart so it plays as it loads. Silent: there's no sound to keep.
    execFileSync(ffmpeg, ['-y', '-loglevel', 'error', '-i', raw, ...filter, '-c:v', 'libvpx-vp9', '-crf', '40',
      '-b:v', '0', '-row-mt', '1', '-an', webm])
    execFileSync(ffmpeg, ['-y', '-loglevel', 'error', '-i', raw, ...filter, '-c:v', 'libx264', '-pix_fmt', 'yuv420p',
      '-crf', '28', '-preset', 'slow', '-movflags', '+faststart', '-an', mp4])
  } catch (e) {
    console.log(`ffmpeg didn't run (${(e as Error).message.split('\n')[0]}): Playwright's own WebM is kept, and no MP4. `
      + 'Put ffmpeg on the path, or set FFMPEG.')
    rmSync(mp4, { force: true })
    renameSync(raw, webm)
  }
})
