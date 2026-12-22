# Knights Radiant: orders, Ideals and oaths (2026-12-21, design)

How a player bonds a spren and grows into a Knight Radiant on Roshar. This fills in phase 6 of
`docs/plans/stormlight-archive.md` ("Spren and Surgebinding"). The bond, Ideals and oaths are built for the five orders below (see "As built"). The Windrunners are designed
first (nor, 2026-12-21), then the Dustbringers, Edgedancers, Truthwatchers and Lightweavers; the other orders follow the same frame and get their
own sections later.

> **Work in progress.** nor will change this design as play-testing goes. If nor says something that disagrees with
> this doc, trust nor over the doc and update it.

## As built (2026-12-22)
Package `radiant/`; every number, quest and line is data in `data/stormlight_archive/radiant/`. Defaults chosen while
building, all nor's to change:
- **Deeds.** The game watches what a player does for or to others and names it (`Deeds`). A deed counts once per person
  since the last Ideal. Ideals, lapses, amends, the spren's interest and standing all ask for deeds.
- **Trials.** On Roshar, about every ten minutes of play, someone who needs what the player's next Ideal is about appears
  24 to 48 blocks away (villagers and pillagers until Roshar has its own people), on ground the player can reach, never
  a roof. Stopping an attacker before its first blow counts as a defence. Feeding someone dying counts as saving them,
  not as company for the lonely, even if they are alone.
- **Plate comes off** at a death or a logout; call it again.
- **First Ideal quest**, the same for all five orders: save someone dying by giving up your own food.
- **Second to Fifth**: Windrunners as designed. Dustbringers: spare a beaten foe; put back blocks broken near homes; defend
  someone with no other harm done; let go of your Stormlight in a losing fight. Edgedancers: feed two lonely people; hear
  three people out; stay with someone past saving; give away your last meal. Truthwatchers: hear a victim; pass it on;
  stay with someone past saving; face someone you hurt (or protect one who hurt you). Lightweavers: own up to a recorded
  failure each time.
- **Words.** The game text uses its own wording for every Ideal, including the First, not the books'. Say them in chat or
  on the oath screen (O). The Blade and Plate are called the Oathblade and Oathplate in game and have their own design.
- **Edgedancers' unlocks**: both Surges at the Second, then the shared ladder (Blade, Plate, the Fifth Ideal rule).
- **Lapses**: every 2 strain dims one Ideal; amends count once the player talks with the spren.
- **Way back after a betrayal**: walk ten minutes in Shadesmar with the dead Blade in hand, protect an enemy, stay with
  someone past saving, then lay the Blade down in Shadesmar for good. Standing then rises from -1000 to -150.
- **The spren** is there from the courting on, and becomes the deadeye when betrayed: `roshar-spren.md`.
- **Rebonding** needs four times the interest for each spren killed.
- Not built: Skybreakers writing their own code (the order isn't designed), siding with Odium as a betrayal (nothing to
  side with yet), squires fighting.

## The rules for every order
- **A bond is a spren, not a class.** The player meets a spren of one order and earns its interest before any oath.
  The spren is a companion entity (Syl-sized, follows the player, talks), and the bond lives in the player's saved data
  (Codec with a `dataVersion`).
- **Five Ideals per order.** The First Ideal is the same for all ten orders: *"Life before death. Strength before
  weakness. Journey before destination."* The Second to Fifth are the order's own.
- **Ideals are earned by moral quests, never XP.** Each Ideal opens when the player does the thing the words are about,
  in a situation the world sets up, and then speaks the words. No grinding kills or Stormlight use unlocks one. The
  quests are conditions in the API's `condition` registry, so FTB Quests and the story engine can show and track them.
- **Every number and list is data**: `data/stormlight_archive/radiant/orders/<order>.json` (Surges, spren, Ideals,
  what each unlocks, lapse rules, amends), reloadable. A pack maker can move an unlock to another Ideal without Java.
