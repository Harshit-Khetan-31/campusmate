---
name: attendance-domain
description: Exact formulas, edge cases and tests for attendance, safe-to-skip, recovery, full-days-off planner, what-if and GPA. Use before writing or changing any of these.
---
# Attendance and GPA domain

Notation: `a` = classes attended, `t` = classes held so far, `p` = required percent as an integer (default 75).
Everything in integer maths. A student is safe when `100*a >= p*t`.

## Percentage (display only)
`percent = t == 0 ? null : round(1000.0*a/t)/10` (one decimal, display only, never used in decisions).

## Status (always shown as text too)
- `SAFE` if `100*a >= (p+5)*t`
- `WARNING` if `p*t <= 100*a < (p+5)*t`
- `DANGER` if `100*a < p*t`
- `NO_CLASSES` if `t == 0`

## Safe to skip (how many more classes can be missed now and stay at p%)
Largest k ≥ 0 with `100*a >= p*(t+k)` → `k = max(0, floorDiv(100*a - p*t, p))` (p > 0).
Examples (p=75): 31/40 → floor(100/75)=1 · 30/40 → 0 · 45/50 → floor(750/75)=10.

## Must attend (to get back to p%)
Smallest n ≥ 0 with `100*(a+n) >= p*(t+n)` → `n = ceilDiv(p*t - 100*a, 100 - p)` when below, else 0.
p = 100 and a < t → impossible (return `reachable=false`). Examples (p=75): 27/40 → ceil(300/25)=12 · 30/40 → 0.

## What-if
Given attendNext x and missNext y: a' = a + x, t' = t + x + y → recompute status/percent.

## Planner: full days off in a date range
Input: timetable (weekday → classes), holidays, date range [from, to], p.
1. Count upcoming classes per subject in range: u_s.
2. Skip budget per subject if everything else is attended: `b_s = max(0, floorDiv(100*(a_s+u_s) - p*(t_s+u_s), 100))`.
3. Days in range sorted by (fewest classes first, then earliest). A day is "full day off" if for every subject on that day,
   classes that day ≤ remaining b_s. If yes, mark it, subtract. 
4. Output: full days off, remaining per-subject budget, and per-class decisions `SKIP_OK` / `ATTEND` with a reason string.
Always label as a plan based on imported data, assuming all other classes are attended.

## The student's college rules (BMSCE, from the student's portal page)
- Attendance, per course: 85% is the minimum requirement (clear); from 75% up to 85% the student can apply for condonation by the HOD
  (application via the proctor); below 75% is not acceptable (not eligible in that course).
  Built: the student sets the rule (75) and optionally a clear percent (85). Zone = CLEAR if 100a >= clear*t (exactly 85.0% is clear),
  CONDONATION if 100a >= rule*t, else NOT_ELIGIBLE. Bunks and recovery against the clear line are the ordinary canSkip / mustAttend with p = clear.
  The bunk planner defaults to keeping every subject at the clear percent; the student can plan against the rule only.
- Internals: at least 40% of the CIE in each course to be allowed to write the SEE (below that: not eligible). With CIE out of 50 this is 20, which is the default `minCie`.
- Integrated courses (theory + lab): attendance and internals must each be met in every component separately. Built: each part is its own subject (own baseline and
  records) linked with `component_of` + `part`; the course shows the weakest part's zone. Internals are still one marks row per subject.

## Counting classes (ClassCalendar, SemesterMath)
- One lab session = 1 attendance. Lab periods of one subject with at most 10 minutes between them are one session. `subjects.lab_counts_as` (1..4) is the exception per subject.
- Not counted: holidays, classes marked cancelled, days after `users.last_working_day`. Every count goes through `CalendarService`.
- Percentage to counts: total = stored total plus or minus the classes between its date and the new date; attended = every count that shows as that percentage. Several fit: the student picks. None fits: totals up to 3 away, and say so.
- Outlook: best = (a + left) / (t + left); must attend = smallest x with 100(a + x) >= p(t + left). Always an estimate.

## GPA
- SGPA = Σ(credit × gradePoint) / Σ credits (subjects with credits > 0). Grade points from a configurable table
  (default 10-point: O=10, A+=9, A=8, B+=7, B=6, C=5, P=4, F=0).
- CGPA = Σ(SGPA_i × credits_i) / Σ credits_i over semesters.
- PP (passed) / NP (not passed) are grades of 0-credit pass/fail courses: valid only with 0 credits (else a row error),
  no grade points, never in SGPA/CGPA. A semester with only PP/NP rows has no SGPA.
- Target: required SGPA next sem = (target × (C_done + C_next) − CGPA × C_done) / C_next; if > 10 say "not reachable this sem".
GPA uses BigDecimal (scale 2, HALF_UP) because it's a weighted average, not a count.
- A *required* SGPA or points figure is rounded UP (a rounded-down number would not be enough). Target maths uses the exact
  grade points so far, never the rounded CGPA.
- Rest of the degree: required average SGPA = (T x (Cdone + Crem) - pointsDone) / Crem; also best case (all O) and lowest-pass case.

## Marks needed (CIE + SEE)
- Grade = f(CIE, SEE) from the student's own grading scheme: total = CIE + SEE scaled (rounding NONE/UP/HALF_UP/DOWN; NONE
  compares exactly in units of 1/seeRawMax). Missing the CIE, SEE or total minimum is F whatever the total.
- SEE needed for a grade = smallest integer 0..seeRawMax whose resulting grade reaches it (scan, so any rule is honoured).
- Semester plan: one passing grade per subject, minimum total SEE marks, tie = lowest single requirement (exact DP,
  cross-checked against brute force). 0-credit courses and finished subjects are not planned. Internals below the minimum = cannot pass (F).
- The scheme starts as the typical 50 + 50 one and is only "confirmed" once the student saves their own. Past subjects with
  exam marks + grade replay through it (`/grading-scheme/check`): all must match before the numbers are trusted.

## Edge cases that must have tests
0/0 · exactly p% · 1 below p% · 100% · p=100 · attended > total (reject at import) · negative numbers (reject) ·
subject in attendance but not in timetable (warn) · range with only holidays · empty timetable.

## College rules (fill in from the student's college)
- Required percent: 75 (confirm). Per subject or overall: per subject (confirm).
- Medical / duty leave counted as present? (confirm) · Labs counted as one class or two? (confirm)
