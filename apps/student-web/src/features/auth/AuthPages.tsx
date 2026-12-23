import { AccessMotionLink } from './AccessMotionLink'
import { AccountPassword } from './AccountPassword'
import { RolePickerSheet } from './RolePickerSheet'
import { SignInFrame } from '../../layouts/SignInFrame'
import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { Button } from '../../shared/ui/Button'
import { Input } from '../../shared/ui/Input'
import { Alert } from '../../shared/ui/Alert'
import { ApiError, authApi, staffApi } from './authApi'
import { accessRoles, readAccessRole, type AccessRole } from './accessRoles'
import { useAuth } from './authContext'
function message(e: unknown) { if (e instanceof ApiError && e.status === 429) return 'Too many attempts. Please wait a minute and try again.'; if (e instanceof ApiError && e.status === 401) return 'Unable to sign in with those details.'; if (e instanceof ApiError && e.status === 400) return 'This link is invalid or expired, or the password is not valid.'; return 'Something went wrong. Please check your connection and try again.' }
export function LoginPage() {
 const [email,setEmail]=useState(''); const [password,setPassword]=useState(''); const [error,setError]=useState(''); const [busy,setBusy]=useState(false); const auth=useAuth(); const navigate=useNavigate(); const location=useLocation()
 async function submit(e:FormEvent) { e.preventDefault();setBusy(true);setError('');try { await auth.login(email,password); const from=(location.state as {from?:unknown}|null)?.from; const dest=typeof from==='string' && from.startsWith('/') && !from.startsWith('//') ? from : '/dashboard'; await navigate(dest,{replace:true}) } catch(err) { setError(message(err)) } finally {setBusy(false)} }
 return (
  <SignInFrame portal="student">
   <form onSubmit={submit} className="public-sign-in-form">
    {(location.state as {expired?:boolean}|null)?.expired && <Alert title="Session ended">Please sign in again to continue.</Alert>}
    {error && <div role="alert"><Alert variant="error" title="Sign in unsuccessful">{error}</Alert></div>}
    <Input label="Email address" type="email" autoComplete="username" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/>
    <AccountPassword label="Password" autoComplete="current-password" required maxLength={1024} value={password} onChange={e=>setPassword(e.target.value)}/>
    <Button type="submit" disabled={busy}>{busy?'Signing in…':'Sign in'}</Button>
    <div className="flex flex-wrap justify-between gap-x-4"><AccessMotionLink className="public-recovery" to="/forgot-password">Forgot password?</AccessMotionLink><AccessMotionLink className="public-recovery" to="/create-account">Create account</AccessMotionLink></div>
   </form>
  </SignInFrame>
 )
}
function readInvite(value: string, activationPath: string) {
 const input = value.trim()
 const code = /^[A-Za-z0-9_-]{43}$/
 if (code.test(input)) return input
 try {
  const url = new URL(input)
  const keys = url.searchParams.getAll('token')
  const localHost = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
  const localPage = ['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)
  const allowedOrigin = url.protocol === 'https:' || (url.protocol === 'http:' && localHost && localPage)
  return allowedOrigin && !url.username && !url.password &&
   url.pathname === activationPath && keys.length === 1 && code.test(keys[0]) ? keys[0] : null
 } catch { return null }
}

export function CreateAccountPage() {
 const { search } = useLocation()
 const [portal, setPortal] = useState<AccessRole>(() => readAccessRole(new URLSearchParams(search).get('role')))
 const [invite, setInvite] = useState('')
 const [password, setPassword] = useState('')
 const [confirm, setConfirm] = useState('')
 const [error, setError] = useState('')
 const [busy, setBusy] = useState(false)
 const [done, setDone] = useState(false)
 const login = accessRoles[portal].login
 const available = portal === 'student' || portal === 'admin'
 async function submit(event: FormEvent) {
  event.preventDefault()
  if (busy || done || !available) return
  const token = readInvite(invite, accessRoles[portal].activate)
  if (!token) { setError('Enter a valid college invite code or activation link for this account.'); return }
  if (password !== confirm) { setError('Passwords do not match.'); return }
  setError('')
  setBusy(true)
  try {
   await (portal === 'student' ? authApi.activate(token, password) : staffApi.activate(token, password))
   setInvite(''); setPassword(''); setConfirm(''); setDone(true)
  } catch (err) { setError(message(err)) }
  finally { setBusy(false) }
 }
 return <SignInFrame portal={portal === 'admin' ? 'staff' : portal} title="Create account" description="Use the invite your college issued for your role.">
  {done ? <>
   <Alert variant="success" title="Account ready">You can now sign in with your college account.</Alert>
   <AccessMotionLink to={login} className="public-recovery mt-3" direction="back">Go to sign in</AccessMotionLink>
  </> : <form onSubmit={submit} className="public-sign-in-form">
   {error && <div role="alert"><Alert variant="error" title="Unable to create account">{error}</Alert></div>}
   <RolePickerSheet role={portal} disabled={busy} onChange={role => {
     setPortal(role)
     setInvite(''); setPassword(''); setConfirm(''); setError('')
   }} />
   {!available && <Alert title="Account activation unavailable">Contact your college transport office for help.</Alert>}
   <Input disabled={!available} label="College invite" autoComplete="off" spellCheck={false} autoCapitalize="none" type="password" required maxLength={2048} value={invite} onChange={event => setInvite(event.target.value)} hint="Paste your invite code or activation link."/>
   <AccountPassword disabled={!available} key={portal + "-new"} label="New password" autoComplete="new-password" minLength={12} maxLength={1024} required value={password} onChange={event => setPassword(event.target.value)} hint="Use at least 12 characters."/>
   <AccountPassword disabled={!available} key={portal + "-confirm"} label="Confirm password" autoComplete="new-password" minLength={12} maxLength={1024} required value={confirm} onChange={event => setConfirm(event.target.value)}/>
   <Button type="submit" disabled={busy || !available}>{busy ? 'Setting up…' : 'Create account'}</Button>
   <p className="text-sm leading-6 text-muted">No invite? Contact your college transport office.</p>
   <AccessMotionLink to={login} className="public-recovery" direction="back">Back to sign in</AccessMotionLink>
  </form>}
 </SignInFrame>
}
export function ForgotPasswordPage() {
 const [email,setEmail]=useState('');const [done,setDone]=useState(false);const [error,setError]=useState('');const [busy,setBusy]=useState(false)
 async function submit(e:FormEvent) { e.preventDefault();setBusy(true);setError('');try{await authApi.forgot(email);setDone(true)}catch(err){setError(message(err))}finally{setBusy(false)} }
 return <SignInFrame title="Reset your password" description="Enter your account email to request a recovery link.">{done?<Alert title="Check for instructions">If the account is eligible, recovery instructions have been sent.</Alert>:<form onSubmit={submit} className="public-sign-in-form">{error&&<Alert variant="error" title="Request unsuccessful">{error}</Alert>}<Input label="Email address" type="email" autoComplete="email" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/><Button type="submit" disabled={busy}>{busy?'Sending…':'Send recovery link'}</Button></form>}<AccessMotionLink to="/login" className="public-recovery mt-3" direction="back">Back to sign in</AccessMotionLink></SignInFrame>
}
export function PasswordTokenPage({ kind }: { kind:'activate'|'reset' }) {
 const [token] = useState(() => new URLSearchParams(window.location.search).get('token') ?? ''); const [password,setPassword]=useState('');const [confirm,setConfirm]=useState('');const [error,setError]=useState('');const [busy,setBusy]=useState(false);const [done,setDone]=useState(false)
 useEffect(() => { if (window.location.search) window.history.replaceState(window.history.state,'',window.location.pathname) },[])
 async function submit(e:FormEvent) {e.preventDefault();setError('');if(password!==confirm){setError('Passwords do not match.');return}setBusy(true);try{await (kind==='activate'?authApi.activate(token,password):authApi.reset(token,password));setDone(true);setPassword('');setConfirm('')}catch(err){setError(message(err))}finally{setBusy(false)}}
 return <SignInFrame title={kind==='activate'?'Activate your account':'Choose a new password'} description={kind==='activate'?'Set a password for your college-approved account.':'Choose a new password for your account.'}>{done?<><Alert variant="success" title="Password set">You can now sign in.</Alert><AccessMotionLink to="/login" className="public-recovery mt-3" direction="back">Go to sign in</AccessMotionLink></>:<form onSubmit={submit} className="public-sign-in-form">{error&&<Alert variant="error" title="Unable to continue">{error}</Alert>}{!token&&<Alert variant="warning" title="Link required">Open a valid link from your activation or recovery message.</Alert>}<AccountPassword label="New password" autoComplete="new-password" minLength={12} maxLength={1024} required hint="Use at least 12 characters. Long passphrases are welcome." value={password} onChange={e=>setPassword(e.target.value)}/><AccountPassword label="Confirm password" autoComplete="new-password" minLength={12} maxLength={1024} required value={confirm} onChange={e=>setConfirm(e.target.value)}/><Button type="submit" disabled={busy||!token}>{busy?'Saving…':'Set password'}</Button></form>}</SignInFrame>
}
