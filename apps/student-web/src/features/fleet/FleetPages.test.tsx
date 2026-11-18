import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { FleetListPage, FleetCreatePage, FleetDetailPage } from './FleetPages'
const staff={name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const}
const auth:AuthState={student:null,staff,loading:false,error:false,hadSession:true,refresh:vi.fn(),login:vi.fn(),logout:vi.fn()}
const bus={id:'f43de402-4dda-49e3-a815-b3fdaee9d2af',code:'BUS-1',displayName:'Fictional bus',capacity:40,status:'ACTIVE',version:0,createdAt:'2026-01-01T00:00:00Z'}
const response=(body:unknown,status=200)=>new Response(JSON.stringify(body),{status,headers:{'Content-Type':'application/json'}})
function show(path:string){return render(<AuthContext.Provider value={auth}><MemoryRouter initialEntries={[path]}><Routes><Route path="/staff/fleet" element={<FleetListPage/>}/><Route path="/staff/fleet/new" element={<FleetCreatePage/>}/><Route path="/staff/fleet/:busId" element={<FleetDetailPage/>}/></Routes></MemoryRouter></AuthContext.Provider>)}
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('shows a tenant-scoped fleet and links to recorded bus details',async()=>{
 vi.stubGlobal('fetch',vi.fn(async()=>response({items:[bus],nextCursor:null})));show('/staff/fleet')
 expect(await screen.findByRole('link',{name:/Fictional bus/})).toHaveAttribute('href',`/staff/fleet/${bus.id}`)
 expect(screen.getByText(/40 seats/)).toBeInTheDocument()
})
it('submits a new bus with a CSRF token and idempotency key',async()=>{
 const fetcher=vi.fn(async(url:string,options?:RequestInit)=>url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'fictional'}):options?.method==='POST'?response(bus,201):response({items:[],nextCursor:null}))
 vi.stubGlobal('fetch',fetcher);show('/staff/fleet/new');const user=userEvent.setup()
 await user.type(screen.getByLabelText('Fleet code'),'BUS-1');await user.type(screen.getByLabelText('Display name'),'Fictional bus');await user.type(screen.getByLabelText('Seating capacity'),'40');await user.click(screen.getByRole('button',{name:'Register bus'}))
 const post=fetcher.mock.calls.find(([,options])=>options?.method==='POST');expect(post).toBeDefined();expect(new Headers(post![1]?.headers).get('X-CSRF-TOKEN')).toBe('fictional');expect(new Headers(post![1]?.headers).get('Idempotency-Key')).toBeTruthy()
})
it('preserves the reason after a stale status conflict',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string,options?:RequestInit)=>url.endsWith('/csrf')?response({headerName:'X-CSRF-TOKEN',token:'fictional'}):options?.method==='POST'?response({code:'STALE_BUS_VERSION'},409):url.includes('/events')?response({items:[],nextCursor:null}):response(bus)))
 show(`/staff/fleet/${bus.id}`);const user=userEvent.setup();await user.click(await screen.findByRole('button',{name:'Change availability'}));const dialog=screen.getByRole('dialog');await user.type(within(dialog).getByLabelText('Reason'),'Routine inspection');await user.click(within(dialog).getByRole('button',{name:'Confirm change'}));expect(await within(dialog).findByText(/This bus changed/)).toBeInTheDocument();expect(within(dialog).getByLabelText('Reason')).toHaveValue('Routine inspection');expect(within(dialog).getByRole('button',{name:'Reload current status'})).toBeInTheDocument()
})
it('hides an old staff identity and ignores its delayed fleet response',async()=>{
 let resolveOld!:(response:Response)=>void;const old=new Promise<Response>(resolve=>{resolveOld=resolve});const second={...bus,id:'second',displayName:'Second college bus'}
 vi.stubGlobal('fetch',vi.fn().mockReturnValueOnce(old).mockResolvedValue(response({items:[second],nextCursor:null})))
 const view=(state:AuthState)=><AuthContext.Provider value={state}><MemoryRouter><FleetListPage/></MemoryRouter></AuthContext.Provider>
 const rendered=render(view(auth));rendered.rerender(view({...auth,staff:{...staff,collegeName:'Other fictional college'}}))
 expect(await screen.findByText('Second college bus')).toBeInTheDocument();await act(async()=>resolveOld(response({items:[bus],nextCursor:null})))
 expect(screen.queryByText('Fictional bus')).not.toBeInTheDocument();expect(screen.getByText('Second college bus')).toBeInTheDocument()
})
it('shows semantic fleet columns and follows visited pagination cursors',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>response(url.includes('cursor=')?{items:[{...bus,id:'second',displayName:'Second bus'}],nextCursor:null}:{items:[bus],nextCursor:'next'})));show('/staff/fleet');const user=userEvent.setup();expect(await screen.findByRole('columnheader',{name:'Recorded availability'})).toBeInTheDocument();expect(await screen.findByRole('link',{name:'Fictional bus'})).toBeInTheDocument();await user.click(screen.getByRole('button',{name:'Next'}));expect(await screen.findByRole('link',{name:'Second bus'})).toBeInTheDocument();await user.click(screen.getByRole('button',{name:'Previous'}));expect(await screen.findByRole('link',{name:'Fictional bus'})).toBeInTheDocument()
})
it('restores focus after dismissing the availability dialog',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.includes('/events')?response({items:[],nextCursor:null}):response(bus)));show(`/staff/fleet/${bus.id}`);const user=userEvent.setup();const trigger=await screen.findByRole('button',{name:'Change availability'});trigger.focus();await user.keyboard('{Enter}');expect(screen.getByRole('dialog',{name:'Change availability'})).toBeInTheDocument();await user.keyboard('{Escape}');expect(trigger).toHaveFocus()
})
