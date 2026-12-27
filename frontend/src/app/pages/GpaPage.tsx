import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getGpa } from '../../api/endpoints'
import { EmptyData, ErrorBox, Skeleton, Title } from '../../components/ui'
import { DegreePlanner } from './gpa/DegreePlanner'
import { MarksPlanner } from './gpa/MarksPlanner'
import { Overview } from './gpa/Overview'
import { SchemeEditor } from './gpa/SchemeEditor'

export default function GpaPage() {
  const q = useQuery({ queryKey: ['gpa'], queryFn: getGpa })
  // Changing the grading scheme makes any shown marks plan out of date, so the planner starts fresh.
  const [schemeVersion, setSchemeVersion] = useState(0)
  if (q.isLoading) return <Skeleton what="your grades" />
  if (q.error && !q.data) return <ErrorBox error={q.error} retry={() => q.refetch()} />
  const g = q.data!
  const hasGrades = g.semesters.length > 0

  return (
    <div className="grid gap-6">
      <Title sub={hasGrades ? `${g.totalCredits} credits so far, on a 10-point scale.` : 'Grades, targets and the exam marks you need.'}>GPA</Title>
      {hasGrades ? (
        <>
          <Overview g={g} />
          <DegreePlanner g={g} />
        </>
      ) : <EmptyData what="grade card" />}
      <MarksPlanner key={schemeVersion} />
      <SchemeEditor onChanged={() => setSchemeVersion((v) => v + 1)} />
    </div>
  )
}