- **Build once, use twice** (nor, 2026-12-21). Each Surge is one shared system, built once. Two orders that share a
  Surge both call the same code; what differs is a per-order tier or modifier layer on top (strength, cost, range,
  extra effects), set in the order's data, never a second copy of the Surge. The same goes for everything else orders
  have in common: the Stormlight bar, the spren companion, the living Blade and Plate, squires, Ideal quests, lapses and
  betrayal are each one system with per-order settings. Share as much as possible.
- **Book first, game second.** Where the game moves something from where the books put it, this doc says so.

## The ten orders and their Surges
Each order uses two of the ten Surges; neighbours share one, so the orders form a ring.

| Order | Spren | Surges |
|---|---|---|
| Windrunners | honorspren | Adhesion, Gravitation |
| Skybreakers | highspren | Gravitation, Division |
| Dustbringers | ashspren | Division, Abrasion |
| Edgedancers | cultivationspren | Abrasion, Progression |
| Truthwatchers | mistspren | Progression, Illumination |
| Lightweavers | cryptics | Illumination, Transformation |
| Elsecallers | inkspren | Transformation, Transportation |
| Willshapers | Reachers | Transportation, Cohesion |
| Stonewards | peakspren | Cohesion, Tension |
| Bondsmiths | the Stormfather, Nightwatcher, Sibling | Tension, Adhesion |

Bondsmiths are capped at three in the world, one per great spren; the game keeps that cap per world.

## Surges: one system each, layered per order
Each Surge below is the shared base; the order rows are the layers on top. Surges not listed are not designed yet.

**Adhesion** (Windrunners, Bondsmiths). Base: coat a block or surface in Stormlight so what touches it sticks (the Full
Lashing). nor: an enemy that steps on a coated block is stuck there until the Stormlight runs out, and it must not hold
everything (a chasmfiend can't be stuck fast). Proposal, not yet agreed: a strength rating per mob in data. Small mobs
are stuck; medium ones are slowed; big ones (chasmfiends, greatshells) rip free with a stagger; bosses break free, and
faster each time they're caught.
- Windrunners: the base, unlocked at the Second Ideal. Bondsmiths: layer to design.

**Gravitation** (Windrunners, Skybreakers). Base: Lashings. Basic changes which way gravity pulls on you (fall sideways
or up: flight and wall-running); Reverse makes things pull toward a point (deflect arrows, draw a foe in).
- Windrunners: the base, unlocked at the Second Ideal. Skybreakers: layer to design.

**Abrasion** (Dustbringers, Edgedancers). Base: friction control. Movement like an elytra, but on the ground: the player
slides fluidly over any surface, keeps their momentum, speeds up on slopes, carves turns and launches off ramps. It
can make the ground frictionless for others, so enemies slip and fall. Sliding drains Stormlight steadily but cheaply;
a boost, or freezing the ground under enemies, costs more.
- Dustbringers and Edgedancers both use the base slide. Edgedancers' layer is graceful movement (proposed, not
  confirmed: cheaper, smoother, weaving through crowds); Dustbringers' layer is to design.

**Division** (Dustbringers, Skybreakers). Base: unmaking. Melts matter apart, quickly.
- Blocks broken by Division are destroyed fast and drop nothing.
- It smelts by touch: ore into ingots, wood into charcoal, like a furnace in the hand.
- Breaking armour needs creatures with real layered armour and weak points. The chasmfiend's carapace and per-part
  hitboxes are being built in the chasmfiend work (PRs 269 and 278; `docs/plans/roshar-fauna.md`); Division hooks
  into those, so a Dustbringer can burn through a plate or a limb rather than lower a health number.
- Candidates (suggested, not chosen by nor): collapsing a floor under enemies, a burning trail behind a slide,
  breaching doors and walls, clearing land for building.
- Dustbringers: control grows with the Ideals (scorching risk at the Second, precise at the Fourth, see below).
  Skybreakers: layer to design.

**Progression** (Edgedancers, Truthwatchers). Base: growth and healing, one system.
- Edgedancers: quick field healing on the move (nor agreed the split, 2026-12-21). Proposed, not confirmed: vines that
  entangle enemies, and crops that grow fast.
