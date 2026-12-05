import { useState } from 'react'
import type { Item } from '../api'
import { minutesAndSeconds } from '../format'
import { SLOT_NAMES } from './slots'
import { Tick } from './Tick'
import type { SessionLog } from './useSessionLog'
import { OfflineNote } from './Offline'

/** Seconds of the tunes marked played. */
export function secondsPlayed(items: Item[], played: boolean[][]): number {
  return items.reduce((total, item, i) =>
    total + item.tunes.reduce((sum, tune, t) => sum + (played[i]?.[t] ? tune.lengthSeconds : 0), 0), 0)
}

/**
 * The playing screen: one item at a time. A strip of segments shows where the session is (done in
 * accent, current in gold); the current item's tunes are large. "Played" logs the whole item,
 * "Part played" lets the piper tick the tunes they played, "Skip" moves on without logging.
 */
export function Playing({ items, log, current, onMove, onWhole, onDone, onSwap }: {
  items: Item[]
  log: SessionLog
  current: number
  onMove: (index: number) => void
  onWhole: () => void
  onDone: () => void
  onSwap: () => void
}) {
  const [partly, setPartly] = useState(false)
  const item = items[current]
  if (item === undefined) {
    return null
  }
  const toGo = items.slice(current).reduce((total, it, offset) =>
    total + it.tunes.reduce((sum, tune, t) => sum + (log.played[current + offset]?.[t] ? 0 : tune.lengthSeconds), 0), 0)

  function next() {
    setPartly(false)
    if (current + 1 < items.length) {
      onMove(current + 1)
    } else {
      onDone()
    }
  }

  function playedAll() {
    item?.tunes.forEach((_, t) => log.mark(current, t, true))
    next()
  }

  return (
    <main className="screen playing">
      <ol className="strip" aria-label="The session">
        {items.map((it, i) => (
          <li key={i} className={i < current ? 'strip-done' : i === current ? 'strip-current' : ''}>
            <span className="visually-hidden">
              {it.name}{i < current ? ', done' : i === current ? ', now playing' : ''}
            </span>
          </li>
        ))}
      </ol>
      <div className="playing-bar">
        <button type="button" className="link-button" onClick={onWhole}>Whole session</button>
        <span className="secondary figures">
          {minutesAndSeconds(secondsPlayed(items, log.played))} played · {minutesAndSeconds(toGo)} to go
        </span>
      </div>

      <section className="now-playing" aria-label="Now playing">
        <div className="item-heading">
          <span className="block-label">{item.name}</span>
          <span className="tag tag-gold">Now playing</span>
          <span className="secondary figures item-time">{minutesAndSeconds(item.lengthSeconds)}</span>
        </div>
        <ul className="hairline-list">
          {item.tunes.map((tune, t) => (
            <li key={`${tune.id}-${t}`} className="playing-tune">
              <span className="playing-tune-text">
                {item.kind === 'FORMAT' && <span className="slot secondary">{SLOT_NAMES[tune.type]}</span>}
                <span className="tune-name big-tune-name">{tune.name}</span>
              </span>
              {partly && (
                <Tick played={log.played[current]?.[t] ?? false} label={tune.name}
                  onToggle={() => log.mark(current, t, !(log.played[current]?.[t] ?? false))} />
              )}
            </li>
          ))}
        </ul>
        {item.kind !== 'FIXED_SET' && (
          <button type="button" className="link-button" onClick={onSwap}>Swap a tune</button>
        )}
      </section>

      {log.error && <p role="alert">Couldn't save that: {log.error}</p>}
      <OfflineNote pending={log.pending} />

      <div className="playing-actions">
        {partly ? (
          <button type="button" className="primary-button" onClick={next}>Next item</button>
        ) : (
          <>
            <button type="button" className="primary-button" onClick={playedAll}>Played</button>
            <div className="outlined-pair">
              <button type="button" className="chip" onClick={() => setPartly(true)}>Part played</button>
              <button type="button" className="chip" onClick={next}>Skip</button>
            </div>
          </>
        )}
      </div>

      {current + 1 < items.length && (
        <section aria-label="Up next" className="up-next">
          <h2 className="secondary up-next-heading">Up next</h2>
          <ul className="hairline-list">
            {items.slice(current + 1, current + 4).map((it, i) => (
              <li key={i} className="tune-row">
                <span>{it.name}</span>
                <span className="secondary figures tune-figures">{minutesAndSeconds(it.lengthSeconds)}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </main>
  )
}
