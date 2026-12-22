# The Ood (2026-12-22)

One of several Doctor Who races planned for the pack, "each with very in-depth mechanics and gameplay features"; the
Ood will also matter for colonies. A gentle telepathic people who share one mind. How to use and extend what is built:
`tardis/docs/ood.md`.

## The idea in one line
Every Ood shares **one song**. What you do to one Ood all of them know, what frightens one frightens those near it, and
the player's choice is whether to use them as servants or be let into the song.

## What the show gives us
- Natural Ood carry a second brain in their hands and can't speak to humans. Ood Operations cut it off and gave them a
  translator sphere instead: processed Ood, who obey everyone.
- Their telepathic field has a level ("Basic 5" is calm, "Basic 30" is trouble, "Basic 100" would be fatal).
- A ring of pylons round the Ood Brain held the field down. Switched off, the song of captivity became one of freedom.
- When a stronger mind gets in (the Beast, House) their eyes change colour, and the translator sphere becomes a weapon.
- Elders with great brains dream the future.

## Rules of play
| System | Rule |
|---|---|
| **The field** | A number at any place: a resting level, plus the grief felt there, fading with time. Hurting, killing or ordering captive Ood adds grief; communion and freeing take it away. Gauge item reads it ("Basic 5"). |
| **Red-eye** | Past a level, captive Ood near the grief turn red-eyed and attack with their spheres. It passes from Ood to Ood. Higher still, the field itself hurts people. It ends when the level falls, or by communion. |
| **Standing** | One number per player, known to every Ood in every world, because they share a mind. Feared, stranger, friend, kin. Kindness raises it, cruelty lowers it a lot. |
| **Dampers** | A pylon block that cuts the field off in a radius, redstone turns it off. Inside it red-eye can't spread, outside minds can't get in, and *nobody hears what you do to the Ood*. But the grief is still there: when the damper goes off it all comes out at once. |
| **Captive or free** | Captive Ood take orders from anyone, and each order adds grief. Free Ood help friends by choice: no grief, faster. A wild Ood given a translator sphere by a friend can speak and keeps both brains. |
| **Communion** | Ask a free Ood while sneaking (friends only). The free Ood near gather in a ring and sing: grief is lifted, red eyes clear, captives in reach are freed, and those standing by see minds as lights through walls for a while. Needs a few singers, or the Ood Brain near. Doesn't work inside a damper. |
| **Orders** | Follow, wait, gather, farm, serve food, sing (calms monsters). Data files over a registry of task types, so colony jobs plug in as new types. |
| **Elders** | Ask an elder for a dream: the coming weather, the way to a place, or words. Data files, once a day per player. |
| **Outside minds** | Data files: whose voice, eye colour, where it reaches. The Beast deep underground, House in the End. A damper keeps them out, which is why a mining crew wants one. |
| **The Ood Sphere** | A frozen world of ice arches, a TARDIS destination behind the vortex drive. Wild Ood and elders on the ice, and Ood Operations compounds: captives, crates and the Ood Brain in a ring of dampers. Switching off the ring and holding communion frees everyone there. |

## Kept small on purpose
Per world: a short list of griefs (place, amount, tick), merged when close and dropped when faded; the level is worked out
when asked. Per player: one standing number and the day of the last dream. Dampers are found through the game's own
points of interest. Nothing is stored per Ood beyond its own state.

## Colonies later
- The race file `data/tardis_rb/ringrealms/race/ood.json` exists with weight 0: Ring Realms loads it, no Ood apply yet.
- Orders are task types; a colony job can be another task type, and `OodSong.standing` answers "would Ood live with
  this player".
- Ideas to decide when colonies take Ood: they arrive only for friends; they never mutiny alone but share mood; one
  mistreated Ood sours all of them; a colony damper as a dark policy; their song as a comfort need for others; captives
  as `labour` status. Needed in Ring Realms first: colonist bodies drawn with a race's own model.

## Not planned
- Players can't process Ood: there is no recipe that makes a captive.
