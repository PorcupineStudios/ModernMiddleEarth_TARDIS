---
name: progression-design
description: Design or judge progression, upgrades, unlocks, repair trees, milestones, minigames or controls for any Ring Bearer mod. Use before proposing any idea for how a player starts, gets better or unlocks something.
---

# Designing progression

Start from the player's game, not from the theme. An idea that is novel, or true to the lore, but isn't something the
player does, decides or gets better at is not a mechanic. Research, sources and a worked example:
`docs/plans/progression-design.md`.

## Before inventing anything
1. **Name the goal.** What is the player trying to do in the pack at this point (reach an ore, supply a colony, survive
   a storm, haul cargo)? The upgrade has to move that forward. "A better TARDIS" is not a goal.
2. **Name the loop in verbs.** What do they do every 10 seconds, every trip, every session? If the verbs are "wait"
   and "click the next node", start again.
3. **Take it from a working game.** Find two or three games outside the theme that already make this fun (submarine and
   naval sims, space sims, FTL, Subnautica, Factorio) and say which mechanic you're borrowing and why it works there.
   Add the lore last, as the explanation.

## Score it (0, 1 or 2 each)
| # | Question | Scores 0 when |
|---|---|---|
| 1 | Does the player do something new? | it is only further, faster, more or cheaper |
| 2 | Does it help a goal they already have? | you can't name what they reach or bring back |
| 3 | Is there a real choice? | one setup is best for every situation |
| 4 | Can they see why it happened? | the result comes from a hidden roll or an unexplained rule |
| 5 | Does skill show? | a beginner and an expert get the same result |
| 6 | What new problem does it bring? | it only removes work |
| 7 | Is it limiting without being tedious? | it adds waiting, or repeating the same input |
| 8 | Is failure safe? | it can strand a player or damage a world |

Propose it only at **11 or more of 16 with no 0 on questions 1 and 2**. Show the scores with the idea, and give a 1
rather than a 2 to anything only a playtest can settle (often 7 and 8). For question 5, model it when you can:
`tardis/tools/flight_model.py` compares pilots of different skill in the same ship.

The owners' judgement beats the score. When they turn down an idea that passed, or like one that failed, work out which
question was wrong and change this file.

## Shape of a good ladder
- Improvised, then fragile, then reliable: at first the player works round a missing piece by hand, then the piece
  exists but breaks, then it works and a different problem is left.
- Each milestone opens a place or ability, adds one new job, and only then hands an old job to the machine. Never
  automate a job the player hasn't done by hand, and never leave them with less to do.
- Give the instruments that teach on day one. Lock reach and convenience, not information.
- Upgrades are permanent. Damage sits on top and is repaired, never re-bought.
- The first success comes quickly and easily; difficulty rises with how far the player pushes.
- Unlock by doing the thing, not by filling a bar.
- A number may gate a milestone (a hull's depth), as long as what's past the gate plays differently.

## Detailed controls
Players enjoy many gritty controls when each does one thing they can see, the rule is spelled out, and a routine forms.
Difficulty comes from doing it well, never from not knowing what a switch does. Short, everyday uses need two or three
controls; the full panel is for ambitious ones. Let a crew split the stations and let one player still manage.

## Already turned down for TARDIS travel
Shrinking landing scatter, random landings, chains of hops, line-of-sight jumps, planted beacons, linked doorways,
slow ghost flight, a light that shows the destination, a vortex that turns with the day. Don't bring these back
under a new name.
