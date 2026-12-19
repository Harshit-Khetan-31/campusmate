# Plan: semester-wise grade card, "marks I need" calculator, GPA overview, PP (0-credit) grades

Status: PLAN ONLY, for the student to review and edit. Nothing here is built yet. (Previous plan, speed work, is done.)

## Context
The student imported their grade card by photo (Sem 1, 8 subjects) and hit `Row 6 (grade): grade 'PP' is not one of
O, A+, A, B+, B, C, P, F`. Almost every semester has one 0-credit course that is only pass/fail ("PP" = passed
the internal requirement). They also want:
1. a semester-wise grade card they can add and edit (not only import),
2. a GPA page that shows all progress: SGPA/CGPA per semester, targets for the next semesters,
3. a calculator that says what marks they need in each subject to reach the CGPA they want, following THEIR
   college's rules (they plan to "train the model" on their own data).

Core promise stays: the AI understands, Java decides. "Training" = teaching Java the college's rules from the
student's own data (a rule table + their past results), never letting the AI invent a number.

## Findings from the code (so the plan is grounded)
- `grades.grade` is `VARCHAR(3)` (db/migration/V1__init.sql:91-99): "PP" already fits, NO migration is needed for PP.
- The rejection comes from `ImportService.grade()` (importer/ImportService.java:~407) via
  `GradeScale.TEN_POINT.isKnown` (gpa/domain/GradeScale.java:10, letters O,A+,A,B+,B,C,P,F only).
- `GpaMath.summarize` already skips `credits == 0` rows (gpa/domain/GpaMath.java:37-39), so a PP course with 0 credits
  can never change SGPA/CGPA. `GradeScale.pointsFor("PP")` throws, so PP must only be accepted when credits = 0.
- Credits are integers everywhere (import max 40, `grades.credits INT`). Some colleges use 1.5 / 0.5 credits: confirm.
- GPA endpoints today: `GET /gpa`, `POST /gpa/target` (required SGPA for a target CGPA over the next semester only).
  GPA page: CGPA number, SGPA bar chart, one target form (frontend/src/app/pages/GpaPage.tsx).
- Grades can only be changed by re-importing (no edit/delete in the app). Photo import of a grade card already works.

## Phase 0: PP fix (small, do first, about 30 min, touches the maths so needs the student's OK)
- Add pass/fail marks: `PP` (passed). Also `NP`/`NF` (not passed) if the student confirms. Rule: accepted ONLY when
  `credits == 0`; with credits > 0 the row is rejected with "PP is only for 0-credit courses".
- `GradeScale`: add `isPassFail(String)`; keep `pointsFor` strict (PP never has points).
- `ImportService`: `GradeRow` parsing (line ~336) validates grade together with credits; error text lists the letters
  plus "PP for 0-credit courses".
- `PhotoReader.prompt`: tell the AI that 0-credit courses show PP/NP and grades are O, A+, A, B+, B, C, P, F.
- Tests: `GpaMathTest` (PP row with 0 credits does not change SGPA/CGPA; PP with credits is rejected),
  importer test (PP with 0 credits ok, PP with 4 credits error), `docs/DATA-FORMAT.md` grades row.
- Student re-checks the photo table: change nothing else, press "Check these rows" again.

## Phase 1: semester-wise grade card you can edit (about 1.5 h)
- Contract first (`contracts/API.md` + `contracts/examples/grades.json`):
  - `GET /gpa/grades` -> `{semesters:[{sem, sgpa, credits, subjects:[{subjectCode, subjectName?, credits, grade}]}]}`
  - `PUT /gpa/semesters/{sem}` body `{subjects:[{subjectCode, credits, grade}]}` replaces that one semester (validated like import,
    one transaction), `DELETE /gpa/semesters/{sem}`.
- Backend: `GpaService` + `GradeRepository` (already exists), user id only from the JWT; tests incl. a cross-user check in `ApiFlowIT`.
- Frontend: GPA page gets a "Grade card" panel: tabs Sem 1..8 (+ add semester), editable table (code, name optional,
  credits, grade picker incl. PP), live SGPA for the semester computed by the backend after save (frontend never recalculates).
  Reuse the photo reader table pattern from `app/pages/PhotoImport.tsx`.
- Subject names: optional `subject_name` column (migration V2) so the overview shows names, not "25CS1ESIPP".

## Phase 2: GPA overview (progress at a glance) (about 1.5 h)
Backend returns everything (Java computes); frontend only draws.
- Timeline: SGPA per semester AND cumulative CGPA after each semester (line chart), credits earned, trend arrow.
- Semester cards (expand to see each subject + grade), best/worst semester, grade distribution (how many O, A+, ...).
- Summary strip: CGPA, credits done / credits needed to graduate (student sets total credits, default 160), semesters left.
- Honest copy: "worked out from the grades you entered; confirm on your official grade card".
- New endpoint `GET /gpa/overview`; Mate tool `gpa_overview()` so chat can say "your CGPA after sem 3 was 8.9".

## Phase 3: targets for the next semesters (about 1.5 h)
- Multi-semester path: "I want 9.0 CGPA by sem 8": required average SGPA for each remaining semester, feasibility
  (>10 = not reachable, say so honestly), and "if you get 8.5 every sem you finish at X". All in `GpaMath` with BigDecimal, tested.
- Keep the existing next-semester target; show the required SGPA as a progress bar on the overview.
- What-if grade simulator: change a grade in an old semester (e.g. improve a C to B+ via re-exam) and see CGPA move.

