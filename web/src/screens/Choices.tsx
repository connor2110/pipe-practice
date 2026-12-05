import type { Item, Recommendation } from '../api'
import { minutesAndSeconds } from '../format'

/**
 * Which items one list has that another doesn't, by name ("MSR", "3/4 marches", a set's name),
 * taking the later ones first: when items alike are dropped, the later one goes.
 */
export function itemsNotIn(items: Item[], others: Item[]): Set<number> {
  const left = new Map<string, number>()
  others.forEach((item) => left.set(item.name, (left.get(item.name) ?? 0) + 1))
  const extra = new Set<number>()
  items.forEach((item, i) => {
    const count = left.get(item.name) ?? 0
    if (count > 0) {
      left.set(item.name, count - 1)
    } else {
      extra.add(i)
    }
  })
  // Matched first to last, so the extras are the later ones of each name.
  return extra
}

/** "MSR", "an MSR and 3/4 marches", "MSR, 3/4 marches and Piobaireachd". */
export function listNames(names: string[]): string {
  if (names.length <= 1) return names.join('')
  return `${names.slice(0, -1).join(', ')} and ${names.at(-1)}`
}

/**
 * A shorter night: the plan is over tonight's length, so whole items are suggested for dropping.
 * Gold, as it needs an answer. Nothing changes until the piper answers.
 */
export function ShorterNight({ recommendation, dropped, choosing, onDrop, onKeep, onChoose }: {
  recommendation: Recommendation
  /** The items to drop: the suggestion's, or the piper's own choice. */
  dropped: Set<number>
  /** Whether the piper is choosing which items to drop ("Drop something else"). */
  choosing: boolean
  onDrop: () => void
  onKeep: () => void
  onChoose: () => void
}) {
  const suggestion = recommendation.suggestion
  if (suggestion === null) return null
  const over = recommendation.totalSeconds - recommendation.lengthSeconds
  const names = recommendation.items.filter((_, i) => dropped.has(i)).map((item) => item.name)
  const stays = recommendation.items.filter((_, i) => !dropped.has(i)).map((item) => item.name)
  const kept = recommendation.items.reduce((sum, item, i) => sum + (dropped.has(i) ? 0 : item.lengthSeconds), 0)
  const those = names.length === 1 ? 'it' : names.length === 2 ? 'those two' : `those ${names.length}`
  return (
    <section className="choice" aria-label="Shorter night">
      <span className="tag tag-gold figures">Over by {minutesAndSeconds(over)}</span>
      {choosing ? (
        <p>
          Tap Drop on the items to leave out tonight: that makes it {minutesAndSeconds(kept)} of{' '}
          {minutesAndSeconds(recommendation.lengthSeconds)}.
        </p>
      ) : (
        <p>
          Drop {listNames(names)}, to make it {minutesAndSeconds(suggestion.totalSeconds)} of{' '}
          {minutesAndSeconds(recommendation.lengthSeconds)}.{stays.length > 0 && ` ${listNames(stays)} stay.`}
        </p>
      )}
      <button type="button" className="primary-button" disabled={choosing && names.length === 0} onClick={onDrop}>
        {choosing ? (names.length === 0 ? 'Drop these' : `Drop ${those}`) : `Drop ${those}`}
      </button>
      {!choosing && <button type="button" className="link-button" onClick={onChoose}>Drop something else</button>}
      <button type="button" className="link-button" onClick={onKeep}>Keep it all</button>
    </section>
  )
}

/** A longer night than usual: whole items that would fit, offered in accent (no attention needed). */
export function LongerNight({ recommendation, onAdd, onDecline }: {
  recommendation: Recommendation
  onAdd: () => void
  onDecline: () => void
}) {
  const suggestion = recommendation.suggestion
  if (suggestion === null) return null
  const added = itemsNotIn(suggestion.items, recommendation.items)
  const room = recommendation.lengthSeconds - recommendation.totalSeconds
  return (
    <section className="choice" aria-label="Longer night">
      <p className="streak figures">Room for {minutesAndSeconds(room)} more</p>
      <ul className="hairline-list">
        {suggestion.items.filter((_, i) => added.has(i)).map((item, i) => (
          <li key={i} className="tune-row">
            <span className="block-label">{item.name}</span>
            <span className="secondary">{item.tunes.map((tune) => tune.name).join(', ')}</span>
          </li>
        ))}
      </ul>
      <p className="secondary figures">
        With them: {minutesAndSeconds(suggestion.totalSeconds)} of {minutesAndSeconds(recommendation.lengthSeconds)}
      </p>
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={onAdd}>{added.size === 1 ? 'Add it' : 'Add them'}</button>
        <button type="button" className="chip" onClick={onDecline}>No thanks</button>
      </div>
    </section>
  )
}

/**
 * The fortnight before the date to be ready for: what still needs a play and isn't in tonight's
 * plan, offered as extra items. Both buttons are outlined: "Start playing" stays the one primary.
 */
export function DateComing({ recommendation, onAdd, onDecline }: {
  recommendation: Recommendation
  onAdd: () => void
  onDecline: () => void
}) {
  const report = recommendation.dateReport
  if (report === null) return null
  const offered = report.offeredAdditions
  const offeredTunes = offered.reduce((sum, item) => sum + (item.kind === 'FIXED_SET' ? 1 : item.tunes.length), 0)
  const later = report.tunesStillToPlay.length + report.fixedSetsStillToPlay.length
  const name = report.targetName ?? 'the date'
  const days = report.daysLeft === 0 ? `Today: ${name}` : `${report.daysLeft} ${report.daysLeft === 1 ? 'day' : 'days'} to ${name}`
  return (
    <section className="choice" aria-label="Date coming">
      <span className="tag tag-gold">{days}</span>
      {offered.length === 0 && later === 0 ? (
        <p>Everything in rotation has had a play since the fortnight began, or will tonight.</p>
      ) : (
        <p>
          {offeredTunes > 0 && `${offeredTunes} still ${offeredTunes === 1 ? 'needs' : 'need'} a play and ${offeredTunes === 1 ? "isn't" : "aren't"} in tonight's plan. `}
          {later > 0 && (report.fitsInTimeLeft
            ? `${later} more ${later === 1 ? 'comes' : 'come'} up in the sessions before then.`
            : `${later} more may not all fit in the time left.`)}
        </p>
      )}
      {offered.length > 0 && (
        <div className="outlined-pair">
          <button type="button" className="chip" onClick={onAdd}>Add the other {offeredTunes}</button>
          <button type="button" className="chip" onClick={onDecline}>Not tonight</button>
        </div>
      )}
    </section>
  )
}
