import {useEffect,useState} from 'react'
import {useAuth} from '../auth/authContext'
import {AssignmentError} from './assignmentApi'
export function useAssignmentResource<T>(load:(signal:AbortSignal)=>Promise<T>,key:string,enabled=true){
 const {staff,refresh}=useAuth();const [attempt,setAttempt]=useState(0);const [state,setState]=useState<{identity:typeof staff;key:string;data:T|null;error:boolean}|null>(null)
 useEffect(()=>{if(!staff||!enabled)return;const abort=new AbortController();void load(abort.signal).then(data=>{if(!abort.signal.aborted)setState({identity:staff,key,data,error:false})}).catch((e:unknown)=>{if(abort.signal.aborted)return;if(e instanceof AssignmentError&&(e.status===401||e.status===403)){void refresh();return}setState({identity:staff,key,data:null,error:true})});return()=>abort.abort()
 // Key represents the parameters of this request.
 // eslint-disable-next-line react-hooks/exhaustive-deps
 },[staff,refresh,key,attempt,enabled]);const current=enabled&&staff&&state?.identity===staff&&state.key===key;return {data:current?state.data:null,error:!!current&&state.error,busy:!!enabled&&!current,retry:()=>setAttempt(x=>x+1)}
}
