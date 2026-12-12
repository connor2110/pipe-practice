import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { friendlyError, api, type FillKind, type Item, type TuneProgress, type TuneType } from '../api'
import { minutesAndSeconds, titleCase, typeChip, typeHeading } from '../format'
import { Sheet } from '../Sheet'
import { useLoad } from '../useLoad'
import { Failed } from '../Waiting'

/** One kind of item to add, and what the engine would pick for it tonight. */
interface Choice {
  label: string
  fill: FillKind
}

/**
 * Add to tonight (DESIGN.md): a sheet listing the kinds of item (each format, a piobaireachd, a
 * fixed set, a tune of each type), each row showing what the app would pick, furthest behind
 * first, and its length. Below them, several tunes of one type, and one tune of the piper's
 * choosing. The engine fills in the tunes counting what's already tonight; only tonight changes,
 * never the plan.
 */
export function AddItem({ date, items, onAdd, onCancel }: {
  date: string
  items: Item[]
  onAdd: (item: Item) => void
  onCancel: () => void
}) {
  const loaded = useLoad(async () => {
    const [formats, types, progress, tunes] = await Promise.all([api.formats(), api.tuneTypes(), api.progress(date), api.tunes()])
    const inRotation = new Set(progress.tunes.filter((tune) => tune.inRotation).map((tune) => tune.type))
    const choices: Choice[] = [
      ...formats.map((format): Choice => ({ label: format.name, fill: { kind: 'FORMAT', format: format.id } })),
      ...(inRotation.has('PIOBAIREACHD') ? [{ label: 'A Piobaireachd', fill: { kind: 'TYPE', type: 'PIOBAIREACHD', size: 1 } } as Choice] : []),
      ...(progress.fixedSets.some((set) => set.inRotation) ? [{ label: 'A Fixed Set', fill: { kind: 'FIXED_SET' } } as Choice] : []),
      ...types.filter((type) => type.type !== 'PIOBAIREACHD' && inRotation.has(type.type))
        .map((type): Choice => ({ label: titleCase(`a ${type.name}`), fill: { kind: 'TYPE', type: type.type, size: 1 } })),
    ]
    // What the engine would pick for each, counting what's already tonight. A kind nothing in
    // rotation can fill shows as such.
    const picks = await Promise.all(choices.map((choice) => api.fill(date, items, choice.fill)
      .then((answer) => answer.item).catch(() => null)))
    return { choices, picks, types, progress, lengths: new Map(tunes.map((tune) => [tune.id, tune.lengthSeconds])) }
  }, `add-${date}`)
  const [several, setSeveral] = useState(false)
  const [choosing, setChoosing] = useState(false)
  const [type, setType] = useState<TuneType>('MARCH_3_4')
  const [size, setSize] = useState(2)
  const [problem, setProblem] = useState<string | null>(null)

  async function addSeveral() {
    try {
      const answer = await api.fill(date, items, { kind: 'TYPE', type, size })
      if (answer.item === null) setProblem('Nothing in rotation can fill that.')
      else onAdd(answer.item)
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  if (loaded.state === 'loading') {
    return <Sheet title="Add to Tonight" onClose={onCancel}><p className="secondary" aria-busy="true">Working out what to offer…</p></Sheet>
  }
  if (loaded.state === 'failed') {
    return <Sheet title="Add to Tonight" onClose={onCancel}><Failed message={loaded.message} retry={loaded.retry} /></Sheet>
  }
  const { choices, picks, types, progress, lengths } = loaded.value
  const tonight = new Set(items.flatMap((item) => item.tunes.map((tune) => tune.id)))

  if (choosing) {
    return (
      <Sheet title="A Tune of Your Choosing" onClose={onCancel}>
        <button type="button" className="link-button" onClick={() => setChoosing(false)}>Back</button>
        <TuneChoice progress={progress.tunes} types={types} tonight={tonight} onPick={(tune) => onAdd({
          kind: 'TYPE', format: null, type: tune.type, fixedSetId: null, name: typeChip(types.find((t) => t.type === tune.type) ?? { name: tune.type }),
          tunes: [{ id: tune.id, name: tune.name, type: tune.type, lengthSeconds: lengths.get(tune.id) ?? 0 }],
          lengthSeconds: lengths.get(tune.id) ?? 0,
        })} />
      </Sheet>
    )
  }

  return (
    <Sheet title="Add to Tonight" onClose={onCancel}>
      <p className="secondary">Only tonight changes, never the plan.</p>
      <ul className="hairline-list">
        {choices.map((choice, i) => {
          const pick = picks[i] ?? null
          return (
            <li key={choice.label}>
              <button type="button" className="tune-row row-button" disabled={pick === null}
                onClick={() => pick && onAdd(pick)}>
                <span className="block-text">
                  <span className="tune-name">{choice.label}</span>
                  <span className="secondary block-detail">
                    {pick === null ? 'Nothing in rotation for this' : pick.tunes.map((tune) => tune.name).join(', ')}
                  </span>
                </span>
                {pick && <span className="secondary figures tune-figures">{minutesAndSeconds(pick.lengthSeconds)}</span>}
              </button>
            </li>
          )
        })}
      </ul>

      <button type="button" className="link-button" aria-expanded={several} onClick={() => setSeveral(!several)}>
        Several of One Type
      </button>
      {several && (
        <div className="choice">
          <div className="chips" role="group" aria-label="Tune type">
            {types.filter((t) => progress.tunes.some((tune) => tune.inRotation && tune.type === t.type)).map((t) => (
              <button key={t.type} type="button" className="chip" aria-pressed={type === t.type} onClick={() => setType(t.type)}>
                {typeChip(t)}
              </button>
            ))}
          </div>
          <div className="stepper-row">
            <span id="add-size">How Many</span>
            <span className="stepper" role="group" aria-labelledby="add-size">
              <button type="button" className="chip" aria-label="One tune fewer" disabled={size <= 1} onClick={() => setSize(size - 1)}>
                <Minus size={18} aria-hidden="true" />
              </button>
              <span className="figures stepper-value">{size}</span>
              <button type="button" className="chip" aria-label="One tune more" disabled={size >= 20} onClick={() => setSize(size + 1)}>
                <Plus size={18} aria-hidden="true" />
              </button>
            </span>
          </div>
          <button type="button" className="chip" onClick={addSeveral}>Add {size} {size === 1 ? 'Tune' : 'Tunes'}</button>
        </div>
      )}
      <button type="button" className="link-button" onClick={() => setChoosing(true)}>One Tune of My Choosing</button>
      {problem && <p role="alert">{problem}</p>}
      <button type="button" className="chip wide-chip" onClick={onCancel}>Cancel</button>
    </Sheet>
  )
}

/**
 * The piper's tunes in rotation, by type, fewest plays first. One already in tonight's session can
 * still be picked, for a deliberate repeat (Connor, 5 Dec 2026); it says it's in tonight's session.
 */
function TuneChoice({ progress, types, tonight, onPick }: {
  progress: TuneProgress[]
  types: { type: TuneType; name: string }[]
  tonight: Set<number>
  onPick: (tune: TuneProgress) => void
}) {
  return (
    <>
      {types.map((type) => {
        const ofType = progress.filter((tune) => tune.inRotation && tune.type === type.type).sort((a, b) => a.plays - b.plays)
        return ofType.length === 0 ? null : (
          <section key={type.type} aria-label={typeHeading(type)}>
            <h2 className="block-label group-heading">{typeHeading(type)}</h2>
            <ul className="hairline-list">
              {ofType.map((tune) => (
                <li key={tune.id}>
                  <button type="button" className="tune-row row-button" onClick={() => onPick(tune)}>
                    <span className="block-text">
                      <span className="tune-name">{tune.name}</span>
                      {tonight.has(tune.id) && <span className="secondary block-detail">In tonight's session</span>}
                    </span>
                    <span className="secondary figures tune-figures">{tune.plays}</span>
                  </button>
                </li>
              ))}
            </ul>
          </section>
        )
      })}
    </>
  )
}
