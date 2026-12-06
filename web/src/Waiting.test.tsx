import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { vi } from 'vitest'
import { ApiError, CANT_REACH, friendlyError, SentenceError } from './api'
import { useLoad } from './useLoad'
import { Failed, Loader } from './Waiting'

afterEach(() => {
  vi.useRealTimers()
})

test('the loader shows only after 400ms, and says "Still working…" after 5 seconds', () => {
  vi.useFakeTimers()
  const { container } = render(<Loader />)

  expect(screen.getByRole('status', { name: 'Loading' })).toBeInTheDocument()
  expect(container.querySelector('svg')).toBeNull()
  act(() => {
    vi.advanceTimersByTime(400)
  })
  expect(container.querySelector('svg')).not.toBeNull()
  expect(screen.queryByText('Still working…')).not.toBeInTheDocument()
  act(() => {
    vi.advanceTimersByTime(4600)
  })
  expect(screen.getByText('Still working…')).toBeInTheDocument()
})

test('never a raw error: a server error or no connection is "couldn\'t reach Birl"; a refusal keeps its sentence', () => {
  expect(friendlyError(new ApiError(502, "The app's server answered 502"))).toBe(CANT_REACH)
  expect(friendlyError(new TypeError('Failed to fetch'))).toBe(CANT_REACH)
  expect(friendlyError(new ApiError(400, 'A plan needs a name'))).toBe('A plan needs a name')
  expect(friendlyError(new SentenceError('Open Birl with a signal.'))).toBe('Open Birl with a signal.')
})

test('"Try again" loads again', async () => {
  let calls = 0
  function Thing() {
    const loaded = useLoad(async () => {
      calls++
      if (calls === 1) throw new ApiError(503, 'busy')
      return 'here'
    }, 'thing')
    if (loaded.state === 'failed') return <Failed message={loaded.message} retry={loaded.retry} />
    return <p>{loaded.state === 'ready' ? loaded.value : 'loading'}</p>
  }
  render(<Thing />)

  expect(await screen.findByRole('alert')).toHaveTextContent(CANT_REACH)
  await userEvent.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('here')).toBeInTheDocument()
  expect(calls).toBe(2)
})
