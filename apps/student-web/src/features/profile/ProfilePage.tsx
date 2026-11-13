import { Link } from 'react-router-dom'
import { useAuth } from '../auth/authContext'
import { getProfile } from '../dashboard/profileApi'
import { useStudentResource } from '../transport/useStudentResource'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'

function value(text: string | null | undefined) { return text?.trim() || 'Not available' }
export function ProfilePage() {
 const { student } = useAuth()
 const profile = useStudentResource(getProfile)
 if (profile.state.kind === 'unauthorized') return profile.state.status === 401 ? <p role="status">Checking your session…</p> : <Alert variant="warning" title="Profile unavailable"><p>Access to this profile is not available. Contact your college office or try again.</p><Button variant="secondary" className="mt-4" onClick={profile.retry}>Retry profile</Button></Alert>
 return <>
  <header className="mb-10"><p className="mb-3 text-xs font-semibold uppercase tracking-[0.15em] text-blue-800">Your account</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Student profile</h1><p className="mt-3 text-sm text-muted">Your official information is maintained by your college and is read-only.</p></header>
  {profile.state.kind === 'loading' && <p role="status">Loading your profile…</p>}
  {profile.state.kind === 'error' && <Alert variant="warning" title="Unable to load your profile"><p>Check your connection and try again.</p><Button variant="secondary" className="mt-4" onClick={profile.retry}>Retry profile</Button></Alert>}
  {profile.state.kind === 'ready' && <div className="grid gap-5 lg:grid-cols-2"><Card className="p-6 sm:p-8"><h2 className="text-lg font-semibold">Official information</h2><dl className="mt-6 space-y-5 text-sm"><div><dt className="text-muted">Display name</dt><dd className="mt-1 font-medium break-words">{value(profile.state.data.name)}</dd></div><div><dt className="text-muted">Student number</dt><dd className="mt-1 font-medium break-words">{value(profile.state.data.studentNumber)}</dd></div><div><dt className="text-muted">College</dt><dd className="mt-1 font-medium break-words">{value(profile.state.data.collegeName)}</dd></div></dl><p className="mt-7 text-sm text-muted">Contact your college office to request a correction.</p></Card><Card className="p-6 sm:p-8"><h2 className="text-lg font-semibold">Account</h2><dl className="mt-6 text-sm"><dt className="text-muted">Account email</dt><dd className="mt-1 font-medium break-words">{value(student?.email)}</dd></dl><p className="mt-7 text-sm text-muted">College approval is required to access student services. Bus assignments are managed separately.</p><Link className="mt-5 inline-block text-sm font-semibold text-blue-800 underline underline-offset-4" to="/my-bus">View My Bus</Link></Card></div>}
 </>
}
