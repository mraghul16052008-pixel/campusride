import { useId } from 'react'
import type { InputHTMLAttributes } from 'react'
type Props = InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: string; error?: string }
export function Input({ label, hint, error, id, ...props }: Props) {
 const generatedId = useId(); const inputId = id ?? generatedId; const description = error || hint
 return <div className="grid gap-2"><label htmlFor={inputId} className="text-sm font-semibold text-ink">{label}</label><input id={inputId} aria-invalid={error ? true : undefined} aria-describedby={description ? `${inputId}-description` : undefined} className="min-h-11 w-full rounded-button border border-line bg-white px-4 text-sm text-ink placeholder:text-muted disabled:bg-surface" {...props}/>{description && <p id={`${inputId}-description`} className={`text-sm ${error ? 'text-red-700' : 'text-muted'}`}>{description}</p>}</div>
}
