import {useEffect,useRef,useState} from 'react'
import type {ReactNode} from 'react'
import {useBlocker,useNavigate} from 'react-router-dom'
import * as Dialog from '@radix-ui/react-dialog'
import {useAuth} from '../auth/authContext'
import {useStaffCommands} from '../auth/staffCommands'
import {Alert} from '../../shared/ui/Alert'
import {Button} from '../../shared/ui/Button'
import {tripApi,TripError,tripMessage} from './tripApi'

/** Mounted inside protected routes; the vault itself survives guard unmounts. */
export function TripReviewGuard({children}:{children:ReactNode}){
 const {staff,refresh}=useAuth(),vault=useStaffCommands(),navigate=useNavigate()
 const command=vault.current(staff?.sessionBinding)
 const [open,setOpen]=useState(false),[busy,setBusy]=useState(false),[error,setError]=useState('')
 const pending=useRef<AbortController|null>(null),inFlight=useRef(false)
 const blocker=useBlocker(()=>!!vault.current(staff?.sessionBinding))
 useEffect(()=>()=>pending.current?.abort(),[])
 useEffect(()=>{if(!command)return;const prevent=(e:BeforeUnloadEvent)=>{e.preventDefault();e.returnValue=''};window.addEventListener('beforeunload',prevent);return()=>window.removeEventListener('beforeunload',prevent)},[command])
 async function retry(){
  if(!command||inFlight.current)return
  const ticket=vault.ticket(command.binding);if(ticket===null)return
  const abort=new AbortController();pending.current=abort;inFlight.current=true;setBusy(true);setError('')
  try{
   const receipt=await tripApi.command(command,abort.signal)
   if(abort.signal.aborted||!vault.finish(command,ticket))return
   setOpen(false)
   const target=receipt.personnelId?`/staff/personnel/${receipt.personnelId}`:receipt.tripId?`/staff/trips/${receipt.tripId}`:null
   if(target)void navigate(target,{replace:true})
  }catch(e){
   if(abort.signal.aborted||!vault.accepts(command.binding,ticket))return
   if(e instanceof TripError&&e.code==='SESSION_CONTEXT_CHANGED'){
    vault.clear()
    setOpen(false)
    setError(tripMessage(e))
    void refresh()
    return
   }
   if(e instanceof TripError&&(e.status===401||(e.status===403&&e.code!=='CSRF_INVALID'))){vault.clear();void refresh();return}
   // CSRF rejected this retry before replay; the original outcome is still unknown.
   // Revalidate continuity, retaining the frozen command only for the same session.
   if(e instanceof TripError&&e.code==='CSRF_INVALID'){setError(tripMessage(e));void refresh();return}
   // Known rejection resolves uncertainty; a new decision requires a fresh review.
   if(e instanceof TripError&&e.status<500&&e.code!=='RETRYABLE_CONFLICT')vault.finish(command,ticket)
   setError(tripMessage(e))
  }finally{inFlight.current=false;if(!abort.signal.aborted)setBusy(false)}
 }
 return <>
 {blocker.state==='blocked'&&<div role="alert" className="mb-4"><Alert variant="warning" title="Resolve the pending request">Retry the same request before leaving this page.<Button variant="secondary" onClick={()=>blocker.reset()}>Stay on this page</Button></Alert></div>}
 {error&&!command&&<div role="alert" className="mb-4"><Alert variant="error" title="Request rejected">{error} Refresh and review current details before another decision.</Alert></div>}
 {command&&<div className="mb-6"><Alert variant="warning" title="Pending reviewed request"><p>The result has not been confirmed. Only this exact request may be retried in this session.</p><Dialog.Root open={open} onOpenChange={value=>{if(!busy)setOpen(value)}}><Dialog.Trigger asChild><Button variant="secondary" className="mt-3">Resume pending review</Button></Dialog.Trigger><Dialog.Portal><Dialog.Overlay className="fixed inset-0 z-40 bg-ink/30"/><Dialog.Content className="fixed inset-3 z-50 mx-auto max-w-2xl overflow-y-auto rounded-card border border-line bg-white p-6 shadow-lg sm:inset-y-8 sm:p-8"><Dialog.Title className="text-xl font-semibold">{command.title}</Dialog.Title><Dialog.Description className="mt-3 text-sm">{command.description} This is the original frozen request. Retrying does not create a new decision.</Dialog.Description><details open className="my-5"><summary>Original reviewed details</summary><pre className="max-w-full overflow-auto whitespace-pre-wrap break-all text-xs">{JSON.stringify(JSON.parse(command.body),null,2)}</pre></details>{error&&<p role="alert">{error}</p>}<div className="flex flex-wrap gap-3"><Button disabled={busy} onClick={()=>void retry()}>{busy?'Saving…':'Retry same request'}</Button><Dialog.Close asChild><Button variant="secondary" disabled={busy}>Close review</Button></Dialog.Close></div></Dialog.Content></Dialog.Portal></Dialog.Root></Alert></div>}
 <fieldset disabled={!!command} className="min-w-0">{children}</fieldset>
 </>
}
