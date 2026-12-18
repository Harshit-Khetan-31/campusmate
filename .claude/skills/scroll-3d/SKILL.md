---
name: scroll-3d
description: How to build CampusMate's 3D scroll-animated homepage with React Three Fiber, drei, GSAP ScrollTrigger and Lenis. Use for anything in frontend/src/landing/.
---
# 3D scroll homepage

## Story (one section per scroll stop)
1. **Hero**: "Ask your college anything." A floating 3D campus scene (stylised blocks/books/clock built from primitives) that
   slowly rotates; a glowing attendance ring fills to 77.5%. CTA: "Try the demo".
2. **The problem**: four scattered sources (PDF, portal, WhatsApp, notice board) as 3D cards that fly apart.
3. **One question**: the cards merge into a single chat bubble; text types "Can I skip DBMS tomorrow?".
4. **Java decides**: camera dives into a "server" core; four steps light up (ask → AI picks tool → Java computes → reply).
5. **Features**: attendance, safe-to-skip, days-off planner, deadlines, GPA as orbiting tiles; scroll rotates the orbit.
6. **CTA / footer**: "Import your data and see your numbers in 30 seconds."

## Rules
- One `<Canvas>` fixed behind HTML sections. HTML text is real DOM (readable, accessible); 3D is decoration + storytelling.
- Lenis for smooth scroll → feeds GSAP ScrollTrigger (`lenis.on('scroll', ScrollTrigger.update)`); a single timeline maps
  scroll progress (0..1) to camera position, object transforms and material opacity. Read it in `useFrame` via a ref.
- Procedural geometry first (boxes, torus, spheres, instanced meshes). Optional GLTF only if < 2 MB and free-licensed.
- Performance: `dpr={[1, 1.5]}`, instancing for repeats, no shadows except one soft contact shadow, suspend when tab hidden,
  `frameloop="demand"` when nothing animates.
- Accessibility: `prefers-reduced-motion` → static hero image/scene, no scroll-jacking. Mobile (< 768 px): lighter scene.
- Lazy-load the landing 3D bundle (`React.lazy`) so the app pages load fast.
- Fonts: one display face + one text face (from Google Fonts), dark background, one accent colour. Check reference sites in
  `docs/REFERENCES.md` for mood; never copy their assets.
