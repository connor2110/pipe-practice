import { useEffect, useState } from 'react'

/**
 * Putting Birl on the home screen (DESIGN.md, "Installed on a phone"). Android's browsers offer
 * their own install box through `beforeinstallprompt`, which can fire before the app is drawn, so
 * it's caught as soon as this module loads. Safari on an iPhone gives a site no way to install
 * itself: there the piper is shown the three steps instead.
 */

interface InstallPromptEvent extends Event {
  prompt: () => Promise<void>
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>
}

let waitingPrompt: InstallPromptEvent | null = null
const listeners = new Set<() => void>()
const changed = () => listeners.forEach((listener) => listener())

if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (event) => {
    // Held for "Add it", rather than the browser's own banner.
    event.preventDefault()
    waitingPrompt = event as InstallPromptEvent
    changed()
  })
  window.addEventListener('appinstalled', () => {
    waitingPrompt = null
    changed()
  })
}

/** Whether Birl is running as the installed app rather than in a browser tab. */
export function isInstalled(): boolean {
  const standalone = (navigator as Navigator & { standalone?: boolean }).standalone === true
  return standalone || (typeof window.matchMedia === 'function' && window.matchMedia('(display-mode: standalone)').matches)
}

/** Whether this is an iPhone or iPad (an iPad says it's a Mac, but has a touch screen). */
function isApple(): boolean {
  const agent = navigator.userAgent
  return /iPhone|iPad|iPod/.test(agent) || (/Macintosh/.test(agent) && navigator.maxTouchPoints > 1)
}

/** How Birl can go on this phone's home screen: its own install box, Safari's steps, or not at all. */
export type InstallWay = 'prompt' | 'steps' | null

export function useInstall(): { way: InstallWay; add: () => Promise<void> } {
  const [, redraw] = useState(0)
  useEffect(() => {
    const listener = () => redraw((n) => n + 1)
    listeners.add(listener)
    return () => {
      listeners.delete(listener)
    }
  }, [])
  const way: InstallWay = isInstalled() ? null : waitingPrompt !== null ? 'prompt' : isApple() ? 'steps' : null
  return {
    way,
    add: async () => {
      const prompt = waitingPrompt
      if (prompt === null) return
      await prompt.prompt()
      // The browser offers its box once per event; another comes if the piper said no.
      waitingPrompt = null
      changed()
    },
  }
}

const NIGHTS_KEY = 'birl.finished'
const NOT_NOW_KEY = 'birl.install.notNow'
/** How many sessions the piper finishes before the prompt shows: not on a first visit. */
export const NIGHTS_BEFORE_PROMPT = 3

function read(key: string): string | null {
  try {
    return localStorage.getItem(key)
  } catch {
    return null
  }
}

function write(key: string, value: string): void {
  try {
    localStorage.setItem(key, value)
  } catch {
    // Without storage the prompt just waits.
  }
}

/** Notes a night finished on this phone (the end of the session), once per date. */
export function noteFinished(date: string): void {
  const nights = finishedNights()
  if (!nights.includes(date)) write(NIGHTS_KEY, JSON.stringify([...nights, date].slice(-NIGHTS_BEFORE_PROMPT)))
}

function finishedNights(): string[] {
  try {
    const nights: unknown = JSON.parse(read(NIGHTS_KEY) ?? '[]')
    return Array.isArray(nights) ? nights.filter((night): night is string => typeof night === 'string') : []
  } catch {
    return []
  }
}

/** Whether the prompt is due: a few sessions finished, and not turned down. */
export function promptDue(): boolean {
  return read(NOT_NOW_KEY) === null && finishedNights().length >= NIGHTS_BEFORE_PROMPT
}

/** "Not now": the prompt isn't shown again (it stays in Settings). */
export function notNow(): void {
  write(NOT_NOW_KEY, new Date().toISOString())
}
