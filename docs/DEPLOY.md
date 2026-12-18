# Deploy (free tiers)
1. **Neon:** create project `campusmate` → copy host, database, user, password. Run the app once locally against it (Flyway creates tables).
2. **GitHub:** push the repo (secrets/.env is git-ignored; check `git status` first).
3. **Render backend:** New → Web Service → repo → Root `backend` → Runtime Docker → Instance type Free.
   Env vars: DATABASE_URL, DB_USER, DB_PASSWORD, JWT_SECRET, GROQ_API_KEY (optional), GROQ_MODEL, GROQ_BASE_URL,
   FRONTEND_ORIGIN (= static site URL). Health check path `/api/health`.
4. **Render frontend:** New → Static Site → Root `frontend` → Build `npm ci && npm run build` → Publish `dist` →
   env `VITE_API_URL=https://<backend>.onrender.com/api` → Redirect/Rewrite `/*` → `/index.html` (Rewrite).
5. **Smoke test:** open `/api/health` (wait ~1 min if asleep) → register → import sample-data → dashboard numbers match
   `contracts/examples` style → planner → chat "can I skip DBMS?".
6. **Before the demo:** open both URLs 2–3 minutes early (free backend sleeps after 15 min idle and takes about a minute to wake).
Free-tier facts were checked in Dec 2026; recheck the Render/Neon pages if something differs.
