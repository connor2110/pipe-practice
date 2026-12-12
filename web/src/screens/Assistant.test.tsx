import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import type { AssistantReply, Format, TuneTypeInfo } from '../api'
import { allowanceLine, asSaved, Assistant } from './Assistant'

// Made-up data throughout.
const types: TuneTypeInfo[] = [
  { type: 'MARCH_2_4', name: '2/4 march', defaultLengthSeconds: 110 },
  { type: 'STRATHSPEY', name: 'strathspey', defaultLengthSeconds: 65 },
  { type: 'REEL', name: 'reel', defaultLengthSeconds: 50 },
  { type: 'JIG_6_8', name: 'jig', defaultLengthSeconds: 65 },
]
const formats: Format[] = [{ id: 'msr', name: 'MSR', slots: ['MARCH_2_4', 'STRATHSPEY', 'REEL'], builtIn: true }]
const allowance = { used: 12, limit: 40, left: 28, startsAgain: '2027-01-01' }

const importReply: AssistantReply = {
  text: 'I found 3 new tunes in your list.',
  stoppedEarly: false,
  allowance: { ...allowance, used: 13, left: 27 },
  proposals: [{
    id: 'p-1', kind: 'ADD_TUNES', plan: null,
    tunes: {
      tunes: [
        { name: 'Made-up Farewell', type: 'MARCH_2_4', source: 'CATALOGUE' },
        { name: 'Made-up Reel', type: 'REEL', source: 'LIST' },
        { name: 'Made-up Mystery', type: null, source: 'UNKNOWN' },
      ],
      alreadyHave: ['Made-up Strathspey'],
    },
  }],
}

const planReply: AssistantReply = {
  text: "Here's a plan with a warm-up and two MSRs.",
  stoppedEarly: false,
  allowance: { ...allowance, used: 13, left: 27 },
  proposals: [{
    id: 'p-2', kind: 'ADD_PLAN', tunes: null,
    plan: { planId: null, before: null, plan: { name: 'MSR focus', blocks: [
      { kind: 'TIMED', label: 'Warm-up', minutes: 5 },
      { kind: 'FORMAT', format: 'msr', count: 2 },
    ] } },
  }],
}

let calls: { method: string; path: string; body: unknown }[]
let status: { enabled: boolean; allowance: typeof allowance | null }
let replies: (() => Response)[]

beforeEach(() => {
  calls = []
  status = { enabled: true, allowance }
  replies = []
  vi.stubGlobal('fetch', vi.fn(async (path: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET'
    calls.push({ method, path, body: init?.body === undefined ? undefined : JSON.parse(String(init.body)) })
    if (path === '/api/assistant') return Response.json(status)
    if (path === '/api/assistant/messages') return (replies.shift() ?? (() => Response.json(importReply)))()
    if (path === '/api/assistant/proposals/p-1/apply') return Response.json({ text: 'Added 3 tunes.', added: 3, left: [] })
    if (path === '/api/assistant/proposals/p-1/undo') return Response.json({ text: 'Took 3 tunes back out.', added: 3, left: [] })
    if (path === '/api/assistant/proposals/p-2/apply') return Response.json({ text: 'Saved MSR focus.', added: 1, left: [] })
    if (path === '/api/assistant/proposals/p-4/apply') return Response.json({ text: 'Saved Short MSR.', added: 1, left: [] })
    if (path === '/api/assistant/proposals/p-3/apply') return Response.json({ text: 'Paused 2 tunes.', added: 2, left: [] })
    if (path === '/api/assistant/proposals/p-5/apply') return Response.json({ text: 'Added 1 tune.', added: 1, left: [] })
    if (path === '/api/assistant/proposals/p-6/apply') return Response.json({ text: 'Changed 2 tunes.', added: 2, left: [] })
    if (path === '/api/assistant/proposals/p-6/undo') return Response.json({ text: 'Put 2 back as they were.', added: 2, left: [] })
    if (path === '/api/assistant/proposals/p-7/apply') return Response.json({ text: 'Archived 2 things.', added: 2, left: [] })
    if (path === '/api/assistant/proposals/p-7/undo') return Response.json({ text: 'Restored 2 things again.', added: 2, left: [] })
    if (path === '/api/assistant/proposals/p-9/apply') {
      return Response.json({ text: "Tonight's session is open in Tonight. Nothing is saved until you start it.", added: 0, left: [] })
    }
    if (path === '/api/tune-types') return Response.json(types)
    if (path === '/api/formats') return Response.json(formats)
    if (path === '/api/fixed-sets') return Response.json([])
    if (path === '/api/settings') return Response.json({ usualMinutes: 30, targetDate: null, targetName: null, usualLengths: {}, restSeconds: 120 })
    throw new Error(`Unexpected call to ${path}`)
  }))
})

