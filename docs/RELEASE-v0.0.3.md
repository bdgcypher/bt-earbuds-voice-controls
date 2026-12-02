# ebc v0.0.3 — dot-matrix interface

Same engine as v0.0.2, new face.

## What changed

- **Dot-matrix wordmark.** `EBC` drawn as a 5x7 bitmap of circles on a faint dot grid, so the
  unlit cells read as texture.
- **Mono palette.** Pure black ground, white ink, grey supporting text. Red is reserved for things
  that actually want attention: the degraded `CLASSIC_SCO` route, missing notification access,
  errors, and the `$` marker on executed commands.
- **Small-caps labels** with wide tracking, hairline rules between sections.
- **Capsule controls.** Outline pills that invert to solid white while pressed; `WAKE` and `MIC` are
  now two-way segmented capsules (on/off, earbud/device) instead of tap-to-toggle buttons.
- **Status table** replaces the old header line: listening · route · mic · notification · last.
- **Log** keeps the terminal feel: dimmed timestamps, monospace body, red for failures.

Nothing about recognition or media control moved in this build, so the v0.0.2 fixes still apply.

Not verified visually: the layout has not been rendered on a device — screenshots or a
screenshot-only report on spacing would help before it is considered final.
