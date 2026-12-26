# Progression design: what works, a test for ideas, and submarine-style flight (2026-12-26)

Status: the test is in use (`.claude/skills/progression-design/SKILL.md`). A first rough flight
is built (`tardis/docs/blind-flight.md`), surface only; the rest of the flight design is a **proposal**.

## Why this exists
Earlier ideas for flying the early TARDIS were turned down for the same five reasons: only a number changed, a dice roll
decided the result, the answer was handed over, it was tedious rather than limiting, or it took exploring away. The
shipped data has the first fault: of 35 repair and upgrade steps (20 repairs, 15 research levels) 7 open something new
(`navigation_1`, `hull_3`, `rooms_1`, `scanner_1`, `scanner_2`, `materialised_flight`, `dematerialised_flight`). The
rest raise a stat or only gate another step, and nothing reads the console's `controls` stat.

## What the research says
- Competence and autonomy predict enjoyment about equally (both 0.76 within players, across four games):
  [Ryan, Rigby and Przybylski 2006, study 3](https://www.rochester.edu/warner/lida/wp-content/uploads/2022/11/02bfe513dd59366750000000.pdf).
- Rising stats are usually weaker than new abilities; the player's own skill is the most valuable progress:
  [Dissecting Progress](https://gamedeveloper.com/design/dissecting-progress).
- A decision is interesting with trade-offs, a situation that changes the answer, and enough information:
  [Sid Meier, GDC 2012](https://gamedeveloper.com/design/gdc-2012-sid-meier-on-how-to-see-games-as-sets-of-interesting-decisions).
- Easier starts keep people playing (69,642 sessions), though they learn more slowly, so difficulty has to rise:
  [Lomas et al. 2013](https://www.stat.cmu.edu/~brian/463-663/project-part-one/Optimizing%20Challenge.pdf).
- Visible progress speeds people up near a goal:
  [Kivetz et al. 2006](https://business.columbia.edu/faculty/research/goal-gradient-hypothesis-resurrected-purchase-acceleration-illusionary-goal).

## What other games do
| Game | Take from it |
|---|---|
| [Silent Hunter III](https://www.subsim.com/ssr/sh3_rc1/sh3_review1.htm) | Hard because you do the work yourself; hand aiming is optional |
| [UBOAT, Real Navigation mod](https://catalogue.smods.ru/archives/234158) | Estimates that get worse with time, and fixes that correct them; [too slow for some](https://steamcommunity.com/app/494840/discussions/0/4509877496945222092) |
| [Cold Waters](https://pcgamer.com/cold-waters-is-a-tense-focused-take-on-submarine-combat) | Speed makes noise, active sonar gives you away: information has a price |
| [Wolfpack](https://www.subsim.com/ssr/wolfpack/review_wolfpack.php) | Stations a crew can split |
| [FTL](https://ftl.fandom.com/wiki/Ship) | About 8 power at the start, 25 at most, and never enough for everything |
| [Subnautica](https://subnautica.fandom.com/wiki/Upgrade_Modules) | A number that opens a new place; avoid the [late grind](https://game-wisdom.com/?p=21143) |
| [Kerbal Space Program](https://forum.kerbalspaceprogram.com/topic/105543-career-mode-progression-and-game-design-analysis) | Don't lock the planning tools that teach |
| [Factorio](https://direct.factorio.com/blog/post/fff-376) | Unlock by doing the thing |
| [HighFleet](https://gamedeveloper.com/design/designing-i-highfleet-i-a-strategy-game-with-heavy-machinery-and-twirling-knobs) | Physical controls feel great, and every one must be explained |

## Proposal: fly it like a submarine
Dematerialised, the ship can't see. The player plots on a chart (`api` ink map) with a compass, a clock and listening
gear. This is flight through space only; time travel and the vortex stay separate.

- **Go anywhere from the first flight.** No range cap. A smooth unseen current pushes the ship, so error grows with time.
- **Readings.** Known places make noise (settlements, big Create machines, storms, rifts, mountains). Listening gives a
  bearing, never a distance; two bearings cross at the ship. The gap from the plan gives the current. A sound is never
  a destination. Sources come from saved places, so no chunks load but the landing's.
- **Speed or hearing.** Full thrust deafens the ship.
- **Three power connections.** Engine takes one; ears, brakes, stabiliser, cooling and shields share two, swapped in
  flight with a warm-up. Life support and gravity are separate (decided).
- **Failure.** Heat, jams and worn parts: kick the panel or swap the part. The ship can always limp back to its last
  landing spot, so nobody is stranded.

| Milestone | Opens | New job | New problem | Ship takes over |
|---|---|---|---|---|
| First flight | This world's surface, with cargo | Plot, listen, brake | Deaf at speed | Nothing |
| Sounder | Caves, mines, sealed ruins | Ping for open space | Enemies hear the ping | Marks the planned position |
| Tuner | Other worlds (zinc and brass are Overworld-only today) | Match a world's note, learned at a rift | No familiar sounds there | Holds course and speed |
| Sealed hull | Space, other planets | Star sights | Air: suits, then a leaky ship | Works out the current |

Model (`tardis/tools/flight_model.py`, 60 blocks a second, current a tenth of that), half of flights land within:

| Trip | Beginner, no readings | Beginner, 1 | Practised, 2 | Expert, 3 |
|---|---|---|---|---|
| 300 blocks | 26 | 169 | 117 | 87 |
| 3,000 blocks | 226 | 253 | 83 | 53 |
| 10,000 blocks | 502 | 313 | 136 | 107 |

Score: 14 of 16 (1 each on tedium and safe failure until playtested).

## Changed since (Kayla, 2026-12-26)
- Currents: large, fixed, not weather or time of day. Routes should feel like trade routes, with a current out and one
  back. Loops are common but not guaranteed, so they can decide where a base goes. Almost no luck: what isn't charted is
  what surprises you.
- Charting clears a circle round the path. Position fix: one a jump, then for power, then always on.
- Depth is floors (surface, first cave, second cave), an upgrade. The surface pulls, solid blocks push.
- Later: an interference meter; a highstorm whose front and back differ and which nothing else tells you you're in.
- Listening for known places is not built and not settled.

## Next
1. Owners' verdict on the proposal and on the scores in the test.
2. Playtest the rough flight and tune its numbers, before any art.
3. Rework the 28 number-only steps with the test, starting with navigation.
