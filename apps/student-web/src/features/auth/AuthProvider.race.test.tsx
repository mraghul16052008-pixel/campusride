import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './authContext'
import {staffCommands} from './staffCommands'
import { ApiError, authApi, staffApi } from './authApi'

vi.mock('./authApi', () => ({
 ApiError: class extends Error { status: number; constructor(status: number) { super(); this.status = status } },
 authApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() },
 staffApi: { login: vi.fn() },
}))
const alice = { name: 'Alice', email: 'alice@example.test', collegeId: 'a', studentNumber: '1', role: 'STUDENT' }
const bob = { ...alice, name: 'Bob', email: 'bob@example.test', collegeId: 'b' }
const staff = {name:'Fictional staff',collegeName:'Fictional college',sessionBinding:'11111111-1111-4111-8111-111111111111',role:'TRANSPORT_ADMIN' as const}
function SessionControls() {
 const { student, staff, login, staffLogin, logout, refresh } = useAuth()
 return <><p>{student?.name ?? staff?.name ?? 'Signed out'}</p><button onClick={() => void login('fictional', 'fictional')}>Login</button><button onClick={() => void staffLogin?.('fictional','fictional')}>Staff login</button><button onClick={() => void logout()}>Logout</button><button onClick={() => void refresh()}>Refresh</button></>
}
afterEach(() => { cleanup(); vi.resetAllMocks(); vi.unstubAllGlobals() })
it('does not let an earlier session refresh replace a later sign-in or sign-out', async () => {
 let resolveOld: (value: typeof alice) => void = () => {}
 const old = new Promise<typeof alice>(resolve => { resolveOld = resolve })
 vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockReturnValueOnce(old)
 vi.mocked(authApi.login).mockResolvedValue(bob); vi.mocked(authApi.logout).mockResolvedValue()
 render(<AuthProvider><SessionControls/></AuthProvider>)
 expect(await screen.findByText('Alice')).toBeInTheDocument()
 await userEvent.click(screen.getByRole('button', { name: 'Refresh' }))
 await userEvent.click(screen.getByRole('button', { name: 'Login' }))
 expect(await screen.findByText('Bob')).toBeInTheDocument()
 await userEvent.click(screen.getByRole('button', { name: 'Logout' }))
 expect(screen.getByText('Signed out')).toBeInTheDocument()
 await act(async () => resolveOld(alice))
 expect(screen.getByText('Signed out')).toBeInTheDocument()
 expect(screen.queryByText('Alice')).not.toBeInTheDocument()
})
it('ignores an older overlapping refresh after a newer refresh completes',async()=>{
 let resolveOld!:(value:typeof alice)=>void;const old=new Promise<typeof alice>(resolve=>{resolveOld=resolve});vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockReturnValueOnce(old).mockResolvedValueOnce(bob)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Alice');await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await userEvent.click(screen.getByRole('button',{name:'Refresh'}));expect(await screen.findByText('Bob')).toBeInTheDocument();await act(async()=>resolveOld(alice));expect(screen.queryByText('Alice')).not.toBeInTheDocument()
})
it('hides old account information and revalidates after returning to a tab',async()=>{
 let resolve!:(value:typeof bob)=>void;const pending=new Promise<typeof bob>(r=>{resolve=r});vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockReturnValueOnce(pending);render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Alice');act(()=>{window.dispatchEvent(new Event('blur'));window.dispatchEvent(new Event('focus'))});expect(screen.queryByText('Alice')).not.toBeInTheDocument();await act(async()=>resolve(bob));expect(await screen.findByText('Bob')).toBeInTheDocument()
})
it('notifies another tab without sharing identity and hides private state on logout',async()=>{
 const channels: FakeChannel[]=[];const messages:unknown[]=[]
 class FakeChannel {onmessage:((e:{data:unknown})=>void)|null=null; constructor(){channels.push(this)} postMessage(data:unknown){messages.push(data);for(const other of channels)if(other!==this)other.onmessage?.({data})} close(){const index=channels.indexOf(this);if(index>=0)channels.splice(index,1)}}
 vi.stubGlobal('BroadcastChannel',FakeChannel);vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockResolvedValueOnce(alice).mockRejectedValue(new ApiError(401));vi.mocked(authApi.logout).mockResolvedValue()
 const first=render(<AuthProvider><SessionControls/></AuthProvider>);const second=render(<AuthProvider><SessionControls/></AuthProvider>);expect(await within(first.container).findByText('Alice')).toBeInTheDocument();expect(await within(second.container).findByText('Alice')).toBeInTheDocument();await userEvent.click(within(first.container).getByRole('button',{name:'Logout'}));expect(await within(second.container).findByText('Signed out')).toBeInTheDocument();expect(within(second.container).queryByText('Alice')).not.toBeInTheDocument();expect(messages).toEqual(['changed'])
})
it('announces successful logout even if a refresh starts while it is pending',async()=>{
 const messages:unknown[]=[];class FakeChannel {onmessage=null;postMessage(data:unknown){messages.push(data)}close(){}}
 vi.stubGlobal('BroadcastChannel',FakeChannel);let finish!:()=>void;const pending=new Promise<void>(resolve=>{finish=resolve});vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockResolvedValueOnce(alice).mockRejectedValue(new ApiError(401));vi.mocked(authApi.logout).mockReturnValueOnce(pending)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Alice');await userEvent.click(screen.getByRole('button',{name:'Logout'}));await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await act(async()=>finish());expect(messages).toEqual(['changed']);expect(await screen.findByText('Signed out')).toBeInTheDocument()
})
it('does not restore a delayed student response after switching to staff',async()=>{
 let resolveOld!:(value:typeof alice)=>void;const old=new Promise<typeof alice>(resolve=>{resolveOld=resolve})
 vi.mocked(authApi.me).mockResolvedValueOnce(alice).mockReturnValueOnce(old);vi.mocked(staffApi.login).mockResolvedValue(staff)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Alice');await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await userEvent.click(screen.getByRole('button',{name:'Staff login'}));expect(await screen.findByText('Fictional staff')).toBeInTheDocument();await act(async()=>resolveOld(alice));expect(screen.queryByText('Alice')).not.toBeInTheDocument()
})
it('clears a staff session in another tab after sign out',async()=>{
 const channels: FakeChannel[]=[]
 class FakeChannel {onmessage:((e:{data:unknown})=>void)|null=null; constructor(){channels.push(this)} postMessage(data:unknown){for(const other of channels)if(other!==this)other.onmessage?.({data})} close(){const i=channels.indexOf(this);if(i>=0)channels.splice(i,1)}}
 vi.stubGlobal('BroadcastChannel',FakeChannel);vi.mocked(authApi.me).mockResolvedValueOnce(staff).mockResolvedValueOnce(staff).mockRejectedValue(new ApiError(401));vi.mocked(authApi.logout).mockResolvedValue()
 const first=render(<AuthProvider><SessionControls/></AuthProvider>),second=render(<AuthProvider><SessionControls/></AuthProvider>);await within(first.container).findByText('Fictional staff');await within(second.container).findByText('Fictional staff');await userEvent.click(within(first.container).getByRole('button',{name:'Logout'}));expect(await within(second.container).findByText('Signed out')).toBeInTheDocument();expect(within(second.container).queryByText('Fictional staff')).not.toBeInTheDocument()
})
it('keeps protected routes gated until server logout finishes and ignores refresh during logout',async()=>{
 let finish!:()=>void;const pending=new Promise<void>(resolve=>{finish=resolve});vi.mocked(authApi.me).mockResolvedValue(staff);vi.mocked(authApi.logout).mockReturnValue(pending)
 function Guarded(){const {staff,loading,logout,refresh}=useAuth();return <><p>{loading?'Checking session':staff?'Protected staff content':'Signed out'}</p><button onClick={()=>void logout()}>Sign out</button><button onClick={()=>void refresh()}>Revalidate</button></>}
 render(<AuthProvider><Guarded/></AuthProvider>);await screen.findByText('Protected staff content');await userEvent.click(screen.getByRole('button',{name:'Sign out'}));expect(screen.getByText('Checking session')).toBeInTheDocument();await userEvent.click(screen.getByRole('button',{name:'Revalidate'}));expect(vi.mocked(authApi.me)).toHaveBeenCalledTimes(1);expect(screen.queryByText('Protected staff content')).not.toBeInTheDocument();await act(async()=>finish());expect(await screen.findByText('Signed out')).toBeInTheDocument()
})

