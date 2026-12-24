# Changelog: Ring Bearer API

All notable changes to this mod. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[semantic versioning](https://semver.org/) and are tagged `api-v<version>` (see the root `CLAUDE.md`).

## [Unreleased]
First release (0.1.0) in development. Nothing has been released yet.

### Added
- Mob variants find a mob's eyes, mouth and head by themselves, or take them from a hand-made label
  (`ringbearer/variant_masks/*.json`, any mod or resource pack); they now reach slimes, young animals, saddles, glowing
  eyes, rigged creatures and other mods' GeckoLib mobs, and 3D pieces keep clear of horns and ears.
- Climbing with weight (gait `climb_surge`): while more of a climber's feet than usual are off the rock its body sags
  back down the wall, and once they grip it pulls itself up past where it was and settles.
- Falling (gait `fall_reach`, `land_give`): once a rig has dropped further than its legs reach, its feet let go and
  reach down under its hips (stopping on ground or ledges they meet), every foot steps onto the ground as it lands, and
  the body sinks into the landing and springs back. Its tail falls with it instead of rearing up behind.
- Losing legs changes how a rig stands and walks (gait `loss_shift`, `loss_spread`, `loss_limp`): its body moves over
  the side that still has legs, the legs beside a gap reach into it, and the weak side dips as a leg on it swings.
- A rig may have up to 96 parts (was 32), for hitboxes along every limb.
- Following chains (a tail) follow the leader in 3D and on walls: each joint is pulled toward where it was, up and
  down too, so a tail trails over the boulders it passed and back down the rock it climbed, bending at most 0.7 radians
  a joint.
- Rig bones can have a `carry` rotation: how they are held while the creature goes about, eased out for actions and
  while hiding or sitting (the chasmfiend's raised foreclaws).
- A creature crawling over rock (`SurfaceWalker`) keeps its whole length clear of it, not just its middle: rock rising
  past its belly line anywhere along its body (a big step's corner, a boulder) lifts it off until it clears, easing on
  and off (`belly`, `liftRate`).
- Big creatures' legs keep out of the rock: a step picks a hold the whole leg reaches without passing through a
  block, a leg with nowhere clear to go stays put and braces, and a swing lifts over a stone in its way.
- Big bodies glide over rough rock: the spine and its whips ease into their bends instead of flicking over every
  block.
- History log, world clock and time layers, block and entity recorders, paradox, ages, mob variants, conditions,
  providers and worlds.
- Graphics quality presets: a screen on the first launch (Potato to Ultra, and Recommended from the computer's
  hardware) that sets every mod in the pack to match; Options > Quality Presets to choose again.
- Big creatures walk on a gait cycle (legs lift in a set order, feet never slide, each stance centred under the body)
  with a body that eases up and down with the feet (no bounce on ledges or step-ups), and steer smoothly along their paths, turning at their own pace; wide creatures' paths start
  and end under their body and they recover when stuck.
- Climbers hug the wall: legs splay out and fan up and down the rock with the knees up, and the body stays close to
  it (gait `wall_splay`, `wall_hip`, `wall_fan`).
- Big creatures can lose limbs: a severed leg stops walking and tucks up while the others carry the body, and a cut
  limb's hitbox goes with it. A long body's front bends into turns and curls over cliff tops, and climbers can go
  down a cliff head first.
- Big creatures' legs are steadier: feet are drawn smoothly between ticks, lift off and land gently, step away from a
  wall rather than along it, and knees no longer flip when climbing.
- Climbers find their way: a route planner (`navigation/RoutePlanner`) that knows what a body can do (walk, step,
  climb a face head first, go down a cliff head first, walk round when that is cheaper) for when the walking path
  can't get there; big creatures ease into and out of turns.
- Big creatures' necks and tails bend to keep out of the rock (chain `clear`), and climbers hold their body off the
  wall (`wall_gap`).
- Climbers crawl on any rock, whichever way up: on walls sideways, upside down under overhangs, over bumps, ledges
  and big steps and round edges (`navigation/SurfaceWalker`), with feet that grip ceilings and slopes. Long bodies
  flex to the rock they crawl over (chain `conform`).
- Fronts look ahead (chain `anticipate`): they rear back before rock rising ahead and curl forward before a top,
  and all of a front's joints share the bend round an edge.
- Feet step round an edge from one surface to another instead of teleporting to the new hold; gait
  `neighbour_wait` holds a leg while the one beside it is in the air.
- Long bodies follow their path (chain `follow`): the back half and tail curve round bends, and legs on the bent
  part step with it.
- Big creatures' feet stay on the rock's face, not in it (`Ground.solid`), never fold shut under their hips, reach
  round edges for the rock's other face, and stay on their own sides after going over a roof's edge; knees ease
  near full reach and don't jump sides; long catch-up steps take longer; necks and tails keep out of walls too.

### Fixed
- A duplicate entry in the mixin list switched off the sky layers mixin (the highstorm sky).
