import { useEffect, useRef } from 'react'
import { createBrowserRouter, Link, NavLink, Outlet, RouterProvider, useLocation } from 'react-router-dom'
import { AppearanceControl } from '../features/appearance/AppearanceControl'
import type { AuthState } from '../features/auth/authContext'
import { AuthContext } from '../features/auth/authContext'
import { DashboardPage } from '../features/dashboard/DashboardPage'
import { MyBusPage } from '../features/my-bus/MyBusPage'
import { TransportSchedulePage } from '../features/schedule/TransportSchedulePage'
import { StaffOverviewPage } from '../features/staff/StaffOverviewPage'
import { PublicLayout } from '../layouts/PublicLayout'
import { SignInFrame } from '../layouts/SignInFrame'
import { PublicHomePage } from '../pages/PublicHomePage'
import { Brand } from '../shared/ui/Brand'
import { LinkAction } from '../shared/ui/LinkAction'
import { demoStaff, demoStudent } from './fixtures'
import './beta.css'

type Demo = 'student' | 'staff'

async function denyWrite() {
  throw new Error('Changes are disabled in the read-only beta.')
}
const base: AuthState = {
  student: null, staff: null, loading: false, error: false, hadSession: false,
  login: denyWrite, staffLogin: denyWrite, logout: denyWrite,
  refresh: async () => {},
}
const studentDemo: AuthState = { ...base, student: demoStudent }
const adminDemo: AuthState = { ...base, staff: demoStaff }

function BetaFrame() {
  const { pathname } = useLocation()
  const previousPath = useRef(pathname)
  useEffect(() => {
    if (previousPath.current === pathname) return
    previousPath.current = pathname
    window.scrollTo(0, 0)
    document.querySelector('main')?.focus({ preventScroll: true })
  }, [pathname])

  return <>
    <div className="beta-banner">
      <p className="font-bold">CampusRide Beta</p>
      <p>Read-only · Fictional data</p>
    </div>
    <Outlet />
  </>
}

function DemoSignIn({ demo }: { demo: Demo }) {
  return <SignInFrame portal={demo} description="This preview uses fictional data. No account or password is needed.">
    <LinkAction to={demo === 'student' ? '/dashboard' : '/staff'}>
      {demo === 'student' ? 'Start student demo' : 'Start Transport Admin demo'}
    </LinkAction>
  </SignInFrame>
}

function DemoLayout({ demo }: { demo: Demo }) {
  const isStudent = demo === 'student'
  return <AuthContext.Provider value={isStudent ? studentDemo : adminDemo}>
    <div className="bg-canvas text-ink">
      <a href="#demo-content" className="skip-link">Skip to main content</a>
      <div>
        <header className="beta-demo-header">
          <Brand />
          <span className="font-semibold">{isStudent ? 'Student demo' : 'Transport Admin demo'}</span>
          <AppearanceControl />
        </header>
        <nav className="beta-demo-nav" aria-label="Demo pages">
          {isStudent ? <>
            <NavLink to="/dashboard">Student Today</NavLink>
            <NavLink to="/my-bus">My Bus</NavLink>
            <NavLink to="/schedule">Transport Schedule</NavLink>
            <Link to="/staff">Switch to Transport Admin demo</Link>
          </> : <>
            <NavLink to="/staff" end>Transport overview</NavLink>
            <Link to="/dashboard">Switch to student demo</Link>
          </>}
        </nav>
        <main id="demo-content" tabIndex={-1} className="beta-main mx-auto w-full max-w-6xl px-4 pb-12 pt-7 sm:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  </AuthContext.Provider>
}

function Unavailable() {
  return <>
    <h1 className="mb-3 text-2xl font-bold">This page is outside the beta</h1>
    <p className="mb-5 text-secondary">Only the student transport pages and the Transport Admin overview are included. Account actions and record changes are unavailable.</p>
    <LinkAction to="/">Back to CampusRide Beta</LinkAction>
  </>
}

const router = createBrowserRouter([{
  element: <BetaFrame />,
  children: [
    { element: <PublicLayout home />, children: [{ path: '/', element: <PublicHomePage /> }] },
    {
      element: <PublicLayout />,
      children: [
        { path: '/login', element: <DemoSignIn demo="student" /> },
        { path: '/staff/login', element: <DemoSignIn demo="staff" /> },
        { path: '*', element: <Unavailable /> },
      ],
    },
    {
      element: <DemoLayout demo="student" />,
      children: [
        { path: '/dashboard', element: <DashboardPage preview /> },
        { path: '/my-bus', element: <MyBusPage /> },
        { path: '/schedule', element: <TransportSchedulePage preview /> },
      ],
    },
    {
      element: <DemoLayout demo="staff" />,
      children: [{ path: '/staff', element: <StaffOverviewPage preview /> }],
    },
  ],
}])

export function BetaApp() {
  return <RouterProvider router={router} />
}
