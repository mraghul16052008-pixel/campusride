import { ApiError } from '../auth/authApi'
export type Summary={reference:string;category:string;approximateLossDate:string|null;createdAt:string;status:string}
export type Event={sequence:number;status:string;origin:string;createdAt:string}
export type Detail=Summary & {description:string;events:Event[]}
export type Page={reports:Summary[];nextCursor:string|null}
async function request<T>(path:string,options:RequestInit):Promise<T>{const response=await fetch(`/api/v1/students/me/lost-reports${path}`,{credentials:'same-origin',cache:'no-store',...options});if(!response.ok)throw new ApiError(response.status);return await response.json() as T}
export async function getReports(cursor:string|null,signal:AbortSignal):Promise<Page>{return request(cursor?`?cursor=${encodeURIComponent(cursor)}`:'',{signal})}
export async function getReport(reference:string,signal:AbortSignal):Promise<Detail>{return request(`/${encodeURIComponent(reference)}`,{signal})}
export async function submitReport(category:string,description:string,approximateLossDate:string|null,idempotencyKey:string,signal:AbortSignal):Promise<{reference:string;status:string}>{const response=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal});if(!response.ok)throw new ApiError(response.status);const csrf=await response.json() as {headerName:string;token:string};return request('',{method:'POST',signal,headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token},body:JSON.stringify({category,description,approximateLossDate,idempotencyKey})})}
export const categories:Record<string,string>={BAG_OR_CLOTHING:'Bag or clothing',ELECTRONICS:'Electronics',DOCUMENT_OR_CARD:'Document or card',KEYS:'Keys',OTHER:'Other'}
export const statuses:Record<string,string>={REPORTED:'Reported',UNDER_REVIEW:'Under review',FOUND:'Possible match',CLOSED:'Closed'}
