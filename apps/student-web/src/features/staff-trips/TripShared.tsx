import {useEffect,useRef,useState} from 'react'
import type {ReactNode} from 'react'
import * as Dialog from '@radix-ui/react-dialog'
import {useAuth} from '../auth/authContext'
import {staffCommands} from '../auth/staffCommands'
import {Button} from '../../shared/ui/Button'
import {Alert} from '../../shared/ui/Alert'
import {TripError,tripApi,tripMessage} from './tripApi'
import type {Receipt} from './tripApi'
export const control='min-h-11 w-full min-w-0 rounded-button border border-line bg-white px-3 py-2 text-sm'
export function Heading({title,description}:{title:string;description:string}){return <header className="mb-8"><p className="text-xs font-semibold uppercase tracking-widest text-blue-800">College transport</p><h1 className="mt-3 text-3xl font-semibold tracking-tight">{title}</h1><p className="mt-3 max-w-2xl text-sm leading-6 text-muted">{description}</p></header>}
export function ErrorPanel({error,retry}:{error:unknown;retry:()=>void}){return <div role="alert"><Alert variant="warning" title="Unable to load records"><p>{tripMessage(error)}</p><Button variant="secondary" className="mt-4" onClick={retry}>Retry</Button></Alert></div>}
export function Pager({cursor,next,onChange}:{cursor:string|null;next:string|null;onChange:(value:string|null)=>void}){return <div className="mt-5 flex flex-wrap gap-3">{cursor&&<Button variant="secondary" onClick={()=>onChange(null)}>First page</Button>}{next&&<Button variant="secondary" onClick={()=>onChange(next)}>Next page</Button>}</div>}
export function ReviewDialog({label,title,description,path,body,children,onSaved,onRefresh,disabled=false,onPendingChange}:{label:string;title:string;description:string;path:string;body:(reason:string)=>unknown;children?:ReactNode;onSaved:(receipt:Receipt)=>void;onRefresh:()=>void;disabled?:boolean;onPendingChange?:(value:boolean)=>void}){
 const {staff,refresh}=useAuth();const [open,setOpen]=useState(false),[reason,setReason]=useState(''),[confirmed,setConfirmed]=useState(false),[error,setError]=useState(''),[stale,setStale]=useState(false),[busy,setBusy]=useState(false)
 const reviewedBinding=useRef<string|null>(null)
 const pending=useRef<AbortController|null>(null),inFlight=useRef(false)
 useEffect(()=>()=>pending.current?.abort(),[])
 async function submit(){
  if(inFlight.current||stale||!staff||reviewedBinding.current!==staff.sessionBinding)return
  const review=reason.trim()
  if(review.length<3||review.length>500||/[\p{Cc}\p{Cf}]/u.test(review)||!confirmed){setError('Enter a printable review reason of 3–500 characters and confirm the details.');return}
  const command=staffCommands.freeze({binding:staff.sessionBinding,path,key:crypto.randomUUID(),body:JSON.stringify(body(review)),title,description})
  if(!command)return
  const ticket=staffCommands.ticket(command.binding),abort=new AbortController();pending.current=abort;inFlight.current=true;onPendingChange?.(true);setBusy(true);setError('')
  try{
   const result=await tripApi.command(command,abort.signal)
   if(abort.signal.aborted||!staffCommands.finish(command,ticket))return
   setOpen(false);setReason('');setConfirmed(false);onSaved(result)
  }catch(e){
   if(abort.signal.aborted||!staffCommands.accepts(command.binding,ticket))return
   if(e instanceof TripError&&e.code==='SESSION_CONTEXT_CHANGED'){
    staffCommands.clear()
    setOpen(false)
    setError(tripMessage(e))
    void refresh()
    return
   }
   if(e instanceof TripError&&(e.status===401||(e.status===403&&e.code!=='CSRF_INVALID'))){staffCommands.clear();void refresh();return}
   const unknown=!(e instanceof TripError)||e.status>=500||e.code==='RETRYABLE_CONFLICT'
   if(unknown){setOpen(false)}else{staffCommands.finish(command,ticket);setStale(e instanceof TripError&&['STALE_MANAGEMENT_VERSION','SOURCE_CHANGED','INVALID_TRANSITION','IDEMPOTENCY_KEY_REUSED'].includes(e.code));setError(tripMessage(e))}
  }finally{inFlight.current=false;if(!abort.signal.aborted){setBusy(false);onPendingChange?.(false)}}
 }

 return <Dialog.Root open={open} onOpenChange={value=>{if(!busy){reviewedBinding.current=value?staff?.sessionBinding??null:null;setOpen(value)}}}><Dialog.Trigger asChild><Button disabled={disabled||!!staffCommands.current(staff?.sessionBinding)}>{label}</Button></Dialog.Trigger><Dialog.Portal><Dialog.Overlay className="fixed inset-0 z-40 bg-ink/30"/><Dialog.Content className="fixed inset-3 z-50 mx-auto max-w-2xl overflow-y-auto rounded-card border border-line bg-white p-6 shadow-lg sm:inset-y-8 sm:p-8"><Dialog.Title className="text-xl font-semibold">{title}</Dialog.Title><Dialog.Description className="mt-3 text-sm leading-6 text-muted">{description}</Dialog.Description><div className="my-5">{children}</div><label className="grid gap-2 text-sm font-semibold">Review reason<textarea className={control} rows={3} minLength={3} maxLength={500} value={reason} disabled={busy||stale} onChange={e=>setReason(e.target.value)}/></label><label className="mt-4 flex items-start gap-3 text-sm"><input className="mt-1" type="checkbox" checked={confirmed} disabled={busy||stale} onChange={e=>setConfirmed(e.target.checked)}/>I reviewed these details and confirm this decision.</label>{error&&<div className="mt-4" role="alert"><Alert variant="error" title="Decision not confirmed">{error}</Alert></div>}<div className="mt-6 flex flex-wrap gap-3"><Button disabled={busy||stale} onClick={()=>void submit()}>{busy?'Saving…':`Confirm ${label.toLowerCase()}`}</Button>{stale&&<Button variant="secondary" onClick={()=>{setOpen(false);onRefresh()}}>Refresh details</Button>}<Dialog.Close asChild><Button variant="secondary" disabled={busy}>Close review</Button></Dialog.Close></div></Dialog.Content></Dialog.Portal></Dialog.Root>
}
