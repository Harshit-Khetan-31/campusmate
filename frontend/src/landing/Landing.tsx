import { useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { wakeServer } from '../api/client'
import { demoLogin } from '../api/endpoints'
import { hasToken } from '../auth/session'
import { useAuth } from '../auth/useAuth'
import { createDust } from './dust'
import type { Draw } from './dust'
import { useNothingToShow } from '../components/RollCall'
import './landing.css'
import { YELLOW, due, end, examMarks, gpa, hero, heroDue, heroGpa, loadChalkFont, marks, mate, month, one, paintBoard, say } from './scenes'

const INTRO: Draw[] = [say('Roll no. 21?'), say('Present!', YELLOW)]
const HEROES: Draw[] = [hero, heroGpa, heroDue]
const STORY: Draw[] = [hero, marks, one, month, gpa, examMarks, due, mate, end]
/** Where a story scene sits in the dust engine: after the roll call and the three headlines. */
const at = (i: number) => INTRO.length + HEROES.length + i - 1
const LAST = STORY.length - 1

const COPY: { title: string; text: ReactNode }[] = [
  { title: 'Every class goes on the board.', text: <>31 attended, 9 missed. That is 77.5% in DBMS, and the college asks for 75%. One tap after each class keeps it up to date. <i>All numbers here belong to a sample student.</i></> },
  { title: 'So you know what you can skip.', text: 'Miss one and you are still fine. Miss two in a row and DBMS falls below 75%. Better to know that today than in the last week of the semester.' },
  { title: 'Then it finds the days you can go home.', text: 'It reads your timetable and holidays, then circles the days you can take fully off and still stay above the line in every subject.' },
  { title: 'Aiming for an 8.5?', text: 'CGPA 8.14 after two semesters. To finish at 8.5, this student needs an SGPA of 8.63 in each one that is left. Change the target and the road is drawn again.' },
  { title: 'Know your marks before the exam.', text: 'With 42 out of 50 in DBMS internals, an A+ takes 75 out of 100 in the end-sem. It is an estimate until you enter your own college\'s grading rules.' },
  { title: 'Everything due, in one list.', text: 'Assignments, lab records and exams, soonest first, with the days left on each. Tick it off when it is done.' },
  { title: 'Or just ask Mate.', text: <span className="hd-chat"><q>os ka kya scene hai</q><q>Thoda tight hai yaar, 67.5% pe hai. Next 12 classes attend kar le, 75% pe aa jayega.</q></span> },
]

const canDraw = () => !matchMedia('(prefers-reduced-motion: reduce)').matches && !!document.createElement('canvas').getContext('webgl2')

/** The homepage. Scrolling moves a duster across the board; the same chalk dust settles as the next answer. */
export default function Landing() {
  const [live, setLive] = useState(canDraw)
  useEffect(wakeServer, [])
  return live ? <LiveBoard onFail={() => setLive(false)} /> : <StillBoard />
}

function LiveBoard({ onFail }: { onFail: () => void }) {
  const fail = useRef(onFail)
  const root = useRef<HTMLDivElement>(null), board = useRef<HTMLCanvasElement>(null), chalk = useRef<HTMLCanvasElement>(null), duster = useRef<HTMLDivElement>(null)
  const [step, setStep] = useState(-1)

  useEffect(() => {
    const el = root.current!, cv = chalk.current!, dust = createDust(cv)
    if (!dust) { fail.current(); return }
    let line = 0, wipe = 0, wait = 0, lines = 0 // the headline: which question, how far its wipe is, how long it has stood, how many wipes so far
    let raf = 0, alive = true, built = false, t0 = 0, prev = 0, pos = 0, shown = -2, width = 0, height = 0, park = 0
    // The roll call plays once per visit and never makes anyone wait: scrolling or clicking skips it.
    let intro = sessionStorage.getItem('cm.roll') === '1' || scrollY > 40 ? 9 : 0
    const seen = () => { if (intro < 2.5) intro = Math.max(intro, 1.55); sessionStorage.setItem('cm.roll', '1') }
    const build = () => { width = cv.clientWidth; height = cv.clientHeight; paintBoard(board.current!); dust.build([...INTRO, ...HEROES, ...STORY.slice(1)]); built = true }
    const target = () => Math.min(LAST, Math.max(0, (scrollY / Math.max(1, el.offsetHeight - innerHeight)) * LAST))

    const frame = (now: number) => {
      raf = requestAnimationFrame(frame)
      if (!built || !duster.current) return
      const dt = Math.min(0.05, (now - (prev || now)) / 1000); prev = now; t0 += dt
      let a: number, b: number, T: number, dir: number
      if (intro < 2.6) {
        intro += dt
        // 0 to .7 question holds, .7 to 1.4 wipes to the answer, 1.7 to 2.6 wipes to the headline
        if (intro < 1.55) { a = 0; b = 1; T = Math.min(1, Math.max(0, (intro - 0.7) / 0.7)) } else { a = 1; b = 2; T = Math.min(1, Math.max(0, (intro - 1.7) / 0.9)) }
        dir = a % 2 ? -1 : 1
        if (intro >= 2.6) sessionStorage.setItem('cm.roll', '1')
      } else {
        const goal = target()
        // While nobody scrolls, the headline goes once through all three questions, then rests on the first.
        if (!wipe && lines < HEROES.length && goal < 0.02 && pos < 0.05 && (wait += dt) > 3.4) wipe = 0.001
        if (wipe) wipe += dt * (goal > 0.02 ? 2.6 : 1)
        if (wipe >= 1) { line = (line + 1) % HEROES.length; wipe = wait = 0; lines++ }
        if (wipe) {
          a = INTRO.length + line; b = INTRO.length + (line + 1) % HEROES.length; T = wipe; dir = line % 2 ? -1 : 1
        } else {
          pos += (goal - pos) * (1 - Math.exp(-dt * 7))
          const i = Math.min(LAST - 1, Math.floor(pos)), f = pos - i
          a = i ? at(i) : INTRO.length + line; b = at(i + 1); T = Math.min(1, Math.max(0, (f - 0.2) / 0.6)); dir = i % 2 ? -1 : 1
        }
      }
      dust.render(a, b, T, dir, t0, dt)

      // The duster leads the wipe, scrubbing up and down, and rests on the tray otherwise.
      const rest = width < 900 ? 0.22 : 0.12
      const busy = Math.min(1, Math.min(T, 1 - T) * 7), ease = busy * busy * (3 - 2 * busy)
      park += ((dir > 0 ? rest : 1 - rest) + (dir > 0 ? 1 - 2 * rest : 2 * rest - 1) * (T > 0.5 ? 1 : 0) - park) * (1 - Math.exp(-dt * 9))
      const front = Math.min(1.05, Math.max(-0.05, T * 1.42 - 0.1)), x = (dir > 0 ? front : 1 - front) * width
      const y = height * (0.42 + 0.27 * Math.sin(T * 21))
      const px = park * width, py = height - (width < 900 ? 41 : 61)
      duster.current.style.transform = `translate(${px + (x - px) * ease}px, ${py + (y - py) * ease}px) translate(-50%, -50%) rotate(${ease * (Math.cos(T * 21) * 14 - 74) * dir}deg)`

      // The printed text steps aside as soon as the duster moves, and returns when the new drawing has settled.
      // The buttons under the headline never move while it rewrites itself.
      const s = wipe ? 0 : T > 0.08 && T < 0.86 ? -1 : a < INTRO.length ? (T < 0.5 ? -1 : 0) : Math.min(LAST - 1, Math.floor(pos)) + (T > 0.5 ? 1 : 0)
      if (s !== shown) { shown = s; setStep(s) }
    }
    const move = (e: PointerEvent) => { const r = cv.getBoundingClientRect(); dust.rub(e.clientX - r.left, e.clientY - r.top) }
    const vis = () => { cancelAnimationFrame(raf); prev = 0; if (!document.hidden) raf = requestAnimationFrame(frame) }
    let timer = 0
    // Phone browsers resize when the address bar hides; only a real change is worth redrawing for.
    const resize = () => { clearTimeout(timer); timer = window.setTimeout(() => { if (cv.clientWidth !== width || Math.abs(cv.clientHeight - height) > 120) build() }, 180) }
    const lost = (e: Event) => { e.preventDefault(); fail.current() }
    loadChalkFont().finally(() => { if (alive) { build(); pos = target(); raf = requestAnimationFrame(frame) } })
    addEventListener('pointermove', move, { passive: true }); addEventListener('resize', resize); document.addEventListener('visibilitychange', vis)
    addEventListener('pointerdown', seen); addEventListener('wheel', seen, { passive: true }); addEventListener('keydown', seen); addEventListener('touchmove', seen, { passive: true })
    cv.addEventListener('webglcontextlost', lost)
    return () => {
      alive = false; cancelAnimationFrame(raf); clearTimeout(timer); cv.removeEventListener('webglcontextlost', lost)
      removeEventListener('pointermove', move); removeEventListener('resize', resize); document.removeEventListener('visibilitychange', vis)
      removeEventListener('pointerdown', seen); removeEventListener('wheel', seen); removeEventListener('keydown', seen); removeEventListener('touchmove', seen)
      dust.destroy()
    }
  }, [])

  return (
    <div ref={root} className="hd" style={{ height: `${LAST * 110 + 100}vh` }}>
      <div className="hd-stage">
        <canvas ref={board} className="hd-fill" aria-hidden="true" />
        <canvas ref={chalk} className="hd-fill" aria-hidden="true" />
        <Nav />
        <main>
          <section className="hd-hero" data-on={step === 0} inert={step !== 0}>
            <h1 className="sr-only">Can I bunk today? What's my CGPA? What's due Friday?</h1>
            <HeroCopy />
          </section>
          {COPY.map((c, i) => (
            <section key={c.title} className="hd-copy" data-on={step === i + 1} inert={step !== i + 1}>
              <h2>{c.title}</h2><p>{c.text}</p>
            </section>
          ))}
          <section className="hd-hero hd-end" data-on={step === LAST} inert={step !== LAST}>
            <h2 className="sr-only">See you in class. Or not.</h2>
            <EndCopy />
          </section>
        </main>
        <div className="hd-tray" aria-hidden="true"><i /><i /><i /><span data-on={step === 0}>Scroll and the duster wipes the board</span></div>
        <div ref={duster} className="hd-duster" aria-hidden="true"><b>CampusMate</b></div>
      </div>
    </div>
  )
}

function Nav() {
  return (
    <header className="hd-nav">
      <Link to="/" className="hd-logo">CampusMate</Link>
      <Link to={hasToken() ? '/app' : '/login'} className="hd-link">{hasToken() ? 'Open my board' : 'Sign in'}</Link>
    </header>
  )
}

function HeroCopy() {
  return (
    <>
      <p>Attendance, CGPA, exam marks and deadlines. CampusMate works out the answers from your own college data.</p>
      <Actions />
    </>
  )
}

function EndCopy() {
  return (
    <>
      <p>Bring a photo of your timetable, an Excel or CSV file, or type it in. Your board is ready in a few minutes.</p>
      <Actions />
      <small>Answers come from the data you add. Confirm on your college's official portal.</small>
    </>
  )
}

function Actions() {
  const navigate = useNavigate(), { signIn } = useAuth()
  const [busy, setBusy] = useState(false), [error, setError] = useState('')
  useNothingToShow(busy)
  async function tryDemo() {
    if (busy) return
    setBusy(true); setError('')
    try {
      if (!hasToken()) signIn(await demoLogin())
      navigate('/app')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not start the demo. Try again in a minute.')
      setBusy(false)
    }
  }
  return (
    <div className="hd-actions">
      <Link to="/register" className="hd-main">Set up my board</Link>
      <button onClick={tryDemo} disabled={busy}>{busy ? 'Opening...' : 'Try with sample data'}</button>
      {error && <p role="alert">{error}</p>}
    </div>
  )
}

/** The same drawings without motion: for reduced motion, old phones, or when the graphics chip gives up. */
function StillBoard() {
  return (
    <div className="hd hd-still">
      <Nav />
      <main>
        <section><h1 className="sr-only">Can I bunk today?</h1><Still draw={hero} tall /><div className="hd-hero" data-on="true"><HeroCopy /></div></section>
        {COPY.map((c, i) => <section key={c.title}><Still draw={STORY[i + 1]} /><div className="hd-copy" data-on="true"><h2>{c.title}</h2><p>{c.text}</p></div></section>)}
        <section><h2 className="sr-only">See you in class. Or not.</h2><Still draw={end} tall /><div className="hd-hero hd-end" data-on="true"><EndCopy /></div></section>
      </main>
    </div>
  )
}

function Still({ draw }: { draw: Draw; tall?: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null)
  useEffect(() => {
    const cv = ref.current!
    const paint = () => {
      const k = Math.min(devicePixelRatio || 1, 2), w = cv.clientWidth, h = cv.clientHeight
      cv.width = w * k; cv.height = h * k
      const c = cv.getContext('2d')!; c.scale(k, k); draw(c, w, h)
    }
    loadChalkFont().finally(paint)
    addEventListener('resize', paint)
    return () => removeEventListener('resize', paint)
  }, [draw])
  return <canvas ref={ref} className="hd-fill" aria-hidden="true" />
}
