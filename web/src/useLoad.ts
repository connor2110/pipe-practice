import { useEffect, useState } from 'react'
import { friendlyError } from './api'

export type Loaded<T> =
  | { state: 'loading' }
  | { state: 'failed'; message: string; retry: () => void }
  | { state: 'ready'; value: T }

/**
 * Loads once, and again when `key` changes: loading, then the value or why it failed, in a
 * sentence a person can act on (`friendlyError`), with `retry` to try again. A result remembers
 * the key it was loaded for, so a new key reads as loading until its own result comes.
 */
export function useLoad<T>(load: () => Promise<T>, key: string): Loaded<T> {
  const [attempt, setAttempt] = useState(0)
  const keyed = `${key}#${attempt}`
  const [result, setResult] = useState<{ key: string; loaded: Loaded<T> } | null>(null)
  useEffect(() => {
    let current = true
    load()
      .then((value) => current && setResult({ key: keyed, loaded: { state: 'ready', value } }))
      .catch((error: unknown) => current && setResult({
        key: keyed,
        loaded: { state: 'failed', message: friendlyError(error), retry: () => setAttempt((n) => n + 1) },
      }))
    return () => {
      current = false
    }
    // `load` is a new function each render; `key` (and a retry) say when to load again.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [keyed])
  return result?.key === keyed ? result.loaded : { state: 'loading' }
}
