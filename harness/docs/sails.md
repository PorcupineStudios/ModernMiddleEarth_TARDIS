# Sails, keels and rudders: ships by the wind (2026-12-02)

Nora (2026-12-02): "Work on an efficient wind system for sails, i want ships to be able to do tacking and jibbing.
Because create aeronautics are already pretty heavy on performance we need to be very careful about performance and
stability. Again, faking is better than strenuous calculations as long as it feels realistic."

## The wind
`sail/WindSource`: the Ring Bearer API's wind (`Providers.wind`: the LOTR port's weather model in Middle-earth, with
its storms, fronts and mountain channelling) at the sail's height (`Wind.atHeight`, the log profile) with its gusts,
when the API is installed; else a light breeze turning slowly with the hours, stronger in rain and thunder. The
harness only compiles against the API (`compileOnly project(':api')`, an optional dependency in `neoforge.mods.toml`);
the call sits in a nested class loaded only when the API is there. Tests set `WindSource.override`.

## Two ways sails feel it
1. **Sable's own sails** (Create's sails, Simulated's symmetric sails, anything that is a `BlockSubLevelLiftProvider`):
   Sable works their lift and drag out from the ship's motion through still air. `mixin/SableSailWindMixin` gives it
   the ship's velocity less the wind (`@ModifyArg` on `ServerSubLevel.prePhysicsTick`'s calls to
   `sable$contributeLiftAndDrag`), the wind read once a tick a ship and the vector reused for every sail: a few
   additions a sail; Sable's own aerodynamics, unchanged, does the rest. Sails a player trims with Create's bearings
   sail for real, tacks and all. Config `sable_sails_wind`.
2. **Our rigs** (`sail/SailBlock`, `SailBlockEntity`): faked, for ships built simply. A sail block is a stretch of
   mast with its canvas, facing the bow. Once a tick: the apparent wind at it (the wind less the ship's motion
   there), its angle off the bow (0 head to wind, 180 dead astern) and side; the rig's polar (`data/<ns>/sail_rig/`:
   drive and side-force coefficients by angle, eased between points) gives the drive ahead and the side force to
   leeward, scaled by the dynamic pressure (0.5 rho v^2), the area and `force`. The canvas trims itself: in close
   hauled, eased out as the wind goes aft (a crew sheeting). Each Sable substep that force goes in as an impulse,
   applied low (between the centre of mass and the sail by `heel`: the ship heels a little and doesn't roll over),
   capped at `sail_max_dv` of speed a substep (config): steady at any step. A table read and a dozen multiplies a
   sail; no flow solved, no raycasts.
   - **The no-go zone**: inside `no_go` (40 degrees fore-and-aft, 62 square) the drive goes negative: the sail luffs
     and holds the ship back ("in irons"). To windward a ship must sail close-hauled, ~45 degrees off, and tack.
   - **Tacking**: when the wind crosses the bow the canvas flogs across (the sound of flapping canvas) and fills on the
     new side; the ship carries its way through the eye of the wind.
   - **Jibing**: when it crosses the stern the boom slams across: a yaw kick to the new leeward side (`jibe_kick`, a
     share of the sail's force, itself capped) and the slam's sound. Square rigs barely notice (their yards swing).
   - Rigs: `fore_and_aft` (points high, best on a beam reach) and `square` (can't point above ~62 degrees, best on a
     broad reach and running). Their polars are data; GameTests and JUnit check their shape.
3. **Keels and rudders** (`sail/KeelBlock`, `KeelBlockEntity`, `data/<ns>/keel/`): what lets a ship sail across and into
   the wind. In water (looked up once a tick) each substep takes `lateral_grip` of the ship's sideways speed at the
   keel out (an implicit impulse against the ship's mass there, capped by `max_impulse`: the grip of a wagon wheel's
   tyre, stable at any step) and a little of its speed along it (`drag`). The side force so turns into way ahead; set
   fore and aft, keels keep a ship on course. A rudder is a keel whose grip is turned by the redstone on its sides
   (left minus right, 15 = `rudder_degrees`, 35), as Offroad steers its wheel mounts: the stern is pushed round and
   the ship turns.
4. **The helm and ballast** (faked, one keel per ship does it): a raft with only the keel's grip rounded up 60 degrees
   into the wind and, steadied by torques, tumbled (every keel corrected at once from a pose a tick old). Now one keel
   (the helm) nudges the ship's spin straight (`addLinearAndAngularVelocity`, no torque: the same for any mass):
   `yaw_damping` takes out a share of the turning; with the rudder amidships the helmsman draws the turn rate toward
   one that brings her back to the course she had when the rudder was last let go (`course_hold`, 1/s^2, critically
   damped); `roll_damping` with `righting` (1/s per radian) draw the roll and pitch toward upright, as ballast low in
   a hull does. Put the rudder over and the held course follows it.

## Looks
`client/SailRenderer`: the canvas, two quads a side of white wool, swung round the mast to the trim the server sends
(only when it changes by 3 degrees or more) and eased on the client, bellied to leeward as it fills; a square sail
hangs from its yard across the ship and is braced round by half the trim. No animation system, no model per frame.

## Checked
JUnit `SailPolarTest` (no game): the wind's angle and side; the no-go zones; a 2D boat sailed with the polar and a
keel's grip makes way to windward close-hauled (50 degrees off), none in irons (20), and runs downwind faster than it
works up. GameTests `SailTests`: a 3 x 5 plank raft with a keel and a three-block fore-and-aft sail in a pool near the
world origin (Sable loses precision far out), a fixed wind: across the wind it sails ahead with less leeway than
way (46 ahead, 5 sideways in 20 s at 8 m/s), holding its heading (0) and upright (5 degrees of heel);
close-hauled 50 degrees off the wind it gains 10.7 blocks to windward; head to wind it makes no way. Not yet driven
by a player in a client, and no tack through the wind is run in a test (it needs the rudder put over in time).

## Not yet
A sheet line players haul (trim by hand), reefing in a storm, sails tearing in a gale, waves.
