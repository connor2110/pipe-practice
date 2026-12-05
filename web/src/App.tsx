import { useState } from 'react'
import { ChartBar, List, Moon, Music } from 'lucide-react'
import { today } from './format'
import { Plans } from './screens/Plans'
import { Progress } from './screens/Progress'
import { Repertoire } from './screens/Repertoire'
import { Tonight } from './screens/Tonight'

const TABS = [
  { name: 'Tonight', Icon: Moon },
  { name: 'Repertoire', Icon: Music },
  { name: 'Plans', Icon: List },
  { name: 'Progress', Icon: ChartBar },
] as const

type TabName = (typeof TABS)[number]['name']

/** The four tabs along the bottom, each a line icon above its word. */
export function App({ date: given }: { date?: string }) {
  // The night is fixed when the app opens, so a session played past midnight stays on the night it
  // began; the next night starts with the next visit.
  const [date] = useState(() => given ?? today())
  const [tab, setTab] = useState<TabName>('Tonight')
  // While playing, and at the end of a session, the tabs stay out of the way.
  const [focused, setFocused] = useState(false)
  return (
    <>
      {/* Tonight stays mounted while another tab is open, so a session under way isn't lost. */}
      <div hidden={tab !== 'Tonight'}><Tonight date={date} onFocus={setFocused} /></div>
      {tab === 'Repertoire' && <Repertoire date={date} />}
      {tab === 'Plans' && <Plans date={date} />}
      {tab === 'Progress' && <Progress date={date} />}
      <nav className="tabs" aria-label="Screens" hidden={focused}>
        {TABS.map(({ name, Icon }) => (
          <button key={name} type="button" className="tab" aria-current={tab === name ? 'page' : undefined}
            onClick={() => setTab(name)}>
            <Icon size={24} strokeWidth={1.75} aria-hidden="true" />
            {name}
          </button>
        ))}
      </nav>
    </>
  )
}
