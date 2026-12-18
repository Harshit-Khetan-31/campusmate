import { useEffect, useState } from 'react'
import { getHealth } from './api/client'

// T0 placeholder: proves the frontend builds and can reach the backend. Replaced by routes in T4/T5.
export default function App() {
  const [status, setStatus] = useState<'checking' | 'up' | 'down'>('checking')

  useEffect(() => {
    getHealth()
      .then((h) => setStatus(h.status === 'UP' ? 'up' : 'down'))
      .catch(() => setStatus('down'))
  }, [])

  return (
    <main className="grid min-h-screen place-items-center border-[16px] border-wood p-6 text-center">
      <div>
        <h1 className="font-chalk text-6xl font-bold md:text-8xl">CampusMate</h1>
        <p className="mt-4 font-hand text-xl text-chalk-dim">Setting up the classroom.</p>
        <p className="mt-8 font-hand text-lg" role="status">
          Backend:{' '}
          {status === 'checking' && 'checking...'}
          {status === 'up' && <span className="text-chalk-green">up and running</span>}
          {status === 'down' && <span className="text-chalk-red">not reachable yet</span>}
        </p>
      </div>
    </main>
  )
}
