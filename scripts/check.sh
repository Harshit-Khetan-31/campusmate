#!/usr/bin/env bash
# One-command check. Skips parts that don't exist yet.
set -e
cd "$(dirname "$0")/.."
ok=1
if [ -f backend/pom.xml ]; then
  echo "== backend tests"; (cd backend && ./mvnw -q test) || ok=0
  echo "   note: ApiFlowIT (user isolation etc.) only runs when the Neon database is reachable; check the test report shows it ran."
else echo "== backend: not created yet (skipped)"; fi
if [ -f frontend/package.json ]; then
  echo "== frontend build"; (cd frontend && npm run -s build) || ok=0
else echo "== frontend: not created yet (skipped)"; fi
echo "== secret scan"
if git ls-files | grep -E '(^|/)\.env$|^secrets/\.env$' >/dev/null 2>&1; then echo "secrets file is tracked!"; ok=0; fi
[ $ok -eq 1 ] && echo "CHECK PASSED" || { echo "CHECK FAILED"; exit 1; }
