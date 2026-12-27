/**
 * Chalk dust: tens of thousands of points that draw a picture on the board, get wiped off by a duster and settle as the
 * next picture. Plain WebGL2, no 3D library. A scene is an ordinary 2D canvas drawing; its pixels say where chalk goes.
 */
export type Draw = (c: CanvasRenderingContext2D, w: number, h: number) => void

const VS = `#version 300 es
in vec2 pa; in vec2 pb; in vec4 ca; in vec4 cb; in vec4 s;
uniform vec2 res; uniform float T, dir, time, dpr, burst, big, fa, fb; uniform vec4 tr[14]; uniform float st[14];
out vec4 col; out float soft;
void main(){
  bool mote = ca.a < .3;
  float x = mix(pa.x, pb.x, .5) / res.x; if (dir < 0.) x = 1. - x;
  float t = clamp((T * 1.42 - x - s.x * .07) / .35, 0., 1.);
  float e = t * t * (3. - 2. * t), fly = sin(3.14159 * t);
  vec2 p = mix(pa, pb, e);
  float a1 = p.y * .011 + time * .5 + s.y * 5., a2 = p.x * .009 - time * .4 + s.z * 5.;
  p += vec2(sin(a1) + cos(a2 * 1.7), cos(a1 * 1.3) + sin(a2)) * fly * (18. + 90. * s.w * s.w) * big;
  p.x += dir * fly * (1. - t) * (30. + 190. * s.y * s.y) * big;
  p.y += fly * s.z * s.z * 150. * big;
  float near = fly * pow(s.x, 26.);
  if (mote) { p += vec2(sin(time * .11 + s.x * 40.) * 70., mod(time * (4. + 9. * s.y) + s.z * res.y, res.y) - pa.y + cos(time * .2 + s.y * 30.) * 20.); near = pow(s.w, 14.) * .5; }
  for (int i = 0; i < 14; i++) {
    float f = st[i] * smoothstep(78. * big, 0., distance(p, tr[i].xy));
    p += (tr[i].zw * (.25 + s.y * 1.1) + (s.zw - .5) * 46.) * f;
  }
  vec2 c = p - res * .5;
  p += normalize(c + .001) * burst * burst * (250. + 1500. * s.w) + (s.yz - .5) * burst * 260.;
  near += burst * pow(s.x, 8.) * .8;
  col = mix(ca, cb, e);
  float size = (.95 + 1.15 * s.w) * mix(1., big, .5) * mix(fa, fb, e) * (1. + near * 13.);
  col.a *= (.5 + .5 * s.x) * (1. - fly * .3) / (1. + near * 9.) * (1. - burst);
  soft = clamp(near * 3. + (mote ? 1. : 0.), 0., 1.);
  gl_PointSize = max(size * dpr, 1.);
  gl_Position = vec4(p / res * vec2(2., -2.) + vec2(-1., 1.), 0., 1.);
}`
const FS = `#version 300 es
precision mediump float; in vec4 col; in float soft; out vec4 o;
void main(){ float d = length(gl_PointCoord - .5) * 2.; float a = col.a * mix(1. - smoothstep(.8, 1.1, d), 1. - smoothstep(0., 1., d), soft); o = vec4(col.rgb * a, a); }`

/** Slanted, streaky grain, so a stroke looks dragged across slate instead of printed. */
function grain(px: number, py: number) {
  const x = (px + py * 0.45) * 0.42, y = (py - px * 0.3) * 1.15
  const h = (a: number, b: number) => { const v = Math.sin(a * 127.1 + b * 311.7) * 43758.5453; return v - Math.floor(v) }
  const at = (k: number) => { const X = Math.floor(x / k), Y = Math.floor(y / k), u = x / k - X, v = y / k - Y
    return (h(X, Y) * (1 - u) + h(X + 1, Y) * u) * (1 - v) + (h(X, Y + 1) * (1 - u) + h(X + 1, Y + 1) * u) * v }
  return at(7) * 0.35 + at(1.9) * 0.65
}

export type Dust = ReturnType<typeof createDust>

