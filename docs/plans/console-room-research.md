# Console rooms: what to learn from TARDIS interiors and Minecraft recreations (measured, 2026-12-09)

Asked (Kayla): "research Tardis interiors and minecraft recreations to learn from their designs, quantify". Web
search and fetching were blocked in this sandbox, so the MEASURED references are the Minecraft rooms we have the
blocks of: the 1.7.10 TARDIS Mod's own console rooms (`tardisConsoleMain`, `tardisConsoleTenthish`, from its jar's
`assets/tardismod/schema/`) and the Capaldi room (Aaron's block recreation of the show set, `tools/capaldi/`). The
show and Minecraft-builder lessons are from general knowledge, not fetched sources. Script: `tardis/tools/room_feel.py`.

## The numbers
| Measure | 1.7.10 Main | 1.7.10 Tenthish | Capaldi room | Create room (now) |
|---|---|---|---|---|
| Hall diameter at eye height (blocks) | 26.7 | 26.7 | 12.7 | 15.1 |
| Console width / hall diameter | 0.11 | 0.11 | 0.21 | 0.24 |
| Walkable levels (5%+ of the floor) | 6 | 6 | 5 | 2 |
| Height span of those levels | 14 | 14 | 6 | 3 |
| Clear height over the console floor / diameter | 0.22 | 0.22 | 0.55 | 0.46 |
| Distinct visible block types | 10 | 18 | 8 | 19 |
| Share of the top 3 materials | 94% | 81% | 67% | 47% |
| Wall faces that are a feature (roundel, window, light, glass...) | 5% | 5% | 47% | 37% |
| Light sources per 100 floor cells | 7.3 | 7.7 | 97.5 | 3.4 |
| Wall distance variation at eye height (CV) | 0.35 | 0.35 | 0.14 | 0.06 |
| Mirror symmetry | 0.97 | 0.96 | 0.85 | 0.96 |

## What they teach
1. **A signature motif, everywhere, and lit.** The show's rooms are recognisable from one repeated motif: the
   roundel. The Capaldi room makes 47% of its wall a feature and lights almost all of it (97 lights per 100 floor
   cells: the walls glow). The 1.7.10 rooms also lean on roundels as their light. The Create room has no motif of
   its own and 3.4 lights per 100 cells: it will read dark and plain in game.
2. **Levels make it a place.** Every reference has 5-6 walkable levels (galleries, a lower ring, stairs, a raised
   console), spanning 6 to 14 blocks. Ours has 2 (platform, lower deck) over 3 blocks.
3. **A disciplined palette.** Builders' rule of thumb is 60-30-10: one main material, one second, one accent. The
   Capaldi room's top 3 materials make 67% of what you see out of 8 types; the 1.7.10 rooms 81-94%. Ours uses 19
   types with the top 3 at 47%, which reads as noise in Minecraft.
4. **Height for the column.** The show sets keep tall clear space over the console so the column is the focal
   point; Capaldi 0.55 of its diameter. Ours is fine at 0.46.
5. **Console in proportion.** The 1.7.10 rooms are vast (console 11% of the width) and felt empty; the Capaldi
   room is 21%. Ours, with the big console, is 24%: a little cramped; 18-20% means a hall about 18-20 across.
6. **Relief and a little asymmetry.** Builder practice: no flat walls; 1-2 blocks of depth (pilasters, recesses,
   alcoves) and something off-centre to break the mirror. The 1.7.10 rooms vary a lot in plan (CV 0.35) but are
   mirror copies (0.97); Capaldi varies less (0.14) but breaks symmetry with bookshelves and the stair (0.85).
   Ours is a flat octagon (0.06) and a mirror copy (0.96).

## Targets for the Create room
| Measure | Now | Target |
|---|---|---|
| Lights per 100 floor cells | 3.4 | 20-40, most of it from the motif |
| Wall feature share | 37% | 45-55%, one motif repeated |
| Levels | 2 | 4-5 (lower deck, platform, a gallery ring, a mezzanine or catwalk to the column) |
| Visible block types / top-3 share | 19 / 47% | 8-10 / 65%+ |
| Console / diameter | 0.24 | 0.18-0.20 (hall 18-20 across) |
| Wall CV | 0.06 | 0.12-0.2 (bays recessed, boiler alcoves, a deep engine niche) |
| Mirror symmetry | 0.96 | about 0.85 (an engineer's nook, an off-centre machine) |

The Create answer to the roundel: a repeated round cog medallion in each bay, lit amber from behind (our own
decorative block, no function), with a catwalk ring of girders and brass bars at gallery height.

## After the rebuild (2026-12-09, same day)
Kayla's "very loose inspiration" (round riveted portholes, a ribbed dome with a lit oculus, a stoked boiler, gratings
and hanging chains) plus these targets. Measured with `room_feel.py` (now counting gratings and stairs as floor):
| Measure | Before | After | Target |
|---|---|---|---|
| Lights per 100 floor cells | 3.4 | 19.9 | 20-40 |
| Wall feature share | 37% | 53% | 45-55% |
| Levels / height span | 2 / 3 | 4 / 11 | 4-5 |
| Visible block types / top-3 share | 19 / 47% | 14 / 75% | 8-10 / 65%+ |
| Console / diameter | 0.24 | 0.19 | 0.18-0.20 |
| Wall CV | 0.06 | 0.10 | 0.12-0.2 |
| Mirror symmetry | 0.96 | 0.73 | about 0.85 |
Still short: wall depth (bays could be recessed a block), and 14 types where 10 was the aim (ladder, firebox, stairs
and chain are each a handful of blocks). More lopsided than aimed (the nook and the flying stair); fine unless it
looks it in game.

## With the multi-block pictures and flat walls (2026-12-09, later)
Kayla: "i dont like the blocks. maybe they should be multi-block textures". The motif is now 3 x 3 pictures
(porthole, exterior window, cog medallion; a 3 x 2 firebox), which need flat walls, so the octagon became a 19 x 18
hall with boiler towers in three corners and the nook in the fourth.
| Measure | Octagon | Flat walls | Target |
|---|---|---|---|
| Lights per 100 floor cells | 19.9 | 59.7 | 20-40 |
| Wall feature share | 53% | 65% | 45-55% |
| Levels / height span | 4 / 11 | 4 / 12 | 4-5 |
| Visible block types / top-3 share | 14 / 75% | 14 / 64% | 8-10 / 65%+ |
| Console / diameter | 0.19 | 0.18 | 0.18-0.20 |
| Wall CV | 0.10 | 0.13 | 0.12-0.2 |
| Mirror symmetry | 0.73 | 0.77 | about 0.85 |
Now over on light and features (each picture counts 9 lit blocks; they are lit only in their glass and gaps, so the
room should read less bright than the number says). Block types are still 14.
