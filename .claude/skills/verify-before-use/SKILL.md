---
name: verify-before-use
description: Check that a library API, config key or CLI flag exists in the installed version before using it. Use whenever unsure, and always for drei, R3F, GSAP, Lenis, Spring Boot properties, Render/Neon settings.
---
# Verify before use
1. Find the installed version: `frontend/package.json` / `npm ls <pkg>`, or `backend/pom.xml` / `./mvnw dependency:tree`.
2. Check the API in that version: the package's types (`node_modules/<pkg>/dist/*.d.ts`), its README/CHANGELOG in node_modules,
   the Maven sources jar, or the official docs page for that exact version (WebFetch).
3. If the check fails or is unclear, say so and pick an API you have verified; never guess a prop or property name.
4. Write the verified fact (package@version: what you confirmed) in `docs/API-NOTES.md` so it isn't re-checked.