async function openIt(onChanged = vi.fn()) {
  render(<Assistant shown onChanged={onChanged} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Assistant' }))
  return screen.getByRole('dialog', { name: 'Assistant' })
}

test('switched off on the server, there is no button', async () => {
  status = { enabled: false, allowance: null }
  render(<Assistant shown onChanged={vi.fn()} />)

  await waitFor(() => expect(calls.some((call) => call.path === '/api/assistant')).toBe(true))
  expect(screen.queryByRole('button', { name: 'Assistant' })).not.toBeInTheDocument()
})

test('not on the main screens (playing, Settings), the button stays out of the way', async () => {
  render(<Assistant shown={false} onChanged={vi.fn()} />)

  await waitFor(() => expect(calls.some((call) => call.path === '/api/assistant')).toBe(true))
  expect(screen.queryByRole('button', { name: 'Assistant' })).not.toBeInTheDocument()
})

test('opened, it says what it does, offers starting points and shows the allowance', async () => {
  const panel = await openIt()

  expect(within(panel).getByText(/I'll show you every change before it's saved/)).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: 'Add tunes from a file' })).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: "What haven't I played lately?" })).toBeInTheDocument()
  expect(within(panel).getByText('28 of 40 messages left this month')).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: 'Send' })).toBeDisabled()

  await userEvent.click(within(panel).getByRole('button', { name: 'Close' }))
  expect(screen.getByRole('button', { name: 'Assistant' })).toBeInTheDocument()
})

