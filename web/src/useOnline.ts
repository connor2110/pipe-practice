import { useEffect, useState } from 'react'

/**
 * Whether the phone has a connection, following it as it comes and goes, and when it last came
 * back (a time in milliseconds), for a brief "Back online" note.
 */
export function useOnline(): { online: boolean; cameBackAt: number | null } {
  const [online, setOnline] = useState(() => typeof navigator === 'undefined' || navigator.onLine !== false)
  const [cameBackAt, setCameBackAt] = useState<number | null>(null)
  useEffect(() => {
    const up = () => {
      setOnline(true)
      setCameBackAt(Date.now())
    }
    const down = () => setOnline(false)
    window.addEventListener('online', up)
    window.addEventListener('offline', down)
    return () => {
      window.removeEventListener('online', up)
      window.removeEventListener('offline', down)
    }
  }, [])
  return { online, cameBackAt }
}
