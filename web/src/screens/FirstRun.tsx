import { useRef, useState } from 'react'
import { friendlyError, api, type Allowance, type Tune, type TuneType, type TuneTypeInfo } from '../api'
import { minutesAndSeconds, typeChip, typeHeading } from '../format'
import { useLoad } from '../useLoad'
import { useOnline } from '../useOnline'
import { ACCEPTED_FILES, AssistantImport, ShareBox } from './Assistant'
import { NameField } from './NameField'
import { STARTER_PLANS, typesNeeded, type StarterPlan } from './starterPlans'
import { Failed } from '../Waiting'

const LENGTHS = [20, 30, 45, 60]

/**
 * First run (DESIGN.md): three steps, no tabs, one primary button each. Add your tunes; choose what
 * a session looks like; say how long you usually play. Then "Make tonight's session", or "Build my
 * own" takes the piper to the Plans screen.
 *
 * `fromPlans`: a piper with tunes but no session plan (tunes added from a file at step 1 and the
 * app left there, or every plan deleted) starts at step 2 with the tunes they have, since Tonight
 * can't be worked out without a plan (builder note 48).
 */
export function FirstRun({ onDone, fromPlans = false }: {
  onDone: (next: 'tonight' | 'plans') => void
  fromPlans?: boolean
}) {
  const types = useLoad(() => api.tuneTypes(), 'types')
  const had = useLoad(() => (fromPlans ? api.tunes() : Promise.resolve([])), 'first-run-tunes')
  const [step, setStep] = useState<1 | 2 | 3>(fromPlans ? 2 : 1)
  const [added, setTunes] = useState<Tune[] | null>(null)
  const [plan, setPlan] = useState<StarterPlan | null>(null)

  if (types.state === 'loading' || had.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (types.state === 'failed') {
    return <main className="screen"><Failed message={types.message} retry={types.retry} /></main>
  }
  if (had.state === 'failed') {
    return <main className="screen"><Failed message={had.message} retry={had.retry} /></main>
  }
  const tunes = added ?? had.value
  if (step === 1) {
    return <AddTunes types={types.value} tunes={tunes} onAdded={(tune) => setTunes([...tunes, tune])}
      onImported={() => {
        // The assistant added (or took back) tunes: the list as the server has it now.
        api.tunes().then(setTunes).catch(() => undefined)
      }}
      onNext={() => setStep(2)} />
  }
  if (step === 2) {
    return <ChoosePlan types={types.value} tunes={tunes} noPlanYet={fromPlans} onChoose={(choice) => {
      if (choice === null) {
        onDone('plans')
      } else {
        setPlan(choice)
        setStep(3)
      }
    }} />
  }
  return <UsualLength plan={plan} tunes={tunes} types={types.value} onDone={() => onDone('tonight')} />
}

function AddTunes({ types, tunes, onAdded, onImported, onNext }: {
  types: TuneTypeInfo[]
  tunes: Tune[]
  onAdded: (tune: Tune) => void
  onImported: () => void
  onNext: () => void
}) {
  const { online } = useOnline()
  // "Add tunes from a file" shows only when the server has the assistant on.
  const assistant = useLoad(() => api.assistant().catch(() => ({ enabled: false, allowance: null })), 'first-run-assistant')
  const picker = useRef<HTMLInputElement>(null)
  const [importing, setImporting] = useState<File | null>(null)
  // The allowance as the last import's reply left it, so the next import starts from that.
  const [allowance, setAllowance] = useState<Allowance | null>(null)
  // "Share this list": ticked (or not) before the file is picked, as the file goes at once.
  const [share, setShare] = useState(false)
  const [type, setType] = useState<TuneType>('MARCH_2_4')
  const [name, setName] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  const info = types.find((t) => t.type === type)

  async function add() {
    try {
      const body = type === 'PIOBAIREACHD'
        ? { name: name.trim(), type, piobaireachdLength: 'MEDIUM' as const }
        : { name: name.trim(), type }
      onAdded(await api.addTune(body))
      setName('')
      setProblem(null)
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  return (
    <main className="screen">
      <p className="secondary">Step 1 of 3</p>
      <h1 className="title">Add your tunes</h1>
      <div className="chips" role="group" aria-label="Type">
        {types.map((t) => (
          <button key={t.type} type="button" className="chip" aria-pressed={t.type === type} onClick={() => setType(t.type)}>
            {typeChip(t)}
          </button>
        ))}
      </div>
      <NameField value={name} types={types} onChange={setName} onPick={(picked) => {
        setName(picked.name)
        setType(picked.type)
      }} />
      <p className="secondary figures">
        {info?.defaultLengthSeconds
          ? `A ${info.name} starts at about ${minutesAndSeconds(info.defaultLengthSeconds)}; you can change it later.`
          : 'A piobaireachd starts as medium (12:00); you can change it later.'}
      </p>
      <button type="button" className="chip wide-chip" disabled={name.trim() === ''} onClick={add}>Add</button>
      {problem && <p role="alert">{problem}</p>}
      {/* Hidden while an import is open, so a second file can't be picked and lost. */}
      {online && assistant.state === 'ready' && assistant.value.enabled && importing === null && (
        <>
          {/* The file picker opens from the tap itself, which a browser allows; then the panel. */}
          <button type="button" className="link-button" onClick={() => picker.current?.click()}>
            Add tunes from a file
          </button>
          <input ref={picker} type="file" accept={ACCEPTED_FILES} hidden aria-label="Tune list file" onChange={(event) => {
            setImporting(event.target.files?.[0] ?? null)
            event.target.value = ''
          }} />
          <ShareBox checked={share} onChange={setShare} />
        </>
      )}
      {importing !== null && assistant.state === 'ready' && (
        <AssistantImport file={importing} shared={share} allowance={allowance ?? assistant.value.allowance}
          onAllowance={setAllowance} onChanged={onImported}
          onClose={() => {
            setImporting(null)
            // Unticked again for the next file: consent is given for each list.
            setShare(false)
          }} />
      )}

      {types.map((t) => {
        const ofType = tunes.filter((tune) => tune.type === t.type)
        return ofType.length === 0 ? null : (
          <section key={t.type} aria-label={typeHeading(t)}>
            <h2 className="block-label group-heading">{typeHeading(t)}</h2>
            <ul className="hairline-list">
              {ofType.map((tune) => <li key={tune.id} className="tune-row"><span className="tune-name">{tune.name}</span></li>)}
            </ul>
          </section>
        )
      })}

      <button type="button" className="primary-button next-step" disabled={tunes.length === 0} onClick={onNext}>
        Next
      </button>
    </main>
  )
}

function ChoosePlan({ types, tunes, noPlanYet, onChoose }: {
  types: TuneTypeInfo[]
  tunes: Tune[]
  /** The piper has tunes but no plan, so Tonight sent them here: said so, in plain words. */
  noPlanYet: boolean
  onChoose: (plan: StarterPlan | null) => void
}) {
  const [chosen, setChosen] = useState<number | 'own' | null>(null)
  const missing = (plan: StarterPlan) => typesNeeded(plan).filter((type) => !tunes.some((tune) => tune.type === type))
  const nameOf = (type: TuneType) => types.find((t) => t.type === type)?.name ?? type

  return (
    <main className="screen">
      <p className="secondary">Step 2 of 3</p>
      <h1 className="title">What does a session look like?</h1>
      {noPlanYet && <p>You have tunes but no session plan yet, and Tonight needs one to work from.</p>}
      <p className="secondary">Pick one to start with. You can change it, or add others, on the Plans screen.</p>
      <fieldset className="field">
        <legend className="visually-hidden">Session plans</legend>
        {STARTER_PLANS.map((plan, i) => {
          const needs = missing(plan)
          return (
            <label key={plan.name} className={`radio-row${needs.length > 0 ? ' unavailable' : ''}`}>
              <input type="radio" name="plan" disabled={needs.length > 0} checked={chosen === i} onChange={() => setChosen(i)} />
              <span>
                <span>{plan.name}</span>
                {needs.length > 0 && (
                  <span className="secondary block-detail">Needs a {needs.map(nameOf).join(', a ')} first</span>
                )}
              </span>
            </label>
          )
        })}
        <label className="radio-row">
          <input type="radio" name="plan" checked={chosen === 'own'} onChange={() => setChosen('own')} />
          <span>Build my own</span>
        </label>
      </fieldset>
      <button type="button" className="primary-button" disabled={chosen === null}
        onClick={() => onChoose(chosen === 'own' || chosen === null ? null : STARTER_PLANS[chosen] ?? null)}>
        Next
      </button>
    </main>
  )
}

function UsualLength({ plan, tunes, types, onDone }: {
  plan: StarterPlan | null
  tunes: Tune[]
  types: TuneTypeInfo[]
  onDone: () => void
}) {
  const [minutes, setMinutes] = useState(30)
  const [other, setOther] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const fills = plan === null ? 0 : roughPlanLength(plan, tunes, types)

  async function finish() {
    try {
      const settings = await api.settings()
      await api.saveSettings({ ...settings, usualMinutes: minutes })
      if (plan) await api.addPlan({ name: plan.name, blocks: plan.blocks })
      onDone()
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  return (
    <main className="screen">
      <p className="secondary">Step 3 of 3</p>
      <h1 className="title">How long do you usually play?</h1>
      <div className="chips" role="group" aria-label="Usual length">
        {LENGTHS.map((length) => (
          <button key={length} type="button" className="chip" aria-pressed={!other && minutes === length}
            onClick={() => {
              setOther(false)
              setMinutes(length)
            }}>{length} min</button>
        ))}
        <button type="button" className="chip" aria-pressed={other} onClick={() => setOther(true)}>Another length</button>
      </div>
      {other && (
        <label className="field">
          <span className="field-label">Minutes</span>
          <input className="text-input figures length-input" type="number" min={5} max={600} value={minutes}
            onChange={(event) => setMinutes(Number(event.target.value) || 0)} />
        </label>
      )}
      {plan && (
        <p className="secondary figures">
          With the tunes you've added, {plan.name} comes to about {minutesAndSeconds(Math.round(fills))}. Birl never
          pads a session: if it's shorter than {minutes} min, that's tonight.
        </p>
      )}
      {problem && <p role="alert">{problem}</p>}
      <button type="button" className="primary-button" disabled={minutes < 5} onClick={finish}>
        Make tonight's session
      </button>
    </main>
  )
}

/** Roughly how long a plan takes with these tunes: a block's tunes at their average length. */
function roughPlanLength(plan: StarterPlan, tunes: Tune[], types: TuneTypeInfo[]): number {
  const average = (type: TuneType) => {
    const ofType = tunes.filter((tune) => tune.type === type)
    if (ofType.length > 0) return ofType.reduce((sum, tune) => sum + tune.lengthSeconds, 0) / ofType.length
    return types.find((t) => t.type === type)?.defaultLengthSeconds ?? 0
  }
  return plan.blocks.reduce((sum, b) => {
    if (b.kind === 'TYPE' && b.type) {
      // A block of a type with no tunes is left out, so it adds nothing.
      return tunes.some((tune) => tune.type === b.type) ? sum + average(b.type) * (b.size ?? 1) * b.count : sum
    }
    if (b.kind === 'FORMAT') {
      const slots: TuneType[] = b.format === 'msr' ? ['MARCH_2_4', 'STRATHSPEY', 'REEL'] : ['HORNPIPE', 'JIG_6_8']
      return slots.every((type) => tunes.some((tune) => tune.type === type))
        ? sum + slots.reduce((s, type) => s + average(type), 0) * b.count
        : sum
    }
    return sum
  }, 0)
}
