import { AccessMotionLink } from '../auth/AccessMotionLink'
import { AccountPassword } from '../auth/AccountPassword'
import { SignInFrame } from '../../layouts/SignInFrame'
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { PublicLayout } from '../../layouts/PublicLayout'
import { Button } from '../../shared/ui/Button'
import { Input } from '../../shared/ui/Input'
import { Alert } from '../../shared/ui/Alert'
import { ApiError, staffApi } from '../auth/authApi'
import { useAuth } from '../auth/authContext'

export function StaffPublicLayout(){return <PublicLayout mainId="staff-content" />}
function errorText(e:unknown) {return e instanceof ApiError&&e.status===429?'Too many attempts. Please wait and try again.':e instanceof ApiError&&(e.status===400||e.status===401)?'Unable to continue with those details.':'Unable to connect. Please try again.'}
export function StaffLogin(){
 const auth=useAuth(),navigate=useNavigate(),location=useLocation();const [email,setEmail]=useState(''),[password,setPassword]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false)
 async function submit(e:FormEvent){e.preventDefault();setBusy(true);setError('');try{if(!auth.staffLogin)throw new Error();await auth.staffLogin(email,password);await navigate('/staff',{replace:true})}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return (
  <SignInFrame portal="staff">
   <form onSubmit={submit} className="public-sign-in-form">
    {(location.state as {expired?:boolean}|null)?.expired&&<Alert title="Session ended">Please sign in again.</Alert>}
    {error&&<div role="alert"><Alert variant="error" title="Sign in unsuccessful">{error}</Alert></div>}
    <Input label="Email address" type="email" autoComplete="username" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/>
    <AccountPassword label="Password" autoComplete="current-password" required maxLength={1024} value={password} onChange={e=>setPassword(e.target.value)}/>
    <Button type="submit" disabled={busy}>{busy?'Signing in…':'Sign in'}</Button>
    <div className="flex flex-wrap justify-between gap-x-4"><AccessMotionLink className="public-recovery" to="/staff/forgot-password">Forgot password?</AccessMotionLink><AccessMotionLink className="public-recovery" to="/create-account?role=admin">Create account</AccessMotionLink></div>
   </form>
  </SignInFrame>
 )
}
export function StaffForgot(){
 const [email,setEmail]=useState(''),[done,setDone]=useState(false),[busy,setBusy]=useState(false),[error,setError]=useState('')
 async function submit(e:FormEvent){e.preventDefault();setBusy(true);setError('');try{await staffApi.forgot(email);setDone(true)}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return <SignInFrame portal="staff" title="Reset your password" description="Enter your Admin account email to request a recovery link.">{done?<div role="status"><Alert title="Check for instructions">If the account is eligible, recovery instructions have been sent.</Alert></div>:<form onSubmit={submit} className="public-sign-in-form">{error&&<div role="alert"><Alert variant="error" title="Request unsuccessful">{error}</Alert></div>}<Input label="Email address" type="email" autoComplete="email" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/><Button type="submit" disabled={busy}>{busy?'Sending…':'Send recovery link'}</Button></form>}<AccessMotionLink to="/staff/login" className="public-recovery mt-3" direction="back">Back to sign in</AccessMotionLink></SignInFrame>
}
export function StaffPassword({kind}:{kind:'activate'|'reset'}){
 const [token]=useState(()=>new URLSearchParams(window.location.search).get('token')??'');const [password,setPassword]=useState(''),[confirm,setConfirm]=useState(''),[error,setError]=useState(''),[done,setDone]=useState(false),[busy,setBusy]=useState(false)
 useEffect(()=>{if(window.location.search)window.history.replaceState(window.history.state,'',window.location.pathname)},[])
 async function submit(e:FormEvent){e.preventDefault();if(password!==confirm){setError('Passwords do not match.');return}setBusy(true);setError('');try{await (kind==='activate'?staffApi.activate(token,password):staffApi.reset(token,password));setPassword('');setConfirm('');setDone(true)}catch(err){setError(errorText(err))}finally{setBusy(false)}}
 return <SignInFrame portal="staff" title={kind==='activate'?'Activate your Admin account':'Choose a new password'} description="Set a password for your college-approved Admin account.">{done?<><div role="status"><Alert variant="success" title="Password set">You can now sign in.</Alert></div><AccessMotionLink className="public-recovery mt-3" to="/staff/login" direction="back">Go to sign in</AccessMotionLink></>:<form onSubmit={submit} className="public-sign-in-form">{error&&<div role="alert" id="staff-password-error"><Alert variant="error" title="Unable to continue">{error}</Alert></div>}{!token&&<Alert variant="warning" title="Link required">Open a valid link from your message.</Alert>}<AccountPassword label="New password" autoComplete="new-password" required minLength={12} maxLength={1024} hint="Use at least 12 characters." value={password} onChange={e=>setPassword(e.target.value)}/><AccountPassword label="Confirm password" aria-invalid={error==='Passwords do not match.'?true:undefined} aria-describedby={error==='Passwords do not match.'?'staff-password-error':undefined} autoComplete="new-password" required minLength={12} maxLength={1024} value={confirm} onChange={e=>setConfirm(e.target.value)}/><Button type="submit" disabled={busy||!token}>{busy?'Saving…':'Set password'}</Button></form>}</SignInFrame>
}
export function StaffGuard(){
 const {staff,student,loading,error,refresh,hadSession}=useAuth();const location=useLocation()
 useEffect(()=>{void Promise.resolve().then(refresh)},[location.pathname,refresh])
 if(loading)return <main className="p-8" role="status">Checking your session…</main>
 if(error)return <main className="p-8"><h1 className="text-xl font-semibold">Unable to check your session.</h1><Button onClick={()=>void refresh()}>Try again</Button></main>
 if(student)return <main className="p-8"><h1>Access denied</h1><p>Sign in with a college staff account to continue.</p><Link to="/staff/login">Staff sign in</Link></main>
 if(!staff)return <Navigate to="/staff/login" replace state={{expired:hadSession}}/>
 return <Outlet/>
}
