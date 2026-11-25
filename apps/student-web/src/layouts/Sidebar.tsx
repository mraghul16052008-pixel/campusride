import { NavLink } from 'react-router-dom'
import { Brand } from '../shared/ui/Brand'
import { navigation } from '../app/routes'

export function Navigation({ compact = false, onNavigate }: { compact?: boolean; onNavigate?: () => void }) {
 return <nav aria-label="Student navigation" className="space-y-6">{navigation.map(group => <div key={group.group}><p className={`mb-2 px-3 text-[10px] font-bold uppercase tracking-[0.14em] text-muted ${compact ? 'md:hidden lg:block' : ''}`}>{group.group}</p><ul className="space-y-1">{group.items.map(({ title, path, icon: Icon }) => <li key={path}><NavLink to={path} onClick={onNavigate} title={compact ? title : undefined} className={({ isActive }) => `relative flex min-h-10 items-center gap-3 rounded-xl px-3 text-[13px] font-medium transition-colors motion-reduce:transition-none ${isActive ? 'bg-selected font-semibold text-brand' : 'text-secondary hover:bg-surface hover:text-ink'} ${compact ? 'md:justify-center lg:justify-start' : ''}`}><Icon size={18} strokeWidth={1.8} aria-hidden="true"/><span className={compact ? 'md:sr-only lg:not-sr-only' : ''}>{title}</span></NavLink></li>)}</ul></div>)}</nav>
}
export function Sidebar() {
 return <aside className="fixed inset-y-0 left-0 z-10 hidden w-20 flex-col border-r border-line bg-shell md:flex lg:w-64"><div className="flex h-20 shrink-0 items-center px-5 lg:px-6"><Brand compact/></div><div className="min-h-0 flex-1 overflow-y-auto px-3 pb-6"><Navigation compact/></div><div className="border-t border-line px-4 py-5 text-[11px] leading-5 text-muted md:text-center lg:px-6 lg:text-left"><span className="md:sr-only lg:not-sr-only">CampusRide · </span>Preview</div></aside>
}
