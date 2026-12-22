# Roshar fauna, detail pass: axehounds, chasmfiends, skyeels, whitespines, shalebucks

Aaron, 2026-12-16: "a detail oriented fauna pass. Focus on detailed models with high quality animations and rigs. And
a complex AI behavior." Branch `claude/roshar-fauna` (off `claude/roshar-pass2-windblades`).

## How they are built
- **Rigs, not GeckoLib.** The pack has no GeckoLib, and the API already has a procedural rig (`api/docs/rigs.md`):
  two-bone IK legs planted on the real ground, the body tilting over them, damped-spring chains, idle and walking
  sways, keyframed actions with cues, flinches, part hitboxes, sitting and hiding as blocks. That beats keyframed
  walk cycles for big legged creatures on Roshar's broken ground, so all three are rigs. Added to the API for them:
  - `RigHost.rigTilt`: extra body pitch and roll from the mob (a skyeel nosing into a dive and banking).
  - Braced legs (`Leg.brace`, `Gait.brace`, `brace_rise`, `brace_lift`): a leg plants on a wall beside the body when
    one is in reach; a chasmfiend in a narrow chasm holds itself up between the walls. `Gait.climb_tilt`: pitched up
    past it (climbing a wall), every leg reaches ahead for the wall instead.
  - `RigHost.rigAutoHide` and `RigDriver.setHidden`: hiding on cue (the chasmfiend's chrysalis).
  - Hide `palette` (a cell's 4th number picks a block): the chrysalis sits on a foot of crem.
  - `RigRenderer.draw(..., glow, ...)`: a glow layer drawn full-bright (the chasmfiend's green eyes).
- **Models**: `stormlight_archive/tools/fauna.py` builds each rig from bones placed by their real rest position and
  facing; limbs run from joint to joint so IK lines up. Skins are painted per box face by role (carapace plate,
  scaled hide, joint, claw, fin membrane, eye...), muted palettes. Axehounds and skyeels use 32 model pixels a block
  (rig scale 0.5), twice a vanilla mob's skin density; the chasmfiend 8 a block (scale 2). No licensed mesh fits a box
  rig, so the models are our own, from the canon descriptions. Preview: `build/fauna-preview/`.
- **Numbers**: attributes in `creature/<name>.json` (startup), behaviour in `fauna/<name>.json` (reloads).

## Axehound
Canon (paraphrased from the Stormlight wiki): domesticated arthropods with dog-like traits; angular head, two
sensitive antennae, ear holes; six legs, running on four with the front two claws pulled in close to the body; a
scaly hide where carapace and skin fuse, smooth and more pliable than shell, barely shelled; up to a man's waist; lean
and sleek; intelligent, kept as pets, hunting and guard animals; trumpeting calls; wild ones larger,
hunting in clusters; they don't hold ground well and break into roving packs; tiny gemhearts.
Ours: four IK legs at a diagonal trot, the front claws folded like a mantis' and lashing out in a bite; springy
antennae and tail; trumpet, sniff, shake, eat, whine actions; lies down (the seat). A lean body with a tucked waist;
the shell is thin, flush and close to the hide's colour (canon: barely shelled). Coat variants: umber, slate, rust,
sand. Drops lean meat (mutton stands in) and, rarely, a tiny gemheart. Guesses: the tail; the coat colours. (The wiki
also says large ones weigh near a ton; that clashes with "waist-high and lean", so we don't size from it.)
- Wild packs: a leader (the biggest), members keep near it; roving; when hungry the leader trumpets and the pack
  hunts `#axehound_prey`, members circling to flank before they close; they eat at the kill. When half the pack is
  lost, or the leader, the rest break and scatter, then regroup under a new leader.
- Taming: feed `#axehound_food` (a pup takes it more readily than a wild adult). Tame: follow, sit, defend the owner,
  attack what the owner attacks; shift+use with an empty hand sets a guard post: it patrols there and trumpets an alarm
  (the intruder glows briefly) at any monster coming near, then fights it.
- Highstorms: it feels one coming long before people see it (`storm_sense_ticks`): restless, whining; then it goes to
  the best lee it can find (the same exposure rays as players) and lies down until the storm has passed; a tame one
  stays by its owner if the owner is sheltered.

## Chasmfiend
Canon: a greatshell of the Shattered Plains' chasms, up to fifty feet; long and narrow like a crayfish, a flattened
tail; carapace of dark violet ink; fourteen trunk-like legs, four horse-sized foreclaws in broad shoulders, a dozen
smaller legs by the mouth that hold its food; a twisted arrowhead face, uniform green eyes, barbed mandibles, deep
overlapping trumpeting; holds itself up on the chasm walls; eats carrion though built as a predator; climbs to a
wide plateau and pupates in a chrysalis like a huge oblong rockbud stuck down with something like crem, waiting for a
highstorm, very vulnerable then; schools of small glowing arrow-like spren round it; silver smoke-like spren leave its
body when it dies; violet ichor smelling of mould; a great emerald gemheart; gutted with a blade through the roof of its mouth; a
chrysalis about 15 ft high.
Ours: about 24 blocks nose to tail fan at scale 1. Sizes come in classes from `fauna/chasmfiend.json` `sizes`
(2026-12-18, nor: more sizes, some bigger than before): young 0.45-0.7, grown 0.85-1.1, elder 1.3-1.7, ancient 2.0-2.6
(rare; pupating can grow one up to `max_scale` 2.6). Health grows with its area, blows with its size. Its collision
box is its core between the legs (`core_width` 0.55, `core_height` 0.75 of the rig's), so an ancient's core (about
5.5 blocks) fits the narrowest chasm (8) while its legs brace on the walls; canon's "fifty feet" may mean height, which we
read as length (a guess); the chrysalis is 5 blocks high; 7 pairs of IK legs (the middle five pairs brace on walls in reach), 4
foreclaws, 6 pairs of feeding claws, 2 pairs of barbed mandibles, a twisted brow, green eyes with a faint sheen (the sheen is ours); actions trumpet,
slam, sweep, bite, feed, topple, hunker; 12 hitboxes (head, mouth x2.5, shell, back, abdomen, tail, claws, four leg
groups).
- Prowls the chasm floors; eats carrion (things that died in the chasms) and stops to feed on meat thrown before it,
  ignoring all but the nearest while it feeds; attacks what comes close: claw slam ahead, sweep to the side, bite at
  the head; trumpets when it starts a fight.
- Legs: damage to the leg hitboxes adds up; past a threshold it topples onto its belly for a few seconds, head low,
  and can't strike (Adolin's cuts); while it is down, hits to the mouth do triple damage (the killing blow through
  the mouth's roof). On death its violet ichor bursts out and silver smokespren rise.
- Pupation: a grown one, with a highstorm due, finds a climb near a wide plateau, climbs the wall, walks in and
  pupates (the rig hides as a chrysalis of blocks); armour drops; after the storm passes it emerges larger and goes
  back down. Killed in the chrysalis it still gives its gemheart. Guess: what comes out (canon never lets one finish).
- Climbing (2026-12-18, nor: "typically it would climb up a wall facing up the wall"): it climbs up chasm walls head
  first, facing the rock, pitched nose up (`climb_pitch`) with its belly and legs on the wall, and comes down head
  first (nor: "face-first down a slope/cliff"), nose down with its belly on the rock behind it, following the face in
  under an overhang, levelling out near the floor as far as keeps its jaws off it. (It used to come down tail first.) Rolled onto its side is only for crawling along a wall past a
  blocked floor. (A first version climbed sideways, crab-wise.) It stops with its head short of the wall, rears,
  then closes in; its neck and tail bend out of the rock and its body keeps off the wall (rig chain `clear`, gait
  `wall_gap`), so the head no longer goes into the wall nor the tail through the floor.
  On the wall it hugs the rock (nor: the legs stuck out "like comb teeth" with the body hanging off): its feet
  splay out and fan up and down the face with the knees up (gait `wall_splay`, `wall_hip`, `wall_fan`), and at the
  top it goes over the edge a little at a time (nor: "gradually go over the top edge rather than looking like its
  falling over"): its pitch is the slope from its back feet, still on the face, to its front feet on top
  (`over_feet`, `over_speed`).
- Round chasm bends (2026-12-18, nor: "curves its whole body to fit around curves in the chasm"): its midbody, back
  four leg pairs and tail follow the path its head took (rig chain `follow` 0.85), and its head leads into a turn.
- A front joint (2026-12-18, nor: "add in a joint, and make sure the arms use the same logic"): a fore-thorax bone,
  hinged between the first and second leg pairs, carries the head, the four foreclaws, the feeding claws and the
  first legs; it turns into a bend ahead of the body and curls over a cliff's top (chain `hug`). All four foreclaws
  share the arm chains and bend out of the rock. A `shoulders` hitbox on it (28 parts).
- The fight takes a team (2026-12-18, nor: "more terrifying than just one-hitting you ... real teamwork in the
  takedown, limb-by-limb health and the ability ... to lose limbs affecting how it walks and its ability to grab";
  `entity/fauna/ChasmfiendFight`, numbers in `fauna/chasmfiend.json`):
  - Each leg, great claw and lesser arm has its own health (`leg_health` 6%, `claw_health` 10%, `arm_health` 7% of
    its max health). Cut through, the limb comes off (the rig's `sever`): a leg stops walking, the rest carry it,
    each one lost slows it (`leg_loss_slow`) and it lists toward the side that lost more; past `climb_max_lost_legs`
    (3) it can't climb or crawl walls; `topple_lost_legs` (3) off one side topples it (mouth open to the killing
    blow). A lost great claw can't slam or grab, a lost lesser arm can't sweep. Limbs grow back in the chrysalis.
  - Its great claws seize whoever is in reach ahead (`grab_reach`): held up in the pincer, they can't step off;
    squeezed every second (`squeeze_share` of its attack), then after `hold_ticks` (5 s) carried to the jaws and bitten
    (`held_bite` x attack) and flung. Their own blows on the claw count `held_self_factor` (40%): it takes the others
    to hack at that claw (`grip_break`, a quarter of the claw's health, frees them), cut it off, or topple it.
  - No single blow kills a player outright (`max_hit_share`, 60% of their health): the grip and the jaws do.
  - GameTests `aChasmfiendLosesLimbsCutThrough`, `aChasmfiendsGripTakesATeamToBreak`.
- Climbing over (2026-12-18, nor: "if it can climb a wall it can climb over a bump"): it climbs straight over anything
  up to 5 blocks x its size (navigation `step` 5, base `step_height` 1): a grown one over 5, a young one 2.5, an
  ancient 13. GameTest `aChasmfiendClimbsStraightOverALowWall`.
- Hitboxes (2026-12-18): 27 parts, every leg, both claws and arms, head, mouth and each body segment, so a player
  beside any part of it can hit it (`RigDriver.MAX_PARTS` is 32 now). Any `legs_` part counts toward toppling.
- Wall crawling: when its path along a chasm floor can't reach where it is going (a rockfall, a ledge too high to
  climb over) and it has walked as far as the path goes, it crawls along the nearest wall beside it, sideways, over what
  blocks the floor and back down once a floor path reaches its goal (`crawl_*`; Life `CRAWL`). GameTest
  `aChasmfiendCrawlsAlongTheWallPastARockfall`; sizes: `chasmfiendsComeInManySizes`.
  Since 2026-12-18 (nor: "climb upside down and sideways too", "walk on a bumpy wall with slopes and large steps")
  the crawl's body follows the rock (`SurfaceWalker`): to the wall and up it head first, along it toward the goal
  sideways, over bumps and ledges, up big steps, under an overhang upside down and round its edge, then down head
  first. Its spine has another joint (`hindbody`) and flexes to the rock it crawls over (chain `conform`).
  Not yet: routes that plan a ceiling crossing on purpose (the planner's moves are walk, climb up, climb down).
- Spawns by its own rule (rare, out of sight on chasm floors of the Plains, one in a wide area), not by the biome lists.
- Highstorms: in the chasms it hunkers down, braced, until the storm (and the flood) passes.

## Skyeel
Canon: eel-like amphibious fliers of Roshar's coasts, 4 to 5 feet long (some 7), a fin pattern on sides and top; fly
on lighter-than-air gas in pouches under the wings, let it out to dive; take fish just under the surface, crabs and
rats on docks, in a rolling pounce; curl up to eat; then wriggle to a hole or hollow to refill the pouches (an hour or
two); clumsy on land; unafraid of people; trailed by tiny darting blue spren (sailors call them luckspren; the same
spren as round chasmfiends).
Ours: about 4.5 to 7 ft (rig scale 0.6 to 1.0); a 9-segment body swimming through the air (a travelling wave of sways), two-bone rippling wings with pouches
under them; actions dive (pouches emptied and drawn up), pounce, curl, chew, call; body pitch and roll from its flight.
- Soars over coasts and water; dives on `#skyeel_prey` and fish lying about (`#skyeel_prey_items`), venting its gas;
  rolling pounce; curls to eat; grounded, it wriggles to the nearest hollow and curls there until its pouches fill
  (`refill_ticks`, about an in-game hour), then lifts off. Not afraid of players.
- Highstorms: before one it comes down into a hollow out of the wind and stays curled till it passes (ours).
- Luckspren swarm round one in flight; only a few stay with it on the ground.
- Spawns over the coasts; the Purelake and Makabak are our guess (canon names no inland waters), at a lower weight.

## Whitespine (2026-12-21)
Aaron: whitespines on procedural physics like the chasmfiend's, with pack tactics, more aggressive and dangerous the
larger the pack, kept together roaming and in their dens; "a very mechanically in-depth whitespine system".
Canon (paraphrased): a reptilian beast as big as a horse, carapace over its back, stark white spines from the head
along a sinuous back; a square face, sharpened mandibles, two pairs of tusks on the upper jaw pointing down; two
powerful hind legs and four smaller forelimbs; tiny recessed eyes (good side vision, poor focus far off) and large
nasal cavities, so it hunts by smell. Dens of them attack travellers in Alethkar (Hearthstone); one can kill several
armed men; lighteyes hunt them for sport and prize the tusks, which break off in wounds (shards cut from Roshone's
leg). Captive, it lies still, eyes shut, and goes dormant in a crystal shell unless doused with water. Isaac
Stewart's brief: a landshark with spikes.
Ours (`tools/fauna.py` `whitespine()`, `entity/fauna/Whitespine`, every number in `fauna/whitespine.json`):
- **Body** (rebuilt 2026-12-21 after Aaron's reference painting and Shallan's sketch page; the references are not in
  the repo): it stands upright on two digitigrade hind legs (thigh forward to the knee, shin back, a long foot down to
  three big claws), the back held level; four smaller forelimbs with long curved claws hang forward. A long back of
  banded segments with small side spikes; tall ivory spines curving back (each a base and a tip bone), a crest on the
  head, biggest mid-back, dwindling down a long tail that curls up to a hooked, forked fin. A low square skull: brow
  ridges, tiny sunken eyes, big nasal cavities, mandibles, and four tusks curving down then back, the front pair much
  longer. Steel blue-grey with ivory spines and tusks. About 4.5 to 6 blocks nose to tail (rig scale 0.5 x mob scale
  0.75 to 1.0), its hitbox 2.2 wide and 2.8 tall with part hitboxes along it. Actions: sniff, bristle, roar, lunge,
  gore, snap, lash, eat, shake; a lying pose at the den. Sounds synthesised.
- **Stance**: upright by default (rig stance `upright`: the four forelimbs lifted to tuck points under the chest);
  down on all six (stance `six`: body 9 px lower, pitched forward) to charge (assault, or within `six_charge_range` of its target), flee, run (faster than
  `six_speed`), climb, swim, or below `six_low_health`; it stays down `six_hold_ticks` after.
- **Pack and den**: a group spawn shares one den and one leader (`DenGroup`); the strongest leads, and when it dies
  the strongest left takes over and roars; a lone one joins a pack near with room (`pack_max`).
- **Together**: the leader roams waypoint to waypoint round the den (`roam_radius`) and stops to wait while any are
  more than `straggle_distance` behind; the rest keep a column two abreast behind it and run to catch up. At night
  (not starving) they lie in a ring round the den, one standing watch by turns (`watch_ticks`), the sleepers' noses
  dulled (`asleep_factor`). A highstorm coming sends them to the den to huddle tails to the wind.
- **Senses** (`ScentTrails`): players leave marks every `scent_drop_ticks` (less crouching, less in rain, none in
  water) that fade over `scent_mark_ticks`; a mark carries further to a sniffer downwind of it and less upwind (the
  API's wind); the leader follows the freshest trail it can smell, nose down. Eyes see only `sight_range`. A hit on
  the snout bloodies it: no nose for `scent_blind_ticks`.
- **Daring**: the pack's strength (each one's health share x scale squared x tusks) over the target's threat (health,
  armour, weapon, players beside it; beasts count half), times the den near (1.6), hunger, night, a wounded target, a
  blow taken from it, a coming storm (0.6) and a bloodied snout. Bands: under 0.25 flee, then stalk, harass from 0.7,
  assault from 1.3. Against a player in iron with a sword one stalks, two or three harass, four attack; one alone
  harasses an unarmed player. A mood must hold 2 s before it changes; a pack that has lost half its number (or whose
  leader is badly hurt) routs to the den.
- **Tactics**: stalk = shadow at 11 blocks, bristling and rattling, a warning snap if crowded; harass = circle at 7,
  the leader sending in one at a time, the one most behind the target when its back is turned, which strikes and
  falls back; assault = the leader pins in front while the rest take places round it, then all close once the ring
  is made (or after 5 s). Strikes by where the target is: mandibles or tusks ahead, a leaping lunge from further out,
  the tail behind; from behind the target x1.5.
- **Tusks**: a gore or lunge that lands may break a tusk off into the wound (`TuskWound`: bleeding, deeper with each
  tusk; when it ends or milk clears it, the tusks drop out). The dead drop the tusks they still have.
- **Dormancy**: kept within `pen_radius` for `pen_ticks` (leashed counts double) it lies down, then the shell grows:
  the mob variant `stormlight_archive:crystal` (like the TARDIS mod's Cyber, any mob can wear it): a faceted crystal
  skin over its own, its pose frozen as it lay, no AI, armour from the variant's data, little damage gets through;
  rain, water or a water bucket clears the variant and it wakes hungry.
- Hungry, they hunt `#whitespine_prey` they can smell or see and eat meat lying about.
- Spawns: Alethkar (canon) weight 3, the Unclaimed Hills 2 and Natanatan 1 (our guess), dens of 1 to 4.
- Tests: `gametest/WhitespineTests` (one pack per den, daring by pack size, scent downwind, a blow brings the pack,
  roaming together, the den ring with a watcher, dormancy and water, tusks in wounds). Film: `devscripts/whitespine_shots.txt`.
- Canon review (separate agent, 2026-12-21): applied the head crest, horse size, more danger and less fleeing,
  Alethkar-weighted spawns, lying still before the shell. Left for later: dens near roads to prey on travellers
  (`Providers.road`), bones strewn at the den, lying in ambush by a carcass for the scavengers it draws, a sinuous
  back, a tusk shard item cut out by a surgeon.

## Shalebuck (2026-12-22)
Ours, not canon: a herd animal of the open hills, about two blocks tall, five overlapping bands of shell from a low
head to a high rump. Each band ends in a stepped scallop on both sides; a neighbour standing half a band further back
fills the gaps exactly, so a row of them locks. One herd has one mind (`entity/fauna/ShalebuckHerd`); `Shalebuck`
walks and locks as told; `ShalebuckMound` is the pure geometry; every number is in `fauna/shalebuck.json`.
- **Going about**: the herd grazes a while (two lookouts on its edges, the young in its middle), then walks on together
  24 to 56 blocks, keeping roughly one heading (wild ones never settle; whoever wants to tame one has to follow it).
  Everyone follows the leader's own footsteps, three abreast where there is room and in file where there isn't, and
  the leader waits for stragglers. In a narrow place (`edge_room`) they go one after another, whoever is ahead has the
  place ahead (`reorder`; otherwise one held up behind the rest and the rest wait for each other), and none is
  shouldered off a drop: those behind give way to those ahead. One caught on a corner sidesteps to where the way is
  open. One that can't follow (down a chasm) is left behind after `wait_ticks`. The herd closes up on its leader before
  it grazes again. Grazing ones crop rockbuds and shed a shell plate now and then: trail signs.
- **Fright**: in clear weather a wild herd runs from any player it notices (18 blocks), crouching or not, and every herd
  from `#shalebuck_fears`: a click of shells, every head up, then all together in a zigzag.
- **Shellmound**: `storm_lead_ticks` before a highstorm the grown ones find level ground, face east in one to three rows
  (the front kneeling lowest) and lock; the hems glow while the mound holds. Three or more make a calm behind the back
  row, 1 + 2n/3 wide and 1 + n/3 deep (3 locked: 3 x 2; 12: 9 x 5). Young run in there by themselves and huddle.
  Nothing of the storm reaches the calm (`Highstorms.exposure`), for players too. Out in the open the young, and grown
  ones with fewer than two others to lock with, are battered to death in seconds unless the land shelters them.
- **Players in a wild herd's calm**: only while it readies for a storm or is locked. Come from behind, crouched, on
  foot, no weapon in hand, and don't touch the young. Mistakes add wariness (it clicks once as a warning, then breaks
  and bolts); rockbud in hand halves it. Locked ones bear more.
- **Taming**: in the calm when the wall hits and still there when the storm ends counts one storm for the whole herd,
  not necessarily in a row; three tame it, to everyone, and its later young are born tame. A blow or a broken mound
  loses the count. Each storm lets players 3.5 blocks nearer in clear weather. A tame herd stays near where it was last
  led and follows only while someone holds `#shalebuck_food` (rockbud); it breeds on the same.
- **The glow** is a second layer drawn as eyes are, so shader packs light and bloom it themselves; its strength eases in
  as the shells lock (`RigRenderer.draw` with `glowStrength`).
- Drops its own meat (`raw_shalebuck`) and shell plates (no use yet). Spawns: Alethkar and the Unclaimed Hills weight 3,
  Jah Keved, Natanatan, Iri and Marat 2; one spawns and brings its herd (5 to 9 grown, 1 to 3 young).
- `/stormlight herd [tame | go <x y z>]`: how the nearest herd is, tame it, send it somewhere (points queue up).
- Tests: `gametest/ShalebuckTests`. Films and shots: `devscripts/shalebuck_course.txt` (an obstacle course),
  `devscripts/shalebuck_shots.txt`.
- **For colonies later (not built)**: herds as a colony's food, herders and guards against whitespines, dens that
  repopulate, nutrition. Hooks that exist: a herd's id and home (`home`, `setHome`), sending it (`drive`),
  `ShalebuckAlarmEvent`, meat as its own item, `#whitespine_prey`.

## Canon review (separate agents, 2026-12-16)
Applied: axehound plates and bulk cut back, waist tucked, muzzle shortened, loot (meat, rare tiny gemhearts); skyeels
no longer axehound prey; chasmfiend chrysalis lowered to canon's height, eye glow dimmed and marked as ours, ichor on
death, the mouth kill on a toppled fiend; skyeels resized to canon (they were all 7 ft or more), denser luckspren.
Left for later: a sitting pose for a tame axehound (sits on its haunches; ours lies down), play (fetch) and pit
fighting, a small quick breed against a big heavy one; the chasmfiend holding a carcass in its feeding legs and biting
it through; strikes on the chrysalis killing the pupa; plateau-run events; spawn weight near docks for skyeels.

## Not built yet
- Axehound breeds (Selay; a small quick breed like Scrak), riding or harness; whistles and commands beyond sit and
  guard; sitting on the haunches; fetch; fighting pits.
- Chasmfiend hunts with bridge crews and bait on plateaus as events; the Parshendi side; ecology of over-hunting.
- Skyeel nests and young; docks with crabs and rats (no such mobs yet).
- Shalebuck colony herding (above); a use for shell plates.
- Whitespine dens by roads, bones at dens, carcass ambushes, hunting parties of NPCs, young.
