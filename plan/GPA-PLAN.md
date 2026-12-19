# Plan: PP grade fix, semester-wise GPA overview, marks-needed planner

## Context
- **Bug today:** a grade-card photo import fails on row 6 (`25MA1HSICE`, 0 credits, grade `PP`) because `GradeScale.TEN_POINT` only knows O, A+, A, B+, B, C, P, F. Almost every semester has one 0-credit pass/fail course graded `PP`, so this blocks every real grade-card import.
- **Wanted next:** (a) a semester-by-semester overview on the GPA page with targets for future semesters, and (b) for the current semester, the marks the student needs in each subject to reach the CGPA they want, using their own college's rules.
- **Rule that still holds:** the AI understands, Java decides. Every grade, SGPA, CGPA and "marks needed" number comes from tested Java code. Integer maths for marks; BigDecimal for GPA (already used in `GpaMath`).

After approval, this plan is copied into `plan/TASKS.md` as T9–T12 (below the current tasks), with the reasons in `plan/DECISIONS.md`.

---

## T9 — Accept `PP` for 0-credit courses (do first, ~30 min)
No database migration is needed: `grades.grade` is `VARCHAR(3)` with no CHECK constraint (`V1__init.sql:97`), so `PP` already fits. The rejection happens in Java.

1. `backend/.../gpa/domain/GradeScale.java`: add a set of **non-credit grades** alongside the points map: `PP` (passed) and `NP` (not passed; name to be confirmed, see questions). New methods `isNonCredit(grade)`; `isKnown` accepts them; `pointsFor` still throws for them (they have no grade points).
2. `GpaMath.summarize` (`GpaMath.java:35`): already skips `credits == 0`. Add a check: a non-credit grade with `credits > 0` → `IllegalArgumentException` (cannot be part of a GPA). A normal letter grade with 0 credits stays allowed (some audit courses).
3. `ImportService.grade()` (`ImportService.java:407`) + the GRADES row parse (`:333`): accept `PP`/`NP`; cross-field row error "PP is only for 0-credit courses" when credits > 0; update the error text to list all grades.
4. `PhotoReader.java` prompt (~line 103): tell the vision model `PP`/`NP` are valid grades so it copies them as written.
5. Docs/contract: `docs/DATA-FORMAT.md` grades row, `contracts/API.md` grade list, `sample-data/grades.csv` gets one `0,PP` row per semester (so the demo shows it).
6. Tests (`GpaMathTest`, import test): PP with 0 credits is ignored in SGPA/CGPA; PP with credits is rejected; NP likewise; a semester with only a PP row has no SGPA; import accepts the exact 8 rows from the screenshot (expected SGPA asserted in the test).

---

## T10 — Semester-wise overview on the GPA page (~90 min)
Data already exists (all grade rows per semester); this is mostly API shape + UI.

**Contract first** (`contracts/API.md` + `contracts/examples/gpa.json`): extend `GET /gpa` (additive, old fields unchanged):
```
semesters: [{ sem, sgpa, credits, cgpaAfter,            // running CGPA after this sem
              subjects: [{code, credits, grade, points|null}],
              nonCredit: [{code, grade}] }]             // PP/NP courses, shown, not counted
cgpa, totalCredits, best: {sem, sgpa}, latestChange      // SGPA change vs previous sem
```
- `GpaMath`: add `cgpaAfter` per semester (cumulative from raw points, same no-drift method already used).
- **Semester-scoped import:** today "replace" deletes *all* grades (`ImportService.java:531`). Add a third mode for grades: "replace only the semesters in this file". This is what makes "upload Sem 2 grade card" safe without wiping Sem 1. UI: the checkbox becomes a 3-way choice, default = replace only these semesters.
- **UI (`frontend/src/app/pages/GpaPage.tsx`):** chalkboard style, no new colours.
  - SGPA bars + a chalk line for running CGPA on the same chart (Recharts `ComposedChart`).
  - One card per semester (a "grade card" look): SGPA, credits, each subject with grade, PP courses shown with a "pass/fail, not in GPA" note. Collapsed by default except latest.
  - "Add Sem N grade card" button → goes to import with type=grades and semester-scoped mode preselected.
  - Small stats: best sem, change vs last sem, credits done / total.

