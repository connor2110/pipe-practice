import { render, screen } from '@testing-library/react'
import notice from '../privacy-notice.md?raw'
// The repo's notice: there in a checkout (CI, here), though not in the web image, built from web/.
import docsNotice from '../../../docs/PRIVACY.md?raw'
import { parseNotice, Privacy } from './Privacy'

test("the app's copy of the notice is docs/PRIVACY.md's, word for word", () => {
  // The web image is built from web/ alone, so the app keeps its own copy; this keeps them one.
  const docs = docsNotice.replace(/\r\n/g, '\n')
  const start = docs.indexOf('## Privacy notice')
  const section = `${docs.slice(start, docs.indexOf('\n---\n', start)).trim()}\n`
  expect(notice.replace(/\r\n/g, '\n')).toBe(section)
})

test('the notice has no blanks left, and reads without Markdown showing', () => {
  expect(notice).not.toMatch(/\[[^\]]*\]/)
  const blocks = parseNotice(notice)
  const text = JSON.stringify(blocks)
  // Every line became a heading, a paragraph or a list item: none starts with Markdown's marks.
  for (const block of blocks) {
    if (block.kind === 'list') {
      for (const item of block.items) {
        expect(item.text).not.toMatch(/^\s*(-|#)/)
        item.items.forEach((sub) => expect(sub).not.toMatch(/^\s*(-|#)/))
      }
    } else {
      expect(block.text).not.toMatch(/^\s*(-|#)/)
    }
  }
  // A nested list stays nested: Anthropic's exceptions sit under how long it keeps things.
  const keeps = blocks.flatMap((block) => (block.kind === 'list' ? block.items : []))
    .find((item) => item.text.startsWith('**How long Anthropic keeps it:**'))
  expect(keeps?.items).toHaveLength(2)
  expect(text).toContain('where the law requires it.')
})

test('the page shows the notice, its headings and who runs Birl, with a way back', () => {
  render(<Privacy />)
  expect(screen.getByRole('heading', { level: 1, name: 'Privacy notice' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { level: 2, name: 'Who runs Birl' })).toBeInTheDocument()
  expect(screen.getByText(/Birl is run by Connor Jardine/)).toBeInTheDocument()
  expect(screen.getByText('Last updated: 11 December 2026')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Back to Birl' })).toHaveAttribute('href', '/')
})
