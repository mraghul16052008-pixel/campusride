export type BusStatus = 'ACTIVE' | 'INACTIVE' | 'MAINTENANCE'
export type Bus = {id:string;code:string;displayName:string;capacity:number;status:BusStatus;version:number;createdAt:string}
export type FleetEvent = {id:string;action:string;occurredAt:string;actorStaffId:string;actorName:string;oldStatus:BusStatus|null;newStatus:BusStatus;reason:string|null;codeSnapshot:string|null;nameSnapshot:string|null;capacitySnapshot:number|null}
export type Page<T> = {items:T[];nextCursor:string|null}
export class FleetError extends Error {status:number;code:string;constructor(status:number,code:string){super('Fleet request failed');this.status=status;this.code=code}}
async function request<T>(path:string,options:RequestInit={}):Promise<T>{
 const response=await fetch(`/api/v1/staff/fleet/buses${path}`,{credentials:'same-origin',cache:'no-store',...options})
 if(!response.ok){let code='UNAVAILABLE';try{const data=await response.json() as {code?:string};code=data.code??code}catch{/* safe fallback */}throw new FleetError(response.status,code)}
 return await response.json() as T
}
async function post<T>(path:string,body:unknown,key?:string):Promise<T>{
 const csrfResponse=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store'})
 if(!csrfResponse.ok)throw new FleetError(csrfResponse.status,'UNAUTHENTICATED')
 const csrf=await csrfResponse.json() as {headerName:string;token:string}
 return request(path,{method:'POST',headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token,...(key?{'Idempotency-Key':key}:{})},body:JSON.stringify(body)})
}
export const fleetApi={
 list:(cursor:string|null,signal?:AbortSignal)=>request<Page<Bus>>(`?limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`,{signal}),
 detail:(id:string,signal?:AbortSignal)=>request<Bus>(`/${encodeURIComponent(id)}`,{signal}),
 events:(id:string,cursor:string|null,signal?:AbortSignal)=>request<Page<FleetEvent>>(`/${encodeURIComponent(id)}/events?limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`,{signal}),
 create:(body:{code:string;displayName:string;capacity:number},key:string)=>post<Bus>('',body,key),
 status:(id:string,body:{status:BusStatus;reason:string;expectedVersion:number})=>post<Bus>(`/${encodeURIComponent(id)}/status`,body),
}
