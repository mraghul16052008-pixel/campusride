import { ApiError } from '../auth/authApi'
export type Summary = { busName:string;busCode:string;busStatus:'ACTIVE'|'INACTIVE'|'MAINTENANCE';routeName:string }
export type Pass = { eligible:boolean;serviceDate:string;timezone:string;displayName:string|null;collegeName:string;inbound:Summary|null;outbound:Summary|null }
export type Credential = { credential:string;expiresAt:string;refreshAfter:string;serverTime:string }
export async function getPass(signal:AbortSignal):Promise<Pass> {
 const r=await fetch('/api/v1/students/me/pass',{credentials:'same-origin',cache:'no-store',signal})
 if(!r.ok) throw new ApiError(r.status)
 return await r.json() as Pass
}
export async function issueCredential(signal:AbortSignal):Promise<Credential> {
 const csrf=await fetch('/api/v1/auth/csrf',{credentials:'same-origin',cache:'no-store',signal})
 if(!csrf.ok) throw new ApiError(csrf.status)
 const data=await csrf.json() as {headerName:string;token:string}
 const r=await fetch('/api/v1/students/me/pass/credentials',{method:'POST',credentials:'same-origin',cache:'no-store',signal,headers:{[data.headerName]:data.token}})
 if(!r.ok) throw new ApiError(r.status)
 return await r.json() as Credential
}
