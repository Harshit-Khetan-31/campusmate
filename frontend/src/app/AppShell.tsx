import { Suspense, useEffect, useState } from 'react'
import { Link, NavLink, Navigate, Outlet, useLocation } from 'react-router-dom'
import { renewLogin } from '../api/endpoints'
import type { User } from '../api/types'
import { hasToken } from '../auth/session'
import { useAuth } from '../auth/useAuth'
import { Icon, type IconName } from '../components/icons'
import { MotionRoot, PageWipe } from '../components/motion'
import { Sheet } from '../components/Sheet'
import { StaleNote } from '../components/StaleNote'
import { ToastProvider } from '../components/Toast'
import { ErrorBox, MateFace, Skeleton } from '../components/ui'
import ChatPanel from '../mate/ChatPanel'

type Place = { to: string; label: string; icon: IconName; end?: boolean }
const NAV: Place[] = [
  { to: '/app', label: 'Today', icon: 'today', end: true },
  { to: '/app/attendance', label: 'Attendance', icon: 'attendance' },
  { to: '/app/planner', label: 'Bunk planner', icon: 'planner' },
  { to: '/app/work', label: 'Work', icon: 'work' },
  { to: '/app/gpa', label: 'GPA', icon: 'gpa' },
]
/** On a phone the bar holds four places; the rest are behind "More". */
const BAR = NAV.slice(0, 4)
const MORE: Place[] = [NAV[4], { to: '/app/data', label: 'Your data and attendance rule', icon: 'data' }]

const ruleLine = (u: User) => `Rule ${u.thresholdPercent}%${u.clearPercent ? `, clear at ${u.clearPercent}% or more` : ''}`

export default function AppShell() {
  const { user, fresh, loading, error, signOut } = useAuth()
  const location = useLocation()
  const [open, setOpen] = useState<'mate' | 'more' | null>(null)

  useEffect(() => setOpen(null), [location.pathname])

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

  const onChat = location.pathname === '/app/chat'
  const sideLink = ({ isActive }: { isActive: boolean }) =>
    `flex min-h-11 items-center gap-3 rounded-sm border-l-4 px-3 font-hand text-lg transition ${isActive ? 'border-chalk-yellow bg-chalk/10 text-chalk-yellow' : 'border-transparent text-chalk hover:bg-chalk/5 hover:text-chalk-yellow'}`
  const barItem = (active: boolean) =>
    `flex min-h-14 flex-col items-center justify-center gap-0.5 border-t-2 font-hand text-sm ${active ? 'border-chalk-yellow text-chalk-yellow' : 'border-transparent text-chalk'}`
  const inMore = MORE.some((p) => p.to === location.pathname)

  return (
    <MotionRoot>
      <ToastProvider>
        <div className="min-h-screen md:flex">
          <aside className="sticky top-0 hidden h-screen w-60 shrink-0 flex-col overflow-y-auto border-r-[10px] border-wood bg-board-dark/60 md:flex">
            <Link to="/app" className="px-5 pt-7 pb-6 font-chalk text-3xl font-bold">CampusMate</Link>
            <nav aria-label="Main" className="grid gap-1 px-3">
              {NAV.map((n) => <NavLink key={n.to} to={n.to} end={n.end} className={sideLink}><Icon name={n.icon} />{n.label}</NavLink>)}
              <NavLink to="/app/data" className={sideLink}><Icon name="data" />Your data</NavLink>
            </nav>
            {!onChat && (
              <button onClick={() => setOpen('mate')} className="mx-3 mt-5 flex min-h-14 items-center gap-3 rounded-sm border-2 border-chalk-yellow px-3 font-hand text-xl text-chalk-yellow transition hover:bg-chalk-yellow/10">
                <MateFace size={38} mood="chill" /> Ask Mate
              </button>
            )}
            <div className="mt-auto border-t chalk-line p-4">
              <div className="font-hand text-lg">{user.name}</div>
              <div className="text-sm break-words text-chalk-dim">{user.demo ? 'Guest with sample data' : user.email}</div>
              <div className="text-sm text-chalk-dim">{ruleLine(user)}</div>
              <button onClick={signOut} className="mt-2 flex min-h-11 items-center gap-2 text-sm text-chalk-dim hover:text-chalk"><Icon name="exit" size={18} />Sign out</button>
            </div>
          </aside>

          <header className="sticky top-0 z-20 flex items-center justify-between border-b-[6px] border-wood bg-board-dark px-4 py-2 md:hidden">
            <Link to="/app" className="font-chalk text-2xl font-bold">CampusMate</Link>
            {!onChat && (
              <button onClick={() => setOpen('mate')} className="flex min-h-11 items-center gap-2 rounded-full border-2 border-chalk-yellow pr-3.5 pl-1 font-hand text-chalk-yellow">
                <MateFace size={32} mood="chill" /> Ask Mate
              </button>
            )}
          </header>

          <main className="mx-auto w-full max-w-6xl min-w-0 flex-1 px-4 pt-6 pb-28 md:px-8 md:pt-9 md:pb-12">
            <StaleNote />
            {/* Own boundary: the menu stays on screen while a page file loads. */}
            <Suspense fallback={<Skeleton what="the page" />}><PageWipe id={location.pathname}><Outlet /></PageWipe></Suspense>
          </main>

          <nav aria-label="Main" className="fixed inset-x-0 bottom-0 z-20 grid grid-cols-5 border-t-[6px] border-wood bg-board-dark pb-[env(safe-area-inset-bottom)] md:hidden">
            {BAR.map((n) => (
              <NavLink key={n.to} to={n.to} end={n.end} className={({ isActive }) => barItem(isActive)}>
                <Icon name={n.icon} />{n.label === 'Bunk planner' ? 'Planner' : n.label}
              </NavLink>
            ))}
            <button onClick={() => setOpen('more')} className={barItem(inMore)}><Icon name="more" />More</button>
          </nav>

          {open === 'mate' && <Sheet title="Mate" onClose={() => setOpen(null)}><ChatPanel compact /></Sheet>}
          {open === 'more' && (
            <Sheet title={user.name} side="bottom" onClose={() => setOpen(null)}>
              <div className="grid gap-1 p-3 pb-6">
                <p className="px-3 pb-2 text-sm break-words text-chalk-dim">{user.demo ? 'Guest with sample data' : user.email} · {ruleLine(user)}</p>
                {/* onClick too: tapping the page you are already on must also close the panel */}
                {MORE.map((n) => <NavLink key={n.to} to={n.to} onClick={() => setOpen(null)} className={sideLink}><Icon name={n.icon} />{n.label}</NavLink>)}
                <button onClick={signOut} className={sideLink({ isActive: false })}><Icon name="exit" />Sign out</button>
              </div>
            </Sheet>
          )}
        </div>
      </ToastProvider>
    </MotionRoot>
  )
}
