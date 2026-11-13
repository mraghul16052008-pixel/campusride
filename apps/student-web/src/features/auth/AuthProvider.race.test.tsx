import { act, cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthProvider } from './AuthProvider'
import { useAuth } from './authContext'
import { ApiError, authApi, staffApi } from './authApi'

vi.mock('./authApi', () => ({
 ApiError: class extends Error { status: number; constructor(status: number) { super(); this.status = status } },
 authApi: { me: vi.fn(), login: vi.fn(), logout: vi.fn() },
 staffApi: { login: vi.fn() },
}))
const alice = { name: 'Alice', email: 'alice@example.test', collegeId: 'a', studentNumber: '1', role: 'STUDENT' }
const bob = { ...alice, name: 'Bob', email: 'bob@example.test', collegeId: 'b' }
const staff = {name:'Fictional staff',collegeName:'Fictional college',role:'TRANSPORT_ADMIN' as const}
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
