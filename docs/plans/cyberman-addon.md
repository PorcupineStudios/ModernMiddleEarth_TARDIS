# tardis_rb as an addon of The Cyberman Mod (2026-12-11, proposal)

Kayla (2026-12-11): "start refactoring most of my Tardis mod as an addon to Cybermen mod (also add Cybermen mod as a
private dependency)", running "alongside" for now. The Cyberman Mod: Modrinth `the-cyberman-mod`, mod id `cybermanmod`,
0.0.1B-6-ALPHA, MC 1.21.1 NeoForge, All Rights Reserved, no public source. Everything below comes from reading that
jar (decompiled locally, never committed).

## What "private dependency" means here
- `tardis/build.gradle`: `compileOnly` from Modrinth's maven; dev runs load it only with `-Pcyberman`. Never in the repo,
  never jar-in-jar, never shipped. Players (and the pack) install it themselves.
- `neoforge.mods.toml`: `optional`, ordering `AFTER`. tardis_rb still runs without it.
- Only `compat/cyberman/` touches its classes, and only after `CybermanCompat.loaded()`. It is alpha: every package
  name and signature can change, so the rest of tardis_rb talks to our own interfaces, never to theirs.
- Never copy its textures, models, sounds or code into our repo (same rule as Create's assets).

## What it has (its TARDIS and the parts we can build on)
| Their system | How open it is |
|---|---|
| Exteriors (`cybermanmod:tardis_exterior`), interiors (`tardis_interior`), hallways, roundel door variants | Datapack registries: we can add entries as data |
| Interior templates | `TardisInteriorTemplateLoaders.register(loader)`: our own template type can build an interior |
| Flight events (prepare, drift, stabilise, ambush, landing: press controls in order or take hull damage) | `TardisFlightEvents.register(Definition)`: code registry, controls are their block ids |
| Companion permissions | `TardisCompanionPermissions` code registry |
| Factions (Cybermen, Daleks, Time Lords, humans) and their relations | Datapack registry + `Factions.registerResolver` |
| Cyberman / Dalek behaviours and variants | `CybermanBehaviours`, `DalekBehaviours` code registries; variants are data |
| Sonic screwdriver apps | `SonicApps` NeoForge registry (DeferredRegister works) |
| Machine state (`TardisSavedData.Machine`: owner, exterior pos, interior dimension per TARDIS, phase, destination) | Public fields, readable; no events |
| Seed that grows a working TARDIS in 1 minute, interior picker, Architecture rooms, monitor UI, navigation, manual flight with physics (jbullet), key, companions, void safety | Closed: no hooks, only their own code paths |

No events fire for take-off, landing, door or materialisation. To react to their flights we either poll `Machine.phase`
each tick (safe, slightly late) or add mixins (exact, but breaks on every alpha update). Plan: poll, behind our interface.

## Map: our systems onto theirs
| tardis_rb system | Their counterpart | Proposal |
|---|---|---|
| Cyber mob variants (api `variant`) | Cybermen faction | **Built (phase 0)**: Cyber-variant mobs join `cybermanmod:cybermen` (data `tardis/cyberman_faction/`), so their Cybermen side with them and Daleks attack them |
| Police box, door, see-through Immersive Portals door | Exteriors + `TardisPortals` (IP too) | Theirs once the machine decision is made; our exterior looks could become `tardis_exterior` data, but those need GeckoLib geo models |
| Interior dimension, rooms, Architect, empty shells, ducts, Regenerator | Interior dimension per TARDIS, `tardis_interior` + hallways, Architecture | Our rooms as a `tardis_rb:room` template loader, so their TARDIS can grow our Create room, dead-TARDIS wreck room, etc. Architect/Regenerator stay ours (theirs has no equivalent) |
| Dead TARDIS, progression, repairs, research, unlocks, energy, engine | None (their seed grows a whole working TARDIS) | Stays ours, laid over their machine: abilities gated by our record of that TARDIS. Ops/commands still override everything |
| Console (six stations, tiers, styles), flight controls | Eleventh Doctor console, flight events, `console_layout` data | Stays ours. Our controls can raise their flight events where both exist (register our own `TardisFlightEvents` with our control ids) |
| Vortex flight, wormholes, crash landings, health | Flight events with hull damage | Stays ours; their hull damage could feed our health |
| Free flight, space, gravity, solar system | Manual flight with native physics | Stays ours; needs a check that both don't fight over the same box |
| Time travel, recorder, paradox, Chrono-Glasses, Time Watch | None | Stays ours; works on any TARDIS through the bridge |
| Destinations, dimension jumps | Navigation (any dimension, coordinates) | Ours for picking, theirs for the landing when it's their machine |
| Companions/permissions | `TardisCompanions` | Theirs (register our own permissions, e.g. "repair", "time travel") |

## The bridge (phase 1, next step)
One interface of ours, `TardisHost` (in `tardis`, later maybe `api`): where the box is, its interior level, owner and
crew, whether it is in flight, and actions (travel to, open/close door). Two implementations: our own record, and
`compat/cyberman/CybermanHost` wrapping their `Machine` (polling its phase into our events). Time travel, energy,
progression and the console talk only to `TardisHost`, so they work on both TARDISes "alongside", and switching which
one is the main machine later is one switch, not a rewrite.

## Phases
0. **Done in this PR**: private dependency, `compat/cyberman` entry point, faction bridge for Cyber mobs, this plan.
   Verified 2026-12-11: `:tardis:runGameTestServer -Pcyberman` boots with The Cyberman Mod loaded (its GeckoLib and
   mixins too) and all 95 GameTests pass. The faction bridge itself was not tested in play yet.
1. `TardisHost` + both implementations; our time travel and energy reachable from their TARDIS's monitor or a block.
2. Our rooms as their interior template type; our companion permissions in their registry; our flight events.
3. Decide per system whether ours or theirs stays (Kayla's call, one card per system), then remove the loser.

## Risks to check before phase 1
- **Day time and weather per dimension**: their mixin gives every natural, bed-working dimension (Middle-earth, Roshar)
  its own clock and rain, separate from the Overworld. Our `WorldClock`, seasons, weather and Stormlight highstorms
  must be checked against that in Kayla's merged build.
- **Immersive Portals pinned to exactly 6.0.7** (`[6.0.7]`) and carried inside their jar. Our `-PipJar` Sodium fork for
  Iris may not satisfy that range: check the fork's version before the pack updates.
- **Protection mixins** in their TARDIS interiors (game mode, block placing/using, buckets) apply only in their interior
  dimensions; our interiors are separate dimensions, so no clash expected, but check when our rooms grow inside theirs.
- **Their seed** hands out a working TARDIS in a minute; with our progression that skips the whole repair game. Decide
  whether to gate it (data recipe change or our unlock) once the machine decision is made.
- **Alpha churn**: pin the version in `tardis/gradle.properties`; after each update, compile and run GameTests with
  `-Pcyberman` before the pack updates.
