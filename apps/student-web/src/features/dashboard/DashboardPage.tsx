import { ArrowDownLeft, ArrowRight, ArrowUpRight, Bell, BusFront, CalendarDays, MapPin, ScanLine, UserRound } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Badge } from '../../shared/ui/Badge'
import { Button } from '../../shared/ui/Button'
import { getSchedules } from '../schedule/scheduleApi'
import type { DirectionSchedule } from '../schedule/scheduleApi'
import { BusUnavailable } from '../transport/BusStatus'
import { useStudentResource } from '../transport/useStudentResource'
import { getProfile } from './profileApi'
import '../../styles/dashboards.css'

const links = [
  { label: 'My Bus', to: '/my-bus', icon: BusFront },
  { label: 'Digital Bus Pass', to: '/bus-pass', icon: ScanLine },
  { label: 'Transport Schedule', to: '/schedule', icon: CalendarDays },
  { label: 'Campus notices', to: '/notifications', icon: Bell },
  { label: 'Profile', to: '/profile', icon: UserRound },
]

const rideStatus: Record<DirectionSchedule['state'], { label: string; note?: string }> = {
  PLANNED: { label: 'Planned schedule' },
  SPECIAL: { label: 'Special schedule' },
  NO_ASSIGNMENT: { label: 'No assignment', note: 'Your college has not assigned a bus for this direction.' },
  NO_SCHEDULE: { label: 'No published schedule', note: 'Your assignment is recorded. No pickup time is available.' },
  NO_SERVICE: { label: 'No planned service', note: 'There is no planned service for this direction on the service date.' },
  CLOSED: { label: 'College closure', note: 'No service is planned for this direction.' },
  CANCELLED: { label: 'Planned service cancelled' },
}

function PlannedRide({ direction, ride }: { direction: 'Inbound' | 'Outbound'; ride: DirectionSchedule }) {
  const assignment = ride.assignment
  const planned = ride.state === 'PLANNED' || ride.state === 'SPECIAL'
  const stop = planned && assignment ? ride.stops.find(item => item.code === assignment.boardingStop.code) : undefined
  const Icon = direction === 'Inbound' ? ArrowDownLeft : ArrowUpRight
  const { label, note } = rideStatus[ride.state]

  return <article className="today-ride">
    <div className="today-ride-header">
      <h3><span className="dashboard-icon"><Icon size={17} aria-hidden="true" /></span>{direction}</h3>
      <Badge variant={ride.state === 'CLOSED' || ride.state === 'CANCELLED' ? 'warning' : 'neutral'}>{label}</Badge>
    </div>
    {assignment && <div className="today-route">
      <p>{assignment.route.name}</p>
      <p>Bus {assignment.bus.name} · {assignment.bus.code}
        {assignment.bus.status === 'MAINTENANCE' && ' · In maintenance'}
        {assignment.bus.status === 'INACTIVE' && ' · Inactive'}</p>
    </div>}
    {assignment && <div className="today-pickup">
      <MapPin size={17} aria-hidden="true" />
      <dl>
        <dt>{stop ? 'Planned pickup' : 'Assigned boarding stop'}</dt>
        <dd>{assignment.boardingStop.name}</dd>
      </dl>
      {planned && <p className="today-pickup-time">{stop?.plannedTime
        ? <time dateTime={stop.plannedTime}>{stop.plannedTime.replace(/^(\d{2}:\d{2}):00$/, '$1')}</time>
        : 'Time not provided'}</p>}
    </div>}
    {note && <p className="today-ride-note">{note}</p>}
    {ride.reason && <p className="today-ride-note">{ride.reason}</p>}
    {assignment && assignment.bus.status !== 'ACTIVE' && <BusUnavailable status={assignment.bus.status} />}
  </article>
}

export function DashboardPage({ preview = false }: { preview?: boolean } = {}) {
  const profile = useStudentResource(getProfile)
  const schedules = useStudentResource(getSchedules, { clearOnRetry: true })

  if (profile.state.kind === 'unauthorized' || schedules.state.kind === 'unauthorized') {
    return <p role="status" className="text-sm text-muted">Checking your session…</p>
  }

  const name = profile.state.kind === 'ready' ? profile.state.data.name?.trim() : null
  const college = profile.state.kind === 'ready' ? profile.state.data.collegeName?.trim() : null
  const schedule = schedules.state.kind === 'ready' ? schedules.state.data : null
  const refreshing = schedules.state.kind === 'loading' && schedules.attemptedRetry

  return <div className="ride-dashboard student-today">
    <header className="dashboard-heading">
      <p className="dashboard-kicker">Student Today</p>
      <h1>{name ? `Welcome, ${name}` : 'Welcome'}</h1>
      {college && <p className="dashboard-subtitle">{college}</p>}
      {profile.state.kind === 'loading' && <p role="status" className="dashboard-subtitle">Loading your profile…</p>}
    </header>

    <section className="today-plans" aria-labelledby="planned-rides">
      <div className="dashboard-section-heading">
        <div>
          <h2 id="planned-rides">Your planned rides</h2>
          {schedule && <p className="today-date"><CalendarDays size={16} aria-hidden="true" />
            <span>Service date <time dateTime={schedule.serviceDate}>{schedule.serviceDate}</time> · {schedule.timezone}</span>
          </p>}
        </div>
        {(schedule || refreshing) && <Button variant="secondary" aria-disabled={refreshing || undefined}
          onClick={refreshing ? undefined : schedules.retry}>Refresh rides</Button>}
      </div>

      {schedules.state.kind === 'loading' && <div className="today-loading" role="status">
        <p>{refreshing ? 'Refreshing your planned rides…' : 'Loading your planned rides…'}</p>
        <span aria-hidden="true" className="mt-3 block h-4 w-1/2 rounded-lg bg-skeleton" />
      </div>}
      {schedules.state.kind === 'error' && <Alert variant="warning"
        title={schedules.state.status === 503 ? 'Transport information is not configured' : 'Unable to load your planned rides'}>
        <p>{schedules.state.status === 503
          ? 'Your college service date is unavailable. Contact your college transport office.'
          : 'Check your connection and try again.'}</p>
        <Button variant="secondary" className="mt-3" onClick={schedules.retry}>Retry rides</Button>
      </Alert>}
      {schedule && <>
        <div className="today-directions">
          <PlannedRide direction="Inbound" ride={schedule.inbound} />
          <PlannedRide direction="Outbound" ride={schedule.outbound} />
        </div>
        <p className="today-disclaimer">Times are local to your college. Planned schedules do not confirm that a ride is operating.</p>
      </>}
    </section>

    <nav aria-labelledby="today-links" className="today-shortcuts">
      <h2 id="today-links">Quick links</h2>
      <ul>{(preview ? links.filter(({to}) => to === '/my-bus' || to === '/schedule') : links).map(({ label, to, icon: Icon }) => <li key={to}>
        <Link to={to}><Icon size={18} aria-hidden="true" /><span>{label}</span><ArrowRight size={15} aria-hidden="true" /></Link>
      </li>)}</ul>
    </nav>

    {profile.state.kind === 'error' && <Alert variant="warning" title="Unable to load your profile">
      <p>Check your connection and try again.</p>
      <Button variant="secondary" className="mt-3" onClick={profile.retry}>Retry profile</Button>
    </Alert>}
  </div>
}
