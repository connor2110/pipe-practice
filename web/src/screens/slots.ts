import type { TuneType } from '../api'

/** A tune's slot in a combination, shown in small text above it: March, Strathspey, Reel. */
export const SLOT_NAMES: Record<TuneType, string> = {
  MARCH_2_4: 'March', MARCH_3_4: 'March', MARCH_4_4: 'March', MARCH_6_8: 'March', MARCH_9_8: 'March', MARCH_12_8: 'March',
  STRATHSPEY: 'Strathspey', REEL: 'Reel', HORNPIPE: 'Hornpipe', JIG_6_8: 'Jig', JIG_9_8: 'Jig', JIG_12_8: 'Jig',
  SLOW_AIR: 'Slow air', PIOBAIREACHD: 'Piobaireachd',
}
