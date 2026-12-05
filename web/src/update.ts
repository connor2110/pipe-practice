import { useEffect, useState } from 'react'

/**
 * "A new version of Birl is ready" (DESIGN.md, "Installed on a phone"). Each release's service
 * worker is new (its version is stamped in at build), so the browser installs it alongside the
 * one in charge and holds it waiting. The app offers it; it never applies itself, so it can't
 * reload the app while a session is being played. "Update now" puts the new worker in charge and
 * reloads once it is.
 */
export function useUpdate(): { ready: boolean; apply: () => void } {
  const [waiting, setWaiting] = useState<ServiceWorker | null>(null)
  useEffect(() => {
    const workers = typeof navigator === 'undefined' ? undefined : navigator.serviceWorker
    if (workers === undefined) return
    let registration: ServiceWorkerRegistration | undefined
    let gone = false
    // Only an update to an app already in charge: the first install isn't a new version.
    const offer = (worker: ServiceWorker | null) => {
      if (!gone && worker !== null && workers.controller !== null) setWaiting(worker)
    }
    const found = () => {
      const incoming = registration?.installing ?? null
      incoming?.addEventListener('statechange', () => {
        if (incoming.state === 'installed') offer(incoming)
      })
    }
    // An installed app can stay open for days: look for a new version whenever it comes back.
    const look = () => {
      if (document.visibilityState === 'visible') registration?.update().catch(() => {})
    }
    void workers.getRegistration().then((found_) => {
      if (gone || found_ === undefined) return
      registration = found_
      offer(found_.waiting)
      found_.addEventListener('updatefound', found)
    })
    document.addEventListener('visibilitychange', look)
    return () => {
      gone = true
      registration?.removeEventListener('updatefound', found)
      document.removeEventListener('visibilitychange', look)
    }
  }, [])
  return {
    ready: waiting !== null,
    apply: () => {
      if (waiting === null) return
      navigator.serviceWorker.addEventListener('controllerchange', () => window.location.reload(), { once: true })
      waiting.postMessage({ type: 'SKIP_WAITING' })
    },
  }
}
