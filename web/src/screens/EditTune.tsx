import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { friendlyError, api, TUNE_KEYS, type Tune, type TuneChange, type TuneKey, type TuneType, type TuneTypeInfo } from '../api'
import { minutesAndSeconds, sinceLastPlayed, titleCase, typeChip } from '../format'
import { Sheet } from '../Sheet'
import { useLoad } from '../useLoad'
import { NameField } from './NameField'
import { Failed } from '../Waiting'

type Size = 'SHORT' | 'MEDIUM' | 'LONG'
const SIZE_NAMES: Record<Size, string> = { SHORT: 'Short', MEDIUM: 'Medium', LONG: 'Long' }

/**
 * Add or edit a tune: its name (with suggestions as it's typed), type, parts and so its length (or
 * a length set by hand), whether it's in rotation, and deleting it. The tune remembers its parts
 * (Connor, 5 Dec 2026); one added before that has them worked out from its length.
 */
export function EditTune({ tuneId, types, recent, inSets = [], date, advanced = false, tuneKeys = false, onClose }: {
  tuneId: number | null
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  /** The names of the fixed sets the tune is in, which deleting it takes it out of. */
  inSets?: string[] | null
  date: string
  /** Advanced is on in Settings: the focus tune switch shows. */
  advanced?: boolean
  /** Tune keys is on as well: the key chips show. */
  tuneKeys?: boolean
  onClose: (changed: boolean) => void
}) {
  if (tuneId === null) {
    return <TuneForm tune={null} types={types} inSets={[]} date={date} advanced={advanced} tuneKeys={tuneKeys}
      onClose={onClose} />
  }
  return <LoadedTune tuneId={tuneId} types={types} recent={recent} inSets={inSets} date={date} advanced={advanced}
    tuneKeys={tuneKeys} onClose={onClose} />
}

