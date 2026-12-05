import { api, type Item } from '../api'
import { longDate, minutesAndSeconds, nightsInARow } from '../format'
import { useLoad } from '../useLoad'

/** A tune's slot in a combination, shown in small text above it: March, Strathspey, Reel. */
const SLOT_NAMES: Record<string, string> = {
  MARCH_2_4: 'March', MARCH_3_4: 'March', MARCH_6_8: 'March', MARCH_9_8: 'March',
  STRATHSPEY: 'Strathspey', REEL: 'Reel', HORNPIPE: 'Hornpipe', JIG: 'Jig',
  SLOW_AIR: 'Slow air', PIOBAIREACHD: 'Piobaireachd',
}

/**
 * The Tonight overview: the date, the streak, the plan and length, then the session as a running
 * order, block by block, one row per tune.
 */
export function Tonight({ date }: { date: string }) {
  const tonight = useLoad(() => api.recommend(date), date)

  if (tonight.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (tonight.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title">Tonight</h1>
        <p role="alert">{tonight.message}</p>
      </main>
    )
  }
  const recommendation = tonight.value
  return (
    <main className="screen">
      <header className="tonight-header">
        <span className="secondary">{longDate(date)}</span>
        {recommendation.streaks.current > 0 && (
          <span className="streak">{nightsInARow(recommendation.streaks.current)}</span>
        )}
      </header>
      <h1 className="title">Tonight</h1>

      <div className="chips">
        <span className="chip">{recommendation.plan.name}</span>
        <span className="chip figures">{minutesAndSeconds(recommendation.lengthSeconds)}</span>
      </div>

      {recommendation.notices.map((notice) => (
        <p key={notice} className="notice">{notice}</p>
      ))}

      <ol className="running-order hairline-list">
        {recommendation.items.map((item, index) => (
          <ItemBlock key={index} item={item} upNext={index === 0} />
        ))}
      </ol>

      <p className="secondary figures total">
        {minutesAndSeconds(recommendation.totalSeconds)} of {minutesAndSeconds(recommendation.lengthSeconds)} planned
      </p>
    </main>
  )
}

function ItemBlock({ item, upNext }: { item: Item; upNext: boolean }) {
  return (
    <li className="item-block">
      <div className="item-heading">
        <span className="block-label">{item.name}</span>
        {upNext && <span className="tag tag-gold">Up next</span>}
        <span className="secondary figures item-time">{minutesAndSeconds(item.lengthSeconds)}</span>
      </div>
      <ul className="hairline-list">
        {item.tunes.map((tune, index) => (
          <li key={`${tune.id}-${index}`} className="tune-row">
            {item.kind === 'FORMAT' && <span className="slot secondary">{SLOT_NAMES[tune.type]}</span>}
            <span className="tune-name">{tune.name}</span>
          </li>
        ))}
      </ul>
    </li>
  )
}
