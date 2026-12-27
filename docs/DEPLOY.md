# Deploy (free tiers): Vercel (frontend) + Render (Java backend) + Neon (database)

Order: database → backend → frontend → connect the two → smoke test. About 30-45 minutes the first time.

## 1. Neon (database)
1. neon.com → sign up → **Create project** `campusmate`, region **AWS Asia Pacific (Singapore)**.
2. **Connect** → branch `main`, database `neondb`, role `neondb_owner` → **turn off "Connection pooling"** → copy the string
   `postgresql://neondb_owner:PASSWORD@HOST/neondb?sslmode=require&channel_binding=require`.
3. Split it for the backend (no quotes anywhere):
   - `DATABASE_URL=jdbc:postgresql://HOST/neondb?sslmode=require`
   - `DB_USER=neondb_owner`
   - `DB_PASSWORD=PASSWORD`
4. Local dev: put those three lines plus `JWT_SECRET=` (run `openssl rand -base64 48` in Git Bash) and
   `FRONTEND_ORIGIN=http://localhost:5173` in `secrets/.env`. Run the backend once: Flyway creates all tables.

## 2. Push to GitHub
`git status` first: `secrets/.env` must NOT be listed (it is git-ignored). Push the branch you deploy (e.g. `feature/demo-build`).

## 3. Render (backend, Docker)
1. render.com → **New → Web Service** → connect the GitHub repo and pick the branch.
2. Settings: Language **Docker** · Region **Singapore** · Instance **Free** · Root Directory **(blank)** ·
   Dockerfile Path **`backend/Dockerfile`** · Docker Build Context Directory **`.`** · Health Check Path **`/api/health`**.
3. Environment variables:
   `DATABASE_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET` (same as local is fine), `FRONTEND_ORIGIN` (fill after step 4),
   optional `GROQ_API_KEY` (and `GROQ_CHAT_MODEL` if you want a different model than `openai/gpt-oss-120b`; `GROQ_MODEL` is no longer read). `CHAT_DAILY_PER_STUDENT` (default 20) limits AI messages per student, because the free Groq quota is shared by everyone.
   The same key reads timetable/attendance photos with `GROQ_VISION_MODEL` (default `qwen/qwen3.8-27b`, a Groq preview
   model in Dec 2026; if Groq retires it, set this to the current vision model from console.groq.com/docs/vision).
4. Deploy. The first build takes ~5-8 minutes. Open `https://<service>.onrender.com/api/health` → `{"success":true,"data":{"status":"UP"}...}`.

## 4. Vercel (frontend)
1. vercel.com → **Add New → Project** → import the repo → **Root Directory `frontend`** (framework preset: Vite).
2. Environment variable: `VITE_API_URL=https://<service>.onrender.com/api` (public, no secrets).
3. Deploy. `frontend/vercel.json` rewrites every path to `index.html` so `/app/...` links work on refresh.
4. Copy the production URL (e.g. `https://campusmate.vercel.app`) into Render's `FRONTEND_ORIGIN`
   (exact, no trailing slash) and let Render redeploy. Preview URLs are not allowed by CORS (only production).

## 5. Smoke test
Open the Vercel URL → scroll to the end → **Try with sample data** → Today shows a check-in card → tap Bunked →
Attendance shows DBMS 31/41 → Ask Mate "can I bunk dbms?" → Planner "Next 2 weeks" → GPA target.

## 6. Later, for real users
- Render **Starter** plan (paid) for the backend: no sleeping, faster start. Same Dockerfile, no code change.
- Own domain: add it in Vercel (frontend, e.g. `campusmate.in`) and optionally `api.` on Render; then update
  `FRONTEND_ORIGIN` on Render and `VITE_API_URL` on Vercel, and the CSP `connect-src` in `frontend/vercel.json`.

## 7. Keep the free backend awake (optional)
Render free sleeps after 15 idle minutes; the app retries and shows "Waking up the server" meanwhile. To avoid the wait,
create a free monitor at uptimerobot.com (HTTP(s), every 5 minutes) on `https://<service>.onrender.com/api/health`.
One service running all month fits in Render's 750 free hours. Do not run a second free service on that account.
Pings only keep Render awake; the database still sleeps (see the pool settings in `application.yml`), which keeps it inside Neon's 100 free
compute hours. Check Neon's usage page after the first week. Render Starter (paid) removes sleeping altogether.

## 8. Before the demo
- Render free sleeps after 15 minutes idle and takes one to three minutes to wake: open `/api/health` 5 minutes before.
- Backup: run locally (`cd backend && ./mvnw spring-boot:run`, `cd frontend && npm run dev`) against the same Neon DB.

Free-tier facts checked Dec 2026; recheck the Render/Neon/Vercel pages if something differs.
- One official address only: `FRONTEND_ORIGIN` on Render and `MAIN_SITE` in `frontend/src/api/client.ts` must match. Change both when a domain is bought. Any other address of the site shows "This is not CampusMate's main address" at login.
- Changing `JWT_SECRET` on Render signs every student out. "Sign out on all devices" in the app does it for one student.
