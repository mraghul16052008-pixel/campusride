import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError, authApi, staffApi, portalApi } from './authApi'
import type { Student, Staff, PortalAccount } from './authApi'
import type { PortalRole } from './accessRoles'
import { AuthContext } from './authContext'
import {staffCommands,validStaffBinding} from './staffCommands'
export function AuthProvider({ children }: { children: ReactNode }) {
 const [student, setStudent] = useState<Student | null>(null); const [staff,setStaff]=useState<Staff|null>(null); const [hadSession,setHadSession] = useState(false); const [loading,setLoading] = useState(true); const [error,setError] = useState(false)
 const [portal, setPortal] = useState<PortalAccount | null>(null)
 const generation = useRef(0); const channel = useRef<BroadcastChannel | null>(null); const signingOut = useRef(false)
 const refresh = useCallback(async () => {
  if (signingOut.current) return
  const started = ++generation.current
  staffCommands.quarantine();setStudent(null);setStaff(null);setPortal(null);setLoading(true)
  try {
   const current = await authApi.me()
   if (started !== generation.current) return
   if(current.role==='TRANSPORT_ADMIN') {if(!validStaffBinding((current as Staff).sessionBinding)){staffCommands.clear();throw new Error('Invalid staff session profile')}staffCommands.reconcile((current as Staff).sessionBinding);setStaff(current as Staff);setStudent(null)} else if (current.role === 'PARENT' || current.role === 'DRIVER') {
     staffCommands.clear(); setPortal(current as PortalAccount)
   } else if (current.role === 'STUDENT') { staffCommands.clear(); setStudent(current as Student) }
   else throw new Error('Unknown role in session')
   setHadSession(true); setError(false)
  } catch (e) {
   if (started !== generation.current) return
   if(e instanceof ApiError && (e.status===401||e.status===403))staffCommands.clear()
   setStudent(null); setStaff(null); setPortal(null); setError(!(e instanceof ApiError && e.status === 401))
  } finally { if (started === generation.current) setLoading(false) }
 }, [])
 const revalidate = useCallback(() => { if (signingOut.current) return; ++generation.current;setStudent(null);setStaff(null);setPortal(null);setError(false);setLoading(true);void refresh() },[refresh])
 useEffect(() => { void Promise.resolve().then(refresh);return()=>staffCommands.clear() }, [refresh])
 useEffect(() => {
  if(typeof BroadcastChannel !== 'undefined') { try { channel.current=new BroadcastChannel('campusride-session-v1'); channel.current.onmessage=event=>{if(event.data==='changed') revalidate()} } catch { channel.current=null } }
  let inactive=false
  const visible=()=>{if(document.visibilityState==='visible'){inactive=false;revalidate()}else inactive=true}
  const blur=()=>{inactive=true}
  const focus=()=>{if(inactive && document.visibilityState==='visible'){inactive=false;revalidate()}}
  document.addEventListener('visibilitychange',visible)
  window.addEventListener('blur',blur);window.addEventListener('focus',focus)
  return () => { document.removeEventListener('visibilitychange',visible);window.removeEventListener('blur',blur);window.removeEventListener('focus',focus);channel.current?.close();channel.current=null }
 },[revalidate])
 const announce = () => { try { channel.current?.postMessage('changed') } catch { /* revalidation on visibility remains available */ } }
 const login = async (email: string, password: string) => { staffCommands.clear();const started = ++generation.current; setStudent(null);setStaff(null);setPortal(null);const current = await authApi.login(email,password); announce(); if (started !== generation.current) { revalidate();return } setStudent(current); setHadSession(true); setError(false); setLoading(false) }
 const staffLogin = async (email:string,password:string) => { staffCommands.clear();const started=++generation.current;setStudent(null);setStaff(null);setPortal(null);const current=await staffApi.login(email,password);announce();if(started!==generation.current){revalidate();return}if(!validStaffBinding(current.sessionBinding)){staffCommands.clear();throw new Error('Invalid staff session profile')}staffCommands.reconcile(current.sessionBinding);setStaff(current);setHadSession(true);setError(false);setLoading(false) }
 const portalLogin = async (role: PortalRole, email: string, password: string) => {
  staffCommands.clear()
  const started = ++generation.current
  setStudent(null); setStaff(null); setPortal(null)
  const current = await portalApi.login(role, email, password)
  announce()
  if (started !== generation.current) { revalidate(); return }
  if (current.role !== role.toUpperCase()) throw new Error('Unexpected portal session')
  setPortal(current); setHadSession(true); setError(false); setLoading(false)
 }
 const logout = async () => {
  if (signingOut.current) return
  staffCommands.clear();signingOut.current=true; const started=++generation.current; setLoading(true);setStudent(null);setStaff(null);setPortal(null)
  try { await authApi.logout() } catch (e) {
   if (!(e instanceof ApiError && e.status === 401)) {signingOut.current=false;setLoading(false);throw e}
  }
  announce();signingOut.current=false
  if (started !== generation.current) { revalidate();return }
  setStudent(null);setStaff(null);setPortal(null);setHadSession(false);setLoading(false)
 }
 return <AuthContext.Provider value={{student,staff,portal,portalLogin,hadSession,loading,error,refresh,login,staffLogin,logout}}>{children}</AuthContext.Provider>
}
