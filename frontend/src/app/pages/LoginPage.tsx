import { useMutation } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiFailure, wakeServer } from '../../api/client'
import { demoLogin, login, register } from '../../api/endpoints'
import { useAuth } from '../../auth/useAuth'
import { Btn, MateSays } from '../../components/ui'

export default function LoginPage({ register: isRegister = false }: { register?: boolean }) {
  const { signIn } = useAuth()
  const navigate = useNavigate()
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  useEffect(wakeServer, [])

  const submit = useMutation({
    mutationFn: () => (isRegister ? register(name, email, password) : login(email, password)),
    onSuccess: (r) => {
      signIn(r)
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

  const field = 'mt-1 min-h-12 w-full rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-4 text-base text-chalk focus:border-chalk-yellow focus:outline-none'
  return (
    <main className="mx-auto grid min-h-screen max-w-md content-center gap-8 px-5 py-10">
      <Link to="/" className="chalk-rough font-chalk text-4xl font-bold">CampusMate</Link>
      <MateSays mood="chill">
        {isRegister ? 'New here? Make an account, and your data stays yours.' : 'Welcome back. Log in and I\'ll pull up your board.'}
      </MateSays>
      <form className="chalk-panel grid gap-4 p-6" onSubmit={(e) => { e.preventDefault(); submit.mutate() }}>
        {isRegister && (
          <label className="font-hand text-lg">Your name
            <input className={field} value={name} onChange={(e) => setName(e.target.value)} required maxLength={100} autoComplete="name" />
            {err?.fields.name && <span className="text-sm text-chalk-red">{err.fields.name}</span>}
          </label>
        )}
        <label className="font-hand text-lg">Email
          <input className={field} type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoComplete="email" />
          {err?.fields.email && <span className="text-sm text-chalk-red">{err.fields.email}</span>}
        </label>
        <label className="font-hand text-lg">Password
          <input className={field} type="password" value={password} onChange={(e) => setPassword(e.target.value)} required
            minLength={isRegister ? 8 : undefined} autoComplete={isRegister ? 'new-password' : 'current-password'} />
          {err?.fields.password && <span className="text-sm text-chalk-red">Password {err.fields.password}</span>}
        </label>
        {submit.error && !err?.fields.email && !err?.fields.password && !err?.fields.name && (
          <p className="text-chalk-red" role="alert">{submit.error.message}</p>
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
        {demo.error && <p className="mt-2 text-chalk-red">{demo.error.message}</p>}
      </div>
    </main>
  )
}
