import { act, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { AssistantReply, Tune, TuneTypeInfo } from '../api'
import { App } from '../App'
import { AssistantImport } from './Assistant'
import { FirstRun } from './FirstRun'

// Made-up data throughout.
const types: TuneTypeInfo[] = [
  { type: 'MARCH_2_4', name: '2/4 march', defaultLengthSeconds: 110 },
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
]
const allowance = { used: 0, limit: 40, left: 40, startsAgain: '2027-01-01' }
const reply: AssistantReply = {
  text: 'I found 2 tunes in your list.', stoppedEarly: false, allowance: { ...allowance, used: 1, left: 39 },
  proposals: [{ id: 'p-1', kind: 'ADD_TUNES', plan: null, tunes: { alreadyHave: [], tunes: [
    { name: 'Made-up Farewell', type: 'MARCH_2_4', source: 'CATALOGUE' },
    { name: 'Made-up Reel', type: 'REEL', source: 'LIST' },
  ] } }],
}
const imported: Tune[] = [
  { id: 1, name: 'Made-up Farewell', type: 'MARCH_2_4', lengthSeconds: 110, parts: 4, notes: '', inRotation: true } as Tune,
  { id: 2, name: 'Made-up Reel', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true } as Tune,
]

let enabled: boolean
/** Messages left after a reply. */
let replyLeft: number
let allowanceLeft: number
let applied: boolean
let sent: { message: string; file?: { name: string } }[]

// Restored after every test, passed or failed, so an offline stand-in never outlives its test.
afterEach(() => vi.restoreAllMocks())

beforeEach(() => {
  enabled = true
  replyLeft = 39
  allowanceLeft = 40
  applied = false
  sent = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    if (path === '/api/assistant') {
      return Response.json(enabled ? { enabled: true, allowance: { ...allowance, used: 40 - allowanceLeft, left: allowanceLeft } }
        : { enabled: false, allowance: null })
    }
    // The whole app: sign-in off (no /account), and a new piper with nothing yet.
    if (path === '/api/account') return new Response(null, { status: 404 })
    if (path === '/api/session-plans') return Response.json([])
    if (path.startsWith('/api/progress')) return Response.json({ streaks: { current: 0, longest: 0 }, nextPlan: null, tunes: [], fixedSets: [] })
    if (path === '/api/assistant/messages') {
      sent.push(JSON.parse(String(init?.body)))
      return Response.json({ ...reply, allowance: { ...reply.allowance, used: 40 - replyLeft, left: replyLeft } })
    }
    if (path === '/api/assistant/proposals/p-1/apply') {
      applied = true
      return Response.json({ text: 'Added 2 tunes.', added: 2, left: [] })
    }
    if (path === '/api/tunes' && method === 'GET') return Response.json(applied ? imported : [])
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json([])
    if (path === '/api/fixed-sets') return Response.json([])
    if (path === '/api/settings') return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {} })
    return Response.json([])
  }))
})

