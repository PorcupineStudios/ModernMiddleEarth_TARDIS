# Why the console panels don't feel right (measured, 2026-12-09)

Asked: "research control panels and figure out why yours doesnt feel right. quantify it". This compares the Create
console (PR #242, after the low-profile rework) with the 1.7.10 TARDIS Mod console it replaces, using
`tardis/tools/console_feel.py` plus the measurements below. The 1.7.10 numbers come from its control hit boxes
(`ConsoleTileEntity.getControlFromHit`, four sides); ours from the station files and the kind models. Web search was
blocked in this sandbox, so the design rules quoted are from known standards and practice, not fetched pages.

## The numbers

| Measure | Ours | 1.7.10 | What it means |
|---|---|---|---|
| Controls per panel | 7.5 (45 on 6) | 15.3 (61 on 4) | Ours is half as busy |
| Panel area covered by moving parts | 10% | ~29% (hit boxes) | Mostly empty grey |
| Mounting plate area / moving-part area | 4.1x | no plates | You see frames, not controls |
| Brass share of all visible control area | 51% | | Trim outshouts handles |
| Height of moving parts above panel | median 0.6 px, max 1.8 px | levers stood up | No silhouette, no shadow |
| Contrast of handles against the panel | brass 1.5:1, copper 1.1:1 | | Under the 3:1 minimum for UI parts |
| Control kinds whose outlines overlap >60% | 38 of 66 pairs | | Wheel, dial, button, gauge are the same square |
| Spacing irregularity (gap CV) | 0.30 | 1.04 | Ours is an even grid; 1.7.10 has clumps and gaps |
| Distinct row lines per panel | 2-3 | 5-8 | Ours reads as a few rigid bands |
| Mirrored controls | 45% | 30% | Ours is too symmetric |
| Model scale across stations | 0.375 to 0.625 | | Same fader is 1.7x bigger on one panel than another |
| Texels per block on controls | 26 to 43 | | The world is 16: controls look like a different game |

## Diagnosis, worst first
1. **The controls are stickers.** Every control sits on its own framed plate, and the plates are four times the
   area of the parts that move. Half of what the eye sees is brass trim. The handle you grab is the smallest, lowest
   (0.6 px), lowest-contrast thing on the panel. Lying down was right; going paper-thin was an over-correction.
2. **No shape coding.** With plates, most kinds share a square outline, so a glance can't tell a dial from a button.
   The research rule (shape tells you what a control does) is lost.
3. **Even spacing makes it look generated.** Real panels and the 1.7.10 console cluster controls into tight groups
   with clear space between them (proximity grouping: the gap between groups at least 2-3x the gap inside a group).
   Ours spaces everything evenly (gap CV 0.30 vs 1.04), in 2-3 mirrored rows. That regularity is the "AI made it" feel.
4. **Too sparse.** Half the controls per panel and no dressing (pipes, rivets, labels, wiring, inlays), so each
   panel is a big grey slab with a few tiles.
5. **Inconsistent scale.** Each station shrinks its models until they fit, so pixel size changes from panel to panel
   and never matches the 16-per-block world.

## Targets for the next pass
- One plate per group (2-4 bezels per panel), never one per control; plates under 1x the moving-part area.
- One fixed model scale everywhere (0.5, 32 texels per block); fit by choosing controls, not shrinking them.
- Moving parts 2-3 px proud and chunky, still lying along the slope; nothing taller than 3 px except the hero.
- Handles at least 3:1 against the panel: a dark inlay under brass handles, or dark handles on brass.
- Every pair of kinds under 50% outline overlap.
- Grouped spacing: gap CV near 1, groups 1 px apart inside, 3x that between.
- 12-16 things per panel counting non-clickable dressing; 25-35% of the panel covered.
- At most one mirrored pair per panel; the hero control off centre.
`console_feel.py` should report these so the generator can fail a layout that misses them, like the sight check.
