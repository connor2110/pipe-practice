import { expect, test, type Page } from '@playwright/test'

// The tests share one database and run in order: the second builds on the first night.
test.describe.configure({ mode: 'serial' })

// A new piper's first night, through the real app, API and database (made-up tunes).
test('first run, then tonight\'s session played through, then the streak', async ({ page }) => {
  await page.goto('/')

  // First run, step 1: add tunes.
  await expect(page.getByRole('heading', { name: 'Add your tunes' })).toBeVisible()
  const tunes: [string, string][] = [
    ['3/4 march', '3/4 March A'], ['3/4 march', '3/4 March B'], ['3/4 march', '3/4 March C'],
    ['2/4 march', '2/4 March A'], ['Strathspey', 'Strathspey A'], ['Reel', 'Reel A'],
    ['Piobaireachd', 'Piobaireachd A'],
  ]
  for (const [type, name] of tunes) {
    await page.getByRole('button', { name: type, exact: true }).click()
    await page.getByRole('combobox', { name: 'Name' }).fill(name)
    await page.getByRole('button', { name: 'Add', exact: true }).click()
    await expect(page.locator('.tune-row .tune-name', { hasText: name })).toBeVisible()
  }
  await page.getByRole('button', { name: 'Next' }).click()

  // Step 2: a starter plan.
  await page.getByRole('radio', { name: 'MSRs and a piobaireachd', exact: true }).check()
  await page.getByRole('button', { name: 'Next' }).click()

  // Step 3: the usual length.
  await page.getByRole('button', { name: '30 min' }).click()
  await page.getByRole('button', { name: "Make tonight's session" }).click()

  // Tonight: three 3/4 marches, an MSR and the piobaireachd.
  await expect(page.getByRole('heading', { name: 'Tonight' })).toBeVisible()
  await expect(page.getByText('MSRs and a piobaireachd')).toBeVisible()
  await expect(page.getByText('Piobaireachd A')).toBeVisible()
  // A thin rest line between items (2:00, as Settings starts).
  await expect(page.getByText('Rest 2:00').first()).toBeVisible()
  await page.getByRole('button', { name: 'Start playing' }).click()

  // Playing: each item played in turn, with the usual 2-minute rest between them, skipped.
  for (let item = 0; item < 3; item++) {
    if (item > 0) await skipRest(page)
    await expect(page.getByRole('region', { name: 'Now playing' })).toBeVisible()
    await page.getByRole('button', { name: 'Played', exact: true }).click()
  }

  // Done for tonight: everything logged, and tonight counts towards the streak.
  await expect(page.getByRole('heading', { name: 'Done for tonight' })).toBeVisible()
  await expect(page.getByText('7 of 7')).toBeVisible()
  await expect(page.locator('.streak-figures .big-figure').first()).toHaveText('1')
  // The three figures sit side by side across the phone, and none breaks over two lines.
  const figures = await page.locator('.done-figures .big-figure').evaluateAll((spans) => spans.map((span) => {
    const box = span.getBoundingClientRect()
    return { top: Math.round(box.top), lines: Math.round(box.height / parseFloat(getComputedStyle(span).lineHeight)) }
  }))
  expect(figures).toHaveLength(3)
  expect(new Set(figures.map((f) => f.top)).size).toBe(1)
  expect(figures.every((f) => f.lines === 1)).toBe(true)
  await page.getByRole('button', { name: 'Done', exact: true }).click()

  // Progress shows the night, and Repertoire the plays.
  await page.getByRole('button', { name: 'Progress' }).click()
  await expect(page.locator('.streak-figures .big-figure').first()).toHaveText('1')
  await page.getByRole('button', { name: 'Repertoire' }).click()
  await expect(page.getByRole('button', { name: /Reel A\s*1, today/ })).toBeVisible()
})

