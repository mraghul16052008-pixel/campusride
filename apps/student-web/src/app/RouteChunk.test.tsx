import { lazy, useContext } from 'react'
import { act, cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../features/auth/authContext'
import type { AuthState } from '../features/auth/authContext'
import { StaffGuard } from '../features/staff/StaffPages'
import { ProtectedRoute } from '../features/auth/ProtectedRoute'
import { RouteChunk } from './RouteChunk'

afterEach(() => { cleanup(); vi.restoreAllMocks() })
it('announces loading until the route module resolves', async () => {
 let resolve!: (value: {default: () => React.JSX.Element}) => void
 const Page = lazy(() => new Promise<{default: () => React.JSX.Element}>(r => { resolve = r }))
 render(<RouteChunk page={Page}/>)
 expect(screen.getByRole('status')).toHaveTextContent('Loading page')
 await act(async () => resolve({default: () => <h1>Loaded page</h1>}))
 expect(await screen.findByRole('heading', {name:'Loaded page'})).toBeInTheDocument()
 expect(screen.queryByRole('status')).not.toBeInTheDocument()
})
it('offers an explicit reload when a route module fails', async () => {
 const Page = lazy(() => Promise.reject(new Error('fictional failed chunk')))
 const reload = vi.fn()
 const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {})
 render(<RouteChunk page={Page} reload={reload}/>)
 expect(await screen.findByRole('alert')).toHaveTextContent('Unable to load this page')
 await userEvent.setup().click(screen.getByRole('button', {name:'Reload page'}))
 expect(reload).toHaveBeenCalledOnce()
 consoleError.mockRestore()
})
it('does not display a delayed staff page after the session ends', async () => {
 let resolve!: (value: {default: () => React.JSX.Element}) => void
 const Page = lazy(() => new Promise<{default: () => React.JSX.Element}>(r => { resolve = r }))
 const refresh = vi.fn().mockResolvedValue(undefined)
 const staff = {name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const}
 const auth: AuthState = {student:null,staff,loading:false,error:false,hadSession:true,refresh,login:vi.fn(),logout:vi.fn()}
 const view = (state: AuthState) => <AuthContext.Provider value={state}><MemoryRouter initialEntries={['/staff/private']}><Routes><Route element={<StaffGuard/>}><Route path="/staff/private" element={<RouteChunk page={Page}/>}/></Route><Route path="/staff/login" element={<h1>Staff sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>
 const rendered = render(view(auth))
 expect(screen.getByRole('status')).toHaveTextContent('Loading page')
 rendered.rerender(view({...auth,staff:null}))
 expect(await screen.findByRole('heading',{name:'Staff sign in'})).toBeInTheDocument()
 await act(async () => resolve({default: () => <h1>Private staff page</h1>}))
 expect(screen.queryByRole('heading',{name:'Private staff page'})).not.toBeInTheDocument()
})

it('does not reveal a delayed page after navigating to another route',async()=>{let resolve!:(value:{default:()=>React.JSX.Element})=>void;const Page=lazy(()=>new Promise<{default:()=>React.JSX.Element}>(r=>{resolve=r}));const user=userEvent.setup();render(<MemoryRouter initialEntries={['/slow']}><Link to="/other">Other page</Link><Routes><Route path="/slow" element={<RouteChunk page={Page}/>}/><Route path="/other" element={<h1>Other page loaded</h1>}/></Routes></MemoryRouter>);expect(screen.getByRole('status')).toBeInTheDocument();await user.click(screen.getByRole('link',{name:'Other page'}));expect(screen.getByRole('heading',{name:'Other page loaded'})).toBeInTheDocument();await act(async()=>resolve({default:()=> <h1>Obsolete page</h1>}));expect(screen.queryByRole('heading',{name:'Obsolete page'})).not.toBeInTheDocument()})
it('uses the current staff identity when a delayed module resolves',async()=>{let resolve!:(value:{default:()=>React.JSX.Element})=>void;const Page=lazy(()=>new Promise<{default:()=>React.JSX.Element}>(r=>{resolve=r}));const refresh=vi.fn().mockResolvedValue(undefined),staff={name:'Fictional staff',collegeName:'First college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const};const auth:AuthState={student:null,staff,loading:false,error:false,hadSession:true,refresh,login:vi.fn(),logout:vi.fn()};const Current=()=>{const state=useContext(AuthContext);return <h1>{state?.staff?.collegeName}</h1>};const view=(state:AuthState)=><AuthContext.Provider value={state}><RouteChunk page={Page}/></AuthContext.Provider>;const rendered=render(view(auth));rendered.rerender(view({...auth,staff:{...staff,collegeName:'Second college'}}));await act(async()=>resolve({default:Current}));expect(await screen.findByRole('heading',{name:'Second college'})).toBeInTheDocument();expect(screen.queryByText('First college')).not.toBeInTheDocument()})

it('does not request a staff feature module for an anonymous visitor',async()=>{const load=vi.fn(async()=>({default:()=> <h1>Private staff page</h1>}));const Page=lazy(load);const auth:AuthState={student:null,staff:null,loading:false,error:false,hadSession:false,refresh:vi.fn(),login:vi.fn(),logout:vi.fn()};render(<AuthContext.Provider value={auth}><MemoryRouter initialEntries={['/staff/private']}><Routes><Route element={<StaffGuard/>}><Route path="/staff/private" element={<RouteChunk page={Page}/>}/></Route><Route path="/staff/login" element={<h1>Staff sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>);expect(await screen.findByRole('heading',{name:'Staff sign in'})).toBeInTheDocument();expect(load).not.toHaveBeenCalled()})
it('does not request a student feature module for a staff-only session',async()=>{const load=vi.fn(async()=>({default:()=> <h1>Private student page</h1>}));const Page=lazy(load);const auth:AuthState={student:null,staff:{name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN'},loading:false,error:false,hadSession:true,refresh:vi.fn(),login:vi.fn(),logout:vi.fn()};render(<AuthContext.Provider value={auth}><MemoryRouter initialEntries={['/dashboard']}><Routes><Route element={<ProtectedRoute/>}><Route path="/dashboard" element={<RouteChunk page={Page}/>}/></Route><Route path="/login" element={<h1>Student sign in</h1>}/></Routes></MemoryRouter></AuthContext.Provider>);expect(await screen.findByRole('heading',{name:'Student sign in'})).toBeInTheDocument();expect(load).not.toHaveBeenCalled()})
it('loads the real staff account route behind the staff guard',async()=>{const {StaffAccountPage}=await import('./lazyPages');const staff={name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const};const auth:AuthState={student:null,staff,loading:false,error:false,hadSession:true,refresh:vi.fn(),login:vi.fn(),logout:vi.fn()};render(<AuthContext.Provider value={auth}><MemoryRouter initialEntries={['/staff/account']}><Routes><Route element={<StaffGuard/>}><Route path="/staff/account" element={<RouteChunk page={StaffAccountPage}/>}/></Route></Routes></MemoryRouter></AuthContext.Provider>);expect(await screen.findByRole('heading',{name:'Staff account & session'})).toBeInTheDocument()})