---

## T11 — Multi-semester target planner (~60 min)
Upgrade the target calculator from "next sem only" to "rest of the degree".

- User setting (stored on user row, V2 migration): `total_semesters` (default 8) and optional planned credits per future semester (default = average of past semesters; editable).
- `GpaMath.targetPlan(targetCgpa, pointsDone, creditsDone, futureCredits[])`:
  - required average SGPA over all remaining semesters = (T × (Cdone + Crem) − pointsDone) / Crem;
  - also: required SGPA if you only fix it next sem; **max reachable CGPA** (all O from now); **min CGPA guaranteed** (all P);
  - not reachable when required > 10; already secured when ≤ 0 (existing behaviour kept).
- API: `POST /gpa/target-plan` (contract first). Keep `POST /gpa/target` unchanged for the chat tool.
- UI: under the overview, a row of future semester chips showing "need ≥ x.xx" each, and an honest line when it's out of reach ("highest you can now reach is 9.62").

---

## T12 — Marks needed per subject for a target (main feature, ~3–4 h, split in parts)

### Recommendation on "training the model on my data"
**Don't train a model for this; encode your college's rule table once and test it against your data.**
- At an autonomous college the grade is a fixed function of marks written in the regulations (e.g. CIE out of 50 + SEE out of 100 scaled to 50, total → grade bands, plus minimum-marks-to-pass rules). A model trained on ~40 rows of one student would *guess* the band edges and be wrong exactly at the edges (89 vs 90), which is where the student needs the answer.
- Your past data is still very valuable: it becomes a **verification test**. Enter past subjects' CIE + SEE marks + the grade you got; Java replays them through the rule table and flags any row where the computed grade disagrees. All rows match → the rule table is proven against your college. A mismatch → a band or rounding rule is wrong, fix the table.
- The AI's job: read the regulation page / marks sheet photo into a **draft** rule table (like photo import today), which you check before saving. It never decides a grade.
- If the college turns out to use relative grading (bands move per class), then marks-needed can only be an estimate: show it labelled "estimate" with the band you entered.

### P12a — Grading scheme (rule table)
- V2 migration `grading_schemes`: `id, user_id, name, cie_max, see_raw_max, see_scaled_max, min_cie, min_see_raw, min_total, see_rounding (UP|HALF_UP|NONE)` and `grade_bands(scheme_id, grade, min_total, points)`. All integers. One preset "BMSCE (confirm)" seeded from the regulation; each user gets their own copy they can edit.
- Domain `gpa/domain/MarksScheme.java` (pure Java): `gradeFor(cie, seeRaw)` including pass-minimums and the SEE scaling/rounding rule.
- API: `GET/PUT /grading-scheme` (validated: bands contiguous, no overlaps, points ≤ 10).
- UI: a settings panel listing bands as an editable table, with the "check against my past results" button.

### P12b — Current-semester marks
- V2 table `subject_marks`: `user_id, semester, subject_code, credits, cie_obtained, cie_max, see_raw (nullable), grade (nullable)` (unique per user/sem/code). Optional component breakdown (CIE1, CIE2, quiz, lab) later.
- New import type `marks`: `semester,subject_code,credits,cie_obtained,cie_max[,see_raw,grade]` (CSV/Excel/photo, same preview → check → save flow). Rows with `see_raw + grade` are the verification set from past sems.

