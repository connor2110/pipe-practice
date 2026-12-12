import type { Item, Recommendation } from '../api'
import { itemName, minutesAndSeconds } from '../format'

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

/**
 * The date's extra items without what tonight's items already have. The engine works the extras
 * out as if the length suggestion were taken; if the piper keeps the plan's items instead, some of
 * their tunes (or a fixed set) may already be in tonight. A group left with no tunes goes.
 */
export function extrasNotIn(items: Item[], extras: Item[]): Item[] {
  const tunes = new Set(items.flatMap((item) => item.tunes.map((tune) => tune.id)))
  const sets = new Set(items.flatMap((item) => (item.fixedSetId === null ? [] : [item.fixedSetId])))
  return extras.flatMap((extra) => {
    if (extra.kind === 'FIXED_SET') {
      return extra.fixedSetId !== null && sets.has(extra.fixedSetId) ? [] : [extra]
    }
    const left = extra.tunes.filter((tune) => !tunes.has(tune.id))
    if (left.length === 0) return []
    return [{ ...extra, tunes: left, lengthSeconds: left.reduce((sum, tune) => sum + tune.lengthSeconds, 0) }]
  })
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
  const those = names.length === 1 ? 'It' : names.length === 2 ? 'Those Two' : `Those ${names.length}`
  return (
    <section className="choice" aria-label="Shorter night">
      <span className="tag tag-gold figures">Over by {minutesAndSeconds(over)}</span>
      {choosing ? (
        <p>
          Tap Drop on the items to leave out tonight: that makes it {minutesAndSeconds(kept)} of{' '}
          {minutesAndSeconds(recommendation.lengthSeconds)}.
          {stays.length === 0 && ' Keep at least one item to play.'}
        </p>
      ) : (
        <p>
          Drop {listNames(names)}, to make it {minutesAndSeconds(suggestion.totalSeconds)} of{' '}
          {minutesAndSeconds(recommendation.lengthSeconds)}.{stays.length > 0 && ` ${listNames(stays)} stay.`}
        </p>
      )}
      <button type="button" className="primary-button" disabled={choosing && (names.length === 0 || stays.length === 0)}
        onClick={onDrop}>
        {choosing ? (names.length === 0 ? 'Drop These' : `Drop ${those}`) : `Drop ${those}`}
      </button>
      {!choosing && <button type="button" className="second-button" onClick={onChoose}>Drop Something Else</button>}
      <button type="button" className="second-button" onClick={onKeep}>Keep It All</button>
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
            <span className="block-label type-heading">{itemName(item)}</span>
            <span className="secondary">{item.tunes.map((tune) => tune.name).join(', ')}</span>
          </li>
        ))}
      </ul>
      <p className="secondary figures">
        With them: {minutesAndSeconds(suggestion.totalSeconds)} of {minutesAndSeconds(recommendation.lengthSeconds)}
      </p>
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={onAdd}>{added.size === 1 ? 'Add It' : 'Add Them'}</button>
        <button type="button" className="chip" onClick={onDecline}>No Thanks</button>
      </div>
    </section>
  )
}

/**
 * The small line under the date's tag when another date falls inside the same fortnight (builder
 * note 54): "Then Christmas concert, 3 days later". Both are calendar days, counted in UTC.
 */
export function thenLine(name: string, from: string, to: string): string {
  const days = Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000)
  if (days === 0) return `Then ${name}, the same day.`
  return `Then ${name}, ${days} ${days === 1 ? 'day' : 'days'} later.`
}

/**
 * The fortnight before the date to be ready for: what still needs a play and isn't in tonight's
 * plan, offered as extra items. Both buttons are outlined: "Start playing" stays the one primary.
 */
export function DateComing({ recommendation, items, onAdd, onDecline }: {
  recommendation: Recommendation
  /** Tonight's items as answered so far: what they already have isn't offered or counted. */
  items: Item[]
  onAdd: () => void
  onDecline: () => void
}) {
  const report = recommendation.dateReport
  if (report === null) return null
  const offered = extrasNotIn(items, report.offeredAdditions)
  const offeredTunes = offered.reduce((sum, item) => sum + (item.kind === 'FIXED_SET' ? 1 : item.tunes.length), 0)
  const tonightsTunes = new Set(items.flatMap((item) => item.tunes.map((tune) => tune.id)))
  const tonightsSets = new Set(items.map((item) => item.fixedSetId))
  const later = report.tunesStillToPlay.filter((id) => !tonightsTunes.has(id)).length
    + report.fixedSetsStillToPlay.filter((id) => !tonightsSets.has(id)).length
  const name = report.targetName ?? 'the date'
  const days = report.daysLeft === 0 ? `Today: ${name}` : `${report.daysLeft} ${report.daysLeft === 1 ? 'day' : 'days'} to ${name}`
  return (
    <section className="choice" aria-label="Date coming">
      <span className="tag tag-gold">{days}</span>
      {report.nextDate && report.nextName && (
        <p className="secondary">{thenLine(report.nextName, report.targetDate, report.nextDate)}</p>
      )}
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
          <button type="button" className="chip" onClick={onAdd}>Add the Other {offeredTunes}</button>
          <button type="button" className="chip" onClick={onDecline}>Not Tonight</button>
        </div>
      )}
    </section>
  )
}
