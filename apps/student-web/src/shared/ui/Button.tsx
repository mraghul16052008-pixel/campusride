import type { ButtonHTMLAttributes } from 'react'

type Props = ButtonHTMLAttributes<HTMLButtonElement> & { variant?: 'primary' | 'secondary' | 'text' }
export function Button({ variant = 'primary', type = 'button', className = '', ...props }: Props) {
  const variants = { primary: 'bg-ink text-white hover:bg-slate-700', secondary: 'border border-line bg-white text-ink hover:bg-surface', text: 'text-ink hover:bg-surface' }
  return <button type={type} className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-button px-4 text-sm font-semibold transition-colors motion-reduce:transition-none disabled:cursor-not-allowed disabled:opacity-50 ${variants[variant]} ${className}`} {...props} />
}
