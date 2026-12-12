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
        name: null, id: 1, admin })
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
  render(<TuneNameReview onClose={() => {}} />)

  expect(await screen.findAllByRole('listitem')).toHaveLength(2)
  const first = screen.getByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })
  expect(within(first).getByRole('textbox', { name: 'Name' })).toHaveValue('Made-up Farewel')
  expect(first).toHaveTextContent('Added 3 times, last on Friday 4 December')
  expect(first).toHaveTextContent('Also typed as Made-up Farewel, The.')
  expect(screen.getByRole('link', { name: 'Download the names added here' })).toHaveAttribute('href', '/api/tune-names/reviewed.csv')
})

test('a name is added to the catalogue spelt right and with its type, and taken off the list', async () => {
  render(<TuneNameReview onClose={() => {}} />)
  const row = await screen.findByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })

  const name = within(row).getByRole('textbox', { name: 'Name' })
  await userEvent.clear(name)
  await userEvent.type(name, 'Made-up Farewell')
  await userEvent.selectOptions(within(row).getByRole('combobox', { name: 'Type' }), 'MARCH_6_8')
  await userEvent.click(within(row).getByRole('button', { name: 'Add to catalogue' }))

  expect(writes).toEqual([
    'POST /api/tune-names {"name":"Made-up Farewell","type":"MARCH_6_8"}',
    'DELETE /api/tune-names/unlisted {"name":"Made-up Farewel","type":"MARCH_2_4"}',
  ])
  expect(screen.queryByRole('listitem', { name: 'Made-up Farewel, 2/4 march' })).not.toBeInTheDocument()
  expect(screen.getByRole('listitem', { name: 'Not A Tune, jig' })).toBeInTheDocument()
})

test('a name can be dismissed; with none left, nothing to review', async () => {
  unlisted = unlisted.filter((row) => row.name === 'Not A Tune')
  render(<TuneNameReview onClose={() => {}} />)

  await userEvent.click(within(await screen.findByRole('listitem')).getByRole('button', { name: 'Dismiss' }))

  expect(writes).toEqual(['DELETE /api/tune-names/unlisted {"name":"Not A Tune","type":"JIG_6_8"}'])
  expect(await screen.findByText('Nothing to review.')).toBeInTheDocument()
})

test('a piper who isn\'t the admin isn\'t shown the admin\'s jobs', async () => {
  admin = false
  render(<Settings date="2026-12-05" onClose={() => {}} initialTab="account" />)

  await screen.findByRole('heading', { name: 'Settings' })
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([path]) => path === '/api/account')).toBe(true))
  expect(screen.queryByRole('button', { name: 'Tune names to review' })).not.toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Shared tune lists' })).not.toBeInTheDocument()
})

test('the admin reads the shared lists: the file, what the assistant said and proposed', async () => {
  render(<Settings date="2026-12-05" onClose={() => {}} initialTab="account" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Shared tune lists' }))

  const row = await screen.findByRole('listitem')
  expect(within(row).getByText('tunes.docx')).toBeInTheDocument()
  expect(within(row).getByText('I found 2 tunes.')).toBeInTheDocument()
  expect(within(row).getByText('2 tunes: Made-up Reel (REEL), Made-up Jig (no type)')).toBeInTheDocument()
  expect(within(row).getByRole('link', { name: 'Download the file' })).toHaveAttribute('href', '/api/admin/shared-lists/4/file')
  await userEvent.click(within(row).getByRole('button', { name: 'Show the list' }))
  expect(within(row).getByText(/Made-up Reel\s+Made-up Jig/)).toBeInTheDocument()
})

test('Settings opens the review, and the review goes back to Settings', async () => {
  render(<Settings date="2026-12-05" onClose={() => {}} initialTab="account" />)
  await userEvent.click(await screen.findByRole('button', { name: 'Tune names to review' }))
  expect(await screen.findByRole('heading', { name: 'Tune names to review' })).toBeInTheDocument()

  await userEvent.click(screen.getByRole('button', { name: 'Back to Settings' }))
  expect(await screen.findByRole('heading', { name: 'Settings' })).toBeInTheDocument()
})

test('a name the catalogue has under another type says so, and its type can win, or join it', async () => {
  // Connor, 11 Dec 2026: "If someone changes the type on review screen then that should win".
  unlisted = [{ name: 'Made-up Jig Tune', type: 'MARCH_6_8', times: 2, lastAdded: '2026-12-05', catalogueTypes: ['JIG_6_8'] }]
  render(<TuneNameReview onClose={vi.fn()} />)

  const row = await screen.findByRole('listitem', { name: 'Made-up Jig Tune, 6/8 march' })
  expect(within(row).getByText('In the catalogue as jig.')).toBeInTheDocument()
  expect(within(row).getByRole('button', { name: 'Add as another type' })).toBeInTheDocument()
  await userEvent.click(within(row).getByRole('button', { name: 'Use this type instead' }))

  await waitFor(() => expect(writes[0]).toBe(
    'POST /api/tune-names {"name":"Made-up Jig Tune","type":"MARCH_6_8","instead":true}'))
})
