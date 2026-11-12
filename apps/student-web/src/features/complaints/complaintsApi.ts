import { ApiError } from '../auth/authApi'
export type Summary={reference:string;category:string;createdAt:string;status:string}
export type Event={sequence:number;eventType:string;status:string|null;message:string|null;origin:string;createdAt:string}
export type Detail=Summary & {description:string;events:Event[]}
export type Page={complaints:Summary[];nextCursor:string|null}
async function request<T>(path:string,options:RequestInit):Promise<T>{const r=await fetch(`/api/v1/students/me/complaints${path}`,{credentials:'same-origin',cache:'no-store',...options});if(!r.ok)throw new ApiError(r.status);return await r.json() as T}
export async function getComplaints(cursor:string|null,signal:AbortSignal):Promise<Page>{return request(cursor?`?cursor=${encodeURIComponent(cursor)}`:'',{signal})}
export async function getComplaint(reference:string,signal:AbortSignal):Promise<Detail>{return request(`/${encodeURIComponent(reference)}`,{signal})}
export async function submitComplaint(category:string,description:string,idempotencyKey:string,signal:AbortSignal):Promise<{reference:string;status:string}>{const r=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal});if(!r.ok)throw new ApiError(r.status);const csrf=await r.json() as {headerName:string;token:string};return request('',{method:'POST',signal,headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token},body:JSON.stringify({category,description,idempotencyKey})})}
export const categories:Record<string,string>={BUS_SERVICE:'Bus service',ROUTE_OR_STOP:'Route or stop',STAFF_CONDUCT:'Staff conduct',SAFETY:'Safety',OTHER:'Other'}
export const statuses:Record<string,string>={OPEN:'Open',IN_PROGRESS:'In progress',RESOLVED:'Resolved',CLOSED:'Closed'}
