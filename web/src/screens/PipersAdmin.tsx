import { useState } from 'react'
import { api, ApiError, type Pipers } from '../api'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'

/** "12 Dec 2026": a UK day (the server's are UK ones), short enough for a table. */
function shortDay(isoDate: string): string {
  return new Date(`${isoDate}T00:00:00Z`).toLocaleDateString('en-GB',
    { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })
}

/**
 * "Pipers" on the Admin tab (builder note 57; DESIGN.md, "Settings in three tabs", Admin): one
 * plain sentence of totals, the number signed up beside the heading, and a table of who signed up
 * and how much they use Birl, newest first, six rows then "Show all". Counts and days only: never
 * which tunes, notes, plans or nights, and no way from here into a piper's data. No row of figure
 * boxes (Connor, 11 Dec 2026). Not shown where the server has it off.
 */
export function PipersAdmin() {
  const [all, setAll] = useState(false)
  const loaded = useLoad(async () => {
    try {
      return await api.pipers(all)
    } catch (error) {
      // Off on this server (BIRL_ADMIN_PIPERS): no section at all.
      if (error instanceof ApiError && error.status === 404) return null
      throw error
    }
  }, `pipers-${all}`)

  if (loaded.state === 'ready' && loaded.value === null) return null
  return (
    <section className="admin-pipers" aria-label="Pipers">
      <h2 className="block-label group-heading">
        Pipers{loaded.state === 'ready' && loaded.value !== null && (
          <span className="secondary figures admin-total"> {loaded.value.figures.signedUp}</span>
        )}
      </h2>
      {loaded.state === 'loading' && <PlaceholderRows rows={3} />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {loaded.state === 'ready' && loaded.value !== null && (
        <PipersTable body={loaded.value} onShowAll={() => setAll(true)} />
      )}
    </section>
  )
}

function PipersTable({ body, onShowAll }: { body: Pipers; onShowAll: () => void }) {
  const { figures } = body
  return (
    <>
      <p>
        {figures.newThisWeek} new and {figures.practisedThisWeek} practised in the last 7 days.{' '}
        {figures.assistantMessagesThisMonth} assistant {figures.assistantMessagesThisMonth === 1 ? 'message' : 'messages'} this month.
      </p>
      {body.pipers.length === 0 ? <p className="secondary">No one has signed up yet.</p> : (
        <div className="admin-table-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th scope="col">Piper</th>
                <th scope="col">Signed up</th>
                <th scope="col">With</th>
                <th scope="col">Last practised</th>
                <th scope="col" className="figures">Nights, 4 weeks</th>
                <th scope="col" className="figures">Tunes</th>
                <th scope="col" className="figures">Assistant</th>
              </tr>
            </thead>
            <tbody>
              {body.pipers.map((piper, index) => (
                <tr key={`${piper.signedUp}-${index}`}>
                  <td>
                    <span className="tune-name">{piper.name ?? 'No name given'}</span>
                    <br />
                    <span className="secondary">{piper.emailHidden ? 'Hidden by Apple' : piper.email ?? ''}</span>
                  </td>
                  <td className="figures">{shortDay(piper.signedUp)}</td>
                  <td>{piper.service}</td>
                  <td className="figures">{piper.lastPractised === null ? 'Never' : shortDay(piper.lastPractised)}</td>
                  <td className="figures">{piper.nightsLastFourWeeks}</td>
                  <td className="figures">{piper.tunes}</td>
                  <td className="figures">{piper.assistantMessages} of {body.allowance}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {body.more && <button type="button" className="link-button" onClick={onShowAll}>Show all</button>}
    </>
  )
}
