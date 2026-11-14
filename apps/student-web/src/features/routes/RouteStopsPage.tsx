import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { useAssignments } from '../transport/useAssignments'
import { BusStatus, BusUnavailable } from '../transport/BusStatus'
export function RouteStopsPage() {
 const [direction,setDirection]=useState<'inbound'|'outbound'>('inbound')
 const {state,retry}=useAssignments()
 const assignment=state.kind==='ready'?state.data[direction]:null
 return <>
  <header className="mb-9"><p className="mb-3 text-xs font-semibold uppercase tracking-[.15em] text-blue-800">Official transport</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Route &amp; Stops</h1><p className="mt-3 text-sm text-muted">Your college-assigned routes and stop order.</p></header>
  {state.kind==='ready'&&<Button variant="secondary" className="mb-5" onClick={retry}>Refresh route</Button>}
  <div aria-label="Service direction" className="mb-6 inline-flex max-w-full flex-wrap gap-1 rounded-xl bg-surface p-1"><button className={`min-h-11 rounded-lg px-4 text-sm font-semibold ${direction==='inbound'?'bg-white text-ink shadow-sm':'text-muted'}`} aria-pressed={direction==='inbound'} onClick={()=>setDirection('inbound')}>Morning · Inbound</button><button className={`min-h-11 rounded-lg px-4 text-sm font-semibold ${direction==='outbound'?'bg-white text-ink shadow-sm':'text-muted'}`} aria-pressed={direction==='outbound'} onClick={()=>setDirection('outbound')}>Evening · Outbound</button></div>
  {(state.kind==='loading'||state.kind==='unauthorized')&&<p role="status" className="text-sm text-muted">Loading your route…</p>}
  {state.kind==='error'&&<Alert variant="warning" title={state.status===503?'Transport information is not configured':'Unable to load your route'}><p>{state.status===503?'Contact your college transport office.':'Check your connection and try again.'}</p><Button variant="secondary" className="mt-3" onClick={retry}>Retry route</Button></Alert>}
  {state.kind==='ready'&&<><p className="mb-5 text-xs text-muted">Service date: {state.data.serviceDate} · {state.data.timezone}</p>{!assignment?<Card className="p-8"><h2 className="text-lg font-semibold">No {direction==='inbound'?'morning':'evening'} assignment</h2><p className="mt-2 text-sm text-muted">Contact your college transport office for assistance.</p></Card>:<Card className="max-w-3xl p-6 sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div><h2 className="text-xl font-semibold">{assignment.route.name}</h2><p className="mt-1 text-sm text-muted">Route {assignment.route.code} · Bus {assignment.bus.name} ({assignment.bus.code})</p></div><BusStatus status={assignment.bus.status}/></div>{assignment.bus.status!=='ACTIVE'&&<div className="mt-5"><BusUnavailable status={assignment.bus.status}/></div>}<h3 className="mt-8 font-semibold">Official route stops</h3><ol className="mt-5 space-y-5">{assignment.route.stops.map(stop=><li key={stop.code} className="flex gap-4"><span className="grid h-8 w-8 shrink-0 place-items-center rounded-full bg-surface text-sm font-semibold">{stop.order}</span><div><p className="font-medium">{stop.name}</p>{stop.code===assignment.boardingStop.code&&<p className="mt-1 text-xs font-semibold text-blue-800">Your boarding stop</p>}{stop.code===assignment.alightingStop.code&&<p className="mt-1 text-xs font-semibold text-blue-800">Your alighting stop</p>}</div></li>)}</ol><Link className="mt-8 inline-block text-sm font-semibold text-blue-800 hover:underline" to="/my-bus">View My Bus</Link></Card>}</>}
 </>
}
