import type { ReactNode } from 'react'
import notice from '../privacy-notice.md?raw'

/** A piece of the notice: a heading, a paragraph, or a list whose items may hold a list. */
type Block =
  | { kind: 'h1' | 'h2' | 'p'; text: string }
  | { kind: 'list'; items: { text: string; items: string[] }[] }

/**
 * The notice's own few forms of Markdown (headings, wrapped paragraphs, two levels of "- " lists,
 * **bold**), read without a library: it's Birl's own text, and a test keeps it to these.
 */
export function parseNotice(text: string): Block[] {
  const blocks: Block[] = []
  let paragraph: string[] = []
  let list: { text: string; items: string[] }[] | null = null
  // Where a wrapped line continues: the last top item, or its last sub-item.
  let last: 'top' | 'sub' | null = null
  const endParagraph = () => {
    if (paragraph.length > 0) blocks.push({ kind: 'p', text: paragraph.join(' ') })
    paragraph = []
  }
  const endList = () => {
    if (list !== null) blocks.push({ kind: 'list', items: list })
    list = null
    last = null
  }
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trimEnd()
    if (line.trim() === '') {
      endParagraph()
      endList()
    } else if (line.startsWith('### ') || line.startsWith('## ')) {
      endParagraph()
      endList()
      blocks.push({ kind: line.startsWith('### ') ? 'h2' : 'h1', text: line.replace(/^#+ /, '') })
    } else if (line.startsWith('- ')) {
      endParagraph()
      list ??= []
      list.push({ text: line.slice(2), items: [] })
      last = 'top'
    } else if (line.startsWith('  - ') && list !== null && list.length > 0) {
      list[list.length - 1]?.items.push(line.slice(4))
      last = 'sub'
    } else if (line.startsWith('  ') && list !== null && list.length > 0) {
      const item = list[list.length - 1]
      if (item && last === 'sub' && item.items.length > 0) {
        item.items[item.items.length - 1] += ` ${line.trim()}`
      } else if (item) {
        item.text += ` ${line.trim()}`
      }
    } else {
      endList()
      paragraph.push(line.trim())
    }
  }
  endParagraph()
  endList()
  return blocks
}

/** **bold** as <strong>; everything else as it is. */
function inline(text: string): ReactNode[] {
  return text.split('**').map((part, index) => (index % 2 === 1 ? <strong key={index}>{part}</strong> : part))
}

/**
 * The privacy notice (docs/PRIVACY.md), at /privacy: linked from sign-in and Settings, and
 * readable without signing in.
 */
export function Privacy() {
  const blocks = parseNotice(notice)
  return (
    <main className="screen privacy">
      <a className="link-button" href="/">Back to Birl</a>
      {blocks.map((block, index) => {
        switch (block.kind) {
          case 'h1':
            return <h1 key={index} className="title">{inline(block.text)}</h1>
          case 'h2':
            return <h2 key={index} className="privacy-heading">{inline(block.text)}</h2>
          case 'p':
            return <p key={index}>{inline(block.text)}</p>
          case 'list':
            return (
              <ul key={index} className="privacy-list">
                {block.items.map((item, i) => (
                  <li key={i}>
                    {inline(item.text)}
                    {item.items.length > 0 && <ul>{item.items.map((sub, j) => <li key={j}>{inline(sub)}</li>)}</ul>}
                  </li>
                ))}
              </ul>
            )
        }
      })}
    </main>
  )
}
