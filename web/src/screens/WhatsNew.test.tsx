import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { forgetThePhonesCopy } from '../phonesCopy'
import { markSeen, SEEN_KEY, unseen, WHATS_NEW, type WhatsNewEntry } from '../whats-new'
import { InstalledBlocks } from './Installed'
import { WhatsNew } from './WhatsNew'

// Builder note 59: "New in Birl" on Tonight once a version brings an entry this phone hasn't seen;
// the list of every entry; what's been seen kept on the phone alone.

const older: WhatsNewEntry = { id: 'older', date: '2026-12-01', text: 'An older change.' }
const newer: WhatsNewEntry = { id: 'newer', date: '2026-12-10', text: 'A newer change.' }

/** The list's entry at this place (from the end, given a negative place). */
function entry(place: number): WhatsNewEntry {
  const found = WHATS_NEW.at(place)
  if (found === undefined) throw new Error(`No entry ${place}`)
  return found
}

test('the list is newest first, each with a date and one plain sentence, no version or PR numbers', () => {
  const dates = WHATS_NEW.map((entry) => entry.date)
  expect(dates).toEqual([...dates].sort().reverse())
  expect(new Set(WHATS_NEW.map((entry) => entry.id)).size).toBe(WHATS_NEW.length)
  for (const entry of WHATS_NEW) {
    expect(entry.date).toMatch(/^\d{4}-\d{2}-\d{2}$/)
    expect(entry.text).toMatch(/^[A-Z].*\.$/)
    expect(entry.text).not.toMatch(/#\d|\bPR\b|\bv\d|version \d/i)
  }
})

test("a piper's first time on a phone sees nothing, and starts at the newest", () => {
  expect(unseen([newer, older])).toBeNull()
  expect(localStorage.getItem(SEEN_KEY)).toBe('newer')
})

test('an entry this phone hasn\'t seen is shown on Tonight; OK hides it for good', async () => {
  localStorage.setItem(SEEN_KEY, entry(1).id)
  const { unmount } = render(<InstalledBlocks />)

  const block = screen.getByRole('region', { name: 'New in Birl' })
  expect(block).toHaveTextContent(entry(0).text)
  await userEvent.click(screen.getByRole('button', { name: 'OK' }))
  expect(screen.queryByRole('region', { name: 'New in Birl' })).not.toBeInTheDocument()

  unmount()
  render(<InstalledBlocks />)
  expect(screen.queryByRole('region', { name: 'New in Birl' })).not.toBeInTheDocument()
})

test('only the newest is shown, however many were missed', () => {
  localStorage.setItem(SEEN_KEY, entry(-1).id)
  render(<InstalledBlocks />)
  const block = screen.getByRole('region', { name: 'New in Birl' })
  expect(block).toHaveTextContent(entry(0).text)
  expect(block).not.toHaveTextContent(entry(1).text)
})

test('"See what\'s new" opens the list and counts as seen', async () => {
  localStorage.setItem(SEEN_KEY, 'something older')
  const assign = vi.fn()
  vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, assign })
  render(<InstalledBlocks />)

  await userEvent.click(screen.getByRole('button', { name: "See what's new" }))
  expect(assign).toHaveBeenCalledWith('/whats-new')
  expect(localStorage.getItem(SEEN_KEY)).toBe(entry(0).id)
  vi.restoreAllMocks()
})

test('the list marks the newest "New" until seen, and opening it counts as seeing it', () => {
  localStorage.setItem(SEEN_KEY, 'older')
  const { unmount } = render(<WhatsNew entries={[newer, older]} />)

  const items = screen.getAllByRole('listitem')
  expect(items.map((item) => item.textContent)).toEqual([
    'Thursday 10 DecemberNewA newer change.',
    'Tuesday 1 DecemberAn older change.',
  ])
  expect(screen.getByText(/^Version /)).toBeInTheDocument()
  expect(localStorage.getItem(SEEN_KEY)).toBe('newer')

  unmount()
  render(<WhatsNew entries={[newer, older]} />)
  expect(screen.queryByText('New')).not.toBeInTheDocument()
})

test('signing out leaves what this phone has seen', () => {
  markSeen([newer])
  localStorage.setItem('birl.finished', '3')
  forgetThePhonesCopy()
  expect(localStorage.getItem(SEEN_KEY)).toBe('newer')
  expect(localStorage.getItem('birl.finished')).toBeNull()
})
