import { Outlet } from 'react-router-dom'
import { useAuth } from '../features/auth/authContext'
import { StaffHeader } from './StaffHeader'
import { StaffBrand, StaffNavigation } from './StaffNavigation'

export function StaffLayout() {
 const { staff } = useAuth()
 if (!staff) return null
 return <div className="staff-portal min-h-screen bg-slate-50 text-ink"><a href="#staff-main" className="skip-link">Skip to main content</a><aside className="fixed inset-y-0 left-0 z-10 hidden w-64 flex-col border-r border-slate-200 bg-white lg:flex"><div className="flex min-h-20 items-center border-b border-slate-200 px-6"><StaffBrand/></div><div className="min-h-0 flex-1 overflow-y-auto px-4 py-6"><StaffNavigation/></div><div className="border-t border-slate-200 px-6 py-5"><p className="break-words text-sm font-semibold">{staff.collegeName}</p><p className="mt-1 text-xs text-slate-600">College transport administration</p></div></aside><div className="min-w-0 lg:pl-64"><StaffHeader/><main id="staff-main" tabIndex={-1} className="mx-auto w-full max-w-7xl min-w-0 px-4 py-10 sm:px-8 sm:py-12 lg:px-10"><Outlet/></main></div></div>
}
