import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { AuthContext } from '../auth/authContext'
import type { AuthState } from '../auth/authContext'
import { StaffGuard, StaffLogin, StaffForgot, StaffPassword } from './StaffPages'
const auth=(overrides:Partial<AuthState>={}):AuthState=>({student:null,staff:null,loading:false,error:false,hadSession:false,refresh:vi.fn().mockResolvedValue(undefined),login:vi.fn(),staffLogin:vi.fn(),logout:vi.fn().mockResolvedValue(undefined),...overrides})
afterEach(()=>{cleanup();vi.unstubAllGlobals()})
it('denies an authenticated student at the staff route',async()=>{
 const student={name:'Student',email:'student@example.test',studentNumber:'1',collegeId:'one',role:'STUDENT'}
 render(<AuthContext.Provider value={auth({student})}><MemoryRouter initialEntries={['/staff']}><Routes><Route element={<StaffGuard/>}><Route path="/staff" element={<h1>Private staff page</h1>}/></Route></Routes></MemoryRouter></AuthContext.Provider>)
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

it('announces failed sign-in without exposing credentials',async()=>{const staffLogin=vi.fn().mockRejectedValue(new Error('offline'));render(<AuthContext.Provider value={auth({staffLogin})}><MemoryRouter><StaffLogin/></MemoryRouter></AuthContext.Provider>);const user=userEvent.setup();await user.type(screen.getByLabelText('Email address'),'staff@example.test');await user.type(screen.getByLabelText('Password'),'fictional password');await user.click(screen.getByRole('button',{name:'Sign in'}));expect(await screen.findByRole('alert')).toHaveTextContent('Sign in unsuccessful')})
it('associates a password mismatch with the confirmation field',async()=>{window.history.replaceState({},'', '/staff/reset-password?token=fictional');render(<MemoryRouter><StaffPassword kind="reset"/></MemoryRouter>);const user=userEvent.setup();await user.type(screen.getByLabelText('New password'),'fictional password one');await user.type(screen.getByLabelText('Confirm password'),'fictional password two');await user.click(screen.getByRole('button',{name:'Set password'}));expect(screen.getByRole('alert')).toHaveTextContent('Passwords do not match.');expect(screen.getByLabelText('Confirm password')).toHaveAccessibleDescription('Unable to continue Passwords do not match.');expect(screen.getByLabelText('Confirm password')).toHaveAttribute('aria-invalid','true');window.history.replaceState({},'', '/')})

it('gives session-check errors a page heading',()=>{render(<AuthContext.Provider value={auth({error:true})}><MemoryRouter><StaffGuard/></MemoryRouter></AuthContext.Provider>);expect(screen.getByRole('heading',{level:1,name:'Unable to check your session.'})).toBeInTheDocument();expect(screen.getByRole('button',{name:'Try again'})).toBeInTheDocument()})
