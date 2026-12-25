import { useLocation, useNavigate } from 'react-router-dom'
import { useState } from 'react'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import { useAuth } from '../features/auth/authContext'
import { Button } from '../shared/ui/Button'
import { studentPages } from '../app/routes'
import { MobileNavigation } from './MobileNavigation'
export function Header() {
 const { logout } = useAuth(); const navigate=useNavigate(); const [error,setError]=useState(false);
 const location = useLocation(); const page = studentPages.find(item => item.path === location.pathname)
 return <header className="flex min-h-20 flex-wrap items-center justify-between gap-x-3 gap-y-2 border-b border-line bg-shell px-4 py-3 sm:px-8 lg:px-12"><div className="flex items-center gap-3"><MobileNavigation/><div><p className="text-[11px] font-semibold uppercase tracking-[0.14em] text-muted">Student website</p><p className="mt-1 text-sm font-semibold text-ink">{page?.title ?? 'CampusRide'}</p></div></div><div className="flex flex-wrap items-center gap-2"><AppearanceControl/>{error && <span role="alert" className="text-xs text-red-700">Sign out failed</span>}<Button variant="secondary" onClick={() => { void logout().then(() => navigate('/login', {replace:true})).catch(() => setError(true)) }}>Sign out</Button></div></header>
}
