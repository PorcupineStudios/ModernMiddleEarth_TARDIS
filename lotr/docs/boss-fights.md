# Boss fights

Plan and reasons: `docs/plans/goblin-king-fight.md` (repo root). The first boss is the Great Goblin (Aaron
2026-12-02). Code: `npc/boss/`.

## Starting and stopping (nothing starts a fight by itself yet)
- `BossFights.start(boss, reason)` starts the fight from the boss's data, centred on his throne home (else where he
  stands); `start(boss, def, centre, reason)` takes its own data and centre (scripts, tests). Empty if there's no data
  for his type, his type lacks the `boss_fight` behaviour, he is already fighting, or a listener cancelled it.
- `BossFights.stop(boss, Outcome.STOPPED)`, `BossFights.get(boss)`, `BossFights.all()`.
- Events on `NeoForge.EVENT_BUS`: `BossFightEvent.Start` (cancellable, carries the reason), `PhaseChange`, `End`
  (KILLED, STOPPED, WIPED = no one in it for `leash_ticks`; he then heals and walks back to his throne).
- `/lotr_boss start [reason] | stop | phase <n> | attack <name> | wave | info` (op 2), nearest boss within 64.
- `BossFight.forceAttack(name)`, `wave()`, `setPhase(n)` for scripts.

## Data: `data/<ns>/boss_fights/<name>.json` (reload listener)
`BossFightDef` documents every field. Attacks name a rig action (`api/docs/rigs.md`) and land at `hit_tick`; their
`hit.shape` is `arc` (sweep), `ring` (slam: a ring spreading over the floor), `line` (thrust), `grab`, `roar` (calls a
wave, slows). `jump_dodges`: anyone off the ground and 0.4 above the floor when it passes is missed. `exposed`: hitting
him after it lands staggers him. `chains`: in a phase with `chain` he can go straight into another.

## How it runs
- Ticked from the server tick (`BossFights`), only while his chunk ticks. The `boss_fight` behaviour adds a goal that
  holds his movement and looking while fighting (his throne and melee goals wait), passes damage to the fight and ends
  it KILLED when he dies.
- Players within `arena_radius + 8` are in it: boss bar, lines. Max health × (1 + `health_per_player` × (n − 1)), a
  transient modifier (never saved). Hits on players are capped at `max_hit_fraction` of their max health.
- Targets by threat (damage to him, fading) plus nearness, re-picked every `retarget_ticks`; he never leaves the arena.
- Windups mark the attack's area on the floor with red dust, orange in the last 6 ticks.
- Stagger: `stagger.damage` within `window` ticks, a hit while an `exposed` attack recovers, or his grab broken
  (`grab.break_damage` by anyone but the one held). For `ticks` hits on `stagger.parts` (head, goitre) do × `crit`.
- The horde: at the start the arena's edge is scanned (48 directions) for places where the floor ends over a drop at
  least `climb_depth` deep. A wave pours in over `wave_spread` ticks (a shriek from below first), most goblins
  (`toward_players`) at the stretch of edge nearest a player. Each climbs the face hand over hand in lurches (no
  gravity, moved by the fight; synced state `horde_climb` has the client draw it reaching up the face, arms in turn,
  looking up), dust falling, chattering, then leaps in over the edge. Hit while climbing, it loses its grip and
  drops; after `regrip_ticks` on the ground below it climbs the nearest face again (none within 8 blocks: gone).
  With no drop anywhere they appear round the edge of the floor.
- On the deck they swarm: every 10 ticks the fight spreads them over the players (fewest attackers first, at most
  `max_per_target` on one while another has room) and gives each a place round its player, starting from the side
  facing the boss, so they surround and drive you towards him. `SwarmGoal` runs them there at `swarm_speed`; a few
  blocks off one may leap at its player (`pounce_chance`, `pounce_speed`); close in, their own melee takes over.
  Archers (ranged behaviours) get no swarm goal: they hang back and shoot.
- Horde goblins are tagged `lotr_port:horde`: no drops, no XP, removed when the fight ends, and discarded if one loads
  with no fight (restart).
- Nothing of a fight is saved: a restart ends it.

## Tests
`gametest/BossFightTests` (start/stop and scaling, sweep, slam ring, climbing horde and knocking one off, the horde spreading over two players, breaking the grab) and
`RigTest.goblinKingActionsAndFightDataAgree` (moves and data agree).
