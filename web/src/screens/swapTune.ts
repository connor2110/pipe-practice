import type { Item, ItemTune } from '../api'
import type { Played } from './useSessionLog'

/**
 * Puts `picked` in place of the tune at (item, tune). If `picked` is already elsewhere in tonight's
 * session (outside a fixed set), the two trade places. Whether each place was played stays with the
 * place; item lengths are worked out again.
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
  return { items: swapped, played }
}
