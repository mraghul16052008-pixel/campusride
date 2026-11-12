import { ArrowRight, BusFront } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Card } from '../../shared/ui/Card'
import type { Assignment } from '../my-bus/myBusApi'
import { BusStatus, BusUnavailable } from './BusStatus'

type Props = { direction: 'morning' | 'evening'; assignment: Assignment | null }
export function AssignmentSummary({ direction, assignment }: Props) {
 const label = direction === 'morning' ? 'Morning · Inbound' : 'Evening · Outbound'
 return <Card className="flex h-full flex-col p-6 sm:p-7">
  <div className="flex items-center justify-between gap-3"><h3 className="text-sm font-semibold">{label}</h3>{assignment && <BusStatus status={assignment.bus.status}/>}</div>
  {assignment ? <>
   <div className="mt-6 flex items-start gap-3"><span className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-surface text-blue-800"><BusFront size={20} aria-hidden="true"/></span><div className="min-w-0"><p className="break-words text-lg font-semibold tracking-tight">{assignment.bus.name}</p><p className="mt-1 text-xs text-muted">Bus {assignment.bus.code}</p></div></div>
   <dl className="mt-6 grid gap-4 border-t border-line pt-5 text-sm"><div><dt className="text-xs text-muted">Route</dt><dd className="mt-1 break-words font-medium">{assignment.route.name} <span className="font-normal text-muted">· {assignment.route.code}</span></dd></div><div className="grid gap-4 sm:grid-cols-2"><div><dt className="text-xs text-muted">Boarding</dt><dd className="mt-1 break-words font-medium">{assignment.boardingStop.name}</dd></div><div><dt className="text-xs text-muted">Alighting</dt><dd className="mt-1 break-words font-medium">{assignment.alightingStop.name}</dd></div></div></dl>
   {assignment.bus.status !== 'ACTIVE' && <div className="mt-5"><BusUnavailable status={assignment.bus.status}/></div>}
  </> : <div className="my-7 flex-1"><p className="font-semibold">No {direction} assignment</p><p className="mt-2 text-sm leading-6 text-muted">Your college has not assigned a bus for this direction on the service date. Contact your transport office if you need help.</p></div>}
  <Link to="/my-bus" className="mt-6 inline-flex w-fit items-center gap-2 text-sm font-semibold text-blue-800 hover:underline">View My Bus <span className="sr-only">for {direction} assignment</span><ArrowRight size={16} aria-hidden="true"/></Link>
 </Card>
}
