/**
 * The attendance rule: one slider for the minimum (e.g. 75%), and an optional "clear" percent for colleges that have a
 * condonation band (e.g. 85% or more is clear, 75% up to 85% can apply for the HOD's condonation, below 75% is not eligible).
 */
export function RuleSettings({ rule, clear, onChange }: { rule: number; clear: number | null; onChange: (rule: number, clear: number | null) => void }) {
  const field = 'min-h-11 w-20 rounded-sm border-2 border-chalk/40 bg-board-dark/60 px-3 text-chalk focus:border-chalk-yellow focus:outline-none'
  const setRule = (r: number) => onChange(r, clear !== null && clear <= r ? Math.min(100, r + 1) : clear)
  return (
    <div>
      <div className="flex flex-wrap items-center gap-4">
        <input aria-label="Attendance rule percent" type="range" min={50} max={100} value={rule} onChange={(e) => setRule(Number(e.target.value))} className="h-2 w-60 max-w-full accent-[#F1C84B]" />
        <span className="chalk-rough font-chalk text-3xl font-bold">{rule}%</span>
      </div>
      <label className="mt-4 flex min-h-11 items-center gap-3 font-hand text-lg">
        <input type="checkbox" className="h-5 w-5 accent-[#F1C84B]" checked={clear !== null}
          onChange={(e) => onChange(rule, e.target.checked ? Math.min(100, Math.max(85, rule + 1)) : null)} />
        My college has a condonation band
      </label>
      {clear !== null && (
        <div className="mt-2 flex flex-wrap items-center gap-3 font-hand text-lg">
          <span>At least</span>
          <input aria-label="Clear eligibility percent" className={field} inputMode="numeric" value={clear}
            onChange={(e) => { const v = Number(e.target.value.replace(/\D/g, '')); onChange(rule, Number.isNaN(v) ? rule + 1 : Math.min(100, v)) }} />
          <span>% is clear. From {rule}% up to {clear}% you can apply for condonation. Below {rule}% is not eligible.</span>
        </div>
      )}
      {clear !== null && clear <= rule && <p className="mt-1 text-chalk-red" role="alert">The clear percent must be above {rule}%.</p>}
    </div>
  )
}