/** An existing tune: loaded, then its form. */
function LoadedTune({ tuneId, types, recent, inSets, date, advanced, tuneKeys, onClose }: {
  tuneId: number
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  inSets: string[] | null
  date: string
  advanced: boolean
  tuneKeys: boolean
  onClose: (changed: boolean) => void
}) {
  const existing = useLoad(() => api.tune(tuneId), String(tuneId))
  if (existing.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (existing.state === 'failed') {
    return (
      <main className="screen">
        <Failed message={existing.message} retry={existing.retry} />
        <button type="button" className="link-button" onClick={() => onClose(false)}>Back</button>
      </main>
    )
  }
  return <TuneForm tune={existing.value} types={types} recent={recent} inSets={inSets} date={date} advanced={advanced}
    tuneKeys={tuneKeys} onClose={onClose} />
}

function TuneForm({ tune, types, recent, inSets, date, advanced, tuneKeys, onClose }: {
  tune: Tune | null
  types: TuneTypeInfo[]
  recent?: { plays: number; lastPlayed: string | null }
  inSets: string[] | null
  date: string
  advanced: boolean
  tuneKeys: boolean
  onClose: (changed: boolean) => void
}) {
  const [name, setName] = useState(tune?.name ?? '')
  const [type, setType] = useState<TuneType>(tune?.type ?? 'MARCH_2_4')
  const info = types.find((t) => t.type === type)
  const usualParts = (t: TuneType) => types.find((i) => i.type === t)?.usualParts ?? null
  const perPart = (t: TuneType) => {
    const usual = types.find((i) => i.type === t)?.defaultLengthSeconds ?? null
    const parts = usualParts(t)
    return usual !== null && parts !== null ? usual / parts : null
  }
  // A tune that remembers its parts keeps its own length per part, whatever the type's usual length
  // is now (Settings can change that without touching existing tunes).
  const ownPart = tune?.parts ? tune.lengthSeconds / tune.parts : null
  const partFor = (t: TuneType) => (ownPart !== null && t === tune?.type ? ownPart : perPart(t))
  const [parts, setParts] = useState(() => {
    if (tune?.parts) return tune.parts
    const part = tune ? perPart(tune.type) : null
    return tune && part ? Math.max(1, Math.round(tune.lengthSeconds / part)) : (usualParts(type) ?? 4)
  })
  const [byHand, setByHand] = useState<number | null>(() => {
    if (!tune || tune.parts) return null
    const part = perPart(tune.type)
    const sizes = info?.lengthChoices ?? []
    const fits = part ? Math.round(part * parts) === tune.lengthSeconds
      : sizes.some((choice) => choice.lengthSeconds === tune.lengthSeconds)
    return fits ? null : tune.lengthSeconds
  })
  const [size, setSize] = useState<Size>(() =>
    (info?.lengthChoices?.find((c) => c.lengthSeconds === tune?.lengthSeconds)?.size as Size | undefined) ?? 'MEDIUM')
  const [inRotation, setInRotation] = useState(tune?.inRotation ?? true)
  const [focus, setFocus] = useState(tune?.focus ?? false)
  const [key, setKey] = useState<TuneKey | null>(tune?.key ?? null)
  const keys = advanced && tuneKeys
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  // While a save is on its way, a second tap doesn't add the tune twice.
  const [saving, setSaving] = useState(false)
  // A length typed by hand that isn't m:ss yet: Save waits rather than keep the last good one.
  const [unreadable, setUnreadable] = useState(false)

  const piobaireachd = type === 'PIOBAIREACHD'
  const part = partFor(type)
  const sizeSeconds = info?.lengthChoices?.find((c) => c.size === size)?.lengthSeconds ?? 0
  const length = byHand ?? (piobaireachd ? sizeSeconds : Math.round((part ?? 0) * parts))

  function chooseType(next: TuneType) {
    setType(next)
    setParts(usualParts(next) ?? 4)
  }

  async function save() {
    if (saving) return
    const change: TuneChange = { name: name.trim(), type, inRotation, notes: tune?.notes ?? '' }
    // Only with Advanced on: otherwise it isn't shown, and a tune stays as it was.
    if (advanced) change.focus = focus
    if (keys) change.key = key ?? 'NONE'
    if (byHand === null && piobaireachd) {
      change.piobaireachdLength = size
    } else {
      change.lengthSeconds = length
    }
    // Parts go with a length worked out from them; a length set by hand has no parts behind it.
    if (!piobaireachd && byHand === null) {
      change.parts = parts
    }
    setSaving(true)
    try {
      await (tune ? api.changeTune(tune.id, change, tune.version) : api.addTune(change))
      onClose(true)
    } catch (error) {
      setSaving(false)
      setProblem(friendlyError(error))
    }
  }

  async function remove() {
    if (!tune) return
    try {
      await api.archive('tunes', tune.id)
      onClose(true)
    } catch (error) {
      setConfirming(false)
      setProblem(friendlyError(error))
    }
  }

  /** "Pause it instead": the tune as it was saved, out of rotation. */
  async function pause() {
    if (!tune) return
    try {
      await api.changeTune(tune.id, {
        name: tune.name, type: tune.type, lengthSeconds: tune.lengthSeconds, notes: tune.notes, inRotation: false,
        ...(tune.parts === null ? {} : { parts: tune.parts }),
      }, tune.version)
      onClose(true)
    } catch (error) {
      setConfirming(false)
      setProblem(friendlyError(error))
    }
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={() => onClose(false)}>Back to Repertoire</button>
      <h1 className="title">{tune ? 'Edit Tune' : 'Add a Tune'}</h1>

      <NameField value={name} types={types} onChange={setName} onPick={(picked) => {
        setName(picked.name)
        chooseType(picked.type)
        // The key pipers agree it's in, as a start: the piper can change it.
        if (picked.key) setKey(picked.key)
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
                setUnreadable(match === null)
                if (match) setByHand(Number(match[1]) * 60 + Number(match[2]))
              }} />
          </label>
        )}
      </div>
      {byHand !== null && unreadable && <p className="secondary">Type the length as minutes and seconds, like 1:05.</p>}

      <label className="field switch-row">
        <span>In Rotation</span>
        <input type="checkbox" role="switch" checked={inRotation} onChange={(event) => setInRotation(event.target.checked)} />
      </label>
      {!inRotation && <p className="secondary">Paused: it won't be recommended, and its history is kept.</p>}
      {keys && (
        <div className="field">
          <span className="field-label" id="tune-key">Key</span>
          <div className="chips" role="group" aria-labelledby="tune-key">
            {TUNE_KEYS.map((choice) => (
              <button key={choice.key} type="button" className="chip" aria-pressed={key === choice.key}
                onClick={() => setKey(choice.key)}>{titleCase(choice.name)}</button>
            ))}
            <button type="button" className="chip" aria-pressed={key === null} onClick={() => setKey(null)}>None</button>
          </div>
          <p className="secondary">A set of one type, such as two 6/8 marches, comes in different keys where it can.</p>
        </div>
      )}
      {advanced && (
        <>
          <label className="field switch-row">
            <span>Focus Tune</span>
            <input type="checkbox" role="switch" checked={focus} onChange={(event) => setFocus(event.target.checked)} />
          </label>
          <p className="secondary">A tune you're polishing: it comes up about twice as often as the rest of its type.</p>
        </>
      )}

      {tune && recent && (
        <p className="secondary figures">
          {recent.plays} {recent.plays === 1 ? 'play' : 'plays'} in the last 4 weeks, last {sinceLastPlayed(recent.lastPlayed, date)}
        </p>
      )}

      {problem && <p role="alert">{problem}</p>}

      <button type="button" className="primary-button" disabled={saving || unreadable || name.trim() === '' || length <= 0}
        onClick={save}>
        {saving ? 'Saving…' : 'Save'}
      </button>

      {tune && !confirming && (
        <button type="button" className="link-button delete-link" onClick={() => setConfirming(true)}>
          Archive This Tune
        </button>
      )}
      {tune && confirming && (
        <Sheet title={`Archive ${tune.name}?`} onClose={() => setConfirming(false)}>
          <p>It leaves your repertoire and Birl&apos;s recommendations, and you can restore it from Archived,
            at the foot of Repertoire.{inSets === null ? " Any fixed set it's in keeps its place for it, and is played without it."
              : inSets.length > 0 && <> {joinNames(inSets)} {inSets.length === 1 ? 'keeps' : 'keep'} its place for
                it, and {inSets.length === 1 ? 'is' : 'are'} played without it.</>} The nights you&apos;ve already played it
            on still count towards your streak.</p>
          {tune.inRotation && <button type="button" className="primary-button" onClick={pause}>Pause It Instead</button>}
          <div className="outlined-pair">
            <button type="button" className="chip" onClick={remove}>Archive</button>
            <button type="button" className="chip" onClick={() => setConfirming(false)}>Cancel</button>
          </div>
        </Sheet>
      )}
    </main>
  )
}

/** "Medley A", "Medley A and Medley B", "Medley A, Medley B and Medley C". */
function joinNames(names: string[]): string {
  return names.length < 2 ? names.join('') : `${names.slice(0, -1).join(', ')} and ${names[names.length - 1]}`
}
