export type Stop = { code:string; name:string; order:number }
export type Assignment = { direction:'INBOUND'|'OUTBOUND'; bus:{code:string;name:string;status:'ACTIVE'|'INACTIVE'|'MAINTENANCE';capacity:number}; route:{code:string;name:string;stops:Stop[]}; boardingStop:Stop; alightingStop:Stop; validFrom:string; validThrough:string|null }
export type Assignments = { serviceDate:string;timezone:string;inbound:Assignment|null;outbound:Assignment|null }
export class MyBusError extends Error { status:number; constructor(status:number) { super('Unable to load transport information'); this.status=status } }
export async function getAssignments(signal:AbortSignal):Promise<Assignments> {
 const response=await fetch('/api/v1/students/me/assignments',{credentials:'same-origin',cache:'no-store',signal})
 if(!response.ok) throw new MyBusError(response.status)
 return await response.json() as Assignments
}
