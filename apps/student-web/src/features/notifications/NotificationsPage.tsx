import { useCallback, useEffect, useState } from 'react'
import { Alert } from '../../shared/ui/Alert'
import { Button } from '../../shared/ui/Button'
import { Card } from '../../shared/ui/Card'
import { EmptyState } from '../../shared/ui/EmptyState'
import { useAuth } from '../auth/authContext'
import { ApiError } from '../auth/authApi'
import { useStudentResource } from '../transport/useStudentResource'
import { getNotifications, markNotificationRead } from './notificationsApi'

export function NotificationsPage() {
 const {student,refresh}=useAuth()
 const identity=student?JSON.stringify([student.collegeId,student.email]):''
 const [navigation,setNavigation]=useState<{key:string;cursors:(string|null)[]}>({key:'',cursors:[null]})
 const cursors=navigation.key===identity?navigation.cursors:[null]
 const cursor=cursors[cursors.length-1]
 const load=useCallback((signal:AbortSignal)=>getNotifications(cursor,signal),[cursor])
 const {state,retry}=useStudentResource(load)
 const [busy,setBusy]=useState<{key:string;id:string}|null>(null)
 const [error,setError]=useState<string|null>(null)
 const [deniedKey,setDeniedKey]=useState<string|null>(null)
 const visibleState=deniedKey===identity?{kind:'unauthorized' as const}:state
 const [abort,setAbort]=useState<AbortController|null>(null)
 useEffect(()=>()=>abort?.abort(),[abort,identity])
 async function markRead(id:string) {
  const controller=new AbortController();setAbort(controller);setBusy({key:identity,id});setError(null)
  try { await markNotificationRead(id,controller.signal); if(!controller.signal.aborted) retry() }
  catch(e) { if(controller.signal.aborted)return; if(e instanceof ApiError && (e.status===401||e.status===403)) { setDeniedKey(identity);void refresh() } else setError('Unable to mark this notice read. Please try again.') }
  finally { if(!controller.signal.aborted)setBusy(null) }
 }
 function go(next:(string|null)[]) { setNavigation({key:identity,cursors:next}) }
 return <>
  <div className="mb-9 flex flex-wrap items-end justify-between gap-4"><div><p className="mb-3 text-xs font-semibold uppercase tracking-[0.15em] text-blue-800">Official transport</p><h1 className="text-3xl font-semibold tracking-tight sm:text-4xl">Notifications</h1><p className="mt-3 max-w-2xl text-sm leading-6 text-muted sm:text-base">Announcements shared by your college transport office.</p></div><Button variant="secondary" onClick={()=>{setDeniedKey(null);go([null]);retry()}}>Refresh</Button></div>
  {visibleState.kind==='loading'&&<Card><p role="status" className="text-sm text-muted">Loading your notifications…</p></Card>}
  {visibleState.kind==='unauthorized'&&<Alert variant="warning" title="Notifications unavailable"><p>Your session or access needs to be checked.</p><Button variant="secondary" className="mt-4" onClick={()=>{setDeniedKey(null);retry();void refresh()}}>Retry session</Button></Alert>}
  {visibleState.kind==='error'&&<Alert variant="warning" title="Unable to load notifications"><p>Check your connection and try again.</p><Button variant="secondary" className="mt-4" onClick={retry}>Try again</Button></Alert>}
  {visibleState.kind==='ready'&&<><p className="mb-5 text-sm text-muted">{visibleState.data.unreadCount} unread {visibleState.data.unreadCount===1?'notice':'notices'}</p>{error&&<div className="mb-4"><Alert variant="warning" title="Notice update failed">{error}</Alert></div>}{visibleState.data.items.length===0?<Card><EmptyState title="No notifications" description="Official transport notices will appear here when your college publishes them."/></Card>:<div className="space-y-4">{visibleState.data.items.map(notice=><Card key={notice.id} className="p-6 sm:p-8"><article><div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xs font-semibold uppercase tracking-wide text-blue-800">{notice.readAt?'Read':'Unread'}</p><h2 className="mt-2 text-lg font-semibold">{notice.title}</h2><p className="mt-1 text-xs text-muted"><time dateTime={notice.publishedAt}>{new Date(notice.publishedAt).toLocaleString()}</time></p></div>{!notice.readAt&&<Button variant="secondary" disabled={busy?.key===identity} onClick={()=>void markRead(notice.id)}>Mark as read<span className="sr-only">: {notice.title}</span></Button>}</div><p className="mt-5 whitespace-pre-wrap break-words text-sm leading-6 text-ink">{notice.message}</p></article></Card>)}</div>}
  <div className="mt-6 flex gap-3">{cursors.length>1&&<Button variant="secondary" onClick={()=>go(cursors.slice(0,-1))}>Previous</Button>}{visibleState.data.nextCursor&&<Button variant="secondary" onClick={()=>go([...cursors,visibleState.data.nextCursor])}>Next</Button>}</div></>}
 </>
}
