import type { HTMLAttributes } from 'react'
type Props = HTMLAttributes<HTMLSpanElement> & { variant?: 'neutral' | 'success' | 'warning' | 'error' }
export function Badge({ variant = 'neutral', className = '', ...props }: Props) {
 const styles = { neutral: 'bg-slate-100 text-slate-700', success: 'bg-green-50 text-green-800', warning: 'bg-amber-50 text-amber-900', error: 'bg-red-50 text-red-800' }
 return <span className={`inline-flex items-center rounded-full px-2.5 py-1 text-xs font-semibold ${styles[variant]} ${className}`} {...props}/>
}
