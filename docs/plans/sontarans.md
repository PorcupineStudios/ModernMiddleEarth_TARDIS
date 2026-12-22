# Sontarans (2026-12-22)

A clone army that lands, scouts, reports, invades and can be beaten, bargained with or bred. Code:
`tardis/.../creature/sontaran/`, tuning `data/tardis_rb/tardis/sontaran/`, art generator `tardis/tools/sontaran.py`,
notes on what is built `tardis/docs/sontarans.md`.

## The idea in one line
A Sontaran always faces you, because the one place that stops it is the back of its neck. Everything else (squads,
duels, orders, clone vats) makes that one fact more interesting.

## What the player meets
| Piece | Play |
|---|---|
| **Probic vent** | Armour shrugs off blows from the front. A blow from behind to the back of the neck, by blade, arrow or bolt, drops a Sontaran stunned for some seconds, and it takes far more damage. Big or small, any weapon does it. Commanders cover their vent: a trooper at their back |
| **Ranks** (data) | Trooper (blaster), grenadier (grenades, flushes you out of cover), field medic (revives the stunned and heals through the vent), commander (swagger stick, gives orders), general (campaign end). A rank is a file: numbers, weapon, duties, look |
| **Squads** | One mind per squad, on the server only. The leader picks an order from what it sees (advance, encircle, suppress and flush, hold, fall back) and every soldier gets a place in the formation. Kill the leader and the squad is in disarray for a while, then the next in rank takes over |
| **War cry** | "Sontar-ha!": when a squad with a leader closes in, everyone in earshot gains speed and resistance for a few seconds |
| **Honour** | Each player has a standing with the Sontaran Empire. Facing them, duels won and commanders beaten raise it; vent blows, fleeing a duel and killing the helpless lower it. High honour: squads may salute and let you pass until you strike |
| **Duel** | Offer a commander single combat (use its own swagger stick, or a sword, on it while sneaking). The squad stands in a ring and watches. Win and they withdraw, saluting, and leave their kit. Run, get help or strike the vent and the whole squad turns on you, enraged |
| **Weapons** | Sontaran blaster (charge cells), swagger stick (weakens and knocks the weapon arm), fragmentation grenade: all usable by players |
| **Cordolaine emitter** | A field device that jams bows, crossbows and other people's guns round it. Get close and break it, or carry it home and use it yourself |
| **Scout sphere** | A ball of a ship that falls from the sky with a scout squad and starts calling home. Stop it before the report is sent and nobody comes. Let it finish and the campaign moves on |
| **Campaign** (data) | Scout, vanguard, assault, general. Stages, waves, delays and chances are one data file; one small saved record a world |
| **Clone vat** | Grows Sontarans. In their hands: reinforcements until you smash it. In yours: feed it clone paste and blaster cells, and it grows soldiers loyal to you, who follow the swagger stick's orders. A medic grown so nurses you, grudgingly |

## Rules it keeps
- Numbers and lists are data; a rank, a wave or an order's thresholds never need code.
- Memory first: a squad is worked out from its members' squad ids, never saved; a vat saves two numbers; the
  campaign one record.
- The vent test, the choice of order and the formation are pure functions with unit tests.
- Nothing here needs LOTR or The Cyberman Mod. With the latter, Sontarans are a faction of theirs (data).

## Phases
1. **Built**: soldiers, ranks, vent, squads, weapons, honour and duels.
2. **Built**: scout sphere, campaign, cordolaine emitter.
3. **Built**: clone vats and loyal Sontarans.
4. **Started**: a colonist race for Ring Realms. The race, subrace and relation files are in; how they come to live
   in a colony, their willingness by honour, and their heads wait for the shared colonist hook.
5. **Built**: the Rutans in their own shape. Later: their shapeshifting (on the shared disguises), osmic projector (soldiers stealing people from other times,
   on our time travel). **Built**: Sontaran armour for players.
