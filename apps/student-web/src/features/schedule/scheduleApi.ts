import { ApiError } from '../auth/authApi'
import type { Assignment } from '../my-bus/myBusApi'
type State = 'NO_ASSIGNMENT'|'NO_SCHEDULE'|'NO_SERVICE'|'CLOSED'|'CANCELLED'|'SPECIAL'|'PLANNED'
export type ScheduledStop = {code:string;name:string;order:number;plannedTime:string|null}
export type DirectionSchedule = {state:State;reason:string|null;assignment:Assignment|null;stops:ScheduledStop[]}
export type Schedules = {serviceDate:string;timezone:string;inbound:DirectionSchedule;outbound:DirectionSchedule}
export async function getSchedules(signal:AbortSignal):Promise<Schedules> {
 const response=await fetch('/api/v1/students/me/schedules',{credentials:'same-origin',cache:'no-store',signal})
 if(!response.ok) throw new ApiError(response.status)
 return await response.json() as Schedules
}