### P12c — Maths (`gpa/domain/MarksPlanner.java`, integers only)
1. **Per subject, per grade:** minimum SEE raw marks to reach that grade given current CIE = smallest integer `s` with `gradeFor(cie, s) ≥ grade`, also meeting min SEE pass mark. Solve by scanning `s = 0..see_raw_max` (≤ 101 steps, exact, handles any rounding rule; no formula drift). Result: needed marks, or "not reachable" / "already guaranteed".
2. **Whole semester plan:** required SGPA this sem comes from T11. Choose one target grade per subject so that Σ credits × points ≥ needed points, **minimising the total SEE marks needed** (ties: minimise the hardest single subject). Exact knapsack DP over integer credit-points (≤ ~12 subjects × ~8 grades × ≤ 250 points: tiny). PP courses: only "marks to pass".
3. Output per subject: target grade, SEE marks needed out of `see_raw_max`, "already safe" / "not reachable"; plus overall "needs avg x% in SEE".
4. **Tests (before UI):** band edges (89/90), SEE rounding edge, min-SEE pass beats band, CIE already enough for P, target unreachable, target already secured, PP-only subject, DP result equals brute force on random small cases, past-data replay with a deliberate mismatch.

### P12d — API, chat, UI
- `POST /gpa/marks-plan {semester, targetCgpa | targetSgpa}` and `GET /gpa/marks-needed?subject=&grade=` (contract + examples first).
- Chat tools: `marks_needed(subject, grade)`, `marks_plan(targetCgpa)`; rule-based fallback patterns ("how much do I need in DBMS for an A+").
- GPA page "This semester" panel: table subject → CIE so far → target grade (changeable dropdown, plan recomputes) → SEE needed. Copy: "Based on your imported marks and the grading rules you entered; confirm with your department."

---

## Extra ideas (review and strike what you don't want)
- **Backlogs / F:** supplementary exam replaces F; CGPA uses the latest attempt; show "credits earned vs registered".
- **CGPA → percentage** and **class labels** (first class / distinction) using the formula from your regulations (stored in the scheme, not hard-coded).
- **Placement / scholarship cutoffs:** user-set lines (e.g. 7.5, 8.0) drawn on the CGPA chart, with "safe by x.xx".
- **What-if sliders:** drag a subject's expected grade and watch SGPA/CGPA change live (numbers still from the API, debounced).
- **CIE tracker:** enter each internal test as it happens; marks-needed updates automatically.
- **Grade report export** (PDF/CSV of all semesters) for applications.

## Order and cut line
T9 (today, unblocks import) → T10 → T11 → P12a → P12b → P12c (tests) → P12d. If time runs out, stop after any step; never ship P12d without P12c tests and a passing past-data replay.

## Files touched (main ones)
- Backend: `gpa/domain/GradeScale.java`, `GpaMath.java`, new `MarksScheme.java`, `MarksPlanner.java`; `gpa/GpaService.java`, `GpaController.java`; `importer/ImportService.java`, `PhotoReader.java`; `db/migration/V2__gpa_planning.sql`; chat tool registry; tests under `src/test/.../gpa/`.
- Frontend: `app/pages/GpaPage.tsx` (+ small components), `api/endpoints.ts`, import page grade mode.
- Docs: `contracts/API.md` + examples, `docs/DATA-FORMAT.md`, `sample-data/grades.csv`, new `sample-data/marks.csv`, attendance-domain skill (GPA/marks section), `plan/TASKS.md`, `plan/DECISIONS.md`.

## Verification
- `scripts/check.sh` after each task (backend tests, frontend build, secret scan).
- T9: re-import the exact 8 rows from the screenshot → "8 of 8 rows look right", saves, GPA page shows the PP course as pass/fail and the same CGPA.
- T10: import Sem 1, then Sem 2 with semester-scoped mode → Sem 1 untouched; running CGPA line matches `GpaMath` tests.
- T11/T12: unit tests incl. brute-force cross-check; past-data replay all green against your real marks; click-through in the browser on 375 px and desktop.

## Questions for your review
1. What is the not-passed grade for 0-credit courses called (`NP`, `F`, `NE`…)? Any other special grades (`W`, `I`, `AB`, `X`)?
2. Exact BMSCE scheme: CIE max, SEE max and scaling, minimum CIE / SEE / total to pass, how SEE scaling is rounded, the band table. A photo of the regulation page is ideal.
3. Does a failed subject (F) count in SGPA with 0 points, and does CGPA use the supplementary grade later?
4. Total semesters (8?) and typical credits per semester.
