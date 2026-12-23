import type { HTMLAttributes } from 'react'
type Props = HTMLAttributes<HTMLSpanElement> & { variant?: 'neutral' | 'success' | 'warning' | 'error' }
export function Badge({ variant = 'neutral', className = '', ...props }: Props) {
 const styles = { neutral: 'bg-surface text-secondary', success: 'bg-success-surface text-success', warning: 'bg-warning-surface text-warning', error: 'bg-error-surface text-error' }
 return <span className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-semibold ${styles[variant]} ${className}`} {...props}/>
}
