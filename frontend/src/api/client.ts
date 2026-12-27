// The only place the frontend talks to the backend (frontend-conventions skill).
// Production: same-origin "/api", which Vercel forwards to the Render backend (frontend/vercel.json). The browser then only
// ever talks to the site's own address, so networks that block *.onrender.com (some college/hostel Wi-Fi) still work,
// and there is no CORS step. Local dev: VITE_API_URL or the Spring Boot dev server.
export const API_URL: string = import.meta.env.PROD
  ? (import.meta.env.VITE_API_DIRECT === '1' && import.meta.env.VITE_API_URL ? import.meta.env.VITE_API_URL : '/api')
  : import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api'

export type ApiError = { code: string; message: string; fields?: Record<string, string> }
export type ApiEnvelope<T> = { success: boolean; data: T | null; error: ApiError | null }

export class ApiFailure extends Error {
  readonly code: string
  readonly fields: Record<string, string>
  constructor(error: ApiError) {
    super(error.message)
    this.code = error.code
    this.fields = error.fields ?? {}
  }
}

/** Where the login lives. The saved answers in lastKnown.ts use the same place, so both end together. */
export const loginStorage: Storage = sessionStorage
let token: string | null = loginStorage.getItem('cm.token')

let tokenChanged: () => void = () => undefined
export function onTokenChange(listener: () => void) { tokenChanged = listener }

export function setToken(next: string | null) {
  token = next
  if (next) loginStorage.setItem('cm.token', next)
  else loginStorage.removeItem('cm.token')
  tokenChanged()
}

export function authHeader(): Record<string, string> {
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export const hasToken = () => token !== null

// The free backend sleeps after 15 idle minutes and takes one to three minutes to wake (141 s and 174 s measured live). While it wakes, requests fail
// (network error, or Render's own 502/503 page without CORS headers). We retry quietly for up to 200 seconds and tell
// any listener (the WakeBanner) so the student sees "waking up" instead of an error.
const WAKE_LIMIT_MS = 200_000
const wakeListeners = new Set<(waking: boolean) => void>()
let wakingRequests = 0
function setWaking(delta: number) {
  const before = wakingRequests > 0
  wakingRequests = Math.max(0, wakingRequests + delta)
  if (before !== wakingRequests > 0) wakeListeners.forEach((l) => l(wakingRequests > 0))
}
export function onWaking(listener: (waking: boolean) => void) {
  wakeListeners.add(listener)
  return () => { wakeListeners.delete(listener) }
}
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

async function fetchWaking(url: string, init: RequestInit): Promise<Response> {
  const until = Date.now() + WAKE_LIMIT_MS
  let waking = false
  // A sleeping backend often just hangs for 20-40 s instead of failing, so show the banner when a request is slow.
  // (Not for uploads: reading a photo legitimately takes a while and is not a wake-up.)
  const slow = init.body instanceof FormData ? undefined : setTimeout(() => { if (!waking) { waking = true; setWaking(1) } }, 4000)
  try {
    for (let attempt = 0; ; attempt++) {
      try {
        const res = await fetch(url, init)
        const ours = (res.headers.get('content-type') ?? '').includes('application/json')
        // Our own API always answers JSON; a 502/503/504 without JSON is the host saying "still starting".
        if (ours || ![502, 503, 504].includes(res.status) || Date.now() > until) return res
      } catch (e) {
        if (Date.now() > until) throw e
      }
      if (!waking) { waking = true; setWaking(1) }
      await sleep(Math.min(6000, 1500 + attempt * 1000))
    }
  } finally {
    if (slow) clearTimeout(slow)
    if (waking) setWaking(-1)
  }
}

/** Starts waking the backend early (homepage, login page) so it is ready by the time the student clicks. */
export function wakeServer() {
  fetch(`${API_URL}/health`).catch(() => undefined)
}

/** The one address the backend accepts requests from (FRONTEND_ORIGIN on Render). Change both together. */
export const MAIN_SITE = 'https://campusmate-app-silk.vercel.app'

/** A reply that is not JSON did not come from our API code. Say what really happened instead of always "still starting". */
function explainForeignReply(status: number): ApiError {
  if ([502, 503, 504].includes(status)) return { code: 'SERVER_STARTING', message: 'The server is still starting. Try again in a minute.' }
  // Spring refuses other addresses with a plain-text 403 (CORS). Trying again never helps there.
  if (status === 403 && import.meta.env.PROD && window.location.origin !== MAIN_SITE) {
    return { code: 'WRONG_ADDRESS', message: "This is not CampusMate's main address, so the server does not accept it." }
  }
  return { code: 'BAD_REPLY', message: `Something went wrong on our side (code ${status}). Please try again later.` }
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')

  let res: Response
  try {
    res = await fetchWaking(`${API_URL}${path}`, { ...init, headers })
  } catch {
    throw new ApiFailure({ code: 'NETWORK', message: 'Could not reach the server. Check your internet connection and try again.' })
  }

  const body = (await res.json().catch(() => null)) as ApiEnvelope<T> | null
  if (res.status === 401) setToken(null)
  if (!body) throw new ApiFailure(explainForeignReply(res.status))
  if (!body.success || body.error) throw new ApiFailure(body.error ?? { code: 'INTERNAL_ERROR', message: 'Request failed.' })
  return body.data as T
}

export const getHealth = () => api<{ status: string }>('/health')
