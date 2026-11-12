import { ApiError } from '../auth/authApi'
export type FeedbackItem={category:string;content:string;createdAt:string}
export type FeedbackPageData={feedback:FeedbackItem[];nextCursor:string|null}
export const categories:Record<string,string>={BUS_SERVICE:'Bus service',ROUTE_OR_STOP:'Route or stop',COMFORT:'Comfort',SAFETY_SUGGESTION:'Safety suggestion',OTHER:'Other'}
async function request<T>(path:string,options:RequestInit):Promise<T>{const r=await fetch(`/api/v1/students/me/feedback${path}`,{credentials:'same-origin',cache:'no-store',...options});if(!r.ok)throw new ApiError(r.status);return await r.json() as T}
export async function getFeedback(cursor:string|null,signal:AbortSignal):Promise<FeedbackPageData>{return request(cursor?`?cursor=${encodeURIComponent(cursor)}`:'',{signal})}
export async function submitFeedback(category:string,content:string,idempotencyKey:string,signal:AbortSignal):Promise<void>{const r=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal});if(!r.ok)throw new ApiError(r.status);const csrf=await r.json() as {headerName:string;token:string};await request('',{method:'POST',signal,headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token},body:JSON.stringify({category,content,idempotencyKey})})}
