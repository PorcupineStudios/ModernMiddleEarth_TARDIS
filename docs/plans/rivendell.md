# Rivendell, the hidden valley (2026-11-30)

Nora (2026-11-30), with three paintings (the film's Last Homely House on its terrace over the falls, Ted Nasmith's
valley between sheer walls, a painting of the house beside a great fall): "rivendell should be a valley surrounded
by mountains and waterfalls. i give you permission to actually change the original mod's rules and vision, i want YOU
to decide the best way to implement rivendell as the hidden city ... keep in mind structures since they will need
very specific spawning rules to make them look correct and be situationally appropriate."

## What LOTR had, and why it doesn't work

LOTR's map paints Rivendell as a lowland (ground 70) about 3.7 km by 1.4 km in the fork of the Bruinen, with a thin
ring of `rivendell_hills` (ground 135) round it. In the game that is a wide flat lawn with houses rolled at random
across it, and nothing hides it: you see it from every hill. The 2026-11-30 walls (`map/Walls`, kind `rivendell`) put
cliffs round its edge, but a 3.7 km plain with cliffs at the far edges still reads as a plain.

## What Rivendell should be

- **Tolkien**: a hidden valley you don't see until you stand at its edge. In *The Hobbit* the dwarves cross a moor of
  gullies and bogs following white stones, then slither "down the steep zig-zag path into the secret valley of
  Rivendell"; the Loudwater (Bruinen) runs through it, pines on the slopes, beech and oak below, the house across a
  narrow bridge.