// Release 2's Advanced, through the real app, API and database, after the first night: Settings
// keeps Advanced and Tune keys, a tune keeps its key, a plan takes a warm-up, and the warm-up comes
// up in another session tonight without being logged.
test('Advanced: tune keys kept, a warm-up in the plan, played but not logged', async ({ page }) => {
  await page.goto('/')

  // Settings, from Progress: Advanced, then Tune keys under it.
  await page.getByRole('button', { name: 'Progress' }).click()
  await page.getByRole('button', { name: 'Settings' }).first().click()
  await page.getByRole('switch', { name: 'Advanced' }).check()
  await page.getByRole('switch', { name: 'Tune keys' }).check()
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByRole('status')).toHaveText('Saved.')

  // A key on a tune, kept when it's opened again.
  await page.getByRole('button', { name: 'Repertoire' }).click()
  await page.getByRole('button', { name: /3\/4 March C/ }).click()
  await page.getByRole('group', { name: 'Key' }).getByRole('button', { name: 'D', exact: true }).click()
  await page.getByRole('button', { name: 'Save' }).click()
  await page.getByRole('button', { name: /3\/4 March C/ }).click()
  await expect(page.getByRole('group', { name: 'Key' }).getByRole('button', { name: 'D', exact: true }))
    .toHaveAttribute('aria-pressed', 'true')
  await page.getByRole('button', { name: 'Back to Repertoire' }).click()

  // A five-minute warm-up added to the plan.
  await page.getByRole('button', { name: 'Plans' }).click()
  const plan = page.getByRole('region', { name: 'MSRs and a piobaireachd' })
  await plan.getByRole('button', { name: 'Add block' }).click()
  const timed = page.getByRole('dialog', { name: 'Add a block' }).getByRole('region', { name: 'A timed block' })
  await timed.getByRole('textbox', { name: 'Name' }).fill('Doublings')
  await timed.getByRole('button', { name: 'Add Doublings, 5 min' }).click()
  await expect(plan.getByText('5 min, not logged')).toBeVisible()
  // Saved before Tonight is asked for it: clicking on at once raced the save (main's CI, 11 Dec).
  const saved = page.waitForResponse((response) => response.request().method() === 'PUT'
    && new URL(response.url()).pathname.startsWith('/api/session-plans/'))
  await page.getByRole('button', { name: 'Save' }).click()
  expect((await saved).status()).toBe(200)

  // Another session tonight: the warm-up is in it, skipped, and the rest played.
  await page.getByRole('button', { name: 'Tonight' }).click()
  await page.getByRole('button', { name: 'Play another session' }).click()
  await expect(page.getByText('Doublings').first()).toBeVisible()
  await page.getByRole('button', { name: 'Start playing' }).click()
  // The warm-up is wherever the plan put it: skip it when it comes, play everything else.
  for (let item = 0; item < 4; item++) {
    if (item > 0) await skipRest(page)
    const now = page.getByRole('region', { name: 'Now playing' })
    await expect(now).toBeVisible()
    if (await now.getByRole('timer').count() > 0) {
      await page.getByRole('button', { name: 'Skip', exact: true }).click()
    } else {
      await page.getByRole('button', { name: 'Played', exact: true }).click()
    }
  }

  await expect(page.getByRole('heading', { name: 'Done for tonight' })).toBeVisible()
  await expect(page.getByText('7 of 7')).toBeVisible()
  await expect(page.getByRole('listitem', { name: 'Doublings: skipped, not logged' })).toBeVisible()
})

// Builder note 60: on the Account tab no two buttons overlap or sit closer than 8px. The stack runs
// without sign-in, so the account (signed in, with tune lists shared) is a made-up answer.
test('the Account tab: one button a row, none touching', async ({ page }) => {
  await page.route('**/api/account', (route) => route.fulfill({ json: {
    signInRequired: true, providers: ['google'], signedIn: true, provider: 'GOOGLE', email: 'made-up@example.com',
    name: 'Made-up Piper', id: 1, admin: false } }))
  await page.route('**/api/assistant', (route) => route.fulfill({ json: {
    enabled: true, sharedLists: 2, allowance: { used: 0, limit: 100, left: 100, startsAgain: '2027-01-01' } } }))
  await page.goto('/')
  await page.getByRole('button', { name: 'Progress' }).click()
  await page.getByRole('button', { name: 'Settings' }).first().click()
  await page.getByRole('tab', { name: 'Account' }).click()

  const panel = page.getByRole('tabpanel', { name: 'Account' })
  await expect(panel.getByRole('button', { name: 'Delete my account' })).toBeVisible()
  await expect(panel.getByRole('button', { name: /Delete the tune lists I've shared/ })).toBeVisible()
  const boxes = await panel.locator('a, button').evaluateAll((all) => all
    .filter((one) => (one as HTMLElement).offsetParent !== null)
    .map((one) => {
      const box = one.getBoundingClientRect()
      return { name: one.getAttribute('aria-label') ?? one.textContent ?? '', left: box.left, right: box.right,
        top: box.top, bottom: box.bottom }
    }))
  expect(boxes.length).toBeGreaterThanOrEqual(6)
  for (let i = 0; i < boxes.length; i++) {
    for (let j = i + 1; j < boxes.length; j++) {
      const a = boxes[i]
      const b = boxes[j]
      // The space between two boxes: how far apart they are on whichever axis separates them.
      const gap = Math.max(b.left - a.right, a.left - b.right, b.top - a.bottom, a.top - b.bottom)
      expect(gap, `${a.name} and ${b.name}`).toBeGreaterThanOrEqual(8)
    }
  }
})

/** Between items, the rest from Settings (2:00 unless changed): it shows, and "Skip rest" moves on. */
async function skipRest(page: Page) {
  const rest = page.getByRole('region', { name: 'Rest' })
  await expect(rest.getByRole('timer')).toBeVisible()
  await page.getByRole('button', { name: 'Skip rest' }).click()
}
