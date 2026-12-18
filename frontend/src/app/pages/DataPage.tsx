import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { loadSample, setThreshold } from '../../api/endpoints'
import { useAuth } from '../../auth/useAuth'
import { Btn, Label, Panel, Title } from '../../components/ui'
import { DropImport, QuickAdd, TemplateLinks } from './importParts'

export default function DataPage() {
  const { user } = useAuth()
  const qc = useQueryClient()
  const [rule, setRule] = useState(user?.thresholdPercent ?? 75)
  const [msg, setMsg] = useState('')
  const saveRule = useMutation({ mutationFn: () => setThreshold(rule), onSuccess: () => { qc.invalidateQueries(); setMsg('Rule saved.') } })
  const sample = useMutation({ mutationFn: loadSample, onSuccess: () => { qc.invalidateQueries(); setMsg('Sample data loaded. Your old data was replaced.') } })
  const refreshed = () => { qc.invalidateQueries(); setMsg('Imported. Your numbers are updated.') }

  return (
    <div className="grid gap-6">
      <Title sub="Upload once a sem. After that, one tap per class on Today.">Your data</Title>
      {msg && <p className="font-hand text-lg text-chalk-green" role="status">{msg}</p>}
      <Panel>
        <Label>Attendance rule</Label>
        <div className="mt-3 flex flex-wrap items-center gap-4">
          <input aria-label="Attendance rule percent" type="range" min={50} max={100} value={rule} onChange={(e) => setRule(Number(e.target.value))} className="h-2 w-60 accent-[#F1C84B]" />
          <span className="font-chalk text-3xl font-bold">{rule}%</span>
          <Btn onClick={() => saveRule.mutate()} disabled={saveRule.isPending || rule === user?.thresholdPercent}>Save rule</Btn>
        </div>
      </Panel>
      <div>
        <h2 className="mb-3 font-chalk text-2xl font-bold">Drop files</h2>
        <DropImport onDone={refreshed} />
        <div className="mt-2"><TemplateLinks /></div>
      </div>
      <div>
        <h2 className="mb-3 font-chalk text-2xl font-bold">Quick add or update totals</h2>
        <QuickAdd onDone={refreshed} />
      </div>
      <Panel>
        <Label>Sample data</Label>
        <p className="mt-2 font-hand text-lg">Made-up data for trying things out. It replaces everything in your account.</p>
        <Btn className="mt-3" onClick={() => sample.mutate()} disabled={sample.isPending}>Load sample data</Btn>
      </Panel>
    </div>
  )
}
