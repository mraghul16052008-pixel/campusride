import { useEffect, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { Input } from '../../shared/ui/Input'
import { Alert } from '../../shared/ui/Alert'
import { ApiError, staffApi } from '../auth/authApi'
import { useAuth } from '../auth/authContext'

function Frame({title,children}:{title:string;children:ReactNode}) {return <><p className="text-xs font-semibold uppercase tracking-widest text-blue-800">CampusRide · College staff</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">{title}</h1><Card className="mt-8 p-6 sm:p-8">{children}</Card></>}
export function StaffPublicLayout(){return <div className="min-h-screen bg-surface text-ink"><a className="skip-link" href="#staff-content">Skip to main content</a><header className="border-b border-line bg-white px-6 py-5 font-semibold">CampusRide</header><main id="staff-content" tabIndex={-1} className="mx-auto max-w-xl px-6 py-20"><Outlet/></main></div>}
function errorText(e:unknown) {return e instanceof ApiError&&e.status===429?'Too many attempts. Please wait and try again.':e instanceof ApiError&&(e.status===400||e.status===401)?'Unable to continue with those details.':'Unable to connect. Please try again.'}
export function StaffLogin(){
 const auth=useAuth(),navigate=useNavigate(),location=useLocation();const [email,setEmail]=useState(''),[password,setPassword]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false)
 async function submit(e:FormEvent){e.preventDefault();setBusy(true);setError('');try{if(!auth.staffLogin)throw new Error();await auth.staffLogin(email,password);await navigate('/staff',{replace:true})}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return <Frame title="Staff sign in"><form onSubmit={submit} className="grid gap-5">{(location.state as {expired?:boolean}|null)?.expired&&<Alert title="Session ended">Please sign in again.</Alert>}{error&&<Alert variant="error" title="Sign in unsuccessful">{error}</Alert>}<Input label="Email address" type="email" autoComplete="username" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/><Input label="Password" type="password" autoComplete="current-password" required maxLength={1024} value={password} onChange={e=>setPassword(e.target.value)}/><Button type="submit" disabled={busy}>{busy?'Signing in…':'Sign in'}</Button><Link className="text-sm font-semibold text-blue-800 underline" to="/staff/forgot-password">Forgot password?</Link></form></Frame>
}
export function StaffForgot(){
 const [email,setEmail]=useState(''),[done,setDone]=useState(false),[busy,setBusy]=useState(false),[error,setError]=useState('')
 async function submit(e:FormEvent){e.preventDefault();setBusy(true);setError('');try{await staffApi.forgot(email);setDone(true)}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return <Frame title="Reset your password">{done?<Alert title="Check for instructions">If the account is eligible, recovery instructions have been sent.</Alert>:<form onSubmit={submit} className="grid gap-5">{error&&<Alert variant="error" title="Request unsuccessful">{error}</Alert>}<Input label="Email address" type="email" autoComplete="email" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/><Button type="submit" disabled={busy}>{busy?'Sending…':'Send recovery link'}</Button></form>}<Link to="/staff/login" className="mt-6 inline-block text-sm font-semibold text-blue-800 underline">Back to sign in</Link></Frame>
}
export function StaffPassword({kind}:{kind:'activate'|'reset'}){
 const [token]=useState(()=>new URLSearchParams(window.location.search).get('token')??'');const [password,setPassword]=useState(''),[confirm,setConfirm]=useState(''),[error,setError]=useState(''),[done,setDone]=useState(false),[busy,setBusy]=useState(false)
 useEffect(()=>{if(window.location.search)window.history.replaceState(window.history.state,'',window.location.pathname)},[])
 async function submit(e:FormEvent){e.preventDefault();if(password!==confirm){setError('Passwords do not match.');return}setBusy(true);setError('');try{await (kind==='activate'?staffApi.activate(token,password):staffApi.reset(token,password));setPassword('');setConfirm('');setDone(true)}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return <Frame title={kind==='activate'?'Activate staff account':'Choose a new password'}>{done?<><Alert variant="success" title="Password set">You can now sign in.</Alert><Link className="mt-5 inline-block text-blue-800 underline" to="/staff/login">Go to sign in</Link></>:<form onSubmit={submit} className="grid gap-5">{error&&<Alert variant="error" title="Unable to continue">{error}</Alert>}{!token&&<Alert variant="warning" title="Link required">Open a valid link from your message.</Alert>}<Input label="New password" type="password" autoComplete="new-password" required minLength={12} maxLength={1024} hint="Use at least 12 characters." value={password} onChange={e=>setPassword(e.target.value)}/><Input label="Confirm password" type="password" autoComplete="new-password" required minLength={12} maxLength={1024} value={confirm} onChange={e=>setConfirm(e.target.value)}/><Button type="submit" disabled={busy||!token}>{busy?'Saving…':'Set password'}</Button></form>}</Frame>
}
export function StaffGuard(){
 const {staff,student,loading,error,refresh,hadSession}=useAuth();const location=useLocation()
 useEffect(()=>{void Promise.resolve().then(refresh)},[location.pathname,refresh])
 if(loading)return <main className="p-8" role="status">Checking your session…</main>
 if(error)return <main className="p-8"><p>Unable to check your session.</p><Button onClick={()=>void refresh()}>Try again</Button></main>
 if(student)return <main className="p-8"><h1>Access denied</h1><p>Sign in with a college staff account to continue.</p><Link to="/staff/login">Staff sign in</Link></main>
 if(!staff)return <Navigate to="/staff/login" replace state={{expired:hadSession}}/>
 return <Outlet/>
}
export function StaffLanding(){
 const {staff,logout}=useAuth(),navigate=useNavigate();const [error,setError]=useState(false)
 async function signout(){try{await logout();await navigate('/staff/login',{replace:true})}catch{setError(true)}}
 if(!staff)return null
 return <div className="min-h-screen bg-white text-ink"><a href="#staff-main" className="skip-link">Skip to main content</a><header className="border-b border-line"><div className="mx-auto flex max-w-5xl items-center justify-between px-6 py-5"><span className="font-semibold">CampusRide</span><Button variant="secondary" onClick={()=>void signout()}>Sign out</Button></div></header><main id="staff-main" tabIndex={-1} className="mx-auto max-w-5xl px-6 py-16"><p className="text-sm font-medium text-blue-800">College staff</p><h1 className="mt-3 text-3xl font-semibold">Welcome, {staff.name}</h1><p className="mt-3 text-muted">{staff.collegeName} · Transport Admin</p><Card className="mt-8 p-6"><h2 className="font-semibold">College fleet</h2><p className="mt-2 text-sm text-muted">View and manage your college's recorded bus availability.</p><Link className="mt-4 inline-block text-sm font-semibold text-blue-800 underline" to="/staff/fleet">Open fleet</Link><Link className="ml-6 mt-4 inline-block text-sm font-semibold text-blue-800 underline" to="/staff/routes">Open routes</Link><Link className="ml-6 mt-4 inline-block text-sm font-semibold text-blue-800 underline" to="/staff/assignments">Open assignments</Link><Link className="ml-6 mt-4 inline-block text-sm font-semibold text-blue-800 underline" to="/staff/schedules">Open planned schedules</Link></Card>{error&&<Alert variant="error" title="Sign out unsuccessful">Please try again.</Alert>}</main></div>
}
