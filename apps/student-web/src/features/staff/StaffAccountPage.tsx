import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/authContext'
import { Card } from '../../shared/ui/Card'
import { Button } from '../../shared/ui/Button'
export function StaffAccountPage() {
 const {staff,logout}=useAuth();const navigate=useNavigate();const [error,setError]=useState(false)
 if(!staff)return null
 async function signout(){try{await logout();await navigate('/staff/login',{replace:true})}catch{setError(true)}}
 return <><header><p className="text-xs font-semibold uppercase tracking-wider text-blue-800">Transport administration</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">Staff account & session</h1><p className="mt-3 max-w-2xl text-sm leading-6 text-slate-600">Your current staff identity is provided by your college. These details are read-only.</p></header><Card className="mt-8 max-w-2xl p-6 sm:p-8"><h2 className="text-lg font-semibold">Account details</h2><dl className="mt-5 grid gap-5 sm:grid-cols-2"><div><dt className="text-sm text-slate-600">Staff name</dt><dd className="mt-1 break-words font-semibold">{staff.name}</dd></div><div><dt className="text-sm text-slate-600">College</dt><dd className="mt-1 break-words font-semibold">{staff.collegeName}</dd></div><div><dt className="text-sm text-slate-600">Role</dt><dd className="mt-1 font-semibold">Transport Admin</dd></div></dl></Card><section className="mt-8 max-w-2xl" aria-labelledby="session-heading"><h2 id="session-heading" className="text-lg font-semibold">Session</h2><p className="mt-2 text-sm leading-6 text-slate-600">Sign out when you have finished using the staff portal.</p>{error&&<p role="alert" className="mt-3 text-sm text-red-700">Sign out unsuccessful. Please try again.</p>}<div className="mt-4 flex flex-wrap items-center gap-4"><Button variant="secondary" onClick={()=>void signout()}>Sign out</Button><Link to="/staff/forgot-password" className="text-sm font-semibold text-blue-800 underline">Password recovery</Link></div></section></>
}
