# 3D homepage references
(Student: paste reference site URLs here, one per line, with what you like about each: camera move, colours, text reveal…)
site1: https://www.igloo.inc/ this site has some fgreat animation 
site 2:https://messenger.abeto.co/ Analyze this site it feels very good we can use some of the elements from this site and integrate in our porject like the loading pannel and the opening of the homepage 

## Chosen direction (2026-12-18): Chalkboard
Prototype: `docs/prototypes/chalkboard-homepage.html` (open in a browser and scroll). The final build in
`frontend/src/landing/` recreates this story with React Three Fiber + GSAP ScrollTrigger + Lenis.

Story, by scroll: preloader writes "CampusMate" in chalk → hero "Your attendance, finally clear." with loose chalk
letters drifting toward the viewer (visitors can draw on the board) → letters lock into **80%**, "attendance" is written
with a moving chalk stick, a yellow ring is drawn → a duster wipes it (and any doodles) → working is written:
`32 / 40 = 80%`, `rule 75% → can bunk 2` → five feature doodles → camera pulls back into a sunlit classroom and the
chat ("Ask Mate.") appears on the board with Try with sample data / Sign up / Log in.

What we borrowed (techniques only, our own art):
- igloo.inc: section transitions with a particle burst (chalk dust instead of frost), slight chromatic split on fast scroll,
  real-time intro flowing into the page.
- messenger.abeto.co: a cosy, hand-made small world you can touch (draw on the board), a preloader that opens into the scene.

Look: board `#1F3A2E`, chalk `#EDE6D3`, chalk yellow `#F1C84B`, chalk red `#E8877A`, chalk green `#A8D08D`, wood `#7A5233`,
classroom wall `#E6DAC1`. Fonts: Cabin Sketch (chalk headings), Kalam (handwriting), Inter Tight (UI). No emojis, no blue/purple.
