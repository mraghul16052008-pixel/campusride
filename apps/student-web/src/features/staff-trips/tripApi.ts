import type {FrozenStaffCommand} from '../auth/staffCommands'
import {useEffect,useState} from 'react'
import {useAuth} from '../auth/authContext'
import {useStaffCommands} from '../auth/staffCommands'
export type Page<T>={items:T[];nextCursor:string|null}
export type Personnel={id:string;code:string;displayName:string;duties:('DRIVER'|'CONDUCTOR')[];status:'ACTIVE'|'INACTIVE';managementVersion:number;createdAt:string}
export type RouteChoice={id:string;code:string;name:string;direction:'INBOUND'|'OUTBOUND'}
export type BusChoice={id:string;code:string;displayName:string;managementVersion:number}
export type Stop={routeStopId:string;stopId:string;order:number;code:string;name:string;time:string|null;instant:string|null}
export type Occurrence={material:{routeId:string;routeCode:string;routeName:string;direction:'INBOUND'|'OUTBOUND';serviceDate:string;timezone:string;scheduleId:string;exceptionId:string|null;resolution:'BASE'|'SPECIAL';stops:Stop[]};fingerprint:string;managementVersion:number;publicationEventId:string;publicationVersion:number;exception:Record<string,unknown>|null;departure:string;arrival:string;reservesResources:boolean}
export type Trip={id:string;state:'PLANNED'|'ACTIVE'|'COMPLETED'|'CANCELLED'|'ABORTED';busId:string;routeId:string;direction:'INBOUND'|'OUTBOUND';serviceDate:string;timezone:string;sourceScheduleId:string;sourcePublicationEventId:string;sourceExceptionId:string|null;sourceManagementVersion:number;sourceFingerprint:string;scheduledDeparture:string;scheduledArrival:string;startedAt:string|null;endedAt:string|null;driverId:string|null;conductorId:string|null;conductorChoice:'UNREVIEWED'|'ASSIGNED'|'NO_CONDUCTOR';managementVersion:number;sourceSnapshot:Occurrence;busSnapshot:{code:string;display_name:string};crewSnapshot:{driver:{display_name:string;code:string};conductor:{display_name:string;code:string}|null;conductorChoice:string;noConductorReason:string|null}|null;stops:{routeStopId:string;stopId:string;stopOrder:number;code:string;name:string;scheduledTime:string|null;scheduledInstant:string|null}[]}
export type Event={id:string;action:string;reason:string;actorId:string;decisionAt:string;previousVersion:number|null;resultingVersion:number;beforeSnapshot:Record<string,unknown>|null;afterSnapshot:Record<string,unknown>;validationSnapshot:Record<string,unknown>|null}
export type Receipt={tripId?:string;personnelId?:string;managementVersion:number;eventId:string;decisionAt:string;replay:boolean;state?:string}
export class TripError extends Error{status:number;code:string;constructor(status:number,code:string){super(code);this.status=status;this.code=code}}
const base='/api/v1/staff'
async function request<T>(path:string,signal:AbortSignal,options:RequestInit={}):Promise<T>{const r=await fetch(path,{credentials:'same-origin',cache:'no-store',signal,...options});if(!r.ok){const body=await r.json().catch(()=>({code:'OPERATIONS_UNAVAILABLE'})) as {code?:string};throw new TripError(r.status,body.code??'OPERATIONS_UNAVAILABLE')}return await r.json() as T}
function query(values:Record<string,string|null|undefined>){const p=new URLSearchParams();for(const [k,v] of Object.entries(values))if(v)p.set(k,v);return p.toString()}
async function post<T>(path:string,body:string,signal:AbortSignal,headers:Record<string,string>={}){
 const csrf=await request<{headerName:string;token:string}>('/api/v1/auth/csrf',signal)
 return request<T>(`${base}${path}`,signal,{
  method:'POST',headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token,...headers},body,
 })
}
export const tripApi={
 personnel:(values:Record<string,string|null>,signal:AbortSignal)=>request<Page<Personnel>>(`${base}/personnel?${query(values)}`,signal),
 person:(id:string,signal:AbortSignal)=>request<Personnel>(`${base}/personnel/${encodeURIComponent(id)}`,signal),
 trips:(values:Record<string,string|null>,signal:AbortSignal)=>request<Page<Trip>>(`${base}/trips?${query(values)}`,signal),
 trip:(id:string,signal:AbortSignal)=>request<Trip>(`${base}/trips/${encodeURIComponent(id)}`,signal),
 events:(kind:'personnel'|'trips',id:string,cursor:string|null,signal:AbortSignal)=>request<Page<Event>>(`${base}/${kind}/${encodeURIComponent(id)}/events?${query({cursor})}`,signal),
 routes:(cursor:string|null,signal:AbortSignal)=>request<Page<RouteChoice>>(`${base}/trips/choices?${query({kind:'routes',cursor})}`,signal),
 buses:(cursor:string|null,signal:AbortSignal)=>request<Page<BusChoice>>(`${base}/trips/choices?${query({kind:'buses',cursor})}`,signal),
 preview:(body:string,signal:AbortSignal)=>post<Occurrence>('/trips/preview',body,signal),
 command:(command:FrozenStaffCommand,signal:AbortSignal)=>post<Receipt>(command.path,command.body,signal,{
  'Idempotency-Key':command.key,
  'X-Expected-Staff-Session':command.binding,
 }),
}
export function useTripResource<T>(load:(signal:AbortSignal)=>Promise<T>,key:string,enabled=true){
 const {staff,refresh}=useAuth();const revision=useStaffCommands().snapshot();const [attempt,setAttempt]=useState(0),[state,setState]=useState<{identity:typeof staff;key:string;data:T|null;error:TripError|null}|null>(null)
 useEffect(()=>{if(!staff||!enabled)return;const abort=new AbortController();void load(abort.signal).then(data=>{if(!abort.signal.aborted)setState({identity:staff,key,data,error:null})}).catch((e:unknown)=>{if(abort.signal.aborted)return;if(e instanceof TripError&&(e.status===401||e.status===403)){void refresh();return}setState({identity:staff,key,data:null,error:e instanceof TripError?e:new TripError(503,'OPERATIONS_UNAVAILABLE')})});return()=>abort.abort()
 // The key includes every request parameter.
 // eslint-disable-next-line react-hooks/exhaustive-deps
 },[staff,refresh,key,attempt,enabled,revision]);const current=enabled&&!!staff&&state?.identity===staff&&state.key===key;return{data:current?state.data:null,error:current?state.error:null,busy:enabled&&!current,retry:()=>setAttempt(x=>x+1)}
}
export function tripMessage(error:unknown){const messages:Record<string,string>={SESSION_CONTEXT_CHANGED:'Your staff session changed. Review the current details before submitting again.',UNAUTHENTICATED:'Your session has ended. Sign in again.',NOT_FOUND:'This record is unavailable to your college.',STALE_MANAGEMENT_VERSION:'This record changed. Refresh and review the current details.',INVALID_REVIEW_REQUEST:'Check the required fields, versions and review reason.',RESOURCE_UNAVAILABLE:'A selected resource is no longer available. Refresh and review.',IDEMPOTENCY_KEY_REUSED:'This request key was used for different details. Refresh before a new review.',TIMEZONE_NOT_CONFIGURED:'The college timezone is not configured.',SOURCE_NOT_ELIGIBLE:'No eligible complete publication exists for this service.',SOURCE_CHANGED:'The reviewed source changed. Refresh and review it again.',LOCAL_TIME_NOT_UNIQUE:'A scheduled local time is ambiguous or does not exist.',INVALID_TRANSITION:'This action is no longer available for the recorded state.',SERVICE_DATE_OR_START_WINDOW:'The service date or start window no longer permits this action.',RESOURCE_TURNAROUND:'A resource is still in its turnaround period.',RESOURCE_CONFLICT:'A resource conflicts with another allocation.',REVIEW_CONFLICT:'The request conflicts with current records.',RETRYABLE_CONFLICT:'The result is uncertain. Retry the same request.',TIMEZONE_RULES_MISMATCH:'Timezone rules disagree. Contact your administrator before proceeding.',OPERATIONS_UNAVAILABLE:'The result could not be confirmed. Retry the same request.',INVALID_CURSOR:'This page cursor is invalid. Return to the first page.',INVALID_LIMIT:'The page size is invalid.',CSRF_INVALID:'The security token was rejected. Refresh your session.'};return error instanceof TripError?(messages[error.code]??'Unable to complete this request.'):messages.OPERATIONS_UNAVAILABLE}
