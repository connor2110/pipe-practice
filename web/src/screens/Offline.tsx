import { useEffect, useState } from 'react'
import { useOnline } from '../useOnline'

/** How long "Back online. Everything is saved." shows. */
const BACK_ONLINE_MS = 4000

/**
 * Offline (DESIGN.md): a grey block while the phone has no connection. Not gold: nothing is
 * wrong, tonight's ticks are kept on the phone and sent when it's back. On reconnecting, once
 * everything has gone, it briefly reads "Back online. Everything is saved." then goes.
 */
export function OfflineNote({ pending }: { pending: boolean }) {
  const { online, cameBackAt } = useOnline()
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    if (cameBackAt === null) return
    const timer = setTimeout(() => setNow(Date.now()), BACK_ONLINE_MS)
    return () => clearTimeout(timer)
  }, [cameBackAt])

  if (!online) {
    return (
      <section className="choice offline" aria-label="Offline">
        <p className="tune-name">Offline</p>
        <p className="secondary">
          Carry on as normal: tonight's ticks are kept on this phone and sent when you're back online.
        </p>
      </section>
    )
  }
  // `now` moves on when the timer fires; until then the note shows from the moment it came back.
  const showing = cameBackAt !== null && Math.max(now, cameBackAt) < cameBackAt + BACK_ONLINE_MS
  return showing && !pending ? <p className="secondary" role="status">Back online. Everything is saved.</p> : null
}

/** Whole days since an ISO date and time, or null without one. */
export function daysAgo(when: string | null | undefined): number | null {
  return when == null ? null : Math.floor((Date.now() - Date.parse(when)) / 86_400_000)
}

/**
 * Only if the phone hasn't managed to save for several days: a gold tag, and a line asking the
 * piper to open the app with a signal (DESIGN.md, "Offline").
 */
export function NotSaved({ since }: { since: string | null | undefined }) {
  const days = daysAgo(since)
  if (days === null || days < 3) return null
  return (
    <section className="choice" aria-label="Not saved">
      <span className="tag tag-gold">Not saved for {days} days</span>
      <p>Some practice is still only on this phone. Open Birl somewhere with a signal so it can save it.</p>
    </section>
  )
}
