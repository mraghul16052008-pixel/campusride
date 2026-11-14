import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Badge } from '../../shared/ui/Badge'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { BusStatus, BusUnavailable } from '../transport/BusStatus'
import { useStudentResource } from '../transport/useStudentResource'
import { getSchedules } from './scheduleApi'
import type { DirectionSchedule } from './scheduleApi'
const labels:Record<DirectionSchedule['state'],string>={NO_ASSIGNMENT:'No assignment',NO_SCHEDULE:'No planned schedule has been published',NO_SERVICE:'No planned service for this date',CLOSED:'College closure · no planned service',CANCELLED:'Planned service cancelled',SPECIAL:'Special schedule',PLANNED:'Planned schedule'}
function DirectionCard({label,value}:{label:string;value:DirectionSchedule}) {
 const a=value.assignment
 return <Card className="p-6 sm:p-7"><div className="flex flex-wrap items-start justify-between gap-3"><h2 className="text-lg font-semibold">{label}</h2><Badge variant={value.state==='CANCELLED'||value.state==='CLOSED'?'warning':'neutral'}>{labels[value.state]}</Badge></div>
  {a&&<><p className="mt-5 font-semibold">{a.route.name}</p><p className="mt-1 text-sm text-muted">Route {a.route.code} · Bus {a.bus.name} ({a.bus.code})</p><div className="mt-3"><BusStatus status={a.bus.status}/></div>{a.bus.status!=='ACTIVE'&&<div className="mt-4"><BusUnavailable status={a.bus.status}/></div>}</>}
  {value.reason&&<p className="mt-4 text-sm text-muted">{value.reason}</p>}
  {value.state==='NO_ASSIGNMENT'&&<p className="mt-4 text-sm text-muted">Your college has not assigned a bus for this direction. Contact your transport office for assistance.</p>}
  {(value.state==='PLANNED'||value.state==='SPECIAL')&&<ol className="mt-6 space-y-4 border-t border-line pt-5">{value.stops.map(stop=><li key={stop.code} className="flex justify-between gap-4"><div><p className="text-sm font-semibold">{stop.order}. {stop.name}</p>{stop.code===a?.boardingStop.code&&<p className="mt-1 text-xs text-blue-800">Your boarding stop</p>}{stop.code===a?.alightingStop.code&&<p className="mt-1 text-xs text-blue-800">Your alighting stop</p>}</div><span className="shrink-0 text-sm text-muted">{stop.plannedTime ? stop.plannedTime.replace(/:00$/, '') : 'Time not provided'}</span></li>)}</ol>}
 </Card>
}
export function TransportSchedulePage() {
 const {state,retry}=useStudentResource(getSchedules)
 return <><header className="mb-9"><p className="mb-3 text-xs font-semibold uppercase tracking-[.15em] text-blue-800">Official transport</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Transport Schedule</h1><p className="mt-3 max-w-2xl text-sm leading-6 text-muted">These are planned college schedules; they do not confirm that a bus or trip is operating.</p></header>
 {state.kind==='ready'&&<Button variant="secondary" className="mb-5" onClick={retry}>Refresh schedule</Button>}
 {(state.kind==='loading'||state.kind==='unauthorized')&&<p role="status" className="text-sm text-muted">Loading your planned schedule…</p>}
 {state.kind==='error'&&<Alert variant="warning" title={state.status===503?'Transport information is not configured':'Unable to load your schedule'}><p>{state.status===503?'Contact your college transport office.':'Check your connection and try again.'}</p><Button variant="secondary" className="mt-3" onClick={retry}>Retry schedule</Button></Alert>}
 {state.kind==='ready'&&<><p className="mb-5 text-xs text-muted">Service date: {state.data.serviceDate} · {state.data.timezone} · Local planned times</p><div className="grid gap-4 lg:grid-cols-2"><DirectionCard label="Morning · Inbound" value={state.data.inbound}/><DirectionCard label="Evening · Outbound" value={state.data.outbound}/></div><div className="mt-8 flex gap-6 text-sm font-semibold text-blue-800"><Link to="/route-stops" className="hover:underline">View Route &amp; Stops</Link><Link to="/my-bus" className="hover:underline">View My Bus</Link></div></>}
 </>
}
