# Rigs: procedural animation for big creatures

Read when touching the API's `rig/` (`RigDef`, `RigSkeleton`, `RigState`, `RigPose`, `Ik`, `RigVoxels`, `RigPart`,
`Rigs`, `RigDriver`, `RigHost`), `client/rig/RigRenderer`, a mob that uses them (LOTR's `npc/RiggedNpc`, the Stormlight
Archive's `entity/Chull`) or a `data/<ns>/rig/*.json` file. Proposal agreed with Aaron 2026-11-16:
https://claude.ai/artifact/SAvtwnRnAbBWj2ZwUMXNbX

## In the API (since 2026-12-05)
Moved from the LOTR port so every mod's big creatures share it (Aaron 2026-12-05). The logic that was in `RiggedNpc`
is `RigDriver`; a mob implements `RigHost` (its driver, which rig it uses now, a synced float state by name, who its
allies are) and forwards a handful of methods (the driver's class comment lists them: part ids, parts, tick,
dimensions, culling box, pushing, collisions). `Rigs` loads `data/<ns>/rig/*.json` for every mod and syncs it
(payload `ringbearer_api:rigs`); a mob finds its rig by id (`Rigs.byId`) or by type (`Rigs.forType`, LOTR's
`npc_types`). `RigRenderer` (API client) draws any `RigHost`; a mod's renderer calls `RigRenderer.draw` and falls back to
its own model when it returns false. LOTR's `RiggedNpc` is now a thin `RigHost` keeping its old method names, and the
rig unit test stays in LOTR (`lotr/src/test/.../api/rig/RigTest`, the rig's package) because it checks LOTR's rigs.
- Springs (2026-12-05): a chain's `wobble` (0..1) makes it a damped spring with momentum, overshooting and swinging
  back after a turn; `bounce` pitches it against the body's rise and fall (each heavy step, a landing). A heavy gait
  sinks the body a little onto each landing foot. Old rigs (no wobble or bounce) move as before.
- Used by: LOTR's spiders, mûmak, dragon, stone giant and Great Goblin; chulls over two blocks tall
  (`data/stormlight_archive/rig/chull.json`, written by `stormlight_archive/tools/chull.py`).
- Moving big creatures (pathfinding, crushing, the client steering along the path): `large-navigation.md`.

## How the legs walk (remade 2026-12-18 on published methods)
The old foot planner stepped whichever group lagged most, on the raw speed a tick. On the client a remote mob moves
in uneven hops between the server's position updates, so feet stepped on that noise, in no set order, and landed
anywhere ahead: big creatures looked wrong. It is now three published methods, written from their papers and talks
(no code copied, so no licence terms; credited here and in the classes):
- **Gait cycle**, David Rosen, "An Indie Approach to Procedural Animation" (GDC 2014,
  https://gdcvault.com/play/1020049/Animation-Bootcamp-An-Indie-Approach): one cycle (`RigState.phase`) driven by
  the distance walked, not time, so feet never slide; each leg lifts once a cycle as the cycle passes its phase
  (`legs[].phase`, default its group's turn: groups evenly spaced in number order) and stands for `gait.duty` of it.
  The stride is `step_distance / duty` (a standing foot travels one step distance under the body), longer when fast so
  a swing never takes under half `step_ticks`. Turning on the spot drives it by how fast the outer feet swing round.
  Standing still, feet left out of place shuffle back a group at a time (the old planner, kept for that); a foot
  knocked over 2.5 step distances out steps at once.
- **Foot placement**, Marc Raibert, "Legged Robots That Balance" (MIT Press, 1986): a foot lands half a stance ahead of
  its rest spot under the body as it will be (moving and turning), so each stance is centred on the rest spot. This
  replaces `lead` for walking (braced legs still use it).
- **Second-order dynamics**, t3ssel8r, "Giving Personality to Procedural Animations using Math" (2022,
  https://www.youtube.com/watch?v=KPoeNZZ6H4s), `rig/SecondOrder`: the body's height, pitch and roll follow the feet
  as a spring set by frequency (`body_frequency` Hz, default `body_spring` x 6), damping (`body_damping`, 0.75: a
  heavy body dips a little past and settles) and response (`body_response`, 0). The body's speed and turn rate are
  smoothed the same way before the gait reads them, which is what stops the client's hops reaching the feet.
- A swinging foot lifts before it moves across and plants after (toes clear ledges), rises to a higher step in the
  first half and keeps its height going down until the second half.
- New gait fields (all optional): `duty` (0 = 1 - min(0.5, 1 / (groups x overlap)), the old timing), `body_frequency`,
  `body_damping`, `body_response`; per leg `phase` (0..1). The mûmak walks at duty 0.7 (a lateral-sequence walk: its
  groups already number the legs in that order), the stone giant and Goblin King at 0.6 (both feet down a moment).
- Tests: `api/src/test/.../rig/GaitTest` (legs lift in phase order and a planted foot never moves; hopping motion gives
  the same steps as smooth; the stance is centred on the rest spot; the spring overshoots only when under-damped). The
  old planner fails the first three.

## How it fits
- A rig file `data/<ns>/rig/<name>.json` (`RigDef`, reloads with /reload, synced to clients by `Rigs.Sync` on join and
  reload) names the NPC types that use it (`npc_types`). `LotrNpc.spawn` and `bodyFor` make those types a
  `lotr_port:rigged_npc` (`RiggedNpc`, a `LotrNpc` with 32 reserved hitbox part ids); every other type stays
  `lotr_port:npc`. Structure templates still place `lotr_port:npc`, so their spiders are the old kind.
- Both sides tick `RigState` from the same inputs (position, body yaw, movement, walk speed): foot planner, body lift and
  tilt, chain lag. The server poses the skeleton (`RigPose`) only for hitboxes; the client poses it per frame with the
  partial tick and draws (`RigRenderer`), with IK only within 64 blocks. No feet are synced; the sides agree closely
  because they get the same inputs.
- Rig space: blocks, origin on the ground under the entity, y up, +z forward. Model pixel point (x, y, z) =
  (x/16, (24-y)/16, -z/16), which is exactly where Minecraft's living renderer draws a model point; rotations
  (deg, z-y-x) become `rotationZYX(-z, -y, x)`. Bone pivots are absolute (Blockbench), cube origins relative to their
  bone pivot (LOTR/Blockbench Java export), so LOTR's model JSON pieces paste in.
- Hitboxes: NeoForge multipart (`PartEntity`, like the Ender Dragon). `RigPart` forwards hits to `RiggedNpc.hurtPart`
  times the part's `damage`; `solid` parts can be stood on (the NPC ignores its own parts when moving).
- Footfalls: client `RigRenderer.footfall` (step sound of the ground block, dust and camera shake by `gait.heavy`);
  server stomp damage (`gait.stomp`) to smaller enemies under the foot.

## Rig file fields
`bones` (parent, pivot, rotation, cubes), `body` (root bone that tilts), `look` (bone that follows head yaw/pitch),
`legs` (upper, lower, `foot` tip at rest, `group` that steps together, `bend` for straight legs, `spread` = how far out
feet plant vs. the rest pose), `gait` (step distance/ticks/height, lead, reach up/down, max tilt, body spring, heavy,
stomp, `overlap`: how far through its step a group must be before the next starts; steps also get shorter at speed so
feet keep up), `sways`, `chains` (bones that lag behind turns), `parts`, `scale`, `scale_state` (NPC state multiplying
the size, e.g. `getSpiderScaleAmount`), `hide` (below).

## Walls, tilt and glow (2026-12-16, for Roshar's chasmfiend and skyeel)
- Braced legs: a leg with `"brace": true` plants on a wall beside the body when one is within `gait.brace` blocks of
  its hip (`RigDriver.wallDistance`), `brace_rise` up per block out; braced legs don't steer body height or tilt, and
  `brace_lift` raises (or, negative, sinks) the body by the share braced. `RigState.braced()` counts them.
- `gait.climb_tilt` (degrees, 0 = never): pitched up past it, every leg reaches ahead for the wall being climbed;
  rolled past it (2026-12-18, the chasmfiend's sideways climb), every leg reaches for the wall its belly faces (positive roll
  turns the belly to rig +x, the creature's left; negative to its right). The first version had this backwards, so
  the belly faced away from the wall; fixed the same day. Head-first climbs used to cast
  backwards (rig -z) and found no wall; fixed. Unit tests in `GaitTest`.
- `RigHost.rigTilt(partial)`: extra body pitch and roll in degrees (positive pitch lifts the nose), e.g. a flier
  banking or a climber on a wall.
- `RigHost.rigAutoHide()` false + `RigDriver.setHidden(bool)`: hide on cue instead of when idle. `hide.palette`: block
  ids picked by a hand-written cell's 4th number (1-based; 0 or none = `block`).
- `RigRenderer.draw(..., glow, ...)`: a second, full-bright pass with a glow texture (eyes). `glowStrength` (0 to 1)
  dims it, for a glow that comes and goes (a shalebuck's hem).

## Hiding as blocks (stone giants)
`hide`: `block` (default stone), `wake` (6), `settle` (100 ticks), `ticks` (40, the whole change), `drop` (model px
the body sinks), `pose` (bone -> extra rotation, degrees like a bone's), optional `blocks` (hand-written cells).
- Server (`RiggedNpc.hideTick`): no target within `wake` and not hurt for `settle` ticks -> snaps to the block centre
  and a quarter turn, state `rig_hidden` 1 (synced, saved). A near target or a hit sets it 0. Both sides step
  `hideNow` 0..1 by 1/`ticks` from that state; while it is above 0 the creature holds still (also while getting up).
- Pose (`RigPose`, `Body.hide` = eased share of the first `CROUCH` 0.8): sinks by `drop`, slerps bones to `pose`,
  fades look, sways and chain lag; the feet stay planted so IK kneels it.
- Blocks (`RigVoxels`, pure, cached per skeleton, also used server side for the hidden hitbox height): the boxes in the
  full hide pose on flat ground, 27 samples a cell, filled at 40%; each cell takes the `block` of the box most samples
  hit. Cells are in the drawing frame (feet on a block centre, quarter turn), so they land on the world grid.
- Client (`RigRenderer`): over the last 20% the blocks grow from 55% to full size inside the crouched body, then only
  the blocks draw (`drawVoxels`, `renderSingleBlock`). Dust when it settles or breaks out. Hidden: no part hitboxes,
  not pushable, entity box as tall as the pile.
- Boxes with `block` draw that block's texture tiled at real block size (`tiledCube`, block atlas, particle sprite), so
  the stone giant's body and its pile look the same; textured boxes (its eyes) still use the skin.

## Sitting (the Goblin King, 2026-12-02)
`seat`: `ticks` (the whole sit or rise), `drop` (model px the body sinks), `back` (model px the body moves back onto
the seat), `feet` (model px the feet move: x away from the middle, z forward when negative; zero keeps them planted),
`reach` (blocks under where it stands the feet look for the floor), `pose` (bone -> extra rotation seated) and `rise`
(bone -> extra rotation on the way, the lean forward a heavy body makes over its feet to get up or sit down).
- The creature stands on the floor in front of its seat, feet planted; its behaviour sets synced state `rig_seated` (and
  `rig_seat_yaw`, which way it faces sitting; `RiggedNpc.setSeated`). Both sides step `sitNow` 0..1 by 1/`ticks`;
  `Body.sit` is it, linear.
- Pose (`RigPose`), for sit t: the body goes back `back` x smooth((t-0.1)/0.7) and sinks `drop` x smooth((t-0.15)/0.85),
  bones slerp to `pose` by smooth(t) and to `rise` by `seatLean(t)` (a sine peaking at t 0.65, so getting up he leans
  over his feet before he lifts, and sitting down he lowers himself leaning, settling back at the end). The feet go to
  `RigState.seatFeet` spots (their home moved by `feet`, on the highest ground from just over the stand height down
  `reach`); with `feet` zero they stay put. IK bends the legs. While it sits or moves between it holds still facing
  `rig_seat_yaw` (its head still looks about), is not pushed and takes no knockback. A creature loaded seated is
  already sat down.
- The Goblin King (2026-12-02, reworked after Aaron's review: staff through the arm, half a belt, feet sliding):
  `back` 11, `drop` 9, `feet` 0; he stands 0.85 blocks in front of the seat block's middle (`throne_kings`
  `seat_forward`). The staff is its own bone in his right fist, turned back upright, the forearm held forward.
- JUnit `RigTest.goblinKingSitsOnHisSeat` (hips only go down, by `drop`, and back by `back`; feet stay planted on the
  floor; a lean half way).

## Stances (2026-12-21, Roshar's whitespine)
- `stances` in a rig file: named ways of standing. `lifted` lists legs (by `upper` bone) that stop walking and hold
  their foot at the leg's `tuck` point (model pixels, absolute at rest; without one a lifted leg tucks like a stump);
  `pose` turns bones on top of everything else, `move` shifts the body (model px); all ease in and out over `ticks`. `RigDriver.setStance(name)` (null:
  every leg walks) is synced and saved through the host's rig state. Lifted legs don't count for balance or steps.
- The whitespine walks upright on its two hind legs with its four forelimbs lifted (`upright`) and drops to all six
  (stance `six`, its body `move`d lower and pitched forward) to charge, climb or run.
- A frozen mob variant (`mob-variants.md`) stops the rig's clock: its pose holds and it doesn't move.

## Actions and flinches (fight moves, 2026-12-02)
- `actions` in a rig file: named keyframed moves (`ticks`, `keys` of `t` + `pose` degrees per bone + body `move` in
  px, `cues`, `lock`). Between keys the pose eases (smoothstep), so it rests on each key; repeat a key to hold it.
  Before the first key it blends in from nothing, after the last back to standing. The body `move` (y down) bends the
  knees, since the feet stay planted by the IK.
- Server code plays one with `RiggedNpc.playAction(name, yaw)`; synced state (`rig_action`, a counter
  `rig_action_n`, `rig_action_yaw`) starts it on both sides at the same tick. A locked action holds his facing.
- `cues`: a thud at a tick, with camera shake and dust at a point (where the staff hits the floor).
- A bone's `carry` (degrees, like a key's pose, 2026-12-20): how it is held while the creature goes about, on top of its
  rest rotation, eased out as an action begins (actions are posed from rest) and back in as it ends, and gone while it
  hides or sits. The chasmfiend carries its foreclaws up like a mantis's (`fauna.py` `Rig.carry` gives the carried
  directions; it writes the smallest turn from rest, no twist): claws' volume in rock on the noisy rough course fell
  from 5.4-5.8% to 1.6-2.5%, and on random trips from 5.3% to 2.8%.
- `flinch`: a hit on one of the rig's parts jerks that part's bone back (and `body_bone` a little), on top of
  anything else. `RiggedNpc.lastPartHit(within)` says which part was hit (a boss's weak spots).
- `RiggedNpc.bonePoint(bone, x, y, z)`: where a point of a bone is in the world now (the grab's hand).
- Legs lost (2026-12-20): gait `loss_shift` moves the body over the side that still has legs (rig blocks per leg of
  difference, eased 0.02 a tick), `loss_spread` moves the rest spots of a gap's neighbours toward it (a share of the
  way; without it the knees snapped three times as often after a cut), `loss_limp` drops the weak side by up to that
  many degrees a leg of difference as one of its legs swings (a sine over the step; 4 degrees doubled the knee snaps,
  1 is used). The chasmfiend's game-side list (`limp_roll`) still tilts the whole entity on top.
- Falling (2026-12-21): gait `fall_reach` (share of a leg's length) lets the feet go once the body has dropped
  further than `reach_down` and eases each toward a spot that far under its hip (over its searched ground spot, so not
  inside a cliff beside it; never below ground or a ledge it finds), falling with the body. On landing every free foot
  steps at once (0.6 of `step_ticks`), and `land_give` (share) of the fall speed, up to a block a tick, is pushed
  into the body's height spring, so it sinks onto its legs and rises. A step under way when it falls is given up.
  Following chains fall with the body. Plains.java `FALL=1` walks the chasmfiend off a 27-block cliff: knee snaps
  over the fall and walk after it 387 to 187, against more leg-through-rock (62 to 110 leg-frames of 3360).
- Climbing weight (2026-12-21): gait `climb_surge` (rig blocks per share of legs) moves the body along its forward
  (`surge`, `surgeDir`) by how many more of its legs are in the air than its recent average (at most 0.12 either way),
  through a slow, nearly critically damped spring (0.7 Hz, 0.9): it sags back down the wall while it reaches for holds
  and pulls itself up once they grip. The chasmfiend uses 4 (about a third of a block). A quicker, springier one
  (1.2 Hz, 0.55) looked livelier but added 15% knee snaps on random climbs; this one adds about 5%.
- Hitboxes along limbs (2026-12-20): a part box can't turn, so a slanted limb gets a stair of small boxes along it, all
  named for the limb they belong to (`fauna.py` `Rig.limb_boxes`; the Ender Dragon's way). The chasmfiend has 83: every
  leg's thigh (`thigh_N_side`) and shin (`legs_N_side`), each claw's upper arm, forearm and pincer. `ChasmfiendFight`
  counts a thigh's or upper arm's blows to the same limb. `Plains.java` `PARTFIT=1` prints how much of the drawn body
  the boxes cover and how much of each box is body: arms 51% to 97% covered, claws 71% to 97%, legs 48% to 92%.
- The goblin king's moves (`converter/rig_models.py`, `goblin_king_actions`) were posed by solving for where the
  hands and the staff should be (a scratch solver over the preview renderer); `RigTest` checks every named bone exists,
  poses stay finite and each move ends standing. The fight itself: `boss-fights.md`.

## Models
Spider is LOTR's model. Mûmak, stone giant, dragon and the Goblin King (`goblin_king`, NPC `great_goblin`) are our own (Aaron 2026-11-16, references only):
`converter/rig_models.py` writes their rig JSON and painted textures (`textures/entity/rig/<name>.png`). NPC types
`data/lotr_port/npc/{mumak,stone_giant,dragon}.json` are hand-written (not in `src/generated`); their `model` is only
a fallback when the rig is missing. Offline viewer (not in the repo; it also draws the crouch and the block pile): dump posed boxes from RigState/RigPose and draw
side/iso/top views, rest/walking/slope.

## Tests
`RigTest` (JUnit, no game): IK lengths/reach, rest pose = model, walking steps in turns and keeps up, slope tilt, chain
lag, and every shipped rig file parses and walks without NaNs. They also run outside Gradle with JOML + DFU jars.

## Status
- 2026-11-16: core, spider rig (LOTR's spider model, legs split at the knee); mûmak, stone giant (hides as stone),
  dragon (walks only). Stone giant remodelled after Aaron's film reference (stone block textures, pile =
  its own shape, crouch transition), 2026-11-16. Compiled on the PC, RigTest green; not yet seen in game. No natural spawns yet (`/lotr npc spawn`).
- 2026-12-02: the Goblin King (Aaron's film references: huge, pale, a goitre, a crown of bone spikes, a horned
  skull staff), scale 1.1, about 4.7 blocks to the top of his head; sits on his throne (`seat`). Not yet seen in game
  when written: the screenshot script `devscripts/goblin_king.txt` shows him.
- 2026-12-18: legs walk on a gait cycle with Raibert foot placement and a second-order body spring (above); LOTR's
  rigged NPCs move with the large navigation and steering. Unit-tested; not yet seen in game.
- Not yet: wall climbing for spiders (legs keep looking for ground below), FABRIK for 3+ bone legs, riding seats,
  players carried on solid parts, dragon flight, spawn lists for the new creatures.

- Footholds (2026-12-18, nor: "legs are choppy and seem like they slip off the wall, flickering between the ground and
  wall"): a foot's hold (wall or floor) is kept while it is planted and while it swings, and only changes when a new
  step starts; a foot on a wall keeps it to 1.3x the reach that found it. A planted foot whose wall is gone steps off.
  Before, the hold was chosen every tick and a foot at the edge of its reach jumped between wall and floor (44 switches
  on a 70-block chasm walk, several mid-step jumps of 4-5 blocks; now only the first bracing). Short falls no longer
  snap every foot under the body. Measured with `api/tools/rig_course/Flicker.java`.
- Ledge drops and the tail (2026-12-18): a fall's first ticks count as a jump to absorb (up to the legs' reach), and
  the chains' bounce input is clamped, so a 1-block drop swings the tail a few degrees, not -62 then +31
  (`api/tools/rig_course/Tail.java`).
- Stable legs for gameplay (2026-12-18, nor: "the limbs still look a little glitchy ... research how to make it
  stable"), after Sumo Digital's Spyder (UE tech blog: feet traced from the body's frame, surface kept while still,
  traces that change between frames flick legs), PhilS94's wall-walking spider (targets anchored in the body's frame,
  then cast onto the surface) and Ubisoft's GDC 2016 foot IK talk (predict, don't react):
  - Feet are drawn between last tick's place and this tick's (`LegState.prev`), as Minecraft draws entities. Drawing
    a step a tick ahead along its curve made the foot rock back and forth whenever its landing spot moved, and froze
    it mid-air while the body fell (steps under way now go on in the air).
  - A step's landing spot moves at most as fast as the body carries it plus 0.12 step lengths a tick; a trace that
    jumps (a block edge) no longer drags the foot mid-swing.
  - Lift-off and landing use sin squared, so a foot leaves and meets its hold with no speed. A foot on a wall lifts
    away from the rock (and a little up), not up along it, and goes up or down the wall with the step.
  - Wall feet (`climb`) are cast from where the rest foot lies in the tilted body, about the tilt centre as
    `RigPose` tilts it, not from under the hip; a foot straight under the hip lay along the knee's pole and the
    knee flipped. `RigPose.steadyPole` keeps the knee on the side it bent last when the pole and leg line up.
  - Measured with `Plains.java` `METRICS=1` (knee or foot jumps and changes of speed per drawn frame): the head-first
    climb went from 3030 knee and 749 foot snaps to about 170 and 100.
- Neck and tail keep out of the rock (2026-12-18, nor: "its head goes into the wall then ... its tail clips through
  the ground, can you make it actually bend its neck and tail"):
  - Chain `clear` (blocks at scale 1, 0 = off): joint by joint from the body out, the chain bends (up or down, or
    aside) by the smallest angle that takes the next joint and the segment's middle out of the rock and `clear` over
    it, on top of its droop, bounce and lag; eased 0.2 rad a tick, at most 1.3 rad a joint
    (`RigState.keepClear`, drawn by `RigPose` as `chainClear`/`chainClearYaw`). Climbing it tries up or down first,
    level aside first (a tail curled over its back looked like a scorpion's). No bend helps: it stays straight.
  - Gait `wall_gap` (rig blocks, 0 = off): climbing (from a third of `climb_tilt`), the body is held off the wall so
    its spine (the tilt centre and the joints of chains with `clear`) keeps that far from the rock
    (`RigState.standoff`, eased); the mob's box is only its core, so a pitched body sank into the wall.
  - `RigSkeleton.front`/`RigDriver.frontReach()`: how far its head reaches ahead, so a climber stops its head, not
    its middle, short of the wall before it rears.
  - `Plains.java METRICS=1` counts frames with the head or tail inside a block: the head-first climb went from 340
    and 212 to 0 and about 85 (the tail lying on the chasm floor behind it, and through the far wall of a chasm
    narrower than the creature is long).
- Bodies that bend round a chasm's curves (2026-12-18, nor: "curves its whole body to fit around curves in the
  chasm"): chain `follow` (0 to 1) lays the chain along the path its root took, follow the leader: each joint keeps
  its length from the one before, pulled toward where it was last tick (the distance constraint of FABRIK's
  backward pass, the same idea as Rain World's chained body chunks and the usual snake and centipede rigs), level in
  the body's frame, at most 0.7 rad a joint; that share replaces the chain's lag (`RigState.follow`). It lets go as
  the body tilts to climb. Legs whose bone hangs from a following chain plant their rest spot turned with their
  segment (`RigState.bend`), so the chasmfiend's back four leg pairs walk round the bend with its midbody. A neck
  with `drag` below 0 leads into a turn. The old lag swung the tail outward on a turn (-0.37 rad at the bend); now it
  curves inward along the path (+0.32), and the tail no longer touches the bend's walls (11 frames to 0).
  `Plains.java ROUTE=curve` films it in a bending chasm (patch `plains/Carve` at 11160, 11120, 140 x 180).
- A bending front, cliff tops and head-first descents (2026-12-18, nor: "add in a joint", "bend around the tops of
  cliffs better", "face-first down a slope/cliff", "handle overhangs"): a front chain's lag points it the way the
  body turns when its `drag` is above 0 (it mirrors a following tail on the arc; below 0 swings it outward). Chain
  `hug` (blocks, with `clear`) bends a chain back down when the ground falls away more than that under a joint, to
  its rest height (a front curling over a cliff's top; climbing, only once over the wall's lip). Legs on any chain
  bone plant their rest spot turned with it, yaw and pitch. Climbing nose down (`rigTilt` pitch below 0) the wall is
  behind, where the belly faces. `wall_gap` holds off the spine only (chains rooted on the midline), not the arms.
  `Plains.java` films the descent into the long chasm, in under its overhang.
- Any way up, and a body that flexes (2026-12-18, nor: "climb upside down and sideways too", "walk on a bumpy wall
  with slopes and large steps", "more joints to make the Chasmfiend flex more"): feet cast along the belly in 3D
  (`Ground.ray`, default steps `height`), so they hold a ceiling, a slope or a wall at any angle; upside down with no
  rock in reach they hang. A level-ish belly (|y| < 0.5) casts level, as before. `standoffDir` keeps its y so the body
  holds off a ceiling. Chain `conform` (0 to 1): the chain bends, up or down, so each next joint sits at its rest
  height off the nearest rock under it (rays fanned round the belly, so it curls round an edge too), searched up to
  0.78 rad a joint and scaled by `conform`; rock more than 2 blocks a scale past that is left alone. Upside down a
  `hug` chain curls up to the roof the same way. The chasmfiend's spine got a `hindbody` joint (legs 6 and 7 hang
  from it) and its main chain (midbody to telson) has `conform` 0.9. `GaitTest.upsideDownTheFeetHoldTheCeiling`.
- Smoother bends and a head that keeps out of the rock (2026-12-18, nor: "the head is phasing into blocks", "very
  jerky on bumps when it really should just slither over smoothly"): chain bends (`clear`, `conform`, `hug`) now
  ease toward what they want on a critically damped spring (`CLEAR_K`, `CLEAR_D`, at most `CLEAR_ACCEL` change and
  `CLEAR_RATE` a tick), except a joint in the rock, which still bends out at the full rate. A chain's tip is no
  longer taken from a leg or another chain hanging off its last bone: the chasmfiend's neck was testing a point at
  its front feet, so its jaws went into the ground; the last segment is also tested half again past its tip, and a
  tip off the midline is tested on both sides (two jaws). On the rough course: jaws in rock 211 to 83 frames, tail
  jolts (a tail point's speed changing by over 0.12 blocks a frame, `Surface.java` metrics) 652 to 195. A look-ahead
  for necks was tried and dropped (it made the head clip more in turns).
- A front that sees what is coming and wraps round corners (2026-12-18, nor: "the spine needs to curve back in
  preparation to climbing or walking over bumps and it needs to curl forward ... when it reaches the top", "the
  frontmost joint bends 90 degrees and yet the 2nd joint doesn't bend at all"; method after Cymaera's procedural
  spider, github.com/TheCymaera/minecraft-spider, which plans from where the feet and body will be): a chain's
  `anticipate` (blocks at scale 1) tests its joints that far ahead along the body while it walks. Rock rising there
  rears it back (eased, as long as it stays clear where it is now); a top falling away there starts the `hug` curl.
  A `hug` chain's bend is then shared evenly over its joints (or half way to that) wherever that keeps them all out
  of the rock, so the forebody and head bend round an edge together. The chasmfiend uses `anticipate` 1.5. Its
  legs are fanned (knees and feet spread along the body) and its stride is 0.75 in 8 ticks (was 1.0 in 10): legs
  passing within 0.25 blocks a scale of each other (`Surface.java` "legs crossing") fell from 1122 to 761 frames on
  the rough course, jaws in rock 83 to 76. Shorter strides still cut crossings (0.6: 604) but doubled knee snaps.
- Ledges without spasms, and legs that ripple (2026-12-18, nor: "the legs glitch out and spasm when they transition
  from horizontal to vertical. study how limbs actually pull themselves up around ledges"). The spasm was a reset: a
  foot more than six step distances from its new hold was teleported there, and turning onto a wall or over a top
  moved the holds that far, so feet jumped metres up the cliff and back in a tick. Now only a body that itself jumped
  (spawned, teleported) or is in the air resets its feet; otherwise the foot steps there, slower the further it goes.
  A step from one surface to another lifts away from both (the middle of the two holds' normals) and arcs higher with
  its length, so it reaches round the edge instead of cutting through the corner (after Sumo Digital's Spyder, which
  warps each step onto both surfaces). Feet moving over a block in a frame on the rough course: 237 to about 45.
  Gait `neighbour_wait` (steps, 0 = off) holds a due leg while the leg in front of or behind it on its side is in
  the air (Cymaera's rule); it cut the chasmfiend's crossings only a little (761 to 711), because its neighbours
  alternated, so instead its legs now ripple from back to front (leg `phase`, 0.08 a leg, the sides half a cycle
  apart) and neighbours move nearly together: 761 to 590. The rule and the ripple fight each other, so it uses
  only the ripple.
- Hugging the wall (2026-12-18, nor: the legs stuck straight out at the rock "like comb teeth" with the body a leg's
  length off it): gait `wall_splay` (feet out to the side, times the rest spot's), `wall_hip` (each foot's hold
  sought that high off the body's plane, times the hip's height) and `wall_fan` (feet fanned along the body from the
  tilt centre: front ones up the wall, back ones below), all 1 = as on the ground. Once fully on the wall (tilt at
  least twice `climb_tilt`) `wall_gap` counts only the roots of the spine's chains: the neck and tail bend clear of
  the ledges themselves, and holding the whole body off for every bump left it hanging off the rock. The chasmfiend:
  gap 0.5, splay 1.2, hip 0.6, fan 1.5 (`Plains.java WALLLOG=1` prints the legs' stretch and the spine's gap).
- Over the top of a wall (2026-12-18, nor: "it needs to gradually go over the top edge rather than looking like its
  falling over"): the climber's pitch is the slope from its back feet to its front feet as they follow the rock
  round the edge (`Chasmfiend.overTop`, `Plains.overTop`), so it bends over a little at a time; its middle keeps its
  height off the rock along the way.
- Severed limbs (2026-12-18): `RigDriver.sever(bone)` cuts a bone and all that hangs from it (synced through the
  host's rig state, `MAX_CUTS` slots): not drawn, its parts' boxes gone; a leg that loses its upper or lower bone
  stops walking, its stump held tucked under the hip, and the others carry the body (`RigState.cut`, `legLost`).
  `severed`, `severedBones` (for saving), `mendAll`.
- The refinement cycle (2026-12-19, nor: "Use the audit to go into a refinement cycle where you fix, check, fix until
  it comes out flawless"). Each fix was measured on the rough course (`Surface.java`), the chasm course
  (`Plains.java`) and 30 random trips (`Roam.java`) before it was kept; several that didn't help were dropped.
  - Feet out of the rock: `Ground.solid(x, y, z)` (default false; `RigDriver` asks the block's collision shape) lets
    the rig tell a foot inside the rock from one on its face. Wall holds found inside it step back toward the hip
    until on the face, a climbing cast that starts in the rock starts further back, floor spots skip surfaces buried
    under rock (`open`), and a rest spot inside a cliff is drawn toward the body until it is on open ground.
  - Room for the leg: no foot spot nearer its hip than `MIN_SPREAD` (half the leg); a wall hold that close slides
    along the face. A step's arc is lowered, once for the whole step, where it would fold the leg against its hip
    (`MIN_SWING`). These hips are the tilted body's (`bodyM`): on a wall the unturned hip was nowhere near.
  - Knees: soft IK past 96% of the leg's reach (`Ik.SOFT`), a knee's side turns at most 12 degrees a pose
    (`RigPose.KNEE_TURN`), and a folded leg keeps the side it had.
  - Steps longer than the stride (catching up) take longer in proportion, up to twice.
  - Feet on the right sides: a body pitched and rolled 180 (upright again after going over a roof's edge) had its
    floor spots worked out unturned, ahead of it and on the wrong sides; they now turn with the tilt, and a foot on
    a rolled-over wall with no rock in reach hangs toward the rock rather than taking the floor spot.
  - Round edges: a wall foot whose cast runs past the rock's end casts back toward the body's middle for the rock's
    other face (`WRAP_DEPTH`, `WRAP_REACH`).
  - Spines see walls: a chain's rock test also asks `Ground.solid` (the column test found nothing inside a wall).
    The chasmfiend's tail `clear` is 0.6.
  - Tried and dropped: knees pushed apart by their neighbours (snaps tripled), feet bowing out while they swing,
    alternate spreads, a reversed ripple and shorter strides (none cut legs crossing), feet higher up a near wall.
  - Still open: neighbouring legs brush in 31% of frames over boulders; the side chasm narrower than the body folds
    its legs (knee jumps 451 there); `Plains.java KKV=1`, `SIDELOG=1`, `BRLOG=<shot>` and `CROSSLOG=1` print the
    detail.
- Clear footholds (2026-12-20, nor: "make the feet better at finding what blocks to go on, and create fallbacks that
  are realistic, there's no reason why a foot couldn't stay behind bracing"; and test on single-block noise, as real
  terrain has). `RigState.blocked(leg, foot)` solves the leg as it will be drawn (the body lifted, pitched, rolled and
  bent along its chain) and counts the points along the thigh and shin, about every half block, that are inside the
  rock: a few dozen block lookups, asked only when a step is planned and once a tick for each planted leg.
  - A step whose hold would put the leg through rock tries holds round it (`HOLD_RINGS`, `HOLD_SPOTS`) on the same
    face, never across under the body or within `HOLD_APART` of another foot, and takes the clear one with most room.
    The moved hold is found on the rock again each tick as its target moves, so it isn't left in the air.
  - No clear hold in reach: the foot stays where it is if that is clear and in reach, bracing the body, and looks
    again in `HOLD_RETRY` ticks; else it steps to the hold that goes least through the rock. A step that can't wait
    (its hold gone, or far behind) never stays.
  - A planted leg the body has carried into the rock steps to a clear hold.
  - A swing whose leg would pass through a stone lifts higher (`SWING_LIFTS`, checked at `SWING_CHECKS`), and takes
    longer for it (`SWING_SLOW`): in the same time the higher swing whipped the knee.
  - Measured (`Surface.java`, all four sizes, clean and with `NOISE=0.15`; `Roam.java`): legs through rock
    (`leg through rock`: any point of the leg in a block) fell 35 to 45% on the rough course at every size, with knee
    snaps about as before; on random trips 20 to 40% by phase. Still open: most of what is left is mid-swing; legs
    cross about 15% more often, and levelling out on random trips snaps knees more (2% to 8% of frames).
- Smooth on fine noise (2026-12-20, nor: "Its very jittery and oscillates way too much. We need smoothing"). Measured
  first: `Surface.java`/`Roam.java` print `wobble` (body bobs and sways turning back, short and to-and-fro steps,
  spine joints turning back at over half a degree a frame; `WOBSPLIT=1` splits the spine's by chain and by lag or
  clearance). The body barely bobbed; the spine flicked, its tail joints turning back about once a frame, mostly
  its rock clearance chasing each tick's answer, and the whips kicked by every footfall.
  - The bend each spine joint aims for eases toward each tick's answer (`AIM_EASE` 0.45); a joint in the rock, and
    every joint after it, takes its bend at once (easing a joint after one that jumped left it in the rock).
  - The chains' bounce takes the body's jolt smoothed over a few ticks (`BOUNCE_EASE`).
  - Tried and dropped: the rock smoothed over a "grain" for the spine (heights averaged over five points; it made
    the ancient's tail rear straight up crossing a ridge, for little gain), easing the body's height and tilt from
    its feet (more knee snaps, the tail in rock more), easing at 0.2 (the tail sank into rock more), straightening
    slower than bending (worse again).
  - Measured on single-block noise against the code before (grown, ancient): spine turn-backs 20% and 27% fewer,
    tail jerks 17% and 32% fewer; random trips 12 to 44% fewer turn-backs by phase, tail in rock about as before.
    Still open: knee snaps on noise (ancient about 550, grown 325 to 377) and the body's sway, which follows the
    tilt the crawler takes from the rock under it.