test('a tune list becomes a preview; nothing is added until Add, and Undo takes it back', async () => {
  const onChanged = vi.fn()
  const panel = await openIt(onChanged)

  await userEvent.upload(within(panel).getByLabelText('Tune list'),
    new File(['Made-up Farewell\nMade-up Reel\nMade-up Mystery'], 'tunes.txt', { type: 'text/plain' }))
  expect(within(panel).getByText('tunes.txt')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Send' }))
  // The file is read before the message goes, so wait for the answer before looking at what went.
  expect(await within(panel).findByText('I found 3 new tunes in your list.')).toBeInTheDocument()

  // Sent with the file as base64, and a message saying what to do with it.
  const sent = calls.find((call) => call.path === '/api/assistant/messages')?.body as { message: string; file: { name: string; data: string } }
  expect(sent.message).toBe('Add the tunes in this file.')
  expect(sent.file.name).toBe('tunes.txt')
  expect(atob(sent.file.data)).toContain('Made-up Mystery')

  expect(await within(panel).findByText(
    'I found 3 tunes. 1 matches the catalogue. 1 needs a type from you. 1 you have already. Nothing is saved yet.')).toBeInTheDocument()
  const toAdd = within(panel).getByRole('region', { name: 'To add' })
  expect(within(toAdd).getByText('2/4 march')).toBeInTheDocument()
  expect(within(toAdd).getByText('Reel')).toBeInTheDocument()
  expect(within(panel).getByText('27 of 40 messages left this month')).toBeInTheDocument()

  // The tune it couldn't place: a gold "Choose type", and "Fix the 1 first" opens it.
  const needType = within(panel).getByRole('region', { name: 'Need a type' })
  expect(within(needType).getByText('Choose type')).toHaveClass('tag-gold')
  expect(within(panel).getByRole('button', { name: 'Add 2 tunes' })).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Fix the 1 first' }))
  await userEvent.selectOptions(within(needType).getByLabelText('Type for Made-up Mystery'), 'JIG_6_8')
  expect(within(needType).getByRole('button', { name: 'Jig' })).toBeInTheDocument()
  expect(calls.some((call) => call.path.includes('/apply'))).toBe(false)

  await userEvent.click(within(panel).getByRole('button', { name: 'Add 3 tunes' }))
  expect(calls.find((call) => call.path === '/api/assistant/proposals/p-1/apply')?.body).toEqual({ chosen: { 'Made-up Mystery': 'JIG_6_8' } })
  expect(await within(panel).findByText('Added 3 tunes.')).toBeInTheDocument()
  expect(onChanged).toHaveBeenCalledTimes(1)

  await userEvent.click(within(panel).getByRole('button', { name: 'Undo' }))
  expect(await within(panel).findByText('Took 3 tunes back out.')).toBeInTheDocument()
  expect(within(panel).queryByRole('button', { name: 'Undo' })).not.toBeInTheDocument()
  expect(onChanged).toHaveBeenCalledTimes(2)
})

test('pausing names the tunes, with the action and "Don\'t", and is saved on a yes', async () => {
  replies.push(() => Response.json({
    text: "I'll pause these two. I can't set a date to unpause them.", stoppedEarly: false, allowance,
    proposals: [{ id: 'p-3', kind: 'SET_ROTATION', tunes: null, plan: null,
      rotation: { inRotation: false, tunes: [{ id: 1, name: 'Made-up Reel' }, { id: 2, name: 'Made-up Jig' }], alreadySo: ['Made-up Air'] } }],
  }))
  const panel = await openIt()
  await userEvent.click(within(panel).getByRole('button', { name: 'Pause or unpause tunes' }))
  expect(within(panel).getByLabelText('Message')).toHaveValue('Pause ')
  await userEvent.type(within(panel).getByLabelText('Message'), 'my reel and jig until March{Enter}')

  const card = await within(panel).findByRole('region', { name: 'Pause 2 tunes' })
  expect(within(card).getByText('Made-up Reel')).toBeInTheDocument()
  expect(within(card).getByText('Already paused: Made-up Air')).toBeInTheDocument()
  expect(within(panel).getByText(/I can't set a date to unpause them/)).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: "Don't" })).toBeInTheDocument()

  await userEvent.click(within(panel).getByRole('button', { name: 'Pause 2 tunes' }))
  expect(calls.some((call) => call.path === '/api/assistant/proposals/p-3/apply')).toBe(true)
  expect(await within(panel).findByText('Paused 2 tunes.')).toBeInTheDocument()
})

// Builder note 54: dates from a calendar or from words, one card with a tick each; the piper's own
// left out and named; an unsure one unticked; the ticks left go with the yes.
test('dates to add are one card with a tick each, and the ticks left go with the yes', async () => {
  replies.push(() => Response.json({
    text: 'I found 3 dates. I left out the weekly practice, and left the band dinner unticked.', stoppedEarly: false,
    allowance,
    proposals: [{ id: 'p-dates', kind: 'ADD_DATES', tunes: null, plan: null, dates: {
      dates: [
        { name: 'Made-up Spring Games', day: '2027-03-14', ticked: true },
        { name: 'Made-up Band Dinner', day: '2027-04-02', ticked: false },
        { name: 'Made-up Summer Contest', day: '2027-06-20', ticked: true },
      ],
      alreadyHave: ['Made-up Winter Competition, 12 February 2027'],
    } }],
  }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), "Here's my season{Enter}")

  const card = await within(panel).findByRole('region', { name: 'Dates to add' })
  const ticks = within(card).getAllByRole('checkbox')
  expect(ticks.map((tick) => (tick as HTMLInputElement).checked)).toEqual([true, false, true])
  expect(within(card).getByText('Sunday 14 March')).toBeInTheDocument()
  expect(within(card).getByText('Already yours: Made-up Winter Competition, 12 February 2027')).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: 'Add 2 dates' })).toBeInTheDocument()

  // Spring cleared, the dinner ticked.
  await userEvent.click(within(card).getByRole('checkbox', { name: /Made-up Spring Games/ }))
  await userEvent.click(within(card).getByRole('checkbox', { name: /Made-up Band Dinner/ }))
  await userEvent.click(within(panel).getByRole('button', { name: 'Add 2 dates' }))

  await waitFor(() => expect(calls.find((call) => call.path === '/api/assistant/proposals/p-dates/apply')?.body)
    .toEqual({ chosen: {}, dates: [1, 2] }))
})

