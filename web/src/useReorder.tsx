import { useEffect, useRef, useState, type CSSProperties, type KeyboardEvent, type PointerEvent } from 'react'

/** How far the pointer moves before a press on the grip becomes a drag, not a tap. */
const SLOP = 6

/** Where a row was when the drag began. */
interface Place {
  top: number
  height: number
}

interface Press {
  index: number
  y: number
  rects: Place[]
  active: boolean
  /** Where the row would land if let go now. */
  to: number
}

/**
 * Drag to reorder (docs/PLAN.md, builder note 19), for plans, a plan's blocks and a fixed set's
 * tunes alike. Pressing the grip and dragging picks the row up and moves it; the rows it passes
 * move aside to show where it will land; letting go calls `onMove`. The grip doesn't scroll the
 * page (touch-action: none in the CSS); the rest of the row still does. Without a pointer, the
 * grip takes focus and the up and down arrow keys move the row, and the move is announced.
 * A tap on the grip, with no drag, is still a click.
 */
export function useReorder({ count, onMove, describe, disabled = false }: {
  count: number
  onMove: (from: number, to: number) => void
  /** The row's name, for what's announced. */
  describe: (index: number) => string
  /** While true (a move being saved), nothing can be picked up or moved, and nothing is announced. */
  disabled?: boolean
}) {
  const rows = useRef<(HTMLElement | null)[]>([])
  const grips = useRef<(HTMLElement | null)[]>([])
  const press = useRef<Press | null>(null)
  // Set when a press became a drag, so the click that ends it isn't taken as a tap.
  const dragged = useRef(false)
  const [drag, setDrag] = useState<{ from: number; to: number; dy: number; shift: number } | null>(null)
  const [announcement, setAnnouncement] = useState('')
  const focusAfter = useRef<number | null>(null)

  // After a move by the keys, the focus stays with the row that moved.
  useEffect(() => {
    if (focusAfter.current !== null) {
      grips.current[focusAfter.current]?.focus()
      focusAfter.current = null
    }
  })

  function landing(p: Press, dy: number) {
    const from = p.rects[p.index]
    if (from === undefined) return p.index
    const centre = from.top + from.height / 2 + dy
    const mid = (rect: Place) => rect.top + rect.height / 2
    let to = p.index
    for (let i = p.index + 1; i < p.rects.length; i++) {
      const rect = p.rects[i]
      if (rect !== undefined && centre > mid(rect)) to = i
    }
    for (let i = p.index - 1; i >= 0; i--) {
      const rect = p.rects[i]
      if (rect !== undefined && centre < mid(rect)) to = i
    }
    return to
  }

  function end() {
    press.current = null
    setDrag(null)
  }

  return {
    /** Spread on the grip button. `onClick` is what a tap does. */
    grip: (index: number, onClick?: () => void) => ({
      ref: (element: HTMLElement | null) => {
        grips.current[index] = element
      },
      onPointerDown: (event: PointerEvent<HTMLElement>) => {
        if (disabled || event.button !== 0) return
        const rects = rows.current.slice(0, count).map((row) => {
          const rect = row?.getBoundingClientRect()
          return { top: rect?.top ?? 0, height: rect?.height ?? 0 }
        })
        press.current = { index, y: event.clientY, rects, active: false, to: index }
        dragged.current = false
        event.currentTarget.setPointerCapture?.(event.pointerId)
      },
      onPointerMove: (event: PointerEvent<HTMLElement>) => {
        const p = press.current
        if (p === null) return
        const dy = event.clientY - p.y
        if (!p.active && Math.abs(dy) < SLOP) return
        p.active = true
        dragged.current = true
        const from = p.rects[index]
        const next = p.rects[index + 1] ?? p.rects[index - 1]
        // How far the others move aside: one row's height and the space between rows.
        const shift = from === undefined ? 0 : next === undefined ? from.height : Math.abs(next.top - from.top)
        p.to = landing(p, dy)
        setDrag({ from: p.index, to: p.to, dy, shift })
      },
      onPointerUp: () => {
        const p = press.current
        end()
        if (p?.active && p.to !== p.index) onMove(p.index, p.to)
      },
      onPointerCancel: () => {
        // No click follows a cancelled drag, so nothing is left to swallow one later.
        dragged.current = false
        end()
      },
      onClick: () => {
        if (dragged.current) {
          dragged.current = false
          return
        }
        onClick?.()
      },
      onKeyDown: (event: KeyboardEvent<HTMLElement>) => {
        // A key is never the end of a drag: the click Enter or Space makes is a tap.
        dragged.current = false
        const by = event.key === 'ArrowUp' ? -1 : event.key === 'ArrowDown' ? 1 : 0
        const to = index + by
        if (by === 0 || to < 0 || to >= count) return
        if (disabled) {
          // Nothing moves, so nothing is read out and the focus stays put; the arrow key doesn't scroll.
          event.preventDefault()
          return
        }
        event.preventDefault()
        focusAfter.current = to
        setAnnouncement(`${describe(index)}: moved to ${to + 1} of ${count}`)
        onMove(index, to)
      },
    }),
    /** Spread on the row: it lifts while dragged, and the others move aside. */
    row: (index: number) => {
      let style: CSSProperties | undefined
      let lifted = false
      if (drag !== null) {
        if (index === drag.from) {
          lifted = true
          style = { transform: `translateY(${drag.dy}px)` }
        } else if (drag.from < drag.to && index > drag.from && index <= drag.to) {
          style = { transform: `translateY(${-drag.shift}px)` }
        } else if (drag.to < drag.from && index >= drag.to && index < drag.from) {
          style = { transform: `translateY(${drag.shift}px)` }
        }
      }
      return {
        ref: (element: HTMLElement | null) => {
          rows.current[index] = element
        },
        style,
        'data-dragging': lifted ? 'true' : undefined,
        'data-reordering': drag !== null && !lifted ? 'true' : undefined,
      }
    },
    /** Where the moves by keys are read out. */
    announcer: <p className="visually-hidden" aria-live="polite">{announcement}</p>,
  }
}

/** The list with one row moved from `from` to `to`. */
export function moved<T>(list: T[], from: number, to: number): T[] {
  const next = [...list]
  const [row] = next.splice(from, 1)
  if (row !== undefined) next.splice(to, 0, row)
  return next
}