- Truthwatchers: the same healing at a deeper tier: slower and stronger, it cures lasting injuries, poison and curses,
  and can reach the soul.

**Illumination** (Truthwatchers, Lightweavers). Base: light shaped by will.
- Truthwatchers: tuned toward seeing. Reveals invisible enemies, hidden loot, weak points (the same part hitboxes
  Division uses) and illusions, including a Lightweaver's.
- Lightweavers: an illusion tier: disguises, decoys and fake walls. Disguises reuse race selection (below).

**Transformation** (Lightweavers, Elsecallers). Base: Soulcasting, one system. It builds on the gem and Essence table
and the Soulcaster fabrial already planned in `docs/plans/stormlight-archive.md` (Soulcasting): a Radiant casts
without the fabrial, with their spren's help, but the same rules and data apply.
- **The ten Essences**, each tied to a gem: Zephyr (sapphire) air, or removing blocks; Vapor (smokestone) smoke; Spark
  (ruby) fire; Lucentia (diamond) glass; Pulp (emerald) wood and plants; Blood (garnet) liquids; Tallow (zircon) oil and
  fuel; Foil (amethyst) metal; Talus (topaz) stone; Sinew (heliodor) flesh and food.
- **Targets**: most non-living blocks and items can be changed. Living mobs are off-limits or extremely resistant.
  Every target has a will (resistance) rating in data.
- **Persuasion** (nor): a base persuasion level, plus a familiarity bonus that grows each time you make the same
  material. That score makes a rhythm minigame easier at first. At a high enough Ideal, if the score beats the target's
  will, the cast succeeds at once and skips the minigame. Failure, or reaching too far, can backfire.
- **Economy** (nor): casting into a more valuable material costs exponentially more Stormlight per value tier, so most
  upgrades are out of reach and some take your whole bar. Sideways or downward casts stay cheap. Candidates only (not
  chosen): requiring inputs of equal value, and results that are hollow or can't be smelted.
- Lightweavers and Elsecallers: their layers on the base are to design.

