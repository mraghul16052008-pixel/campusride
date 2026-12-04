import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ArrowRight, BusFront, CalendarDays, Route, UsersRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/authContext'
import type { Staff } from '../auth/authApi'
import { fleetApi, FleetError } from '../fleet/fleetApi'
import { routeApi, RouteError } from '../staff-routes/routeApi'
import { scheduleApi, ScheduleError } from '../staff-schedules/scheduleManagementApi'
import { Badge } from '../../shared/ui/Badge'
import { Button } from '../../shared/ui/Button'
import '../../styles/dashboards.css'

type Page<T> = { items: T[]; nextCursor: string | null }
type Result<T> = { identity: Staff; data?: Page<T>; error?: boolean; unauthorized?: boolean }
type Loader<T> = (signal: AbortSignal) => Promise<Page<T>>
const loadFleet: Loader<Awaited<ReturnType<typeof fleetApi.list>>['items'][number]> = signal => fleetApi.list(null, signal)
const loadRoutes: Loader<Awaited<ReturnType<typeof routeApi.list>>['items'][number]> = signal => routeApi.list(null, signal)
const loadDrafts: Loader<Awaited<ReturnType<typeof scheduleApi.list>>['items'][number]> = signal => scheduleApi.list(null, 'DRAFT', '', '', signal)
const loadPublished: typeof loadDrafts = signal => scheduleApi.list(null, 'PUBLISHED', '', '', signal)

function usePreview<T>(staff: Staff | null | undefined, load: Loader<T>, onUnauthorized: () => void, enabled: boolean) {
 const [attempt, setAttempt] = useState(0)
 const [result, setResult] = useState<Result<T> | null>(null)
 useEffect(() => {
  if (!staff || !enabled) return
  const controller = new AbortController()
  void load(controller.signal).then(data => {
   if (!controller.signal.aborted) setResult({identity: staff, data})
  }).catch((error: unknown) => {
   if (controller.signal.aborted) return
   if ((error instanceof FleetError || error instanceof RouteError || error instanceof ScheduleError) && (error.status === 401 || error.status === 403)) {
    setResult({identity: staff, unauthorized: true}); onUnauthorized(); return
   }
   setResult({identity: staff, error: true})
  })
  return () => controller.abort()
 }, [staff, load, attempt, onUnauthorized, enabled])
 const current = staff && result?.identity === staff ? result : null
 return {data: current?.data, error: current?.error, unauthorized: current?.unauthorized, busy: !current, retry: () => {setResult(null);setAttempt(n => n + 1)}}
}
const actions = [
  { to: '/staff/fleet/new', label: 'Register bus', icon: BusFront },
  { to: '/staff/routes/new', label: 'Create route', icon: Route },
  { to: '/staff/assignments', label: 'Find assignments', icon: UsersRound },
  { to: '/staff/schedules/new', label: 'Create schedule draft', icon: CalendarDays },
]

function Preview<T>({ title, data, busy, error, retry, empty, children, href, linkLabel, preview }: {
  title: string; data?: Page<T>; busy: boolean; error?: boolean; retry: () => void
  empty: string; children: (item: T) => ReactNode; href: string; linkLabel: string; preview: boolean
}) {
  return <section className="admin-preview" aria-label={title}>
    <div className="admin-preview-head">
      <h4>{title}</h4>
      {!preview && <Link to={href}>{linkLabel}<ArrowRight size={15} aria-hidden="true" /></Link>}
    </div>
    {busy && <div role="status" className="admin-preview-state">
      Loading {title.toLowerCase()}…
      <span aria-hidden="true" className="mt-3 block h-4 w-2/3 rounded-lg bg-skeleton" />
    </div>}
    {error && <div className="admin-preview-state">
      <p role="status">Unable to load this preview.</p>
      <Button variant="secondary" className="mt-2" onClick={retry}>Retry {title.toLowerCase()}</Button>
    </div>}
    {data && (data.items.length === 0 ? <p className="admin-preview-state">{empty}</p>
      : <ul className="admin-records">{data.items.slice(0, 3).map(children)}</ul>)}
  </section>
}

function ScheduleRow({ schedule, preview }: { preview: boolean; schedule: Awaited<ReturnType<typeof scheduleApi.list>>['items'][number] }) {
  return <li>
    {preview ? <strong>{schedule.routeName}</strong> : <Link to={`/staff/schedules/${schedule.id}`}>{schedule.routeName}</Link>}
    <p>{schedule.direction === 'INBOUND' ? 'Inbound' : 'Outbound'} · <time>{schedule.effectiveFrom}</time>
      {schedule.effectiveThrough ? <> to <time>{schedule.effectiveThrough}</time></> : ' onward'}
      {schedule.withdrawnAt && ' · Withdrawn'}</p>
  </li>
}

