import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { noteFinished } from '../install'
import { AddToHomeScreen, InstalledBlocks } from './Installed'

/** The browser offering its own install box, as Chrome on Android does. */
function offerInstall() {
  const event = Object.assign(new Event('beforeinstallprompt', { cancelable: true }), {
    prompt: vi.fn(async () => {}),
    userChoice: Promise.resolve({ outcome: 'accepted' }),
  })
  act(() => {
    window.dispatchEvent(event)
  })
  return event
}

function finishNights(count: number) {
  for (let night = 1; night <= count; night++) noteFinished(`2026-12-0${night}`)
}

afterEach(() => {
  // Whatever a test offered, the next starts with nothing waiting.
  act(() => {
    window.dispatchEvent(new Event('appinstalled'))
  })
  vi.restoreAllMocks()
})

test('the install prompt waits until a few sessions are finished', () => {
  offerInstall()
  finishNights(2)
  render(<InstalledBlocks />)
  expect(screen.queryByText('Put Birl on your home screen')).not.toBeInTheDocument()
})

test('"Add it" opens the browser\'s own install box', async () => {
  const offer = offerInstall()
  finishNights(3)
  render(<InstalledBlocks />)

  expect(offer.defaultPrevented).toBe(true)
  await userEvent.click(screen.getByRole('button', { name: 'Add it' }))
  expect(offer.prompt).toHaveBeenCalledOnce()
})

test('after "Not now" the prompt is not shown again, but stays in Settings', async () => {
  offerInstall()
  finishNights(3)
  const first = render(<InstalledBlocks />)
  await userEvent.click(screen.getByRole('button', { name: 'Not now' }))
  expect(screen.queryByText('Put Birl on your home screen')).not.toBeInTheDocument()
  first.unmount()

  render(<InstalledBlocks />)
  expect(screen.queryByText('Put Birl on your home screen')).not.toBeInTheDocument()
  render(<AddToHomeScreen />)
  expect(screen.getByText('Put Birl on your home screen')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Not now' })).not.toBeInTheDocument()
})

test("on an iPhone, \"Add it\" shows Safari's three steps", async () => {
  vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Safari/604.1')
  finishNights(3)
  render(<InstalledBlocks />)

  await userEvent.click(screen.getByRole('button', { name: 'Add it' }))
  const steps = screen.getByRole('dialog', { name: 'Add Birl to your home screen' })
  expect(steps).toHaveTextContent('Share')
  expect(steps).toHaveTextContent('Add to Home Screen')
  expect(screen.getAllByRole('listitem')).toHaveLength(3)
})

test('nothing about the home screen once Birl is installed, or where it cannot be', () => {
  finishNights(3)
  const where = render(<InstalledBlocks />)
  expect(screen.queryByText('Put Birl on your home screen')).not.toBeInTheDocument()
  where.unmount()

  vi.stubGlobal('matchMedia', (query: string) => ({ matches: query === '(display-mode: standalone)' }))
  offerInstall()
  render(<AddToHomeScreen />)
  expect(screen.queryByText('Put Birl on your home screen')).not.toBeInTheDocument()
})

/** A service worker setup with a new version waiting behind the one in charge. */
function newVersionWaiting() {
  const waiting = { postMessage: vi.fn() }
  const workers = new EventTarget() as EventTarget & Record<string, unknown>
  Object.assign(workers, {
    controller: {},
    getRegistration: async () => Object.assign(new EventTarget(), { waiting, installing: null, update: async () => {} }),
  })
  vi.spyOn(navigator, 'serviceWorker', 'get').mockReturnValue(workers as unknown as ServiceWorkerContainer)
  return { waiting, workers }
}

test('a new version: "Update now" puts it in charge, and the app reloads once it is', async () => {
  // jsdom has no service workers: give it the property to stand in for.
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, get: () => undefined })
  const { waiting, workers } = newVersionWaiting()
  const reload = vi.fn()
  vi.spyOn(window, 'location', 'get').mockReturnValue({ ...window.location, reload })
  render(<InstalledBlocks />)

  expect(await screen.findByText('A new version of Birl is ready')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'Update now' }))
  expect(waiting.postMessage).toHaveBeenCalledWith({ type: 'SKIP_WAITING' })
  expect(reload).not.toHaveBeenCalled()
  workers.dispatchEvent(new Event('controllerchange'))
  expect(reload).toHaveBeenCalledOnce()
})

// Builder note 59: "New in Birl" never shows with the new-version block: that one first, this one after the reload.
test('"New in Birl" waits while a new version is ready', async () => {
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, get: () => undefined })
  newVersionWaiting()
  localStorage.setItem('birl.whatsNew.seen', 'something older')
  render(<InstalledBlocks />)

  expect(await screen.findByText('A new version of Birl is ready')).toBeInTheDocument()
  expect(screen.queryByRole('region', { name: 'New in Birl' })).not.toBeInTheDocument()
})

test('"Later" puts the new version off; it never applies itself', async () => {
  Object.defineProperty(navigator, 'serviceWorker', { configurable: true, get: () => undefined })
  const { waiting } = newVersionWaiting()
  render(<InstalledBlocks />)

  await userEvent.click(await screen.findByRole('button', { name: 'Later' }))
  await waitFor(() => expect(screen.queryByText('A new version of Birl is ready')).not.toBeInTheDocument())
  expect(waiting.postMessage).not.toHaveBeenCalled()
})
