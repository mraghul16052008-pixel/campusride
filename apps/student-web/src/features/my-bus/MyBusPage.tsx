import { useState } from 'react'
import { ArrowDownLeft, ArrowRight, ArrowUpRight, BusFront } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { BusStatus, BusUnavailable } from '../transport/BusStatus'
import { JourneyHeader, JourneyStops } from '../transport/JourneyDetail'
import { useAssignments } from '../transport/useAssignments'

const directions = [
  { value: 'inbound', label: 'Inbound', period: 'Morning', icon: ArrowDownLeft },
  { value: 'outbound', label: 'Outbound', period: 'Evening', icon: ArrowUpRight },
] as const

export function MyBusPage() {
  const [direction, setDirection] = useState<'inbound' | 'outbound'>('inbound')
  const { state, retry } = useAssignments()
  const data = state.kind === 'ready' ? state.data : null
  const assignment = data?.[direction]

  if (state.kind === 'unauthorized') {
    return <p role="status" className="text-sm text-muted">Checking your session…</p>
  }

  return (
    <div className="journey-detail">
      <JourneyHeader title="My Bus" service={data ?? undefined}
        action={data && <Button variant="secondary" onClick={retry}>Refresh assignment</Button>} />

      <div role="group" aria-label="Service direction" className="journey-directions">
        {directions.map(({ value, label, period, icon: Icon }) => (
          <button key={value} type="button" aria-pressed={direction === value} onClick={() => setDirection(value)}>
            <Icon size={17} aria-hidden="true" /><span>{label} <small>· {period}</small></span>
          </button>
        ))}
      </div>

      {state.kind === 'loading' && <p role="status" className="journey-panel journey-note">Loading your assignment…</p>}
      {state.kind === 'error' && (
        <Alert variant="warning" title={state.status === 503 ? 'Transport information is not configured' : 'Unable to load your assignment'}>
          <p>{state.status === 503
            ? 'Your college service date is not available. Please contact your college transport office.'
            : 'Check your connection and try again.'}</p>
          <Button className="mt-3" variant="secondary" onClick={retry}>Try again</Button>
        </Alert>
      )}
      {data && (!assignment ? (
        <section className="journey-panel">
          <h2>No {direction === 'inbound' ? 'morning' : 'evening'} assignment</h2>
          <p className="journey-note">Your college has not assigned a bus for this direction on the service date. Contact your transport office if you need help.</p>
        </section>
      ) : (
        <div className="journey-columns bus-journey-columns">
          <section className="journey-panel bus-assignment">
            <div className="journey-card-heading">
              <div className="journey-heading-with-icon">
                <span className="journey-icon"><BusFront size={21} aria-hidden="true" /></span>
                <div>
                  <p className="journey-kicker">Assigned bus</p>
                  <h2>{assignment.bus.name}</h2>
                  <p className="journey-note">Bus {assignment.bus.code}</p>
                </div>
              </div>
              <BusStatus status={assignment.bus.status} />
            </div>

            {assignment.bus.status !== 'ACTIVE' && <BusUnavailable status={assignment.bus.status} />}

            <div className="journey-route-summary">
              <p className="journey-kicker">Your route · {assignment.route.code}</p>
              <p>{assignment.route.name}</p>
            </div>

            <dl className="assigned-stop-pair">
              <div><dt>Boarding</dt><dd>{assignment.boardingStop.name}</dd></div>
              <div><dt>Alighting</dt><dd>{assignment.alightingStop.name}</dd></div>
            </dl>

            <p className="journey-note">
              Valid from <time dateTime={assignment.validFrom}>{assignment.validFrom}</time>
              {assignment.validThrough
                ? <> through <time dateTime={assignment.validThrough}>{assignment.validThrough}</time></>
                : ' · No end date recorded'}
            </p>
          </section>

          <section className="journey-panel">
            <h2>Route stops</h2>
            <p className="journey-note">Stops are shown in the official route order.</p>
            <JourneyStops stops={assignment.route.stops} boarding={assignment.boardingStop.code} alighting={assignment.alightingStop.code} />
          </section>
        </div>
      ))}
      {data && <div className="journey-links"><Link to="/schedule">View Transport Schedule <ArrowRight size={16} aria-hidden="true" /></Link></div>}
    </div>
  )
}
