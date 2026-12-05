import { useState } from 'react'
import { ArrowDown, ArrowUp, GripVertical, Minus, Plus } from 'lucide-react'
import {
  api, ApiError, type FixedSet, type Format, type PlanBlock, type SessionPlan, type TuneType, type TuneTypeInfo,
} from '../api'
import { minutesAndSeconds } from '../format'
import { useLoad } from '../useLoad'

/** What the editor needs to describe blocks and their rough lengths. */
interface Catalogue {
  types: TuneTypeInfo[]
  formats: Format[]
  fixedSets: FixedSet[]
  usualMinutes: number
}

/**
 * Session plans: one tab per plan and which is next in the rotation. A plan is its blocks in
 * order, each with how many; "Add block" adds one, and the footer sets the plan's rough total
 * against the usual session length.
 */
export function Plans({ date }: { date: string }) {
  const [version, setVersion] = useState(0)
  const loaded = useLoad(() => Promise.all([api.plans(), api.progress(date), api.tuneTypes(), api.formats(),
    api.fixedSets(), api.settings()]), `${date}-${version}`)
  const [chosen, setChosen] = useState<number | 'new' | null>(null)
  // While the rotation is being reordered: the plans' ids in the new order.
  const [order, setOrder] = useState<number[] | null>(null)

  if (loaded.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title">Plans</h1>
        <p role="alert">{loaded.message}</p>
      </main>
    )
  }
  const [plans, progress, types, formats, fixedSets, settings] = loaded.value
  const catalogue: Catalogue = { types, formats, fixedSets, usualMinutes: settings.usualMinutes }
  const plan = chosen === 'new' ? null : plans.find((p) => p.id === chosen) ?? plans[0] ?? null
  const saved = (id?: number) => {
    setChosen(id ?? null)
    setVersion(version + 1)
  }

  return (
    <main className="screen">
      <h1 className="title">Plans</h1>
      <div className="chips" role="tablist" aria-label="Session plans">
        {plans.map((p) => (
          <button key={p.id} type="button" role="tab" className="chip" aria-selected={chosen !== 'new' && p.id === plan?.id}
            onClick={() => setChosen(p.id)}>
            {p.name}
          </button>
        ))}
        <button type="button" role="tab" className="chip" aria-selected={chosen === 'new' || plans.length === 0}
          onClick={() => setChosen('new')}>
          New plan
        </button>
      </div>
      {progress.nextPlan && (
        <p className="secondary title-row">
          <span>Next in the rotation: {progress.nextPlan.name}</span>
          {plans.length > 1 && order === null && (
            <button type="button" className="link-button" onClick={() => setOrder(plans.map((p) => p.id))}>
              Change the order
            </button>
          )}
        </p>
      )}
      {order !== null && (
        <RotationOrder plans={plans} order={order} onChange={setOrder} onCancel={() => setOrder(null)}
          onSaved={() => {
            setOrder(null)
            setVersion(version + 1)
          }} />
      )}
      {plans.length === 0 && chosen !== 'new' && (
        <p className="secondary">A plan is the shape of a session: a few 3/4 marches, then MSRs, then a piobaireachd.</p>
      )}
      <PlanEditor key={plan?.id ?? 'new'} plan={plan} catalogue={catalogue} suggestedName={nextPlanName(plans.map((p) => p.name))}
        onSaved={saved} />
    </main>
  )
}

