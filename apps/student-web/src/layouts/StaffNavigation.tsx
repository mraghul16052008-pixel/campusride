import { BusFront, CalendarDays, ClipboardList, ContactRound, LayoutDashboard, Route, UsersRound, UserRound } from 'lucide-react'
import { NavLink } from 'react-router-dom'
import { Brand } from '../shared/ui/Brand'

const items = [
 { title: 'Overview', path: '/staff', icon: LayoutDashboard, end: true },
 { title: 'Fleet', path: '/staff/fleet', icon: BusFront },
 { title: 'Routes & Stops', path: '/staff/routes', icon: Route },
 { title: 'Student Assignments', path: '/staff/assignments', icon: UsersRound },
 { title: 'Planned Schedules', path: '/staff/schedules', icon: CalendarDays },
 { title: 'Trip Operations', path: '/staff/trips', icon: ClipboardList },
 { title: 'Personnel', path: '/staff/personnel', icon: ContactRound },
 { title: 'Staff Account / Session', path: '/staff/account', icon: UserRound },
]

export function StaffBrand({ onNavigate }: { onNavigate?: () => void }) {
 return <Brand to="/staff" onNavigate={onNavigate}/>
}

export function StaffNavigation({ onNavigate }: { onNavigate?: () => void }) {
 return <nav aria-label="Staff navigation"><p className="mb-3 px-3 text-xs font-semibold uppercase tracking-wider text-slate-600">Transport admin</p><ul className="space-y-1">{items.map(({ title, path, icon: Icon, end }) => <li key={path}><NavLink to={path} end={end} onClick={onNavigate} className={({ isActive }) => `flex min-h-11 items-center gap-3 rounded-xl px-3 text-sm font-medium transition-colors motion-reduce:transition-none ${isActive ? 'bg-selected font-semibold text-brand' : 'text-secondary hover:bg-surface'}`}><Icon size={19} aria-hidden="true"/><span>{title}</span></NavLink></li>)}</ul></nav>
}
