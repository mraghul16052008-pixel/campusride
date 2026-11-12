import { useCallback, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError, authApi } from './authApi'
import type { Student } from './authApi'
import { AuthContext } from './authContext'
export function AuthProvider({ children }: { children: ReactNode }) {
 const [student, setStudent] = useState<Student | null>(null); const [hadSession,setHadSession] = useState(false); const [loading,setLoading] = useState(true); const [error,setError] = useState(false)
 const refresh = useCallback(async () => { try { setStudent(await authApi.me()); setHadSession(true); setError(false) } catch (e) { setStudent(null); setError(!(e instanceof ApiError && e.status === 401)) } finally { setLoading(false) } }, [])
 useEffect(() => { void Promise.resolve().then(refresh) }, [refresh])
 const login = async (email: string, password: string) => { setStudent(await authApi.login(email,password)); setHadSession(true); setError(false) }
 const logout = async () => { try { await authApi.logout() } catch (e) { if (!(e instanceof ApiError && e.status === 401)) throw e } setStudent(null); setHadSession(false) }
 return <AuthContext.Provider value={{student,hadSession,loading,error,refresh,login,logout}}>{children}</AuthContext.Provider>
}
