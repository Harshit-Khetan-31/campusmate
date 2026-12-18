---
name: backend-conventions
description: Java/Spring Boot rules for CampusMate's backend. Use for any change under backend/.
---
# Backend conventions
- Package by feature under `com.campusmate`: `auth`, `user`, `importer`, `attendance`, `planner`, `timetable`, `deadline`,
  `exam`, `gpa`, `chat`, `common`, `config`.
- Pure maths in `*.domain` classes with no Spring annotations (records + static/instance methods) so they are unit-testable.
- Layers: Controller (thin: validate, call service, wrap) → Service (rules, @Transactional) → Repository (JPA).
- Every response: `ApiResponse<T>` `{success, data, error:{code,message,fields}}`. Errors: `CampusMateException` + `ErrorCode`
  enum with HTTP status, mapped in one `@RestControllerAdvice`. Never return stack traces.
- Current user: `CurrentUser.id()` from the JWT. Every repository query takes `userId`. No endpoint accepts a user id.
- Time: inject `Clock` (Asia/Kolkata). Never `LocalDate.now()` without the clock.
- Import: Commons CSV / Apache POI; max 2 MB; validate every row; return per-row errors; never partially commit a file
  (one transaction per import).
- Config from env vars (`DATABASE_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `GROQ_API_KEY`, `FRONTEND_ORIGIN`).
  Local dev loads `../secrets/.env` (spring.config.import=optional:file:../secrets/.env[.properties]).
- Schema changes only via new Flyway files `V<n>__desc.sql`. `ddl-auto: validate`.
- Java concepts to keep visible (for the viva): interfaces + polymorphism (`DataImporter` per file type, `ChatEngine` AI vs
  rules), records, enums with fields, generics (`ApiResponse<T>`), streams/collectors, exceptions, `java.time`,
  `HttpClient`, `@Async`/`@Scheduled` where useful.
