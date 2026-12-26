# TARDIS energy: every cost paid in energy

> 2026-12-26: a newer design, `tardis-power.md`, has Artron fly the ship and rifts give Artron. It isn't built, and what
> happens to kinetic and rift energy is open. This file still describes the code.

Kayla, 2026-12-09: "rework all of the costs, both in upgrades, rooms, and everything to cost energy. There's energy
that can be generated from SU that the Tardis drains while flying, and there's energy called Artron that the Tardis
actually generates during flight. And then i think there will be energy the Tardis has to absorb from Rifts."

## Today (before this plan)
- One store, `charge` on `TardisRecord` (shown as "charge", called artron in places), capped by the `charge_cap` stat.
- Filled by Create: the Alternator and Winder over the police box, the engine's steam and its SU-in port.
- Spent by flight (hops, jumps, the vortex, piloting, arc hits) and by every cost (`progression/Cost`: `items`,
  `charge`, and `energy` = half-life time energy by tier from charged cells in the player's inventory).
- Repairs, research and rooms cost mostly items (iron, copper, hull plates, books) plus some charge.

## The three energies
An energy is a data file (`tardis/energy/<id>.json`: name, colour, cap stat, sources), so more can be added later
(Stormlight from highstorms, palantír light) without code. The TARDIS keeps one store per energy.

| Energy | Where it comes from | What it pays for |
|---|---|---|
| **Kinetic** (`tardis_rb:kinetic`) | Create SU: Alternator, Winder, the engine's SU-in port and its steam | Flight: drained while flying (hops, jumps, the vortex, piloting, arc hits). Nothing else. |
| **Artron** (`tardis_rb:artron`) | Made by the TARDIS while it flies: per second in flight and per block or jump travelled, more with power and stabiliser levels | Repairs, research, rooms, the Architect: the TARDIS's own growth. |
| **Rift** (`tardis_rb:rift`) | Absorbed from rifts in the world (below) | The top tiers: rooms level 3 shells (cavern, megastructure), the last repair of each subsystem, deep-time trips. |

So the loop is: work SU into the TARDIS, fly on it, flying makes artron, artron grows the TARDIS, and the biggest
steps need a trip to a rift.

- Time energy (half-life cells) stays as it is, spent by time gear; a rift can also be fed a charged cell.
- Saves: the old `charge` moves into kinetic (data version 2). Old costs in data that say `charge` read as kinetic,
  so pack makers' files keep working.
- Items: shipped costs drop their items. `items` stays in the cost format for pack makers who want material costs.
  Items come back as **circuits** (below), which are installed, not spent.

## Rifts
- A rift is a tear in the world (an entity: a crackling seam of light), rare, spawned by data rules per dimension
  (chance per chunk, deeper in time-scarred places: high paradox, wormhole exits, old battlefields).
- Land the TARDIS within `reach` of a rift and it drains the rift into the rift store over time; the rift shrinks
  and closes when empty. A repair (`rift_scoop`) unlocks absorbing; its levels absorb faster and from further away.
- The scanner shows rifts nearby; the vortex can drop you out next to one.

## Items: broken pieces, not circuits
Kayla first asked for item upgrades "like the upgrade circuits in the original 1.7.10 TARDIS mod", then "i wanted
something more akin to broken components that need replacing", then described the dead TARDIS. Items are now the
crafted parts that replace broken pieces of the room and console: `docs/plans/dead-tardis.md`. The circuit code
started here was taken out again.

## Showing it
- Workshop, Architect, console monitor and pilot HUD show the three stores as coloured bars; a cost lists each
  energy it needs, red when short.

## Built (2026-12-10, PR #242)
- Phases 1-3: `progression/Energy` (data `tardis/energy/`), stores on `TardisRecord` (`energy`, data version 2
  moves the old `charge` into kinetic), `Cost.power` (+ `needs()`), `Repairs.pay`/`describe`, caps from
  `cap_stat` (`charge_cap`, `artron_cap`, `rift_cap` on power levels and Artron Theory), `flight/FlightEnergy`
  (every flight cost burns kinetic and makes artron; a second in the vortex or piloted makes artron), tuning
  `energy`, the Architect pays artron. Every shipped cost rewritten (first wreck repairs and materialised flight in
  kinetic, because nothing flies yet; the rest artron; top tiers also rift). Tests: `gametest/EnergyTests`.
- Not yet: rifts (phase 4), the bars (phase 5).

## Phases
1. Energy registry and stores; save migration; `Cost.power` (map energy -> amount); Repairs/Flight/Vortex/Architect
   pay from the right store; SU machines fill kinetic. GameTest: SU fills kinetic, a jump drains it.
2. Artron from flight (tuning `energy.artron`: per second flying, per block, per jump). GameTest: a jump makes artron.
3. Every shipped cost rewritten in energy (repairs, research, rooms, Architect, destinations, controls). Validator
   fails a cost naming an unknown energy.
4. Rifts: entity, spawn rules, absorbing, `rift_scoop` repair. GameTest: a landed TARDIS drains a rift.
5. The bars on every screen.
6. Broken pieces: see `docs/plans/dead-tardis.md`.
