import { useQueryClient } from '@tanstack/react-query'
import { useCallback, useSyncExternalStore } from 'react'
import { isRestored } from '../api/lastKnown'

const time = new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit' })
const dayTime = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })

/** Says that the numbers on screen are saved ones, and from when, until Java's fresh answer replaces them. */
export function StaleNote() {
  const qc = useQueryClient()
  const cache = qc.getQueryCache()
  const subscribe = useCallback((cb: () => void) => cache.subscribe(cb), [cache])
  const snapshot = useSyncExternalStore(subscribe, () => {
    const old = cache.getAll().filter((q) => q.queryKey[0] !== 'me' && q.getObserversCount() > 0 && isRestored(q.state))
    if (old.length === 0) return ''
    return `${Math.min(...old.map((q) => q.state.dataUpdatedAt))}|${old.some((q) => q.state.fetchStatus !== 'idle') ? 'updating' : 'failed'}`
  })
  if (!snapshot) return null
  const [at, state] = snapshot.split('|')
  const date = new Date(Number(at))
  const when = (date.toDateString() === new Date().toDateString() ? time : dayTime).format(date)
  return (
    <p role="status" className="mb-4 font-hand text-chalk-yellow">
      {state === 'updating' ? `Last updated ${when}. Getting the latest...` : (
        <>
          Could not get the latest. These are your numbers from {when}.{' '}
          <button onClick={() => void qc.refetchQueries({ type: 'active' })} className="min-h-11 px-1 underline underline-offset-4">Try again</button>
        </>
      )}
    </p>
  )
}
