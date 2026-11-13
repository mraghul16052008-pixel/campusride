import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError, authApi, staffApi } from './authApi'
import type { Student, Staff } from './authApi'
import { AuthContext } from './authContext'
export function AuthProvider({ children }: { children: ReactNode }) {
 const [student, setStudent] = useState<Student | null>(null); const [staff,setStaff]=useState<Staff|null>(null); const [hadSession,setHadSession] = useState(false); const [loading,setLoading] = useState(true); const [error,setError] = useState(false)
 const generation = useRef(0); const channel = useRef<BroadcastChannel | null>(null)
 const refresh = useCallback(async () => {
  const started = ++generation.current
  try {
   const current = await authApi.me()
   if (started !== generation.current) return
   if(current.role==='TRANSPORT_ADMIN') {setStaff(current as Staff);setStudent(null)} else {setStudent(current as Student);setStaff(null)} setHadSession(true); setError(false)
  } catch (e) {
   if (started !== generation.current) return
   setStudent(null); setStaff(null); setError(!(e instanceof ApiError && e.status === 401))
  } finally { if (started === generation.current) setLoading(false) }
 }, [])
 const revalidate = useCallback(() => { ++generation.current;setStudent(null);setStaff(null);setError(false);setLoading(true);void refresh() },[refresh])
 useEffect(() => { void Promise.resolve().then(refresh) }, [refresh])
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
 const login = async (email: string, password: string) => { const started = ++generation.current; setStudent(null);setStaff(null);const current = await authApi.login(email,password); announce(); if (started !== generation.current) { revalidate();return } setStudent(current); setHadSession(true); setError(false); setLoading(false) }
 const staffLogin = async (email:string,password:string) => { const started=++generation.current;setStudent(null);setStaff(null);const current=await staffApi.login(email,password);announce();if(started!==generation.current){revalidate();return}setStaff(current);setHadSession(true);setError(false);setLoading(false) }
 const logout = async () => { const started = ++generation.current; setStudent(null);setStaff(null);try { await authApi.logout() } catch (e) { if (!(e instanceof ApiError && e.status === 401)) throw e } announce(); if (started !== generation.current) { revalidate();return } setStudent(null);setStaff(null); setHadSession(false); setLoading(false) }
 return <AuthContext.Provider value={{student,staff,hadSession,loading,error,refresh,login,staffLogin,logout}}>{children}</AuthContext.Provider>
}
