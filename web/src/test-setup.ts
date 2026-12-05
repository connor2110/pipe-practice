import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
  // Tonight keeps a session under way in localStorage; no test should inherit another's.
  localStorage.clear()
  sessionStorage.clear()
})
