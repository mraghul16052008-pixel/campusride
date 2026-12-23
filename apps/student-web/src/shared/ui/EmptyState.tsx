import { CircleDashed } from 'lucide-react'
import type { ReactNode } from 'react'
export function EmptyState({ title, description, action }: { title: string; description: string; action?: ReactNode }) {
 return <div className="flex flex-col items-center px-6 py-12 text-center sm:py-16"><span className="mb-5 grid h-12 w-12 place-items-center rounded-2xl bg-surface text-muted" aria-hidden="true"><CircleDashed size={22}/></span><h2 className="text-lg font-semibold tracking-tight">{title}</h2><p className="mt-2 max-w-md text-sm leading-6 text-muted">{description}</p>{action && <div className="mt-6">{action}</div>}</div>
}
