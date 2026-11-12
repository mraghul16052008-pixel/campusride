import { useCallback, useEffect, useState } from 'react'
import { BusFront, MapPin, Route as RouteIcon } from 'lucide-react'
import { useAuth } from '../auth/authContext'
import { Alert } from '../../shared/ui/Alert'
import { Badge } from '../../shared/ui/Badge'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { EmptyState } from '../../shared/ui/EmptyState'
import { Skeleton } from '../../shared/ui/Skeleton'
import { getAssignments, MyBusError } from './myBusApi'
import type { Assignments } from './myBusApi'

type State = { kind:'loading' } | { kind:'ready'; data:Assignments } | { kind:'error'; timezone:boolean }
export function MyBusPage() {
 const [direction,setDirection]=useState<'inbound'|'outbound'>('inbound'); const [state,setState]=useState<State>({kind:'loading'});const [attempt,setAttempt]=useState(0)
 const {refresh}=useAuth()
 const retry=useCallback(()=>setAttempt(n=>n+1),[])
 useEffect(()=>{
  const controller=new AbortController()
  void getAssignments(controller.signal).then(data=>setState({kind:'ready',data})).catch((error:unknown)=>{
   if(controller.signal.aborted) return
   if(error instanceof MyBusError && error.status===401) { void refresh(); return }
   setState({kind:'error',timezone:error instanceof MyBusError && error.status===503})
  })
  return ()=>controller.abort()
 },[attempt,refresh])
 const changeDirection=(value:'inbound'|'outbound')=>setDirection(value)
 const assignment=state.kind==='ready'?state.data[direction]:null
 return <>
  <div className="mb-9"><p className="mb-3 text-xs font-semibold uppercase tracking-[0.15em] text-blue-800">Official transport</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">My Bus</h1><p className="mt-3 max-w-2xl text-sm leading-6 text-muted sm:text-base">Your college-assigned bus, route and stops in one place.</p></div>
  <div aria-label="Service direction" className="mb-6 inline-flex max-w-full gap-1 rounded-xl bg-surface p-1">
   <button type="button" aria-pressed={direction==='inbound'} onClick={()=>changeDirection('inbound')} className={`min-h-11 rounded-lg px-4 text-sm font-semibold ${direction==='inbound'?'bg-white text-ink shadow-sm':'text-muted hover:text-ink'}`}>Morning <span className="hidden sm:inline">· Inbound</span></button>
   <button type="button" aria-pressed={direction==='outbound'} onClick={()=>changeDirection('outbound')} className={`min-h-11 rounded-lg px-4 text-sm font-semibold ${direction==='outbound'?'bg-white text-ink shadow-sm':'text-muted hover:text-ink'}`}>Evening <span className="hidden sm:inline">· Outbound</span></button>
  </div>
  {state.kind==='loading' && <Card className="p-8"><p role="status" className="text-sm text-muted">Loading your assignment…</p><Skeleton className="mt-6 h-5 w-1/3"/><Skeleton className="mt-4 h-4 w-2/3"/></Card>}
  {state.kind==='error' && <Alert variant="warning" title={state.timezone?'Transport information is not configured':'Unable to load your assignment'}><p>{state.timezone?'Your college service date is not available. Please contact your college transport office.':'Please check your connection and try again.'}</p><Button className="mt-4" variant="secondary" onClick={retry}>Try again</Button></Alert>}
  {state.kind==='ready' && <><p className="mb-5 text-xs text-muted">Service date: {state.data.serviceDate} · {state.data.timezone}</p>{!assignment?<Card><EmptyState title={`No ${direction==='inbound'?'morning':'evening'} assignment`} description="Your college has not assigned a bus for this direction on the service date. Contact your transport office if you need help."/></Card>:<div className="grid gap-4 xl:grid-cols-[1fr_0.9fr]">
   <div className="space-y-4"><Card className="p-6 sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div className="flex items-start gap-4"><span className="grid h-12 w-12 shrink-0 place-items-center rounded-2xl bg-surface text-blue-800"><BusFront size={22} aria-hidden="true"/></span><div><p className="text-xs font-semibold uppercase tracking-[.14em] text-muted">Assigned bus</p><h2 className="mt-2 text-2xl font-semibold tracking-tight">{assignment.bus.name}</h2><p className="mt-1 text-sm text-muted">Bus {assignment.bus.code}</p></div></div><Badge variant={assignment.bus.status==='ACTIVE'?'success':'warning'}>{assignment.bus.status==='ACTIVE'?'Active':assignment.bus.status==='MAINTENANCE'?'In maintenance':'Inactive'}</Badge></div>{assignment.bus.status!=='ACTIVE'&&<div className="mt-6"><Alert variant="warning" title="Bus currently unavailable">Your official assignment remains in place. Contact your college transport office for guidance.</Alert></div>}<div className="mt-7 border-t border-line pt-5 text-sm text-muted">Valid from {assignment.validFrom}{assignment.validThrough?` through ${assignment.validThrough}`:' · no end date recorded'}</div></Card>
   <Card className="p-6 sm:p-8"><div className="flex items-center gap-3"><RouteIcon className="text-blue-800" size={20} aria-hidden="true"/><h2 className="text-lg font-semibold">Your route</h2></div><p className="mt-4 font-semibold">{assignment.route.name}</p><p className="mt-1 text-sm text-muted">Route {assignment.route.code}</p><div className="mt-6 grid gap-5 sm:grid-cols-2"><div><p className="text-xs font-semibold uppercase tracking-wide text-muted">Boarding</p><p className="mt-2 text-sm font-semibold">{assignment.boardingStop.name}</p></div><div><p className="text-xs font-semibold uppercase tracking-wide text-muted">Alighting</p><p className="mt-2 text-sm font-semibold">{assignment.alightingStop.name}</p></div></div></Card></div>
   <Card className="p-6 sm:p-8"><div className="flex items-center gap-3"><MapPin className="text-blue-800" size={20} aria-hidden="true"/><h2 className="text-lg font-semibold">Route stops</h2></div><p className="mt-2 text-sm text-muted">Stops are shown in the official route order.</p><ol className="mt-6 space-y-5">{assignment.route.stops.map(stop=><li key={stop.code} className="flex gap-3"><span className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-surface text-xs font-semibold text-muted">{stop.order}</span><div><p className="text-sm font-semibold">{stop.name}</p>{stop.code===assignment.boardingStop.code&&<p className="mt-1 text-xs text-blue-800">Your boarding stop</p>}{stop.code===assignment.alightingStop.code&&<p className="mt-1 text-xs text-blue-800">Your alighting stop</p>}</div></li>)}</ol></Card>
  </div>}</>}
 </>
}
