import { expect, test } from '@playwright/test'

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
  await page.getByRole('button', { name: 'Start playing' }).click()

  // Playing: each item played in turn.
  for (let item = 0; item < 3; item++) {
    await expect(page.getByRole('region', { name: 'Now playing' })).toBeVisible()
    await page.getByRole('button', { name: 'Played', exact: true }).click()
  }

  // Done for tonight: everything logged, and tonight counts towards the streak.
  await expect(page.getByRole('heading', { name: 'Done for tonight' })).toBeVisible()
  await expect(page.getByText('7 of 7')).toBeVisible()
  await expect(page.locator('.streak-figures .big-figure').first()).toHaveText('1')
  await page.getByRole('button', { name: 'Done', exact: true }).click()

  // Progress shows the night, and Repertoire the plays.
  await page.getByRole('button', { name: 'Progress' }).click()
  await expect(page.locator('.streak-figures .big-figure').first()).toHaveText('1')
  await page.getByRole('button', { name: 'Repertoire' }).click()
  await expect(page.getByRole('button', { name: /Reel A\s*1, today/ })).toBeVisible()
})
