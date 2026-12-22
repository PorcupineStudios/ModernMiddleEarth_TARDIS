# Kharbranth redesign (plan, 2026-12-16)

Aaron, 2026-12-16, after the first two versions of `KharbranthFeature`: too uniform; streets should wind; the docks
were all the same, with no harbour platforms; the houses were plain cubes; it was cut off at the sides and didn't
round off; no ships. He asked for research on similar Minecraft builds (tiered villages, waterside harbours,
mountainside entrances), with the findings quantified, and for a complete redesign that says exactly how each finding
is used.

1 block = 1 metre throughout.

## 1. What the research says, in numbers

| # | Finding | Number | Source |
|---|---|---|---|
| R1 | No straight terrain line longer than about 7 blocks | max run 7 | Switchblade Gaming tips (citing Minecraft.net) |
| R2 | Walls need depth: windows set back 1; corners pushed forward 1; every 3-4 blocks along a wall, a column shifts 1 in or out; pillars every 3-5 blocks; exterior walls 2-3 thick | 1 / 1 / 3-4 / 3-5 / 2-3 | Switchblade Gaming; Planet Minecraft depth tutorials (three layers: flat wall, a material pushed back, blocks in front of the pillars, extra blocks kept low so it isn't top-heavy) |
| R3 | Palette shares: dominant / secondary / accent | 60/30/10 (or 50/30/20), 3-5 blocks per building | Vibecraft materials guide; Switchblade Gaming |
| R4 | Roofs overhang the walls | at least 1-2 | Switchblade Gaming; polystruct house guide |
| R5 | House footprint | 5-10 a side | polystruct residential guide |
| R6 | On cliffs: terrace the foundations with darker retaining walls, keep horizontal lines (eaves, balconies, terraces), darker stone low and lighter high, at most 3 levels per house, judge it from 50+ blocks away | 3 storeys max, check at 50+ | minecraft.how cliffside villa guide |
| R7 | Harbour: support posts every 3 (small) or 4-5 (large); platforms from 3x6 up to 12x20+; stone foundations, wooden piers, cargo, cranes of fences and chains, warehouses by the dockside, lighting | posts 3 / 4-5; platform 12x20+ | Planet Minecraft dock guide; ExitLag and OfZen dock guides |
| R8 | Mountain entrances: a silhouette that reads from far off (arch, recessed rectangle, stepped opening); never a flat wall filling a hole; recessed windows; buttresses that seem to hold up the rock; mixed materials (deepslate, tuff, spruce against grey stone); a large stair up to it | — | minecraft.how mountain fortress and cave entrance guides; Sportskeeda mountain builds |
| R9 | Real hill towns (Positano): about 400 m of rise over about 800 m, so a 1:2 slope; stairs and passages instead of streets (about 1,700 steps); houses stacked so one house's roof is the next one's terrace; valley towns (Amalfi) climb the side slopes of the cleft on stairways | slope 1:2 | travel and heritage pages on Positano and Amalfi (informal figures) |
| R10 | Canon: a wedge-shaped crack open to the sea, a steep slope; blocky daub houses, square windows, red and orange, sometimes blue and yellow; bells; the Ralinsa switchbacks from the port to the Conclave; the Conclave at the top in the rock, the Palanaeum below, the Veil; hospitals; free docks; it faces slightly south | — | TWoK 3, 5, 7, 29, 33, 36; OB 58 (docs/plans/roshar-regions/kharbranth.md) |

## 2. Today's Kharbranth against those numbers

| Rule | Today | Verdict |
|---|---|---|
| R9 slope | Rises about 30 over 130 blocks (1:4.3); hall floor about 28 above the quay | Far too flat: it reads as a stadium, not a city on a steep slope |
| R1 straight runs | Quay 6 deep and dead straight for 140; wharf edge in 11-block steps; terrace faces straight for 10-20 between waves | Breaks the rule everywhere at the mouth |
| R2 depth | Walls 1 thick and flush; no corners, pillars or bands stand out; window panes flush with the wall | Fails: every house is a cube |
| R3 palette | One terracotta per house (about 85%), a stone-brick plinth on some, wood only on the doors | Close to 85/10/5: no secondary or accent |
| R4 overhang | None; flat roofs, a parapet on some | Fails |
| R5 footprint | 4-6 a side | Too small: houses read as blocks, not buildings |
| R6 stacking | Houses stand on flat terrace floors; the terrace faces are bare walls | No stacking, so there are big bare walls and empty floors |
| Coverage | About 35% of the crack floor is buildings; the rest is paving, including an empty square about 40x25 by the hospital | Positano-style towns are about 60%+ |
| R7 harbour | Wharf 2-7 deep, piers 2-4 wide and 7-16 long, posts every 3; no warehouses, cranes, harbour wall or breakwater | Too thin to read as a harbour |
| R8 entrance | Flat stone-brick wall with one band of windows and a door 5 wide; 18-high hall | Fails "never a flat wall"; too small to read from the harbour (about 200 away) |
| Mountain | Lobed oval with foothills; shell all andesite with one tuff band in 9; snow block on top | Better; still smooth and one-toned up close |

## 3. The redesign, element by element

Every number below becomes a field in the feature's JSON (pack makers can tune it), not a Java constant, unless it is
purely geometric.

### 3.1 The site: steeper, deeper, the crack's walls rough (R9, R1, R10)
- Rise from the quay to the Conclave's floor goes from about 30 to **55 over about 130** (1:2.4). That is about two thirds
  of Positano's steepness, so the terraces can be **6-12 deep and 4-9 high** (today 9-24 and 2-7).
- The crack stays wedge-shaped (canon). Its walls get **ledges and buttresses**: noise with a 5-9 block wavelength on
  the wall line (R1: never straight for more than 7) and on the wall's height, plus overhangs of up to 2 at its top
  edge.
- Terraces stop being flat stripes across the crack. Each is cut into **2-4 shelves of 12-30 blocks** across, at
  heights 1-3 apart, so a tier is a row of stepped platforms, not one line.
- **Retaining walls** (R6): the tier faces are built in darker stone (deepslate brick / tuff brick, about 70/30) with a
  **buttress every 5-7 blocks** and a **1-block cap** of lighter stone. Nearly every face is hidden by houses built
  against it (3.2), so bare faces become the exception.

### 3.2 Houses: bigger, stacked, three layers deep (R2-R6, R9, R10)
- **Footprints 5-9 by 5-8** (today 4-6), **storeys 4 high** (today 3), **1-3 storeys** in front and **up to 4** where a
  house stands against the terrace behind it.
- **Stacking (R9, R6):** a house on a tier's back edge sets its back wall into the retaining wall, so its roof becomes
  part of the terrace above. Its upper storeys open onto that tier through a door at the top. A house on a tier's front
  edge drops its foundation to the tier below, so the face is a house front, not a bare wall. Target: **at least 60% of
  each terrace face covered by house fronts**.
- **Depth (R2), in a 1-block relief ring inside the footprint:** corner pilasters and storey bands in the secondary
  material stand 1 proud of the wall; windows set back 1 with sills (slabs) or shutters (trapdoors); every 3-4 blocks
  along a long wall a pilaster or a set-back column. Doors are recessed 1 under a lintel.
- **Roofs (R4, R10):** still flat (canon: blocky), but with a **cornice that overhangs 1** (upside-down stairs and
  slabs) on every house. **30%** have a roof terrace with a parapet, **15%** a rooftop room set back 2, **10%** a cloth
  awning on posts, and **8%** a belfry (canon: bells).
- **Palette (R3), per house:** **60%** daub in 2-3 shades of the house colour (red, orange, now and then blue or yellow;
  a speckle of the neighbouring shade about every 7th block, so no wall is one flat colour); **30%** secondary: stone
  plinth and pilasters, spruce lintels and beams; **10%** accent: shutters, sills, bells, pots, banners. City-wide
  colour shares follow canon: **red 40%, orange 35%, blue 12%, yellow 13%**.
- **Variety check:** about 8 independent choices per house (size, storeys, stepping, roof kind, window kind, pilaster
  rhythm, palette shade, extras). That gives well over a thousand combinations, so a GameTest can require that no two
  of any 30 neighbouring houses are identical.

### 3.3 Streets: a hierarchy of widths that winds (R1, R9, R10)
- **The Ralinsa (canon main road): 5 wide**, in **4-6 switchback legs** with **hairpin landings 7x7** at the turns. It
  climbs steadily at **1 in 6** as ramps of slabs and stairs, never 1-block jumps. A parapet runs on its downhill side
  with a lamp post every 12. Shops line its uphill side.
- **Stair alleys: 2-3 wide**, one every **18-26 blocks** across the city, climbing straight up the slope (the direct
  route, TWoK 3). They bend every 4-7 blocks (R1), and their flights are never more than 6 stairs without a 2-block
  landing.
- **Lanes: 1-2 wide** between houses, along the tiers.
- Floor covering targets: buildings **60%**, streets and stairs **25%**, plazas **at most 10%** (one by the harbour,
  one before the Conclave), gardens **5%**.

### 3.4 The harbour (R7, R1, R10)
- **Harbour wall:** the quay ends in a stone wall **3 above the water**, its line bending every 5-7 blocks (R1), with
  **steps down to the water every 20-30**.
- **Wharf platforms: 10-16 deep** (today 2-7), stone on piers. Along their back runs a row of **warehouses**: 2
  storeys, **8-14 long and 6-8 deep**, in stone below and daub above, with big doors onto the quay. A **crane** (fence
  mast and boom with a chain) stands every **25-35 blocks** of quay, plus cargo (barrels, crates, sacks) at about 1 in
  15 of the wharf's blocks.
- **Piers: 3-5 wide and 12-30 long**, spaced **10-20** apart. Posts every **3** on the wooden piers and every **4-5**
  on the big stone ones. Kinds: plain on posts, T-head, L-head, and stone mole with a lamp. Bollards every 4 along
  every edge.
- **Breakwater:** a curved stone mole from one side of the mouth, **4-6 wide**, curving round **60-90 degrees** to
  shelter the piers, with a light tower **8-10 high** at its end. Since the docks are free to every ship (canon), it
  leaves a wide entrance.
- **No ships** (Aaron).

### 3.5 The Conclave's entrance in the mountain (R8, R10)
- It must read from the harbour, about **190 blocks** away. A feature 20 high there spans about 6 degrees, so the
  facade is **28-34 high and 30-40 wide** (today 18 by 35).
- **Three depth layers (R2, R8):** the rock face; a recessed facade **2-3 back** inside a stepped arch frame (deepslate
  and tuff brick, matching the retaining walls); pilasters **1 proud** every 4, with **buttresses** at the frame's sides
  running up into the rock (they seem to hold it up). Windows are recessed 2, in **3 tiers**. A **great door 7 wide and
  9 high** sits in the middle.
- A **grand stair 9 wide** rises the last two tiers to it, with landings, from the gardens (canon: shalebark gardens).
- Inside, the Veil (canon) becomes **28-32 high**, with **3 rows** of balconies. The Palanaeum stays an upside-down
  pyramid of sloping walkways, with a steel door (canon) at its entrance.

### 3.6 The mountain (R8, R1, R6)
- Rock palette by height: **andesite 55%, stone 25%, tuff and deepslate 15% low down, calcite and diorite streaks 5%
  high up** (darker low, lighter high, R6). Patches of gravel scree **3-8 wide** at the cliff feet. Snow only on faces
  that look up, above **base + 60**.
- **Ridgelines** (noise with peaks 15-25 above the mean), **ledges and overhangs of up to 3** on the crack walls, and
  **2-3 gullies** running down the outer slopes. Rounded off on every side as now, with foothills over its outer half.

## 4. How it is checked
- The GameTest builds a smaller Kharbranth and measures it:
  - coverage (buildings at least 50%, plazas at most 12%);
  - the longest straight run of quay edge, terrace face and Ralinsa parapet (at most 9; 7 plus a margin for the test's
    small size);
  - the share of the main daub colour in a sample of house walls (50-70%);
  - the Ralinsa's steepest step (at most 1 block per 3 along it);
  - no two of 30 neighbouring houses identical;
  - plus the existing checks (bells, shelves, lamps, piers, stair, mountain, hospital).
- Shots (`devscripts/kharbranth_shots.txt`) from 6 angles, including one 50+ blocks away from each side (R6) and one
  from the harbour 190 out (R8).

## 5. Order of work
1. Site, terraces and retaining walls (3.1), then stacking (the house-to-terrace contract in 3.2).
2. Streets (3.3).
3. Houses (3.2).
4. Harbour (3.4).
5. Conclave front (3.5).
6. Mountain texture (3.6).
7. Metrics GameTest and shots after each step; push to `claude/roshar-pass2-kharbranth` after each.

## 6. Built (2026-12-17)
All seven steps are on `claude/roshar-pass2-kharbranth` (commits 69e7c2c5 to the canon-fix commit after 73c33dfa). The
pure plan lives in `world/KharbranthPlan.java`, and the block placement in `world/KharbranthFeature.java`. Every number
above is in the feature's data (`layout`, `layout.harbour`, `terrace`, `rock`, `detail.shades`).

Measured on the shipped layout by `KharbranthLayoutTest` (unit test, no world):
- Houses cover **31%** of the city floor; the Ralinsa takes 10% and the stairs 12%. This is short of the 50% target:
  alleys every 18-26 and the switchbacks leave narrow strips. Raising it means fewer alleys or houses that bend round
  the road. Open.
- The longest straight terrace edge (one edge, the same two heights) is **9**.
- The Ralinsa rises at most 1 in 3 between its landings.
- House colours (67 houses): red 23, orange 27, blue 10, yellow 7, all within 10 points of canon's weights.
- No house matches any of its 30 nearest neighbours.
- The daub share of wall blocks is not measured yet: it needs a world, so it belongs in the GameTest.

The GameTest `kharbranthRingsWithBells` still builds a small city and counts daub, bells, shelves, lamps, piers, stairs,
mountain and hospital. Shots: `devscripts/kharbranth_redesign_shots.txt` (8 angles plus the Conclave, the Veil and the
Palanaeum), `kharbranth_conclave_shots.txt`, `kharbranth_palanaeum_shots.txt`.

The canon check (a separate agent, 2026-12-17) led to these fixes:
- The Conclave's front is painted white, with no gate, and has squat copper domes on the ledge above it.
- The Palanaeum moved off the Veil's floor into its own chamber past the Veil, behind a steel double door. It now has
  three lifts.
- The Veil's walls are smooth stone.
- The direct stair is no longer tagged as canon. Canon's direct route (TWoK 3) is a street that rickshaws use, and here
  the Ralinsa plays that part.
- The gardens are now sourced to TWoK 39.

Still open from the canon check:
- Canon puts Kharbranth on the Frostlands' west coast, on the mainland. Ours sits where the map's label is, and the
  map draws that on an isle.
- The steel door's carved pattern is not built.
- The pillared hall behind the entrance: pass 85 (2026-12-22) put a colonnade in the Veil itself (two rows of 2x2 pillars,
  5 in from each side wall, every 8 along the hall, wider at foot and head; `KharbranthPlan.veilPillar`). The hall does
  not slope yet.
- Rockslide scree on the east side: built in pass 74 (2026-12-22), see below.

## Sources
- Switchblade Gaming, Minecraft building tips: https://www.switchbladegaming.com/minecraft/building-tips/
- Vibecraft, choosing materials: https://skills.sh/amenti-labs/vibecraft/choosing-materials
- minecraft.how, cliffside villa: https://minecraft.how/blog/post/how-to-build-cliff-side-villa-minecraft
- minecraft.how, mountain fortress: https://minecraft.how/blog/post/build-mountain-fortress-minecraft ; cave entrances:
  https://minecraft.how/blog/post/minecraft-cave-entrance-guide
- Planet Minecraft, depth and detail: https://www.planetminecraft.com/blog/how-to-become-a-better-builder-basic-depth-and-detail/ ;
  docks: https://www.planetminecraft.com/blog/how-to-build-a-dock/
- polystruct, residential buildings: https://polystruct.github.io/creative/residential/building/structural.html
- ExitLag, Minecraft dock guide: https://www.exitlag.com/blog/minecraft-dock/ ; OfZen, dock designs:
  https://ofzenandcomputing.com/minecraft-dock-designs/
- Sportskeeda, mountain build ideas: https://sportskeeda.com/minecraft/5-best-minecraft-build-ideas-mountains
- Positano (informal figures): https://www.everywhereist.com/?p=11367 ;
  https://italy-latitudes.pages.dev/articles/positano-vertical-village-luxury.html
- Kharbranth canon: Stormlight Fandom wiki (Kharbranth, Ralinsa, Palanaeum, Conclave); Coppermind via search.

Several community pages (Planet Minecraft) refused automated reads (403). Their points come from search summaries.

## Pass 74: east rockslides (2026-12-22)
On the mountain's east flank, the lee side where broken rock settles, slopes that fall east carry fans of rubble:
gravel, cobblestone and fresh diorite, laid down the face so they also show on steep slopes, with a loose block here and
there on gentler ground. The fans run in north-south bands 12 wide, and 45% of the bands carry one. They never touch
the crack's walls or the city. The numbers are in the feature's `slide` config. The GameTest checks that the slides are
there and lie on the east flank. Shot (before | after, at left and middle):
/mnt/project-files/stormlight/regions/kr_kharbranth_rockslides.jpg.
