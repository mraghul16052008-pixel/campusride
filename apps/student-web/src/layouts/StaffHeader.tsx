import * as Dialog from '@radix-ui/react-dialog'
import { Menu, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import { useAuth } from '../features/auth/authContext'
import { Button } from '../shared/ui/Button'
import { StaffBrand, StaffNavigation } from './StaffNavigation'

export function StaffHeader() {
 const { staff, logout } = useAuth()
 const navigate = useNavigate(), location = useLocation()
 const [open, setOpen] = useState(false), [error, setError] = useState(false)
 useEffect(() => {
  const media = window.matchMedia?.('(min-width: 1024px)')
  if (!media) return
  const close = () => { if (media.matches) setOpen(false) }
  close(); media.addEventListener('change', close)
  return () => media.removeEventListener('change', close)
 }, [])
 async function signout() { try { await logout(); await navigate('/staff/login', { replace: true }) } catch { setError(true) } }
 const section = location.pathname.startsWith('/staff/fleet') ? 'Fleet' : location.pathname.startsWith('/staff/routes') ? 'Routes & Stops' : location.pathname.startsWith('/staff/assignments') ? 'Student Assignments' : location.pathname.startsWith('/staff/schedules') ? 'Planned Schedules' : location.pathname.startsWith('/staff/trips') ? 'Trip Operations' : location.pathname.startsWith('/staff/personnel') ? 'Personnel' : location.pathname.startsWith('/staff/account') ? 'Staff Account / Session' : 'Overview'
 if (!staff) return null
 return <header className="border-b border-line bg-shell"><div className="flex min-h-20 flex-wrap items-center justify-between gap-3 px-4 py-4 sm:px-8 lg:px-10"><div className="flex min-w-0 items-center gap-3">
  <Dialog.Root open={open} onOpenChange={setOpen}><Dialog.Trigger asChild><button type="button" aria-label="Open staff navigation" className="grid h-11 w-11 shrink-0 place-items-center rounded-button border border-control text-ink hover:bg-surface lg:hidden"><Menu size={20} aria-hidden="true"/></button></Dialog.Trigger><Dialog.Portal><Dialog.Overlay className="fixed inset-0 z-40 bg-backdrop"/><Dialog.Content className="fixed inset-y-0 left-0 z-50 flex w-[min(20rem,88vw)] max-w-full flex-col bg-dialog text-ink shadow-xl"><Dialog.Title className="sr-only">Staff navigation</Dialog.Title><Dialog.Description className="sr-only">Choose a staff page or close navigation.</Dialog.Description><div className="flex min-h-20 items-center justify-between gap-3 border-b border-line px-5"><StaffBrand onNavigate={() => setOpen(false)}/><Dialog.Close aria-label="Close staff navigation" className="grid h-11 w-11 shrink-0 place-items-center rounded-xl text-slate-700 hover:bg-slate-100"><X size={20} aria-hidden="true"/></Dialog.Close></div><div className="min-h-0 flex-1 overflow-y-auto p-4"><StaffNavigation onNavigate={() => setOpen(false)}/></div></Dialog.Content></Dialog.Portal></Dialog.Root>
  <div className="min-w-0"><p className="text-xs font-semibold uppercase tracking-wider text-blue-800">Transport admin</p><p className="mt-1 text-sm font-semibold">{section}</p></div></div>
  <div className="flex min-w-0 flex-wrap items-center gap-3 sm:gap-5"><div className="min-w-0 text-left sm:text-right"><p className="break-words text-sm font-semibold">{staff.name}</p><p className="break-words text-xs leading-5 text-slate-600">{staff.collegeName} · Transport Admin</p></div><AppearanceControl/><Button variant="secondary" onClick={() => void signout()}>Sign out</Button></div>
 </div>{error&&<p role="alert" className="px-4 pb-3 text-sm text-red-700 sm:px-8">Sign out unsuccessful. Please try again.</p>}</header>
}
