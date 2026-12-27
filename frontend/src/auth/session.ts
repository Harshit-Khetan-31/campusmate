// Where the login token lives on this device. Everything about keeping, sharing between tabs and ending a login is here.
// Kept ("keep me signed in"): localStorage, survives closing the browser. Not kept: sessionStorage, gone with the tab.

const TOKEN = 'cm.token'
const SIGNED_OUT = 'cm.signedOut'
const STARTED = 'cm.startedAt' // this device's clock, to compare with SIGNED_OUT

/** The token's own notes. Only used for tidying up in the browser (whose token, how old, expired); Java checks the token. */
function notes(t: string): { sub?: string; iat?: number; exp?: number } {
  try {
    return JSON.parse(atob(t.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')))
  } catch {
    return {}
  }
}

/** The token kept in one place, or null. One that has expired, or was signed out while its tab was closed, is removed. */
function stored(place: Storage): string | null {
  const t = place.getItem(TOKEN)
  if (t === null) return null
  const missedSignOut = place === sessionStorage && Number(place.getItem(STARTED) ?? 0) < Number(localStorage.getItem(SIGNED_OUT) ?? 0)
  if ((notes(t).exp ?? 0) * 1000 > Date.now() && !missedSignOut) return t
  place.removeItem(TOKEN)
  return null
}

let token: string | null = stored(sessionStorage)
let store: Storage = sessionStorage
if (token === null) {
  token = stored(localStorage)
  if (token !== null) store = localStorage
}

let tokenChanged: () => void = () => undefined
/** Called when a login starts or ends (not when it is only renewed). */
export function onTokenChange(listener: () => void) { tokenChanged = listener }

/** The saved answers in lastKnown.ts use the same place as the token, so both end together. */
export const loginStorage = () => store
export const getToken = () => token
export const hasToken = () => token !== null
/** Whose login this is, to label saved answers. */
export const studentId = () => (token === null ? null : notes(token).sub ?? null)
/** False when another tab has ended or replaced this login and this tab has not noticed yet. */
export const stillCurrent = () => token !== null && store.getItem(TOKEN) === token
const isKept = () => token !== null && store === localStorage

export function startLogin(next: string, keep: boolean) {
  forgetEverywhere()
  store = keep ? localStorage : sessionStorage
  token = next
  store.setItem(TOKEN, next)
  if (!keep) store.setItem(STARTED, String(Date.now()))
}

function forgetEverywhere() {
  token = null
  sessionStorage.removeItem(TOKEN)
  localStorage.removeItem(TOKEN)
  tokenChanged()
}

/** The student signed out: this tab, and every other open tab of the site in this browser.
 *  The full page load also drops answers that are still on their way, so they can never show up for the next student. */
export function endLogin() {
  forgetEverywhere()
  localStorage.setItem(SIGNED_OUT, String(Date.now()))
  window.location.replace('/')
}

// A tab can sleep in the background and miss what other tabs did. So before changing the shared place, the functions below
// check that it still holds this tab's own token; otherwise a tab waking up late could wipe a newer login.

/** The server refused this token. */
export function tokenRefused(used: string) {
  if (used !== token) return
  if (!stillCurrent()) return window.location.reload() // another tab has a newer login: use that one
  token = null
  store.removeItem(TOKEN) // only this login: another tab may have its own
  tokenChanged()
  window.location.replace('/login') // a full page load, so nothing of the old login stays on screen
}

/** Swaps in a renewed token for the same login; the saved answers stay. */
export function replaceToken(old: string, next: string) {
  if (old !== token || !stillCurrent()) return
  token = next
  store.setItem(TOKEN, next)
}

const DAY = 24 * 60 * 60 * 1000
export const renewalDue = () => isKept() && Date.now() - (notes(token ?? '').iat ?? 0) * 1000 > DAY

// "storage" events only reach the OTHER tabs, so this keeps them in step with the tab where something happened.
window.addEventListener('storage', (e) => {
  if (e.storageArea !== localStorage || token === null) return
  if (e.key === SIGNED_OUT) {
    // The tab that signed out has already emptied localStorage; only this tab's own login is left to remove.
    token = null
    sessionStorage.removeItem(TOKEN)
    tokenChanged()
    window.location.reload()
  } else if (e.key === TOKEN && store === localStorage) {
    if (e.newValue !== null && notes(e.newValue).sub === notes(token).sub) token = e.newValue // renewed elsewhere
    else window.location.reload() // ended, or another student signed in: start clean with what is stored now
  }
})