test('a new piper adds their tunes from a file: the import opens with it, and the tunes count towards Next', async () => {
  render(<FirstRun onDone={vi.fn()} />)

  await userEvent.click(await screen.findByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'),
    new File(['Made-up Farewell\nMade-up Reel'], 'my tunes.docx', { type: 'application/octet-stream' }))

  // Straight into the import: the file went at once, and its preview shows.
  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  expect(await within(panel).findByText('I found 2 tunes in your list.')).toBeInTheDocument()
  expect(sent).toHaveLength(1)
  // The panel used the status step 1 already had: one look, so no second one can fail and strand the piper.
  expect(vi.mocked(fetch).mock.calls.filter(([path]) => path === '/api/assistant')).toHaveLength(1)
  expect(sent[0]?.message).toBe('Add the tunes in this file.')
  expect(sent[0]?.file?.name).toBe('my tunes.docx')
  expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()

  await userEvent.click(within(panel).getByRole('button', { name: 'Add 2 tunes' }))
  expect(await within(panel).findByText('Added 2 tunes.')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Close' }))

  // Step 1's list is the server's now: both tunes, and Next is on.
  expect(await screen.findByText('Made-up Reel')).toBeInTheDocument()
  expect(screen.getByText('Made-up Farewell')).toBeInTheDocument()
  await waitFor(() => expect(screen.getByRole('button', { name: 'Next' })).toBeEnabled())
  expect(screen.queryByRole('dialog', { name: 'Assistant' })).not.toBeInTheDocument()
})

test('at first run the piper can tick "Share this list" before picking the file, and it goes shared', async () => {
  render(<FirstRun onDone={vi.fn()} />)
  const box = await screen.findByRole('checkbox', { name: /Share this list to help improve Birl/ })
  expect(box).not.toBeChecked()
  await userEvent.click(box)
  await userEvent.click(screen.getByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Reel'], 'tunes.txt', { type: 'text/plain' }))

  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  await within(panel).findByText('I found 2 tunes in your list.')
  expect((sent[0] as { share?: boolean }).share).toBe(true)
})

test('closing an import unticks the box, so the next file is shared only if ticked again', async () => {
  render(<FirstRun onDone={vi.fn()} />)
  await userEvent.click(await screen.findByRole('checkbox', { name: /Share this list/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Reel'], 'one.txt', { type: 'text/plain' }))
  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  await within(panel).findByText('I found 2 tunes in your list.')
  await userEvent.click(within(panel).getByRole('button', { name: 'Close' }))

  expect(await screen.findByRole('checkbox', { name: /Share this list/ })).not.toBeChecked()
  await userEvent.click(screen.getByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Jig'], 'two.txt', { type: 'text/plain' }))
  await within(await screen.findByRole('dialog', { name: 'Assistant' })).findByText('I found 2 tunes in your list.')

  expect((sent[0] as { share?: boolean }).share).toBe(true)
  expect((sent[1] as { share?: boolean }).share).toBeUndefined()
})

test('an import that used the last message leaves the next file unsent, saying when they start again', async () => {
  replyLeft = 0
  render(<FirstRun onDone={vi.fn()} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Reel'], 'one.txt', { type: 'text/plain' }))
  const first = await screen.findByRole('dialog', { name: 'Assistant' })
  await within(first).findByText('I found 2 tunes in your list.')
  await userEvent.click(within(first).getByRole('button', { name: 'Close' }))

  await userEvent.click(await screen.findByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Jig'], 'two.txt', { type: 'text/plain' }))
  const second = await screen.findByRole('dialog', { name: 'Assistant' })
  expect(await within(second).findByRole('alert')).toHaveTextContent("You've used this month's 40 messages.")
  expect(sent).toHaveLength(1)
})

test('a file held back offline goes when the phone is back online', async () => {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false)
  render(<AssistantImport file={new File(['Made-up Reel'], 'tunes.txt', { type: 'text/plain' })} allowance={null}
    onChanged={vi.fn()} onClose={vi.fn()} />)
  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  expect(within(panel).getByRole('alert')).toHaveTextContent("You're offline.")
  expect(sent).toHaveLength(0)

  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(true)
  act(() => {
    window.dispatchEvent(new Event('online'))
  })
  expect(await within(panel).findByText('I found 2 tunes in your list.')).toBeInTheDocument()
  expect(sent).toHaveLength(1)
  // The line saying why it waited is gone: it's sent now.
  expect(within(panel).queryByRole('alert')).not.toBeInTheDocument()
})

test('with the assistant off on the server, there is no link', async () => {
  enabled = false
  render(<FirstRun onDone={vi.fn()} />)

  await screen.findByRole('heading', { name: 'Add your tunes' })
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([path]) => path === '/api/assistant')).toBe(true))
  expect(screen.queryByRole('button', { name: 'Add tunes from a file' })).not.toBeInTheDocument()
})

test('in the whole app at first run, with the assistant on: the link, but not the round button', async () => {
  render(<App date="2026-12-06" />)

  expect(await screen.findByRole('button', { name: 'Add tunes from a file' })).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Assistant' })).not.toBeInTheDocument()
})

test("while an import is open the link is hidden, so a second file can't be lost", async () => {
  render(<FirstRun onDone={vi.fn()} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Reel'], 'tunes.txt', { type: 'text/plain' }))

  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  expect(screen.queryByRole('button', { name: 'Add tunes from a file' })).not.toBeInTheDocument()
  // Its answer, before the test ends, so the request doesn't land in the next test.
  expect(await within(panel).findByText('I found 2 tunes in your list.')).toBeInTheDocument()
})

test("with no messages left this month, the file isn't sent and the panel says when they start again", async () => {
  allowanceLeft = 0
  render(<FirstRun onDone={vi.fn()} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Add tunes from a file' }))
  await userEvent.upload(screen.getByLabelText('Tune list file'), new File(['Made-up Reel'], 'tunes.txt', { type: 'text/plain' }))

  const panel = await screen.findByRole('dialog', { name: 'Assistant' })
  expect(await within(panel).findByRole('alert')).toHaveTextContent("You've used this month's 40 messages. They start again on 1 January.")
  expect(sent).toHaveLength(0)
})
