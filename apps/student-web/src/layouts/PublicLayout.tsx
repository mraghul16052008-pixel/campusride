import '../styles/public.css'
import { Link, Outlet, useMatch } from 'react-router-dom'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import { Brand } from '../shared/ui/Brand'

export function PublicLayout({ home = false, mainId = 'main-content' }: { home?: boolean; mainId?: string }) {
  const studentSignIn = useMatch('/login')
  const staffSignIn = useMatch('/staff/login')
  const signIn = Boolean(studentSignIn || staffSignIn)
  const redesigned = home || signIn
  return (
    <div className={`flex min-h-screen flex-col bg-canvas text-ink ${redesigned ? 'public-white' : ''}`}>
      <a href={`#${mainId}`} className="skip-link">Skip to main content</a>
      <header className={redesigned ? "public-topbar" : "border-b border-line bg-shell"}>
        <div className={redesigned ? "public-width public-topbar-inner" : "mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-3 gap-y-1 px-4 py-3 sm:px-8 lg:px-12"}>
          <Brand prominent={home} />
          {home ? <a className="public-nav-link" href="#portal-concepts">Portal concepts</a>
            : signIn ? <Link className="public-nav-link" to="/">Back to home</Link>
            : <AppearanceControl />}
        </div>
      </header>
      <main id={mainId} tabIndex={-1} className={home ? 'flex flex-1 flex-col' : signIn ? 'public-auth-main' : 'mx-auto w-full max-w-xl px-4 py-12 sm:px-6 sm:py-20'}>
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
