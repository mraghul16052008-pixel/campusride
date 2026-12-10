import { AccessMotionLink } from './AccessMotionLink'
import { AccountPassword } from './AccountPassword'
import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { SignInFrame } from '../../layouts/SignInFrame'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Input } from '../../shared/ui/Input'
import { accessRoles, createAccountHref, type PortalRole } from './accessRoles'
import { ApiError } from './authApi'
import { useAuth } from './authContext'

export function PortalLoginPage({ role }: { role: PortalRole }) {
  const auth = useAuth()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy) return
    setBusy(true)
    setError('')
    try {
      if (!auth.portalLogin) throw new Error('Unavailable')
      await auth.portalLogin(role, email, password)
      setPassword('')
      await navigate('/' + role, { replace: true })
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? 'Unable to sign in with those details.' :
        e instanceof ApiError && e.status === 429 ? 'Too many attempts. Please wait a minute and try again.' :
        'Sign-in is unavailable right now. Please try again later.')
    } finally { setBusy(false) }
  }

  return <SignInFrame portal={role}>
    <form onSubmit={submit} className="public-sign-in-form">
      {error && <div role="alert"><Alert title="Sign-in unsuccessful" variant="error">{error}</Alert></div>}
      <Input label="Email address" type="email" autoComplete="username" maxLength={254} required value={email} onChange={event => setEmail(event.target.value)} />
      <AccountPassword label="Password" autoComplete="current-password" maxLength={1024} required value={password} onChange={event => setPassword(event.target.value)} />
      <Button type="submit" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</Button>
      <div className="flex flex-wrap justify-between gap-x-4">
        <Link className="public-recovery" to="/support">Get account help</Link>
        <AccessMotionLink className="public-recovery" to={createAccountHref(role)}>Create account</AccessMotionLink>
      </div>
    </form>
  </SignInFrame>
}

export function PortalAccountPage({ role }: { role: PortalRole }) {
  const auth = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState(false)
  const title = accessRoles[role].title + ' account'
  async function signOut() {
    setBusy(true)
    setError(false)
    try { await auth.logout() } catch { setError(true) } finally { setBusy(false) }
  }
  if (auth.loading || auth.error) return <SignInFrame portal={role} title={title} description={auth.error ? 'We couldn’t check your account.' : 'Checking your session…'}>
    {auth.error && <Button onClick={() => void auth.refresh()}>Try again</Button>}
  </SignInFrame>
  if (auth.portal?.role !== role.toUpperCase()) return <Navigate to={accessRoles[role].login} replace />
  return <SignInFrame portal={role} title={title} description={'Signed in as ' + auth.portal.name + '.'}>
    <div className="public-sign-in-form">
      <Alert title="Account access only">Transport features are not available for this account yet. Contact your college transport office for help.</Alert>
      {error && <div role="alert"><Alert title="Unable to sign out" variant="error">Try again.</Alert></div>}
      <Button onClick={() => void signOut()} disabled={busy}>{busy ? 'Signing out…' : 'Sign out'}</Button>
    </div>
  </SignInFrame>
}
