import { Check } from 'lucide-react'

/**
 * A tune's tick: an empty circle, filled with a tick once played. A real button, labelled for
 * screen readers, at least 44px to tap.
 */
export function Tick({ played, label, onToggle }: { played: boolean; label: string; onToggle: () => void }) {
  return (
    <button type="button" className={`tick${played ? ' tick-played' : ''}`} aria-pressed={played}
      aria-label={`${label}: ${played ? 'played' : 'not played'}`} onClick={onToggle}>
      <span className="tick-circle" aria-hidden="true">{played && <Check size={16} strokeWidth={3} />}</span>
    </button>
  )
}

/** The tick for a whole item at the end of a session: filled, half filled or empty. */
export function ItemTick({ state }: { state: 'played' | 'part' | 'skipped' }) {
  return <span className={`tick-circle item-tick-${state}`} aria-hidden="true" />
}
