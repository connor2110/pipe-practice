import { useEffect, useState } from 'react'

export type Loaded<T> =
  | { state: 'loading' }
  | { state: 'failed'; message: string }
  | { state: 'ready'; value: T }

/**
 * Loads once, and again when `key` changes: loading, then the value or why it failed. A result
 * remembers the key it was loaded for, so a new key reads as loading until its own result comes.
 */
export function useLoad<T>(load: () => Promise<T>, key: string): Loaded<T> {
  const [result, setResult] = useState<{ key: string; loaded: Loaded<T> } | null>(null)
  useEffect(() => {
    let current = true
    load()
      .then((value) => current && setResult({ key, loaded: { state: 'ready', value } }))
      .catch((error: unknown) => current && setResult({
        key,
        loaded: { state: 'failed', message: error instanceof Error ? error.message : String(error) },
      }))
    return () => {
      current = false
    }
    // `load` is a new function each render; `key` says when to load again.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key])
  return result?.key === key ? result.loaded : { state: 'loading' }
}
