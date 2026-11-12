import { ApiError } from '../auth/authApi'
export type Notice = { id:string;title:string;message:string;publishedAt:string;readAt:string|null }
export type NoticePage = { items:Notice[];nextCursor:string|null;unreadCount:number }
export async function getNotifications(cursor:string|null,signal:AbortSignal):Promise<NoticePage> {
 const query=cursor?`?cursor=${encodeURIComponent(cursor)}`:''
 const response=await fetch(`/api/v1/students/me/notifications${query}`,{credentials:'same-origin',cache:'no-store',signal})
 if(!response.ok) throw new ApiError(response.status)
 return await response.json() as NoticePage
}
export async function markNotificationRead(id:string,signal:AbortSignal):Promise<void> {
 const csrf=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal})
 if(!csrf.ok) throw new ApiError(csrf.status)
 const {headerName,token}=await csrf.json() as {headerName:string;token:string}
 const response=await fetch(`/api/v1/students/me/notifications/${encodeURIComponent(id)}/read`,{method:'POST',credentials:'same-origin',cache:'no-store',signal,headers:{[headerName]:token}})
 if(!response.ok) throw new ApiError(response.status)
}
