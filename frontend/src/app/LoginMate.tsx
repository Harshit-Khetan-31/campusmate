/**
 * Mate on the login page: eyes follow what you type in the email box, hands cover the eyes while you type the
 * password (and peek when you choose "show"). Pure SVG + CSS transitions, no animation library.
 */
export function LoginMate({ look, cover, peek, sad }: { look: number; cover: boolean; peek: boolean; sad: boolean }) {
  const dx = -5 + Math.min(1, look) * 10 // -5 (left) .. +5 (right)
  const hand = cover ? (peek ? 'translateY(6px)' : 'translateY(0)') : 'translateY(46px)'
  return (
    <svg width="132" height="132" viewBox="0 0 132 132" aria-hidden="true" className="chalk-rough shrink-0 overflow-visible">
      <g fill="none" stroke="#EDE6D3" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="66" cy="68" r="44" />
        <path d="M26 54 Q40 18 70 22 Q100 24 108 54 Q92 40 66 40 Q42 40 26 54 Z" fill="#EDE6D3" fillOpacity="0.85" />
        <g style={{ transform: `translateX(${dx}px)`, transition: 'transform .25s ease-out' }}>
          <circle cx="50" cy="66" r="3.4" fill="#EDE6D3" />
          <circle cx="82" cy="66" r="3.4" fill="#EDE6D3" />
        </g>
        <path d={sad ? 'M50 92 Q66 84 82 92' : cover ? 'M54 90 Q66 94 78 90' : 'M48 86 Q66 100 84 86'} stroke="#F1C84B"
          style={{ transition: 'd .3s' }} />
        <g style={{ transform: hand, transition: 'transform .35s cubic-bezier(.3,1.4,.5,1)' }}>
          <path d="M28 96 Q30 64 50 62 Q60 62 60 72 Q58 80 46 80" fill="#1F3A2E" />
          <path d="M104 96 Q102 64 82 62 Q72 62 72 72 Q74 80 86 80" fill="#1F3A2E" />
        </g>
      </g>
    </svg>
  )
}
