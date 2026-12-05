import { render, screen, within } from '@testing-library/react'
import { vi } from 'vitest'
import type { Progress, Tune } from '../api'
import { Repertoire } from './Repertoire'

// Made-up reels, one a focus tune.
const tunes: Tune[] = [
  { id: 1, name: 'Reel A', type: 'REEL', lengthSeconds: 50, parts: 4, notes: '', inRotation: true, focus: true },
  { id: 2, name: 'Reel B', type: 'REEL', lengthSeconds: 55, parts: 4, notes: '', inRotation: true, focus: false },
]
const progress: Progress = {
  streaks: { current: 0, longest: 0 }, nextPlan: null,
  tunes: tunes.map((tune) => ({ id: tune.id, name: tune.name, type: tune.type, inRotation: true, plays: 0,
    lastPlayed: null, behind: false })),
  fixedSets: [],
}

function serve(advanced: boolean) {
  vi.stubGlobal('fetch', vi.fn(async (path: string) => {
    if (path.startsWith('/api/progress')) return Response.json(progress)
    if (path === '/api/tune-types') return Response.json([{ type: 'REEL', name: 'reel', defaultLengthSeconds: 50 }])
    if (path === '/api/tunes') return Response.json(tunes)
    if (path === '/api/settings') return Response.json({ usualMinutes: 30, advanced })
    return Response.json([])
  }))
}

test('with Advanced on, a focus tune is tagged in the repertoire', async () => {
  serve(true)
  render(<Repertoire date="2026-12-05" />)

  const reelA = await screen.findByRole('button', { name: /Reel A/ })
  expect(within(reelA).getByText('Focus')).toHaveClass('tag-focus')
  expect(within(screen.getByRole('button', { name: /Reel B/ })).queryByText('Focus')).not.toBeInTheDocument()
})

test('with Advanced off, no tune is tagged', async () => {
  serve(false)
  render(<Repertoire date="2026-12-05" />)

  await screen.findByRole('button', { name: /Reel A/ })
  expect(screen.queryByText('Focus')).not.toBeInTheDocument()
})
