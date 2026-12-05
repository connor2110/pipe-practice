import { useState } from 'react'
import { api, type Format, type PlanBlock, type TuneTypeInfo } from '../api'
import { useLoad } from '../useLoad'

/** Session plans: one tab per plan, which plan is next, and each plan's blocks in order. */
export function Plans({ date }: { date: string }) {
  const loaded = useLoad(
    () => Promise.all([api.plans(), api.progress(date), api.tuneTypes(), api.formats()]), date)
  const [chosen, setChosen] = useState<number | null>(null)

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
  const [plans, progress, types, formats] = loaded.value
  const plan = plans.find((p) => p.id === chosen) ?? plans[0]
  if (plan === undefined) {
    return (
      <main className="screen">
        <h1 className="title">Plans</h1>
        <p className="tune-name">No session plans yet.</p>
        <p className="secondary">A plan is the shape of a session: a few 3/4 marches, then MSRs, then a piobaireachd.</p>
      </main>
    )
  }
  return (
    <main className="screen">
      <h1 className="title">Plans</h1>
      <div className="chips" role="tablist" aria-label="Session plans">
        {plans.map((p) => (
          <button key={p.id} type="button" role="tab" className="chip" aria-selected={p.id === plan.id}
            onClick={() => setChosen(p.id)}>
            {p.name}
          </button>
        ))}
      </div>
      {progress.nextPlan && <p className="secondary">Next in the rotation: {progress.nextPlan.name}</p>}
      <ol className="hairline-list" aria-label={plan.name}>
        {plan.blocks.map((block, index) => (
          <li key={index} className="tune-row">
            <span>{describe(block, types, formats)}</span>
            <span className="secondary figures">× {block.count}</span>
          </li>
        ))}
      </ol>
    </main>
  )
}

/** "MSR", "3/4 marches, set of 3", "Piobaireachd", "Any fixed set". */
export function describe(block: PlanBlock, types: TuneTypeInfo[], formats: Format[]): string {
  switch (block.kind) {
    case 'FORMAT':
      return formats.find((format) => format.id === block.format)?.name ?? 'A format'
    case 'TYPE': {
      const name = types.find((type) => type.type === block.type)?.name ?? 'Tunes'
      const capitalised = name.charAt(0).toUpperCase() + name.slice(1)
      return block.size && block.size > 1 ? `${capitalised}, set of ${block.size}` : capitalised
    }
    case 'ANY_FIXED_SET':
      return 'Any fixed set'
    case 'FIXED_SET':
      return 'A fixed set'
  }
}
