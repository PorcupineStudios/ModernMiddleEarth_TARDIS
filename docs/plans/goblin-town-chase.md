# The Goblin Town chase (2026-12-02)

Aaron's ask (2026-12-02): "Make a goblin chase system where while you try to escape the goblin towns the goblins
chase you like in the chase scene."

From the Hobbit film's escape we take the feel only, not its lines or its look:
- the whole town wakes and pours out of the galleries ahead of you and behind you;
- goblins leap down from the levels above and swarm up the scaffolding from below;
- archers shoot from the walkways;
- a bridge ahead is hacked down, so the way out has to change;
- it ends at the way out, with the din fading behind.

## How it starts and stops (the hooks)

The same pattern as the boss fight (`goblin-king-fight.md`):
- **Methods:** `Chases.start(player, reason)` starts the chase for the town the player stands in, with the players
  near them. `Chases.start(level, def, area, players, reason)` starts one for any area (scripts, tests).
  `Chases.stop(chase, outcome)` ends it. `Chases.of(player)` returns the chase a player is running in. A second start in
  the same town adds the players to the chase already running there.
- **Events** on the NeoForge bus: `ChaseEvent.Start` (cancellable, with the reason), `Wave`, `RunnerOut` (ESCAPED,
  CAUGHT or LEFT), `BridgeCut`, and `End` (ESCAPED, CAUGHT, LOST or STOPPED).
- **Command:** `/lotr_chase start [reason] | stop | wave | cut | mend | info`, op level 2.

It also starts by itself:
- **After the king:** the Great Goblin's fight ending in his death starts the chase 3 seconds later, for the fight's
  players and anyone in the town near them (`after_boss`).
- **The alarm:** a player who kills 4 of the town's goblins within 30 seconds wakes the town (`alarm_kills`,
  `alarm_window`). A player can't wake it again for 2 minutes after a chase ends (`cooldown`). Kills during a boss
  fight and kills of the chase's own goblins don't count.

## What happens

- **Runners.** Each runner gets a red bar, "Escape Goblin Town!", that fills as they near the way out (the back door).
  Players in the town who come within 48 blocks of a runner join in, and someone who got out and goes back in is
  hunted again.
- **Waves.** The first comes a second after the start, then every 11 seconds, coming 10% quicker each time down to
  4.5 seconds. A wave is 3 goblins, plus 2 for each runner after the first, plus 1 every second wave. At most 14 hunt at
  once, plus 6 for each runner after the first. One goblin in six is an archer. A horn sounds at each wave.
- **Where they come from.** A floor 12 to 28 blocks from a runner, up to 14 blocks above or below. 45% of them come out
  ahead (the way the runner is going), the rest behind. A spot the runner can't see is preferred.
  - On a level above the runner (4 or more blocks up): it leaps down onto them.
  - On the runner's level: 35% climb up over a deck's edge from 6 blocks below, hand over hand, and leap in (the
    boss horde's climb). A hit knocks a climber off.
  - Otherwise it runs out of a side way.
- **How they run.** Each runs at its own place round its runner so they close in from several sides. They speed up
  when more than 16 blocks behind. From up to 9 blocks across and 14 down they jump straight down at their runner, and
  they pounce from 3 to 6 blocks. They take no fall damage, drop nothing and give no XP (no farm). One left more than
  48 blocks from every runner for 15 seconds gives up and goes once no player can see it, so a fresh one can come
  out nearer. Archers keep their own AI: they stop and shoot from where they come out.
- **Bridges.** With each wave, a 45% chance that the goblins hack at a rope bridge 8 to 28 blocks ahead that nobody is
  on: chips and creaking for 2.5 seconds, then it parts in the middle and each half swings down from its end (block
  displays, as the Front Porch's trap floor). At most 2 hang at once per chase. They are put back 3 minutes later
  once nobody is near. Cut bridges are saved, so a restart puts them back too.
- **The end.** A runner is out at the way out (within 4 blocks of the back door's doorway) or anywhere outside the
  delve. A runner who dies is caught; one who logs out or changes world has left. When no runner is left, the
  chase ends: ESCAPED if anyone got out, else CAUGHT. After 10 minutes the goblins lose the trail (LOST). At the end,
  hunters more than 24 blocks from every player go; nearer ones stay as the town's goblins.

Every number above is data: `data/lotr_port/chases/goblin_town.json` (`ChaseDef`), reloaded with `/reload`. It runs
in THE town and the generic copies. A generic town without a back door has no marked way out: the bar stays full
and the runners get out by leaving the delve.

## Done when (GameTests, `ChaseTests`)

- A chase starts and stops through the hooks with its events and bars, and a second start in the same town joins it.
- A hunter runs a runner down.
- One that comes out on a deck over the runner leaps down onto them unhurt; one put at a deck's edge climbs over it.
- A bridge ahead is found (and none behind), hacked down into two swinging halves, and put back whole.
- Reaching the way out ends the chase (ESCAPED).
- The fourth kill within the window raises the alarm.

A box stands in for the town's plan in the tests. The real plan's zones and doorways are checked by the delve tests.

## Later

- Goblins hacking at the bridge where the player can see them (now it's chips and sound at its ends).
- Chase music when the music system has a hook for it (listen to `ChaseEvent`).
- Goblins swinging down on ropes, and the scaffolding itself collapsing.
- A run in the real town to tune the numbers.
