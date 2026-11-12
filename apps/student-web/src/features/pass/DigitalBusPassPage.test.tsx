import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { DigitalBusPassPage } from './DigitalBusPassPage'
const refresh=vi.fn(async()=>{})
const student={name:'Alice',email:'alice@example.test',studentNumber:'one',collegeId:'a',role:'STUDENT'}
const other={...student,name:'Bob',email:'bob@example.test',collegeId:'b'}
const auth=(value:AuthState['student']):AuthState=>({student:value,refresh,loading:false,error:false,hadSession:true,login:vi.fn(),logout:vi.fn()})
const summary={busName:'Fictional bus',busCode:'B1',busStatus:'ACTIVE',routeName:'Fictional route'}
const pass={eligible:true,serviceDate:'2026-11-12',timezone:'UTC',displayName:'Alice',collegeName:'Fictional College',inbound:summary,outbound:null}
const token='CR1.'+'x'.repeat(43)
const credentials={credential:token,serverTime:'2026-11-12T00:00:00Z',refreshAfter:'2026-11-12T00:00:45Z',expiresAt:'2026-11-12T00:01:00Z'}
const response=(body:unknown,status=200)=>new Response(JSON.stringify(body),{status})
const renderPass=(who:AuthState['student'])=><AuthContext.Provider value={auth(who)}><MemoryRouter><DigitalBusPassPage/></MemoryRouter></AuthContext.Provider>
afterEach(()=>{cleanup();vi.unstubAllGlobals();vi.restoreAllMocks();vi.clearAllMocks()})
it('shows locally rendered QR and assignment, and sends CSRF without putting token in visible markup',async()=>{
 const fetcher=vi.fn(async(url:string,options?:RequestInit)=>{
  if(url.endsWith('/pass'))return response(pass)
  if(url.endsWith('/csrf'))return response({headerName:'X-CSRF-TOKEN',token:'csrf-test'})
  expect(options?.method).toBe('POST');expect(new Headers(options?.headers).get('X-CSRF-TOKEN')).toBe('csrf-test');return response(credentials)
 })
 vi.stubGlobal('fetch',fetcher);const view=render(renderPass(student))
 expect(await screen.findByRole('img',{name:'Temporary digital bus pass QR credential'})).toBeInTheDocument()
 expect(screen.getByText('Alice')).toBeInTheDocument();expect(screen.getByText('Fictional College')).toBeInTheDocument();expect(screen.getByText('Fictional bus')).toBeInTheDocument()
 expect(screen.getByText('No current assignment')).toBeInTheDocument();expect(screen.getByText(/does not confirm boarding/)).toBeInTheDocument()
 expect(view.container.innerHTML.includes(token)).toBe(false);await waitFor(()=>expect(fetcher).toHaveBeenCalledTimes(4))
})
it('does not request credentials for a student without a current assignment',async()=>{
 const fetcher=vi.fn(async()=>response({...pass,eligible:false,inbound:null}));vi.stubGlobal('fetch',fetcher);render(renderPass(student))
 expect(await screen.findByRole('heading',{name:'No current assignment'})).toBeInTheDocument();expect(fetcher).toHaveBeenCalledTimes(1);expect(screen.queryByRole('img')).not.toBeInTheDocument()
})
it('keeps a maintenance assignment but warns about the unavailable vehicle',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.endsWith('/pass')?response({...pass,inbound:{...summary,busStatus:'MAINTENANCE'}}):url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}):response(credentials)))
 render(renderPass(student));expect(await screen.findByText(/Vehicle currently unavailable/)).toBeInTheDocument();expect(await screen.findByRole('img')).toBeInTheDocument()
})
it('hides expired QR after an offline refresh fails',async()=>{
 let now=1000;vi.spyOn(performance,'now').mockImplementation(()=>now);let issues=0
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.endsWith('/pass')?response(pass):url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}):++issues===1?response(credentials):Promise.reject(new Error('offline'))))
 render(renderPass(student));expect(await screen.findByRole('img')).toBeInTheDocument()
 const button=screen.getByRole('button',{name:'Refresh QR'});button.focus();await userEvent.keyboard('{Enter}')
 expect(await screen.findByText('Unable to refresh your QR')).toBeInTheDocument();now=62000
 act(()=>document.dispatchEvent(new Event('visibilitychange')))
 expect(screen.queryByRole('img')).not.toBeInTheDocument();expect(screen.getByText('Credential unavailable or expired')).toBeInTheDocument()
})
it('ignores an old credential response when the student changes or signs out',async()=>{
 let resolveOld:(value:Response)=>void=()=>{};const old=new Promise<Response>(resolve=>{resolveOld=resolve});let current='alice'
 vi.stubGlobal('fetch',vi.fn((url:string)=>{
  if(url.endsWith('/pass'))return Promise.resolve(response(current==='alice'?pass:{...pass,displayName:'Bob',collegeName:'Bob College'}))
  if(url.endsWith('/csrf'))return Promise.resolve(response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}))
  return current==='alice'?old:Promise.resolve(response({...credentials,credential:'CR1.'+'z'.repeat(43)}))
 }))
 const view=render(renderPass(student));await waitFor(()=>expect(screen.getByText('Alice')).toBeInTheDocument())
 current='bob';view.rerender(renderPass(other));expect(screen.queryByText('Alice')).not.toBeInTheDocument();expect(await screen.findByText('Bob College')).toBeInTheDocument()
 await act(async()=>resolveOld(response(credentials)));expect(screen.queryByText('Alice')).not.toBeInTheDocument()
 view.rerender(renderPass(null));expect(screen.queryByRole('img')).not.toBeInTheDocument();expect(screen.queryByText('Bob College')).not.toBeInTheDocument()
})
it('clears QR and requests a session refresh when credential issuance is rejected',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.endsWith('/pass')?response(pass):url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}):response({},401)))
 render(renderPass(student));await waitFor(()=>expect(refresh).toHaveBeenCalled());expect(screen.queryByRole('img')).not.toBeInTheDocument()
})

it('refreshes an active QR through a second CSRF-protected issuance',async()=>{
 let issues=0
 const fetcher=vi.fn(async(url:string)=>url.endsWith('/pass')?response(pass):url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}):response({...credentials,credential:'CR1.'+(++issues===1?'x':'z').repeat(43)}))
 vi.stubGlobal('fetch',fetcher);render(renderPass(student));expect(await screen.findByRole('img')).toBeInTheDocument()
 await userEvent.click(screen.getByRole('button',{name:'Refresh QR'}));await waitFor(()=>expect(issues).toBe(2));expect(screen.getByRole('img')).toBeInTheDocument()
})
it('rechecks pass details after issuance and hides the QR if the assignment ended',async()=>{
 let passes=0
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.endsWith('/pass')?response(++passes===1?pass:{...pass,eligible:false,inbound:null}):url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'csrf-test'}):response(credentials)))
 render(renderPass(student));expect(await screen.findByRole('heading',{name:'No current assignment'})).toBeInTheDocument()
 expect(screen.queryByRole('img')).not.toBeInTheDocument()
})
