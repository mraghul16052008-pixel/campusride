import '../styles/public.css'
import '../styles/account-access.css'
import { ArrowLeft } from 'lucide-react'
import { Link, Outlet, useLocation } from 'react-router-dom'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import { AccessMotionLink } from '../features/auth/AccessMotionLink'
import { Brand } from '../shared/ui/Brand'

const accessPaths = new Set([
  '/login', '/staff/login', '/parent/login', '/driver/login', '/parent', '/driver', '/create-account',
  '/forgot-password', '/reset-password', '/activate',
  '/staff/forgot-password', '/staff/reset-password', '/staff/activate',
])

export function PublicLayout({ home = false, mainId = 'main-content' }: { home?: boolean; mainId?: string }) {
  const { pathname } = useLocation()
  const path = pathname.toLowerCase().replace(/\/+$/, '')
  const access = accessPaths.has(path)
  const signingIn = path.endsWith('/login')
  if (access) return (
    <div className="public-white cr-auth-shell" data-theme="light">
      <a href={`#${mainId}`} className="skip-link">Skip to main content</a>
      <header className="cr-auth-header">
        <div className="cr-auth-bar">
          <Brand />
          <AccessMotionLink className="cr-auth-home" to="/" direction="back"><ArrowLeft size={16} aria-hidden="true" /> Back to landing</AccessMotionLink>
        </div>
      </header>
      <main id={mainId} tabIndex={-1} className="cr-auth-main"><Outlet /></main>
      <footer className="cr-auth-footer">
        <span>CampusRide</span>
        <nav aria-label="Account resources"><Link to="/support">Help</Link><Link to="/privacy">Privacy</Link>{!signingIn && <AppearanceControl />}</nav>
      </footer>
    </div>
  )
  return (
    <div className={`flex min-h-screen flex-col bg-canvas text-ink ${home ? 'public-white' : ''}`}>
      <a href={`#${mainId}`} className="skip-link">Skip to main content</a>
      <header className={home ? 'public-topbar' : 'border-b border-line bg-shell'}>
        <div className={home ? 'public-width public-topbar-inner' : 'mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-3 gap-y-1 px-4 py-3 sm:px-8 lg:px-12'}>
          <Brand prominent={home} />
          {home ? <a className="public-nav-link" href="#portal-concepts">Portal concepts</a> : <AppearanceControl />}
        </div>
      </header>
      <main id={mainId} tabIndex={-1} className={home ? 'flex flex-1 flex-col' : 'mx-auto w-full max-w-xl px-4 py-12 sm:px-6 sm:py-20'}>
        <Outlet />
      </main>
      {home && (
        <footer className="public-footer">
          <div className="public-width flex flex-wrap items-baseline gap-x-4 gap-y-1 py-5 text-xs leading-5">
            <span className="font-semibold text-ink">CampusRide</span>
            <p className="text-muted">Local development environment with fictional accounts and data.</p>
          </div>
        </footer>
      )}
    </div>
  )
}
