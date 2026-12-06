# SetWise README image prompts

These prompts were prepared for external image generation. The project author
has now supplied the three illustrations; the actual files are documented in the
[artwork notes](README.md) and stored under `readme/`. The delivered files are
JPEGs, despite the PNG filenames suggested in the original prompts below.
Retain these prompts as reference, not as an instruction to generate replacements.

Attach the original SetWise PNG logo to each request. Preserve its geometry,
proportions and supplied colors. The logo must not be redesigned, recolored or
replaced with an approximate AI-drawn mark. If exact compositing is unavailable,
leave a clean square space for the original PNG to be composited afterward.

For future artwork requests, prefer full-resolution exports over screenshots.
PNG is preferred when transparency is required. All visible copy is English.
The project is developed by one person: no team language or fictional completion
claims. The supplied header, architecture and sticker strip are now displayed
in the root README.

## 1. Header illustration — setwise-hero.png

```text
Create a 2400 x 800 landscape GitHub README banner for SetWise, a personal
software-engineering project about connected workout planning. Make it feel like
one developer's beautifully arranged notebook, not a startup advertisement.

Use a deep charcoal #202A35 background, emerald #00C887, deep teal #0B5E52 and warm
cream paper accents. Mix clean editorial typography with a few genuinely
handwritten annotations, cut-paper stickers, a tiny piece of translucent tape and
fine pencil doodles. Keep generous whitespace and readable contrast.

Place the supplied SetWise logo in a small premium sticker near the upper-left,
preserving its exact artwork and lime accent. Do not redraw or recolor the logo;
leave a clean square placeholder if exact compositing is unavailable.

Main title: "SetWise"
Subtitle: "Training, one feature at a time."
Small handwritten note: "A personal engineering project"

On the right, arrange simple line-art devices and a workout-notebook doodle.
Include four small, clear labels: "Android", "iOS", "Desktop", "Web". These are
platform illustrations, not screenshots of implemented features. Keep the design
calm, warm, precise and slightly handmade, with room to breathe.

No people, stock photos, fake app dashboards, fabricated statistics, technology
logo collages, team language, glowing sci-fi effects or claims of a finished app.
Everything must remain readable when the banner is displayed at 900 pixels wide.
```

## 2. Architecture illustration — setwise-architecture.png

```text
Create a 2400 x 1600 architecture illustration for the README of SetWise, a
solo-developed Kotlin training-app project. Use a premium engineering-notebook
style: charcoal #202A35, emerald #00C887, deep teal #0B5E52, cream paper cards,
rounded corners, thin hand-drawn arrows and a very subtle dotted background.
Technical labels must be large, crisp and correctly spelled; only marginal
annotations should use handwriting. Keep it simple, not a dense infrastructure map.

Place the attached original SetWise logo as a small unchanged corner sticker.
Preserve its geometry and colors; leave a square placeholder if it cannot be
composited exactly. Title: "SetWise — Planned architecture".

Draw exactly this structure with unambiguous, non-crossing connections:
1. Four equally important top cards: "Android", "iOS*", "Desktop", "Web".
   Add simple device icons. Web runs in the browser, not on the backend.
2. A shared strip below: "Compose Multiplatform + Ktor Client".
3. A downward arrow labeled "HTTPS" leads to "Caddy", subtitle
   "HTTPS + Web files".
4. Caddy connects to "Ktor / JVM", subtitle "One modular backend".
5. The backend connects separately to "PostgreSQL" / "Private app data" and
   "S3-compatible storage" / "Private videos + images".
6. A subtle dashed boundary labeled "Proposed VPS · Docker Compose" encloses
   Caddy, the backend and PostgreSQL only. S3 is separate, outside that boundary.

No direct client-to-database connection. No public database or public media bucket.
Do not draw media delivery details or extra services. Use a small handwritten note
near the backend: "keep it simple". Add a readable footnote:
"* Apple-specific validation is pending."

At the bottom, separate from application arrows, place one modest workflow strip:
"Test → Build → Check staging → Release" with the label "Planned workflow".
Do not use the phrase "Human review". Add a small note: "A plan, not a live deployment."

No Kubernetes, microservices, Redis, payment vendors, invented metrics, team
language or extra technology logos. Prioritize correctness, whitespace and labels
that stay readable at 1000-pixel README width.
```

## 3. Handwritten sticker strip — readme-stickers.png

```text
Create a 2400 x 400 horizontal PNG sticker strip on a truly transparent background
for the SetWise GitHub README. Arrange four separate cut-paper stickers in one
balanced row, with generous margins, subtle natural rotations, clean cut edges
and very soft shadows. All stickers must be fully inside the canvas.

Sticker 1: the attached original SetWise logo as an unchanged brand sticker.
Preserve its exact geometry, colors and proportions; do not approximate it.
Leave a clean square placeholder if exact compositing is unavailable.
Sticker 2: mint paper, the handwritten words "real training."
Sticker 3: warm cream paper with a small teal tape strip, the handwritten words
"one feature at a time", with an imperfect emerald underline.
Sticker 4: deep teal paper, cream handwritten words "build. test. repeat."

Use believable human pen lettering: expressive and slightly imperfect, but very
legible. Keep charcoal #202A35, emerald #00C887, deep teal #0B5E52 and cream as the
palette; the supplied logo keeps its original lime accent. A tiny dumbbell doodle
or pen flourish is welcome, but avoid clutter.

No extra words, team language, metrics, achievement badges, watermark, background
scene, white rectangle behind the whole strip or cropped sticker edges. The result
must work on both light and dark README backgrounds at 860 pixels wide.
```

## Checklist for future replacements

- Use the provided files rather than generating new versions without being asked.
- Verify readable English, the exact original logo and the correct architecture.
- Retain Android, iOS, Desktop and Web; do not claim iOS validation is complete.
- Keep planned services distinct from current implementation.
- Add the header only if supplied; do not introduce a broken image reference.
- Update the root README's alt text and these artwork notes to match the actual
  replacements. A generated raster illustration is not editable SVG source.
- Keep the page brief, first-person singular and open to contributions.
