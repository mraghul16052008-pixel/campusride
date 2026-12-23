import { QRCodeSVG } from 'qrcode.react'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { useStudentResource } from '../transport/useStudentResource'
import { getPass } from './passApi'
import { usePassCredential } from './usePassCredential'
import type { Summary } from './passApi'
function Direction({label,assignment}:{label:string;assignment:Summary|null}) {
 return <div><h3 className="text-xs font-semibold uppercase tracking-wide text-muted">{label}</h3>{assignment?<><p className="mt-2 font-semibold">{assignment.busName} <span className="font-normal text-muted">· {assignment.busCode}</span></p><p className="mt-1 text-sm text-muted">{assignment.routeName}</p><p className="mt-1 text-sm">Vehicle: {assignment.busStatus==='ACTIVE'?'Active':assignment.busStatus==='MAINTENANCE'?'In maintenance':'Inactive'}</p>{assignment.busStatus!=='ACTIVE'&&<p className="mt-2 text-sm text-amber-800">Vehicle currently unavailable. Contact your college transport office.</p>}</>:<p className="mt-2 text-sm text-muted">No current assignment</p>}</div>
}
function PassCard({name,college,date,timezone,inbound,outbound,onPassUpdate}:{name:string|null;college:string;date:string;timezone:string;inbound:Summary|null;outbound:Summary|null;onPassUpdate:()=>void}) {
 const {token,remaining,kind,retry}=usePassCredential(true,onPassUpdate)
 if(kind==='unauthorized') return <p role="status" className="text-sm text-muted">Checking your session…</p>
 return <Card className="max-w-3xl p-6 sm:p-8"><div className="flex flex-wrap items-start justify-between gap-4"><div><p className="text-xs font-semibold uppercase tracking-[.14em] text-blue-800">Student transport pass</p><h2 className="mt-3 text-2xl font-semibold">{name?.trim()||'Student'}</h2><p className="mt-1 text-sm text-muted">{college}</p></div><p className="text-xs text-muted">Service date: {date} · {timezone}</p></div>
 <div className="mt-8 grid gap-7 border-t border-line pt-6 sm:grid-cols-2"><Direction label="Morning · Inbound" assignment={inbound}/><Direction label="Evening · Outbound" assignment={outbound}/></div>
 <div className="mt-8 border-t border-line pt-6"><h3 className="text-lg font-semibold">Temporary QR credential</h3><p className="mt-2 text-sm leading-6 text-muted">For future authorized online verification. This does not confirm boarding or that a bus is operating.</p><p className="mt-2 text-sm text-muted">Keep this QR private; a copy may be used until it expires.</p>
 {token?<div className="mt-5 inline-block max-w-full rounded-xl border border-line bg-[#fff] p-4"><QRCodeSVG className="h-auto max-w-full" value={token} size={224} marginSize={4} role="img" aria-label="Temporary digital bus pass QR credential"/></div>:<div className="mt-5 rounded-xl bg-surface p-5 text-sm text-muted">{kind==='loading'?'Preparing your temporary QR…':'No valid QR is currently available.'}</div>}
 <p role={token?"timer":"status"} aria-label={token?"QR credential expiration":undefined} className="mt-3 text-sm text-muted">{token?`Expires in ${remaining} seconds`:(kind==='loading'?'Loading credential':'Credential unavailable or expired')}</p>
 {kind==='error'&&<div className="mt-4"><Alert variant="warning" title="Unable to refresh your QR">Check your connection. An expired QR cannot be used.</Alert></div>}
 <Button variant="secondary" className="mt-4" onClick={retry}>Refresh QR</Button></div></Card>
}
export function DigitalBusPassPage() {
 const {state,retry}=useStudentResource(getPass)
 return <><header className="mb-9"><p className="mb-3 text-xs font-semibold uppercase tracking-[.15em] text-blue-800">Official transport</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Digital Bus Pass</h1><p className="mt-3 text-sm text-muted">Your college-approved student transport pass.</p></header>
 {state.kind==='ready'&&<Button variant="secondary" className="mb-5" onClick={retry}>Refresh pass</Button>}
 {(state.kind==='loading'||state.kind==='unauthorized')&&<p role="status" className="text-sm text-muted">Checking your pass…</p>}
 {state.kind==='error'&&<Alert variant="warning" title={state.status===503?'Transport information is not configured':'Unable to load your pass'}><p>Contact your college transport office or check your connection and try again.</p><Button variant="secondary" className="mt-4" onClick={retry}>Retry pass</Button></Alert>}
 {state.kind==='ready'&&(state.data.eligible?<PassCard name={state.data.displayName} college={state.data.collegeName} date={state.data.serviceDate} timezone={state.data.timezone} inbound={state.data.inbound} outbound={state.data.outbound} onPassUpdate={retry}/>:<Card className="max-w-3xl p-8"><h2 className="text-lg font-semibold">No current assignment</h2><p className="mt-2 text-sm text-muted">A current college-assigned bus is required for a digital pass. Contact your transport office for assistance.</p></Card>)}
 </>
}
