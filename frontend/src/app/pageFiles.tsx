import { Component, type ReactNode } from 'react'
import { Btn } from '../components/ui'

// Every page is a separate file that loads when it is needed. This file handles the cases where one can't be loaded.

let preloading = false

/** Downloads the app screens while the student types on the login page. A failure here is silent: the page asks again later. */
export async function preloadAppScreens() {
  preloading = true
  await Promise.allSettled([import('./AppShell'), import('./pages/TodayPage')])
  preloading = false
}

/**
 * After a new deploy, a tab that was left open asks for page files that no longer exist. Reload once to get the new version.
 * The time check stops a reload loop when the network itself is the problem.
 */
export function reloadOnMissingPageFile() {
  window.addEventListener('vite:preloadError', () => {
    if (preloading) return // never reload while someone is filling in the login form
    const last = Number(sessionStorage.getItem('cm.reloaded') ?? 0)
    if (Date.now() - last < 30_000) return
    sessionStorage.setItem('cm.reloaded', String(Date.now()))
    window.location.reload()
  })
}

/** Shows a message and a button instead of a blank screen when a page can't be shown. */
export class PageErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <div role="alert" className="flex flex-col items-start gap-4 p-6">
        <p className="font-hand text-xl">This page could not be loaded. Check your internet connection, then reload.</p>
        <Btn onClick={() => window.location.reload()}>Reload</Btn>
      </div>
    )
  }
}
