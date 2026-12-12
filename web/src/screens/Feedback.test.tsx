import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { FeedbackAdmin, FeedbackForm } from './Feedback'
import { Settings } from './Settings'

// Builder note 63: Send Feedback from Settings, and Connor's list in the Admin tab. All made up.

let sent: unknown[]
let failing: boolean
/** Whether the made-up server has Send Feedback on (BIRL_FEEDBACK). */
let on: boolean

beforeEach(() => {
  sent = []
  failing = false
  on = true
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    if (path === '/api/feedback') {
      if (failing) return Response.json({ detail: "That's 5 today. Send more tomorrow." }, { status: 429 })
      sent.push(JSON.parse(String(init?.body)))
      return Response.json({ id: 1 }, { status: 201 })
    }
    if (path === '/api/settings') {
      return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {},
        piobaireachdLengths: { SHORT: 420, MEDIUM: 720, LONG: 1200 } })
    }
    if (path === '/api/tune-types') return Response.json([])
    if (path === '/api/account') {
      return Response.json({ signInRequired: false, providers: [], signedIn: true, provider: null, email: null, name: null,
        feedback: on })
    }
    return Response.json(null, { status: 404 })
  }))
})

afterEach(() => {
  Object.defineProperty(navigator, 'onLine', { configurable: true, get: () => true })
})

test('the words go with the version, and nothing can be sent empty', async () => {
  const onSent = vi.fn()
  render(<FeedbackForm onSent={onSent} onCancel={vi.fn()} />)

  const box = screen.getByRole('textbox', { name: 'Your Feedback' })
  expect(screen.getByRole('button', { name: 'Send Feedback' })).toBeDisabled()
  await userEvent.type(box, '   ')
  expect(screen.getByRole('button', { name: 'Send Feedback' })).toBeDisabled()
  await userEvent.type(box, 'The rests are great.')
  expect(screen.getByText('23 of 2,000')).toBeInTheDocument()
  expect(screen.getByText(/Sent with your name and email, so Connor can reply/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Send Feedback' }))

  await waitFor(() => expect(onSent).toHaveBeenCalled())
  expect(sent).toEqual([{ words: '   The rests are great.', appVersion: expect.any(String) }])
  expect(localStorage.getItem('birl.feedback.draft')).toBeNull()
})

test('the words are kept on the phone until they are sent, and a failed send keeps them', async () => {
  const { unmount } = render(<FeedbackForm onSent={vi.fn()} onCancel={vi.fn()} />)
  await userEvent.type(screen.getByRole('textbox', { name: 'Your Feedback' }), 'Half written')
  unmount()

  failing = true
  render(<FeedbackForm onSent={vi.fn()} onCancel={vi.fn()} />)
  expect(screen.getByRole('textbox', { name: 'Your Feedback' })).toHaveValue('Half written')
  await userEvent.click(screen.getByRole('button', { name: 'Send Feedback' }))
  expect(await screen.findByRole('alert')).toHaveTextContent("That's 5 today. Send more tomorrow. Your words are still here.")
  expect(screen.getByRole('textbox', { name: 'Your Feedback' })).toHaveValue('Half written')
  expect(localStorage.getItem('birl.feedback.draft')).toBe('Half written')
})

test('offline, it can\'t be sent and says the words are kept', async () => {
  Object.defineProperty(navigator, 'onLine', { configurable: true, get: () => false })
  render(<FeedbackForm onSent={vi.fn()} onCancel={vi.fn()} />)
  await userEvent.type(screen.getByRole('textbox', { name: 'Your Feedback' }), 'Written on the bus')

  expect(screen.getByRole('button', { name: 'Send Feedback' })).toBeDisabled()
  expect(screen.getByText("You're offline. Your words are kept here until you're back.")).toBeInTheDocument()
})

test('from the Account tab: Write opens it, and once sent the tab says thanks', async () => {
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const birl = await screen.findByRole('region', { name: 'Birl' })
  expect(within(birl).getByText('Tell Connor what works and what doesn\'t.')).toBeInTheDocument()
  await userEvent.click(within(birl).getByRole('button', { name: 'Write Feedback' }))
  await userEvent.type(screen.getByRole('textbox', { name: 'Your Feedback' }), 'Lovely')
  await userEvent.click(screen.getByRole('button', { name: 'Send Feedback' }))

  expect(await screen.findByRole('status')).toHaveTextContent('Thanks. Your feedback is sent.')
  expect(screen.getByRole('tab', { name: 'Account' })).toHaveAttribute('aria-selected', 'true')
})

// drone's review of #187: off until the privacy notice covers it, so no row at all.
test('where the server has it off, there is no Send Feedback row', async () => {
  on = false
  render(<Settings date="2026-12-05" onClose={vi.fn()} initialTab="account" />)

  const birl = await screen.findByRole('region', { name: 'Birl' })
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.some(([path]) => path === '/api/account')).toBe(true))
  expect(within(birl).queryByRole('button', { name: 'Write Feedback' })).not.toBeInTheDocument()
})

test('Connor reads it newest first as plain text, and Done takes it off the list', async () => {
  vi.mocked(fetch).mockImplementation(async (path, init) => {
    if (path === '/api/admin/feedback') {
      return Response.json({ unread: 2, feedback: [
        { id: 2, name: 'Made-up A', email: 'a@example.com', sentAt: '2026-12-12T17:05:00Z', appVersion: '0.1.0',
          words: '<b>Not bold</b>\nSecond line' },
        { id: 1, name: null, email: 'b@example.com', sentAt: '2026-12-11T09:00:00Z', appVersion: null, words: 'Older' },
      ] })
    }
    if (path === '/api/admin/feedback/2/done' && init?.method === 'POST') return new Response(null, { status: 204 })
    return Response.json(null, { status: 404 })
  })
  render(<FeedbackAdmin />)

  const section = await screen.findByRole('region', { name: 'Feedback' })
  const items = await within(section).findAllByRole('listitem')
  expect(items).toHaveLength(2)
  expect(within(items[0] as HTMLElement).getByText(/a@example.com · 12 Dec 2026, 17:05 · version 0.1.0/)).toBeInTheDocument()
  // Shown as typed, never as HTML.
  expect(within(items[0] as HTMLElement).getByText(/<b>Not bold<\/b>/)).toBeInTheDocument()
  expect(section.querySelector('b')).toBeNull()
  expect(within(section).getByRole('heading')).toHaveTextContent(/Feedback\s*2/)

  await userEvent.click(within(items[0] as HTMLElement).getByRole('button', { name: 'Done with the feedback from Made-up A' }))
  await waitFor(() => expect(within(section).getAllByRole('listitem')).toHaveLength(1))
  expect(within(section).getByRole('heading')).toHaveTextContent(/Feedback\s*1/)
})
