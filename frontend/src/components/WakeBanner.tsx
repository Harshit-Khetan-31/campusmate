import { useEffect, useState } from 'react'
import { onWaking } from '../api/client'

/** Shown while the free backend wakes from sleep (requests are being retried, nothing is lost). */
export function WakeBanner() {
  const [waking, setWaking] = useState(false)
  const [seconds, setSeconds] = useState(0)
  useEffect(() => onWaking(setWaking), [])
  useEffect(() => {
    if (!waking) { setSeconds(0); return }
    const t = setInterval(() => setSeconds((s) => s + 1), 1000)
    return () => clearInterval(t)
  }, [waking])
  if (!waking) return null
  return (
    <div role="status" className="fixed inset-x-3 bottom-3 z-[60] mx-auto max-w-md rounded-sm border-2 border-chalk-yellow bg-board-dark/95 px-4 py-3 font-hand text-base text-chalk shadow-xl">
      Waking up the server{'.'.repeat((seconds % 3) + 1)} <span className="text-chalk-dim">It naps when nobody uses it and can take a minute or two to start. Hang on, I'll keep trying ({seconds}s).</span>
    </div>
  )
}
