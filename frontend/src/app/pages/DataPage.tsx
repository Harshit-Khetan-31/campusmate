import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { deleteMyData, loadSample, logoutAll, setThreshold } from '../../api/endpoints'
import { useAuth } from '../../auth/useAuth'
import { RuleSettings } from '../../components/RuleSettings'
import { Btn, Label, Panel, Title } from '../../components/ui'
import { DropImport, QuickAdd, SubjectsPanel, TemplateLinks } from './importParts'
import { PhotoImport } from './PhotoImport'

export default function DataPage() {
  const { user, signOut } = useAuth()
  const [params] = useSearchParams()
  const qc = useQueryClient()
  const [rule, setRule] = useState(user?.thresholdPercent ?? 75)
  const [clear, setClear] = useState<number | null>(user?.clearPercent ?? null)
  const [msg, setMsg] = useState('')
  const [confirm, setConfirm] = useState('')
  const [asking, setAsking] = useState(false)
  const saveRule = useMutation({ mutationFn: () => setThreshold(rule, clear), onSuccess: () => { qc.invalidateQueries(); setMsg('Rule saved.') } })
  const sample = useMutation({ mutationFn: loadSample, onSuccess: () => { qc.invalidateQueries(); setMsg('Sample data loaded.') } })
  const wipe = useMutation({
    mutationFn: deleteMyData,
    onSuccess: () => { qc.invalidateQueries(); setAsking(false); setConfirm(''); setMsg('All your data is deleted. Add it again below whenever you like.') },
  })
  const [askingOut, setAskingOut] = useState(false)
  const everywhere = useMutation({ mutationFn: logoutAll, onSuccess: signOut })
  const refreshed = () => { qc.invalidateQueries(); setMsg('Imported. If a timetable added subjects, type their attendance under "Attendance" below.') }

  return (
    <div className="grid gap-6">
      <Title sub="Upload once a sem. After that, one tap per class on Today.">Your data</Title>
      {msg && <p className="font-hand text-lg text-chalk-green" role="status">{msg}</p>}
      <Panel>
        <Label>Attendance rule</Label>
        <div className="mt-3">
          <RuleSettings rule={rule} clear={clear} onChange={(r, c) => { setRule(r); setClear(c) }} />
          <Btn className="mt-3" onClick={() => saveRule.mutate()}
            disabled={saveRule.isPending || (clear !== null && clear <= rule) || (rule === user?.thresholdPercent && clear === (user?.clearPercent ?? null))}>Save rule</Btn>
        </div>
      </Panel>
      <div>
        <h2 className="mb-3 font-chalk text-2xl font-bold">Snap a photo</h2>
        <PhotoImport onDone={refreshed} initialType={params.get('photo') ?? undefined} />
      </div>
      <div>
        <h2 className="mb-3 font-chalk text-2xl font-bold">Drop files</h2>
        <DropImport onDone={refreshed} />
        <div className="mt-2"><TemplateLinks /></div>
      </div>
      <div>
        <h2 className="mb-3 font-chalk text-2xl font-bold">Attendance: quick add or update totals</h2>
        <QuickAdd onDone={refreshed} />
      </div>
      <SubjectsPanel />
      {user?.demo && (
        <Panel>
          <Label>Sample data</Label>
          <p className="mt-2 font-hand text-lg">This is a guest account with made-up data. Reload it any time to start over.</p>
          <Btn className="mt-3" onClick={() => sample.mutate()} disabled={sample.isPending}>Reload sample data</Btn>
        </Panel>
      )}
      {!user?.demo && (
        <Panel>
          <Label>Your logins</Label>
          <p className="mt-2 font-hand text-lg">Lost a phone, or stayed signed in on a shared computer? End every login at once. You will need your password again, here too. The other devices clear themselves the next time they are online.</p>
          {!askingOut ? <Btn className="mt-3" onClick={() => setAskingOut(true)}>Sign out on all devices</Btn> : (
            <div className="mt-3 flex flex-wrap gap-3">
              <Btn variant="main" disabled={everywhere.isPending} onClick={() => everywhere.mutate()}>{everywhere.isPending ? 'Signing out...' : 'Yes, sign out everywhere'}</Btn>
              <Btn variant="quiet" onClick={() => setAskingOut(false)}>Cancel</Btn>
            </div>
          )}
          {everywhere.error && <p className="mt-2 text-chalk-red" role="alert">{everywhere.error.message}</p>}
        </Panel>
      )}
      <Panel className="border-chalk-red/50">
        <Label>Delete my data</Label>
        <p className="mt-2 font-hand text-lg">Removes your subjects, timetable, attendance, check-ins, deadlines, exams, grades and holidays. Your account and rule stay.</p>
        {!asking ? (
          <Btn className="mt-3 border-chalk-red text-chalk-red" onClick={() => setAsking(true)}>Delete all my data</Btn>
        ) : (
          <div className="mt-3 grid gap-3">
            <label className="font-hand text-lg">Type DELETE to confirm
              <input value={confirm} onChange={(e) => setConfirm(e.target.value)} autoComplete="off"
                className="mt-1 block min-h-11 w-full max-w-xs rounded-sm border-2 border-chalk-red/60 bg-board-dark/60 px-3 text-chalk focus:outline-none" />
            </label>
            <div className="flex flex-wrap gap-3">
              <Btn className="border-chalk-red text-chalk-red" disabled={confirm !== 'DELETE' || wipe.isPending} onClick={() => wipe.mutate()}>
                {wipe.isPending ? 'Deleting...' : 'Delete everything'}
              </Btn>
              <Btn variant="quiet" onClick={() => { setAsking(false); setConfirm('') }}>Cancel</Btn>
            </div>
            {wipe.error && <p className="text-chalk-red" role="alert">{wipe.error.message}</p>}
          </div>
        )}
      </Panel>
    </div>
  )
}
