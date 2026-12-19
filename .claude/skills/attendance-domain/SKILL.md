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

## GPA
- SGPA = Σ(credit × gradePoint) / Σ credits (subjects with credits > 0). Grade points from a configurable table
  (default 10-point: O=10, A+=9, A=8, B+=7, B=6, C=5, P=4, F=0).
- CGPA = Σ(SGPA_i × credits_i) / Σ credits_i over semesters.
- PP (passed) / NP (not passed) are grades of 0-credit pass/fail courses: valid only with 0 credits (else a row error),
  no grade points, never in SGPA/CGPA. A semester with only PP/NP rows has no SGPA.
- Target: required SGPA next sem = (target × (C_done + C_next) − CGPA × C_done) / C_next; if > 10 say "not reachable this sem".
GPA uses BigDecimal (scale 2, HALF_UP) because it's a weighted average, not a count.

## Edge cases that must have tests
0/0 · exactly p% · 1 below p% · 100% · p=100 · attended > total (reject at import) · negative numbers (reject) ·
subject in attendance but not in timetable (warn) · range with only holidays · empty timetable.

## College rules (fill in from the student's college)
- Required percent: 75 (confirm). Per subject or overall: per subject (confirm).
- Medical / duty leave counted as present? (confirm) · Labs counted as one class or two? (confirm)
