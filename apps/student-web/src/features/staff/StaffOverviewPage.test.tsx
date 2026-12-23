import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { StaffOverviewPage } from './StaffOverviewPage'
import { StaffAccountPage } from './StaffAccountPage'
const staff={name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const}
const auth=(more:Partial<AuthState>={}):AuthState=>({staff,student:null,loading:false,error:false,hadSession:true,refresh:vi.fn().mockResolvedValue(undefined),login:vi.fn(),logout:vi.fn().mockResolvedValue(undefined),...more})
const response=(value:unknown,status=200)=>({ok:status<400,status,json:async()=>value})
function mockFetch(handler?:(url:string)=>unknown){return vi.fn(async (url:string)=>{const special=handler?.(url);if(special!==undefined)return special; if(url.includes('/fleet/'))return response({items:[{id:'b',displayName:'Fictional bus',code:'BUS',capacity:20,status:'ACTIVE'}],nextCursor:'more'});if(url.includes('/routes'))return response({items:[{id:'r',name:'Fictional route',code:'RT',direction:'INBOUND',status:'ACTIVE'}],nextCursor:null});return response({items:[{id:url.includes('DRAFT')?'d':'p',routeName:url.includes('DRAFT')?'Draft route':'Published route',direction:'INBOUND',effectiveFrom:'2027-01-01',effectiveThrough:'2027-12-31'}],nextCursor:null})})}
function view(state=auth()){return <AuthContext.Provider value={state}><MemoryRouter><StaffOverviewPage/></MemoryRouter></AuthContext.Provider>}
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('shows authenticated previews, bounded requests and management actions without fabricated totals',async()=>{
 const fetcher=mockFetch();vi.stubGlobal('fetch',fetcher);render(view())
 expect(screen.getByRole('heading',{name:'Transport overview'})).toBeInTheDocument();expect(screen.getByText('Welcome, Fictional staff')).toBeInTheDocument();expect(screen.getByText('Fictional college · Transport Admin')).toBeInTheDocument()
 expect(await screen.findByRole('link',{name:'Fictional bus'})).toHaveAttribute('href','/staff/fleet/b');expect(screen.getByRole('link',{name:'Fictional route'})).toHaveAttribute('href','/staff/routes/r')
 expect(await screen.findByRole('link',{name:'Draft route'})).toHaveAttribute('href','/staff/schedules/d');expect(await screen.findByRole('link',{name:'Published route'})).toHaveAttribute('href','/staff/schedules/p')
 expect(screen.getByRole('link',{name:'Find assignments'})).toHaveAttribute('href','/staff/assignments');expect(screen.getByRole('link',{name:'Create schedule draft'})).toHaveAttribute('href','/staff/schedules/new')
 expect(fetcher).toHaveBeenCalledTimes(4);expect(fetcher.mock.calls.some(([u])=>u.includes('status=DRAFT'))).toBe(true);expect(fetcher.mock.calls.some(([u])=>u.includes('status=PUBLISHED'))).toBe(true)
 expect(screen.getByText(/first page of each list/)).toBeInTheDocument();expect(screen.queryByText(/recent|total/i)).not.toBeInTheDocument()
})
it('keeps independent loading and unavailable states while other sections remain useful',async()=>{
 let complete!:(value:unknown)=>void;const delayed=new Promise(resolve=>{complete=resolve})
 vi.stubGlobal('fetch',mockFetch(url=>url.includes('/fleet/')?delayed:url.includes('/routes')?response({code:'SECRET_BACKEND_ERROR'},503):undefined));render(view())
 expect(screen.getByText('Loading fleet preview…')).toBeInTheDocument();expect(await screen.findByText('Unable to load this preview.')).toBeInTheDocument();expect(await screen.findByRole('link',{name:'Draft route'})).toBeInTheDocument();expect(screen.queryByText('SECRET_BACKEND_ERROR')).not.toBeInTheDocument()
 await act(async()=>complete(response({items:[],nextCursor:null})));expect(await screen.findByText('No buses recorded yet.')).toBeInTheDocument()
})
it('retries only the failed preview and keeps the other links available', async()=>{
 let routeCalls=0
 const fetcher=mockFetch(url=>url.includes('/routes')&&++routeCalls===1?response({},503):undefined)
 vi.stubGlobal('fetch',fetcher);render(view())
 const routes=screen.getByRole('region',{name:'Route preview'})
 expect(await within(routes).findByText('Unable to load this preview.')).toBeInTheDocument()
 expect(await screen.findByRole('link',{name:'Published route'})).toBeInTheDocument()
 const retry=within(routes).getByRole('button',{name:'Retry route preview'})
 retry.focus();await userEvent.keyboard('{Enter}')
 expect(await within(routes).findByRole('link',{name:'Fictional route'})).toHaveAttribute('href','/staff/routes/r')
 expect(fetcher.mock.calls).toHaveLength(5)
})
it('shows distinct filtered empty schedule states',async()=>{vi.stubGlobal('fetch',mockFetch(url=>url.includes('/schedules')?response({items:[],nextCursor:null}):undefined));render(view());expect(await screen.findByText('No draft schedules found.')).toBeInTheDocument();expect(await screen.findByText('No published schedules found.')).toBeInTheDocument()})
it('hides all previews on authorization failure and revalidates the session',async()=>{
 const refresh=vi.fn().mockResolvedValue(undefined);vi.stubGlobal('fetch',mockFetch(url=>url.includes('/routes')?response({},403):undefined));render(view(auth({refresh})))
 expect(await screen.findByText(/Unable to confirm access to the overview/)).toBeInTheDocument();expect(screen.queryByText('Fictional bus')).not.toBeInTheDocument();expect(refresh).toHaveBeenCalledOnce()
})
it('does not refetch or reveal previews when session refresh returns a new staff object after a denial',async()=>{
 const refresh=vi.fn().mockResolvedValue(undefined),fetcher=mockFetch(url=>url.includes('/routes')?response({},403):undefined);vi.stubGlobal('fetch',fetcher)
 const r=render(view(auth({refresh})));expect(await screen.findByText(/Unable to confirm access to the overview/)).toBeInTheDocument();const requests=fetcher.mock.calls.length
 r.rerender(view(auth({refresh,staff:{...staff}})));await act(async()=>{});expect(fetcher).toHaveBeenCalledTimes(requests);expect(screen.queryByText('Fictional bus')).not.toBeInTheDocument();expect(refresh).toHaveBeenCalledOnce()
})
it('ignores delayed prior identity responses after account switch or sign-out',async()=>{
 let complete!:(value:unknown)=>void;const pending=new Promise(resolve=>{complete=resolve});let first=true
 vi.stubGlobal('fetch',mockFetch(url=>{if(url.includes('/fleet/')&&first){first=false;return pending}return undefined}))
 const old=auth();const r=render(view(old));r.rerender(view(auth({staff:{...staff,name:'Other staff',collegeName:'Other college'}})))
 expect(await screen.findByText('Welcome, Other staff')).toBeInTheDocument();await act(async()=>complete(response({items:[{id:'old',displayName:'Private old bus',code:'OLD',capacity:1,status:'ACTIVE'}],nextCursor:null})));expect(screen.queryByText('Private old bus')).not.toBeInTheDocument()
 r.rerender(view(auth({staff:null})));expect(screen.queryByText('Fictional bus')).not.toBeInTheDocument()
})
it('shows only authenticated read-only account identity and signs out',async()=>{
 const logout=vi.fn().mockResolvedValue(undefined);render(<AuthContext.Provider value={auth({logout})}><MemoryRouter initialEntries={['/staff/account']}><Routes><Route path="/staff/account" element={<StaffAccountPage/>}/><Route path="/staff/login" element={<h1>Staff sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>)
 expect(screen.getByText(/details are read-only/)).toBeInTheDocument();const list=screen.getByRole('heading',{name:'Account details'}).parentElement!;expect(within(list).getByText('Fictional staff')).toBeInTheDocument();expect(within(list).getByText('Fictional college')).toBeInTheDocument();expect(within(list).getByText('Transport Admin')).toBeInTheDocument();expect(screen.getByRole('link',{name:'Password recovery'})).toHaveAttribute('href','/staff/forgot-password')
 await userEvent.setup().click(screen.getByRole('button',{name:'Sign out'}));expect(logout).toHaveBeenCalledOnce();expect(await screen.findByRole('heading',{name:'Staff sign in'})).toBeInTheDocument()
})
