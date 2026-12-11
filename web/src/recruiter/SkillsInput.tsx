import { useId, useState, type KeyboardEvent } from 'react'
import { addSkills } from './jobValidation'

/**
 * Yetkinlik listesi girişi: yazılan değer Enter, virgül veya alandan çıkınca eklenir; her yetkinlik ayrı bir
 * etikettir ve tek tek kaldırılabilir. Etiketler "aranan yetkinlik" olduğu için nötr renktedir (sarı yalnızca
 * adayda eşleşen yetkinlik içindir).
 */
export function SkillsInput({
  value,
  onChange,
  error,
}: {
  value: string[]
  onChange: (skills: string[]) => void
  error?: string
}) {
  const id = useId()
  const [draft, setDraft] = useState('')
  const [localError, setLocalError] = useState<string>()
  const shownError = localError ?? error

  const commit = () => {
    if (!draft.trim()) return
    const result = addSkills(value, draft)
    onChange(result.skills)
    setLocalError(result.error)
    if (!result.error) setDraft('')
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Enter' || event.key === ',') {
      event.preventDefault()
      commit()
    } else if (event.key === 'Backspace' && !draft && value.length > 0) {
      onChange(value.slice(0, -1))
    }
  }

  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">
        Aranan yetkinlikler
      </label>
      <div
        className={`flex flex-wrap gap-2 rounded-xl border bg-sheet p-2 focus-within:border-brand focus-within:ring-4 focus-within:ring-brand/15 ${
          shownError ? 'border-danger' : 'border-rule'
        }`}
      >
        <ul aria-label="Eklenen yetkinlikler" className="contents">
          {value.map((skill) => (
            <li key={skill} className="flex items-center gap-1 rounded bg-paper py-1 pl-2.5 pr-1 text-sm">
              {skill}
              <button
                type="button"
                onClick={() => onChange(value.filter((item) => item !== skill))}
                className="rounded px-1.5 text-ink-soft hover:bg-rule hover:text-ink"
                aria-label={`${skill} yetkinliğini kaldır`}
              >
                ×
              </button>
            </li>
          ))}
        </ul>
        <input
          id={id}
          value={draft}
          onChange={(event) => {
            setDraft(event.target.value)
            setLocalError(undefined)
          }}
          onKeyDown={handleKeyDown}
          onBlur={commit}
          placeholder={value.length === 0 ? 'Örn. Java, Spring Boot, PostgreSQL' : 'Yetkinlik ekle'}
          aria-invalid={shownError ? true : undefined}
          aria-describedby={`${id}-hint${shownError ? ` ${id}-error` : ''}`}
          className="min-w-40 flex-1 bg-transparent px-1 py-1 focus:outline-none focus-visible:outline-none"
        />
      </div>
      {shownError && (
        <p id={`${id}-error`} className="mt-1.5 text-sm text-danger">
          {shownError}
        </p>
      )}
      <p id={`${id}-hint`} className="mt-1.5 text-sm text-ink-soft">
        Enter veya virgülle ekle. Adayların CV’leri bu listeye göre puanlanır.
      </p>
    </div>
  )
}
