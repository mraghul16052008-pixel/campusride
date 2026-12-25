import { Outlet } from 'react-router-dom'
import { Header } from './Header'
import { Sidebar } from './Sidebar'
export function StudentLayout() { return <div className="min-h-screen bg-canvas text-ink"><a href="#main-content" className="skip-link">Skip to main content</a><Sidebar/><div className="min-h-screen md:pl-20 lg:pl-64"><Header/><main id="main-content" tabIndex={-1} className="mx-auto max-w-6xl px-5 pb-16 pt-12 sm:px-8 sm:pt-16 lg:px-12"><Outlet/></main><footer className="mx-auto max-w-6xl px-5 pb-8 text-xs text-muted sm:px-8 lg:px-12">CampusRide · Student website preview</footer></div></div> }
