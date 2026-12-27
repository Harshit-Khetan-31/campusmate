import { useMutation, useQueryClient } from '@tanstack/react-query'
import { checkin, getRecentCheckins, undoCheckin } from '../api/endpoints'
import type { CheckinStatus, PendingCheckin } from '../api/types'
import { useToast } from './Toast'
import { hhmm } from './ui'

const said: Record<CheckinStatus, string> = { WENT: 'went', BUNKED: 'bunked', CANCELLED: 'cancelled' }

/** Marks a class with one tap. A wrong tap can be undone from the message at the bottom. */
export function useCheckin() {
  const qc = useQueryClient()
  const toast = useToast()
  const undo = useMutation({
    mutationFn: async (c: PendingCheckin) => {
      const mark = (await getRecentCheckins()).find((r) => r.date === c.date && r.subjectCode === c.subjectCode && hhmm(r.start) === hhmm(c.start))
      if (!mark) throw new Error('Could not find that check-in. Look under recent check-ins on Attendance.')
      return undoCheckin(mark.id)
    },
    onSuccess: () => { void qc.invalidateQueries(); toast('Undone. The class is back on your list.') },
    onError: (e) => toast(e.message),
  })
  const mark = useMutation({
    mutationFn: ({ c, status }: { c: PendingCheckin; status: CheckinStatus }) => checkin([{ date: c.date, start: c.start, subjectCode: c.subjectCode, status }]),
    onSuccess: (_r, { c, status }) => {
      toast(`${c.subjectName}: ${said[status]}.`, () => undo.mutate(c))
      return qc.invalidateQueries() // the buttons stay off until the list is fresh, so a fast second tap can't mark the next class by accident
    },
  })
  return { mark: (c: PendingCheckin, status: CheckinStatus) => mark.mutate({ c, status }), busy: mark.isPending || undo.isPending, error: mark.error }
}
