import {useSyncExternalStore} from 'react'

export type FrozenStaffCommand = Readonly<{
 binding:string; path:string; key:string; body:string; title:string; description:string
}>
export function validStaffBinding(value:unknown):value is string {
 return typeof value==='string'&&/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value)
}

/** One SPA instance, memory only. Authentication alone may reconcile this vault. */
export class StaffCommandVault {
 private owner:string|null=null
 private active=false
 private command:FrozenStaffCommand|null=null
 private listeners=new Set<()=>void>()
 private version=0
 private epoch=0
 subscribe=(listener:()=>void)=>{this.listeners.add(listener);return()=>{this.listeners.delete(listener)}}
 snapshot=()=>this.version
 private changed(){this.version++;this.listeners.forEach(listener=>listener())}
 quarantine(){this.active=false;this.epoch++;this.changed()}
 reconcile(binding:string){
  if(!validStaffBinding(binding)){this.clear();return}
  if(this.owner!==binding)this.command=null
  this.owner=binding;this.active=true;this.changed()
 }
 clear(){this.owner=null;this.active=false;this.command=null;this.epoch++;this.changed()}
 current(binding:string|undefined){return this.active&&binding===this.owner?this.command:null}
 freeze(command:FrozenStaffCommand){
  if(!this.active||command.binding!==this.owner||this.command)return null
  this.command=Object.freeze({...command});this.changed();return this.command
 }
 ticket(binding:string){return this.active&&binding===this.owner?this.epoch:null}
 accepts(binding:string,ticket:number|null){return ticket!==null&&this.active&&binding===this.owner&&ticket===this.epoch}
 finish(command:FrozenStaffCommand,ticket:number|null){
  if(!this.accepts(command.binding,ticket)||this.command!==command)return false
  this.command=null;this.changed();return true
 }
}
export const staffCommands=new StaffCommandVault()
export function useStaffCommands(){useSyncExternalStore(staffCommands.subscribe,staffCommands.snapshot);return staffCommands}
