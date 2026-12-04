import { ArrowDownLeft, ArrowRight, ArrowUpRight } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Badge } from '../../shared/ui/Badge'
import { Button } from '../../shared/ui/Button'
import { BusStatus, BusUnavailable } from '../transport/BusStatus'
import { JourneyHeader, JourneyStops } from '../transport/JourneyDetail'
import { useStudentResource } from '../transport/useStudentResource'
import { getSchedules } from './scheduleApi'
import type { DirectionSchedule } from './scheduleApi'

const labels: Record<DirectionSchedule['state'], string> = {
  NO_ASSIGNMENT: 'No assignment',
  NO_SCHEDULE: 'No planned schedule has been published',
  NO_SERVICE: 'No planned service for this date',
  CLOSED: 'College closure · no planned service',
  CANCELLED: 'Planned service cancelled',
  SPECIAL: 'Special schedule',
  PLANNED: 'Planned schedule',
}

function DirectionCard({ direction, value }: { direction: 'inbound' | 'outbound'; value: DirectionSchedule }) {
  const assignment = value.assignment
  const planned = value.state === 'PLANNED' || value.state === 'SPECIAL'
  const interrupted = value.state === 'CANCELLED' || value.state === 'CLOSED'
  const Icon = direction === 'inbound' ? ArrowDownLeft : ArrowUpRight
  return (
    <section className="journey-panel schedule-direction">
      <div className="journey-card-heading">
        <div className="journey-heading-with-icon">
          <span className="journey-icon"><Icon size={18} aria-hidden="true" /></span>
          <h2>{direction === 'inbound' ? 'Morning · Inbound' : 'Evening · Outbound'}</h2>
        </div>
        <Badge variant={interrupted ? 'warning' : 'neutral'}>{labels[value.state]}</Badge>
      </div>

      {assignment && (
        <div className="journey-route-summary">
          <p>{assignment.route.name}</p>
          <p className="journey-note">Route {assignment.route.code} · Bus {assignment.bus.name} ({assignment.bus.code})</p>
          <div className="schedule-bus-status"><span className="journey-note">Recorded bus status</span><BusStatus status={assignment.bus.status} /></div>
        </div>
      )}
      {assignment && assignment.bus.status !== 'ACTIVE' && <BusUnavailable status={assignment.bus.status} />}
      {value.reason && <p className="journey-note">{value.reason}</p>}
      {value.state === 'NO_ASSIGNMENT' && (
        <p className="journey-note">Your college has not assigned a bus for this direction. Contact your transport office for assistance.</p>
      )}
      {planned && (
        <div>
          <h3 className="journey-kicker">Planned stop times</h3>
          <JourneyStops timed stops={value.stops} boarding={assignment?.boardingStop.code} alighting={assignment?.alightingStop.code} />
        </div>
      )}
    </section>
  )
}

export function TransportSchedulePage({ preview = false }: { preview?: boolean } = {}) {
  const { state, retry } = useStudentResource(getSchedules)
  const data = state.kind === 'ready' ? state.data : null

  if (state.kind === 'unauthorized') {
    return <p role="status" className="text-sm text-muted">Checking your session…</p>
  }

  return (
    <div className="journey-detail">
      <JourneyHeader title="Transport Schedule" service={data ?? undefined}
        description="Times are local to your college. Planned schedules do not confirm that a bus or trip is operating."
        action={data && <Button variant="secondary" onClick={retry}>Refresh schedule</Button>} />

      {state.kind === 'loading' && <p className="journey-panel journey-note" role="status">Loading your planned schedule…</p>}
      {state.kind === 'error' && (
        <Alert variant="warning" title={state.status === 503 ? 'Transport information is not configured' : 'Unable to load your schedule'}>
          <p>{state.status === 503 ? 'Contact your college transport office.' : 'Check your connection and try again.'}</p>
          <Button variant="secondary" className="mt-3" onClick={retry}>Retry schedule</Button>
        </Alert>
      )}
      {data && <>
        <div className="journey-columns">
          <DirectionCard direction="inbound" value={data.inbound} />
          <DirectionCard direction="outbound" value={data.outbound} />
        </div>
        <div className="journey-links">
          {!preview && <Link to="/route-stops">View Route &amp; Stops <ArrowRight size={16} aria-hidden="true" /></Link>}
          <Link to="/my-bus">View My Bus <ArrowRight size={16} aria-hidden="true" /></Link>
        </div>
      </>}
    </div>
  )
}
