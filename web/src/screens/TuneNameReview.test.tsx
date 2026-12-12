import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { UnlistedName } from '../api'
import { Settings } from './Settings'
import { TuneNameReview } from './TuneNameReview'

// Made-up names pipers added.
let unlisted: UnlistedName[]
let writes: string[]

let admin = true

beforeEach(() => {
  admin = true
  unlisted = [
    { name: 'Made-up Farewel', type: 'MARCH_2_4', times: 3, lastAdded: '2026-12-04', alsoTyped: ['Made-up Farewel, The'] },
    { name: 'Not A Tune', type: 'JIG_6_8', times: 1, lastAdded: '2026-12-05' },
  ]
  writes = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (method !== 'GET') {
      writes.push(`${method} ${path} ${String(init?.body)}`)
      const body = JSON.parse(String(init?.body)) as { name: string; type: string }
      if (method === 'DELETE') unlisted = unlisted.filter((row) => row.name !== body.name || row.type !== body.type)
      return new Response(null, { status: method === 'POST' ? 201 : 204 })
    }
    if (path.startsWith('/api/tune-names/unlisted')) return Response.json(unlisted)
    if (path === '/api/account') {
      return Response.json({ signInRequired: true, providers: ['google'], signedIn: true, provider: 'GOOGLE', email: null,
        name: null, id: 1, admin, feedback: true })
    }
    // Pipers is off on this made-up server (BIRL_ADMIN_PIPERS): PipersAdmin.test has the table.
    if (path.startsWith('/api/admin/pipers')) return Response.json({ detail: 'Not found' }, { status: 404 })
    // Feedback (builder note 63): Feedback.test has the list; here, one to show it's on the tab.
    if (path === '/api/admin/feedback') {
      return Response.json({ unread: 1, feedback: [{ id: 1, name: 'Made-up A', email: 'a@example.com',
        sentAt: '2026-12-12T17:05:00Z', appVersion: '0.1.0', words: 'Made-up words' }] })
    }
    if (path === '/api/admin/shared-lists') {
      return Response.json([{ id: 4, sharedAt: '2026-12-08T10:00:00Z', fileName: 'tunes.docx', pdf: false,
        text: 'Made-up Reel\nMade-up Jig', reply: 'I found 2 tunes.',
        proposals: '[{"kind": "ADD_TUNES", "tunes": {"tunes": [{"name": "Made-up Reel", "type": "REEL"}, {"name": "Made-up Jig", "type": null}]}}]' }])
    }
    if (path === '/api/tune-types') {
      return Response.json([{ type: 'MARCH_2_4', name: '2/4 march' }, { type: 'MARCH_6_8', name: '6/8 march' }, { type: 'JIG_6_8', name: 'jig' }])
    }
    if (path === '/api/settings') {
      return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 } })
    }
    return Response.json([])
  }))
})

test('the names to review, most added first, with how often and when last', async () => {
  render(<TuneNameReview />)

  expect(await screen.findAllByRole('listitem')).toHaveLength(2)
  const first = screen.getByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })
  expect(within(first).getByRole('textbox', { name: 'Name' })).toHaveValue('Made-up Farewel')
  expect(first).toHaveTextContent('Added 3 times, last on Friday 4 December')
  expect(first).toHaveTextContent('Also typed as Made-up Farewel, The.')
  expect(screen.getByRole('link', { name: 'Download the Names Added Here' })).toHaveAttribute('href', '/api/tune-names/reviewed.csv')
})

test('a name is added to the catalogue spelt right and with its type, and taken off the list', async () => {
  render(<TuneNameReview />)
  const row = await screen.findByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })

  const name = within(row).getByRole('textbox', { name: 'Name' })
  await userEvent.clear(name)
  await userEvent.type(name, 'Made-up Farewell')
  await userEvent.selectOptions(within(row).getByRole('combobox', { name: 'Type' }), 'MARCH_6_8')
  await userEvent.click(within(row).getByRole('button', { name: 'Add to Catalogue' }))

  expect(writes).toEqual([
    'POST /api/tune-names {"name":"Made-up Farewell","type":"MARCH_6_8"}',
    'DELETE /api/tune-names/unlisted {"name":"Made-up Farewel","type":"MARCH_2_4"}',
  ])
  expect(screen.queryByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })).not.toBeInTheDocument()
  expect(screen.getByRole('listitem', { name: 'Not A Tune, jig' })).toBeInTheDocument()
})

