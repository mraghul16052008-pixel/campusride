import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { Button } from '../../shared/ui/Button'
import { useAuth } from './authContext'
export function ProtectedRoute() {
 const { student,hadSession,loading,error,refresh }=useAuth(); const location=useLocation()
 useEffect(() => { void Promise.resolve().then(refresh) }, [location.pathname, refresh])
 if (loading) return <main className="p-8" role="status">Checking your session…</main>
 if (error) return <main className="p-8"><p>Unable to check your session. Check your connection and try again.</p><Button className="mt-4" onClick={() => void refresh()}>Try again</Button></main>
 if (!student) return <Navigate to="/login" replace state={{ from: location.pathname, expired: hadSession }} />
 return <Outlet/>
}
