# The intelligent spren (2026-12-22)

The nine kinds that bond Radiants, each with a form for each realm. The bonds themselves (oaths, Ideals, betrayal,
standing) are designed in `radiant-ideals.md`; this is the spren those attach to. The Bondsmiths' three great spren
(Stormfather, Nightwatcher, Sibling) are not here: they are single characters, not kinds.

Code: `stormlight_archive/.../entity/spren` (one entity class, nine types), `client/spren` (drawing),
`tools/spren.py` (bodies, skins, words, numbers). Tests: `gametest/SprenTests`, `SprenShapesTest`, `SprenWispsTest`. Film:
`devscripts/spren_shots.txt`.

## How each looks
nor's direction (2026-12-23), over canon where they differ: in Roshar they are small, wisp-like and ethereal, a block tall
at most, each kind its own; in Shadesmar they are full people two blocks tall. Canon is paraphrased from Coppermind's
page for each kind, read 2026-12-22. Every form is built of pixel boxes (nor, 2026-12-24: "voxelize the rest of the
spren"). The forms in Roshar are drawn by code (`SprenBlocks`, `SprenWisps`, `SprenFigures`), but for the
cultivationspren's, which is a rig; the bodies in Shadesmar are models from `tools/spren.py`; `SprenWispsTest` and
`SprenShapesTest` paint them into `build/spren-preview/`.

| Kind (order) | Shadesmar | Roshar (canon) | Roshar, as drawn |
|---|---|---|---|
| Honorspren (Windrunner) | Blue-white people; uniforms to flowing robes | Any shape, usually a glowing blue-white person about a handspan tall | `wisp`: a small blue person of light, hair a flame blown back, a tail for legs (nor's reference). Built of see-through boxes with pixels, as Minecraft's own creatures are (nor, 2026-12-24: it should fit Minecraft better, the transparency is good): `SprenBlocks` |
| Highspren (Skybreaker) | A person-shaped hole with stars in it | A black slit in the air that opens on stars | `rift`: a small tear full of stars, wisps rising off its lips |
| Ashspren (Dustbringer) | Ash-white skin that blows away, showing white bone, then grows back | Cracks that branch over surfaces like trees, seeming to burn | `imp`: nor's white imp, built from pixel boxes like the honorspren (nor 2026-12-24: more voxel, and just the imp, without the burning cracks it stood on). Which kind it belongs to is undecided; ashspren is a suggestion (ash white, bone thin, fire) |
| Cultivationspren (Edgedancer) | Bodies of vines, faces like green string, crystal hands, eyes and teeth | A fast-growing vine flecked with quartz | `rig`: a small plant half a block tall that walks on four roots and climbs walls, a flower for a face (nor, 2026-12-24). It uses the API's rig of the big creatures: `data/stormlight_archive/rig/cultivationspren.json`, from `rootwalker` in `tools/spren.py`. Its body in Shadesmar follows a picture nor sent instead of canon: stooped, of pale living wood, a smooth blank face, a cowl of curling vines; standing, it holds a hand to its chin |
| Mistspren (Truthwatcher) | Fog in a person's shape with a porcelain mask | Light as if off a crystal; when it is still, light grows up from it like plants | `bloom`: a ring of mist, flowers of light rising when it rests |
| Cryptic (Lightweaver) | A robe of glassy facets with tall collar points, bony hands of obsidian or marble, a wheel of thorned lines for a head (nor's reference) | A shifting pattern slightly raised from a surface; hums | `pattern`: a wheel of ribbed curling arms, flat on the blocks, never still; dark lines a little see-through |
| Inkspren (Elsecaller) | Black and angular, with an oily rainbow sheen; some have a sword hanging beside them | The same, at any size | `ink`: a slip of ink in a coat that trails off, oil's colours on its edges, a thin blade beside it |
| Reacher (Willshaper) | Bronze people with holes for pupils, tan clothes with many pockets | A small ball of light, a comet when it moves | `comet`: a bright heart, flame tails blown out behind, motes circling |
| Peakspren (Stoneward) | People of stone, cracked, with molten light inside | Forms of stone; can hide in rock | `ember`: a low flame with hot eyes, wearing broken stones |

**To change which kind wears which figure**, its size or colours: `assets/stormlight_archive/spren/figures.json` (F3+T
reloads it; written by `tools/spren.py`, table `FIGURES`). Giving the imp to another kind is swapping two `figure` words.

**Deadeyes**: canon describes scratched-out eyes, a dead cultivationspren brown and dried out, and a dead Cryptic's
symbol stopped, jagged and scraped in the middle. The other kinds' drained colours are ours, as is a dead highspren's
stars going dim.

## Rules (all easily changed)
- **The realm decides the form.** Commands and scenes can force one (`Form` in the entity's data: `ROSHAR`,
  `SHADESMAR`).
- **Roshar can't hurt them.** In Shadesmar they can be hurt, unless they are someone's companion or a deadeye.
- **Wild spren live on Shadesmar's obsidian shores, isles, causeways and wastes**, at most three within 64 blocks.
  Reachers are commonest, then cultivationspren, inkspren and mistspren (canon puts these in the mixed cities); honorspren, ashspren and
  Cryptics are rarer and highspren rarest. None appear wild in Roshar: meeting one there belongs to the oaths. Their
  own cities (Lasting Integrity and others) are not built.
- **A companion lives in its player's saved data**, so it crosses realms, survives a death or a new login, and is never
  doubled. It can hide from everyone else. A deadeye's body stays in Shadesmar, because in Roshar it is the Blade.
- **A flying companion** hovers at the right edge of its player's view and stays put while they turn, so they can look
  at it and speak to it; it moves on when they do.
- **A Cryptic in Roshar glides flat over the faces of blocks** (`SprenGlide`, on the API's `FaceWalk`): over the ground, up
  walls, over their tops and down again, along ceilings, after its player or wandering. Each line of its pattern bends
  round edges by itself. Fences, plants and thin snow it passes over or lies on; with nothing under it, it falls.
- **Right click to talk.** Each kind has five lines of its own (ours, not the books'); names are ours too.
- **Voices** are Minecraft's own sounds for now (a bee's hum for Cryptics, a grindstone for peakspren).
- Numbers: `data/stormlight_archive/spren/*.json` (reloadable), sizes in `creature/spren.json` (read at startup).

## With the oaths (`SprenBonds`)
- **Courting**: the interested spren appears beside the player, and only they see it. Right click it to welcome it.
- **Bonded**: the same spren stays, by name, and everyone sees it. Right click is the talk of the oath screen; what the
  bond says, it says.
- **Betrayed**: that spren becomes the deadeye, with its name and look, and walks only in Shadesmar. Laying its Blade
  down leaves it there in peace.
- The companions are matched to the saved bond twice a second, so bonds made earlier or by command get theirs.
- To try it: `/stormlight radiant court stormlight_archive:windrunner`, then right click the spren.

## For other systems
- `RadiantSpren`: `setCompanion`, `companionId`, `setPrivateToCompanion`, `setDeadeye`, `speak`, `kind().order()`.
- `SprenCompanions.give(player, kind, deadeye)`: a companion for a bond made without a spren at hand.
  `SprenCompanions.of(player)`: those in the world now.
- `SprenInteractEvent`: a player speaks to a spren; cancel it to answer instead.
- Entity tag `#stormlight_archive:radiant_spren`.

## Not built
Enlightened (red) spren, peakspren hiding in rock, honorspren shaping themselves into other things, spren cities, voices
of their own.
