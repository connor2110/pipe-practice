import type { PlanBlock, TuneType } from '../api'

/**
 * The plans offered on first run. Placeholders drawn from PLAN.md §3 and DESIGN.md (warm-up 3/4s
 * and 6/8s, then MSRs and a piobaireachd), to be checked by Connor. The piper can change any plan
 * afterwards on the Plans screen.
 */
export interface StarterPlan {
  name: string
  blocks: PlanBlock[]
}

const block = (change: Partial<PlanBlock> & Pick<PlanBlock, 'kind'>): PlanBlock =>
  ({ format: null, type: null, size: null, fixedSetId: null, count: 1, ...change })
const tunes = (type: TuneType, size: number, count = 1) => block({ kind: 'TYPE', type, size, count })
const format = (id: string, count = 1) => block({ kind: 'FORMAT', format: id, count })

export const STARTER_PLANS: StarterPlan[] = [
  {
    name: '3/4s, 6/8s, MSRs and a piobaireachd',
    blocks: [tunes('MARCH_3_4', 3), tunes('MARCH_6_8', 3), format('msr', 2), tunes('PIOBAIREACHD', 1)],
  },
  {
    name: 'MSRs and a piobaireachd',
    blocks: [tunes('MARCH_3_4', 3), format('msr'), tunes('PIOBAIREACHD', 1)],
  },
  {
    name: 'Light music',
    blocks: [tunes('MARCH_6_8', 3), format('hornpipe-and-jig'), format('msr', 2)],
  },
]

/** The tune types a plan's blocks need: a format's slots, or a block's own type. */
export function typesNeeded(plan: StarterPlan): TuneType[] {
  const needed = new Set<TuneType>()
  for (const b of plan.blocks) {
    if (b.kind === 'TYPE' && b.type) needed.add(b.type)
    if (b.kind === 'FORMAT' && b.format === 'msr') ['MARCH_2_4', 'STRATHSPEY', 'REEL'].forEach((t) => needed.add(t as TuneType))
    if (b.kind === 'FORMAT' && b.format === 'hornpipe-and-jig') ['HORNPIPE', 'JIG_6_8'].forEach((t) => needed.add(t as TuneType))
  }
  return [...needed]
}
