# Progress
## Now
- Look finalized: chalkboard (docs/prototypes/chalkboard-homepage.html, docs/REFERENCES.md). No emojis, no blue/purple.
- T0 in progress:
  - backend/: Spring Boot 3.5.16 (hand-written pom, Java 21 target), Maven wrapper, `/api/health`, ApiResponse envelope +
    ErrorCode + GlobalExceptionHandler, stateless SecurityConfig with CORS from FRONTEND_ORIGIN, Clock (Asia/Kolkata),
    Flyway `V1__init.sql` (all tables, user_id everywhere, check-in ledger columns), HealthControllerTest (3 tests pass).
  - frontend/: Vite 8 + React 19 + TS, Tailwind 4 with chalkboard tokens, R3F/drei/GSAP/Lenis/Router/Query/Recharts
    installed, `src/api/client.ts`, placeholder page that pings the backend. `npm run build` passes.
  - scripts/check.sh passes (with JAVA_HOME pointing at a real JDK, see problems).
## Next
- Student creates Neon project and fills secrets/.env → run `./mvnw spring-boot:run` → Flyway creates tables →
  `/api/health` UP → frontend shows "Backend: up and running" → tick T0 → /checkpoint → T1 domain maths.
## Open problems
- JAVA_HOME is `D:\` (a JDK unpacked at the drive root); javac there rejects `--release 21`. Set JAVA_HOME to
  `C:\Program Files\Java\latest\jdk-27` (or install Temurin 21).
- Stray file `D:\frontend_CLAUDE.md.bak` (an accidental copy of frontend/CLAUDE.md) needs deleting by hand.
- College rules to confirm: 75% per subject? Medical/duty leave counted as present? (defaults: 75%, per subject, L = absent)
- sample-data: MA301 is in timetable/attendance but missing from subjects.csv.
