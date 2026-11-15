import { Component, Suspense } from 'react'
import type { ComponentType, LazyExoticComponent, ReactNode } from 'react'
import { Button } from '../shared/ui/Button'

type BoundaryProps = { children: ReactNode; reload: () => void }
class PageLoadBoundary extends Component<BoundaryProps, { failed: boolean }> {
 state = { failed: false }
 static getDerivedStateFromError() { return { failed: true } }
 render() {
  if (this.state.failed) return <div role="alert" className="rounded-card border border-line bg-white p-6"><h1 className="text-xl font-semibold">Unable to load this page</h1><p className="mt-2 text-sm text-muted">The page may have changed or your connection was interrupted. Reload to try again.</p><Button className="mt-4" onClick={this.props.reload}>Reload page</Button></div>
  return this.props.children
 }
}
export function RouteChunk({ page: Page, reload = () => window.location.reload() }: { page: LazyExoticComponent<ComponentType>; reload?: () => void }) {
 return <PageLoadBoundary reload={reload}><Suspense fallback={<div role="status" className="p-6 text-sm text-muted">Loading page…</div>}><Page/></Suspense></PageLoadBoundary>
}