### Shared systems the Surges reuse
- **Race disguise** (nor): LOTR already has race selection that changes the player's model (`lotr/.../client/
  RacePlayers`, `RaceSkins`, `colonist/RaceDef`). By the shared-systems rule it moves into `api`; Lightweaver illusions
  then use it to make the player look like another race, possibly only races they have discovered. Height can change
  too: in the books an illusion only lies over your real body, so this is a deliberate gameplay departure.
- **Scrying** (nor's idea): reuse the Palantír seeing system (`docs/plans/palantiri.md`, code in
  `lotr/.../palantir/`) with a Truthwatcher tier: costs Stormlight instead of needing a stone, the images are hazier and
  dreamlike, and higher Ideals sharpen them and reach further. Since `stormlight_archive` can't depend on `lotr`, the
  seeing core (gaze, vague and clear views) moves into `api` and both mods layer on it.
- **Storm foresight** (nor chose this as the Truthwatchers' "seeing the future"): a vision of the coming highstorm read
  from the API's deterministic weather model: the stormwall approaching, how far off it is and how strong it will be.
  Higher Ideals see further ahead. Not chosen: mob-intent previews, path previews, quest foreshadowing.

## Windrunners (first order designed)
Honorspren; Adhesion and Gravitation. Their theme is protection.

| Ideal | Words (paraphrased where unsure) | Moral quest | Unlocks |
|---|---|---|---|
| 1 | Life before death, strength before weakness, journey before destination | Keep a dying stranger alive at a cost to yourself (give up food, shelter or loot to do it) | Breathe in Stormlight from spheres: heal over time, more stamina, no hunger drain while glowing; the Stormlight bar |
| 2 | "I will protect those who cannot protect themselves" | Defend a helpless NPC (a bridge crew, a caravan, a village) through a fight you could walk away from | **Lashings**: Basic (change your own gravity: fall sideways or up, i.e. flight and wall-running), Full (stick a mob or object to a surface), Reverse (things pull toward a point: deflect arrows, draw a foe in) |
| 3 | "I will protect even those I hate, so long as it is right" | Protect an enemy: someone the player has fought or who wronged them, when letting them die would be easy | **Living Shardblade**: the spren becomes a weapon that changes shape at will (sword, spear, shield, hammer); **squires**: NPC companions or other players who draw Stormlight and use lesser Lashings while near the Radiant |
| 4 | "I accept that there will be those I cannot protect" | Fail to save someone despite trying, and carry on rather than give up (a scripted loss the player can't prevent) | **Living Shardplate**, made of windspren, forms round the player when summoned; regrows cracked sections from Stormlight |
| 5 | Kaladin's Ideal in *Wind and Truth*: protecting himself too, so he can keep protecting others | Stop and look after yourself: walk away from a fight you can't win, rest, let others carry the load | **The Fifth Ideal rule** (below): the spren stops policing so strictly |

Adhesion and Gravitation: see Surges above.

Canon notes:
- In the books Kaladin uses Lashings before he says the Second Ideal; the game holds them to the Second so the First
  has a clear reward of its own.
- Plate at the Fourth Ideal is book-accurate (end of *Rhythm of War*). nor asked whether it was the Fifth; it isn't,
  and the game follows the books.
- Squires drew Stormlight once Kaladin had sworn the Third Ideal (*Oathbringer*).
- The Fifth Ideal's exact words should be checked against *Wind and Truth* (chapter 139) before they go in game text.

## Dustbringers (work in progress)
Ashspren; Division and Abrasion. Their theme is control of a destructive power. The Ideals below were agreed with nor
on 2026-12-21 as a work in progress (nor's later word overrides them). The wording is the game's own, not the books'.

| Ideal | Words | Unlocks |
|---|---|---|
| 1 | The shared First Ideal | Breathe in Stormlight |
| 2 | "I will master the power I hold" | Abrasion and basic Division, with a real risk of scorching yourself and what's near you if you lose control |
| 3 | "I will answer for what I destroy" | Shardblade and better control; its quest is to repair the harm you caused |
| 4 | "I will destroy only what must be destroyed" | Shardplate and precise Division (burn away one plate or one block cleanly) |
| 5 | "I will be the master of my own ending" | The overheating risk almost goes away (the Fifth Ideal rule) |

The moral quests for the Second, Fourth and Fifth Ideals are still to be written.

Division and Abrasion: see Surges above.

## Edgedancers (work in progress)
Cultivationspren; Abrasion and Progression. Their theme is remembering and listening to the overlooked.

| Ideal | Words | Unlocks |
|---|---|---|
| 1 | The shared First Ideal | Breathe in Stormlight |
| 2 | "I will remember those who have been forgotten" (books) | To design |
| 3 | "I will listen to those who have been ignored" (books) | To design |
| 4 | Not revealed in the books; the game's own, to write | To design |
| 5 | Not revealed in the books; the game's own, to write | The Fifth Ideal rule |

Abrasion (shared slide) and Progression (field healing): see Surges above. Moral quests are still to be written.

## Truthwatchers (work in progress)
Mistspren; Progression and Illumination. Their theme is truth: finding it, sharing it, accepting it. The Ideals are the
game's own (the books don't give them), agreed with nor on 2026-12-21 as a work in progress.

| Ideal | Words | Unlocks |
|---|---|---|
| 1 | The shared First Ideal | Breathe in Stormlight |
| 2 | "I will seek the truth, even when it is hidden" | Basic Illumination sight, minor healing |
| 3 | "I will share the truth I find" | Shardblade, scrying, and what they reveal is shown to allies nearby |
| 4 | "I will accept truths I cannot change" | Shardplate, deep healing, sharper and longer-range scrying |
| 5 | "I will be the truth" | The Fifth Ideal rule, plus storm foresight |

Progression, Illumination, scrying and storm foresight: see Surges above. Moral quests are still to be written.

## Lightweavers (work in progress)
Cryptics; Illumination and Transformation. Lightweavers don't swear set Ideals: they progress by speaking truths about
themselves. Proposed, not objected to by nor: each step is a quest in which the player admits a past failure (one the
game recorded, such as a lapse, a death they caused or a quest they abandoned) to their cryptic. The same unlock ladder
as other orders (Stormlight, Surges, Blade, Plate, the Fifth Ideal rule) follows the truths spoken.

Illumination (illusions) and Transformation (Soulcasting): see Surges above.

## The Fifth Ideal rule (all orders)
Swearing the Fifth Ideal means the Radiant has become what the oaths describe, so the spren stops judging them to the
letter. Mechanically:
- Minor lapses (below) no longer dim the bond; only true betrayal still counts.
- The order's own restrictions loosen: each order's data lists which lapse rules the Fifth Ideal turns off or lets the
  player rewrite.
- **Skybreakers** write their own code: at the Fifth Ideal (the Ideal of Law, becoming law yourself) the player picks
  the rules the spren holds them to from a list of conditions, instead of following a set code.
- **Windrunners**: failing to protect someone, or putting their own wellbeing first, no longer weakens the bond.

## Breaking oaths: two tiers
1. **Lapse** (minor): acting against an Ideal already sworn, e.g. a Windrunner standing by while a helpless NPC is
   killed, or attacking a surrendered foe. The spren goes quiet and dim: Stormlight intake slows, then the highest
   unlocks go dark one Ideal at a time as lapses add up (Plate first, then Blade, then Lashings). Nothing is lost for
   good. **Amends** are a quest of their own (protect someone again, speak to the spren); powers return as the bond
   heals. This is Kaladin's slump in *Oathbringer*.
2. **Betrayal** (true): renouncing the oaths or a deliberate act the data marks as a betrayal (killing the spren's
   charge in cold blood, siding with Odium). The spren dies and becomes a **deadeye**, its eyes scratched out, as at the
   Recreance. The player keeps a **dead Shardblade**: it takes ten heartbeats to summon (a living Blade comes at once),
   it screams in the player's head when summoned, and in Shadesmar the deadeye follows whoever holds it. No more Surges
   from that order.
   - **Bonding again** (nor, 2026-12-21): possible, but slow. The deadeye stays with its dead Blade, and a new spren
     of any order takes much longer to win over than the first did.
   - **Alignment** (nor, 2026-12-21): betrayal is a huge alignment hit with every spren faction (all ten orders' spren
     and the other spren peoples of Shadesmar), and the hardest with the dead spren's own kind (honorspren, for a
     Windrunner). That one is set at once to a very high negative number, not lowered by steps, so it is a deep pit
     that only something dramatic climbs out of (a quest line of its own, not ordinary good deeds). The numbers, the
     factions hit and the way out are data in the order's file. Spren factions use the same alignment idea as LOTR's
     (a number per faction, read through API conditions); Roshar keeps its own factions and never depends on `lotr`.
     A minor lapse costs only a small hit with the bonded spren's kind.

## Built on
- `api` `condition`: the moral quests and lapse checks are condition types, so quests, the story engine and FTB
  Quests share them.
- Stormlight in spheres and highstorm refilling: `docs/plans/highstorm-gameplay.md`.
- Shadesmar (where deadeyes and living spren are seen as they are): `docs/plans/stormlight-archive.md`.
- Squires as companions could reuse Ring Realms' hired units later, as data only (`stormlight_archive` never depends on
  `ringrealms`).

## Next
- The Dustbringers' remaining moral quests; the Edgedancers' unlocks, quests and Fourth and Fifth Ideals; the
  Truthwatchers' quests; the Lightweavers' truths.
- Move the Palantír seeing core and race selection into `api`.
- The other five orders, each adding only its layer to the shared Surges.
- Design the spren factions and their alignment (who they are, what the numbers mean, the dramatic way back after a
  betrayal).
- A first slice when building: the spren companion, the First Ideal quest and Stormlight breathing, with a GameTest that
  speaking the First Ideal with the quest done grants the Stormlight bar and without it does nothing.
