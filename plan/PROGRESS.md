# Progress
## Now (night of 2026-12-18 to 19)
- Look: chalkboard (docs/prototypes/chalkboard-homepage.html, docs/REFERENCES.md). No emojis, no blue/purple. Backend Java + Neon; Supabase not used. Hosting: Vercel (frontend) + Render (Docker backend) + Neon. Later ideas: docs/ROADMAP.md.
- **Verified against the real Neon database:** Flyway V1 migration, all 7 ApiFlowIT tests (user isolation, sample data numbers, drop-all-files import, bad rows saved nothing, check-in bunk + undo, Mate asks about unmarked classes first, one-click demo account), full `scripts/check.sh` passes (backend tests, frontend build, secret scan).
- **Seen running in a browser (headless Chrome):** homepage story (preloader, 80% board, classroom ending), Try with sample data, Today with check-in card, bunk updates numbers live (OS 27/40 -> 27/41), Attendance, Planner, Work, GPA, Chat load without console errors.
- Fixed tonight: RuleBasedChatEngine needed @Autowired on its public constructor; ChatPanel effect returned a value (React warning).
## Done 2026-12-19 (review + hardening, uncommitted)
- /review and security-reviewer run: no high findings. Fixed: per-IP rate limits on /auth/demo, /register, /login (new RATE_LIMITED 429 in contracts/API.md), guest accounts deleted after 24 h, whole-number chat number guard (evidence no longer includes the student's message), tool-argument clamps + per-tool error handling, xlsx zip-bomb limits / sheet and row caps / magic-byte checks / .txt removed, random guest password and no password login for guests, login timing equalised, 400/405 handlers, FRONTEND_ORIGIN validation, CSP headers in frontend/vercel.json, Locale.ROOT.
- Tests: all backend tests pass incl. 7 ApiFlowIT on Neon; frontend build ok. Not yet run for real: guest-cleanup delete query, rate limiter through HTTP.
## Next
1. Commit (leave out CLAUDE_5.md and the check.sh mode change).
2. Decide frontend host: Vercel (DEPLOY.md) or Render static (CLAUDE.md); then T6 deploy: Render Docker backend (Dockerfile untested, Docker not running), set FRONTEND_ORIGIN (https, no trailing slash), VITE_API_URL, tighten CSP connect-src.
3. 375 px mobile + reduced-motion click-through; Groq key test (T7b); docs/DEMO.md.
## Open problems
- Rotate the Neon password (it appeared once in a test log shown in the chat) and update secrets/.env.
- JAVA_HOME is `D:\` so javac rejects `--release 21`; use `C:\Program Files\Java\latest\jdk-27`.
- Stray file `D:\frontend_CLAUDE.md.bak` needs deleting by the student.
- College rules to confirm: 75% per subject? medical/duty leave counted as present? (defaults: 75%, per subject, leave = absent).
- Deferred on purpose: R3F 3D homepage, Excel workbook template, college data link, reminders (docs/ROADMAP.md).
