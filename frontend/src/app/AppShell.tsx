import { Suspense, useEffect, useState } from 'react'
import { Link, NavLink, Navigate, Outlet, useLocation } from 'react-router-dom'
import { renewLogin } from '../api/endpoints'
import { hasToken } from '../auth/session'
import { useAuth } from '../auth/useAuth'
import { StaleNote } from '../components/StaleNote'
import { ErrorBox, MateFace, Skeleton } from '../components/ui'
import ChatPanel from '../mate/ChatPanel'

const NAV = [
  { to: '/app', label: 'Today', end: true },
  { to: '/app/attendance', label: 'Attendance' },
  { to: '/app/planner', label: 'Bunk planner' },
  { to: '/app/work', label: 'Work' },
  { to: '/app/gpa', label: 'GPA' },
]

/** Five places only, plus Mate one tap away. Everything else lives behind "Your data". */
export default function AppShell() {
  const { user, fresh, loading, error, signOut } = useAuth()
  const location = useLocation()
  const [sheet, setSheet] = useState(false)
  const [menu, setMenu] = useState(false)

  useEffect(() => {
    setSheet(false)
    setMenu(false)
  }, [location.pathname])

  // Once per visit, after the server has answered: a kept login older than a day gets a fresh 30 days.
  const signedIn = !!user
  useEffect(() => { if (signedIn) void renewLogin() }, [signedIn])

  if (!hasToken()) return <Navigate to="/login" replace />
  if (loading) return <div className="mx-auto max-w-5xl p-6"><Skeleton what="your account" /></div>
  // A failed refresh keeps the saved account on screen; an expired login is already handled by hasToken above.
  if (!user) return <div className="p-6"><ErrorBox error={error ?? new Error('Please log in again.')} retry={signOut} /></div>

  const onboardingFree = ['/app/welcome', '/app/data', '/app/chat', '/app/gpa'].includes(location.pathname)
  // Only the server's own answer may send someone to the welcome steps: they may have added data on another device.
  if (fresh && !user.hasData && !onboardingFree) return <Navigate to="/app/welcome" replace />

  const navClass = ({ isActive }: { isActive: boolean }) =>
    `block rounded-sm px-4 py-2.5 font-hand text-lg transition ${isActive ? 'bg-chalk/10 text-chalk-yellow' : 'text-chalk hover:text-chalk-yellow'}`

  return (
    <div className="min-h-screen md:flex">
      <aside className="hidden w-60 shrink-0 flex-col border-r-[10px] border-wood bg-board-dark/60 md:flex">
        <Link to="/app" className="chalk-rough px-6 pt-7 pb-6 font-chalk text-3xl font-bold">CampusMate</Link>
        <nav aria-label="Main" className="flex flex-col gap-1 px-3">
          {NAV.map((n) => <NavLink key={n.to} to={n.to} end={n.end} className={navClass}>{n.label}</NavLink>)}
          <NavLink to="/app/chat" className={navClass}>Ask Mate</NavLink>
        </nav>
        <div className="mt-auto border-t chalk-line p-4">
          <div className="font-hand text-lg">{user.name}</div>
          <div className="text-xs text-chalk-dim">{user.demo ? 'Demo account with sample data' : user.email} · rule {user.thresholdPercent}%{user.clearPercent ? `, clear at ${user.clearPercent}%+` : ''}</div>
          <div className="mt-3 flex flex-col items-start gap-1 text-sm">
            <Link to="/app/data" className="text-chalk-dim hover:text-chalk">Your data and attendance rule</Link>
            <button onClick={signOut} className="text-chalk-dim hover:text-chalk">Sign out</button>
          </div>
        </div>
      </aside>

      <header className="flex items-center justify-between border-b-[6px] border-wood px-4 py-3 md:hidden">
        <Link to="/app" className="chalk-rough font-chalk text-2xl font-bold">CampusMate</Link>
        <button onClick={() => setMenu((m) => !m)} aria-expanded={menu} className="min-h-11 px-3 font-hand text-lg">
          {user.name.split(' ')[0]}
        </button>
        {menu && (
          <div className="chalk-panel absolute right-3 top-14 z-30 flex flex-col gap-2 bg-board p-4 text-sm">
            <Link to="/app/data">Your data and attendance rule</Link>
            <button onClick={signOut} className="text-left">Sign out</button>
          </div>
        )}
      </header>

      <main className="mx-auto w-full max-w-5xl flex-1 px-4 pt-6 pb-40 md:px-10 md:pt-10 md:pb-28">
        {/* Own boundary: the menu stays on screen while a page file loads. */}
        <StaleNote />
        <Suspense fallback={<Skeleton what="the page" />}><Outlet /></Suspense>
      </main>

      <nav aria-label="Main" className="fixed inset-x-0 bottom-0 z-20 grid grid-cols-5 border-t-[6px] border-wood bg-board-dark md:hidden">
        {NAV.map((n) => (
          <NavLink key={n.to} to={n.to} end={n.end}
            className={({ isActive }) => `py-3 text-center font-hand text-sm ${isActive ? 'text-chalk-yellow' : 'text-chalk'}`}>
            {n.label === 'Bunk planner' ? 'Planner' : n.label}
          </NavLink>
        ))}
      </nav>

      {location.pathname !== '/app/chat' && (
        <button
          onClick={() => setSheet(true)}
          className="fixed right-4 bottom-20 z-20 flex min-h-12 items-center gap-2 rounded-full border-2 border-chalk-yellow bg-board-dark py-1.5 pr-4 pl-1.5 font-hand text-lg text-chalk-yellow shadow-lg md:bottom-8"
        >
          <MateFace size={36} mood="chill" /> Ask Mate
        </button>
      )}

      {sheet && (
        <div className="fixed inset-0 z-40 flex justify-end bg-black/40" onClick={() => setSheet(false)}>
          <div role="dialog" aria-label="Chat with Mate" onClick={(e) => e.stopPropagation()}
            className="flex h-full w-full max-w-md flex-col border-l-[10px] border-wood bg-board">
            <div className="flex items-center justify-between border-b chalk-line px-4 py-3">
              <span className="font-chalk text-2xl font-bold">Mate</span>
              <button onClick={() => setSheet(false)} className="min-h-11 px-3 font-hand text-lg text-chalk-dim">Close</button>
            </div>
            <ChatPanel compact />
          </div>
        </div>
      )}
    </div>
  )
}
