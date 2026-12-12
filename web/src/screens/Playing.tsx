import { useEffect, useState } from 'react'
import type { Item } from '../api'
import { itemName, minutesAndSeconds } from '../format'
import { SLOT_NAMES } from './slots'
import { Tick } from './Tick'
import { isTimed } from './timed'
import type { SessionLog } from './useSessionLog'

/** Seconds of the tunes marked played, and of the timed blocks (a warm-up) done. */
export function secondsPlayed(items: Item[], played: boolean[][]): number {
  return items.reduce((total, item, i) => total + (isTimed(item)
    ? (played[i]?.[0] ? item.lengthSeconds : 0)
    : item.tunes.reduce((sum, tune, t) => sum + (played[i]?.[t] ? tune.lengthSeconds : 0), 0)), 0)
}

/**
 * The playing screen: one item at a time. A strip of segments shows where the session is (done in
 * accent, current in gold); the current item's tunes are large. "Played" logs the whole item,
 * "Part played" lets the piper tick the tunes they played, "Skip" moves on without logging.
 */
export function Playing({ items, log, current, restSeconds = 0, onMove, onWhole, onDone, onSwap }: {
  items: Item[]
  log: SessionLog
  current: number
  /** The rest between every two items: a countdown before the next one, with "Skip rest". */
  restSeconds?: number
  onMove: (index: number) => void
  onWhole: () => void
  onDone: () => void
  onSwap: () => void
}) {
  const [partly, setPartly] = useState(false)
  // Between items: the rest before the current one is counting down.
  const [resting, setResting] = useState(false)
  const item = items[current]
  if (item === undefined) {
    return null
  }
  // What's left: the items not played yet, the rests between them, and the rest under way.
  const toGo = items.slice(current).reduce((total, it, offset) => total + (isTimed(it)
    ? (log.played[current + offset]?.[0] ? 0 : it.lengthSeconds)
    : it.tunes.reduce((sum, tune, t) => sum + (log.played[current + offset]?.[t] ? 0 : tune.lengthSeconds), 0)), 0)
    + restSeconds * (items.length - 1 - current + (resting ? 1 : 0))

  function next() {
    setPartly(false)
    if (current + 1 < items.length) {
      onMove(current + 1)
      setResting(restSeconds > 0)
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
      {/* For screen readers, which expect a page title; the design shows the item instead. */}
      <h1 className="visually-hidden">Playing: {itemName(item)}</h1>
      <ol className="strip" aria-label="The session">
        {items.map((it, i) => (
          <li key={i} className={i < current ? 'strip-done' : i === current ? 'strip-current' : ''}>
            <span className="visually-hidden">
              {itemName(it)}{i < current ? ', done' : i === current ? ', now playing' : ''}
            </span>
          </li>
        ))}
      </ol>
      <div className="playing-bar">
        <button type="button" className="link-button" onClick={onWhole}>Whole Session</button>
        <span className="secondary figures">
          {minutesAndSeconds(secondsPlayed(items, log.played))} played · {minutesAndSeconds(toGo)} to go
        </span>
      </div>

      {resting ? (
        <RestNowPlaying key={current} seconds={restSeconds} next={item.name} onDone={() => setResting(false)} />
      ) : isTimed(item) ? (
        <TimedNowPlaying key={current} item={item} onDone={() => {
          log.mark(current, 0, true)
          next()
        }} onSkip={next} />
      ) : (
      <>
      <section className="now-playing" aria-label="Now Playing">
        <div className="item-heading">
          <span className="block-label">{itemName(item)}</span>
          <span className="tag tag-gold">Now Playing</span>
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
          <button type="button" className="link-button" onClick={onSwap}>Swap a Tune</button>
        )}
      </section>

      {log.error && (
        <p className={log.retrying ? 'secondary' : undefined} role={log.retrying ? 'status' : 'alert'}>{log.error}</p>
      )}

      <div className="playing-actions">
        {partly ? (
          <button type="button" className="primary-button" onClick={next}>Next Item</button>
        ) : (
          <>
            <button type="button" className="primary-button" onClick={playedAll}>Played</button>
            <div className="outlined-pair">
              <button type="button" className="chip" onClick={() => setPartly(true)}>Part Played</button>
              <button type="button" className="chip" onClick={next}>Skip</button>
            </div>
          </>
        )}
      </div>
      </>
      )}

      {(resting || current + 1 < items.length) && (
        <section aria-label="Up Next" className="up-next">
          <h2 className="secondary up-next-heading">Up Next</h2>
          <ul className="hairline-list">
            {items.slice(resting ? current : current + 1, (resting ? current : current + 1) + 3).map((it, i) => (
              <li key={i} className="tune-row">
                <span>{itemName(it)}</span>
                <span className="secondary figures tune-figures">{minutesAndSeconds(it.lengthSeconds)}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </main>
  )
}

/**
 * A rest between items (Settings; PLAN.md section 9): it counts down at once and, at nought, moves
 * on to the next item. "Skip rest" moves on straight away. It isn't logged, and a skipped rest
 * shows nowhere afterwards.
 */
function RestNowPlaying({ seconds, next, onDone }: { seconds: number; next: string; onDone: () => void }) {
  const [left, setLeft] = useState(seconds)
  useEffect(() => {
    const timer = setInterval(() => setLeft((s) => Math.max(0, s - 1)), 1000)
    return () => clearInterval(timer)
  }, [])
  useEffect(() => {
    if (left === 0) onDone()
    // Only when the countdown reaches nought.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [left])
  return (
    <>
      <section className="now-playing" aria-label="Rest">
        <div className="item-heading">
          <span className="block-label">Rest</span>
        </div>
        <p className="tune-name big-tune-name figures countdown" role="timer" aria-live="off"
          aria-label={`${minutesAndSeconds(left)} of rest left`}>{minutesAndSeconds(left)}</p>
        <p className="secondary">Then {next}.</p>
      </section>
      <div className="playing-actions">
        <button type="button" className="primary-button" onClick={onDone}>Skip Rest</button>
      </div>
    </>
  )
}

/**
 * A timed block (a warm-up or the like) while playing: a countdown from its minutes. It starts
 * when the piper presses Start, can be paused, and at nought marks the block done and moves on
 * (DESIGN.md: "countdown timer, then on"; Connor, 5 Dec 2026). "Done" moves on early; "Skip"
 * moves on without marking it done.
 */
function TimedNowPlaying({ item, onDone, onSkip }: { item: Item; onDone: () => void; onSkip: () => void }) {
  const [left, setLeft] = useState(item.lengthSeconds)
  const [running, setRunning] = useState(false)
  useEffect(() => {
    if (!running) return
    const timer = setInterval(() => setLeft((seconds) => Math.max(0, seconds - 1)), 1000)
    return () => clearInterval(timer)
  }, [running])
  useEffect(() => {
    if (left === 0) {
      if (typeof navigator.vibrate === 'function') navigator.vibrate(300)
      onDone()
    }
    // Only when the countdown reaches nought.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [left])
  return (
    <>
      <section className="now-playing" aria-label="Now Playing">
        <div className="item-heading">
          <span className="block-label">{item.name}</span>
          <span className="tag tag-gold">Now</span>
        </div>
        <p className="tune-name big-tune-name figures countdown" role="timer" aria-live="off"
          aria-label={`${minutesAndSeconds(left)} left`}>{minutesAndSeconds(left)}</p>
        <p className="secondary">It counts towards tonight's time, and isn't logged.</p>
      </section>
      <div className="playing-actions">
        <button type="button" className="primary-button" onClick={() => setRunning(!running)}>
          {running ? 'Pause' : left < item.lengthSeconds ? 'Carry On' : 'Start'}
        </button>
        <div className="outlined-pair">
          <button type="button" className="chip" onClick={onDone}>Done</button>
          <button type="button" className="chip" onClick={onSkip}>Skip</button>
        </div>
      </div>
    </>
  )
}