- **Lauterbrunnen**: the Swiss valley Tolkien walked in 1911 and the usual model for Rivendell (Letter 306 ties
  Bilbo's journey over the Misty Mountains to that trip; David Salo and John Garth argue for the valley): a glacial
  **U-shaped trough**, a flat green floor between near-vertical walls hundreds of metres high, about 70 waterfalls
  pouring off the rim from hanging valleys (Staubbach falls free from the lip), villages on shelves above the cliffs.
- **The paintings**: the house stands on a terrace part way up the valley side; a stream crosses the terrace under an
  arcaded bridge and falls off its edge in several strands; falls on every wall; autumn trees and pines; a stone arch
  bridge on the way in.

Sources: [Rivendell (Wikipedia)](https://en.wikipedia.org/wiki/Rivendell), [Tolkien Gateway: Imladris](https://irc.tolkiengateway.net/wiki/Imladris),
[Princeton UP on Tolkien's 1911 trip](https://press.princeton.edu/node/44590),
[Jungfrau region: Lauterbrunnen, a valley made by glaciers](https://www.jungfrau.ch/en-gb/lauterbrunnen-valley-made-by-glaciers/),
[Lauterbrunnen (Wikipedia)](https://en.wikipedia.org/wiki/Lauterbrunnen).

## The design

Rivendell becomes a **designed place** (a "landmark"), not a biome painted on the map: one data entry in map.json
(`landmarks.rivendell`, written by `converter/landmarks.py`), read by `world/map/Landmarks.java`.

1. **The upland.** The old lowland (and the Bruinen's southern fork inside it) is repainted `rivendell_hills`, so the
   whole fork is pine moorland at about y 135, cut by the Bruinen's gorges (the existing `bruinen_gorge` walls). The
   old `rivendell` wall kind goes.
2. **The valley.** A U-shaped trough cut about 70 blocks deep into the upland along the southern fork, from the
   joined Bruinen in the west (the way to the Ford) to where the fork comes out of the foothills in the east. Its
   centre line (the *spine*) is a list of points; along it the floor's half-width and height are given, so the
   valley opens from a narrow gorge at the mouth to a meadow floor 200-260 blocks wide round the house and narrows
   again to a gorge at its head. Cross-section from the spine outwards: the flat floor (y 64-70), a scree apron at
   the foot of the walls, then a sheer face up to the upland (7-8 blocks of height per block), its line wiggled
   into bays and buttresses. The hills of the upland calm towards the rim, so the face top is clean.
3. **The river.** The Bruinen runs down the floor as a stream 10-14 blocks wide at sea level, meandering, joining the
   big river at the mouth. The map's generated rivers and wild-land gorges are switched off inside the landmark.
4. **The terrace.** Part way up the north wall (south-facing, as alpine villages sit) near LOTR's own Rivendell spot
   (map pixel 1173, 721.5, where LOTR's Bruinen path ends), a shelf about 28 blocks above the floor, 60 deep and 200
   long, rounded at its ends: the Last Homely House stands on it.
5. **Waterfalls.** Falls pour from the rim on both walls every 110-190 blocks (seeded per world): a stream bed cut
   back into the upland from a spring, the face cut sheer under the lip so the water falls free, a plunge pool at the
   foot. On the terrace: a fall from the rim into a pool at the back of the shelf, a stream across it, and three
   strands falling off its front to the floor. The waterfalls are placed whole while the chunk generates (not left to
   flow in front of the player).
6. **The ways in.** The valley road (LOTR's Bruinen path, kept) comes up the floor from the mouth. The hidden way: a
   ledge path cut into the north wall in switchbacks from the rim down to the terrace, and a second flight from the
   terrace down to the floor; steps where the path climbs.
7. **Biomes.** Floor and scree: `rivendell`, with patches of `imladris_autumn_woods`; the faces: `rivendell` (their
   rock dressed in the elven palette by `CliffFaceFeature`); the upland: `rivendell_hills`.
8. **Structures.**
   - **The Last Homely House**, a fixed set piece on the terrace (`lotr_port:last_homely_house`, found with
     `/locate structure`): LOTR's own Rivendell house and forge templates set out on both sides of the terrace
     stream facing the valley, an arcaded bridge over the stream, a pavilion at the terrace edge, paved walks.
     Its layout is data (the landmark's `sites`).
   - **The other houses** (LOTR's Rivendell houses and forges, rolled as LOTR rolled them) stand only on the valley
     floor: never on the walls, the scree, the upland, the paths, the falls' pools or the terrace (the landmark's
     *reserved* areas).
9. **Tests.** GameTests on the map: the valley is deep and sheer, its floor flat, the stream at sea level, the
   terrace flat and high, the path continuous, the falls on real drops, the upland where the lowland was, the
   reserved areas. The world check builds the Last Homely House's chunk and a fall.

## Added while building it (Nora, 2026-11-30)

- **Inner cliff bands**: the walls step back in seeded ledges at a third and two thirds of their height, so they
  stand in tiers in places; the falls cascade down them.
- **Inner ridges** ("cliff ridges inside the valley so even if the whole valley cant be hidden it adds more hidden
  nooks and crannies"): a space stops feeling enclosed when it is about four times as wide as its walls are high
  (urban design's distance-to-height ratio: 1 full enclosure, 2 the threshold, 3 the least, 4 none; boundary height
  matters more than area), and people like refuges with a prospect (Appleton). So the floor is broken into rooms 2-3
  times as wide as the walls are high: interlocking spurs from alternate walls (as in a young river valley; the stream
  winds round their tips), glacial knolls with meadows behind them, and coves in the walls with a fall at the back;
  the terrace, ledges and paths are the prospects. Seeded per world; the house, terrace, paths and the valley's line
  are fixed, so Rivendell is recognisable in every world. Sources:
  [habitat theory and enclosure](https://www.webpages.uidaho.edu/larc301/lectures/archAndSpace.htm),
  [Ashihara](https://ashihara.jp/da/html/lect0102ea.htm),
  [prospect and refuge in game design](https://gamedeveloper.com/design/prospect-and-refuge),
  [interlocking spurs](https://en.wikipedia.org/wiki/Interlocking_spur).

## Later

- White stones marking a trail across the upland from the East Road to the head of the zig-zag path.
- Mist where the falls land (a client effect).
- The other fixed places (#33) can reuse landmarks: one data entry with a spine, sites and reserved areas.
