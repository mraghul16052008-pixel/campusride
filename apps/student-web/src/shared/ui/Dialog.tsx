import * as DialogPrimitive from '@radix-ui/react-dialog'
import { X } from 'lucide-react'
import type { ReactNode } from 'react'

type Props = { trigger: ReactNode; title: string; description: string; children: ReactNode; compact?: boolean }

export function Dialog({ trigger, title, description, children, compact = false }: Props) {
  return (
    <DialogPrimitive.Root>
      <DialogPrimitive.Trigger asChild>{trigger}</DialogPrimitive.Trigger>
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="fixed inset-0 z-40 bg-backdrop" />
        <DialogPrimitive.Content className={`fixed left-1/2 top-1/2 z-50 max-h-[calc(100dvh-2rem)] w-[calc(100%-2rem)] -translate-x-1/2 -translate-y-1/2 overflow-y-auto rounded-card border border-line bg-dialog text-ink shadow-xl ${compact ? "max-w-xs p-4" : "max-w-md p-5 sm:p-6"}`}>
          <div className="flex items-center justify-between gap-4">
            <DialogPrimitive.Title className="text-xl font-semibold tracking-tight">{title}</DialogPrimitive.Title>
            <DialogPrimitive.Close aria-label="Close dialog" className="grid size-11 shrink-0 place-items-center rounded-button text-secondary hover:bg-surface">
              <X size={20} aria-hidden="true" />
            </DialogPrimitive.Close>
          </div>
          <DialogPrimitive.Description className="text-sm leading-6 text-muted">{description}</DialogPrimitive.Description>
          <div className={compact ? "mt-3" : "mt-5"}>{children}</div>
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  )
}
