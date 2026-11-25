import type { ReactNode } from 'react'
type Props = { title: string; children?: ReactNode; variant?: 'info' | 'success' | 'warning' | 'error' }
export function Alert({ title, children, variant = 'info' }: Props) {
 const styles = { info: 'border-info-line bg-info-surface text-info', success: 'border-success-line bg-success-surface text-success', warning: 'border-warning-line bg-warning-surface text-warning', error: 'border-error-line bg-error-surface text-error' }
 return <div className={`rounded-card border p-4 text-sm ${styles[variant]}`}><p className="font-semibold">{title}</p>{children && <div className="mt-1 leading-6">{children}</div>}</div>
}
