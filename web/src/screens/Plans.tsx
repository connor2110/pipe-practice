import { useState } from 'react'
import { ArrowDown, ArrowUp, GripVertical, Minus, Plus } from 'lucide-react'
import { friendlyError, api, type FixedSet, type Format, type PlanBlock, type SessionPlan, type TuneType, type TuneTypeInfo,  } from '../api'
import { minutesAndSeconds, pluralOf, titleCase, typeChip } from '../format'
import { Sheet } from '../Sheet'
import { useLoad } from '../useLoad'
import { moved, useReorder } from '../useReorder'
import { Failed, PlaceholderRows } from '../Waiting'

/** What the editor needs to describe blocks and their rough lengths. */
export interface Catalogue {
  types: TuneTypeInfo[]
  formats: Format[]
  fixedSets: FixedSet[]
  usualMinutes: number
  /** Advanced is on: timed blocks (a warm-up) can be added. */
  advanced: boolean
}

/**
 * Session plans: one tab per plan and which is next in the rotation. A plan is its blocks in
 * order, each with how many; "Add block" adds one, and the footer sets the plan's rough total
 * against the usual session length.
 */
export function Plans({ date, buildOwn = false }: {
  date: string
  /** From the first run's "Build my own": a new, empty plan, with "Add a block" open. */
  buildOwn?: boolean
}) {
  const [version, setVersion] = useState(0)
  const loaded = useLoad(() => Promise.all([api.plans(), api.progress(date), api.tuneTypes(), api.formats(),
    api.fixedSets(), api.settings()]), `${date}-${version}`)
  const [chosen, setChosen] = useState<number | 'new' | null>(null)
  // While the rotation is being reordered: the plans' ids in the new order.
  const [order, setOrder] = useState<number[] | null>(null)

  if (loaded.state === 'loading') {
    // A list loading: placeholder rows, no loader (DESIGN.md).
    return <main className="screen" aria-busy="true"><h1 className="title main-title">Plans</h1><PlaceholderRows /></main>
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title main-title">Plans</h1>
        <Failed message={loaded.message} retry={loaded.retry} />
      </main>
    )
  }
  const [plans, progress, types, formats, fixedSets, settings] = loaded.value
  const catalogue: Catalogue = { types, formats, fixedSets, usualMinutes: settings.usualMinutes,
    advanced: settings.advanced ?? false }
  const plan = chosen === 'new' ? null : plans.find((p) => p.id === chosen) ?? plans[0] ?? null
  const saved = (id?: number) => {
    setChosen(id ?? null)
    setVersion(version + 1)
  }

  return (
    <main className="screen">
      <h1 className="title main-title">Plans</h1>
      <div className="chips" role="tablist" aria-label="Session plans">
        {plans.map((p) => (
          <button key={p.id} type="button" role="tab" className="chip" aria-selected={chosen !== 'new' && p.id === plan?.id}
            onClick={() => setChosen(p.id)}>
            {p.name}
          </button>
        ))}
        <button type="button" role="tab" className="chip" aria-selected={chosen === 'new' || plans.length === 0}
          onClick={() => setChosen('new')}>
          New Plan
        </button>
      </div>
      {progress.nextPlan && (
        <p className="secondary title-row">
          <span>Next in the rotation: {progress.nextPlan.name}</span>
          {plans.length > 1 && order === null && (
            <button type="button" className="link-button" onClick={() => setOrder(plans.map((p) => p.id))}>
              Change the Order
            </button>
          )}
        </p>
      )}
      {order !== null && (
        <RotationOrder plans={plans} order={order} onChange={setOrder} onDone={() => {
          setOrder(null)
          setVersion(version + 1)
        }} />
      )}
      {plans.length === 0 && chosen !== 'new' && (
        <p className="secondary">A plan is the shape of a session: a few 3/4 marches, then MSRs, then a piobaireachd.</p>
      )}
      <PlanEditor key={plan?.id ?? 'new'} plan={plan} catalogue={catalogue} suggestedName={nextPlanName(plans.map((p) => p.name))}
        onSaved={saved} startAdding={buildOwn && plan === null} />
    </main>
  )
}

