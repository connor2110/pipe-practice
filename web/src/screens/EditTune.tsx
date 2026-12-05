import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { api, ApiError, type Tune, type TuneChange, type TuneType, type TuneTypeInfo } from '../api'
import { minutesAndSeconds, sinceLastPlayed, typeChip } from '../format'
import { useLoad } from '../useLoad'
import { NameField } from './NameField'

/** The parts a tune of each type usually has (PLAN.md §9); its usual length assumes them. */
const USUAL_PARTS: Partial<Record<TuneType, number>> = {
  MARCH_2_4: 4, MARCH_6_8: 4, STRATHSPEY: 4, REEL: 4, HORNPIPE: 4, JIG: 4,
  MARCH_3_4: 2, MARCH_9_8: 2, SLOW_AIR: 2,
}

type Size = 'SHORT' | 'MEDIUM' | 'LONG'
const SIZE_NAMES: Record<Size, string> = { SHORT: 'Short', MEDIUM: 'Medium', LONG: 'Long' }

/**
 * Add or edit a tune: its name (with suggestions as it's typed), type, parts and so its length (or
 * a length set by hand), whether it's in rotation, and deleting it.
 */
export function EditTune({ tuneId, types, recent, date, onClose }: {
  tuneId: number | null
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  date: string
  onClose: (changed: boolean) => void
}) {
  if (tuneId === null) {
    return <TuneForm tune={null} types={types} date={date} onClose={onClose} />
  }
  return <LoadedTune tuneId={tuneId} types={types} recent={recent} date={date} onClose={onClose} />
}

