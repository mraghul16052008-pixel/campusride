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
import { Card } from '../../shared/ui/Card'
import { Skeleton } from '../../shared/ui/Skeleton'
import { Button } from '../../shared/ui/Button'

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
function Preview<T>({title, subtitle, data, busy, error, retry, empty, children, href, linkLabel}: {title:string;subtitle:string;data?:Page<T>;busy:boolean;error?:boolean;retry:()=>void;empty:string;children:(item:T)=>ReactNode;href:string;linkLabel:string}) {
 return <Card className="min-w-0 p-5 sm:p-6"><div className="flex flex-wrap items-start justify-between gap-3"><div><h2 className="text-lg font-semibold tracking-tight">{title}</h2><p className="mt-1 text-sm leading-6 text-slate-600">{subtitle}</p></div><Link to={href} className="inline-flex min-h-11 items-center gap-2 rounded-lg text-sm font-semibold text-blue-800 hover:underline">{linkLabel}<ArrowRight size={16} aria-hidden="true"/></Link></div>
  {busy && <div role="status" className="mt-5 text-sm text-slate-600">Loading {title.toLowerCase()}…<Skeleton className="mt-4 h-4 w-3/4"/><Skeleton className="mt-3 h-4 w-1/2"/></div>}
  {error && <div className="mt-5 rounded-xl bg-slate-50 p-4 text-sm" role="status"><p>Unable to load this preview.</p><Button variant="secondary" className="mt-3" onClick={retry}>Retry {title.toLowerCase()}</Button></div>}
  {data && (data.items.length===0 ? <p className="mt-5 text-sm text-slate-600">{empty}</p> : <ul className="mt-4 divide-y divide-slate-100">{data.items.slice(0,3).map(children)}</ul>)}
 </Card>
}
export function StaffOverviewPage() {
 const {staff,refresh}=useAuth()
 const [accessDenied,setAccessDenied]=useState(false)
 const denied=useRef(false)
 const onUnauthorized=useCallback(()=>{if(denied.current)return;denied.current=true;setAccessDenied(true);void refresh()},[refresh])
 const fleet=usePreview(staff,loadFleet,onUnauthorized,!accessDenied), routes=usePreview(staff,loadRoutes,onUnauthorized,!accessDenied), drafts=usePreview(staff,loadDrafts,onUnauthorized,!accessDenied), published=usePreview(staff,loadPublished,onUnauthorized,!accessDenied)
 if(!staff)return null
 if(accessDenied)return <p role="status">Unable to confirm access to the overview. Please sign out and sign in again.</p>
 return <><header className="mb-8"><p className="text-xs font-semibold uppercase tracking-wider text-blue-800">Transport administration</p><h1 className="mt-3 break-words text-3xl font-semibold tracking-tight sm:text-4xl">Welcome, {staff.name}</h1><p className="mt-3 break-words text-slate-600">{staff.collegeName} · Transport Admin</p><p className="mt-4 max-w-3xl text-sm leading-6 text-slate-600">Manage your college’s recorded fleet, routes, student assignments and planned schedules.</p></header>
 <section aria-labelledby="quick-actions" className="mb-10"><h2 id="quick-actions" className="text-lg font-semibold">Quick actions</h2><div className="mt-4 grid gap-3 sm:grid-cols-2 xl:grid-cols-4">{[{to:'/staff/fleet/new',label:'Register bus',icon:BusFront},{to:'/staff/routes/new',label:'Create route',icon:Route},{to:'/staff/assignments',label:'Find assignments',icon:UsersRound},{to:'/staff/schedules/new',label:'Create schedule draft',icon:CalendarDays}].map(({to,label,icon:Icon})=><Link key={to} to={to} className="flex min-h-16 items-center gap-3 rounded-card border border-line bg-white p-4 text-sm font-semibold hover:bg-slate-50"><span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-blue-50 text-blue-800"><Icon size={19} aria-hidden="true"/></span><span>{label}</span><ArrowRight className="ml-auto shrink-0 text-slate-500" size={16} aria-hidden="true"/></Link>)}</div></section>
 <section aria-labelledby="management-previews"><div className="mb-4"><h2 id="management-previews" className="text-xl font-semibold tracking-tight">Management previews</h2><p className="mt-2 text-sm text-slate-600">A few records from the first page of each list; open a list to see more.</p></div><div className="grid gap-4 xl:grid-cols-2">
 <Preview title="Fleet preview" subtitle="Recorded buses" {...fleet} empty="No buses recorded yet." href="/staff/fleet" linkLabel="View all buses">{bus=><li key={bus.id} className="flex min-w-0 flex-wrap items-center justify-between gap-3 py-3"><Link to={`/staff/fleet/${bus.id}`} className="min-w-0 break-words font-semibold text-blue-800 hover:underline">{bus.displayName}</Link><Badge>{bus.status==='ACTIVE'?'Active':bus.status==='INACTIVE'?'Inactive':'Maintenance'}</Badge><p className="w-full break-words text-sm text-slate-600">{bus.code} · {bus.capacity} seats</p></li>}</Preview>
 <Preview title="Route preview" subtitle="Recorded routes and stops" {...routes} empty="No routes recorded yet." href="/staff/routes" linkLabel="View all routes">{route=><li key={route.id} className="py-3"><Link to={`/staff/routes/${route.id}`} className="break-words font-semibold text-blue-800 hover:underline">{route.name}</Link><p className="mt-1 break-words text-sm text-slate-600">{route.code} · {route.direction==='INBOUND'?'Inbound':route.direction==='OUTBOUND'?'Outbound':'Direction not recorded'} · {route.status==='ACTIVE'?'Active':'Inactive'}</p></li>}</Preview>
 <Preview title="Draft schedules" subtitle="First page filtered to drafts" {...drafts} empty="No draft schedules found." href="/staff/schedules" linkLabel="View schedules">{schedule=><li key={schedule.id} className="py-3"><Link to={`/staff/schedules/${schedule.id}`} className="break-words font-semibold text-blue-800 hover:underline">{schedule.routeName}</Link><p className="mt-1 text-sm text-slate-600">{schedule.direction==='INBOUND'?'Inbound':'Outbound'} · {schedule.effectiveFrom} → {schedule.effectiveThrough??'Open end'}</p></li>}</Preview>
 <Preview title="Published schedules" subtitle="First page filtered to published plans" {...published} empty="No published schedules found." href="/staff/schedules" linkLabel="View schedules">{schedule=><li key={schedule.id} className="py-3"><Link to={`/staff/schedules/${schedule.id}`} className="break-words font-semibold text-blue-800 hover:underline">{schedule.routeName}</Link><p className="mt-1 text-sm text-slate-600">{schedule.direction==='INBOUND'?'Inbound':'Outbound'} · {schedule.effectiveFrom} → {schedule.effectiveThrough??'Open end'}{schedule.withdrawnAt?' · Withdrawn':''}</p></li>}</Preview>
 </div><p className="mt-4 text-sm leading-6 text-slate-600">A recorded route or published plan does not confirm that a bus or trip is operating.</p></section></>
}
