import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { api, ApiError, type FillKind, type Item, type TuneType } from '../api'
import { typeChip } from '../format'
import { useLoad } from '../useLoad'

/**
 * "Add item" on the Tonight overview: a format (an MSR), tunes of one type (a set of 3/4s), or a
 * fixed set. The engine fills in the tunes, counting what's already in tonight's session.
 */
export function AddItem({ date, items, onAdd, onCancel }: {
  date: string
  items: Item[]
  onAdd: (item: Item) => void
  onCancel: () => void
}) {
  const loaded = useLoad(() => Promise.all([api.formats(), api.tuneTypes()]), 'add-item')
  const [kind, setKind] = useState<'FORMAT' | 'TYPE' | 'FIXED_SET'>('FORMAT')
  const [format, setFormat] = useState('msr')
  const [type, setType] = useState<TuneType>('MARCH_3_4')
  const [size, setSize] = useState(1)
  const [problem, setProblem] = useState<string | null>(null)

  if (loaded.state !== 'ready') {
    return loaded.state === 'failed' ? <p role="alert">{loaded.message}</p> : null
  }
  const [formats, types] = loaded.value

  async function add() {
    const fill: FillKind = kind === 'FORMAT' ? { kind, format } : kind === 'TYPE' ? { kind, type, size } : { kind }
    try {
      const answer = await api.fill(date, items, fill)
      if (answer.item === null) {
        setProblem('Nothing in rotation can fill that.')
      } else {
        onAdd(answer.item)
      }
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  return (
    <section className="choice" aria-label="Add an item">
      <div className="chips" role="group" aria-label="Kind of item">
        <button type="button" className="chip" aria-pressed={kind === 'FORMAT'} onClick={() => setKind('FORMAT')}>A format</button>
        <button type="button" className="chip" aria-pressed={kind === 'TYPE'} onClick={() => setKind('TYPE')}>Tunes of one type</button>
        <button type="button" className="chip" aria-pressed={kind === 'FIXED_SET'} onClick={() => setKind('FIXED_SET')}>A fixed set</button>
      </div>
      {kind === 'FORMAT' && (
        <div className="chips" role="group" aria-label="Format">
          {formats.map((f) => (
            <button key={f.id} type="button" className="chip" aria-pressed={format === f.id} onClick={() => setFormat(f.id)}>{f.name}</button>
          ))}
        </div>
      )}
      {kind === 'TYPE' && (
        <>
          <div className="chips" role="group" aria-label="Tune type">
            {types.map((t) => (
              <button key={t.type} type="button" className="chip" aria-pressed={type === t.type} onClick={() => setType(t.type)}>{typeChip(t)}</button>
            ))}
          </div>
          <div className="stepper-row">
            <span id="add-size">How many</span>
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
        </>
      )}
      {kind === 'FIXED_SET' && <p className="secondary">The set most behind.</p>}
      {problem && <p role="alert">{problem}</p>}
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={add}>Add</button>
        <button type="button" className="chip" onClick={onCancel}>Cancel</button>
      </div>
    </section>
  )
}
