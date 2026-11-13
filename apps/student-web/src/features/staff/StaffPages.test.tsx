import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { StaffGuard, StaffLanding, StaffLogin, StaffForgot } from './StaffPages'
const staff = {name:'Fictional staff',collegeName:'Fictional college',role:'TRANSPORT_ADMIN' as const}
const auth=(overrides:Partial<AuthState>={}):AuthState=>({student:null,staff:null,loading:false,error:false,hadSession:false,refresh:vi.fn().mockResolvedValue(undefined),login:vi.fn(),staffLogin:vi.fn(),logout:vi.fn().mockResolvedValue(undefined),...overrides})
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('shows staff identity and the unavailable state without student navigation',()=>{
 render(<AuthContext.Provider value={auth({staff})}><MemoryRouter><StaffLanding/></MemoryRouter></AuthContext.Provider>)
 expect(screen.getByRole('heading',{name:'Welcome, Fictional staff'})).toBeInTheDocument()
 expect(screen.getByText(/Fictional college · Transport Admin/)).toBeInTheDocument()
 expect(screen.getByRole('link',{name:'Open fleet'})).toHaveAttribute('href','/staff/fleet')
 expect(screen.queryByRole('link',{name:/dashboard/i})).not.toBeInTheDocument()
})
it('denies an authenticated student at the staff route',async()=>{
 const student={name:'Student',email:'student@example.test',studentNumber:'1',collegeId:'one',role:'STUDENT'}
 render(<AuthContext.Provider value={auth({student})}><MemoryRouter initialEntries={['/staff']}><Routes><Route element={<StaffGuard/>}><Route path="/staff" element={<StaffLanding/>}/></Route></Routes></MemoryRouter></AuthContext.Provider>)
 expect(await screen.findByRole('heading',{name:'Access denied'})).toBeInTheDocument()
})
it('submits credentials through the staff login action',async()=>{
 const staffLogin=vi.fn().mockResolvedValue(undefined);render(<AuthContext.Provider value={auth({staffLogin})}><MemoryRouter><StaffLogin/></MemoryRouter></AuthContext.Provider>)
 const user=userEvent.setup();await user.type(screen.getByLabelText('Email address'),'staff@example.test');await user.type(screen.getByLabelText('Password'),'fictional password');await user.click(screen.getByRole('button',{name:'Sign in'}))
 expect(staffLogin).toHaveBeenCalledWith('staff@example.test','fictional password')
})
it('shows a generic recovery response',async()=>{
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>({ok:true,status:200,json:async()=>url.endsWith('/csrf')?{headerName:'X-CSRF-TOKEN',token:'example'}:{message:'sent'}})))
 render(<MemoryRouter><StaffForgot/></MemoryRouter>);const user=userEvent.setup();await user.type(screen.getByLabelText('Email address'),'staff@example.test');await user.click(screen.getByRole('button',{name:'Send recovery link'}))
 expect(await screen.findByText(/If the account is eligible/)).toBeInTheDocument()
})
