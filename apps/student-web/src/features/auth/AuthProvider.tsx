import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError, authApi } from './authApi'
import type { Student } from './authApi'
import { AuthContext } from './authContext'
export function AuthProvider({ children }: { children: ReactNode }) {
 const [student, setStudent] = useState<Student | null>(null); const [hadSession,setHadSession] = useState(false); const [loading,setLoading] = useState(true); const [error,setError] = useState(false)
 const generation = useRef(0)
 const refresh = useCallback(async () => {
  const started = generation.current
  try {
   const current = await authApi.me()
   if (started !== generation.current) return
   setStudent(current); setHadSession(true); setError(false)
  } catch (e) {
   if (started !== generation.current) return
   generation.current += 1; setLoading(false)
   setStudent(null); setError(!(e instanceof ApiError && e.status === 401))
  } finally { if (started === generation.current) setLoading(false) }
 }, [])
 useEffect(() => { void Promise.resolve().then(refresh) }, [refresh])
 const login = async (email: string, password: string) => { const started = ++generation.current; const current = await authApi.login(email,password); if (started !== generation.current) return; setStudent(current); setHadSession(true); setError(false); setLoading(false) }
 const logout = async () => { const started = ++generation.current; try { await authApi.logout() } catch (e) { if (!(e instanceof ApiError && e.status === 401)) throw e } if (started !== generation.current) return; setStudent(null); setHadSession(false); setLoading(false) }
 return <AuthContext.Provider value={{student,hadSession,loading,error,refresh,login,logout}}>{children}</AuthContext.Provider>
}
