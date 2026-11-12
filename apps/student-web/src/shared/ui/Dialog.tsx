import * as DialogPrimitive from '@radix-ui/react-dialog'
import { X } from 'lucide-react'
import type { ReactNode } from 'react'
type Props = { trigger: ReactNode; title: string; description: string; children: ReactNode }
export function Dialog({ trigger, title, description, children }: Props) {
 return <DialogPrimitive.Root><DialogPrimitive.Trigger asChild>{trigger}</DialogPrimitive.Trigger><DialogPrimitive.Portal><DialogPrimitive.Overlay className="fixed inset-0 z-40 bg-slate-950/40"/><DialogPrimitive.Content className="fixed left-1/2 top-1/2 z-50 w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 rounded-card border border-line bg-white p-6 shadow-xl"><div className="flex items-start justify-between gap-4"><DialogPrimitive.Title className="text-xl font-semibold tracking-tight">{title}</DialogPrimitive.Title><DialogPrimitive.Close aria-label="Close dialog" className="rounded-lg p-1 text-muted hover:bg-surface"><X size={20}/></DialogPrimitive.Close></div><DialogPrimitive.Description className="mt-2 text-sm leading-6 text-muted">{description}</DialogPrimitive.Description><div className="mt-6">{children}</div></DialogPrimitive.Content></DialogPrimitive.Portal></DialogPrimitive.Root>
}