export function StaffOverviewPage({ preview = false }: { preview?: boolean } = {}) {
  const { staff, refresh } = useAuth()
  const [accessDenied, setAccessDenied] = useState(false)
  const denied = useRef(false)
  const onUnauthorized = useCallback(() => {
    if (denied.current) return
    denied.current = true
    setAccessDenied(true)
    void refresh()
  }, [refresh])
  const fleet = usePreview(staff, loadFleet, onUnauthorized, !accessDenied)
  const routes = usePreview(staff, loadRoutes, onUnauthorized, !accessDenied)
  const drafts = usePreview(staff, loadDrafts, onUnauthorized, !accessDenied)
  const published = usePreview(staff, loadPublished, onUnauthorized, !accessDenied)

  if (!staff) return null
  if (accessDenied) return <p role="status">Unable to confirm access to the overview. Please sign out and sign in again.</p>

  return <div className="ride-dashboard transport-overview">
    <header className="dashboard-heading">
      <p className="dashboard-kicker">Transport administration</p>
      <h1>Transport overview</h1>
      <p className="dashboard-subtitle">{staff.collegeName} · Transport Admin</p>
      <p className="admin-welcome">Welcome, {staff.name}</p>
    </header>

    {preview ? <p className="text-sm text-muted">Management actions and record editing are unavailable in this beta.</p> : <section className="admin-actions" aria-labelledby="quick-actions">
      <h2 id="quick-actions">Quick actions</h2>
      <ul>{actions.map(({ to, label, icon: Icon }) => <li key={to}>
        <Link to={to}><span className="dashboard-icon"><Icon size={19} aria-hidden="true" /></span>
          <span>{label}</span><ArrowRight size={16} aria-hidden="true" /></Link>
      </li>)}</ul>
    </section>}

    <section className="admin-management" aria-labelledby="management-previews">
      <div className="dashboard-section-heading">
        <div>
          <h2 id="management-previews">Management previews</h2>
          <p>A few records from the first page of each list.{!preview && ' Open a list to see more.'}</p>
        </div>
      </div>

      <section className="admin-group" aria-labelledby="network-records">
        <div className="admin-group-label"><Route size={18} aria-hidden="true" /><h3 id="network-records">Recorded fleet and routes</h3></div>
        <div className="admin-preview-grid">
          <Preview preview={preview} title="Fleet preview" {...fleet} empty="No buses recorded yet." href="/staff/fleet" linkLabel="View all buses">
            {bus => <li key={bus.id}><div className="admin-record-main">
              {preview ? <strong>{bus.displayName}</strong> : <Link to={`/staff/fleet/${bus.id}`}>{bus.displayName}</Link>}
              <Badge>{bus.status === 'ACTIVE' ? 'Active' : bus.status === 'INACTIVE' ? 'Inactive' : 'Maintenance'}</Badge>
            </div><p>{bus.code} · {bus.capacity} seats</p></li>}
          </Preview>
          <Preview preview={preview} title="Route preview" {...routes} empty="No routes recorded yet." href="/staff/routes" linkLabel="View all routes">
            {route => <li key={route.id}>
              {preview ? <strong>{route.name}</strong> : <Link to={`/staff/routes/${route.id}`}>{route.name}</Link>}
              <p>{route.code} · {route.direction === 'INBOUND' ? 'Inbound' : route.direction === 'OUTBOUND' ? 'Outbound' : 'Direction not recorded'} · {route.status === 'ACTIVE' ? 'Active' : 'Inactive'}</p>
            </li>}
          </Preview>
        </div>
      </section>

      <section className="admin-group" aria-labelledby="schedule-records">
        <div className="admin-group-label"><CalendarDays size={18} aria-hidden="true" /><h3 id="schedule-records">Schedule plans</h3></div>
        <p className="admin-plan-note">Publication records a plan. It does not confirm that a bus or trip is operating.</p>
        <div className="admin-preview-grid">
          <Preview preview={preview} title="Draft schedules" {...drafts} empty="No draft schedules found." href="/staff/schedules" linkLabel="View schedules">
            {schedule => <ScheduleRow key={schedule.id} schedule={schedule} preview={preview} />}
          </Preview>
          <Preview preview={preview} title="Published schedules" {...published} empty="No published schedules found." href="/staff/schedules" linkLabel="View schedules">
            {schedule => <ScheduleRow key={schedule.id} schedule={schedule} preview={preview} />}
          </Preview>
        </div>
      </section>
    </section>
  </div>
}
