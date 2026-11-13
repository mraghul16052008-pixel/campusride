import { createContext, useContext } from 'react'
import type { Student, Staff } from './authApi'
export type AuthState = { student: Student | null; staff?: Staff | null; hadSession: boolean; loading: boolean; error: boolean; refresh: () => Promise<void>; login: (email: string, password: string) => Promise<void>; staffLogin?: (email: string, password: string) => Promise<void>; logout: () => Promise<void> }
export const AuthContext = createContext<AuthState | null>(null)
export function useAuth() { const context=useContext(AuthContext); if(!context) throw new Error('AuthProvider required'); return context }
