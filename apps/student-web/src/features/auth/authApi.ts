export type Student = { name: string; email: string; studentNumber: string; collegeId: string; role: string }
export type Staff = { name: string; collegeName: string; role: 'TRANSPORT_ADMIN'; sessionBinding:string }
export class ApiError extends Error { status: number; constructor(status: number) { super('Request failed'); this.status = status } }
async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
 const response = await fetch(`/api/v1/auth${path}`, { credentials: 'same-origin', cache: 'no-store', ...options })
 if (!response.ok) throw new ApiError(response.status)
 if (response.status === 204) return undefined as T
 return await response.json() as T
}
async function post<T>(path: string, body?: unknown): Promise<T> {
 let csrf: { headerName: string; token: string }
 try { csrf = await request('/csrf') } catch (error) {
  if (!(error instanceof ApiError && error.status === 401)) throw error
  csrf = await request('/csrf')
 }
 return request<T>(path, { method: 'POST', headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token }, body: body === undefined ? undefined : JSON.stringify(body) })
}
export const authApi = {
 me: () => request<Student | Staff>('/session'),
 login: (email: string, password: string) => post<Student>('/login', { email, password }),
 logout: () => post<void>('/logout'),
 forgot: (email: string) => post<{message: string}>('/forgot-password', { email }),
 reset: (token: string, password: string) => post<{message: string}>('/reset-password', { token, password }),
 activate: (token: string, password: string) => post<{message: string}>('/activate', { token, password }),
}
async function staffPost<T>(path: string, body: unknown): Promise<T> {
 let csrf: {headerName: string; token: string}
 try { csrf = await request('/csrf') } catch (error) {
  if (!(error instanceof ApiError && error.status === 401)) throw error
  csrf = await request('/csrf')
 }
 const response = await fetch(`/api/v1/staff/auth${path}`, { method:'POST', credentials:'same-origin', cache:'no-store', headers:{'Content-Type':'application/json',[csrf.headerName]:csrf.token}, body:JSON.stringify(body) })
 if(!response.ok) throw new ApiError(response.status)
 return await response.json() as T
}
export const staffApi = {
 login:(email:string,password:string)=>staffPost<Staff>('/login',{email,password}),
 forgot:(email:string)=>staffPost<{message:string}>('/forgot-password',{email}),
 activate:(token:string,password:string)=>staffPost<{message:string}>('/activate',{token,password}),
 reset:(token:string,password:string)=>staffPost<{message:string}>('/reset-password',{token,password}),
}
