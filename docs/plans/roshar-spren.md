# The intelligent spren (2026-12-22)

The nine kinds that bond Radiants, each with a form for each realm. The bonds themselves (oaths, Ideals, betrayal,
standing) are designed in `radiant-ideals.md`; this is the spren those attach to. The Bondsmiths' three great spren
(Stormfather, Nightwatcher, Sibling) are not here: they are single characters, not kinds.

Code: `stormlight_archive/.../entity/spren` (one entity class, nine types), `client/spren` (drawing),
`tools/spren.py` (bodies, skins, words, numbers). Tests: `gametest/SprenTests`, `SprenShapesTest`. Film:
`devscripts/spren_shots.txt`.

## How each looks
Canon is paraphrased from Coppermind's page for each kind, read 2026-12-22 (some of those pages say they still need updating for the latest
books). "Ours" is what canon leaves open.

| Kind (order) | Shadesmar (canon) | Roshar (canon) | Ours |
|---|---|---|---|
| Honorspren (Windrunner) | Blue-white people; clothes are part of them, from uniforms to flowing robes | Any shape, usually a glowing blue-white person about a handspan tall; like windspren | 0.4 blocks tall so it can be seen; a ribbon of light behind it when it moves |
| Highspren (Skybreaker) | A person-shaped hole with stars in it; the stars don't move when it does | A black slit in the air that opens on stars; the world bends round it as it moves | Two outlines (coat, robe); the slit opens as it comes to rest; faint curved lines for the bending |
| Ashspren (Dustbringer) | Ash-white skin that blows away as it stretches, showing white bone, then grows back | Cracks that branch over surfaces like trees, seeming to burn through the inside | Clothes; how fast the skin goes and returns |
| Cultivationspren (Edgedancer) | Bodies of vines, faces like green string, crystal hands, eyes and teeth; real clothes (one wore a havah) | A fast-growing vine flecked with quartz; its trail turns to crystal and crumbles; can make a face | At rest it coils up and looks at you |
| Mistspren (Truthwatcher) | Fog in a person's shape with a porcelain mask that never moves; clothes; many crew ships | Light as if off a crystal; when it is still, light grows up from it like plants | A sailor's and a robed look |
| Cryptic (Lightweaver) | Tall, willowy, in robes stiff as glass; a turning symbol for a head; hands like obsidian or marble | A shifting pattern slightly raised from a surface; hums | 2.3 blocks tall; the figures themselves |
| Inkspren (Elsecaller) | Black and angular like an unfinished statue, with an oily rainbow sheen; stiff fashionable clothes; some have a sword hanging beside them | The same, at any size; can't change shape | 0.4 blocks tall |
| Reacher (Willshaper) | Bronze people with holes for pupils, tan clothes with many buttoned pockets, barefoot, hair in buns and ponytails | A small ball of light, a comet when it moves, brighter and dimmer with its mood | |
| Peakspren (Stoneward) | People of stone of every kind, cracked, with molten light inside; bald; human clothes | Forms of stone; can hide in rock | A small stone figure; three stones; hiding in rock is not built |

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
