import type { QueryClient, QueryKey } from '@tanstack/react-query'
import { hasToken, loginStorage, onTokenChange, stillCurrent, studentId } from '../auth/session'

// Keeps the last answers from Java, so a reload shows the student's numbers at once while the free server wakes up.
// Nothing is calculated here. Restored answers are always fetched again, and StaleNote says how old they are until then.
// They live in the same storage as the login token and are wiped with it, so they never outlast the login.

const PREFIX = 'cm.last.'
const DAY = 24 * 60 * 60 * 1000
/** "sameDay" answers contain words like "today" or "3 days left", which are wrong tomorrow.
 *  Not listed on purpose: pending check-ins and today's timetable ("happening now"), which go wrong within the hour. */
const KEEP: Record<string, 'week' | 'sameDay'> = { me: 'week', summary: 'week', gpa: 'week', brief: 'sameDay', deadlines: 'sameDay', exams: 'sameDay' }
/** This file's address changes with every build, so an answer saved by an older version is never shown by a newer page. */
const BUILD = import.meta.url

type Saved = { build: string; who: string | null; key: QueryKey; data: unknown; at: number }

const nameOf = (key: QueryKey) => PREFIX + JSON.stringify(key)
const savedNames = (store: Storage) => Object.keys(store).filter((k) => k.startsWith(PREFIX))
const clearSaved = () => [sessionStorage, localStorage].forEach((store) => savedNames(store).forEach((k) => store.removeItem(k)))

function usable(s: Saved): boolean {
  const rule = KEEP[String(s.key[0])]
  if (!rule || s.build !== BUILD || s.who !== studentId()) return false
  const age = Date.now() - s.at
  if (age < 0 || age > 7 * DAY) return false
  return rule === 'week' || new Date(s.at).toDateString() === new Date().toDateString()
}

/** A restored answer has data but was never fetched by this page, so its update count is still 0. */
export const isRestored = (state: { data: unknown; dataUpdateCount: number }) => state.data !== undefined && state.dataUpdateCount === 0

export function keepLastKnown(qc: QueryClient) {
  const cache = qc.getQueryCache()

  if (hasToken()) {
    for (const name of savedNames(loginStorage())) {
      try {
        const s = JSON.parse(loginStorage().getItem(name) ?? '') as Saved
        if (!usable(s)) { loginStorage().removeItem(name); continue }
        cache.build(qc, { queryKey: s.key }, {
          data: s.data, dataUpdateCount: 0, dataUpdatedAt: s.at, error: null, errorUpdateCount: 0, errorUpdatedAt: 0,
          fetchFailureCount: 0, fetchFailureReason: null, fetchMeta: null, fetchStatus: 'idle', status: 'success',
          isInvalidated: true, // always ask Java again
        })
      } catch {
        loginStorage().removeItem(name)
      }
    }
  } else clearSaved()

  onTokenChange(clearSaved) // sign in, sign out, or an expired login

  cache.subscribe((event) => {
    if (event.type !== 'updated' || !(String(event.query.queryKey[0]) in KEEP)) return
    const name = nameOf(event.query.queryKey)
    // Something changed (check-in, import, "delete all my data"): the saved copy is out of date.
    if (event.action.type === 'invalidate') loginStorage().removeItem(name)
    if (event.action.type !== 'success' || !stillCurrent()) return
    const saved: Saved = { build: BUILD, who: studentId(), key: event.query.queryKey, data: event.query.state.data, at: event.query.state.dataUpdatedAt }
    try {
      loginStorage().setItem(name, JSON.stringify(saved))
    } catch {
      loginStorage().removeItem(name) // storage full: the page works without the saved copy
    }
  })
}
