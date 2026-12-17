# Highstorms: what the inside is like, and how it should play (2026-12-10)

Aaron asked (2026-12-10): research what the inside of a highstorm is like, and how it should play and feel in
Minecraft: damage, pushing the player, crem laying, Stormlight refilling and the rest. This is the research and a
proposal. Built so far (slice 1, `stormlight_archive/CLAUDE.md`, `weather/Highstorms`): the wall comes from the east
on the API's storm walls; it is drawn towering and blocky, with blue lightning, under shader packs and Distant
Horizons too; players in the open are pushed west and hurt; spheres dropped under open sky are infused. Everything
below that isn't marked **built** is a proposal.

Marked **canon** = from the books (sources at the end); **design** = ours, to make it play well.

## 1. What the books tell us

**Before it comes**
- Storms come from the east (the Origin), on a schedule good enough to plan by: stormwardens work out tables of when
  each will come, and a city lives by them. (canon)
- Life closes up as it nears: rockbuds pull their vines in, stonegrass and vines withdraw, animals shelter; people
  shutter windows, bring in what they don't want lost, and hang spheres outside in cages to be infused. (canon)
- Buildings are made for it: thick walls, often crem-coated, the strong face to the east, doors and windows to the
  west (the lee). Towns grow in the lee of ridges and in clefts. (canon)

**The stormwall**
- The front is the worst part: a wall of wind carrying water, dust and debris (rocks, branches, whole trees), with a
  roar ahead of it. It is what kills people caught out. (canon)

