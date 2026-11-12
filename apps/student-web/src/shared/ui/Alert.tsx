import type { ReactNode } from 'react'
type Props = { title: string; children?: ReactNode; variant?: 'info' | 'success' | 'warning' | 'error' }
export function Alert({ title, children, variant = 'info' }: Props) {
 const styles = { info: 'border-blue-200 bg-blue-50 text-blue-950', success: 'border-green-200 bg-green-50 text-green-950', warning: 'border-amber-200 bg-amber-50 text-amber-950', error: 'border-red-200 bg-red-50 text-red-950' }
 return <div className={`rounded-card border p-4 text-sm ${styles[variant]}`}><p className="font-semibold">{title}</p>{children && <div className="mt-1 leading-6">{children}</div>}</div>
}
