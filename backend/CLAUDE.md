# Backend (Java 21, Spring Boot 3.5)
Read `../CLAUDE.md` and `.claude/skills/backend-conventions/SKILL.md` first. Maths rules: `attendance-domain` skill.

Create with Spring Initializr: Maven, Java 21, Boot 3.5.x, group `com.campusmate`, artifact `campusmate`, deps: Web, Security,
Data JPA, Validation, Flyway, PostgreSQL Driver, Actuator. Add: jjwt (0.12.x), commons-csv, poi-ooxml, flyway-database-postgresql.
Verify versions (verify-before-use skill) before writing code against them.

Layout: `src/main/java/com/campusmate/{auth,user,importer,attendance,planner,timetable,deadline,exam,gpa,chat,common,config}`,
`src/main/resources/db/migration/V1__init.sql`, tests mirror packages; `domain` tests need no Spring.
Tables: users, subjects, timetable_slots, attendance_records (daily), attendance_summary (optional snapshot), holidays,
deadlines, exams, grades — every table has `user_id` + index.
Chat: `ChatEngine` interface → `RuleBasedChatEngine` (keyword/regex intent → tool) and `LlmChatEngine` (Groq via HttpClient,
OpenAI-compatible tools, max 3 tool rounds, 20 s timeout) chosen at runtime; LLM failure → rule-based.
Run: `./mvnw spring-boot:run` · Test: `./mvnw test` · Docker: `Dockerfile` (multi-stage, eclipse-temurin:21).
