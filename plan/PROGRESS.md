# Progress
## Now (night of 2026-12-18 to 19)
- Look: chalkboard (docs/prototypes/chalkboard-homepage.html, docs/REFERENCES.md). No emojis, no blue/purple. Backend Java + Neon; Supabase not used. Hosting: Vercel (frontend) + Render (Docker backend) + Neon. Later ideas: docs/ROADMAP.md.
- **Verified against the real Neon database:** Flyway V1 migration, all 7 ApiFlowIT tests (user isolation, sample data numbers, drop-all-files import, bad rows saved nothing, check-in bunk + undo, Mate asks about unmarked classes first, one-click demo account), full `scripts/check.sh` passes (backend tests, frontend build, secret scan).
- **Seen running in a browser (headless Chrome):** homepage story (preloader, 80% board, classroom ending), Try with sample data, Today with check-in card, bunk updates numbers live (OS 27/40 -> 27/41), Attendance, Planner, Work, GPA, Chat load without console errors.
- Fixed tonight: RuleBasedChatEngine needed @Autowired on its public constructor; ChatPanel effect returned a value (React warning).
## Next
1. Commit; /review + security-reviewer pass (auth, import, chat, CORS).
2. T6 deploy: Render (Docker, backend/Dockerfile) + Vercel (root frontend) + CORS; Dockerfile still untested (Docker not running here).
3. Click through 375 px mobile + reduced motion; Groq key test (T7b) if a key is provided; docs/DEMO.md script.
## Open problems
- Rotate the Neon password (it appeared once in a test log shown in the chat) and update secrets/.env.
- JAVA_HOME is `D:\` so javac rejects `--release 21`; use `C:\Program Files\Java\latest\jdk-27`.
- Stray file `D:\frontend_CLAUDE.md.bak` needs deleting by the student.
- College rules to confirm: 75% per subject? medical/duty leave counted as present? (defaults: 75%, per subject, leave = absent).
- Deferred on purpose: R3F 3D homepage, Excel workbook template, college data link, reminders (docs/ROADMAP.md).