function PlanEditor({ plan, catalogue, suggestedName, onSaved, startAdding = false }: {
  plan: SessionPlan | null
  catalogue: Catalogue
  suggestedName: string
  onSaved: (id?: number) => void
  /** Whether "Add a block" is open from the start (a new plan from "Build my own"). */
  startAdding?: boolean
}) {
  const [name, setName] = useState(plan?.name ?? suggestedName)
  const [blocks, setBlocks] = useState<PlanBlock[]>(plan?.blocks ?? [])
  const [moving, setMoving] = useState<number | null>(null)
  const [adding, setAdding] = useState(startAdding)
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  const changed = plan === null || name !== plan.name || JSON.stringify(blocks) !== JSON.stringify(plan.blocks)
  const total = blocks.reduce((sum, block) => sum + roughLength(block, catalogue) * block.count, 0)

  // For several tunes of one type, "how many" is how many tunes: one block, however many
  // (Connor, 5 Dec 2026). A piobaireachd is an item of its own, so there it's how many of them,
  // each of one tune. For anything else it's how many of the block.
  function setCount(index: number, count: number) {
    setBlocks(count === 0 ? blocks.filter((_, i) => i !== index)
      : blocks.map((block, i) => (i !== index ? block
        : oneItem(block) ? { ...block, size: count, count: 1 }
          : block.kind === 'TYPE' ? { ...block, size: 1, count } : { ...block, count })))
    setMoving(null)
  }

  function move(index: number, by: number) {
    const to = index + by
    if (to < 0 || to >= blocks.length) return
    setBlocks(moved(blocks, index, to))
    setMoving(to)
  }
  const reorder = useReorder({
    count: blocks.length,
    onMove: (from, to) => {
      setBlocks(moved(blocks, from, to))
      setMoving(moving === from ? to : null)
    },
    describe: (index) => {
      const block = blocks[index]
      return block ? describe(block, catalogue) : 'A block'
    },
  })

  // While a save is on its way: "Saving…", and it can't be pressed twice (DESIGN.md).
  const [saving, setSaving] = useState(false)

  async function save() {
    if (saving) return
    setSaving(true)
    try {
      const body = { name: name.trim(), blocks }
      const result = plan ? await api.changePlan(plan.id, body, plan.version) : await api.addPlan(body)
      onSaved(result.id)
    } catch (error) {
      setProblem(friendlyError(error))
    } finally {
      setSaving(false)
    }
  }

  async function remove() {
    if (!plan) return
    try {
      await api.archive('plans', plan.id)
      onSaved()
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  return (
    <section aria-label={plan ? plan.name : 'New Plan'}>
      <label className="field">
        <span className="field-label">Name</span>
        <input className="text-input" type="text" value={name} onChange={(event) => setName(event.target.value)} />
      </label>

      <ol className="hairline-list">
        {blocks.map((block, index) => {
          const what = describe(block, catalogue)
          return (
            <li key={index} className="block-row" {...reorder.row(index)}>
              <button type="button" className="grip" aria-pressed={moving === index}
                aria-label={`Move ${what}`} {...reorder.grip(index, () => setMoving(moving === index ? null : index))}>
                <GripVertical size={20} aria-hidden="true" />
              </button>
              <span className="block-text">
                <span>{what}</span>
                <span className="secondary block-detail">{detail(block, catalogue)}</span>
              </span>
              {moving === index ? (
                <span className="stepper">
                  <button type="button" className="chip" aria-label={`Move ${what} up`} disabled={index === 0}
                    onClick={() => move(index, -1)}><ArrowUp size={18} aria-hidden="true" /></button>
                  <button type="button" className="chip" aria-label={`Move ${what} down`}
                    disabled={index === blocks.length - 1} onClick={() => move(index, 1)}>
                    <ArrowDown size={18} aria-hidden="true" />
                  </button>
                </span>
              ) : (
                <span className="stepper" role="group" aria-label={`How many: ${what}`}>
                  <button type="button" className="chip"
                    aria-label={howMany(block) === 1 ? `Take out ${what}` : `One fewer ${what}`}
                    onClick={() => setCount(index, howMany(block) - 1)}><Minus size={18} aria-hidden="true" /></button>
                  <span className="figures stepper-value">{howMany(block)}</span>
                  <button type="button" className="chip" aria-label={`One more ${what}`} disabled={howMany(block) >= 20}
                    onClick={() => setCount(index, howMany(block) + 1)}><Plus size={18} aria-hidden="true" /></button>
                </span>
              )}
            </li>
          )
        })}
      </ol>
      {reorder.announcer}

      <button type="button" className="chip add-block" onClick={() => setAdding(true)}>Add Block</button>
      {adding && (
        <AddBlock catalogue={catalogue} onAdd={(block) => {
          setBlocks([...blocks, block])
          setAdding(false)
        }} onCancel={() => setAdding(false)} />
      )}

      <p className="secondary figures">
        Usual length {minutesAndSeconds(catalogue.usualMinutes * 60)}; this plan about {minutesAndSeconds(Math.round(total))}
      </p>
      {problem && <p role="alert">{problem}</p>}
      {changed && (
        <button type="button" className="primary-button" disabled={saving || blocks.length === 0 || name.trim() === ''}
          onClick={save}>
          {saving ? 'Saving…' : 'Save'}
        </button>
      )}
      {plan && !confirming && (
        <button type="button" className="link-button delete-link" onClick={() => setConfirming(true)}>Archive This Plan</button>
      )}
      {plan && confirming && (
        <div className="confirm" role="group" aria-label="Archive this plan?">
          <p>Archive {plan.name}? It leaves the rotation, and you can restore it from Archived, at the foot of
            Repertoire. Sessions already played keep their place in the log.</p>
          <div className="outlined-pair">
            <button type="button" className="chip" onClick={remove}>Archive It</button>
            <button type="button" className="chip" onClick={() => setConfirming(false)}>Keep It</button>
          </div>
        </div>
      )}
    </section>
  )
}

/**
 * The order the plans rotate in (A, B, C, A...). Each move, by dragging the grip, its arrow keys
 * or the arrows, is saved straight away; if the save fails, the plan goes back and says so. One
 * move is saved at a time: while it is, the others wait, so the saved order is always the one on
 * screen and a failure goes back to the order last saved.
 */
function RotationOrder({ plans, order, onChange, onDone }: {
  plans: SessionPlan[]
  order: number[]
  onChange: (order: number[]) => void
  onDone: () => void
}) {
  const [problem, setProblem] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const name = (id: number) => plans.find((plan) => plan.id === id)?.name ?? 'A plan'
  async function move(from: number, to: number) {
    if (saving || to < 0 || to >= order.length || to === from) return
    const before = order
    const next = moved(order, from, to)
    onChange(next)
    setProblem(null)
    setSaving(true)
    try {
      await api.reorderPlans(next)
    } catch {
      onChange(before)
      setProblem(`Couldn't save the new order, so ${name(order[from] ?? -1)} is back where it was.`)
    } finally {
      setSaving(false)
    }
  }
  const reorder = useReorder({
    count: order.length,
    onMove: (from, to) => void move(from, to),
    describe: (index) => name(order[index] ?? -1),
    disabled: saving,
  })
  return (
    <section className="choice" aria-label="Rotation order">
      <p>The plans take turns in this order.</p>
      <ol className="hairline-list">
        {order.map((id, index) => (
          <li key={id} className="block-row" {...reorder.row(index)}>
            <button type="button" className="grip" aria-label={`Move ${name(id)}`} {...reorder.grip(index)}>
              <GripVertical size={20} aria-hidden="true" />
            </button>
            <span className="block-text">{index + 1}. {name(id)}</span>
            <span className="stepper">
              <button type="button" className="chip" aria-label={`Move ${name(id)} up`} disabled={saving || index === 0}
                onClick={() => void move(index, index - 1)}><ArrowUp size={18} aria-hidden="true" /></button>
              <button type="button" className="chip" aria-label={`Move ${name(id)} down`}
                disabled={saving || index === order.length - 1} onClick={() => void move(index, index + 1)}>
                <ArrowDown size={18} aria-hidden="true" />
              </button>
            </span>
          </li>
        ))}
      </ol>
      {reorder.announcer}
      {problem && <p role="alert">{problem}</p>}
      {/* Done waits for a move being saved, so a failure is still here to be read. */}
      <button type="button" className="chip" disabled={saving} onClick={onDone}>Done</button>
    </section>
  )
}

/** Choosing a block to add: a format, a number of tunes of a type, any fixed set, or one set. */
/**
 * Add a block to a plan (DESIGN.md): a sheet in three groups, sets the app puts together (the
 * formats), tunes of one type (with how many make one item), and fixed sets (any, or a named
 * one). Tapping one adds it at the end; the plan screen then sets where it goes and how many.
 */
function AddBlock({ catalogue, onAdd, onCancel }: {
  catalogue: Catalogue
  onAdd: (block: PlanBlock) => void
  onCancel: () => void
}) {
  const [size, setSize] = useState(1)
  // A timed block: the piper's own name, with suggestions, and how many minutes.
  const [label, setLabel] = useState('Warm-up')
  const [minutes, setMinutes] = useState(5)
  const empty = { format: null, type: null, size: null, fixedSetId: null, count: 1 }
  const row = (key: string, words: string, block: PlanBlock, detail?: string) => (
    <li key={key}>
      <button type="button" className="tune-row row-button" onClick={() => onAdd(block)}>
        <span className="block-text">
          <span className="tune-name">{words}</span>
          {detail && <span className="secondary block-detail">{detail}</span>}
        </span>
      </button>
    </li>
  )
  return (
    <Sheet title="Add a Block" onClose={onCancel}>
      <section aria-label="Sets the App Puts Together">
        <h3 className="block-label group-heading">Sets the App Puts Together</h3>
        <ul className="hairline-list">
          {catalogue.formats.map((f) => row(`format-${f.id}`, f.name, { ...empty, kind: 'FORMAT', format: f.id }))}
        </ul>
      </section>
      <section aria-label="Tunes of One Type">
        <h3 className="block-label group-heading">Tunes of One Type</h3>
        <div className="stepper-row">
          <span id="set-size">Tunes in Each</span>
          <span className="stepper" role="group" aria-labelledby="set-size">
            <button type="button" className="chip" aria-label="One tune fewer" disabled={size <= 1} onClick={() => setSize(size - 1)}>
              <Minus size={18} aria-hidden="true" />
            </button>
            <span className="figures stepper-value">{size}</span>
            <button type="button" className="chip" aria-label="One tune more" disabled={size >= 20} onClick={() => setSize(size + 1)}>
              <Plus size={18} aria-hidden="true" />
            </button>
          </span>
        </div>
        <ul className="hairline-list">
          {catalogue.types.map((t) => row(`type-${t.type}`, typeChip(t), { ...empty, kind: 'TYPE', type: t.type, size }))}
        </ul>
      </section>
      <section aria-label="Fixed Sets">
        <h3 className="block-label group-heading">Fixed Sets</h3>
        <ul className="hairline-list">
          {row('any-set', 'Any Fixed Set', { ...empty, kind: 'ANY_FIXED_SET' }, 'The set most behind, each time')}
          {catalogue.fixedSets.map((set) => row(`set-${set.id}`, set.name, { ...empty, kind: 'FIXED_SET', fixedSetId: set.id }))}
        </ul>
      </section>
      {catalogue.advanced && (
        <section aria-label="A Timed Block">
          <h3 className="block-label group-heading">A Timed Block</h3>
          <p className="secondary">A warm-up or technique: it counts towards the session's time, but isn't logged.</p>
          <label className="field">
            <span className="field-label">Name</span>
            <input className="text-input" type="text" value={label} maxLength={40}
              onChange={(event) => setLabel(event.target.value)} />
          </label>
          <div className="chips" role="group" aria-label="Suggested names">
            {['Warm-up', 'Technique'].map((name) => (
              <button key={name} type="button" className="chip" aria-pressed={label === name} onClick={() => setLabel(name)}>
                {name}
              </button>
            ))}
          </div>
          <div className="stepper-row">
            <span id="timed-minutes">Minutes</span>
            <span className="stepper" role="group" aria-labelledby="timed-minutes">
              <button type="button" className="chip" aria-label="One minute fewer" disabled={minutes <= 1}
                onClick={() => setMinutes(minutes - 1)}><Minus size={18} aria-hidden="true" /></button>
              <span className="figures stepper-value">{minutes}</span>
              <button type="button" className="chip" aria-label="One minute more" disabled={minutes >= 60}
                onClick={() => setMinutes(minutes + 1)}><Plus size={18} aria-hidden="true" /></button>
            </span>
          </div>
          <button type="button" className="chip" disabled={label.trim() === ''}
            onClick={() => onAdd({ ...empty, kind: 'TIMED', label: label.trim(), minutes })}>
            Add {label.trim() || 'It'}, {minutes} min
          </button>
        </section>
      )}
      <button type="button" className="chip wide-chip" onClick={onCancel}>Cancel</button>
    </Sheet>
  )
}

/**
 * How many the plan editor's stepper shows: for several tunes of one type, the tunes in the one
 * block (however a plan saved before stored them); for anything else, how many of the block.
 */
export function howMany(block: PlanBlock): number {
  return block.kind === 'TYPE' ? (block.size ?? 1) * block.count : block.count
}

/** Whether the block's tunes are one item: tunes of one type, but not piobaireachd (each its own). */
export function oneItem(block: PlanBlock): boolean {
  return block.kind === 'TYPE' && block.type !== 'PIOBAIREACHD'
}

/** "MSR", "3/4 Marches", "Piobaireachd", "Any Fixed Set", "Practice Medley" (builder note 62). */
export function describe(block: PlanBlock, catalogue: Pick<Catalogue, 'types' | 'formats' | 'fixedSets'>): string {
  switch (block.kind) {
    case 'FORMAT':
      return catalogue.formats.find((format) => format.id === block.format)?.name ?? 'A Format'
    case 'TYPE': {
      const name = catalogue.types.find((type) => type.type === block.type)?.name ?? 'tunes'
      return titleCase(oneItem(block) && howMany(block) > 1 ? pluralOf(name) : name)
    }
    case 'ANY_FIXED_SET':
      return 'Any Fixed Set'
    case 'FIXED_SET':
      return catalogue.fixedSets.find((set) => set.id === block.fixedSetId)?.name ?? 'A Fixed Set'
    case 'TIMED':
      return block.label ?? 'Warm-up'
  }
}

/** "Set of 3, about 1:10 each", "About 3:45", "One of 2 sets, about 3:30". */
function detail(block: PlanBlock, catalogue: Catalogue): string {
  const each = minutesAndSeconds(Math.round(roughLength(block, catalogue)))
  if (oneItem(block) && howMany(block) > 1) {
    // One block, its time the tunes' added together (Connor, 5 Dec 2026).
    const all = roughLength({ ...block, size: howMany(block), count: 1 }, catalogue)
    return `${howMany(block)} tunes, about ${minutesAndSeconds(Math.round(all))}`
  }
  if (block.kind === 'TIMED') {
    return `${block.minutes ?? 0} min, not logged`
  }
  if (block.kind === 'ANY_FIXED_SET') {
    const sets = catalogue.fixedSets.filter((set) => set.inRotation).length
    return sets === 0 ? 'No fixed sets in rotation yet' : `The set most behind, about ${each}`
  }
  return `About ${each}`
}

/** Roughly how long one item of a block takes, from the usual lengths (a piobaireachd: medium). */
function roughLength(block: PlanBlock, catalogue: Catalogue): number {
  const usual = (type: TuneType | null) => {
    const info = catalogue.types.find((t) => t.type === type)
    return info?.defaultLengthSeconds ?? info?.lengthChoices?.find((c) => c.size === 'MEDIUM')?.lengthSeconds ?? 0
  }
  switch (block.kind) {
    case 'FORMAT':
      return (catalogue.formats.find((f) => f.id === block.format)?.slots ?? []).reduce((sum, type) => sum + usual(type), 0)
    case 'TYPE':
      return usual(block.type) * (block.size ?? 1)
    case 'ANY_FIXED_SET': {
      const sets = catalogue.fixedSets.filter((set) => set.inRotation)
      return sets.length === 0 ? 0 : sets.reduce((sum, set) => sum + set.lengthSeconds, 0) / sets.length
    }
    case 'FIXED_SET':
      return catalogue.fixedSets.find((set) => set.id === block.fixedSetId)?.lengthSeconds ?? 0
    case 'TIMED':
      return (block.minutes ?? 0) * 60
  }
}

/**
 * Roughly how long a plan takes, rests included (DESIGN.md, "Plan preview"): its blocks' rough
 * lengths, and a rest between one item and the next.
 */
export function planSeconds(blocks: PlanBlock[], catalogue: Catalogue, restSeconds: number): number {
  const playing = blocks.reduce((sum, block) => sum + roughLength(block, catalogue) * block.count, 0)
  const items = blocks.reduce((sum, block) => sum + (oneItem(block) ? 1 : block.count), 0)
  return playing + restSeconds * Math.max(items - 1, 0)
}

/** "About 3:45" and the like: how one block reads in the editor and in the assistant's preview. */
export { detail as blockDetail }

/** A name for a new plan no plan has yet: "Plan A" to "Plan Z", then "Plan 27" and on. */
export function nextPlanName(taken: string[]): string {
  const used = new Set(taken)
  for (let letter = 0; letter < 26; letter++) {
    const name = `Plan ${String.fromCharCode(65 + letter)}`
    if (!used.has(name)) return name
  }
  let n = 27
  while (used.has(`Plan ${n}`)) n++
  return `Plan ${n}`
}