**Inside**
- Hours of driving, sideways rain; cold; near darkness broken by lightning; winds that throw a man about. Kaladin,
  strung up against a barrack wall with no cover, was swung side to side, battered by rain and debris and cut all
  over, and lived only barely (and through Stormlight he didn't know he drew). (canon, *The Way of Kings* ch. 34-35)
- People sometimes see a vast face in the storm: the Stormfather. (canon)
- It eases after the front; the tail is the riddens, gentle rain. (canon)

**What it leaves**
- Spheres left out are infused with Stormlight. Light leaks out of them slowly over the days after, so they go
  dun between storms. (canon) Surgebinders can draw Stormlight from the storm itself. (canon)
- Crem: the storms carry it and lay it down; it builds up over time on land and buildings, mostly on the windward
  side, and hardens toward stone. Roofs and walls need scraping. (canon, with the details ours)
- The Shattered Plains' chasms flood when a storm comes; being caught down there is deadly. (canon)
- The Weeping: weeks of rain with no highstorms once a year, when spheres run dun. (canon)

## 2. What it should feel like in Minecraft (design)

Principles:
- **Daunting, never random.** The storm is on a timetable the player can learn. It kills those who ignore it, and
  anyone who prepares can survive it.
- **Shelter is about the east.** What matters is what stands between you and the wind, not a roof over your head. A
  rock on your east side is safety; an open field is death.
- **Worth going out for.** Stormlight, infused gems and later Surgebinding all come from the storm, so players have
  a reason to cut it close.
- **Readable at a glance.** Every danger has a sight and a sound before it hurts.

### The timeline at one place (numbers are data)
| Phase | Length (built defaults) | What the player sees and feels |
|---|---|---|
| Warning | from ~3,000 blocks (about 6 min at 8 blocks/s) | the wall on the horizon, growing; the sky and fog dim; distant thunder; **proposed:** the wind drops to a lull, then rises from the east; rockbuds and stonegrass close; animals head for shelter |
| Stormwall | `wall_minutes` 6 | the roar; fog closes to ~28 blocks; strongest push and debris; lightning most frequent |
| Storm | `storm_hours` 3 easing | dark, driving rain, steady push, light debris, cold; Stormlight infuses |
| Riddens | `tail_hours` 2 | gentle rain; plants open again; crem is wet |

### Shelter: how exposed is the player
**Built:** a solid block within `lee_blocks` (4) east at head height counts as full shelter. Replaced 2026-12-17 by the storm shadow map: `highstorm-shelter.md`.

**Proposal:** an exposure value from 0 to 1, from a few short rays cast east at feet, body and head height, plus
open sky above. Then:
- **Full lee** (all three rays blocked): nothing happens.
- **Partial**: push and damage scaled down by how much is blocked.
- **Crouching** (sneak) braces: push x 0.4 (built), and also less debris, since a smaller target is harder to hit.
- **Under a roof with an open east side** is still exposed. Wind-driven rain comes in sideways. That is the
  surprise worth teaching.

### Push
**Built:** a steady push west, `push` 0.04 a tick in the storm and `wall_push` 0.12 at the wall, scaled by intensity.

**Proposals:**
- **The hit.** One shove when the wall first reaches an exposed player, so it feels like being struck, then the
  steady push.
- **Gusts.** The push pulses every 2-4 s at 0.5x to 1.6x, instead of a flat drift. A gust near a chasm edge is the
  danger.
- **No flying in it.** Elytra flight in the wall stalls and tumbles. Boats, Create vehicles and harnessed animals
  are pushed by area. Sails catch it hard.
- **Items on the ground blow away west** unless something holds them (see Stormlight below). Mobs are pushed like
  players.

### Damage
**Built:** `wall_damage` 1 every 22 ticks at the wall; `storm_damage` 1 every 40 ticks after (scaled by
exposure and intensity), plus debris; creative and spectators are not hurt. Timed 2026-12-10 on a flat stone strip
(`devscripts/highstorm_strip.txt`, logs health every 2 s): unarmoured, standing in the open, no regeneration, death
about 28 s after the wall arrives (about 18 s riding the wall, the rest in the storm's body). Runs vary a few seconds
with how long the wind keeps the player in the wall.

**Proposals:**
- **Real debris.** Make the debris things you can see coming: occasional thrown rocks, branches and crem clods (a
  small projectile entity) out of the east, faster at the wall. They hurt about 3-6 by speed, armour counts, a
  shield blocks if it faces east, and they break glass panes and knock off torches. Keep a small steady "battered"
  damage underneath, so open ground still kills: about 20-30 s unarmoured at the wall, a few minutes in the body.
- **Cold.** The storm's body adds freezing like powder snow, slowly, if you stay out. Fire and campfires go out in
  the open.
- **Lightning.** More strikes at the wall, aimed at the tallest exposed point nearby, so lightning rods are worth
  building.
- **Drowning in chasms.** A player in a Shattered Plains chasm when the wall comes gets "flood" damage and is
  swept along the chasm, unless they climb out or stand on a shelf above the flood line. Real water blocks rising
  and falling could come later if wanted; flood damage without placing blocks is cheap and can't break the world.
- **Later: Stormlight saves you.** A Surgebinder with Stormlight heals through it, as Kaladin did. That ties the
  storm into Surgebinding.

### Crem laying (phase 2's crem deposition)
- **How it falls.** Laid like snow through the chunk random tick while a passage is on. More falls at the wall,
  some in the storm, none in the riddens.
- **Where it collects.** On top surfaces open to the sky, on the east side of anything standing (walls, rocks,
  roofs), and in hollows. Layers 1 to 8, then a full block. Rates per biome are data, heavier near the Origin and
  lighter west, and almost none in Shinovar.
- **How much.** Open ground gets about a third of a layer per storm on average, east faces and hollows a layer or
  two. A neglected wall builds a crem bank over a few weeks of play; a cleared roof needs a scrape every few storms.
- **Ageing.** Built: fresh crem → dried crem → hardened crem. Fresh crem dries a day after the storm. Crem left
  through several storms hardens, and old banks turn to rock (`hardened_crem`, then the biome's stone).
- **Loaded chunks only, with catch-up.** Each chunk keeps the index of the last storm it got crem from. A chunk
  loaded later works out the storms it missed and lays their crem at once, the same way every time from the seed,
  so far lands don't stay clean.
- **Player builds.** Crem collects on them too: it's canon, and it's work, because scraping is a chore the books
  have. It needs a game rule and a block tag (`stormlight_archive:crem_ignores`) so servers and builders can opt out.

### Stormlight refilling
**Built:** a sphere (`diamond_mark`) dropped under open sky in the storm is infused for `sphere_hold_days` (10). Its
light runs down over that time.

**Proposals:**
- **Sphere cage.** A block, or a hanging chain cage, that holds spheres (and later gems and fabrials). Left out, it
  infuses them and the wind can't take them. That's how people do it in the books. Loose dropped spheres blow away
  instead.
- **Infusing takes the storm, not a moment.** Spheres fill over the time they are out in the storm's body: half an
  hour of exposure for a full charge, scaled by intensity. So they come out of the storm full, not the instant the
  wall passes.
- **Bigger gems hold longer.** Hold time by gem size and kind (chip, mark, broam; data). Light fades steadily,
  shown by glow and tooltip, so the dun days before a storm matter. During the Weeping nothing refills.
- **In a pocket or chest they stay dun.** Only open exposure counts. Holding a sphere out in the storm infuses it
  as you stand there, which is a risk worth taking.
- **Later: Surgebinders.** They draw from the storm directly within about 30 blocks of open sky in it, and breathe
  in from infused spheres in reach.

### Life around it
- Rockbuds close (a `closed` block state) from the warning until the riddens end. Stonegrass is all pulled down
  (the existing `pull` state, set for everyone during the storm). Chasmvine and vines draw in.
- Chulls hunker into their shells, unhurt and unmoving. Other animals move toward the lee.
- After the storm, plants grow faster for a day (the storm fertilises), and lifespren come later.
- Rarely, a player exposed at the storm's height sees the Stormfather's face in the lightning. It's a cosmetic
  vision at first, and later a hook for bonds.

### Telling the player
- **Sound.** A distant rumble from the east minutes out. A rising wind loop. The wall's roar, which shakes the
  screen a little at the hit. Thunder delayed by distance (built).
- **Rumours and tables.** `/roshar_weather highstorm` (built). An item or block for players, the stormwarden's
  table or a storm clock, shows the next storm's time here.
- **No HUD bars.** The world tells you.

## 3. Suggested order to build
Slice 1 (exposure, gusts, the wall's hit, elytra, debris) built 2026-12-10.
1. Exposure from rays, gusts and the wall's hit; elytra and vehicles. Small.
2. Sphere cage; infusing over time; items blown away; hold time by gem. Medium.
3. Crem laying with catch-up and the opt-out rule and tag (phase 2's crem, now on the storms). Medium to large.
4. Debris projectiles; chasm flooding; fires out; lightning on high points. Medium.
5. Plants and chulls closing; post-storm growth; sounds; the storm clock. Medium.
6. The Weeping (a rain season with no walls in the weather settings). Small to medium.
7. Later, with Surgebinding: drawing from the storm, healing in it, the Stormfather.

## 4. Aaron's answers (2026-12-10)
1. **Deadliness:** yes, about 20-30 s unarmoured in the open at the wall kills; full lee is safe.
2. **Crem on builds:** yes, it piles on player builds; there will be ways of guarding a base from crem (to design:
   e.g. a ward block or roof kinds that shed it, alongside the opt-out rule for servers).
3. **Chasm floods:** they don't have to be real water, but must feel real: a flash flood sweeping through the
   chasms' twists and turns (a surge front you can see and hear coming down the chasm, carrying you along its
   bends, then draining).
4. **Debris:** visible objects that hurt, kept cheap (client-drawn where possible, few server entities, simple
   collision).

## Sources
- Coppermind, [Highstorm](https://coppermind.net/wiki/Highstorm), [Stormwall](https://coppermind.net/wiki/Stormwall),
  [Stormlight](https://coppermind.net/wiki/Stormlight) (search summaries; the site refused a direct fetch).
- Reactor, [*The Way of Kings* reread, chapters 34-36](https://reactormag.com/the-way-of-kings-reread-chapters-34-35-and-36/)
  (Kaladin left out in the storm).
- Coppermind, [Words of Radiance chapter 74 summary](https://coppermind.net/wiki/Summary:Words_of_Radiance/Chapter_74).
- 17th Shard, [Investiture and dwellings](https://www.17thshard.com/forums/topic/108847-investiture-and-dwellings/)
  (fan discussion: crem-coated walls; whether light passes walls is speculation).
- General knowledge of the books for the rest (stormwardens, the Weeping, the riddens, crem banks, chasm floods);
  worth checking against Coppermind before building each piece.
