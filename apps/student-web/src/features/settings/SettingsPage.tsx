import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/authContext'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { readReducedMotion, saveReducedMotion } from './motionPreference'
export function SettingsPage() {
 const { logout } = useAuth(); const navigate = useNavigate()
 const [reduce, setReduce] = useState(readReducedMotion); const [saved, setSaved] = useState(true); const [error, setError] = useState(false); const [busy, setBusy] = useState(false)
 async function signOut() { setBusy(true);setError(false);try { await logout(); await navigate('/login',{replace:true}) } catch { setError(true);setBusy(false) } }
 return <><header className="mb-10"><p className="mb-3 text-xs font-semibold uppercase tracking-[0.15em] text-blue-800">Your account</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Settings</h1><p className="mt-3 text-sm text-muted">Manage access and your experience on this device.</p></header>
 <div className="grid gap-5 lg:grid-cols-2"><Card className="p-6 sm:p-8"><h2 className="text-lg font-semibold">Account security</h2><p className="mt-4 text-sm text-muted">Request a password recovery link. In local development, recovery uses a local outbox; production email delivery is not configured.</p><Link className="mt-4 inline-block text-sm font-semibold text-blue-800 underline underline-offset-4" to="/forgot-password">Reset password</Link><div className="mt-8 border-t border-line pt-6"><p className="text-sm text-muted">End your current session on this browser.</p>{error && <p role="alert" className="mt-3 text-sm text-red-700">Sign out failed. Please try again.</p>}<Button variant="secondary" className="mt-4" disabled={busy} onClick={() => void signOut()}>{busy ? 'Signing out…' : 'Sign out'}</Button></div></Card>
 <Card className="p-6 sm:p-8"><h2 className="text-lg font-semibold">Accessibility</h2><div className="mt-6 flex items-start gap-3"><input id="reduce-motion" type="checkbox" className="mt-1 h-4 w-4 accent-blue-700" checked={reduce} onChange={e => { const checked=e.target.checked;setReduce(checked);setSaved(saveReducedMotion(checked)) }}/><div><label htmlFor="reduce-motion" className="text-sm font-semibold">Reduce interface animations</label><p className="mt-2 text-sm text-muted">Saved only in this browser on this device. Your device’s reduced-motion setting is always respected.</p></div></div>{!saved && <p role="status" className="mt-4 text-sm text-amber-800">Browser storage is unavailable. This setting applies only until the page is reloaded.</p>}</Card></div></>
}
