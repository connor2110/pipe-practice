import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import { ArrowUp, MessageCircle, Paperclip } from 'lucide-react'
import {
  api, ApiError, CANT_REACH, type Allowance, type AssistantTurn, type ImportTune, type PlanBlock, type Proposal,
  type ProposalDone, type TonightAsk, type TuneType, type TuneTypeInfo,
} from '../api'
import { longDate, minutesAndSeconds, typeChip, typeHeading } from '../format'
import { useLoad } from '../useLoad'
import { useOnline } from '../useOnline'
import { useWide } from '../useWide'
import { Failed, Loader } from '../Waiting'
import { blockDetail, describe, oneItem, planSeconds, type Catalogue } from './Plans'

/** What the server reads (UploadedFile): bigger files are refused here, before they're sent. */
const MAX_FILE_BYTES = 5 * 1024 * 1024
export const ACCEPTED_FILES = '.docx,.pdf,.xlsx,.csv,.txt,.ics'
const FILE_TOO_BIG = 'That file is over 5 MB. I can read Word (.docx), PDF, Excel (.xlsx), CSV, plain text or calendar (.ics) files, up to 5 MB.'
/** The server keeps 40 turns of history, each up to 8,000 characters. */
const HISTORY_TURNS = 40
const TURN_CHARACTERS = 8000

/** The box a piper ticks to share a tune list (Connor, 8 Dec 2026), and what it means, under it. */
export const SHARE_LABEL = 'Share this list to help improve Birl'
export const SHARE_NOTE = "A copy is kept with your account so Birl's imports can get better. You can delete it in Settings."

/** The opt-in box: unticked until the piper ticks it. */
export function ShareBox({ checked, onChange }: { checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label className="share-box">
      <input type="checkbox" checked={checked} onChange={(event) => onChange(event.target.checked)} />
      <span>
        {SHARE_LABEL}
        <span className="share-note secondary">{SHARE_NOTE}</span>
      </span>
    </label>
  )
}

const INTRO = "Ask me to change your tunes, sets, plans or settings. I'll show you every change before it's saved."

/** One thing in the conversation: the piper's message, the assistant's answer, or a problem. */
type Entry =
  | { id: number; who: 'piper'; text: string; file?: string }
  | { id: number; who: 'assistant'; text: string; proposals: Proposal[] }
  | { id: number; who: 'problem'; text: string; retry?: () => void }

/** An entry before it has its id (Omit on each kind of entry, not on the union). */
type NewEntry = Entry extends infer E ? (E extends Entry ? Omit<E, 'id'> : never) : never

/** Where a proposal is: waiting for the piper, being saved, done (maybe undone), or turned down. */
type ProposalState =
  | { at: 'open' }
  | { at: 'saving' }
  | { at: 'done'; done: ProposalDone; undone?: ProposalDone; undoing?: boolean }
  | { at: 'cancelled' }

/** "1 January": the day the month's messages start again. */
function dayOf(isoDate: string): string {
  return new Date(`${isoDate}T12:00:00`).toLocaleDateString('en-GB', { day: 'numeric', month: 'long' })
}

/** "28 of 40 messages left this month", or, with none left, when they start again. */
export function allowanceLine(allowance: Allowance): string {
  if (allowance.left === 0) {
    return `You've used this month's ${allowance.limit} messages. They start again on ${dayOf(allowance.startsAgain)}.`
  }
  return `${allowance.left} of ${allowance.limit} messages left this month`
}

function base64(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result).replace(/^data:[^,]*,/, ''))
    reader.onerror = () => reject(reader.error ?? new Error('The file could not be read'))
    reader.readAsDataURL(file)
  })
}

/**
 * A proposed plan's blocks as Birl saves them (PlanService): several tunes of one type are one
 * block of that many, piobaireachd each an item of their own.
 */
export function asSaved(block: Partial<PlanBlock>): PlanBlock {
  const count = block.count ?? 1
  const base: PlanBlock = {
    kind: block.kind ?? 'FORMAT', format: block.format ?? null, type: block.type ?? null, size: block.size ?? null,
    fixedSetId: block.fixedSetId ?? null, count, label: block.label ?? null, minutes: block.minutes ?? null,
  }
  if (base.kind !== 'TYPE') return base
  const tunes = (block.size ?? 1) * count
  return base.type === 'PIOBAIREACHD' ? { ...base, size: 1, count: tunes } : { ...base, size: tunes, count: 1 }
}

/**
 * The assistant (DESIGN.md, "The assistant's screens"): a round button above the tab bar that
 * opens a panel, a full-height sheet on a phone and a side panel on a wide screen. Shown only
 * when the server has it switched on and the phone is online. The conversation lives here, in
 * the app, while it's open; the server keeps none of it.
 */
