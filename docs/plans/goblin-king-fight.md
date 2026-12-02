# The Goblin King fight (2026-12-02)

Aaron's asks (2026-12-02):
- Queue a boss fight for the Great Goblin. How the fight starts isn't decided yet, so the hooks must be easy to call
  later.
- Big sweeping attacks that hit an area.
- Hordes of goblins climbing up the sides of the arena and jumping in.
- Super smooth, reactive animations.
- Go overboard: unique interactions, very immersive, good with several players. Take the Hobbit film's fight in
  Goblin Town as the model.

What we take from the film is the feel, not its lines or its look:
- a bloated king on a platform of planks over a drop, swinging a skull-topped staff in wide arcs;
- his own goblins swarming up the scaffold from below;
- a party that has to keep moving.

## How it starts and stops (the hooks)

Nothing starts the fight on its own yet. Every way in calls the same code:
- **Method:** `BossFights.start(boss, reason)` returns the fight, or empty if it can't start (no fight data for this
  NPC, already running, an event listener cancelled it). `BossFights.stop(boss, Outcome.STOPPED)` ends it.
  `BossFights.get(boss)` returns the running fight.
- **Events** on the NeoForge bus, so other code and KubeJS can listen:
  - `BossFightEvent.Start`: cancellable, and carries the reason.
  - `BossFightEvent.PhaseChange`.
  - `BossFightEvent.End`, with the outcome: KILLED, STOPPED or WIPED, where WIPED means everyone left or died.
- **Command:** `/lotr_boss start|stop|phase <n>|attack <name>|wave|info`, op level 2. It acts on the nearest boss with
  fight data within 64 blocks. `attack` and `wave` are for testing and filming.

Later triggers only call `start`. Examples: a player stepping onto the court, a quest stage, a cutscene, the king's
seat being sat in.

## The arena

The arena is centred where the fight starts: the boss's throne home if he has one, else where he stands. It reaches
`arena_radius` (default 14).
- Players within `arena_radius + 8` are in the fight. They see the boss bar and get his lines.
- With no one in the fight for `leash_ticks` (600, so 30 s), it ends WIPED: he heals fully, the horde is removed and
  he walks back to his throne.
- If he is pulled out of the arena he walks back in. He never chases a player down the tunnels.

## Several players

- **Health:** max health × (1 + `health_per_player` × (players − 1)). This is a transient attribute modifier,
  dropped when the fight ends.
- **Horde size:** each wave is `wave_base` + `wave_per_player` × (players − 1), capped by `wave_max_alive`.
- **Targets:** he picks by threat (damage dealt to him recently, plus closeness) and changes target every
  `retarget_ticks`. Sweeps and slams hit everyone in their area, so he never stands facing one player only.
- **Damage cap:** no single hit takes more than `max_hit_fraction` of a player's max health. He is meant to throw
  players about, not one-shot them.

## Attacks

Each attack is data: an animation (a rig action), when it hits (`hit_tick`), its shape, numbers and a cooldown.
During the windup its area is marked on the floor with particles, so every player can read it.

| Attack | Shape | Way out | Notes |
|---|---|---|---|
| Staff sweep | a 200° arc in front, ~6.5 blocks | **jump over it**: no hit if you're off the ground when it passes | wide windup over his shoulder; knocks back hard |
| Ground slam | a ring that spreads out from where the staff lands | **jump the ring** as it passes; stand clear of the impact | two-handed overhead smash; the camera shakes for anyone near |
| Staff thrust | a straight line, 8 long, 1.5 wide | step aside | fast, long reach; knocks you towards the edge |
| Grab | the nearest player in front within ~3.5 | the others hit him for `grab_break` damage, and he drops you and staggers | otherwise he squeezes you, then throws you |
| Roar | — | — | calls a horde wave; slows everyone near for a moment |

## The horde

At the start the arena edge is scanned once for **climb points**: places where the deck ends over a drop. With no
drop anywhere (a closed room), they come in through the arena's doorways instead.

A wave spawns goblins (`lotr_port:goblin`, `lotr_port:goblin_archer`, weighted) a few blocks below the edge. They
climb up the face, arms working and dust falling, then leap in over the edge. After that the usual goblin AI takes
over. Horde goblins are tagged, never drop loot, and are removed when the fight ends.

Waves come from:
- the roar;
- every phase change;
- every `wave_interval` ticks from phase 2 on.

## Phases

| Phase | Health | Changes |
|---|---|---|
| 1 | 100–66% | sweep, thrust, roar |
| 2 | 66–33% | adds slam and grab; regular waves |
| 3 | under 33% | enraged: cooldowns ×0.7, moves faster, chains a sweep into a second sweep |

At each phase change he roars, a wave climbs in, and he says a line.

## Reactions (the "super reactive" part)

- **Flinch:** a hit on one of his parts (head, goitre, arms, belly, legs) makes that part's bone recoil for a moment,
  on top of whatever he is doing.
- **Stagger:** he staggers if:
  - he takes `stagger_damage` within 3 s;
  - he gets hit while in the slam's recovery;
  - players break his grab.

  He reels back, and for `stagger_ticks` his head and goitre take ×`stagger_crit` damage: the window to hit him hard.
- **Looking:** he looks at whoever he's about to hit, and tracks them through the windup until the strike locks in.
- **Camera shake:** hits that land shake the camera for players near.
- **Lines:** short original lines for the start, each phase, the grab, a stagger and his death. They come from data
  (`lines`), sent to everyone in the fight. Not the film's dialogue.

## Animations

The rig gets **actions**: named keyframed poses (bone rotations, plus a body offset), interpolated smoothly over the
action's ticks.
- Both sides play them in sync. The server sets `rig_action` (which action) and `rig_action_n` (a counter that
  restarts it).
- **Cues** at set times shake the camera and kick up dust on the client.
- The feet stay planted by the existing IK while he swings, so the weight reads.
- The goblin king's actions: `sweep`, `slam`, `thrust`, `grab`, `roar`, `stagger`.
- Plus `flinch`: per-part recoil.

## Data

`data/lotr_port/boss_fights/great_goblin.json` (reload listener, so `/reload` and KubeJS apply it live) holds:
- npc, arena_radius, leash_ticks;
- health_per_player, max_hit_fraction, retarget_ticks;
- phases (health thresholds, cooldown and speed factors);
- attacks (one entry each: action, weight, phases, range, cooldown, hit_tick, shape and its numbers, damage,
  knockback, jump_dodges);
- horde (npc weights, wave_base, wave_per_player, wave_max_alive, wave_interval, climb_depth, climb_speed);
- stagger (damage, ticks, crit), grab (break, squeeze, throw);
- lines.

## Done when (GameTests)

1. Start and stop through the method: the events fire, the boss bar lists the players, health scales with players and
   goes back afterwards.
2. A sweep hits a player in front, not one behind, and not one in the air.
3. A slam's ring hits a player on the ground at its radius, not one off the ground.
4. A wave climbs up the side of a raised deck and ends up on it.
5. Players hitting him while he holds someone frees them and staggers him.
6. Rig actions (JUnit): poses are finite, and they reach each key's rotation at its time.

## Later

- The deck breaking under a slam, as the film's bridges do (needs a snapshot so blocks come back).
- Music for the fight.
- An achievement for the killing blow during a stagger.
- His death: he topples over backwards off the deck if he's near the edge.
