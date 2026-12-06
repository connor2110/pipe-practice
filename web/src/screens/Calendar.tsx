import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useState } from 'react'
import { api } from '../api'
import { useLoad } from '../useLoad'

const WEEKDAYS = ['M', 'T', 'W', 'T', 'F', 'S', 'S']

/** "2026-12" moved by `by` months. */
function shift(month: string, by: number): string {
  const [year, number] = month.split('-').map(Number) as [number, number]
  const moved = new Date(Date.UTC(year, number - 1 + by, 1))
  return `${moved.getUTCFullYear()}-${String(moved.getUTCMonth() + 1).padStart(2, '0')}`
}

/**
 * The practice calendar on Progress (DESIGN.md, "Practice calendar on Progress"; Connor, 6 Dec
 * 2026): one month at a time, Monday first, each practised date a filled accent circle. Which
 * dates count is the API's, by the streak's own rule, so the two always agree; this only lays out
 * the grid. Arrows move by a month, never past this one or back before the first practised date.
 * Tapping a practised date opens that night's log. No gold: a missed day isn't something to fix.
 */
export function Calendar({ date, onOpen }: { date: string; onOpen: (date: string) => void }) {
  const thisMonth = date.slice(0, 7)
  const [month, setMonth] = useState(thisMonth)
  const loaded = useLoad(() => api.calendar(date, month), `${date}/${month}`)

  const [year, number] = month.split('-').map(Number) as [number, number]
  const days = new Date(Date.UTC(year, number, 0)).getUTCDate()
  // Blank cells before the 1st, Monday first.
  const lead = (new Date(Date.UTC(year, number - 1, 1)).getUTCDay() + 6) % 7
  const title = new Date(Date.UTC(year, number - 1, 1)).toLocaleDateString('en-GB', { month: 'long', year: 'numeric', timeZone: 'UTC' })
  const monthName = title.split(' ')[0]
  const calendar = loaded.state === 'ready' ? loaded.value : null
  const dates = Array.isArray(calendar?.practised) ? calendar.practised : []
  const practised = new Set(dates)
  const first = calendar?.firstPractised?.slice(0, 7) ?? null

  return (
    <section className="calendar" aria-label="Practice calendar">
      <div className="calendar-heading">
        <button type="button" className="icon-button" aria-label="Previous month"
          disabled={first === null || month <= first} onClick={() => setMonth(shift(month, -1))}>
          <ChevronLeft size={20} aria-hidden="true" />
        </button>
        <h2 className="block-label calendar-title">{title}</h2>
        <button type="button" className="icon-button" aria-label="Next month"
          disabled={month >= thisMonth} onClick={() => setMonth(shift(month, 1))}>
          <ChevronRight size={20} aria-hidden="true" />
        </button>
      </div>
      <div className="calendar-grid" role="list" aria-busy={loaded.state === 'loading'}>
        {WEEKDAYS.map((day, i) => <span key={`w${i}`} className="calendar-weekday secondary" aria-hidden="true">{day}</span>)}
        {Array.from({ length: lead }, (_, i) => <span key={`b${i}`} aria-hidden="true" />)}
        {Array.from({ length: days }, (_, i) => {
          const day = i + 1
          const iso = `${month}-${String(day).padStart(2, '0')}`
          const label = `${day} ${monthName}`
          if (practised.has(iso)) {
            return (
              <span key={iso} role="listitem">
                <button type="button" className="calendar-day practised figures" aria-label={`${label}, practised`}
                  onClick={() => onOpen(iso)}>{day}</button>
              </span>
            )
          }
          const when = iso > date ? ' future' : iso === date ? ' today' : ''
          return (
            <span key={iso} role="listitem" className={`calendar-day figures${when}`} aria-label={label}>{day}</span>
          )
        })}
      </div>
      {calendar && <p className="secondary figures calendar-count">{dates.length} of {days} days</p>}
    </section>
  )
}
