# Design and localization reference index

## Current authority

- SW-005A defines the [visual specification](visual-spec.md) and identifies the
  [Web and mobile reference boards](references/index.json).
- SW-005B covers the [localization contract](localization.md) and [glossary](glossary.json).
- SW-005C approves [mobile-number sign-in/sign-up](../authentication.md) and
  supersedes the earlier email/password restriction. Provider and cost approval
  are separate.
- [Project brief](../project-brief.md): mandatory product-wide requirements.
- [Core wireflows](wireflows.md): SW-005 screen inputs, exits and interaction states;
  a review contract, not implemented UI or accepted screenshot baselines.

The reference index records the original filenames, dimensions and checksums.
The local paths identify the source files on the review machine. Redistribution
rights remain unconfirmed, so the repository contains no copies of those boards.

## Approved direction, not implemented capability

Keep charcoal/graphite foundations, emerald actions, deep teal illumination,
rounded layered cards and restrained translucency. Dark is the reference-led
appearance; light retains the same identity. Preserve the supplied PNG logo and
its accent. Improve typography, readability, layout and accessibility without
replacing the palette or using flattened boards as the interface.

The boards cover landing/auth, coach/athlete dashboards, exercise library/details,
program builder/execution, a prominent rest timer and progress charts. Compact
bottom navigation and wide-screen side navigation are structural guidance.

Exactly English/en/LTR and Persian/fa/RTL are required, with Light/Dark/System
appearance and independently persisted preferences. Use real shaping, logical
start/end, safe numeric formatting and mixed-direction isolation. Do not blindly
mirror logos, media, IDs or time values, or translate user-authored content.

Reference people, online indicators, ratings, percentages and chart values are
illustrative, not seed truth. Messaging and interactive 3D anatomy are not
automatically approved features. Phone/SMS authentication is now explicitly selected
by SW-005C, not inferred from the images. Preserve licensed reference
assets during the designated task; do not commit unlicensed imagery or large media.

## Required review matrix

Review fa/en x light/dark on Android, Desktop and Web; additionally test System
resolution/persistence, narrow/wide layouts, larger text, keyboard/screen readers,
Persian shaping, contrast, reduced motion and no-blur fallbacks. Reviewed screenshots
supplement, never replace, behavioral tests and coverage of handwritten rendering,
controller and adapter logic.
