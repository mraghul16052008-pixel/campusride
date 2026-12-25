import * as Dialog from '@radix-ui/react-dialog'
import { Menu, X } from 'lucide-react'
import { useState } from 'react'
import { Brand } from '../shared/ui/Brand'
import { Navigation } from './Sidebar'
export function MobileNavigation() {
 const [open, setOpen] = useState(false)
 return <Dialog.Root open={open} onOpenChange={setOpen}><Dialog.Trigger asChild><button aria-label="Open navigation" className="grid h-11 w-11 place-items-center rounded-xl border border-control text-ink hover:bg-surface md:hidden"><Menu size={20}/></button></Dialog.Trigger><Dialog.Portal><Dialog.Overlay className="fixed inset-0 z-40 bg-backdrop md:hidden"/><Dialog.Content className="fixed inset-y-0 left-0 z-50 flex w-[min(20rem,88vw)] flex-col bg-dialog text-ink shadow-xl md:hidden"><Dialog.Title className="sr-only">Student navigation</Dialog.Title><Dialog.Description className="sr-only">Choose a page or close the navigation menu.</Dialog.Description><div className="flex h-20 shrink-0 items-center justify-between border-b border-line px-5"><Brand onNavigate={() => setOpen(false)}/><Dialog.Close aria-label="Close navigation" className="grid h-10 w-10 place-items-center rounded-xl text-muted hover:bg-surface"><X size={20}/></Dialog.Close></div><div className="min-h-0 flex-1 overflow-y-auto p-4"><Navigation onNavigate={() => setOpen(false)}/></div></Dialog.Content></Dialog.Portal></Dialog.Root>
}
