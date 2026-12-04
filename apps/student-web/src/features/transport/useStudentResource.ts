import { useCallback, useEffect, useState } from 'react'
import { useAuth } from '../auth/authContext'

export type ResourceState<T> =
 | { kind: 'loading' }
 | { kind: 'ready'; data: T }
 | { kind: 'error'; status: number | null }
 | { kind: 'unauthorized'; status: 401 | 403 }

type KeyedState<T> = { key: string | null; value: ResourceState<T> }

/** Never expose data from a previous identity, even before effect cleanup runs. */
export function useStudentResource<T>(load: (signal: AbortSignal) => Promise<T>, { clearOnRetry = false } = {}) {
 const { student, refresh } = useAuth()
 const key = student ? JSON.stringify([student.collegeId, student.email]) : null
 const [attempt, setAttempt] = useState(0)
 const [state, setState] = useState<KeyedState<T>>({ key: null, value: { kind: 'loading' } })
 const retry = useCallback(() => {
  if (clearOnRetry) setState({ key, value: { kind: 'loading' } })
  setAttempt(value => value + 1)
 }, [clearOnRetry, key])
 useEffect(() => {
  if (!key) return
  const controller = new AbortController()
  let active = true
  void load(controller.signal).then(data => {
   if (active) setState({ key, value: { kind: 'ready', data } })
  }).catch((error: unknown) => {
   if (!active) return
   const status = typeof error === 'object' && error !== null && 'status' in error && typeof error.status === 'number' ? error.status : null
   if (status === 401 || status === 403) {
    setState({ key, value: { kind: 'unauthorized', status } })
    void refresh()
   } else setState({ key, value: { kind: 'error', status } })
  })
  return () => { active = false; controller.abort() }
 }, [attempt, key, load, refresh])
 return { state: key && state.key === key ? state.value : { kind: 'loading' } as ResourceState<T>, retry, attemptedRetry: !!key && state.key === key && attempt > 0 }
}