export function Assistant({ shown, onChanged, tonight }: {
  /** On one of the four main screens: not while playing, at the end of a session, or in Settings. */
  shown: boolean
  /** Something was saved or undone: the screens reload what they show. */
  onChanged: () => void
  /** Opening Tonight with a length and plan the assistant proposed: not while one's under way. */
  tonight?: TonightOpener
}) {
  const { online } = useOnline()
  const status = useLoad(() => api.assistant().catch(() => ({ enabled: false, allowance: null })), 'assistant')
  const [open, setOpen] = useState(false)
  // Opened at least once: from then the panel is kept, closed or not, with its conversation.
  const [opened, setOpened] = useState(false)
  const [allowance, setAllowance] = useState<Allowance | null>(null)

  if (status.state !== 'ready' || !status.value.enabled) return null
  const current = allowance ?? status.value.allowance
  return (
    <>
      {shown && online && !open && (
        <button type="button" className="assistant-button" aria-label="Assistant" onClick={() => {
          setOpen(true)
          setOpened(true)
        }}>
          <MessageCircle size={26} strokeWidth={1.75} aria-hidden="true" />
        </button>
      )}
      {/* Kept while closed, so the conversation is still there when it's opened again. */}
      {opened && (
        <div hidden={!open || !shown}>
          <Panel allowance={current} online={online} onAllowance={setAllowance} onChanged={onChanged}
            onClose={() => setOpen(false)} open={open && shown} tonight={tonight} />
        </div>
      )}
    </>
  )
}

/**
 * First run's import (DESIGN.md, "The assistant's screens", "First run"): the assistant's panel,
 * opened with the tune list the piper just picked, straight into its import preview. The round
 * button stays off at first run; this is the only way in there.
 */
export function AssistantImport({ file, shared = false, allowance: given, onAllowance, onChanged, onClose }: {
  file: File
  /** The piper ticked "Share this list" before picking it. */
  shared?: boolean
  /** This month's messages, as first run last knew them (its status, or the last reply's). */
  allowance: Allowance | null
  /** Each reply's allowance, so first run's next import starts from it, not from a stale count. */
  onAllowance?: (allowance: Allowance) => void
  onChanged: () => void
  onClose: () => void
}) {
  const { online } = useOnline()
  // Its own copy, kept up to date by each reply. No second look at the status: one that failed
  // would leave the piper with neither the panel nor the link.
  const [allowance, setAllowance] = useState<Allowance | null>(null)
  return (
    <Panel allowance={allowance ?? given} online={online} onAllowance={(now) => {
      setAllowance(now)
      onAllowance?.(now)
    }}
      onChanged={onChanged} onClose={onClose} open startWith={file} startShared={shared} />
  )
}

/** Whether Tonight can be opened now, and opening it with a length and plan. */
interface TonightOpener {
  canOpen: () => boolean
  open: (ask: TonightAsk) => boolean
}