/** An existing tune: loaded, then its form. */
function LoadedTune({ tuneId, types, recent, date, onClose }: {
  tuneId: number
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  date: string
  onClose: (changed: boolean) => void
}) {
  const existing = useLoad(() => api.tune(tuneId), String(tuneId))
  if (existing.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (existing.state === 'failed') {
    return (
      <main className="screen">
        <p role="alert">{existing.message}</p>
        <button type="button" className="link-button" onClick={() => onClose(false)}>Back</button>
      </main>
    )
  }
  return <TuneForm tune={existing.value} types={types} recent={recent} date={date} onClose={onClose} />
}

function TuneForm({ tune, types, recent, date, onClose }: {
  tune: Tune | null
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  date: string
  onClose: (changed: boolean) => void
}) {
  const [name, setName] = useState(tune?.name ?? '')
  const [type, setType] = useState<TuneType>(tune?.type ?? 'MARCH_2_4')
  const info = types.find((t) => t.type === type)
  const perPart = (t: TuneType) => {
    const usual = types.find((i) => i.type === t)?.defaultLengthSeconds ?? null
    const parts = USUAL_PARTS[t]
    return usual !== null && parts !== undefined ? usual / parts : null
  }
  const [parts, setParts] = useState(() => {
    const part = tune ? perPart(tune.type) : null
    return tune && part ? Math.max(1, Math.round(tune.lengthSeconds / part)) : (USUAL_PARTS[type] ?? 4)
  })
  const [byHand, setByHand] = useState<number | null>(() => {
    if (!tune) return null
    const part = perPart(tune.type)
    const sizes = info?.lengthChoices ?? []
    const fits = part ? Math.round(part * Math.round(tune.lengthSeconds / part)) === tune.lengthSeconds
      : sizes.some((choice) => choice.lengthSeconds === tune.lengthSeconds)
    return fits ? null : tune.lengthSeconds
  })
  const [size, setSize] = useState<Size>(() =>
    (info?.lengthChoices?.find((c) => c.lengthSeconds === tune?.lengthSeconds)?.size as Size | undefined) ?? 'MEDIUM')
  const [inRotation, setInRotation] = useState(tune?.inRotation ?? true)
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)

  const piobaireachd = type === 'PIOBAIREACHD'
  const part = perPart(type)
  const sizeSeconds = info?.lengthChoices?.find((c) => c.size === size)?.lengthSeconds ?? 0
  const length = byHand ?? (piobaireachd ? sizeSeconds : Math.round((part ?? 0) * parts))

  function chooseType(next: TuneType) {
    setType(next)
    setParts(USUAL_PARTS[next] ?? 4)
  }

  async function save() {
    const change: TuneChange = { name: name.trim(), type, inRotation, notes: tune?.notes ?? '' }
    if (byHand === null && piobaireachd) {
      change.piobaireachdLength = size
    } else {
      change.lengthSeconds = length
    }
    try {
      await (tune ? api.changeTune(tune.id, change) : api.addTune(change))
      onClose(true)
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  async function remove() {
    if (!tune) return
    try {
      await api.deleteTune(tune.id)
      onClose(true)
    } catch (error) {
      setConfirming(false)
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={() => onClose(false)}>Back to Repertoire</button>
      <h1 className="title">{tune ? 'Edit tune' : 'Add a tune'}</h1>

      <NameField value={name} types={types} onChange={setName} onPick={(picked) => {
        setName(picked.name)
        chooseType(picked.type)
      }} />

      <fieldset className="field">
        <legend className="field-label">Type</legend>
        <div className="chips">
          {types.map((t) => (
            <button key={t.type} type="button" className="chip" aria-pressed={t.type === type}
              onClick={() => chooseType(t.type)}>{typeChip(t)}</button>
          ))}
        </div>
      </fieldset>

      {piobaireachd && byHand === null ? (
        <fieldset className="field">
          <legend className="field-label">Length</legend>
          <div className="chips">
            {(info?.lengthChoices ?? []).map((choice) => (
              <button key={choice.size} type="button" className="chip" aria-pressed={choice.size === size}
                onClick={() => setSize(choice.size as Size)}>
                {SIZE_NAMES[choice.size as Size]}, {minutesAndSeconds(choice.lengthSeconds)}
              </button>
            ))}
          </div>
        </fieldset>
      ) : byHand === null && (
        <div className="field stepper-row">
          <span className="field-label" id="parts-label">Parts</span>
          <div className="stepper" role="group" aria-labelledby="parts-label">
            <button type="button" className="chip" aria-label="One part fewer" disabled={parts <= 1}
              onClick={() => setParts(parts - 1)}><Minus size={18} aria-hidden="true" /></button>
            <span className="figures stepper-value" aria-live="polite">{parts}</span>
            <button type="button" className="chip" aria-label="One part more" disabled={parts >= 12}
              onClick={() => setParts(parts + 1)}><Plus size={18} aria-hidden="true" /></button>
          </div>
        </div>
      )}

      <div className="field length-row">
        {byHand === null ? (
          <>
            <span>Takes about <span className="figures">{minutesAndSeconds(length)}</span></span>
            <button type="button" className="link-button" onClick={() => setByHand(length)}>Change</button>
          </>
        ) : (
          <label className="length-by-hand">
            Takes
            <input className="text-input figures length-input" type="text" inputMode="numeric"
              defaultValue={minutesAndSeconds(byHand)} aria-label="Length, minutes and seconds"
              onChange={(event) => {
                const match = /^(\d+):([0-5]\d)$/.exec(event.target.value.trim())
                if (match) setByHand(Number(match[1]) * 60 + Number(match[2]))
              }} />
          </label>
        )}
      </div>

      <label className="field switch-row">
        <span>In rotation</span>
        <input type="checkbox" role="switch" checked={inRotation} onChange={(event) => setInRotation(event.target.checked)} />
      </label>
      {!inRotation && <p className="secondary">Paused: it won't be recommended, and its history is kept.</p>}

      {tune && recent && (
        <p className="secondary figures">
          {recent.plays} {recent.plays === 1 ? 'play' : 'plays'} in the last 4 weeks, last {sinceLastPlayed(recent.lastPlayed, date)}
        </p>
      )}

      {problem && <p role="alert">{problem}</p>}

      <button type="button" className="primary-button" disabled={name.trim() === '' || length <= 0} onClick={save}>
        Save
      </button>

      {tune && !confirming && (
        <button type="button" className="link-button delete-link" onClick={() => setConfirming(true)}>
          Delete this tune
        </button>
      )}
      {tune && confirming && (
        <div className="confirm" role="group" aria-label="Delete this tune?">
          <p>Delete {tune.name}? This can't be undone. Pausing it keeps its history instead.</p>
          <div className="outlined-pair">
            <button type="button" className="chip" onClick={remove}>Delete it</button>
            <button type="button" className="chip" onClick={() => setConfirming(false)}>Keep it</button>
          </div>
        </div>
      )}
    </main>
  )
}
