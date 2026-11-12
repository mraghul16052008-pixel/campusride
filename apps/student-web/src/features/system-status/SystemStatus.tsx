import { useEffect, useState } from 'react'
type Status = 'checking' | 'connected' | 'unavailable'
export function SystemStatus() {
 const [status, setStatus] = useState<Status>('checking')
 useEffect(() => {
  const controller = new AbortController()
  fetch('/api/v1/system/status', { signal: controller.signal }).then(async response => {
   if (!response.ok) throw new Error('Status request failed')
   const data: unknown = await response.json()
   if (typeof data !== 'object' || data === null || !('status' in data) || data.status !== 'UP') throw new Error('Unexpected status')
   setStatus('connected')
  }).catch(() => { if (!controller.signal.aborted) setStatus('unavailable') })
  return () => controller.abort()
 }, [])
 const label = { checking: 'Checking connection', connected: 'Backend connected', unavailable: 'Backend unavailable' }[status]
 return <div role="status" className="flex items-center gap-2 text-sm font-medium"><span aria-hidden="true" className={`h-2 w-2 rounded-full ${status === 'connected' ? 'bg-success' : status === 'unavailable' ? 'bg-error' : 'bg-warning'}`}/>{label}</div>
}
