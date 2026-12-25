import { CalendarDays } from 'lucide-react'
import type { ReactNode } from 'react'
import type { Stop } from '../my-bus/myBusApi'
import '../../styles/journey-detail.css'

export function JourneyHeader({ title, description, service, action }: {
  title: string
  description?: string
  service?: { serviceDate: string; timezone: string }
  action?: ReactNode
}) {
  return (
    <header className="journey-header">
      <p className="journey-kicker">Official transport</p>
      <h1>{title}</h1>
      {service && (
        <div className="journey-date">
          <CalendarDays size={18} aria-hidden="true" />
          <dl>
            <div><dt>Service date</dt><dd><time dateTime={service.serviceDate}>{service.serviceDate}</time></dd></div>
            <div><dt>College timezone</dt><dd>{service.timezone}</dd></div>
          </dl>
        </div>
      )}
      {description && <p className="journey-description">{description}</p>}
      {action && <div className="journey-header-action">{action}</div>}
    </header>
  )
}

type JourneyStop = Stop & { plannedTime?: string | null }

export function JourneyStops({ stops, boarding, alighting, timed = false }: {
  stops: readonly JourneyStop[]
  boarding?: string
  alighting?: string
  timed?: boolean
}) {
  if (stops.length === 0) return <p className="journey-note">No stops are listed for this {timed ? 'plan' : 'route'}.</p>
  return (
    <ol className="journey-stop-list" role="list">
      {stops.map(stop => {
        const boards = stop.code === boarding
        const alights = stop.code === alighting
        return (
          <li key={stop.code} className={boards || alights ? 'assigned-stop' : undefined}>
            <span className="journey-stop-order"><span className="sr-only">Stop </span>{stop.order}</span>
            <div className="journey-stop-name">
              <p>{stop.name}</p>
              {boards && <p className="journey-stop-role">Your boarding stop</p>}
              {alights && <p className="journey-stop-role">Your alighting stop</p>}
            </div>
            {timed && (
              <div className="journey-stop-time">
                {stop.plannedTime
                  ? <time dateTime={stop.plannedTime}>{stop.plannedTime.replace(/^(\d{2}:\d{2}):00$/, '$1')}</time>
                  : <span>Time not provided</span>}
              </div>
            )}
          </li>
        )
      })}
    </ol>
  )
}
