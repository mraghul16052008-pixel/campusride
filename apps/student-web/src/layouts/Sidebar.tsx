import { Link, NavLink } from 'react-router-dom'
import { navigation } from '../app/routes'

export function Brand({ onNavigate }: { onNavigate?: () => void }) {
 return <Link to="/" onClick={onNavigate} className="flex items-center gap-3 rounded-lg font-semibold tracking-tight" aria-label="CampusRide foundation home"><span className="grid h-9 w-9 shrink-0 place-items-center rounded-xl bg-ink text-sm text-white">C</span><span className="md:hidden lg:inline">CampusRide</span></Link>
}
export function Navigation({ compact = false, onNavigate }: { compact?: boolean; onNavigate?: () => void }) {
 return <nav aria-label="Student navigation" className="space-y-6">{navigation.map(group => <div key={group.group}><p className={`mb-2 px-3 text-[10px] font-bold uppercase tracking-[0.14em] text-muted ${compact ? 'md:hidden lg:block' : ''}`}>{group.group}</p><ul className="space-y-1">{group.items.map(({ title, path, icon: Icon }) => <li key={path}><NavLink to={path} onClick={onNavigate} title={compact ? title : undefined} className={({ isActive }) => `relative flex min-h-10 items-center gap-3 rounded-xl px-3 text-[13px] font-medium transition-colors motion-reduce:transition-none ${isActive ? 'bg-blue-50 font-semibold text-blue-800' : 'text-slate-600 hover:bg-surface hover:text-ink'} ${compact ? 'md:justify-center lg:justify-start' : ''}`}><Icon size={18} strokeWidth={1.8} aria-hidden="true"/><span className={compact ? 'md:sr-only lg:not-sr-only' : ''}>{title}</span></NavLink></li>)}</ul></div>)}</nav>
}
export function Sidebar() {
 return <aside className="fixed inset-y-0 left-0 z-10 hidden w-20 flex-col border-r border-line bg-white md:flex lg:w-64"><div className="flex h-20 shrink-0 items-center px-5 lg:px-6"><Brand/></div><div className="min-h-0 flex-1 overflow-y-auto px-3 pb-6"><Navigation compact/></div><div className="border-t border-line px-4 py-5 text-[11px] leading-5 text-muted md:text-center lg:px-6 lg:text-left"><span className="md:sr-only lg:not-sr-only">CampusRide · </span>Preview</div></aside>
}
