# Scoring axes for the first design pass

Chosen 2026-12-01 from a harvest of 460 screen-scoring axes in the owner's other projects and the design skills; the catalogue itself stays outside this public repository.

The owner ruled on 2026-12-01 that every decision in this layout pass is a quick fix to reach a working app, refined afterwards. So the pass scores each mockup on a short set of axes, one candidate per screen, and leaves the rest of the catalogue to the refinement pass.

Gates, checked on every mockup, in light and dark, before anything is scored:

| Gate | Owner rule or pick | Axis in `tools/borrowed_axes.py` |
|---|---|---|
| Text contrast 7:1, 4.5:1 for large text (WCAG AAA; owner, 2026-12-01) | readability | `text_contrast_fails(floor=TEXT_FLOOR)` |
| No positive or warning colour pair; one bar colour over and under plan | R10 | checked by hand on the theme tokens |
| No score, badge, streak or pass/fail word | R11 | checked by hand on the strings |
| Tap target floor 40 dp on phone and PC (owner, 2026-12-01; Chatelaine's floor) | consistency with Chatelaine | `target_size_tiered`, `FLOOR_DP = 40` |

Axes, one per owner pick:

| Owner pick | Axis | Source |
|---|---|---|
| Frequent jobs, few taps | taps from opening to the end of each R01 job, weighted by how often it is done; counted on the screen map | app-register-layout `route_cost_per_task` (counted by hand for now) |
| Consistency | `size_consistency` and `size_outliers` (same purpose, same size within 1 px), `look_alikes` (different purposes look different) | Chatelaine |
| Low distraction | `edge_density` (clutter), `decorations`, `crowding` | Factotum and PaperKnife+ PC, through Chatelaine |
| Phone reach and PC density | share of the frequent actions in the lower part of the phone screen; on the PC, no stretched phone column | Sci-Fin thumb reach, PaperKnife+ PC wasted side (by hand for now) |
| Sibling rhythm with Chatelaine | `gap_rhythm` (4 dp grid, at most 5 gaps), `radius_language` (at most 4 radii), `type_size_sprawl` (at most 7 sizes) | Chatelaine |
| Boldness (R14) | `not_stock` (share of drawn elements whose corners are not framework tokens), plus the owner's own look at each mockup | SisyphusFit |

Left for the refinement pass: the task-time model, prominence follows importance, the blind judged panels, the wording scorers, the copied-whole ranking method (a deliberately bad control layout must come last), and the values the sources disagree on (dark ground floor, colour-blind simulation, text floor 4.5 or 7).
