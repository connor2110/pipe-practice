import { useEffect, useState } from 'react'

/** How long before the loader shows at all, so a quick answer never flashes it (DESIGN.md). */
const SHOW_AFTER_MS = 400
/** How long before the loader adds "Still working…". */
const SLOW_AFTER_MS = 5000

/**
 * The loader, "playing through" (DESIGN.md, "Loading and waiting"): the icon's three drones, with
 * gold moving from the bass to the second tenor and leaving blue behind it, then resetting. An
 * inline SVG with a CSS animation; with reduced motion, the icon's still colours. It shows only
 * after about 400ms, and after about 5 seconds adds "Still working…". One status for screen
 * readers: "Loading".
 */
export function Loader({ size = 56 }: { size?: 56 | 96 }) {
  const [shown, setShown] = useState(false)
  const [slow, setSlow] = useState(false)
  useEffect(() => {
    const show = setTimeout(() => setShown(true), SHOW_AFTER_MS)
    const still = setTimeout(() => setSlow(true), SLOW_AFTER_MS)
    return () => {
      clearTimeout(show)
      clearTimeout(still)
    }
  }, [])
  return (
    <div className="loader" role="status" aria-label="Loading">
      {shown && (
        <svg className="loader-drones" viewBox="140 100 230 315" width={size} height={size} aria-hidden="true">
          {/* The bass. */}
          <g className="drone drone-bass">
            <rect x="150" y="112" width="64" height="40" rx="12" />
            <rect x="162" y="146" width="40" height="258" rx="10" />
          </g>
          <rect className="drone-cut" x="156" y="236" width="52" height="9" />
          <rect className="drone-cut" x="156" y="318" width="52" height="9" />
          {/* The first tenor. */}
          <g className="drone drone-first">
            <rect x="226" y="176" width="60" height="36" rx="11" />
            <rect x="237" y="206" width="38" height="198" rx="10" />
          </g>
          <rect className="drone-cut" x="231" y="300" width="50" height="9" />
          {/* The second tenor: solid here, not an outline. */}
          <g className="drone drone-second">
            <rect x="302" y="180" width="54" height="30" rx="10" />
            <rect x="312" y="212" width="34" height="188" rx="9" />
          </g>
          <rect className="drone-cut" x="304" y="300" width="50" height="9" />
        </svg>
      )}
      {slow && <p className="secondary">Still working…</p>}
    </div>
  )
}

/** Grey rows the shape of a list's, while it loads (DESIGN.md: lists show no loader). */
export function PlaceholderRows({ rows = 6 }: { rows?: number }) {
  return (
    <div role="status" aria-label="Loading">
      {/* Only shapes: screen readers hear "Loading", not empty rows. */}
      <ul className="hairline-list placeholder-rows" aria-hidden="true">
        {Array.from({ length: rows }, (_, i) => (
          <li key={i} className="tune-row"><span className="placeholder-bar" /></li>
        ))}
      </ul>
    </div>
  )
}

/** A load that failed: one sentence saying what happened, and "Try again" (DESIGN.md). */
export function Failed({ message, retry }: { message: string; retry: () => void }) {
  return (
    <div className="failed">
      <p role="alert">{message}</p>
      <button type="button" className="chip" onClick={retry}>Try again</button>
    </div>
  )
}
