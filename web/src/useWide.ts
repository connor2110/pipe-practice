import { useEffect, useState } from 'react'

/** The width at which the design's wide layout begins (DESIGN.md, "Wide screens"). */
export const WIDE = '(min-width: 900px)'

/**
 * Whether the screen is wide enough for the sidebar layout, following changes (a window
 * resized, a tablet turned). Without matchMedia (tests, old browsers) it's the narrow layout.
 */
export function useWide(): boolean {
  const [wide, setWide] = useState(() => typeof window.matchMedia === 'function' && window.matchMedia(WIDE).matches)
  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return
    const query = window.matchMedia(WIDE)
    const follow = () => setWide(query.matches)
    query.addEventListener('change', follow)
    return () => query.removeEventListener('change', follow)
  }, [])
  return wide
}