## Phase 4: "marks I need in each subject" (the college-specific part) (about 3 h plus the student's data)
Goal: for a target SGPA this semester, say per subject which grade to aim for and how many marks that means.

How it works (all Java, tested, never the AI):
1. **College grading rules** stored as data, one row set per user (later per college), entered once from the grade-card/
   scheme document or imported as CSV `grading-rules.csv`:
   - marks-to-grade cutoffs (e.g. O >= 90 ... P >= 40, F below), or "relative grading" flag (cutoffs vary per course),
   - split of marks: internal (CIE) maximum, end-sem (SEE) maximum, and minimum SEE marks to pass,
   - pass rules (minimum internal to pass a 0-credit PP course, minimum total), arrear/repeat rule.
2. **Per-subject marks so far** (internal marks entered as they come: IA1, IA2, assignment, lab) in a new `marks` table.
3. **Solver** (`domain/GradePlanner`, integers/BigDecimal): given credits, current internal marks and a target SGPA,
   find the grade combination that reaches it with the least total effort (weights = credits; tie-break: spread the
   effort), then turn each target grade into "total marks needed" = cutoff, and "SEE marks needed" = cutoff - internal.
   Subjects that are impossible are flagged with the honest reason.
4. **Output** per subject: aim grade, total marks, SEE marks needed, margin, and "this is an estimate" when grading is relative.
5. **"Training on your data"** = calibrating the rules from the student's own past: from earlier semesters' (marks, grade)
   pairs the app can check its cutoff table (does 82 marks really give A?) and show mismatches. No model weights, so
   it stays explainable and testable.
- Mate tools: `required_marks(subjectCode?)`, `grade_plan(targetSgpa)`; the AI only words the result.
- Tests: every cutoff boundary, 0-credit courses ignored, impossible targets, rounding, brute-force cross-check against
  all grade combinations for small cases (like the planner's brute-force test).

## Ideas I think are worth adding (you pick; ranked by value for effort)
1. Internal-marks tracker per subject (IA1, IA2, lab, assignments) feeding Phase 4. Also a direct "SEE marks needed to pass" per subject.
2. Backlog/arrear tracker: F or "not passed" courses, re-exam attempts, how a cleared backlog changes CGPA (replace vs keep both: college rule).
3. Credits-to-graduate planner and a "semesters left" countdown.
4. CGPA to percentage conversion with the college's formula (setting; many use CGPA x 9.5 but confirm yours).
5. Milestone badges with honest copy (first class with distinction line, 9+ SGPA, improvement streak).
6. Export the progress page as a PDF for placement forms (needs the "estimate vs official" label).
7. Photo import for the grade card exists; add "photo of a marks sheet / IA result" reading into the marks table (same draft-and-confirm flow).
8. Grade card privacy: crop-your-name tip, and the photo is never stored (already true).
9. Attendance link: subjects where attendance is below the rule also risk detention, so show a warning next to a subject's target (reuse `AttendanceService`).

## Edge cases to cover ("fool-proof" list)
- 0-credit courses (PP/NP), half credits (1.5, 0.5), course repeated in a later semester, withdrawn (W), absent (AB), incomplete (I), S/U.
- Semester with partial data (some subjects missing): show "incomplete", never silently average.
- Credits typo (40+): validation; semester numbers 1..12; duplicate subject code in one semester (current UNIQUE constraint).
- Relative grading: always label as estimate, show a range.
- CGPA from raw points (already implemented, no rounding drift); display 2 decimals, HALF_UP; confirm the college does the same.
- Delete/replace a semester must never touch another user's data (cross-user test).
- Photo/AI misreads (we saw 25CS1ESIPP style codes): the edit table is the safety net; row-level warnings for odd codes.

## Questions for the student (answer these in review)
1. Is PP the only pass/fail mark, or also NP / NF / AU / S / U / AB / W?
2. Your college's marks-to-grade table (O, A+, ...) and whether grading is absolute or relative.
3. Marks split: internal (CIE) max, end-sem (SEE) max, minimum SEE marks to pass, minimum total to pass.
4. How is CGPA computed: credit-weighted over all subjects (our current rule) or average of SGPAs?
5. Do you have fractional credits? How many credits to graduate? How many semesters?
6. What happens to F grades / backlogs in CGPA after a re-exam (replace or average)?
7. Percentage formula, if your forms ask for it.
8. Can you share (privately) one semester's marks sheet + grade card so I can validate the cutoff table? Nothing real goes into the repo.

## Order, time, cut line (today)
Phase 0 (PP) -> Phase 1 (grade card edit) -> Phase 2 (overview) -> Phase 3 (targets) -> Phase 4 (marks needed).
Cut line if time is short: Phases 0, 1, 2 are the useful core; Phase 4 waits for the college rules (questions above).
Each phase: contract first, Java + tests, then UI; run `scripts/check.sh`; keep live numbers honest.

## Verification (every phase)
- `./mvnw test` with `JAVA_HOME=C:\Program Files\Java\latest\jdk-27` (update `secrets/.env` Neon password first so `ApiFlowIT` runs).
- New domain tests listed above must fail before the change and pass after.
- Headless mobile (390x844) + desktop screenshot of the GPA page; re-import the student's own grade card photo end to end.
- Compare SGPA/CGPA against the official grade card for every semester entered.
