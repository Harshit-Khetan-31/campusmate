// The only place the frontend talks to the backend (frontend-conventions skill).
// Base URL from VITE_API_URL; local default is the Spring Boot dev server.

export const API_URL: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api'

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

let token: string | null = sessionStorage.getItem('cm.token')

export function setToken(next: string | null) {
  token = next
  if (next) sessionStorage.setItem('cm.token', next)
  else sessionStorage.removeItem('cm.token')
}

export function authHeader(): Record<string, string> {
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export const hasToken = () => token !== null

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')

  let res: Response
  try {
    res = await fetch(`${API_URL}${path}`, { ...init, headers })
  } catch {
    throw new ApiFailure({ code: 'NETWORK', message: 'Could not reach the server. It may be waking up, try again in a minute.' })
  }

  const body = (await res.json().catch(() => null)) as ApiEnvelope<T> | null
  if (res.status === 401) setToken(null)
  if (!body) throw new ApiFailure({ code: 'INTERNAL_ERROR', message: 'Unexpected response from the server.' })
  if (!body.success || body.error) throw new ApiFailure(body.error ?? { code: 'INTERNAL_ERROR', message: 'Request failed.' })
  return body.data as T
}

export const getHealth = () => api<{ status: string }>('/health')
