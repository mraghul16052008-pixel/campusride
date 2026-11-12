import { ApiError } from '../auth/authApi'
export type FeeRecord = {periodLabel:string;status:'PAID'|'PARTIALLY_PAID'|'UNPAID'|'NOT_AVAILABLE';currency:string;feeAmount:string|null;paidAmount:string|null;outstandingAmount:string|null;outstandingSource:'CALCULATED'|'COLLEGE_RECORDED'|null;paymentDate:string|null;receiptReference:string|null}
export type FeeStatus = {status:string|null;records:FeeRecord[]}
export async function getFeeStatus(signal:AbortSignal):Promise<FeeStatus> {
 const response=await fetch('/api/v1/students/me/fee-status',{credentials:'same-origin',cache:'no-store',signal})
 if(!response.ok)throw new ApiError(response.status)
 return await response.json() as FeeStatus
}
