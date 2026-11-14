import { ArrowRight, BusFront, UserRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { Skeleton } from '../../shared/ui/Skeleton'
import { AssignmentSummary } from '../transport/AssignmentSummary'
import { useAssignments } from '../transport/useAssignments'
import { useStudentResource } from '../transport/useStudentResource'
import { getProfile } from './profileApi'

export function DashboardPage() {
 const profile = useStudentResource(getProfile)
 const assignments = useAssignments()
 const unauthorized = profile.state.kind === 'unauthorized' || assignments.state.kind === 'unauthorized'
 // If either endpoint rejects the session, hide both datasets immediately.
 if (unauthorized) return <p role="status" className="text-sm text-muted">Checking your session…</p>
 const name = profile.state.kind === 'ready' ? profile.state.data.name?.trim() : null
 return <>
  <header className="mb-10"><p className="mb-3 text-xs font-semibold uppercase tracking-[0.15em] text-blue-800">Student dashboard</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">{name ? `Welcome, ${name}` : 'Welcome'}</h1>
   {profile.state.kind === 'ready' && profile.state.data.collegeName?.trim() && <p className="mt-3 text-sm text-muted sm:text-base">{profile.state.data.collegeName}</p>}
   {profile.state.kind === 'loading' && <p role="status" className="mt-3 text-sm text-muted">Loading your profile…</p>}
   {profile.state.kind === 'error' && <div className="mt-4 max-w-xl"><Alert variant="warning" title="Unable to load your profile"><p>Please check your connection and try again.</p><Button variant="secondary" className="mt-3" onClick={profile.retry}>Retry profile</Button></Alert></div>}
  </header>
  <section aria-labelledby="transport-heading"><div className="mb-5 flex flex-wrap items-end justify-between gap-3"><div><h2 id="transport-heading" className="text-xl font-semibold tracking-tight">Your official transport</h2><p className="mt-2 text-sm text-muted">Your college-assigned buses and stops.</p></div>{assignments.state.kind === 'ready' && <p className="text-xs text-muted">Service date: {assignments.state.data.serviceDate} · {assignments.state.data.timezone}</p>}</div>
   {assignments.state.kind === 'ready' && <Button variant="secondary" className="mb-5" onClick={assignments.retry}>Refresh assignments</Button>}
   {assignments.state.kind === 'loading' && <Card className="p-7"><p role="status" className="text-sm text-muted">Loading your assignments…</p><Skeleton className="mt-5 h-5 w-1/3"/><Skeleton className="mt-4 h-4 w-2/3"/></Card>}
   {assignments.state.kind === 'error' && <Alert variant="warning" title={assignments.state.status === 503 ? 'Transport information is not configured' : 'Unable to load your assignments'}><p>{assignments.state.status === 503 ? 'Your college service date is not available. Please contact your college transport office.' : 'Please check your connection and try again.'}</p><Button variant="secondary" className="mt-3" onClick={assignments.retry}>Retry assignments</Button></Alert>}
   {assignments.state.kind === 'ready' && <div className="grid gap-4 md:grid-cols-2"><AssignmentSummary direction="morning" assignment={assignments.state.data.inbound}/><AssignmentSummary direction="evening" assignment={assignments.state.data.outbound}/></div>}
  </section>
  <section className="mt-12" aria-labelledby="quick-links-heading"><h2 id="quick-links-heading" className="text-xl font-semibold tracking-tight">Quick links</h2><div className="mt-5 grid gap-4 sm:grid-cols-2"><Link to="/my-bus" aria-label="My Bus: view your full route and stops" className="group flex min-h-24 items-center gap-4 rounded-card border border-line p-5 hover:bg-surface"><span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-surface text-blue-800"><BusFront size={20} aria-hidden="true"/></span><span className="flex-1"><span className="block font-semibold">My Bus</span><span className="mt-1 block text-sm text-muted">View your full route and stops</span></span><ArrowRight className="text-muted" size={18} aria-hidden="true"/></Link><Link to="/profile" aria-label="Profile: view your official information" className="flex min-h-24 items-center gap-4 rounded-card border border-line p-5 hover:bg-surface"><span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-surface text-muted"><UserRound size={20} aria-hidden="true"/></span><span className="flex-1"><span className="block font-semibold">Profile</span><span className="mt-1 block text-sm text-muted">View your official information</span></span><ArrowRight className="text-muted" size={18} aria-hidden="true"/></Link></div></section>
 </>
}