function freeze(){return staffCommands.freeze({binding:staff.sessionBinding,path:'/personnel',key:'33333333-3333-4333-8333-333333333333',body:'{"code":"ORIGINAL","duties":["DRIVER"]}',title:'Original',description:'Original review'})}
it('retains a committed lost-response request through focus and visibility without resubmitting',async()=>{
 vi.mocked(authApi.me).mockResolvedValue(staff)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');let command:ReturnType<typeof freeze>;act(()=>{command=freeze()})
 act(()=>{window.dispatchEvent(new Event('blur'));window.dispatchEvent(new Event('focus'))});expect(staffCommands.current(staff.sessionBinding)).toBeNull();await screen.findByText('Fictional staff');expect(staffCommands.current(staff.sessionBinding)).toBe(command!)
 act(()=>document.dispatchEvent(new Event('visibilitychange')));await screen.findByText('Fictional staff');expect(staffCommands.current(staff.sessionBinding)).toBe(command!);expect(vi.mocked(staffApi.login)).not.toHaveBeenCalled()
})
it.each([401,403])('clears pending commands on rejected authentication %s',async status=>{
 vi.mocked(authApi.me).mockResolvedValueOnce(staff).mockRejectedValueOnce(new ApiError(status));render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');act(()=>{freeze()});await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await screen.findByText('Signed out');expect(staffCommands.current(staff.sessionBinding)).toBeNull()
})
it('quarantines on network error and restores only after a later matching authenticated response',async()=>{
 vi.mocked(authApi.me).mockResolvedValueOnce(staff).mockRejectedValueOnce(new TypeError('offline')).mockResolvedValueOnce(staff)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');let command:ReturnType<typeof freeze>;act(()=>{command=freeze()});await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await screen.findByText('Signed out');expect(staffCommands.current(staff.sessionBinding)).toBeNull();await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await screen.findByText('Fictional staff');expect(staffCommands.current(staff.sessionBinding)).toBe(command!)
})
it('clears on same-display-name replacement and ignores an older matching refresh',async()=>{
 let finish!:(s:typeof staff)=>void;const old=new Promise<typeof staff>(r=>{finish=r});vi.mocked(authApi.me).mockResolvedValueOnce(staff).mockReturnValueOnce(old).mockResolvedValueOnce({...staff,sessionBinding:'22222222-2222-4222-8222-222222222222'})
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');act(()=>{freeze()});await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await screen.findByText('Fictional staff');await act(async()=>finish(staff));expect(staffCommands.current(staff.sessionBinding)).toBeNull()
})
it('clears pending work immediately on explicit logout before the response arrives',async()=>{
 let finish!:()=>void;vi.mocked(authApi.me).mockResolvedValue(staff);vi.mocked(authApi.logout).mockReturnValue(new Promise<void>(r=>{finish=r}));render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');act(()=>{freeze()});await userEvent.click(screen.getByRole('button',{name:'Logout'}));expect(staffCommands.current(staff.sessionBinding)).toBeNull();await act(async()=>finish());expect(staffCommands.current(staff.sessionBinding)).toBeNull()
})
it.each([undefined,'malformed'])('fails closed and destroys pending work on missing/malformed staff binding %s',async binding=>{
 vi.mocked(authApi.me).mockResolvedValueOnce(staff).mockResolvedValueOnce({...staff,sessionBinding:binding} as typeof staff)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');act(()=>{freeze()});await userEvent.click(screen.getByRole('button',{name:'Refresh'}));await screen.findByText('Signed out');expect(staffCommands.current(staff.sessionBinding)).toBeNull();act(()=>staffCommands.reconcile(staff.sessionBinding));expect(staffCommands.current(staff.sessionBinding)).toBeNull()
})
it('destroys the staff command when a student replaces the staff session',async()=>{
 vi.mocked(authApi.me).mockResolvedValue(staff);vi.mocked(authApi.login).mockResolvedValue(alice)
 render(<AuthProvider><SessionControls/></AuthProvider>);await screen.findByText('Fictional staff');act(()=>{freeze()});await userEvent.click(screen.getByRole('button',{name:'Login'}));await screen.findByText('Alice');expect(staffCommands.current(staff.sessionBinding)).toBeNull()
})
