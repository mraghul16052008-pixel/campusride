import {useEffect,useRef,useState} from 'react'
import type {ReactNode} from 'react'
import * as Dialog from '@radix-ui/react-dialog'
import {useAuth} from '../auth/authContext'
import {Alert} from '../../shared/ui/Alert'
import {Button} from '../../shared/ui/Button'
import {Input} from '../../shared/ui/Input'
import {scheduleApi,scheduleError,ScheduleError,useScheduleResource} from './scheduleManagementApi'
import type {Schedule} from './scheduleManagementApi'

type Action='closure'|'withdrawal'|'supersession'
type Props={item:Schedule;onSaved:(message:string)=>void;definition:(item:Schedule)=>ReactNode}
const titles:Record<Action,string>={closure:'Close publication',withdrawal:'Withdraw future publication',supersession:'Supersede current publication'}
const done:Record<Action,string>={closure:'Publication closed through its inclusive final date.',withdrawal:'Future publication withdrawn. Its history and original intended dates are preserved.',supersession:'Publication superseded. The predecessor and successor retain linked history.'}
function previousDay(date:string){const d=new Date(`${date}T00:00:00Z`);d.setUTCDate(d.getUTCDate()-1);return d.toISOString().slice(0,10)}
function printable(reason:string){return [...reason].every(c=>{const n=c.codePointAt(0)!;return n>=32&&!(n>=127&&n<=159)})}
function LifecycleAction({item,onSaved,definition,action}:Props&{action:Action}){
 const {refresh}=useAuth()
 const [open,setOpen]=useState(false),[reason,setReason]=useState(''),[last,setLast]=useState(item.serviceDate),[confirmed,setConfirmed]=useState(false),[selected,setSelected]=useState(''),[cursor,setCursor]=useState<string|null>(null)
 const [busy,setBusy]=useState(false),[error,setError]=useState(''),[uncertain,setUncertain]=useState(false),[stale,setStale]=useState(false)
 const pending=useRef<AbortController|null>(null),intent=useRef<{key:string;body:Record<string,unknown>}|null>(null)
 useEffect(()=>()=>pending.current?.abort(),[])
 const candidates=useScheduleResource(s=>scheduleApi.list(cursor,'DRAFT',item.direction,item.routeId,s),`successors:${item.id}:${cursor}`,open&&action==='supersession')
 const successor=useScheduleResource(s=>scheduleApi.detail(selected,s),`successor:${item.id}:${selected}`,open&&action==='supersession'&&!!selected)
 const saved=successor.data
 const eligible=(s:Schedule)=>s.managedByStaff&&s.status==='DRAFT'&&s.routeId===item.routeId&&s.direction===item.direction&&s.effectiveFrom>item.serviceDate&&s.effectiveFrom<=(item.effectiveThrough??'')&&s.effectiveThrough===item.effectiveThrough
 const choices=candidates.data?.items.filter(eligible)??[]
 async function submit(){
  if(!intent.current){
   if(reason.trim().length<3||reason.trim().length>500||!printable(reason)){setError('Enter a printable reason between 3 and 500 characters.');return}
   if(!confirmed){setError('Confirm that you reviewed the exact inclusive dates and saved definitions.');return}
   if(action==='closure'&&(!last||last<item.serviceDate||last>=(item.effectiveThrough??''))){setError('Choose an inclusive final date on or after the college service date and before the current end.');return}
   if(action==='supersession'&&(!saved||!eligible(saved))){setError('Choose and review an eligible saved successor draft.');return}
   intent.current={key:crypto.randomUUID(),body:{expectedVersion:item.managementVersion,reason:reason.trim(),confirmed:true,...(action==='closure'?{lastEffectiveDate:last}:{}),...(action==='supersession'?{successorDraftId:saved!.id,expectedSuccessorVersion:saved!.managementVersion}:{})}}
  }
  const abort=new AbortController();pending.current=abort;setBusy(true);setError('')
  try{await scheduleApi.change(item.id,action,intent.current.body,intent.current.key,abort.signal);if(abort.signal.aborted)return;setOpen(false);onSaved(done[action])}
  catch(e){if(abort.signal.aborted)return;if(e instanceof ScheduleError&&(e.status===401||e.status===403)){void refresh();return}const unknown=!(e instanceof ScheduleError)||e.status>=500||e.code==='RETRYABLE_CONFLICT';setUncertain(unknown);setStale(e instanceof ScheduleError&&['STALE_SCHEDULE','STALE_SUCCESSOR','LIFECYCLE_NOT_ELIGIBLE','LIFECYCLE_DATE_CONFLICT','NOT_EDITABLE'].includes(e.code));if(!unknown)intent.current=null;setError(scheduleError(e))}
  finally{if(!abort.signal.aborted)setBusy(false)}
 }
 const frozen=busy||uncertain||stale
 return <Dialog.Root open={open} onOpenChange={value=>{if(!busy){setOpen(value);if(value&&!intent.current){setError('');setReason('');setConfirmed(false);setSelected('');setCursor(null);setLast(item.serviceDate);setStale(false);setUncertain(false)}}}}>
  <Dialog.Trigger asChild><Button variant="secondary">{titles[action]}</Button></Dialog.Trigger>
  <Dialog.Portal><Dialog.Overlay className="fixed inset-0 z-40 bg-ink/30"/><Dialog.Content className="fixed inset-3 z-50 mx-auto max-w-3xl overflow-y-auto rounded-card border border-line bg-white p-6 shadow-lg sm:inset-y-8 sm:p-8">
   <Dialog.Title className="text-xl font-semibold">{titles[action]}?</Dialog.Title>
   <Dialog.Description className="mt-3 text-sm leading-6 text-muted">{action==='withdrawal'?'Withdrawal is irreversible. This remains a historical published plan with its original dates and details; it will no longer apply to students.':action==='closure'?'The original plan remains applicable through the chosen final day, inclusive. Published weekdays and stop times are preserved.':'Publish an existing reviewed draft atomically. The predecessor ends the day before the successor starts. Any failure preserves both committed definitions.'} No assignments or pass eligibility are changed.</Dialog.Description>
   <p className="mt-4 text-sm font-medium">College service date: {item.serviceDate} · {item.timezone}. Eligibility is checked again after database locks.</p>
   <section className="my-6 rounded-card border border-line p-4"><h2 className="mb-4 font-semibold">Current saved publication · Version {item.managementVersion}</h2>{definition(item)}</section>
   {action==='closure'&&<Input label="Last effective date (inclusive)" type="date" min={item.serviceDate} max={previousDay(item.effectiveThrough!)} value={last} disabled={frozen} onChange={e=>setLast(e.target.value)}/>}
   {action==='supersession'&&<section className="my-6 space-y-4"><label className="grid gap-2 text-sm font-medium">Saved successor draft<select aria-label="Saved successor draft" className="min-w-0 rounded-button border border-line bg-white p-3" disabled={frozen} value={selected} onChange={e=>setSelected(e.target.value)}><option value="">Choose a reviewed draft</option>{selected&&!choices.some(s=>s.id===selected)&&saved&&<option value={saved.id}>{saved.effectiveFrom} → {saved.effectiveThrough} · Version {saved.managementVersion}</option>}{choices.map(s=><option key={s.id} value={s.id}>{s.effectiveFrom} → {s.effectiveThrough} · Version {s.managementVersion}</option>)}</select></label>
    {candidates.busy&&<p role="status">Loading saved drafts…</p>}{candidates.error&&<Button variant="secondary" onClick={candidates.retry}>Retry saved drafts</Button>}{candidates.data&&choices.length===0&&<p className="text-sm text-muted">No eligible drafts on this page. A successor must use this route and direction, start after today, and retain this publication’s current inclusive end.</p>}
    <div className="flex flex-wrap gap-3">{cursor&&<Button disabled={frozen} variant="secondary" onClick={()=>setCursor(null)}>First drafts</Button>}{candidates.data?.nextCursor&&<Button disabled={frozen} variant="secondary" onClick={()=>setCursor(candidates.data!.nextCursor)}>More saved drafts</Button>}</div>
    {selected&&successor.busy&&<p role="status">Loading exact successor definition…</p>}{successor.error&&<Button variant="secondary" onClick={successor.retry}>Retry successor definition</Button>}{saved&&<div className="rounded-card border border-line p-4"><h2 className="mb-4 font-semibold">Saved successor draft · Version {saved.managementVersion}</h2>{definition(saved)}<p className="mt-4 text-sm font-semibold">Predecessor final inclusive day: {previousDay(saved.effectiveFrom)}. Successor starts: {saved.effectiveFrom}.</p></div>}
   </section>}
   <div className="mt-6"><Input label="Reason for lifecycle change" required minLength={3} maxLength={500} disabled={frozen} value={reason} onChange={e=>setReason(e.target.value)}/></div>
   <label className="mt-5 flex items-start gap-3 text-sm leading-6"><input className="mt-1" type="checkbox" disabled={frozen} checked={confirmed} onChange={e=>setConfirmed(e.target.checked)}/>I reviewed the saved definitions and exact inclusive dates and confirm this change.</label>
   <p className="mt-4 text-sm text-muted">Published SPECIAL exceptions keep their original parent. A conflicting SPECIAL, including one masked by a college closure, prevents this change.</p>
   {error&&<div className="mt-5" role="alert"><Alert variant="error" title="Lifecycle change not confirmed">{error}</Alert></div>}
   {uncertain&&<p className="mt-3 text-sm">The result is uncertain. The same key, versions and payload are preserved for retry.</p>}
   <div className="mt-6 flex flex-wrap gap-3"><Button disabled={busy||stale} onClick={()=>void submit()}>{busy?'Confirming…':uncertain?'Retry same request':`Confirm ${action==='closure'?'closure':action==='withdrawal'?'withdrawal':'supersession'}`}</Button>{stale&&<Button variant="secondary" onClick={()=>{setOpen(false);onSaved('Schedule details refreshed. Review the latest versions before starting another change.')}}>Refresh details</Button>}<Dialog.Close asChild><Button disabled={busy} variant="secondary">{uncertain?'Close review':'Keep publication unchanged'}</Button></Dialog.Close></div>
  </Dialog.Content></Dialog.Portal>
 </Dialog.Root>
}
export function ScheduleLifecyclePanel(props:Props){const {item}=props;if(!item.managedByStaff||item.status!=='PUBLISHED'||item.withdrawnAt||item.successorId||!item.effectiveThrough)return null;const current=item.effectiveFrom<=item.serviceDate&&item.serviceDate<=item.effectiveThrough,future=item.serviceDate<item.effectiveFrom;return <section className="mt-6" aria-label="Publication lifecycle"><div className="flex flex-wrap gap-3">{current&&item.serviceDate<item.effectiveThrough&&<><LifecycleAction {...props} action="closure"/><LifecycleAction {...props} action="supersession"/></>}{future&&<LifecycleAction {...props} action="withdrawal"/>}</div></section>}
