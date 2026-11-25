import { Outlet } from 'react-router-dom'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import { Brand } from '../shared/ui/Brand'

export function PublicLayout({ home = false, mainId = 'main-content' }: { home?: boolean; mainId?: string }) {
  return (
    <div className="flex min-h-screen flex-col bg-canvas text-ink">
      <a href={`#${mainId}`} className="skip-link">Skip to main content</a>
      <header className="border-b border-line bg-shell">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-x-3 gap-y-1 px-4 py-3 sm:px-8 lg:px-12">
          <Brand prominent={home} />
          <AppearanceControl />
        </div>
      </header>
      <main id={mainId} tabIndex={-1} className={home ? 'flex flex-1 flex-col' : 'mx-auto w-full max-w-xl px-4 py-12 sm:px-6 sm:py-20'}>
        <Outlet />
      </main>
      {home && (
        <footer className="border-t border-line">
          <div className="mx-auto flex max-w-7xl flex-wrap items-baseline gap-x-4 gap-y-1 px-4 py-4 text-xs leading-5 sm:px-8 lg:px-12">
            <span className="font-semibold text-ink">CampusRide</span>
            <p className="text-muted">Local development environment with fictional accounts and data.</p>
          </div>
        </footer>
      )}
    </div>
  )
}
