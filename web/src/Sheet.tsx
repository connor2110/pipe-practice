import { useEffect, useId, useRef, type ReactNode } from 'react'

/**
 * A sheet (DESIGN.md, "Sheets"): a confirmation or a quick correction that slides up from the
 * bottom over the dimmed screen, with a strong top border, rounded top corners and no shadow.
 * A modal dialog: focus moves into it, Escape or a tap on the dimmed screen closes it.
 */
export function Sheet({ title, onClose, children }: {
  title: string
  onClose: () => void
  children: ReactNode
}) {
  const id = useId()
  const sheet = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    sheet.current?.querySelector<HTMLElement>('button')?.focus()
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('keydown', onKey)
      opener?.focus()
    }
  }, [onClose])

  return (
    <div className="sheet-scrim" onClick={onClose}>
      <div ref={sheet} className="sheet" role="dialog" aria-modal="true" aria-labelledby={`${id}-title`}
        onClick={(event) => event.stopPropagation()}>
        <h2 id={`${id}-title`} className="sheet-title">{title}</h2>
        {children}
      </div>
    </div>
  )
}