export function createDust(canvas: HTMLCanvasElement) {
  const gl = canvas.getContext('webgl2', { alpha: true, premultipliedAlpha: true, antialias: false, powerPreference: 'high-performance' })
  if (!gl) return null
  const prog = gl.createProgram()!
  for (const [type, src] of [[gl.VERTEX_SHADER, VS], [gl.FRAGMENT_SHADER, FS]] as const) {
    const sh = gl.createShader(type)!
    gl.shaderSource(sh, src); gl.compileShader(sh); gl.attachShader(prog, sh)
  }
  gl.linkProgram(prog)
  if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) return null
  gl.useProgram(prog)
  gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA)
  const U = (n: string) => gl.getUniformLocation(prog, n), A = (n: string) => gl.getAttribLocation(prog, n)
  const u = { res: U('res'), T: U('T'), dir: U('dir'), time: U('time'), dpr: U('dpr'), burst: U('burst'), big: U('big'), fa: U('fa'), fb: U('fb'), tr: U('tr'), st: U('st') }
  const loc = { pa: A('pa'), pb: A('pb'), ca: A('ca'), cb: A('cb'), s: A('s') }
  Object.values(loc).forEach((l) => gl.enableVertexAttribArray(l))

  let W = 0, H = 0, dpr = 1, n = 0, scenes: { p: WebGLBuffer; c: WebGLBuffer; fill: number }[] = []
  const seeds = gl.createBuffer()
  const trail = new Float32Array(56), strength = new Float32Array(14)
  let slot = 0, last: { x: number; y: number; t: number } | null = null

  function build(draws: Draw[]) {
    W = canvas.clientWidth; H = canvas.clientHeight
    dpr = Math.min(devicePixelRatio || 1, 2)
    canvas.width = W * dpr; canvas.height = H * dpr
    gl!.viewport(0, 0, canvas.width, canvas.height)
    const holes = W < 900 ? 0.2 : 0.31 // small letters need more chalk to stay readable
    const weak = (navigator.hardwareConcurrency || 4) <= 4
    n = Math.round(Math.min(weak ? 60000 : 170000, Math.max(30000, W * H * 0.105)))
    const sd = new Float32Array(n * 4).map(() => Math.random())
    gl!.bindBuffer(gl!.ARRAY_BUFFER, seeds); gl!.bufferData(gl!.ARRAY_BUFFER, sd, gl!.STATIC_DRAW)
    scenes.forEach((s) => { gl!.deleteBuffer(s.p); gl!.deleteBuffer(s.c) })
    const off = document.createElement('canvas'); off.width = W; off.height = H
    const c2 = off.getContext('2d', { willReadFrequently: true })!
    scenes = draws.map((draw) => {
      c2.clearRect(0, 0, W, H); c2.save(); draw(c2, W, H); c2.restore()
      const px = c2.getImageData(0, 0, W, H).data, hit: number[] = []
      for (let i = 0; i < W * H; i++) if (px[i * 4 + 3] > 60 && grain(i % W, (i / W) | 0) > holes + Math.random() * 0.16) hit.push(i)
      const pos = new Float32Array(n * 2), rgb = new Uint8Array(n * 4)
      // Sorted by x, so each grain travels a short way and the wipe reads as a wipe.
      const pick = new Float64Array(n)
      for (let i = 0; i < n; i++) {
        const q = hit.length ? hit[(Math.random() * hit.length) | 0] : 0
        pick[i] = Math.round((q % W) + (Math.random() - 0.5) * W * 0.12 + W) * 1e8 + q
      }
      pick.sort()
      for (let i = 0; i < n; i++) {
        const q = pick[i] % 1e8
        if (i % 90 === 0 || !hit.length) {
          pos[i * 2] = sd[i * 4] * W; pos[i * 2 + 1] = sd[i * 4 + 1] * H
          rgb.set([237, 230, 211, hit.length ? 55 : 0], i * 4)
        } else {
          pos[i * 2] = (q % W) + Math.random(); pos[i * 2 + 1] = ((q / W) | 0) + Math.random()
          rgb.set([px[q * 4], px[q * 4 + 1], px[q * 4 + 2], 245], i * 4)
        }
      }
      const p = gl!.createBuffer()!, c = gl!.createBuffer()!
      gl!.bindBuffer(gl!.ARRAY_BUFFER, p); gl!.bufferData(gl!.ARRAY_BUFFER, pos, gl!.STATIC_DRAW)
      gl!.bindBuffer(gl!.ARRAY_BUFFER, c); gl!.bufferData(gl!.ARRAY_BUFFER, rgb, gl!.STATIC_DRAW)
      // Big lettering has more board to cover, so each grain is drawn a little larger.
      return { p, c, fill: Math.min(1.7, Math.max(1, Math.sqrt(hit.length / n) * 1.12)) }
    })
  }

  /** The visitor's hand on the board: chalk near it smears along the stroke, then settles back. */
  function rub(x: number, y: number) {
    const now = performance.now()
    if (last && now - last.t < 120) {
      const dx = x - last.x, dy = y - last.y, d = Math.hypot(dx, dy)
      if (d < 7) return
      const k = Math.min(1, 46 / d)
      trail.set([x, y, dx * k, dy * k], slot * 4); strength[slot] = 1; slot = (slot + 1) % 14
    }
    last = { x, y, t: now }
  }

  function render(a: number, b: number, T: number, dir: number, time: number, dt: number, burst = 0) {
    if (!scenes[a] || !scenes[b]) return
    for (let i = 0; i < 14; i++) strength[i] *= Math.exp(-dt * 1.5)
    const g = gl!
    g.clearColor(0, 0, 0, 0); g.clear(g.COLOR_BUFFER_BIT)
    const bind = (buf: WebGLBuffer, l: number, size: number, type: number, norm: boolean) => { g.bindBuffer(g.ARRAY_BUFFER, buf); g.vertexAttribPointer(l, size, type, norm, 0, 0) }
    bind(scenes[a].p, loc.pa, 2, g.FLOAT, false); bind(scenes[b].p, loc.pb, 2, g.FLOAT, false)
    bind(scenes[a].c, loc.ca, 4, g.UNSIGNED_BYTE, true); bind(scenes[b].c, loc.cb, 4, g.UNSIGNED_BYTE, true)
    bind(seeds, loc.s, 4, g.FLOAT, false)
    g.uniform2f(u.res, W, H); g.uniform1f(u.T, T); g.uniform1f(u.dir, dir); g.uniform1f(u.time, time); g.uniform1f(u.dpr, dpr); g.uniform1f(u.fa, scenes[a].fill); g.uniform1f(u.fb, scenes[b].fill)
    g.uniform1f(u.burst, burst); g.uniform1f(u.big, Math.min(1, 0.45 + W / 2400)); g.uniform4fv(u.tr, trail); g.uniform1fv(u.st, strength)
    g.drawArrays(g.POINTS, 0, n)
  }

  return { build, render, rub, destroy: () => { scenes.forEach((s) => { gl.deleteBuffer(s.p); gl.deleteBuffer(s.c) }); gl.deleteBuffer(seeds); gl.deleteProgram(prog); scenes = [] } }
}
