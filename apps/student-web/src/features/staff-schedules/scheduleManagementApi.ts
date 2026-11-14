import {useEffect,useState} from 'react'
import {useAuth} from '../auth/authContext'
export type Stop={routeStopId:string;code:string;name:string;status:string;stopOrder:number;plannedTime?:string|null}
export type Schedule={id:string;routeId:string;routeCode:string;routeName:string;routeStatus:string;direction:'INBOUND'|'OUTBOUND';status:'DRAFT'|'PUBLISHED';managementVersion:number;managedByStaff:boolean;withdrawnAt?:string|null;successorId?:string|null;predecessorId?:string|null;effectiveFrom:string;effectiveThrough:string|null;timezone:string;serviceDate:string;applicability:string;weekdays:number[];stops:Stop[]}
export type Choice={id:string;code:string;name:string;direction:'INBOUND'|'OUTBOUND'}
export type Page<T>={items:T[];nextCursor:string|null}
export type Event={id:string;action:string;decisionAt:string;resultingVersion:number;reason:string|null;actorName:string;afterSnapshot:string;beforeSnapshot?:string|null;relatedScheduleId?:string|null}
export type Draft={effectiveFrom:string;effectiveThrough:string;weekdays:number[];stopTimes:{routeStopId:string;plannedTime:string}[]}
export class ScheduleError extends Error{status:number;code:string;constructor(status:number,code:string){super(code);this.status=status;this.code=code}}
const base='/api/v1/staff/schedules'
async function request<T>(path:string,signal:AbortSignal,options:RequestInit={}):Promise<T>{const r=await fetch(path,{credentials:'same-origin',cache:'no-store',signal,...options});if(!r.ok){const b=await r.json().catch(()=>({code:'UNAVAILABLE'})) as {code:string};throw new ScheduleError(r.status,b.code)}return await r.json() as T}
const query=(values:Record<string,string|null>)=>{const q=new URLSearchParams();for(const [k,v]of Object.entries(values))if(v)q.set(k,v);return q.toString()}
export const scheduleApi={
 list:(cursor:string|null,status:string,direction:string,routeId:string,signal:AbortSignal)=>request<Page<Schedule>>(`${base}?${query({cursor,status,direction,routeId})}`,signal),
 detail:(id:string,signal:AbortSignal)=>request<Schedule>(`${base}/${id}`,signal),
 events:(id:string,before:number|null,signal:AbortSignal)=>request<{items:Event[];nextVersion:number|null}>(`${base}/${id}/events${before===null?'':`?beforeVersion=${before}`}`,signal),
 routes:(cursor:string|null,signal:AbortSignal)=>request<Page<Choice>>(`${base}/choices/routes?${query({cursor})}`,signal),
 stops:(id:string,signal:AbortSignal)=>request<Stop[]>(`${base}/choices/routes/${id}/stops`,signal),
 change:async(id:string|null,action:'create'|'draft-update'|'publication'|'closure'|'withdrawal'|'supersession',body:unknown,key:string,signal:AbortSignal)=>{
  const csrf=await request<{headerName:string;token:string}>('/api/v1/auth/csrf',signal)
  return request<{scheduleId:string;managementVersion:number;replay:boolean}>(action==='create'?base:`${base}/${id}/${action}`,signal,{method:'POST',headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token,'Idempotency-Key':key},body:JSON.stringify(body)})
 },
}
export function useScheduleResource<T>(load:(signal:AbortSignal)=>Promise<T>,key:string,enabled=true){
 const {staff,refresh}=useAuth();const [attempt,setAttempt]=useState(0),[state,setState]=useState<{identity:typeof staff;key:string;data:T|null;error:ScheduleError|null}|null>(null)
 useEffect(()=>{if(!staff||!enabled)return;const abort=new AbortController();void load(abort.signal).then(data=>{if(!abort.signal.aborted)setState({identity:staff,key,data,error:null})}).catch((e:unknown)=>{if(abort.signal.aborted)return;if(e instanceof ScheduleError&&(e.status===401||e.status===403)){void refresh();return}setState({identity:staff,key,data:null,error:e instanceof ScheduleError?e:new ScheduleError(503,'UNAVAILABLE')})});return()=>abort.abort()
 // Request key explicitly includes all loading parameters.
 // eslint-disable-next-line react-hooks/exhaustive-deps
 },[staff,refresh,key,attempt,enabled]);const current=enabled&&!!staff&&state?.identity===staff&&state.key===key;return {data:current?state.data:null,error:current?state.error:null,busy:enabled&&!current,retry:()=>setAttempt(x=>x+1)}
}
export function scheduleError(e:unknown){if(e instanceof ScheduleError){const messages:Record<string,string>={STALE_SUCCESSOR:'The saved successor draft changed. Refresh and review both schedules again.',PUBLISHED_SPECIAL_CONFLICT:'A published SPECIAL exception belongs to this publication. It must remain within the original publication’s inclusive dates, even when a college closure masks it.',LIFECYCLE_NOT_ELIGIBLE:'This publication is no longer eligible for that change. Refresh its details.',LIFECYCLE_DATE_CONFLICT:'The college-local service date changed or the chosen boundary is no longer eligible. Refresh and review the inclusive dates.',INVALID_LIFECYCLE_INPUT:'Confirm the change and provide valid dates, versions and a printable reason between 3 and 500 characters.',STALE_SCHEDULE:'This schedule changed. Refresh its details before reviewing and submitting again.',SCHEDULE_OVERLAP:'Another published schedule already covers this route and direction during these dates.',ROUTE_OR_STOP_UNAVAILABLE:'The route or a stop is no longer available. Refresh and check the definition.',NOT_EDITABLE:'This record is no longer an editable managed draft.',INVALID_SCHEDULE:'Check the dates, service weekdays and increasing same-day stop times.',IDEMPOTENCY_KEY_REUSED:'This request differs from its earlier submission. Refresh before starting a new change.',RETRYABLE_CONFLICT:'Another operation is in progress. Retry this same request shortly.'};if(messages[e.code])return messages[e.code]}return 'Unable to confirm the result. Retry this same request or refresh details before starting another change.'}

export const weekdays=['Monday','Tuesday','Wednesday','Thursday','Friday','Saturday','Sunday']