test('a name can be dismissed; with none left, nothing to review', async () => {
  unlisted = unlisted.filter((row) => row.name === 'Not A Tune')
  render(<TuneNameReview />)

  await userEvent.click(within(await screen.findByRole('listitem')).getByRole('button', { name: 'Dismiss' }))

  expect(writes).toEqual(['DELETE /api/tune-names/unlisted {"name":"Not A Tune","type":"JIG_6_8"}'])
  expect(await screen.findByText('Nothing to review.')).toBeInTheDocument()
})

/** A screen as wide as the side bar's (useWide), or a phone's. */
function screenWide(wide: boolean) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: wide && query === '(min-width: 900px)', addEventListener: () => {}, removeEventListener: () => {},
  }))
}

// Builder note 56: an Admin tab, for an admin on a wide screen alone, with the two jobs side by side;
// the links at the foot of Settings are gone.
test('the admin on a wide screen gets a fourth tab, Admin, with both jobs side by side', async () => {
  screenWide(true)
  render(<Settings date="2026-12-05" onClose={() => {}} />)

  await userEvent.click(await screen.findByRole('tab', { name: 'Admin' }))
  const panel = screen.getByRole('tabpanel', { name: 'Admin' })
  expect(within(panel).getByRole('region', { name: 'Tune Names to Review' })).toBeInTheDocument()
  expect(within(panel).getByRole('region', { name: 'Shared Tune Lists' })).toBeInTheDocument()
  expect(await within(panel).findByText('Made-up words')).toBeInTheDocument()
  expect(await within(panel).findByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })).toBeInTheDocument()
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Practice', 'Dates', 'Account', 'Admin'])
})

test('no Admin tab for a piper who isn\'t the admin, nor for the admin on a phone', async () => {
  screenWide(true)
  admin = false
  const { unmount } = render(<Settings date="2026-12-05" onClose={() => {}} initialTab="account" />)
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([path]) => path === '/api/account')).toBe(true))
  await screen.findByRole('heading', { name: 'Settings' })
  expect(screen.queryByRole('tab', { name: 'Admin' })).not.toBeInTheDocument()
  unmount()

  screenWide(false)
  admin = true
  render(<Settings date="2026-12-05" onClose={() => {}} initialTab="account" />)
  await screen.findByRole('heading', { name: 'Settings' })
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.filter(([path]) => path === '/api/account').length).toBeGreaterThan(2))
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Practice', 'Dates', 'Account'])
  // The old links at the foot of Settings are gone.
  expect(screen.queryByRole('button', { name: 'Tune Names to Review' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Shared Tune Lists' })).not.toBeInTheDocument()
})

test('the admin reads the shared lists: the file, what the assistant said and proposed', async () => {
  screenWide(true)
  render(<Settings date="2026-12-05" onClose={() => {}} />)
  await userEvent.click(await screen.findByRole('tab', { name: 'Admin' }))

  const lists = screen.getByRole('region', { name: 'Shared Tune Lists' })
  const row = await within(lists).findByRole('listitem')
  expect(within(row).getByText('tunes.docx')).toBeInTheDocument()
  expect(within(row).getByText('I found 2 tunes.')).toBeInTheDocument()
  expect(within(row).getByText('2 tunes: Made-up Reel (REEL), Made-up Jig (no type)')).toBeInTheDocument()
  expect(within(row).getByRole('link', { name: 'Download the File' })).toHaveAttribute('href', '/api/admin/shared-lists/4/file')
  await userEvent.click(within(row).getByRole('button', { name: 'Show the List' }))
  expect(within(row).getByText(/Made-up Reel\s+Made-up Jig/)).toBeInTheDocument()
})

test('a name the catalogue has under another type says so, and its type can win, or join it', async () => {
  // Connor, 11 Dec 2026: "If someone changes the type on review screen then that should win".
  unlisted = [{ name: 'Made-up Jig Tune', type: 'MARCH_6_8', times: 2, lastAdded: '2026-12-05', catalogueTypes: ['JIG_6_8'] }]
  render(<TuneNameReview />)

  const row = await screen.findByRole('listitem', { name: 'Made-up Jig Tune, 6/8 march' })
  expect(within(row).getByText('In the catalogue as jig.')).toBeInTheDocument()
  expect(within(row).getByRole('button', { name: 'Add as Another Type' })).toBeInTheDocument()
  await userEvent.click(within(row).getByRole('button', { name: 'Use This Type Instead' }))

  await waitFor(() => expect(writes[0]).toBe(
    'POST /api/tune-names {"name":"Made-up Jig Tune","type":"MARCH_6_8","instead":true}'))
})