test('with every date unticked, nothing can be added', async () => {
  replies.push(() => Response.json({
    text: 'One date.', stoppedEarly: false, allowance,
    proposals: [{ id: 'p-one', kind: 'ADD_DATES', tunes: null, plan: null, dates: {
      dates: [{ name: 'Made-up Games', day: '2027-03-14', ticked: true }], alreadyHave: [] } }],
  }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), "I've got the games on 14 March{Enter}")

  const card = await within(panel).findByRole('region', { name: 'Dates to add' })
  await userEvent.click(within(card).getByRole('checkbox'))
  expect(within(panel).getByRole('button', { name: 'Add the dates' })).toBeDisabled()
})

test('when the list and the catalogue disagree, the piper picks between the two types with buttons', async () => {
  replies.push(() => Response.json({
    text: 'Your list has Made-up Skye under 12/8 Jigs; the catalogue has it as a reel. Which do you want?',
    stoppedEarly: false, allowance,
    proposals: [{ id: 'p-5', kind: 'ADD_TUNES', plan: null, tunes: { alreadyHave: [], tunes: [
      { name: 'Made-up Skye', type: null, source: 'CHOOSE', choices: [{ type: 'JIG_6_8', from: 'LIST' }, { type: 'REEL', from: 'CATALOGUE' }] },
    ] } }],
  }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Add these{Enter}')

  const card = await within(panel).findByRole('region', { name: 'Need a type' })
  const jig = within(card).getByRole('button', { name: 'Jig, from your list' })
  expect(within(card).getByRole('button', { name: 'Reel, from the catalogue' })).toHaveAttribute('aria-pressed', 'false')
  expect(within(panel).getByRole('button', { name: 'Add 0 tunes' })).toBeDisabled()

  await userEvent.click(jig)
  expect(within(card).getByRole('button', { name: 'Jig, from your list' })).toHaveAttribute('aria-pressed', 'true')
  await userEvent.click(within(panel).getByRole('button', { name: 'Add 1 tune' }))
  expect(calls.find((call) => call.path === '/api/assistant/proposals/p-5/apply')?.body).toEqual({ chosen: { 'Made-up Skye': 'JIG_6_8' } })
  expect(await within(panel).findByText('Added 1 tune.')).toBeInTheDocument()
})

test('changing tunes the piper has shows each before and after, is saved on a yes, and has Undo', async () => {
  replies.push(() => Response.json({
    text: "I'll make those two jigs.", stoppedEarly: false, allowance,
    proposals: [{ id: 'p-6', kind: 'CHANGE_TUNES', tunes: null, plan: null, changes: { tunes: [
      { id: 1, nameBefore: 'Made-up Skye', typeBefore: 'REEL', name: 'Made-up Skye', type: 'JIG_6_8' },
      { id: 2, nameBefore: 'Made-up Fernie', typeBefore: 'MARCH_2_4', name: 'Made-up Ferniehill', type: 'JIG_6_8' },
    ] } }],
  }))
  const onChanged = vi.fn()
  const panel = await openIt(onChanged)
  await userEvent.type(within(panel).getByLabelText('Message'), 'Skye and Fernie are jigs{Enter}')

  const card = await within(panel).findByRole('region', { name: 'Change 2 tunes' })
  expect(within(card).getByText('Reel → Jig')).toBeInTheDocument()
  expect(within(card).getByText(/to Made-up Ferniehill/)).toBeInTheDocument()
  expect(within(panel).getByRole('button', { name: "Don't" })).toBeInTheDocument()

  await userEvent.click(within(panel).getByRole('button', { name: 'Change 2 tunes' }))
  expect(await within(panel).findByText('Changed 2 tunes.')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Undo' }))
  expect(await within(panel).findByText('Put 2 back as they were.')).toBeInTheDocument()
  expect(onChanged).toHaveBeenCalledTimes(2)
})

test("archiving, the plans' order and settings show what changes, are done on a yes, and have Undo", async () => {
  replies.push(() => Response.json({
    text: "I'll archive those two: they'll leave your lists, and you can restore them.", stoppedEarly: false, allowance,
    proposals: [{ id: 'p-7', kind: 'ARCHIVE', tunes: null, plan: null, change: { title: 'To archive', action: 'Archive 2 things',
      lines: [{ name: 'Made-up Reel', before: 'Tune', after: '' }, { name: 'Made-up Medley', before: 'Fixed set', after: '' }] } }],
  }))
  replies.push(() => Response.json({
    text: 'Your usual session will be 45 minutes.', stoppedEarly: false, allowance,
    proposals: [{ id: 'p-8', kind: 'SETTINGS', tunes: null, plan: null, change: { title: 'Settings to change',
      action: 'Change 1 setting', lines: [{ name: 'Usual session', before: '30 minutes', after: '45 minutes' }] } }],
  }))
  const onChanged = vi.fn()
  const panel = await openIt(onChanged)
  await userEvent.type(within(panel).getByLabelText('Message'), 'Delete my reel and the medley{Enter}')

  const card = await within(panel).findByRole('region', { name: 'Archive 2 things' })
  expect(within(card).getByRole('heading', { name: 'To archive' })).toBeInTheDocument()
  expect(within(card).getByText('Made-up Medley')).toBeInTheDocument()
  expect(within(card).getByText('Fixed set')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Archive 2 things' }))
  expect(await within(panel).findByText('Archived 2 things.')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Undo' }))
  expect(await within(panel).findByText('Restored 2 things again.')).toBeInTheDocument()
  expect(onChanged).toHaveBeenCalledTimes(2)

  await userEvent.type(within(panel).getByLabelText('Message'), 'Make my sessions 45 minutes{Enter}')
  const settings = await within(panel).findByRole('region', { name: 'Change 1 setting' })
  expect(within(settings).getByText('30 minutes → 45 minutes')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: "Don't" }))
  expect(calls.some((call) => call.path === '/api/assistant/proposals/p-8/apply')).toBe(false)
})

test('tonight, as proposed, opens in Tonight on a yes, with no Undo; not while a session is under way', async () => {
  const tonightReply = () => Response.json({
    text: "Here's tonight: 25 minutes of the Weekend plan.", stoppedEarly: false, allowance,
    proposals: [{ id: 'p-9', kind: 'TONIGHT', tunes: null, plan: null, tonight: { minutes: 25, planId: 3 },
      change: { title: 'Tonight: Weekend, 25 minutes', action: 'Open in Tonight',
        lines: [{ name: 'Slow air', before: '', after: 'Made-up Air' }] } }],
  })
  replies.push(tonightReply, tonightReply)
  let underWay = true
  const open = vi.fn(() => true)
  render(<Assistant shown onChanged={vi.fn()} tonight={{ canOpen: () => !underWay, open }} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Assistant' }))
  const panel = screen.getByRole('dialog', { name: 'Assistant' })

  await userEvent.type(within(panel).getByLabelText('Message'), '25 minutes of the Weekend plan{Enter}')
  expect(await within(panel).findByText('Made-up Air')).toBeInTheDocument()
  await userEvent.click(within(panel).getByRole('button', { name: 'Open in Tonight' }))
  expect(await within(panel).findByText(/You've a session under way in Tonight/)).toBeInTheDocument()
  expect(calls.some((call) => call.path === '/api/assistant/proposals/p-9/apply')).toBe(false)

  underWay = false
  await userEvent.click(within(panel).getByRole('button', { name: 'Open in Tonight' }))
  await waitFor(() => expect(open).toHaveBeenCalledWith({ minutes: 25, planId: 3 }))
  expect(within(panel).queryByRole('button', { name: 'Undo' })).not.toBeInTheDocument()
})

test('a file can be shared to help improve Birl: unticked until the piper ticks it, and only for that file', async () => {
  const panel = await openIt()
  const upload = (name: string) => userEvent.upload(within(panel).getByLabelText('Tune list'),
    new File(['Made-up Reel'], name, { type: 'text/plain' }))

  await upload('first.txt')
  const box = within(panel).getByRole('checkbox', { name: /Share this list to help improve Birl/ })
  expect(box).not.toBeChecked()
  expect(within(panel).getByText(/A copy is kept with your account/)).toBeInTheDocument()
  await userEvent.click(box)
  await userEvent.click(within(panel).getByRole('button', { name: 'Send' }))
  await within(panel).findByText('I found 3 new tunes in your list.')

  // The next file starts unticked again, and goes without sharing.
  await upload('second.txt')
  expect(within(panel).getByRole('checkbox', { name: /Share this list/ })).not.toBeChecked()
  await userEvent.click(within(panel).getByRole('button', { name: 'Send' }))
  await waitFor(() => expect(calls.filter((call) => call.path === '/api/assistant/messages')).toHaveLength(2))

  const [first, second] = calls.filter((call) => call.path === '/api/assistant/messages').map((call) => call.body as { share?: boolean })
  expect(first?.share).toBe(true)
  expect(second?.share).toBeUndefined()
})

test('Cancel saves nothing', async () => {
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Add these{Enter}')

  await userEvent.click(await within(panel).findByRole('button', { name: 'Cancel' }))

  expect(within(panel).getByText('Nothing was saved.')).toBeInTheDocument()
  expect(calls.some((call) => call.path.includes('/apply'))).toBe(false)
})

test('a proposed plan shows its blocks and its time with rests, and is saved on a yes', async () => {
  replies.push(() => Response.json(planReply))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'A plan with two MSRs and a warm-up')
  await userEvent.click(within(panel).getByRole('button', { name: 'Send' }))

  const card = await within(panel).findByRole('region', { name: 'MSR focus' })
  // 5 minutes, two MSRs of 3:45, and two rests of 2 minutes between the three items.
  expect(within(card).getByText('About 16:30 with rests')).toBeInTheDocument()
  expect(within(card).getByText('Warm-up')).toBeInTheDocument()
  expect(within(card).getByText('MSR × 2')).toBeInTheDocument()

  await userEvent.click(within(panel).getByRole('button', { name: 'Save MSR focus' }))
  expect(await within(panel).findByText('Saved MSR focus.')).toBeInTheDocument()
})

test('saving two plans at once tells the screens twice, and focus stays where the piper put it', async () => {
  replies.push(() => Response.json({ ...planReply, proposals: [
    ...planReply.proposals,
    { id: 'p-4', kind: 'ADD_PLAN', tunes: null, plan: { planId: null, before: null, plan: { name: 'Short MSR', blocks: [
      { kind: 'FORMAT', format: 'msr' }] } } },
  ] }))
  const onChanged = vi.fn()
  const { rerender } = render(<Assistant shown onChanged={onChanged} />)
  await userEvent.click(await screen.findByRole('button', { name: 'Assistant' }))
  const panel = screen.getByRole('dialog', { name: 'Assistant' })
  await userEvent.type(within(panel).getByLabelText('Message'), 'Two plans{Enter}')

  // The piper is on a preview's button when the screen around it re-renders (as after a save).
  const one = (await within(panel).findAllByRole('button', { name: 'Save this one' }))[0] as HTMLElement
  one.focus()
  rerender(<Assistant shown onChanged={onChanged} />)
  expect(one).toHaveFocus()

  await userEvent.click(within(panel).getByRole('button', { name: 'Save both plans' }))

  expect(await within(panel).findByText('Saved MSR focus.')).toBeInTheDocument()
  expect(await within(panel).findByText('Saved Short MSR.')).toBeInTheDocument()
  expect(onChanged).toHaveBeenCalledTimes(2)
})

test('the conversation so far goes with the next message', async () => {
  replies.push(() => Response.json({ ...importReply, text: 'Which list?', proposals: [] }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Add my tunes{Enter}')
  await within(panel).findByText('Which list?')
  await userEvent.type(within(panel).getByLabelText('Message'), 'The competition one{Enter}')

  await waitFor(() => expect(calls.filter((call) => call.path === '/api/assistant/messages')).toHaveLength(2))
  const second = calls.filter((call) => call.path === '/api/assistant/messages')[1]?.body
  expect(second).toEqual({ history: [{ role: 'user', text: 'Add my tunes' }, { role: 'assistant', text: 'Which list?' }],
    message: 'The competition one' })
})

test('with each earlier reply go the proposals it showed, and whether the piper said no to each', async () => {
  replies.push(() => Response.json({
    text: "I'll pause these two.", stoppedEarly: false, allowance,
    proposals: [{ id: 'p-3', kind: 'SET_ROTATION', tunes: null, plan: null,
      rotation: { inRotation: false, tunes: [{ id: 1, name: 'Made-up Reel' }], alreadySo: [] } }],
  }))
  replies.push(() => Response.json({ ...importReply, text: 'Fine.', proposals: [] }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Pause my reel{Enter}')
  await userEvent.click(await within(panel).findByRole('button', { name: "Don't" }))
  await userEvent.type(within(panel).getByLabelText('Message'), 'Never mind{Enter}')

  await waitFor(() => expect(calls.filter((call) => call.path === '/api/assistant/messages')).toHaveLength(2))
  const second = calls.filter((call) => call.path === '/api/assistant/messages')[1]?.body as { history: unknown[] }
  expect(second.history).toEqual([{ role: 'user', text: 'Pause my reel' },
    { role: 'assistant', text: "I'll pause these two.", proposals: [{ id: 'p-3', declined: true }] }])
})

test('Claude unreachable is a plain sentence with Try again, which sends it again', async () => {
  replies.push(() => Response.json({ detail: "The assistant can't be reached just now. Nothing was changed. Try again in a minute." },
    { status: 503 }))
  const panel = await openIt()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Add these{Enter}')

  expect(await within(panel).findByRole('alert')).toHaveTextContent("The assistant can't be reached just now. Nothing was changed.")
  await userEvent.click(within(panel).getByRole('button', { name: 'Try again' }))

  expect(await within(panel).findByText('I found 3 new tunes in your list.')).toBeInTheDocument()
  expect(within(panel).queryByRole('alert')).not.toBeInTheDocument()
})

test('a file over 5 MB is refused before it is sent', async () => {
  const panel = await openIt()
  const big = new File(['x'], 'huge.pdf', { type: 'application/pdf' })
  Object.defineProperty(big, 'size', { value: 6 * 1024 * 1024 })
  await userEvent.upload(within(panel).getByLabelText('Tune list'), big)
  await userEvent.click(within(panel).getByRole('button', { name: 'Send' }))

  expect(within(panel).getByRole('alert')).toHaveTextContent('That file is over 5 MB.')
  expect(calls.some((call) => call.path === '/api/assistant/messages')).toBe(false)
})

test('with the month used up, it says when messages start again and nothing can be sent', async () => {
  status = { enabled: true, allowance: { used: 40, limit: 40, left: 0, startsAgain: '2027-01-01' } }
  const panel = await openIt()

  expect(within(panel).getByText("You've used this month's 40 messages. They start again on 1 January.")).toBeInTheDocument()
  await userEvent.type(within(panel).getByLabelText('Message'), 'Hello')
  expect(within(panel).getByRole('button', { name: 'Send' })).toBeDisabled()
})

test('the allowance line, and a proposed block as Birl saves it', () => {
  expect(allowanceLine({ used: 1, limit: 40, left: 39, startsAgain: '2027-01-01' })).toBe('39 of 40 messages left this month')
  expect(asSaved({ kind: 'TYPE', type: 'REEL', size: 3, count: 2 })).toMatchObject({ size: 6, count: 1 })
  expect(asSaved({ kind: 'TYPE', type: 'PIOBAIREACHD', count: 2 })).toMatchObject({ size: 1, count: 2 })
  expect(asSaved({ kind: 'FORMAT', format: 'msr' })).toMatchObject({ count: 1, size: null })
})
