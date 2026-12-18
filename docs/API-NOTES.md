# Verified API notes
(package@version: fact confirmed — written by the verify-before-use skill.)

- spring-boot@3.5.16: latest 3.5.x on Maven Central (2026-12-18). start.spring.io now only offers 4.x, so `backend/pom.xml`
  is hand-written with `spring-boot-starter-parent:3.5.16`; flyway-core / flyway-database-postgresql / postgresql versions
  are managed by the Boot parent.
- jjwt@0.12.7 (api/impl/jackson), commons-csv@1.14.1, poi-ooxml@5.5.1 (stayed on 5.x; 6.0 is a new major).
- Spring Boot `spring.config.import: optional:file:../secrets/.env[.properties]` loads KEY=value lines as properties;
  values must not be quoted (quotes become part of the value).
- PostgreSQL 15+: `UNIQUE NULLS NOT DISTINCT` used on attendance_records (Neon runs PG 16/17).
- JDK: compiling with `<java.version>21</java.version>` (`--release 21`) works with JDK 27 at
  `C:\Program Files\Java\latest\jdk-27`, but fails when JAVA_HOME is the drive root `D:\` ("release version 21 not supported").
- create-vite (react-ts) 2026-12: React 19.3, Vite 8.4, TypeScript 7.0, oxlint. Non-interactive flags:
  `--template react-ts --no-interactive --no-immediate --no-devtools`.
- @react-three/fiber@9.8.2 peer: react >=19 <19.4, three >=0.156 → OK with react@19.3.1, three@0.187.0, drei@10.7.9.
- tailwindcss@4.3.5 + @tailwindcss/vite@4.3.5: `import tailwindcss from '@tailwindcss/vite'`, `plugins: [react(), tailwindcss()]`,
  CSS `@import "tailwindcss";` and design tokens via `@theme { --color-*, --font-* }` (see frontend/src/styles/tokens.css).
- gsap@3.15.1, lenis@1.3.31, react-router-dom@7.18.8, @tanstack/react-query@5.108.8, recharts@3.11.3 installed (APIs to verify when used).
