export type Direction = 'INBOUND'|'OUTBOUND'
export type Stop = {id:string;code:string;name:string;status:string;order:number}
export type StopChoice = {id:string;code:string;name:string;status:string;createdAt:string}
export type Route = {id:string;code:string;name:string;status:string;direction:Direction|null;createdAt:string;stops:Stop[]}
export type RouteRow = Omit<Route,'stops'>
export type RouteEvent = {id:string;occurredAt:string;actorStaffId:string;actorName:string;code:string;name:string;direction:Direction;stopsSnapshot:string}
export type Page<T> = {items:T[];nextCursor:string|null}
export type DraftStop = {existingStopId:string}|{newStop:{code:string;name:string}}
export class RouteError extends Error {status:number;code:string;constructor(status:number,code:string){super('Route request failed');this.status=status;this.code=code}}
async function request<T>(path:string,options:RequestInit={}):Promise<T>{const r=await fetch(`/api/v1/staff/routes${path}`,{credentials:'same-origin',cache:'no-store',...options});if(!r.ok){let code='UNAVAILABLE';try{const data=await r.json() as {code?:string};code=data.code??code}catch{/* safe fallback */}throw new RouteError(r.status,code)}return await r.json() as T}
async function create(body:{code:string;name:string;direction:Direction;stops:DraftStop[]},key:string){const csrf=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store'});if(!csrf.ok)throw new RouteError(csrf.status,'UNAUTHENTICATED');const t=await csrf.json() as {headerName:string;token:string};return request<Route>('',{method:'POST',headers:{'Content-Type':'application/json',[t.headerName]:t.token,'Idempotency-Key':key},body:JSON.stringify(body)})}
export const routeApi={list:(cursor:string|null,signal?:AbortSignal)=>request<Page<RouteRow>>(`?limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`,{signal}),stops:(cursor:string|null,signal?:AbortSignal)=>request<Page<StopChoice>>(`/stops?limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`,{signal}),detail:(id:string,signal?:AbortSignal)=>request<Route>(`/${encodeURIComponent(id)}`,{signal}),events:(id:string,cursor:string|null,signal?:AbortSignal)=>request<Page<RouteEvent>>(`/${encodeURIComponent(id)}/events?limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`,{signal}),create}
