import Lenis from 'lenis'
import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { wakeServer } from '../api/client'
import { hasToken } from '../auth/session'
import { demoLogin } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'
import './landing.css'

/**
 * The chalkboard homepage: scroll drives one progress value (0..1) that writes the story on the board.
 * Real DOM text throughout; motion turns off with prefers-reduced-motion; the chat at the end opens the app.
 * Ported from docs/prototypes/chalkboard-homepage.html (the version the student approved).
 */
export default function Landing() {
  const root = useRef<HTMLDivElement>(null)
  const navigate = useNavigate()
  const { signIn } = useAuth()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [entered, setEntered] = useState(() => sessionStorage.getItem('cm.entered') === '1')
  // Start waking the free backend now, so it is ready when the visitor reaches the buttons.
  useEffect(wakeServer, [])

  async function tryDemo(question?: string) {
    if (busy) return
    setBusy(true)
    setError('')
    try {
      if (!hasToken()) signIn(await demoLogin())
      navigate(question ? `/app/chat?q=${encodeURIComponent(question)}` : '/app')
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not start the demo. Try again in a minute.')
      setBusy(false)
    }
  }

  useEffect(() => {
    const el = root.current
    if (!el) return
    return runBoard(el, entered, () => {
      sessionStorage.setItem('cm.entered', '1')
      setEntered(true)
    })
  }, [entered])

  return (
    <div className="landing" ref={root}>
      {!entered && (
        <div className="pre" role="dialog" aria-label="Loading">
          <div className="box">
            <svg viewBox="0 0 560 120" aria-hidden="true"><text data-k="ptext" x="280" y="95" textAnchor="middle" strokeDasharray="900" strokeDashoffset="900">CampusMate</text></svg>
            <div className="count" data-k="count">Cleaning the board... 0%</div>
            <button data-k="go">Take a seat</button>
          </div>
        </div>
      )}

      <div className="track">
        <div className="stage">
          <Room />
          <div className="board" data-k="board">
            <div className="surface" data-k="surface">
              <canvas data-k="ghost" aria-hidden="true" />
              <svg className="grain full" aria-hidden="true">
                <filter id="lgrain"><feTurbulence type="fractalNoise" baseFrequency=".85" numOctaves={2} stitchTiles="stitch" /><feColorMatrix values="0 0 0 0 .93  0 0 0 0 .9  0 0 0 0 .83  0 0 0 .5 0" /></filter>
                <rect width="100%" height="100%" filter="url(#lgrain)" />
              </svg>
              <canvas data-k="draw" className="draw" aria-label="Chalkboard you can draw on with your mouse" />
              <canvas data-k="smear" aria-hidden="true" />
              <div className="fly" data-k="fly" />

              <nav className="topnav" aria-label="Site">
                <a href="/login" className="logo chalk" onClick={(e) => { e.preventDefault(); navigate(hasToken() ? '/app' : '/login') }}>CampusMate</a>
                <span>
                  <a href="/login" onClick={(e) => { e.preventDefault(); navigate('/login') }}>Log in</a>
                  <a href="/register" onClick={(e) => { e.preventDefault(); navigate('/register') }}>Sign up</a>
                </span>
              </nav>

              <div className="layer hero" data-k="hero">
                <div>
                  <h1 className="chalk">Your attendance,<br />finally clear.</h1>
                  <p className="hand">Scroll to start the lesson. Or grab the chalk and draw.</p>
                </div>
              </div>

              <div className="big" data-k="big" aria-hidden="true">
                <span className="g chalk" data-k="g8">8</span><span className="g chalk" data-k="g0">0</span><span className="g chalk" data-k="gp">%</span>
              </div>
              <svg className="hring" viewBox="0 0 720 440" preserveAspectRatio="none" data-k="ring" aria-hidden="true">
                <path data-k="ringp" d="M360 30 C600 24 700 130 690 230 C680 360 520 420 340 414 C150 408 24 330 30 210 C36 100 170 34 380 40" fill="none" stroke="#F1C84B" strokeWidth="6" strokeLinecap="round" pathLength={1} strokeDasharray="1" strokeDashoffset="1" />
              </svg>
              <div className="word chalk" data-k="word">attendance</div>

              <div className="work" data-k="work" aria-hidden="true">
                <div className="l chalk" data-k="w1">32 / 40 = <b>80%</b></div>
                <div className="l chalk" data-k="w2">rule 75% &rarr; <span data-k="bunk">can bunk 2</span></div>
                <div className="s" data-k="w3">largest k with 100 &times; 32 &ge; 75 &times; (40 + k) &nbsp;&rarr;&nbsp; k = 2</div>
              </div>
              <svg className="uline" data-k="uline" aria-hidden="true"><path data-k="ulp" d="" fill="none" stroke="#F1C84B" strokeWidth="5" strokeLinecap="round" pathLength={1} strokeDasharray="1" strokeDashoffset="1" /></svg>

              <div className="feat" aria-hidden="true">
                <div className="row">
                  <Doodle title="Attendance" sub="status in words" d={['M14 22 h92 v84 h-92 z', 'M14 46 H106 M38 12 V32 M82 12 V32 M34 66 h12 M56 66 h12 M78 66 h12 M34 86 h12 M56 86 h12']} />
                  <Doodle title="Bunk planner" sub="full days off" d={['M60 16 a46 46 0 1 0 0.1 0', 'M60 62 V32 M60 62 L82 74']} />
                  <Doodle title="Deadlines" sub="what's due, how soon" d={['M16 100 h88 M22 100 V40 h18 v60 M46 100 V28 h18 v72 M70 100 l14 -66 l16 4 l-14 62']} />
                  <Doodle title="Exams" sub="countdown to each" d={['M28 10 h48 l20 20 v80 h-68 z M42 46 h40 M42 64 h40 M42 82 h22 M74 84 l8 8 l16 -20']} />
                  <Doodle title="GPA" sub="target for next sem" d={['M14 104 V16 M14 104 H108 M22 88 L44 70 L62 78 L86 44 L104 30 M90 30 h14 v14']} />
                </div>
              </div>

              <section className="chat" data-k="chat" aria-label="Meet Mate">
                <div className="panel">
                  <div className="who chalk">Ask Mate.</div>
                  <div className="msg">Hey! I'm Mate. Add your timetable and attendance once, and I'll tell you where you're safe, where you need to show up, and which days you can take fully off. What do you want to know?</div>
                  <div className="chips">
                    {['can I bunk tomorrow?', "what's pending?", "how's my attendance?", 'plan my days off'].map((q) => (
                      <button key={q} onClick={() => tryDemo(q)} disabled={busy}>/{q}</button>
                    ))}
                  </div>
                  <div className="cta">
                    <button className="main" onClick={() => tryDemo()} disabled={busy}>{busy ? 'Setting up the sample class...' : 'Try with sample data'}</button>
                    <button onClick={() => navigate('/register')}>Sign up</button>
                    <button onClick={() => navigate('/login')}>Log in</button>
                  </div>
                  {error && <p className="fine" role="alert" style={{ color: '#E8877A', opacity: 1 }}>{error}</p>}
                  <p className="fine">Every number comes from your own imported data, worked out in Java. Confirm on the official portal.</p>
                </div>
              </section>

              <div className="duster" data-k="duster" aria-hidden="true"><div className="top" /><div className="felt" /></div>
              <div className="stick" data-k="stick" aria-hidden="true" />
              <canvas data-k="dust" aria-hidden="true" style={{ pointerEvents: 'none' }} />
              <div className="cap" data-k="cap" />
              <div className="hint hand" data-k="hint">Scroll</div>
              <div className="tray" aria-hidden="true">
                <i style={{ left: '12%', width: 46, background: '#F4EFE2' }} /><i style={{ left: '17%', width: 30, background: '#F1C84B' }} /><i style={{ left: '21%', width: 38, background: '#E8877A' }} />
                <span className="d" data-k="trayd" />
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}

function Doodle({ title, sub, d }: { title: string; sub: string; d: string[] }) {
  return (
    <figure>
      <svg viewBox="0 0 120 120">{d.map((p) => <path key={p} d={p} pathLength={1} />)}</svg>
      <figcaption className="chalk">{title}<small>{sub}</small></figcaption>
    </figure>
  )
}

/**
 * The classroom around the board at the end of the story: painted-light look (no outlines, gradients for light and
 * shadow, perspective floor, window light). Gradients only, no blur filters, so scaling it on scroll stays cheap.
 */
function Room() {
  const planks = Array.from({ length: 23 }, (_, i) => -1100 + i * 170)
  return (
    <svg className="room" data-k="room" viewBox="0 0 1600 900" preserveAspectRatio="xMidYMax slice" aria-hidden="true">
      <defs>
        <linearGradient id="rWall" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#CFC6B6" /><stop offset=".25" stopColor="#E4DCCD" /><stop offset="1" stopColor="#D6CBB7" /></linearGradient>
        <linearGradient id="rDado" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#7F8C7A" /><stop offset="1" stopColor="#66725F" /></linearGradient>
        <linearGradient id="rRail" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#F4EFE6" /><stop offset="1" stopColor="#B9B2A4" /></linearGradient>
        <linearGradient id="rFloor" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#6E5038" /><stop offset="1" stopColor="#3E2B1E" /></linearGradient>
        <linearGradient id="rSky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#BFD6E2" /><stop offset=".65" stopColor="#E9E4D4" /><stop offset="1" stopColor="#F3E3C4" /></linearGradient>
        <linearGradient id="rFrame" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#F6F2EA" /><stop offset="1" stopColor="#CFC8BB" /></linearGradient>
        <linearGradient id="rSun" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#FFF1CF" stopOpacity=".3" /><stop offset="1" stopColor="#FFF1CF" stopOpacity="0" /></linearGradient>
        <linearGradient id="rSunFloor" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stopColor="#FFE2A8" stopOpacity=".32" /><stop offset="1" stopColor="#FFE2A8" stopOpacity="0" /></linearGradient>
        <linearGradient id="rDoor" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stopColor="#6B4A33" /><stop offset=".5" stopColor="#7C573C" /><stop offset="1" stopColor="#5E412D" /></linearGradient>
        <linearGradient id="rPanel" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#5A3E2A" /><stop offset="1" stopColor="#80593D" /></linearGradient>
        <linearGradient id="rCork" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stopColor="#B88E62" /><stop offset="1" stopColor="#9A7149" /></linearGradient>
        <linearGradient id="rAlu" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#D9DCDF" /><stop offset="1" stopColor="#8F9499" /></linearGradient>
        <linearGradient id="rDeskTop" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#9A7452" /><stop offset="1" stopColor="#7A5839" /></linearGradient>
        <linearGradient id="rDeskFront" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#5C412C" /><stop offset="1" stopColor="#3F2C1E" /></linearGradient>
        <linearGradient id="rMetal" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stopColor="#2E2F31" /><stop offset=".5" stopColor="#6B6E72" /><stop offset="1" stopColor="#2E2F31" /></linearGradient>
        <radialGradient id="rFace" cx=".45" cy=".4" r=".7"><stop offset="0" stopColor="#FFFFFF" /><stop offset="1" stopColor="#E3DED3" /></radialGradient>
        <radialGradient id="rShadow" cx=".5" cy=".5" r=".5"><stop offset="0" stopColor="#000" stopOpacity=".35" /><stop offset="1" stopColor="#000" stopOpacity="0" /></radialGradient>
        <radialGradient id="rTree" cx=".5" cy=".5" r=".5"><stop offset="0" stopColor="#7E9466" /><stop offset="1" stopColor="#7E9466" stopOpacity="0" /></radialGradient>
        <radialGradient id="rVignette" cx=".5" cy=".42" r=".75"><stop offset=".55" stopColor="#000" stopOpacity="0" /><stop offset="1" stopColor="#1A120B" stopOpacity=".55" /></radialGradient>
        <linearGradient id="rCeiling" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#3A3127" stopOpacity=".45" /><stop offset="1" stopColor="#3A3127" stopOpacity="0" /></linearGradient>
        <clipPath id="rGlass"><rect x="70" y="150" width="236" height="356" /></clipPath>
        <clipPath id="rFloorClip"><rect y="760" width="1600" height="140" /></clipPath>
      </defs>

      <rect width="1600" height="900" fill="url(#rWall)" />
      <rect width="1600" height="160" fill="url(#rCeiling)" />
      <rect y="600" width="1600" height="160" fill="url(#rDado)" />
      <rect y="592" width="1600" height="12" fill="url(#rRail)" />
      <rect y="748" width="1600" height="14" fill="#2F241B" />

      <g clipPath="url(#rFloorClip)">
        <rect y="760" width="1600" height="140" fill="url(#rFloor)" />
        <g stroke="#2A1D13" strokeOpacity=".45" strokeWidth="2">
          {planks.map((x) => <line key={x} x1={800 + (x - 800) * 0.35} y1="760" x2={x} y2="900" />)}
          <line x1="0" y1="792" x2="1600" y2="792" strokeOpacity=".25" /><line x1="0" y1="836" x2="1600" y2="836" strokeOpacity=".2" />
        </g>
        <polygon points="300,760 700,760 1150,900 420,900" fill="url(#rSunFloor)" />
      </g>

      <rect x="52" y="132" width="272" height="392" rx="3" fill="url(#rFrame)" />
      <rect x="70" y="150" width="236" height="356" fill="url(#rSky)" />
      <g clipPath="url(#rGlass)">
        <ellipse cx="120" cy="470" rx="110" ry="90" fill="url(#rTree)" /><ellipse cx="250" cy="455" rx="120" ry="100" fill="url(#rTree)" />
        <rect x="70" y="150" width="236" height="356" fill="#FFFFFF" opacity=".08" />
        <polygon points="70,150 160,150 70,330" fill="#FFFFFF" opacity=".18" />
      </g>
      <rect x="184" y="150" width="8" height="356" fill="url(#rFrame)" /><rect x="70" y="324" width="236" height="8" fill="url(#rFrame)" />
      <rect x="40" y="520" width="296" height="14" rx="2" fill="#EEE8DD" /><rect x="40" y="534" width="296" height="10" fill="#000" opacity=".12" />
      <polygon points="324,140 324,524 1000,900 560,900" fill="url(#rSun)" />

      <ellipse cx="1517" cy="168" rx="56" ry="54" fill="url(#rShadow)" />
      <g transform="translate(1512,158)">
        <circle r="48" fill="#2B2B2B" /><circle r="43" fill="url(#rFace)" />
        {Array.from({ length: 12 }, (_, i) => <rect key={i} x="-1.5" y="-40" width="3" height={i % 3 === 0 ? 9 : 5} fill="#3A3A3A" transform={`rotate(${i * 30})`} />)}
        <rect x="-2" y="-26" width="4" height="28" rx="2" fill="#222" transform="rotate(-60)" /><rect x="-1.5" y="-36" width="3" height="38" rx="1.5" fill="#222" transform="rotate(10)" />
        <rect x="-0.6" y="-38" width="1.2" height="44" fill="#B23A2B" transform="rotate(140)" /><circle r="3.5" fill="#222" />
      </g>

      <rect x="1166" y="268" width="252" height="190" fill="#000" opacity=".16" transform="translate(6,8)" />
      <rect x="1160" y="262" width="252" height="190" fill="url(#rAlu)" /><rect x="1168" y="270" width="236" height="174" fill="url(#rCork)" />
      <g>
        <rect x="1188" y="290" width="70" height="92" fill="#000" opacity=".15" transform="rotate(-4 1225 335) translate(3,4)" />
        <rect x="1188" y="290" width="70" height="92" fill="#F7F4EE" transform="rotate(-4 1225 335)" />
        <rect x="1280" y="298" width="100" height="64" fill="#000" opacity=".15" transform="rotate(3 1330 330) translate(3,4)" />
        <rect x="1280" y="298" width="100" height="64" fill="#EFE3B8" transform="rotate(3 1330 330)" />
        <rect x="1262" y="376" width="80" height="56" fill="#000" opacity=".15" transform="rotate(-2 1300 404) translate(3,4)" />
        <rect x="1262" y="376" width="80" height="56" fill="#F7F4EE" transform="rotate(-2 1300 404)" />
        <g fill="#9AA3A8" opacity=".6"><rect x="1196" y="306" width="50" height="3" /><rect x="1196" y="316" width="42" height="3" /><rect x="1292" y="314" width="70" height="3" /><rect x="1292" y="324" width="56" height="3" /></g>
        <circle cx="1224" cy="294" r="4" fill="#B23A2B" /><circle cx="1330" cy="302" r="4" fill="#2F5F8A" /><circle cx="1302" cy="380" r="4" fill="#3F7A4A" />
      </g>

      <rect x="1428" y="278" width="168" height="484" fill="#E9E3D8" />
      <rect x="1442" y="292" width="140" height="470" fill="url(#rDoor)" />
      <rect x="1460" y="312" width="104" height="170" fill="url(#rPanel)" /><rect x="1460" y="512" width="104" height="210" fill="url(#rPanel)" />
      <rect x="1462" y="314" width="100" height="166" fill="none" stroke="#9A7556" strokeOpacity=".35" strokeWidth="2" />
      <rect x="1462" y="514" width="100" height="206" fill="none" stroke="#9A7556" strokeOpacity=".35" strokeWidth="2" />
      <rect x="1452" y="530" width="10" height="34" rx="3" fill="url(#rMetal)" /><rect x="1448" y="540" width="22" height="7" rx="3" fill="#B9BDC1" />

      <ellipse cx="800" cy="812" rx="300" ry="26" fill="url(#rShadow)" />
      <polygon points="575,690 1025,690 1060,724 540,724" fill="url(#rDeskTop)" />
      <rect x="540" y="724" width="520" height="12" fill="#4B3424" />
      <rect x="560" y="736" width="480" height="72" fill="url(#rDeskFront)" />
      <rect x="560" y="736" width="480" height="4" fill="#000" opacity=".25" />

      <ellipse cx="250" cy="900" rx="260" ry="30" fill="url(#rShadow)" /><ellipse cx="1350" cy="900" rx="260" ry="30" fill="url(#rShadow)" />
      <polygon points="70,782 430,782 452,808 48,808" fill="url(#rDeskTop)" /><rect x="48" y="808" width="404" height="10" fill="#4B3424" />
      <rect x="78" y="818" width="10" height="90" fill="url(#rMetal)" /><rect x="412" y="818" width="10" height="90" fill="url(#rMetal)" />
      <polygon points="1170,782 1530,782 1552,808 1148,808" fill="url(#rDeskTop)" /><rect x="1148" y="808" width="404" height="10" fill="#4B3424" />
      <rect x="1178" y="818" width="10" height="90" fill="url(#rMetal)" /><rect x="1512" y="818" width="10" height="90" fill="url(#rMetal)" />

      <rect width="1600" height="900" fill="url(#rVignette)" />
    </svg>
  )
}

/** All the board motion. Returns a cleanup function. */
function runBoard(el: HTMLElement, entered: boolean, onEnter: () => void): () => void {
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches
  const q = <T extends Element = HTMLElement>(k: string) => el.querySelector(`[data-k="${k}"]`) as T
  const cl = (v: number, a = 0, b = 1) => Math.min(b, Math.max(a, v))
  const ease = (t: number) => 1 - Math.pow(1 - t, 3)
  const seg = (p: number, a: number, b: number) => cl((p - a) / (b - a))

  const board = q('board'), surface = q('surface'), fly = q('fly'), hero = q('hero'), cap = q('cap'), chat = q('chat'), room = q<SVGSVGElement>('room')
  const ghost = q<HTMLCanvasElement>('ghost'), draw = q<HTMLCanvasElement>('draw'), smear = q<HTMLCanvasElement>('smear'), dust = q<HTMLCanvasElement>('dust')
  const gx = ghost.getContext('2d')!, dx = draw.getContext('2d')!, sx = smear.getContext('2d')!, px = dust.getContext('2d')!
  const stick = q('stick'), duster = q('duster'), trayd = q('trayd')
  let W = 0, H = 0
  let seed = 11
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647

  function size() {
    W = surface.clientWidth
    H = surface.clientHeight
    const dpr = Math.min(devicePixelRatio || 1, 1.5)
    for (const c of [ghost, draw, smear, dust]) {
      c.width = W * dpr
      c.height = H * dpr
      c.getContext('2d')!.setTransform(dpr, 0, 0, dpr, 0, 0)
    }
    paintGhost()
  }
  function paintGhost() {
    seed = 11
    gx.clearRect(0, 0, W, H)
    gx.strokeStyle = 'rgba(237,230,211,.035)'
    gx.lineCap = 'round'
    for (let i = 0; i < 9; i++) {
      gx.lineWidth = 60 + rnd() * 60
      gx.beginPath()
      const y = rnd() * H
      gx.moveTo(-50, y)
      gx.bezierCurveTo(W * 0.3, y - 120 + rnd() * 240, W * 0.6, y - 120 + rnd() * 240, W + 50, y + rnd() * 100 - 50)
      gx.stroke()
    }
    gx.fillStyle = 'rgba(237,230,211,.07)'
    for (const t of ['f(x) = x\u00B2 + 3x', '\u03A3 i = n(n+1)/2', '3NF', 'SELECT * FROM', 'O(n log n)', '\u222B sin x dx', 'DBMS unit 3', 'V = IR', 'p \u2192 q', 'Mon: lab']) {
      gx.save()
      gx.translate(rnd() * W, rnd() * H)
      gx.rotate((rnd() - 0.5) * 0.2)
      gx.font = `${22 + rnd() * 34}px Kalam`
      gx.filter = 'blur(1.4px)'
      gx.fillText(t, 0, 0)
      gx.restore()
    }
    gx.filter = 'none'
  }

  // Chalk dust
  type Pt = { x: number; y: number; vx: number; vy: number; l: number; s: number }
  const P: Pt[] = []
  const puff = (x: number, y: number, n: number, spread = 1, up = 0) => {
    if (reduce) return
    for (let i = 0; i < n && P.length < 700; i++) {
      P.push({ x: x + (Math.random() - 0.5) * 14 * spread, y: y + (Math.random() - 0.5) * 10 * spread, vx: (Math.random() - 0.5) * 1.2 * spread, vy: (Math.random() - 0.2) * 0.9 * spread - up, l: 1, s: 0.6 + Math.random() * 2.2 })
    }
  }
  const motes = Array.from({ length: reduce ? 0 : 36 }, () => ({ x: Math.random(), y: Math.random(), v: 0.0002 + Math.random() * 0.0004, s: 0.6 + Math.random() * 1.4, o: Math.random() * 6 }))
  function drawDust(now: number) {
    px.clearRect(0, 0, W, H)
    for (const m of motes) {
      m.y -= m.v
      m.x += Math.sin(now / 3000 + m.o) * 0.0003
      if (m.y < -0.02) { m.y = 1.02; m.x = Math.random() }
      px.fillStyle = `rgba(255,244,220,${0.18 + 0.12 * Math.sin(now / 900 + m.o)})`
      px.beginPath(); px.arc(m.x * W, m.y * H, m.s, 0, 7); px.fill()
    }
    for (let i = P.length - 1; i >= 0; i--) {
      const p = P[i]
      p.x += p.vx; p.y += p.vy; p.vy += 0.025; p.vx *= 0.98; p.l -= 0.012
      if (p.l <= 0) { P.splice(i, 1); continue }
      px.fillStyle = `rgba(237,230,211,${p.l * 0.55})`
      px.beginPath(); px.arc(p.x, p.y, p.s, 0, 7); px.fill()
    }
  }

  // Draw on the board with chalk (mouse/pen only, so touch still scrolls)
  let drawing = false
  let last: { x: number; y: number } | null = null
  const pos = (e: PointerEvent) => { const r = draw.getBoundingClientRect(), s = draw.clientWidth / r.width; return { x: (e.clientX - r.left) * s, y: (e.clientY - r.top) * s } }
  const chalkLine = (a: { x: number; y: number }, b: { x: number; y: number }) => {
    const n = Math.max(1, Math.hypot(b.x - a.x, b.y - a.y) / 1.5)
    for (let i = 0; i < n; i++) {
      const t = i / n, x = a.x + (b.x - a.x) * t, y = a.y + (b.y - a.y) * t
      for (let k = 0; k < 3; k++) { dx.fillStyle = `rgba(237,230,211,${0.25 + Math.random() * 0.45})`; dx.fillRect(x + (Math.random() - 0.5) * 4.5, y + (Math.random() - 0.5) * 4.5, 1.3, 1.3) }
    }
    if (Math.random() < 0.3) puff(b.x, b.y, 1, 0.5)
  }
  const onDown = (e: PointerEvent) => { if (e.pointerType === 'touch') return; drawing = true; last = pos(e); draw.setPointerCapture(e.pointerId) }
  const onMove = (e: PointerEvent) => { if (!drawing || !last) return; const p = pos(e); chalkLine(last, p); last = p }
  const onUp = () => { drawing = false }
  draw.addEventListener('pointerdown', onDown)
  draw.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onUp)

  // Loose chalk letters
  const chars = 'AT8%0/DBMS31OS4075GPAbunkLAB?'.split('')
  seed = 7
  const L = Array.from({ length: window.innerWidth < 700 ? 24 : 46 }, (_, i) => ({ c: chars[i % chars.length], x: rnd() * 100, y: rnd() * 100, z: -2400 + rnd() * 2200, r: (rnd() - 0.5) * 60, s: 28 + rnd() * 70 }))
  fly.replaceChildren(...L.map((l) => { const s = document.createElement('span'); s.textContent = l.c; s.style.fontSize = `${l.s}px`; return s }))
  const spans = Array.from(fly.children) as HTMLElement[]
  const G = [
    { el: q('g8'), sx: -0.6, sy: -0.5, sz: -900, r: -70 },
    { el: q('g0'), sx: 0.7, sy: 0.6, sz: -1400, r: 80 },
    { el: q('gp'), sx: 0.1, sy: -0.9, sz: -1100, r: -40 },
  ]
  const caps: [number, number, string][] = [
    [0.22, 0.42, 'This number is <b>yours</b>. Computed from your own data, not guessed.'],
    [0.44, 0.64, 'Ask <b>"can I bunk?"</b> in plain words. Mate shows the real maths.'],
    [0.66, 0.8, 'Five things you check every week. <b>One place.</b>'],
  ]
  const rel = (e: Element) => { const a = e.getBoundingClientRect(), b = surface.getBoundingClientRect(), s = surface.clientWidth / b.width; return { x: (a.left - b.left) * s, y: (a.top - b.top) * s, w: a.width * s, h: a.height * s } }
  const chalkAt = (e: Element, t: number) => {
    if (t <= 0 || t >= 1) return false
    const r = rel(e), x = r.x + r.w * t, y = r.y + r.h * (0.55 + Math.sin(t * 60) * 0.18)
    stick.style.display = 'block'; stick.style.left = `${x}px`; stick.style.top = `${y}px`; stick.style.transform = `rotate(${-35 + Math.sin(t * 40) * 6}deg)`
    puff(x, y, 2, 0.5)
    return true
  }

  let lastCap: string | null = null, locked = false, lastScroll = window.scrollY, vel = 0, prevWipe = 0
  const burstDone: Record<string, boolean> = {}
  const word = q('word'), w1 = q('w1'), w2 = q('w2'), w3 = q('w3'), work = q('work'), bunk = q('bunk'), uline = q<SVGSVGElement>('uline'), ulp = q<SVGPathElement>('ulp'), ring = q('ring'), ringp = q<SVGPathElement>('ringp'), big = q('big'), hint = q('hint')
  const figs = Array.from(el.querySelectorAll('.feat figure')) as HTMLElement[]

  let gw: number[] = []
  document.fonts?.ready.then(() => { gw = [] })

  function frame(now: number) {
    const max = document.documentElement.scrollHeight - innerHeight, sy = window.scrollY, p = max > 0 ? cl(sy / max) : 0
    vel = vel * 0.85 + (sy - lastScroll) * 0.15
    lastScroll = sy
    el.style.setProperty('--ca', reduce ? '0px' : `${Math.min(6, Math.abs(vel) * 0.05).toFixed(2)}px`)
    let writing = false
    const d = seg(p, 0, 0.3)
    spans.forEach((s, i) => {
      const l = L[i], z = l.z + d * 2600 + (reduce ? 0 : Math.sin(now / 1300 + i) * 30)
      const o = z > 200 ? cl(1 - (z - 200) / 300) : cl((z + 2400) / 600)
      s.style.transform = `translate3d(${(l.x / 100) * W}px,${(l.y / 100) * H}px,${z}px) rotate(${l.r + d * 40}deg)`
      s.style.opacity = (o * 0.85 * (1 - seg(p, 0.3, 0.36))).toFixed(3)
    })
    hero.style.opacity = String(1 - seg(p, 0.12, 0.22))
    hero.style.transform = `scale(${1 + seg(p, 0.12, 0.22) * 0.4})`

    const k = ease(seg(p, 0.2, 0.32)), BW = big.clientWidth, wipe = seg(p, 0.44, 0.52)
    // Lay "8", "0", "%" side by side, centred, with a small gap, whatever the screen width (no overlap on phones).
    if (!gw.length || gw[0] === 0) gw = G.map((g) => g.el.offsetWidth)
    const gap = Math.min(40, BW * 0.04)
    let gx = (BW - gw.reduce((a, b) => a + b, 0) - gap * 2) / 2
    G.forEach((g, i) => {
      const x = gx
      gx += gw[i] + gap
      g.el.style.transform = `translate3d(${x + g.sx * W * (1 - k)}px,${g.sy * H * (1 - k)}px,${g.sz * (1 - k)}px) rotate(${g.r * (1 - k)}deg)`
      g.el.style.opacity = String((k > 0 ? Math.min(1, k * 1.5) : 0) * (1 - wipe))
    })
    if (k > 0.97 && !locked) { locked = true; G.forEach((g) => { const r = rel(g.el); puff(r.x + r.w / 2, r.y + r.h * 0.85, 40, 2.4, 0.4) }) }
    if (k < 0.9) locked = false
    const wd = seg(p, 0.31, 0.37)
    word.style.clipPath = `inset(-20% ${100 - wd * 100}% -20% 0)`
    word.style.opacity = String(1 - wipe)
    if (wipe === 0) writing = chalkAt(word, wd) || writing
    ringp.style.strokeDashoffset = String(1 - seg(p, 0.36, 0.42))
    ring.style.opacity = String(1 - wipe)

    const dX = -0.25 * W + wipe * 1.4 * W
    duster.style.display = wipe > 0 && wipe < 1 ? 'block' : 'none'
    duster.style.left = `${dX}px`
    duster.style.transform = `rotate(${-8 + wipe * 16}deg)`
    trayd.style.opacity = wipe > 0 && wipe < 1 ? '0' : '1'
    if (wipe > prevWipe && wipe < 1) {
      const x0 = -0.25 * W + prevWipe * 1.4 * W, x1 = dX + duster.offsetWidth
      dx.clearRect(x0, 0, x1 - x0, H)
      sx.fillStyle = 'rgba(237,230,211,.05)'
      const top = H * 0.3 - 40
      for (let x = x0; x < x1; x += 6) sx.fillRect(x, top + Math.sin(x / 90) * 30, 6, duster.offsetHeight + 80)
      puff(x1, H * 0.3 + duster.offsetHeight, 6, 2, 0)
    }
    if (wipe < prevWipe && wipe === 0) sx.clearRect(0, 0, W, H)
    prevWipe = wipe
    smear.style.opacity = String(1 - seg(p, 0.6, 0.8))

    const a1 = seg(p, 0.52, 0.56), a2 = seg(p, 0.56, 0.6), a3 = seg(p, 0.6, 0.62), wf = seg(p, 0.64, 0.67)
    w1.style.clipPath = `inset(-20% ${100 - a1 * 100}% -20% 0)`
    w2.style.clipPath = `inset(-20% ${100 - a2 * 100}% -20% 0)`
    w3.style.opacity = String(a3)
    writing = chalkAt(w1, a1) || chalkAt(w2, a2) || writing
    const br = rel(bunk)
    uline.style.left = `${br.x}px`; uline.style.top = `${br.y + br.h - 4}px`
    uline.setAttribute('width', String(br.w)); uline.setAttribute('height', '14')
    ulp.setAttribute('d', `M2 6 Q${br.w * 0.3} 12 ${br.w * 0.55} 5 T${br.w - 2} 7`)
    ulp.style.strokeDashoffset = String(1 - seg(p, 0.6, 0.63))
    work.style.opacity = String(1 - wf)
    uline.style.opacity = String(1 - wf)

    const ff = seg(p, 0.8, 0.84)
    figs.forEach((f, i) => {
      const t = seg(p, 0.67 + i * 0.024, 0.7 + i * 0.024)
      f.style.opacity = String((t > 0 ? 1 : 0) * (1 - ff))
      f.querySelectorAll<SVGPathElement>('path').forEach((e) => { e.style.strokeDasharray = '1'; e.style.strokeDashoffset = String(1 - t) })
      if (t > 0 && t < 1) { const r = rel(f.querySelector('svg')!); puff(r.x + r.w * (0.2 + t * 0.6), r.y + r.h * (0.3 + Math.sin(t * 20) * 0.3), 2, 0.6) }
    })
    for (const [at, id] of [[0.215, 'a'], [0.44, 'b'], [0.66, 'c'], [0.82, 'd']] as const) {
      if (p > at && !burstDone[id]) { burstDone[id] = true; for (let i = 0; i < 16; i++) puff(Math.random() * W, H * 0.2 + Math.random() * H * 0.6, 8, 3, 0.3) }
      if (p < at - 0.02) burstDone[id] = false
    }

    const pb = ease(seg(p, 0.84, 0.94)), scale = 1 - pb * (innerWidth < 700 ? 0.1 : 0.34)
    board.style.transform = `translateY(${-pb * 6}%) scale(${scale})`
    room.style.transform = `scale(${1.25 - pb * 0.25})`
    const c = seg(p, 0.92, 0.97)
    chat.style.opacity = String(c)
    chat.classList.toggle('on', c > 0.6)
    draw.style.pointerEvents = c > 0.3 ? 'none' : 'auto'
    let t = ''
    for (const [a, b, s] of caps) if (p >= a && p < b) t = s
    if (t !== lastCap) { cap.innerHTML = t; lastCap = t } // static strings from this file only
    hint.style.opacity = p > 0.02 ? '0' : '0.85'
    if (!writing) stick.style.display = 'none'
    drawDust(now)
  }

  size()
  const onResize = () => { size(); gw = []; frame(performance.now()) }
  window.addEventListener('resize', onResize)
  let raf = 0
  const loop = (n: number) => { frame(n); raf = requestAnimationFrame(loop) }
  raf = requestAnimationFrame(loop)
  const onVis = () => { if (document.hidden) cancelAnimationFrame(raf); else raf = requestAnimationFrame(loop) }
  document.addEventListener('visibilitychange', onVis)
  document.fonts?.ready.then(paintGhost)
  const lenis = reduce ? null : new Lenis({ autoRaf: true, lerp: 0.07, wheelMultiplier: 0.85, smoothWheel: true })

  // Preloader: the name is written in chalk, then "Take a seat".
  let tick = 0
  const go = q<HTMLButtonElement>('go')
  const onGo = () => { window.scrollTo(0, 0); onEnter() }
  if (!entered && go) {
    const count = q('count'), pt = q<SVGTextElement>('ptext')
    const done = () => { count.textContent = 'Board is clean. 100%'; pt.style.strokeDashoffset = '0'; pt.style.fill = '#EDE6D3'; go.classList.add('show'); go.focus() }
    go.addEventListener('click', onGo)
    if (reduce) done()
    else {
      const st = performance.now()
      const step = (n: number) => {
        const kk = cl((n - st) / 2000)
        count.textContent = `Cleaning the board... ${Math.round(kk * 100)}%`
        pt.style.strokeDashoffset = String(900 * (1 - kk))
        pt.style.fill = `rgba(237,230,211,${seg(kk, 0.75, 1)})`
        if (kk < 1) tick = requestAnimationFrame(step)
        else done()
      }
      tick = requestAnimationFrame(step)
    }
  }

  return () => {
    cancelAnimationFrame(raf)
    cancelAnimationFrame(tick)
    lenis?.destroy()
    window.removeEventListener('resize', onResize)
    window.removeEventListener('pointerup', onUp)
    document.removeEventListener('visibilitychange', onVis)
    draw.removeEventListener('pointerdown', onDown)
    draw.removeEventListener('pointermove', onMove)
    go?.removeEventListener('click', onGo)
  }
}
