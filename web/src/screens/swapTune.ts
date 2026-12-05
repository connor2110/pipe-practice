import type { Item, ItemTune } from '../api'
import type { Played } from './useSessionLog'

/**
 * Puts `picked` in place of the tune at (item, tune). If `picked` is already elsewhere in tonight's
 * session (outside a fixed set), the two trade places. Whether a tune was played goes with the
 * tune, since the log records plays of tunes: traded tunes take their ticks with them, and a tune
 * brought in from outside tonight hasn't been played. Item lengths are worked out again.
 */
export function swapTune(items: Item[], played: Played, item: number, tune: number, picked: ItemTune):
  { items: Item[]; played: Played } {
  const target = items[item]?.tunes[tune]
  if (target === undefined) {
    return { items, played }
  }
  let elsewhere: [number, number] | null = null
  items.forEach((it, i) => {
    if (it.kind === 'FIXED_SET' || elsewhere !== null) return
    it.tunes.forEach((t, j) => {
      if (elsewhere === null && t.id === picked.id && !(i === item && j === tune)) elsewhere = [i, j]
    })
  })
  const swapped = items.map((it, i) => {
    const tunes = it.tunes.map((t, j) => {
      if (i === item && j === tune) return picked
      if (elsewhere !== null && i === elsewhere[0] && j === elsewhere[1]) return target
      return t
    })
    return { ...it, tunes, lengthSeconds: tunes.reduce((sum, t) => sum + t.lengthSeconds, 0) }
  })
  const other: [number, number] = elsewhere ?? [-1, -1]
  const [otherItem, otherTune] = other
  const targetPlayed = played[item]?.[tune] ?? false
  const pickedPlayed = elsewhere === null ? false : (played[otherItem]?.[otherTune] ?? false)
  const swappedPlayed = played.map((row, i) => row.map((flag, j) => {
    if (i === item && j === tune) return pickedPlayed
    if (i === otherItem && j === otherTune) return targetPlayed
    return flag
  }))
  return { items: swapped, played: swappedPlayed }
}
