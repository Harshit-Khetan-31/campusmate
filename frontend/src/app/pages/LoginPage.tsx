import { useMutation } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { ApiFailure, MAIN_SITE, onWaking, wakeServer } from '../../api/client'
import { demoLogin, login, register } from '../../api/endpoints'
import { hasToken } from '../../auth/session'
import { useAuth } from '../../auth/useAuth'
import { Btn } from '../../components/ui'
import { LoginMate } from '../LoginMate'
import { preloadAppScreens } from '../pageFiles'

/** Failures the student cannot fix by retyping, so Mate must not blame their details. */
const NOT_THE_DETAILS = ['NETWORK', 'SERVER_STARTING', 'WRONG_ADDRESS', 'BAD_REPLY', 'INTERNAL_ERROR', 'RATE_LIMITED']

function LoginError({ error, page }: { error: Error; page: string }) {
  return (
    <p className="text-chalk-red" role="alert">
      {error.message}
      {error instanceof ApiFailure && error.code === 'WRONG_ADDRESS' && (
        <> <a className="text-chalk-yellow underline underline-offset-4" href={MAIN_SITE + page}>Open the main site</a></>
      )}
    </p>
  )
}

export default function LoginPage({ register: isRegister = false }: { register?: boolean }) {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [keep, setKeep] = useState(true)
  const [alreadyIn] = useState(hasToken) // checked once: signing in below decides itself where to go
  useEffect(wakeServer, [])
  // Download the app screens while the student types, so the first screen after login appears at once.
  useEffect(() => { void preloadAppScreens() }, [])
  const [focus, setFocus] = useState<'name' | 'email' | 'password' | null>(null)
  const [show, setShow] = useState(false)
  const [waking, setWaking] = useState(false)
  useEffect(() => onWaking(setWaking), [])

  const submit = useMutation({
    mutationFn: () => (isRegister ? register(name, email, password, keep) : login(email, password, keep)),
    onSuccess: (r) => {
      signIn(r, keep)
      navigate(r.user.hasData ? '/app' : '/app/welcome')
    },
  })
  const demo = useMutation({
    mutationFn: demoLogin,
    onSuccess: (r) => {
      signIn(r)
      navigate('/app')
    },
  })
  const err = submit.error instanceof ApiFailure ? submit.error : null
  const look = focus === 'email' ? email.length / 30 : focus === 'name' ? name.length / 30 : 0.5
  const line = submit.isPending ? (waking ? 'Waking the server. The first login after a break takes a moment, hang on...' : 'Opening your board...')
    : err?.code === 'WRONG_ADDRESS' ? 'Wrong door! Your board is at our main address.'
      : err && NOT_THE_DETAILS.includes(err.code) ? 'That one is not on you. See the note below.'
      : submit.error ? 'Hmm, that did not work. Check the details and try again?'
      : focus === 'password' ? (show ? 'Okay, peeking. Only this once.' : 'Not looking, promise.')
        : focus === 'email' && email ? (email.includes('@') ? 'Looks like a proper email.' : 'Keep going...')
          : focus === 'name' && name ? `Nice to meet you, ${name.split(' ')[0]}.`
            : isRegister ? 'New here? Make an account, and your data stays yours.' : 'Welcome back. Log in and I\'ll pull up your board.'

  if (alreadyIn) return <Navigate to="/app" replace />

  const field = 'mt-1 min-h-12 w-full rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-4 text-base text-chalk focus:border-chalk-yellow focus:outline-none'
  return (
    <main className="mx-auto grid min-h-screen max-w-md content-center gap-8 px-5 py-10">
      <Link to="/" className="chalk-rough font-chalk text-4xl font-bold">CampusMate</Link>
      <div className="flex items-center gap-4">
        <LoginMate look={look} cover={focus === 'password'} peek={show} sad={!!submit.error && !submit.isPending} />
        <p key={line} className="animate-[fadein_.3s_ease-out] font-hand text-xl leading-snug md:text-2xl" aria-live="polite">{line}</p>
      </div>
      <form className="chalk-panel grid gap-4 p-6" onSubmit={(e) => { e.preventDefault(); submit.mutate() }}>
        {isRegister && (
          <label className="font-hand text-lg">Your name
            <input className={field} value={name} onChange={(e) => setName(e.target.value)} onFocus={() => setFocus('name')} onBlur={() => setFocus(null)} required maxLength={100} autoComplete="name" />
            {err?.fields.name && <span className="text-sm text-chalk-red">{err.fields.name}</span>}
          </label>
        )}
        <label className="font-hand text-lg">Email
          <input className={field} type="email" value={email} onChange={(e) => setEmail(e.target.value)} onFocus={() => setFocus('email')} onBlur={() => setFocus(null)} required autoComplete="email" />
          {err?.fields.email && <span className="text-sm text-chalk-red">{err.fields.email}</span>}
        </label>
        <label className="font-hand text-lg">Password
          <span className="relative block">
            <input className={`${field} pr-20`} type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} required
              onFocus={() => setFocus('password')} onBlur={() => setFocus(null)}
              minLength={isRegister ? 8 : undefined} autoComplete={isRegister ? 'new-password' : 'current-password'} />
            <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => setShow((v) => !v)}
              className="absolute top-1/2 right-2 min-h-10 -translate-y-1/2 px-3 font-ui text-sm text-chalk-dim hover:text-chalk"
              aria-label={show ? 'Hide password' : 'Show password'}>{show ? 'Hide' : 'Show'}</button>
          </span>
          {isRegister && password.length > 0 && (
            <span className={`mt-1 block text-sm ${password.length >= 8 ? 'text-chalk-green' : 'text-chalk-dim'}`}>
              {password.length >= 8 ? 'Strong enough.' : `${8 - password.length} more characters`}
            </span>
          )}
          {err?.fields.password && <span className="text-sm text-chalk-red">Password {err.fields.password}</span>}
        </label>
        <label className="flex min-h-11 cursor-pointer items-start gap-3">
          <input type="checkbox" checked={keep} onChange={(e) => setKeep(e.target.checked)} className="mt-1 size-5 shrink-0 accent-chalk-yellow" />
          <span>
            <span className="font-hand text-lg">Keep me signed in on this device</span>
            <span className="block text-sm text-chalk-dim">Turn this off on a shared computer.</span>
          </span>
        </label>
        {submit.error && !err?.fields.email && !err?.fields.password && !err?.fields.name && (
          <LoginError error={submit.error} page={isRegister ? '/register' : '/login'} />
        )}
        <Btn variant="main" type="submit" disabled={submit.isPending}>
          {submit.isPending ? 'One sec...' : isRegister ? 'Create my account' : 'Log in'}
        </Btn>
        <p className="text-center text-sm text-chalk-dim">
          {isRegister ? <>Already have an account? <Link className="text-chalk underline" to="/login">Log in</Link></>
            : <>First time? <Link className="text-chalk underline" to="/register">Create an account</Link></>}
        </p>
      </form>
      <div className="text-center">
        <Btn onClick={() => demo.mutate()} disabled={demo.isPending}>
          {demo.isPending ? 'Setting up the sample class...' : 'Just looking? Try with sample data'}
        </Btn>
        {demo.error && <div className="mt-2"><LoginError error={demo.error} page="/login" /></div>}
      </div>
    </main>
  )
}
