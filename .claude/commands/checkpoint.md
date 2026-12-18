Checkpoint the current work:
1. Run the check script (scripts/check.sh, or scripts\check.ps1 on Windows). If it fails, STOP and show the failure.
2. Tick finished items in plan/TASKS.md.
3. Update plan/PROGRESS.md: done, next step, open problems, time now.
4. Append to plan/AI-LOG.md: what Claude generated in this step and what the student reviewed.
5. If a bug was fixed, add one line to plan/LESSONS.md ("Symptom → cause → rule").
6. git add -A and commit on the current branch with a clear message (feat/fix/test/docs/chore). Do not push.
