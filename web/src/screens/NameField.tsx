import { useEffect, useId, useState, type KeyboardEvent } from 'react'
import { api, type TuneNameSuggestion, type TuneTypeInfo } from '../api'
import { capitalised } from '../format'

/**
 * The tune's name, with suggestions from the catalogue of well-known tune names as the piper types
 * (Connor's idea): picking one fills in the name and the type. An ARIA combobox: arrow keys move
 * through the list, Enter picks, Escape closes it.
 */
export function NameField({ value, types, onChange, onPick }: {
  value: string
  types: TuneTypeInfo[]
  onChange: (name: string) => void
  onPick: (suggestion: TuneNameSuggestion) => void
}) {
  const id = useId()
  const [suggestions, setSuggestions] = useState<TuneNameSuggestion[]>([])
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(-1)

  // Ask for suggestions a moment after typing stops, not on every key.
  useEffect(() => {
    const text = value.trim()
    if (text.length < 2 || !open) {
      return
    }
    let current = true
    const timer = setTimeout(() => {
      api.tuneNames(text)
        .then((found) => current && setSuggestions(found))
        .catch(() => current && setSuggestions([]))
    }, 150)
    return () => {
      current = false
      clearTimeout(timer)
    }
  }, [value, open])

  const shown = open && value.trim().length >= 2 ? suggestions : []

  function pick(suggestion: TuneNameSuggestion) {
    onPick(suggestion)
    setOpen(false)
    setActive(-1)
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown' && shown.length > 0) {
      event.preventDefault()
      setActive((i) => Math.min(i + 1, shown.length - 1))
    } else if (event.key === 'ArrowUp' && shown.length > 0) {
      event.preventDefault()
      setActive((i) => Math.max(i - 1, 0))
    } else if (event.key === 'Enter' && active >= 0 && shown[active]) {
      event.preventDefault()
      pick(shown[active])
    } else if (event.key === 'Escape') {
      setOpen(false)
    }
  }

  const typeName = (type: string) => capitalised(types.find((t) => t.type === type)?.name ?? type)
  return (
    <div className="name-field">
      <label htmlFor={`${id}-input`} className="field-label">Name</label>
      <input id={`${id}-input`} className="text-input tune-name" type="text" autoComplete="off" value={value}
        role="combobox" aria-expanded={shown.length > 0} aria-controls={`${id}-list`} aria-autocomplete="list"
        aria-activedescendant={active >= 0 ? `${id}-option-${active}` : undefined}
        onChange={(event) => {
          onChange(event.target.value)
          setOpen(true)
          setActive(-1)
        }}
        onKeyDown={onKeyDown}
        onBlur={() => setOpen(false)} />
      {shown.length > 0 && (
        <ul id={`${id}-list`} role="listbox" aria-label="Tune names" className="suggestions">
          {shown.map((suggestion, i) => (
            <li key={`${suggestion.name}-${suggestion.type}`} id={`${id}-option-${i}`} role="option"
              aria-selected={i === active} className="suggestion"
              // Mouse down, not click: it comes before the input's blur closes the list.
              onMouseDown={(event) => {
                event.preventDefault()
                pick(suggestion)
              }}>
              <span className="tune-name">{suggestion.name}</span>
              <span className="secondary">{typeName(suggestion.type)}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
