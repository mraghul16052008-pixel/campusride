import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuth } from '../auth/authContext'
import { issueCredential } from './passApi'
type Current={key:string;token:string;deadline:number;wallDeadline:number;refreshAt:number}
type Result={key:string;kind:'loading'|'error'|'unauthorized'|'ready'}
export function usePassCredential(enabled:boolean,onPassUpdate:()=>void) {
 const {student,refresh}=useAuth();const key=student?JSON.stringify([student.collegeId,student.email]):null
 const lastInteraction=useRef(0)
 const [current,setCurrent]=useState<Current|null>(null);const [result,setResult]=useState<Result|null>(null);const [attempt,setAttempt]=useState(0);const [tick,setTick]=useState(()=>({mono:performance.now(),wall:Date.now()}))
 const retry=useCallback(()=>{lastInteraction.current=performance.now();setAttempt(n=>n+1)},[])
 useEffect(()=>{
  if(!enabled || !key) return
  let active=true;const controller=new AbortController();const started=performance.now()
  void issueCredential(controller.signal).then(data=>{
   if(!active)return
   const base=Date.parse(data.serverTime), expires=Date.parse(data.expiresAt), renew=Date.parse(data.refreshAfter)
   const elapsed=performance.now()-started
   if(!Number.isFinite(base)||!Number.isFinite(expires)||!Number.isFinite(renew)||expires<=base||expires-base>60000||renew<base||renew>=expires||expires-base<=elapsed) {setCurrent(null);setResult({key,kind:'error'});return}
   const now=performance.now();setCurrent({key,token:data.credential,deadline:now+expires-base-elapsed,wallDeadline:Date.now()+expires-base-elapsed,refreshAt:now+Math.max(0,renew-base-elapsed)});setTick({mono:now,wall:Date.now()});setResult({key,kind:'ready'});onPassUpdate()
  }).catch((error:unknown)=>{
   if(!active)return
   const status=typeof error==='object'&&error!==null&&'status' in error&&typeof error.status==='number'?error.status:null
   if(status===401||status===403){setCurrent(null);setResult({key,kind:'unauthorized'});void refresh()}
   else { if(status===409 || status===503) {setCurrent(null);onPassUpdate()} setResult({key,kind:'error'}) }
  })
  return ()=>{active=false;controller.abort()}
 },[enabled,key,attempt,refresh,onPassUpdate])
 useEffect(()=>{
  if(!enabled || !key) return
  lastInteraction.current=performance.now()
  const timer=window.setInterval(()=>setTick({mono:performance.now(),wall:Date.now()}),1000)
  const onVisible=()=>setTick({mono:performance.now(),wall:Date.now()});const onActivity=()=>{lastInteraction.current=performance.now()}
  document.addEventListener('visibilitychange',onVisible);window.addEventListener('pointerdown',onActivity);window.addEventListener('keydown',onActivity)
  return ()=>{window.clearInterval(timer);document.removeEventListener('visibilitychange',onVisible);window.removeEventListener('pointerdown',onActivity);window.removeEventListener('keydown',onActivity)}
 },[enabled,key])
 useEffect(()=>{
  if(!enabled || !key || !current || current.key!==key || result?.key!==key || result.kind!=='ready')return
  const timer=window.setTimeout(()=>{if(document.visibilityState==='visible' && performance.now()-lastInteraction.current<30000)setAttempt(n=>n+1)},Math.max(0,current.refreshAt-performance.now()))
  return ()=>window.clearTimeout(timer)
 },[enabled,key,current,result])
 const active=enabled&&key&&current?.key===key?current:null
 const remaining=active?Math.max(0,Math.ceil(Math.min(active.deadline-tick.mono,active.wallDeadline-tick.wall)/1000)):0
 return { token:remaining>0?active?.token:null,remaining,kind:enabled&&key&&result?.key===key?result.kind:'loading',retry }
}