function Panel({ allowance, online, open, onAllowance, onChanged, onClose, startWith, startShared = false, tonight }: {
  tonight?: TonightOpener
  allowance: Allowance | null
  online: boolean
  open: boolean
  onAllowance: (allowance: Allowance) => void
  onChanged: () => void
  onClose: () => void
  /** A tune list the piper has already picked (first run): sent at once, for its import preview. */
  startWith?: File
  /** Whether the piper shares that starting file (ticked before picking it). */
  startShared?: boolean
}) {
  const id = useId()
  const wide = useWide()
  // Why a starting file can't go, if it can't: said in the panel from the start, in place of sending.
  const startBlocked = startWith === undefined ? null
    : !online ? "You're offline. The assistant needs a connection."
      : allowance !== null && allowance.left === 0 ? allowanceLine(allowance) : null
  const [entries, setEntries] = useState<Entry[]>(() => startBlocked === null ? [] : [{ id: 0, who: 'problem', text: startBlocked }])
  const [states, setStates] = useState<Record<string, ProposalState>>({})
  const [chosen, setChosen] = useState<Record<string, Record<string, TuneType>>>({})
  // On a card of dates, the places the piper has ticked, by proposal (builder note 54); until they
  // touch a tick, the card's own.
  const [ticks, setTicks] = useState<Record<string, number[]>>({})
  const [text, setText] = useState('')
  const [file, setFile] = useState<File | null>(null)
  // "Share this list": unticked for each new file, until the piper ticks it.
  const [share, setShare] = useState(false)
  const [pending, setPending] = useState(false)
  const nextId = useRef(1)
  const box = useRef<HTMLTextAreaElement>(null)
  const picker = useRef<HTMLInputElement>(null)
  const end = useRef<HTMLDivElement>(null)
  // What the previews need to describe tunes and plans: loaded when the panel is first opened.
  const catalogue = useLoad(async () => {
    const [types, formats, fixedSets, settings] = await Promise.all([api.tuneTypes(), api.formats(), api.fixedSets(),
      api.settings()])
    const value: Catalogue = { types, formats, fixedSets, usualMinutes: settings.usualMinutes, advanced: settings.advanced ?? false }
    return { catalogue: value, restSeconds: settings.restSeconds ?? 120 }
  }, 'assistant-catalogue')

  // The latest onClose, so a new function from each render of the parent doesn't re-run the
  // effect below (which would take focus back to the message box after every answer).
  const close = useRef(onClose)
  useEffect(() => {
    close.current = onClose
  }, [onClose])

  // Once each time the panel opens: focus to the message box, and Escape to close.
  useEffect(() => {
    if (!open) return
    box.current?.focus()
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') close.current()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [open])

  useEffect(() => {
    end.current?.scrollIntoView?.({ block: 'end' })
  }, [entries, pending])

  const add = (entry: NewEntry) => setEntries((now) => [...now, { ...entry, id: nextId.current++ } as Entry])

  /**
   * The conversation so far as the server takes it: the words, the newest turns, and with each of
   * the assistant's the proposals it showed (the server says what each was and what the piper did
   * with it; without that, the assistant thought it had never sent them: builder note 41).
   */
  function history(): AssistantTurn[] {
    const turns: AssistantTurn[] = []
    for (const entry of entries) {
      if (entry.who === 'piper') turns.push({ role: 'user', text: entry.text.slice(0, TURN_CHARACTERS) })
      if (entry.who === 'assistant' && (entry.text.trim() !== '' || entry.proposals.length > 0)) {
        const text = entry.text.trim() === '' ? '(No words: only what I proposed.)' : entry.text
        turns.push({
          role: 'assistant', text: text.slice(0, TURN_CHARACTERS),
          ...(entry.proposals.length > 0 ? {
            proposals: entry.proposals.map((proposal) => ({ id: proposal.id, declined: states[proposal.id]?.at === 'cancelled' })),
          } : {}),
        })
      }
    }
    // The server takes turns in pairs from the piper first; drop any leading assistant turn.
    const recent = turns.slice(-HISTORY_TURNS)
    return recent[0]?.role === 'assistant' ? recent.slice(1) : recent
  }

  async function ask(message: string, attached: File | null, before: AssistantTurn[], shared = false) {
    setPending(true)
    try {
      const data = attached === null ? undefined : { name: attached.name, data: await base64(attached) }
      const reply = await api.askAssistant({ history: before, message, file: data, ...(data && shared ? { share: true } : {}) })
      onAllowance(reply.allowance)
      add({ who: 'assistant', text: reply.text, proposals: reply.proposals })
    } catch (error) {
      if (error instanceof ApiError && error.status === 429) {
        api.assistant().then((now) => now.allowance && onAllowance(now.allowance)).catch(() => undefined)
      }
      // The server's own sentences for what it refused (a file it can't read, none left this
      // month) and for Claude unreachable; for anything else, Birl couldn't be reached.
      const said = error instanceof ApiError && (error.status === 503 || (error.status >= 400 && error.status < 500))
      const retry = !(error instanceof ApiError) || error.status >= 500
      add({
        who: 'problem',
        text: said ? error.message : `${CANT_REACH} Nothing was changed.`,
        retry: retry ? () => {
          setEntries((now) => now.filter((entry) => entry.who !== 'problem'))
          void ask(message, attached, before, shared)
        } : undefined,
      })
    } finally {
      setPending(false)
    }
  }

  /** @param clearProblems the starting file, sent once possible: the line why it waited goes. */
  function send(attached: File | null = file, shared: boolean = share, clearProblems = false) {
    if (pending) return
    if (attached !== null && attached.size > MAX_FILE_BYTES) {
      add({ who: 'problem', text: FILE_TOO_BIG })
      return
    }
    const message = text.trim() || (attached !== null ? 'Add the tunes in this file.' : '')
    if (message === '') return
    const before = history()
    if (clearProblems) {
      setEntries((now) => now.filter((entry) => entry.who !== 'problem'))
    }
    add({ who: 'piper', text: message, file: attached?.name })
    setText('')
    setFile(null)
    setShare(false)
    void ask(message, attached, before, attached !== null && shared)
  }

  // A file picked before the panel opened (first run's "Add tunes from a file"): sent once, at once,
  // unless the send button's own checks (online, a message left this month) say no (startBlocked).
  // Held back for being offline, it goes when the phone is back online.
  const started = useRef(false)
  useEffect(() => {
    if (startWith === undefined || started.current || startBlocked !== null) return
    started.current = true
    send(startWith, startShared, true)
    // Once, when it can go; send reads the state of the render it runs after.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [startWith, online])

  async function apply(proposal: Proposal) {
    const ask = proposal.tonight
    if (ask && !(tonight?.canOpen() ?? false)) {
      add({ who: 'problem', text: "You've a session under way in Tonight: finish it there first, then ask again." })
      return
    }
    setStates((now) => ({ ...now, [proposal.id]: { at: 'saving' } }))
    try {
      const done = await api.applyProposal(proposal.id, chosen[proposal.id] ?? {},
        proposal.dates ? ticks[proposal.id] ?? ticked(proposal) : undefined)
      setStates((now) => ({ ...now, [proposal.id]: { at: 'done', done } }))
      if (ask && tonight?.open(ask)) {
        onClose()
        return
      }
      onChanged()
    } catch (error) {
      setStates((now) => ({ ...now, [proposal.id]: { at: 'open' } }))
      add({ who: 'problem', text: error instanceof ApiError && error.status < 500 ? error.message : `${CANT_REACH} Nothing was changed.` })
    }
  }

  async function undo(proposal: Proposal, done: ProposalDone) {
    setStates((now) => ({ ...now, [proposal.id]: { at: 'done', done, undoing: true } }))
    try {
      const undone = await api.undoProposal(proposal.id)
      setStates((now) => ({ ...now, [proposal.id]: { at: 'done', done, undone } }))
      onChanged()
    } catch (error) {
      setStates((now) => ({ ...now, [proposal.id]: { at: 'done', done } }))
      add({ who: 'problem', text: error instanceof ApiError && error.status < 500 ? error.message : `${CANT_REACH} Nothing was changed.` })
    }
  }

  const left = allowance?.left ?? 1
  const canSend = online && !pending && left > 0 && (text.trim() !== '' || file !== null)
  const ready = catalogue.state === 'ready' ? catalogue.value : null

  return (
    <section className={wide ? 'assistant-panel wide' : 'assistant-panel'} role="dialog" aria-modal={!wide}
      aria-labelledby={`${id}-title`}>
      <header className="assistant-header">
        <h2 id={`${id}-title`} className="assistant-title">Assistant</h2>
        <button type="button" className="link-button" onClick={onClose}>Close</button>
      </header>

      <div className="assistant-messages" aria-live="polite">
        {entries.length === 0 && (
          <div className="assistant-intro">
            <p>{INTRO}</p>
            <div className="chips">
              <button type="button" className="chip" onClick={() => picker.current?.click()}>Add tunes from a file</button>
              <button type="button" className="chip" onClick={() => {
                setText('Build me a plan for ')
                box.current?.focus()
              }}>Build a plan</button>
              <button type="button" className="chip" onClick={() => {
                setText('Pause ')
                box.current?.focus()
              }}>Pause or unpause tunes</button>
              <button type="button" className="chip" onClick={() => {
                setText("What haven't I played lately?")
                box.current?.focus()
              }}>What haven't I played lately?</button>
            </div>
          </div>
        )}
        {entries.map((entry) => {
          if (entry.who === 'piper') {
            return (
              <p key={entry.id} className="bubble mine">
                {entry.text}
                {entry.file && <span className="bubble-file">{entry.file}</span>}
              </p>
            )
          }
          if (entry.who === 'problem') {
            return (
              <div key={entry.id} className="assistant-problem" role="alert">
                <p>{entry.text}</p>
                {entry.retry && <button type="button" className="chip" onClick={entry.retry}>Try again</button>}
              </div>
            )
          }
          const plans = entry.proposals.filter((proposal) => proposal.plan !== null)
          return (
            <div key={entry.id} className="assistant-turn">
              {entry.text.trim() !== '' && <p className="bubble theirs">{entry.text}</p>}
              {entry.proposals.filter((proposal) => proposal.tunes !== null).map((proposal) => (
                <Outcome key={proposal.id} state={states[proposal.id]} proposal={proposal} undo={undo}>
                  {ready === null ? <Loader /> : (
                    <ImportPreview proposal={proposal} types={ready.catalogue.types} chosen={chosen[proposal.id] ?? {}}
                      saving={states[proposal.id]?.at === 'saving'}
                      onChoose={(name, type) => setChosen((now) => ({ ...now, [proposal.id]: { ...now[proposal.id], [name]: type } }))}
                      onApply={() => void apply(proposal)}
                      onCancel={() => setStates((now) => ({ ...now, [proposal.id]: { at: 'cancelled' } }))} />
                  )}
                </Outcome>
              ))}
              {entry.proposals.filter((proposal) => proposal.changes).map((proposal) => (
                <Outcome key={proposal.id} state={states[proposal.id]} proposal={proposal} undo={undo}>
                  {ready === null ? <Loader /> : (
                    <ChangesPreview proposal={proposal} types={ready.catalogue.types} saving={states[proposal.id]?.at === 'saving'}
                      onApply={() => void apply(proposal)}
                      onCancel={() => setStates((now) => ({ ...now, [proposal.id]: { at: 'cancelled' } }))} />
                  )}
                </Outcome>
              ))}
              {entry.proposals.filter((proposal) => proposal.change).map((proposal) => (
                <Outcome key={proposal.id} state={states[proposal.id]} proposal={proposal} undo={undo}>
                  <ChangePreview proposal={proposal} saving={states[proposal.id]?.at === 'saving'}
                    onApply={() => void apply(proposal)}
                    onCancel={() => setStates((now) => ({ ...now, [proposal.id]: { at: 'cancelled' } }))} />
                </Outcome>
              ))}
              {entry.proposals.filter((proposal) => proposal.dates).map((proposal) => (
                <Outcome key={proposal.id} state={states[proposal.id]} proposal={proposal} undo={undo}>
                  <DatesPreview proposal={proposal} ticks={ticks[proposal.id] ?? ticked(proposal)}
                    saving={states[proposal.id]?.at === 'saving'}
                    onTicks={(now) => setTicks((all) => ({ ...all, [proposal.id]: now }))}
                    onApply={() => void apply(proposal)}
                    onCancel={() => setStates((now) => ({ ...now, [proposal.id]: { at: 'cancelled' } }))} />
                </Outcome>
              ))}
              {entry.proposals.filter((proposal) => proposal.rotation).map((proposal) => (
                <Outcome key={proposal.id} state={states[proposal.id]} proposal={proposal} undo={undo}>
                  <RotationPreview proposal={proposal} saving={states[proposal.id]?.at === 'saving'}
                    onApply={() => void apply(proposal)}
                    onCancel={() => setStates((now) => ({ ...now, [proposal.id]: { at: 'cancelled' } }))} />
                </Outcome>
              ))}
              {plans.length > 0 && (ready === null ? <Loader /> : (
                <PlanPreviews plans={plans} states={states} catalogue={ready.catalogue} restSeconds={ready.restSeconds}
                  onSave={(chosenPlans) => chosenPlans.forEach((proposal) => void apply(proposal))}
                  onChange={() => box.current?.focus()} undo={undo} />
              ))}
            </div>
          )
        })}
        {pending && <Loader />}
        {catalogue.state === 'failed' && entries.some((entry) => entry.who === 'assistant' && entry.proposals.length > 0) && (
          <Failed message={catalogue.message} retry={catalogue.retry} />
        )}
        <div ref={end} />
      </div>

      <form className="assistant-bar" onSubmit={(event) => {
        event.preventDefault()
        send(file)
      }}>
        {file !== null && (
          <>
            <p className="assistant-attached">
              <span>{file.name}</span>
              <button type="button" className="link-button" onClick={() => {
                setFile(null)
                setShare(false)
              }}>Remove</button>
            </p>
            <ShareBox checked={share} onChange={setShare} />
          </>
        )}
        <div className="assistant-inputs">
          <button type="button" className="icon-button" aria-label="Attach a file" disabled={!online || left === 0}
            onClick={() => picker.current?.click()}>
            <Paperclip size={22} strokeWidth={1.75} aria-hidden="true" />
          </button>
          <input ref={picker} type="file" accept={ACCEPTED_FILES} hidden aria-label="Tune list" onChange={(event) => {
            setFile(event.target.files?.[0] ?? null)
            event.target.value = ''
          }} />
          <textarea ref={box} className="assistant-text" rows={1} maxLength={4000} aria-label="Message"
            placeholder="Message" value={text} onChange={(event) => setText(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === 'Enter' && !event.shiftKey) {
                event.preventDefault()
                send(file)
              }
            }} />
          <button type="submit" className="assistant-send" aria-label="Send" disabled={!canSend}>
            <ArrowUp size={22} strokeWidth={2} aria-hidden="true" />
          </button>
        </div>
        <p className="assistant-allowance secondary">
          {!online ? "You're offline. The assistant needs a connection." : allowance && allowanceLine(allowance)}
        </p>
      </form>
    </section>
  )
}

/**
 * A proposal once the piper has answered: one line saying what was done, with "Undo" under it
 * (DESIGN.md, "After a change"); before that, the preview itself.
 */
function Outcome({ state, proposal, undo, children }: {
  state: ProposalState | undefined
  proposal: Proposal
  undo: (proposal: Proposal, done: ProposalDone) => Promise<void>
  children: ReactNode
}) {
  if (state?.at === 'cancelled') {
    return <p className="assistant-done secondary">Nothing was saved.</p>
  }
  if (state?.at !== 'done') return <>{children}</>
  return (
    <div className="assistant-done">
      <p>{state.done.text}</p>
      {proposal.kind === 'TONIGHT' ? null : state.undone ? <p className="secondary">{state.undone.text}</p> : (
        <button type="button" className="link-button" disabled={state.undoing}
          onClick={() => void undo(proposal, state.done)}>Undo</button>
      )}
    </div>
  )
}

/**
 * An import's preview (DESIGN.md, "Import preview"): the counts, a card of what will be added by
 * type, and a card of the tunes needing a type, each with a gold "Choose type". Nothing is saved
 * until "Add".
 */
function ImportPreview({ proposal, types, chosen, saving, onChoose, onApply, onCancel }: {
  proposal: Proposal
  types: TuneTypeInfo[]
  chosen: Record<string, TuneType>
  saving: boolean
  onChoose: (name: string, type: TuneType) => void
  onApply: () => void
  onCancel: () => void
}) {
  const [all, setAll] = useState(false)
  const [choosing, setChoosing] = useState<string | null>(null)
  const tunes = proposal.tunes?.tunes ?? []
  const alreadyHave = proposal.tunes?.alreadyHave ?? []
  const typeOf = (tune: ImportTune) => tune.type ?? chosen[tune.name] ?? null
  const adding = tunes.filter((tune) => typeOf(tune) !== null)
  const needType = tunes.filter((tune) => tune.type === null)
  const stillNeed = needType.filter((tune) => chosen[tune.name] === undefined)
  const matched = tunes.filter((tune) => tune.source === 'CATALOGUE').length
  const nameOf = (type: TuneType | null) => types.find((info) => info.type === type)

  const counts = [
    `I found ${tunes.length} ${tunes.length === 1 ? 'tune' : 'tunes'}.`,
    matched > 0 ? `${matched} ${matched === 1 ? 'matches' : 'match'} the catalogue.` : '',
    needType.length > 0 ? `${needType.length} ${needType.length === 1 ? 'needs' : 'need'} a type from you.` : '',
    alreadyHave.length > 0 ? `${alreadyHave.length} you have already.` : '',
    'Nothing is saved yet.',
  ].filter((sentence) => sentence !== '').join(' ')

  const byType = new Map<TuneType, ImportTune[]>()
  for (const tune of adding) {
    const type = typeOf(tune) as TuneType
    byType.set(type, [...(byType.get(type) ?? []), tune])
  }

  return (
    <div className="assistant-preview">
      <p>{counts}</p>
      {adding.length > 0 && (
        <section className="assistant-card" aria-label="To add">
          <h3 className="assistant-card-title">To add</h3>
          <ul className="hairline-list">
            {[...byType.entries()].map(([type, list]) => {
              const info = nameOf(type)
              return (
                <li key={type} className="assistant-row">
                  <span>{info ? (list.length === 1 ? typeChip(info) : typeHeading(info)) : type}</span>
                  <span className="figures">{list.length}</span>
                </li>
              )
            })}
          </ul>
          {all ? (
            <ul className="hairline-list assistant-all">
              {adding.map((tune) => (
                <li key={tune.name} className="assistant-row">
                  <span className="tune-name">{tune.name}</span>
                  <span className="secondary">{typeChip(nameOf(typeOf(tune)) ?? { name: '' })}</span>
                </li>
              ))}
            </ul>
          ) : (
            <button type="button" className="link-button" onClick={() => setAll(true)}>See all</button>
          )}
        </section>
      )}
      {needType.length > 0 && (
        <section className="assistant-card" aria-label="Need a type">
          <h3 className="assistant-card-title">Need a type</h3>
          <ul className="hairline-list">
            {needType.map((tune) => (
              <li key={tune.name} className="assistant-row">
                <span className="tune-name">{tune.name}</span>
                {tune.choices && tune.choices.length > 0 && choosing !== tune.name ? (
                  <span className="assistant-choices">
                    {tune.choices.map((choice) => (
                      <button key={choice.type} type="button" aria-pressed={chosen[tune.name] === choice.type}
                        className="chip"
                        onClick={() => onChoose(tune.name, choice.type)}>
                        {typeChip(nameOf(choice.type) ?? { name: choice.type })}, from {choice.from === 'LIST' ? 'your list' : 'the catalogue'}
                      </button>
                    ))}
                    <button type="button" className="link-button" onClick={() => setChoosing(tune.name)}>Other</button>
                  </span>
                ) : choosing === tune.name ? (
                  <select aria-label={`Type for ${tune.name}`} autoFocus value={chosen[tune.name] ?? ''}
                    onChange={(event) => {
                      onChoose(tune.name, event.target.value as TuneType)
                      setChoosing(null)
                    }}>
                    <option value="" disabled>Choose a type</option>
                    {types.map((info) => <option key={info.type} value={info.type}>{typeChip(info)}</option>)}
                  </select>
                ) : chosen[tune.name] ? (
                  <button type="button" className="chip" onClick={() => setChoosing(tune.name)}>
                    {typeChip(nameOf(chosen[tune.name] ?? null) ?? { name: '' })}
                  </button>
                ) : (
                  <button type="button" className="tag tag-gold" onClick={() => setChoosing(tune.name)}>Choose type</button>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
      {alreadyHave.length > 0 && (
        <p className="secondary">Already in your tunes: {alreadyHave.join(', ')}</p>
      )}
      <div className="assistant-actions">
        <button type="button" className="primary-button" disabled={saving || adding.length === 0} onClick={onApply}>
          Add {adding.length} {adding.length === 1 ? 'tune' : 'tunes'}
        </button>
        {stillNeed.length > 0 && (
          <button type="button" className="chip" onClick={() => setChoosing(stillNeed[0]?.name ?? null)}>
            Fix the {stillNeed.length === 1 ? '1' : stillNeed.length} first
          </button>
        )}
        <button type="button" className="chip" disabled={saving} onClick={onCancel}>Cancel</button>
      </div>
    </div>
  )
}

/**
 * Archiving or restoring, the plans' order, or settings (builder note 33), as one preview: what
 * changes, each as it is and as it would be, then the action ("Archive 2 things") and "Don't".
 */
function ChangePreview({ proposal, saving, onApply, onCancel }: {
  proposal: Proposal
  saving: boolean
  onApply: () => void
  onCancel: () => void
}) {
  const change = proposal.change
  if (!change) return null
  return (
    <div className="assistant-preview">
      <section className="assistant-card" aria-label={change.action}>
        <h3 className="assistant-card-title">{change.title}</h3>
        <ul className="hairline-list">
          {change.lines.map((line) => (
            <li key={line.name} className="assistant-row assistant-change">
              <span className="tune-name">{line.name}</span>
              <span className="secondary">
                {line.after === '' ? line.before : line.before === '' ? line.after : `${line.before} → ${line.after}`}
              </span>
            </li>
          ))}
        </ul>
      </section>
      <div className="assistant-actions">
        <button type="button" className="primary-button" disabled={saving} onClick={onApply}>{change.action}</button>
        <button type="button" className="chip" disabled={saving} onClick={onCancel}>Don&apos;t</button>
      </div>
    </div>
  )
}

/**
 * Tunes to rename or retype (builder note 32): each as it is and as it would be, then "Change N
 * tunes" and "Don't". A yes has Undo, like every change the assistant makes.
 */
function ChangesPreview({ proposal, types, saving, onApply, onCancel }: {
  proposal: Proposal
  types: TuneTypeInfo[]
  saving: boolean
  onApply: () => void
  onCancel: () => void
}) {
  const changes = proposal.changes?.tunes ?? []
  if (changes.length === 0) return null
  const typeName = (type: TuneType) => typeChip(types.find((info) => info.type === type) ?? { name: type })
  const action = `Change ${changes.length} ${changes.length === 1 ? 'tune' : 'tunes'}`
  return (
    <div className="assistant-preview">
      <section className="assistant-card" aria-label={action}>
        <h3 className="assistant-card-title">To change</h3>
        <ul className="hairline-list">
          {changes.map((change) => (
            <li key={change.id} className="assistant-row assistant-change">
              <span className="tune-name">{change.nameBefore}</span>
              <span className="secondary">
                {change.name !== change.nameBefore && <>to {change.name}</>}
                {change.name !== change.nameBefore && change.type !== change.typeBefore && ', '}
                {change.type !== change.typeBefore && <>{typeName(change.typeBefore)} → {typeName(change.type)}</>}
              </span>
            </li>
          ))}
        </ul>
      </section>
      <div className="assistant-actions">
        <button type="button" className="primary-button" disabled={saving} onClick={onApply}>{action}</button>
        <button type="button" className="chip" disabled={saving} onClick={onCancel}>Don&apos;t</button>
      </div>
    </div>
  )
}

/**
 * A change that needs a yes (DESIGN.md): exactly what will change, naming the tunes, then the
 * action ("Pause 3 tunes") and "Don't". What it can't do, the assistant says in its own words.
 */
/** The places of a card's dates that are ticked as proposed. */
function ticked(proposal: Proposal): number[] {
  return (proposal.dates?.dates ?? []).flatMap((date, place) => date.ticked ? [place] : [])
}

/**
 * Dates to be ready for to add (builder note 54; DESIGN.md, "From a calendar"): each with its name
 * and date and a tick the piper can clear (or set, on one the assistant wasn't sure of); the
 * piper's own left out and named. Nothing is saved until they confirm, and Undo takes them all back.
 */
function DatesPreview({ proposal, ticks, saving, onTicks, onApply, onCancel }: {
  proposal: Proposal
  ticks: number[]
  saving: boolean
  onTicks: (ticks: number[]) => void
  onApply: () => void
  onCancel: () => void
}) {
  const dates = proposal.dates
  if (!dates) return null
  const count = ticks.length
  const action = count === 0 ? 'Add the dates' : `Add ${count} ${count === 1 ? 'date' : 'dates'}`
  return (
    <div className="assistant-preview">
      <section className="assistant-card" aria-label="Dates to add">
        <h3 className="assistant-card-title">Dates to be ready for</h3>
        {dates.dates.length > 0 && (
          <ul className="hairline-list">
            {dates.dates.map((date, place) => (
              <li key={`${date.day}-${date.name}`} className="assistant-row">
                <label className="date-tick">
                  <input type="checkbox" checked={ticks.includes(place)} disabled={saving}
                    onChange={(event) => onTicks(event.target.checked
                      ? [...ticks, place].sort((a, b) => a - b) : ticks.filter((one) => one !== place))} />
                  <span className="tune-name">{date.name}</span>
                  <span className="secondary figures">{longDate(date.day)}</span>
                </label>
              </li>
            ))}
          </ul>
        )}
        {dates.alreadyHave.length > 0 && (
          <p className="secondary">Already yours: {dates.alreadyHave.join('; ')}</p>
        )}
      </section>
      <div className="assistant-actions">
        <button type="button" className="primary-button" disabled={saving || count === 0} onClick={onApply}>{action}</button>
        <button type="button" className="chip" disabled={saving} onClick={onCancel}>Don&apos;t</button>
      </div>
    </div>
  )
}

function RotationPreview({ proposal, saving, onApply, onCancel }: {
  proposal: Proposal
  saving: boolean
  onApply: () => void
  onCancel: () => void
}) {
  const rotation = proposal.rotation
  if (!rotation) return null
  const count = rotation.tunes.length
  const tunes = `${count} ${count === 1 ? 'tune' : 'tunes'}`
  const action = rotation.inRotation ? `Unpause ${tunes}` : `Pause ${tunes}`
  return (
    <div className="assistant-preview">
      <section className="assistant-card" aria-label={action}>
        <h3 className="assistant-card-title">{rotation.inRotation ? 'To unpause' : 'To pause'}</h3>
        <ul className="hairline-list">
          {rotation.tunes.map((tune) => (
            <li key={tune.id} className="assistant-row"><span className="tune-name">{tune.name}</span></li>
          ))}
        </ul>
        {rotation.alreadySo.length > 0 && (
          <p className="secondary">
            {rotation.inRotation ? 'Already in rotation' : 'Already paused'}: {rotation.alreadySo.join(', ')}
          </p>
        )}
      </section>
      <div className="assistant-actions">
        <button type="button" className="primary-button" disabled={saving} onClick={onApply}>{action}</button>
        <button type="button" className="chip" disabled={saving} onClick={onCancel}>Don&apos;t</button>
      </div>
    </div>
  )
}

/**
 * Proposed plans (DESIGN.md, "Plan preview"): each a card with its name, its total time with
 * rests and its blocks; then "Save" for all of them, "Save one" on each when there are several,
 * and "Change something", which hands back to the message box.
 */
function PlanPreviews({ plans, states, catalogue, restSeconds, onSave, onChange, undo }: {
  plans: Proposal[]
  states: Record<string, ProposalState>
  catalogue: Catalogue
  restSeconds: number
  onSave: (plans: Proposal[]) => void
  onChange: () => void
  undo: (proposal: Proposal, done: ProposalDone) => Promise<void>
}) {
  const waiting = plans.filter((proposal) => (states[proposal.id]?.at ?? 'open') === 'open')
  const saving = plans.some((proposal) => states[proposal.id]?.at === 'saving')
  const several = plans.length > 1
  return (
    <div className="assistant-preview">
      {plans.map((proposal) => {
        const plan = proposal.plan
        if (plan === null) return null
        const blocks = plan.plan.blocks.map(asSaved)
        const state = states[proposal.id]
        return (
          <Outcome key={proposal.id} state={state} proposal={proposal} undo={undo}>
            <section className="assistant-card" aria-label={plan.plan.name}>
              <h3 className="assistant-card-title">{plan.plan.name}</h3>
              <p className="secondary figures">
                {plan.before ? `Changes ${plan.before.name}. ` : ''}About {minutesAndSeconds(Math.round(planSeconds(blocks, catalogue, restSeconds)))} with rests
              </p>
              <ol className="hairline-list">
                {blocks.map((block, index) => (
                  <li key={index} className="assistant-row">
                    <span className="block-label">
                      {describe(block, catalogue)}{!oneItem(block) && block.count > 1 ? ` × ${block.count}` : ''}
                    </span>
                    <span className="secondary">{blockDetail(block, catalogue)}</span>
                  </li>
                ))}
              </ol>
              {several && (state?.at ?? 'open') === 'open' && (
                <button type="button" className="chip" disabled={saving} onClick={() => onSave([proposal])}>Save this one</button>
              )}
            </section>
          </Outcome>
        )
      })}
      {waiting.length > 0 && (
        <div className="assistant-actions">
          <button type="button" className="primary-button" disabled={saving} onClick={() => onSave(waiting)}>
            {waiting.length === 1 ? `Save ${waiting[0]?.plan?.plan.name ?? 'it'}`
              : waiting.length === 2 ? 'Save both plans' : `Save all ${waiting.length} plans`}
          </button>
          <button type="button" className="chip" disabled={saving} onClick={onChange}>Change something</button>
        </div>
      )}
    </div>
  )
}
