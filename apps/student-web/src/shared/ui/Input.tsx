import { useId } from 'react'
import type { InputHTMLAttributes } from 'react'
type Props = InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: string; error?: string }
export function Input({ label, hint, error, id, 'aria-describedby': describedBy, 'aria-invalid': invalid, className = '', ...props }: Props) {
 const generatedId = useId(); const inputId = id ?? generatedId; const description = error || hint; const describedIds = [describedBy, description ? `${inputId}-description` : undefined].filter(Boolean).join(' ') || undefined
 return <div className="grid gap-2"><label htmlFor={inputId} className="text-sm font-semibold text-ink">{label}</label><input id={inputId} aria-invalid={error ? true : invalid} aria-describedby={describedIds} className={`text-field ${error ? "border-error" : ""} ${className}`} {...props}/>{description && <p id={`${inputId}-description`} className={`text-sm ${error ? 'text-error' : 'text-muted'}`}>{description}</p>}</div>
}
