export type Student = {id:string;studentNumber:string;displayName:string;eligible:boolean}
export type Bus = {id:string;code:string;displayName:string;capacity:number}
export type Route = {id:string;code:string;name:string;direction:'INBOUND'|'OUTBOUND'|null}
export type Stop = {id:string;code:string;name:string;stopOrder:number}
export type Assignment = {lifecycleVersion:number;cancelledAt:string|null;serviceDate:string|null;timezone:string|null;successorId:string|null;predecessorId:string|null;busId:string;routeId:string;boardingRouteStopId:string;alightingRouteStopId:string;id:string;studentId:string;studentName:string;studentNumber:string;direction:string;assignmentStatus:'CURRENT'|'FUTURE'|'HISTORICAL'|'CANCELLED'|'UNKNOWN';validFrom:string;validThrough:string|null;busCode:string;busName:string;busStatus:string;routeCode:string;routeName:string;routeDirection:string|null;boardingStop:string;alightingStop:string;auditAt:string|null;actorName:string|null}
export type Page<T> = {items:T[];hasMore:boolean;nextCursor:string|null}
export type Draft = {studentId:string;direction:'INBOUND'|'OUTBOUND';busId:string;routeId:string;boardingRouteStopId:string;alightingRouteStopId:string;validFrom:string;validThrough:string|null}
export class AssignmentError extends Error {status:number;code:string;constructor(status:number,code:string){super('Assignment request failed');this.status=status;this.code=code}}
async function request<T>(path:string,options:RequestInit={}):Promise<T>{const response=await fetch(`/api/v1/staff/assignments${path}`,{credentials:'same-origin',cache:'no-store',...options});if(!response.ok){let code='UNAVAILABLE';try{code=((await response.json()) as {code?:string}).code??code}catch{/* safe fallback */}throw new AssignmentError(response.status,code)}return await response.json() as T}
const p=(cursor:string|null)=>`limit=25${cursor?`&cursor=${encodeURIComponent(cursor)}`:''}`
export const assignmentApi={
 students:(q:string,cursor:string|null,signal?:AbortSignal)=>request<Page<Student>>(`/students?q=${encodeURIComponent(q)}&${p(cursor)}`,{signal}),
 history:(id:string,cursor:string|null,signal?:AbortSignal)=>request<Page<Assignment>>(`/students/${encodeURIComponent(id)}/history?${p(cursor)}`,{signal}),
 detail:(id:string,signal?:AbortSignal)=>request<Assignment>(`/${encodeURIComponent(id)}`,{signal}),
 buses:(cursor:string|null,signal?:AbortSignal)=>request<Page<Bus>>(`/choices/buses?${p(cursor)}`,{signal}),
 routes:(dir:string,cursor:string|null,signal?:AbortSignal)=>request<Page<Route>>(`/choices/routes?direction=${encodeURIComponent(dir)}&${p(cursor)}`,{signal}),
 stops:(route:string,signal?:AbortSignal)=>request<Stop[]>(`/choices/routes/${encodeURIComponent(route)}/stops`,{signal}),
 create:async(body:Draft,key:string,signal?:AbortSignal)=>{const r=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal});if(!r.ok)throw new AssignmentError(r.status,'UNAUTHENTICATED');const token=await r.json() as {headerName:string;token:string};return request<{assignmentId:string}>('',{method:'POST',headers:{'Content-Type':'application/json',[token.headerName]:token.token,'Idempotency-Key':key},body:JSON.stringify(body),signal})},
}

export type LifecycleEvent={id:string;action:string;reason:string;decisionAt:string;actorName:string;previousVersion:number;resultingVersion:number;successorId:string|null;previousValidThrough:string|null;validThrough:string|null;originalValidFrom:string;cancelledAt:string|null}
export type LifecycleInput={expectedVersion:number;reason:string;confirmed:true;lastValidDate?:string;busId?:string;routeId?:string;boardingRouteStopId?:string;alightingRouteStopId?:string;validFrom?:string;validThrough?:string|null}
export async function changeAssignment(id:string,action:'closure'|'cancellation'|'replacement',body:LifecycleInput,key:string,signal?:AbortSignal){
 const csrf=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal});if(!csrf.ok)throw new AssignmentError(csrf.status,'UNAUTHENTICATED');const token=await csrf.json() as {headerName:string;token:string};
 return request<{assignmentId:string;successorId:string|null}>(`/${encodeURIComponent(id)}/${action}`,{method:'POST',headers:{'Content-Type':'application/json',[token.headerName]:token.token,'Idempotency-Key':key},body:JSON.stringify(body),signal})
}
export const assignmentEvents=(id:string,before:number|null,signal?:AbortSignal)=>request<{items:LifecycleEvent[];nextVersion:number|null}>(`/${encodeURIComponent(id)}/events${before?`?beforeVersion=${before}`:''}`,{signal})
