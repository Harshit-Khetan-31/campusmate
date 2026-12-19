import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { loadSample, setThreshold } from '../../api/endpoints'
import { useAuth } from '../../auth/useAuth'
import { Btn, MateSays, Panel } from '../../components/ui'
import { DropImport, QuickAdd, TemplateLinks } from './importParts'
import { PhotoImport } from './PhotoImport'

/** First visit: one step per screen. Rule -> your data (pick the easiest way) -> done. */
export default function WelcomePage() {
  const { user } = useAuth()
  const qc = useQueryClient()
  const navigate = useNavigate()
  const [step, setStep] = useState(0)
  const [rule, setRule] = useState(user?.thresholdPercent ?? 75)
  const [way, setWay] = useState<'quick' | 'files' | 'photo' | null>(null)

  const saveRule = useMutation({ mutationFn: () => setThreshold(rule), onSuccess: () => { qc.invalidateQueries({ queryKey: ['me'] }); setStep(1) } })
  const sample = useMutation({ mutationFn: loadSample, onSuccess: () => done() })
  const done = () => { qc.invalidateQueries(); setStep(2) }
  const first = user?.name.split(' ')[0] ?? 'there'

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mb-8 flex gap-2" aria-label={`Step ${step + 1} of 3`}>
        {[0, 1, 2].map((i) => <span key={i} className={`h-1.5 flex-1 rounded-full ${i <= step ? 'bg-chalk-yellow' : 'bg-chalk/20'}`} />)}
      </div>

      {step === 0 && (
        <div className="grid gap-8">
          <MateSays mood="chill">Hey {first}! What's your college's attendance rule?</MateSays>
          <Panel>
            <label htmlFor="rule" className="font-hand text-lg">Minimum attendance per subject</label>
            <div className="mt-3 flex items-center gap-5">
              <input id="rule" type="range" min={50} max={100} value={rule} onChange={(e) => setRule(Number(e.target.value))}
                className="h-2 flex-1 accent-[#F1C84B]" />
              <span className="chalk-rough w-24 text-right font-chalk text-5xl font-bold">{rule}%</span>
            </div>
            <p className="mt-2 text-sm text-chalk-dim">Most colleges use 75%. You can change this later in Your data.</p>
          </Panel>
          <Btn variant="main" className="justify-self-start" onClick={() => saveRule.mutate()} disabled={saveRule.isPending}>Next</Btn>
        </div>
      )}

      {step === 1 && (
        <div className="grid gap-6">
          <MateSays mood="careful">Let's get your data in. Pick whatever's easiest.</MateSays>
          {way === null && (
            <div className="grid gap-4 md:grid-cols-3">
              <button onClick={() => setWay('quick')} className="chalk-panel p-6 text-left hover:border-chalk-yellow">
                <div className="font-chalk text-2xl font-bold">Quick add</div>
                <p className="mt-2 font-hand text-lg text-chalk-dim">Type each subject with classes attended and held. About a minute.</p>
              </button>
              <button onClick={() => setWay('photo')} className="chalk-panel p-6 text-left hover:border-chalk-yellow">
                <div className="font-chalk text-2xl font-bold">Snap a photo</div>
                <p className="mt-2 font-hand text-lg text-chalk-dim">Photo of your timetable or attendance report. You check what I read before saving.</p>
              </button>
              <button onClick={() => setWay('files')} className="chalk-panel p-6 text-left hover:border-chalk-yellow">
                <div className="font-chalk text-2xl font-bold">Drop your files</div>
                <p className="mt-2 font-hand text-lg text-chalk-dim">CSV or Excel, all at once. I'll work out which file is what.</p>
              </button>
            </div>
          )}
          {way === 'quick' && <QuickAdd onDone={done} />}
          {way === 'files' && <><DropImport onDone={done} /><TemplateLinks /></>}
          {way === 'photo' && <PhotoImport onDone={done} />}
          <div className="flex flex-wrap items-center gap-4">
            {way !== null && <Btn variant="quiet" onClick={() => setWay(null)}>Back</Btn>}
            {user?.demo && (
              <Btn variant="quiet" onClick={() => sample.mutate()} disabled={sample.isPending}>
                {sample.isPending ? 'Loading sample data...' : 'Just exploring? Load sample data'}
              </Btn>
            )}
          </div>
        </div>
      )}

      {step === 2 && (
        <div className="grid gap-6">
          <MateSays mood="motivate">Done! Your board is ready. Let's see the scene.</MateSays>
          <Btn variant="main" className="justify-self-start" onClick={() => navigate('/app')}>Take me to Today</Btn>
        </div>
      )}
    </div>
  )
}