function PlanEditor({ plan, catalogue, suggestedName, onSaved }: {
  plan: SessionPlan | null
  catalogue: Catalogue
  suggestedName: string
  onSaved: (id?: number) => void
}) {
  const [name, setName] = useState(plan?.name ?? suggestedName)
  const [blocks, setBlocks] = useState<PlanBlock[]>(plan?.blocks ?? [])
  const [moving, setMoving] = useState<number | null>(null)
  const [adding, setAdding] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  const changed = plan === null || name !== plan.name || JSON.stringify(blocks) !== JSON.stringify(plan.blocks)
  const total = blocks.reduce((sum, block) => sum + roughLength(block, catalogue) * block.count, 0)

  function setCount(index: number, count: number) {
    setBlocks(count === 0 ? blocks.filter((_, i) => i !== index)
      : blocks.map((block, i) => (i === index ? { ...block, count } : block)))
    setMoving(null)
  }

  function move(index: number, by: number) {
    const to = index + by
    if (to < 0 || to >= blocks.length) return
    const next = [...blocks]
    const [block] = next.splice(index, 1)
    if (block) next.splice(to, 0, block)
    setBlocks(next)
    setMoving(to)
  }

  async function save() {
    try {
      const body = { name: name.trim(), blocks }
      const result = plan ? await api.changePlan(plan.id, body) : await api.addPlan(body)
      onSaved(result.id)
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  async function remove() {
    if (!plan) return
    try {
      await api.deletePlan(plan.id)
      onSaved()
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  return (
    <section aria-label={plan ? plan.name : 'New plan'}>
      <label className="field">
        <span className="field-label">Name</span>
        <input className="text-input" type="text" value={name} onChange={(event) => setName(event.target.value)} />
      </label>

      <ol className="hairline-list">
        {blocks.map((block, index) => {
          const what = describe(block, catalogue)
          return (
            <li key={index} className="block-row">
              <button type="button" className="grip" aria-pressed={moving === index}
                aria-label={`Move ${what}`} onClick={() => setMoving(moving === index ? null : index)}>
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
                    aria-label={block.count === 1 ? `Take out ${what}` : `One fewer ${what}`}
                    onClick={() => setCount(index, block.count - 1)}><Minus size={18} aria-hidden="true" /></button>
                  <span className="figures stepper-value">{block.count}</span>
                  <button type="button" className="chip" aria-label={`One more ${what}`} disabled={block.count >= 20}
                    onClick={() => setCount(index, block.count + 1)}><Plus size={18} aria-hidden="true" /></button>
                </span>
              )}
            </li>
          )
        })}
      </ol>

      {adding ? (
        <AddBlock catalogue={catalogue} onAdd={(block) => {
          setBlocks([...blocks, block])
          setAdding(false)
        }} onCancel={() => setAdding(false)} />
      ) : (
        <button type="button" className="chip add-block" onClick={() => setAdding(true)}>Add block</button>
      )}

      <p className="secondary figures">
        Usual length {minutesAndSeconds(catalogue.usualMinutes * 60)}; this plan about {minutesAndSeconds(Math.round(total))}
      </p>
      {problem && <p role="alert">{problem}</p>}
      {changed && (
        <button type="button" className="primary-button" disabled={blocks.length === 0 || name.trim() === ''}
          onClick={save}>
          Save
        </button>
      )}
      {plan && !confirming && (
        <button type="button" className="link-button delete-link" onClick={() => setConfirming(true)}>Delete this plan</button>
      )}
      {plan && confirming && (
        <div className="confirm" role="group" aria-label="Delete this plan?">
          <p>Delete {plan.name}? Sessions already played keep their place in the log.</p>
          <div className="outlined-pair">
            <button type="button" className="chip" onClick={remove}>Delete it</button>
            <button type="button" className="chip" onClick={() => setConfirming(false)}>Keep it</button>
          </div>
        </div>
      )}
    </section>
  )
}

/** The order the plans rotate in (A, B, C, A...), moved up or down, then saved. */
function RotationOrder({ plans, order, onChange, onCancel, onSaved }: {
  plans: SessionPlan[]
  order: number[]
  onChange: (order: number[]) => void
  onCancel: () => void
  onSaved: () => void
}) {
  const [problem, setProblem] = useState<string | null>(null)
  const name = (id: number) => plans.find((plan) => plan.id === id)?.name ?? 'A plan'
  function move(index: number, by: number) {
    const next = [...order]
    const [id] = next.splice(index, 1)
    if (id !== undefined) next.splice(index + by, 0, id)
    onChange(next)
  }
  async function save() {
    try {
      await api.reorderPlans(order)
      onSaved()
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }
  return (
    <section className="choice" aria-label="Rotation order">
      <p>The plans take turns in this order.</p>
      <ol className="hairline-list">
        {order.map((id, index) => (
          <li key={id} className="block-row">
            <span className="block-text">{index + 1}. {name(id)}</span>
            <span className="stepper">
              <button type="button" className="chip" aria-label={`Move ${name(id)} up`} disabled={index === 0}
                onClick={() => move(index, -1)}><ArrowUp size={18} aria-hidden="true" /></button>
              <button type="button" className="chip" aria-label={`Move ${name(id)} down`}
                disabled={index === order.length - 1} onClick={() => move(index, 1)}><ArrowDown size={18} aria-hidden="true" /></button>
            </span>
          </li>
        ))}
      </ol>
      {problem && <p role="alert">{problem}</p>}
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={save}>Save the order</button>
        <button type="button" className="chip" onClick={onCancel}>Cancel</button>
      </div>
    </section>
  )
}

type AddKind = 'FORMAT' | 'TYPE' | 'ANY_FIXED_SET' | 'FIXED_SET'

/** Choosing a block to add: a format, a number of tunes of a type, any fixed set, or one set. */
function AddBlock({ catalogue, onAdd, onCancel }: {
  catalogue: Catalogue
  onAdd: (block: PlanBlock) => void
  onCancel: () => void
}) {
  const [kind, setKind] = useState<AddKind>('FORMAT')
  const [format, setFormat] = useState(catalogue.formats[0]?.id ?? 'msr')
  const [type, setType] = useState<TuneType>(catalogue.types[0]?.type ?? 'MARCH_2_4')
  const [size, setSize] = useState(1)
  const [setId, setSetId] = useState<number | null>(catalogue.fixedSets[0]?.id ?? null)
  const empty = { format: null, type: null, size: null, fixedSetId: null, count: 1 }

  function add() {
    if (kind === 'FORMAT') onAdd({ ...empty, kind, format })
    else if (kind === 'TYPE') onAdd({ ...empty, kind, type, size })
    else if (kind === 'ANY_FIXED_SET') onAdd({ ...empty, kind })
    else if (setId !== null) onAdd({ ...empty, kind, fixedSetId: setId })
  }

  const kinds: [AddKind, string][] = [['FORMAT', 'A format'], ['TYPE', 'Tunes of one type'],
    ['ANY_FIXED_SET', 'Any fixed set'], ...(catalogue.fixedSets.length > 0 ? [['FIXED_SET', 'One fixed set'] as [AddKind, string]] : [])]
  return (
    <section className="choice" aria-label="Add a block">
      <div className="chips" role="group" aria-label="Kind of block">
        {kinds.map(([value, words]) => (
          <button key={value} type="button" className="chip" aria-pressed={kind === value} onClick={() => setKind(value)}>{words}</button>
        ))}
      </div>
      {kind === 'FORMAT' && (
        <div className="chips" role="group" aria-label="Format">
          {catalogue.formats.map((f) => (
            <button key={f.id} type="button" className="chip" aria-pressed={format === f.id} onClick={() => setFormat(f.id)}>{f.name}</button>
          ))}
        </div>
      )}
      {kind === 'TYPE' && (
        <>
          <div className="chips" role="group" aria-label="Tune type">
            {catalogue.types.map((t) => (
              <button key={t.type} type="button" className="chip" aria-pressed={type === t.type} onClick={() => setType(t.type)}>{t.name}</button>
            ))}
          </div>
          <div className="stepper-row">
            <span id="set-size">Tunes in the set</span>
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
        </>
      )}
      {kind === 'FIXED_SET' && (
        <div className="chips" role="group" aria-label="Fixed set">
          {catalogue.fixedSets.map((s) => (
            <button key={s.id} type="button" className="chip" aria-pressed={setId === s.id} onClick={() => setSetId(s.id)}>{s.name}</button>
          ))}
        </div>
      )}
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={add}>Add</button>
        <button type="button" className="chip" onClick={onCancel}>Cancel</button>
      </div>
    </section>
  )
}

const capitalised = (words: string) => words.charAt(0).toUpperCase() + words.slice(1)

/** "MSR", "3/4 marches", "Piobaireachd", "Any fixed set", "Practice Medley". */
export function describe(block: PlanBlock, catalogue: Pick<Catalogue, 'types' | 'formats' | 'fixedSets'>): string {
  switch (block.kind) {
    case 'FORMAT':
      return catalogue.formats.find((format) => format.id === block.format)?.name ?? 'A format'
    case 'TYPE': {
      const name = catalogue.types.find((type) => type.type === block.type)?.name ?? 'tunes'
      return capitalised(block.size && block.size > 1 ? pluralOf(name) : name)
    }
    case 'ANY_FIXED_SET':
      return 'Any fixed set'
    case 'FIXED_SET':
      return catalogue.fixedSets.find((set) => set.id === block.fixedSetId)?.name ?? 'A fixed set'
  }
}

/** "2/4 march" → "2/4 marches", "reel" → "reels", "piobaireachd" → "piobaireachds". */
function pluralOf(name: string): string {
  return name.endsWith('ch') ? `${name}es` : `${name}s`
}

/** "Set of 3, about 1:10 each", "About 3:45", "One of 2 sets, about 3:30". */
function detail(block: PlanBlock, catalogue: Catalogue): string {
  const each = minutesAndSeconds(Math.round(roughLength(block, catalogue)))
  if (block.kind === 'TYPE' && block.size && block.size > 1) {
    const one = roughLength({ ...block, size: 1 }, catalogue)
    return `Set of ${block.size}, about ${minutesAndSeconds(Math.round(one))} each`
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
  }
}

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
