import { useState } from 'react'
import { notNow, promptDue, useInstall } from '../install'
import { Sheet } from '../Sheet'
import { useUpdate } from '../update'
import { markSeen, unseen } from '../whats-new'

/**
 * The installed-app blocks at the top of the Tonight overview (DESIGN.md, "Installed on a
 * phone"), in the suggestions' pattern. Tonight shows them only before a session starts: none
 * appears on the playing screen or mid-session.
 */
export function InstalledBlocks() {
  const update = useUpdate()
  return (
    <>
      <UpdateReady />
      {/* Never with the new-version block: that one first, this one after the reload (builder note 59). */}
      {!update.ready && <NewInBirl />}
      <InstallPrompt />
    </>
  )
}

/**
 * "New in Birl" (builder note 59; DESIGN.md, "What's new"): after the app loads a version whose
 * newest entry this phone hasn't seen, that entry's sentence, "See what's new" and "OK". Either
 * counts as seen, for good. Only the newest is shown, however many were missed: the list has the
 * rest. A piper's first time on a phone sees nothing.
 */
function NewInBirl() {
  const [entry, setEntry] = useState(() => unseen())
  if (entry === null) return null
  return (
    <section className="choice" aria-label="New in Birl">
      <p className="accent-line">New in Birl</p>
      <p>{entry.text}</p>
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={() => {
          markSeen()
          window.location.assign('/whats-new')
        }}>See what's new</button>
        <button type="button" className="chip" onClick={() => {
          markSeen()
          setEntry(null)
        }}>OK</button>
      </div>
    </section>
  )
}

/**
 * "A new version of Birl is ready": accent, with a sentence of reassurance, "Update now" and
 * "Later". It never applies itself.
 */
function UpdateReady() {
  const update = useUpdate()
  const [later, setLater] = useState(false)
  if (!update.ready || later) return null
  return (
    <section className="choice" aria-label="New version">
      <p className="accent-line">A new version of Birl is ready</p>
      <p className="secondary">Everything you've played is saved: updating only reloads the app.</p>
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={update.apply}>Update now</button>
        <button type="button" className="chip" onClick={() => setLater(true)}>Later</button>
      </div>
    </section>
  )
}

/**
 * "Put Birl on your home screen", once the piper has finished a few sessions on this phone and
 * not before. After "Not now" it isn't shown again (it stays in Settings); once installed, never.
 */
function InstallPrompt() {
  const [due, setDue] = useState(promptDue)
  const install = useInstall()
  if (!due || install.way === null) return null
  return (
    <section className="choice" aria-label="Home screen">
      <AddToHomeScreen onNotNow={() => {
        notNow()
        setDue(false)
      }} />
    </section>
  )
}

/**
 * The prompt's words and buttons, also in Settings. On Android "Add it" opens the phone's own
 * install box; on an iPhone, a sheet with Safari's three steps. Nothing where it can't install
 * (or already is).
 */
export function AddToHomeScreen({ onNotNow, asRow = false }: {
  onNotNow?: () => void
  /** As a row of Settings' Account tab (builder note 60): the words left, "Add it" right. */
  asRow?: boolean
}) {
  const install = useInstall()
  const [steps, setSteps] = useState(false)
  if (install.way === null) return null
  const add = (
    <button type="button" className="chip" onClick={() => {
      if (install.way === 'prompt') void install.add()
      else setSteps(true)
    }}>Add it</button>
  )
  return (
    <>
      {asRow ? (
        <>
          <span className="action-words">
            <span>Put Birl on your home screen</span>
            <span className="secondary action-detail">It opens straight to tonight's session, full screen, and works without a signal.</span>
          </span>
          {add}
        </>
      ) : (
        <>
          <p className="tune-name">Put Birl on your home screen</p>
          <p className="secondary">It opens straight to tonight's session, full screen, and works without a signal.</p>
          <div className="outlined-pair">
            {add}
            {onNotNow && <button type="button" className="chip" onClick={onNotNow}>Not now</button>}
          </div>
        </>
      )}
      {steps && (
        <Sheet title="Add Birl to your home screen" onClose={() => setSteps(false)}>
          <ol className="steps">
            <li>Tap <strong>Share</strong> in Safari's toolbar.</li>
            <li>Scroll down and tap <strong>Add to Home Screen</strong>.</li>
            <li>Tap <strong>Add</strong>.</li>
          </ol>
          <button type="button" className="chip wide-chip" onClick={() => setSteps(false)}>Done</button>
        </Sheet>
      )}
    </>
  )
}
