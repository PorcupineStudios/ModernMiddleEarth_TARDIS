# tardis_rb as an addon of The Cyberman Mod (2026-12-11)

Kayla (2026-12-11): "start refactoring most of my Tardis mod as an addon to Cybermen mod (also add Cybermen mod as a
private dependency)", running "alongside" for now. The Cyberman Mod: Modrinth `the-cyberman-mod`, mod id `cybermanmod`,
0.0.1B-6-ALPHA, MC 1.21.1 NeoForge, All Rights Reserved, no public source. Everything below comes from reading that
jar (decompiled locally, never committed).

## Decision: which parts come from which mod (Kayla, 2026-12-11)
"I want parts of theirs and parts of mine. My interior and probably my console controls, their flight and exterior and
door logic."

| From The Cyberman Mod | From tardis_rb |
|---|---|
| Exterior (police box looks, `tardis_exterior` data, materialising) | Interior: rooms, Create room, dead-TARDIS wreck, engine, Architect, Regenerator, ducts |
| Door (exterior and interior door, the see-through portal, lock, key) | Console and its controls (stations, tiers, styles) - "probably", confirm once it works |
| Flight (take-off, flight events, navigation, landing, manual flight) | Progression, repairs, energy, time travel, space (layered over their machine) |

How the two meet, all through public parts of their mod (no mixins):
- **Interior**: we register our own interior template type (`TardisInteriorTemplateLoaders.register`, type
  `tardis_rb:structure`) and ship `cybermanmod:tardis_interior` data entries that use it. Their TARDIS then builds our room
  in its own interior dimension, with their interior door block where our room's entry door is.
- **Console to flight**: our controls call their public flight API: set the destination on their machine, start the
  take-off procedure, and `TardisFlightProcedure.press(player, machine, role)` with the role each of our controls
  stands for (throttle, handbrake, regulators...). Which of our controls stands for which role is data.
- **Our systems on their machine**: progression, repairs and energy read their machine's state through our own
  `TardisHost` interface (below) and can refuse a take-off by not pressing for the player; ops and commands override.

## What "private dependency" means here
- `tardis/build.gradle`: fetched from Modrinth's maven at build time (`compileOnly` + dev `runtimeOnly`). Never in the
  repo, never jar-in-jar, never shipped. Players (and the pack) install it themselves.
- `neoforge.mods.toml`: `required` since 2026-12-11 (Kayla: "everything should use their Tardis"), ordering `AFTER`.
- Immersive Portals is THEIR patched 6.0.7 from inside their jar (Kayla, 2026-12-11: "we need to use their immersive
  portals design instead of the standalone immersive portals"): the build unpacks it to compile against
  (`unpackCybermanIp`) and no standalone IP is a dependency any more. The pack must not carry a standalone IP jar.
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
| Police box, door, see-through Immersive Portals door | Exteriors + `TardisPortals` (IP too) | **Theirs** (decided). Our exterior looks could become `tardis_exterior` data later, but those need GeckoLib geo models |
| Interior dimension, rooms, Architect, empty shells, ducts, Regenerator | Interior dimension per TARDIS, `tardis_interior` + hallways, Architecture | **Ours** (decided), grown inside their TARDIS through a `tardis_rb:structure` template loader. Architect/Regenerator stay ours |
| Dead TARDIS, progression, repairs, research, unlocks, energy, engine | None (their seed grows a whole working TARDIS) | Stays ours, laid over their machine: abilities gated by our record of that TARDIS. Ops/commands still override everything |
| Console (six stations, tiers, styles), flight controls | Eleventh Doctor console, flight events, `console_layout` data | Stays ours. Our controls can raise their flight events where both exist (register our own `TardisFlightEvents` with our control ids) |
| Vortex flight, wormholes, crash landings, health | Flight events with hull damage | Stays ours; their hull damage could feed our health |
| Free flight, space, gravity, solar system | Manual flight with native physics | Stays ours; needs a check that both don't fight over the same box |
| Time travel, recorder, paradox, Chrono-Glasses, Time Watch | None | Stays ours; works on any TARDIS through the bridge |
| Destinations, dimension jumps | Navigation (any dimension, coordinates) | Ours for picking, theirs for the landing when it's their machine |
| Companions/permissions | `TardisCompanions` | Theirs (register our own permissions, e.g. "repair", "time travel") |

## The bridge (phase 2)
One interface of ours, `TardisHost` (in `tardis`, later maybe `api`): where the box is, its interior level, owner and
crew, whether it is in flight, and actions (travel to, open/close door). Two implementations: our own record, and
`compat/cyberman/CybermanHost` wrapping their `Machine` (polling its phase into our events). Time travel, energy,
progression and the console talk only to `TardisHost`, so they work on both TARDISes "alongside", and switching which
one is the main machine later is one switch, not a rewrite.

## Phases
0. **Done in this PR**: private dependency, `compat/cyberman` entry point, faction bridge for Cyber mobs, this plan.
   Verified 2026-12-11: `:tardis:runGameTestServer -Pcyberman` boots with The Cyberman Mod loaded (its GeckoLib and
   mixins too) and all 95 GameTests pass. The faction bridge itself was not tested in play yet.
1. **Our interior in their TARDIS** (built 2026-12-11): `compat/cyberman/CybermanInteriors` registers template type
   `tardis_rb:structure` (one of our structure files, placed at their machine's origin, our interior door taken out);
   data `data/tardis_rb/cybermanmod/tardis_interior/` (Create, wrecked and Capaldi console rooms; their door in our
   doorway facing north into the room, spawn just inside). It shows up in their interior picker. GameTest
   `CybermanTests.theirTardisGrowsOurConsoleRooms` (every `tardis_rb:` entry) passes. Not seen in a client yet: whether their door model fits our doorway. 
2. **One of our records per TARDIS of theirs** (built 2026-12-11, `compat/cyberman/CybermanLink`): made the first time
   something of ours asks for it, linked in `moduleData("cybermanmod").machine`; `Interiors.at` finds it from any block
   in their interior (new `Interiors.addLocator`), so our console, engine, repair station and Architect screens work
   there. Their machine is the truth for where the box stands: copied into the record each second while landed. Our own
   ways of moving the box never touch it. Not yet: a `TardisHost` interface over both (only needed once a second
   system must tell the two apart); the record is separate from any TARDIS of ours the same player already owns, and
   `TardisManager.of(player)` returns whichever came first.
3. **Our console drives their flight** (built 2026-12-11, `compat/cyberman/CybermanConsole`, through the new
   `ConsoleControls.addRoute` and `ConsoleControls.aim`). Their throttle lever refuses to start unless their own
   buttons stand in the room, but what it does is public, so our take-off lever does it: aims as our console always
   does (course, destination dial, land on ground, facing, fast return), sets that as their destination, starts their
   `prepare_flight` checklist. With none of their buttons in the room every checklist is their six regulators plus the
   throttle; while one runs, our controls listed in data `tardis/cyberman_roles/console.json` press those roles
   instead of doing their own job (handbrake, phase lever, thrusters, land, relative, randomiser; the take-off lever is
   the throttle), and the console says which of ours come next. The door control works their door; phase, thrusters
   and piloting are refused. GameTest `CybermanTests.ourConsoleStartsTheirFlight`: our lever starts their checklist,
   our controls finish it, their TARDIS takes off. Found while testing: with none of their buttons in the room their
   checklists shrink to the throttle alone (their `definition` fills from the console profile's buttons, and our room
   has none), so today a flight is our take-off lever to leave and again, when their landing checks come up, to land;
   the regulator roles only come into play once the interior's `flight_profile` lists buttons.
   **Landing and time travel** (built 2026-12-11, Kayla: "ignore fuel for now, focus on landing and time travel"):
   at take-off the moment our time controls aim at is fixed (`TimeTravel.fixTarget`) and their destination becomes that
   moment's past world (`TimeTravel.landingLevel`), held open while their box is under way (`PastWorlds.hold`, from
   `CybermanLink.holdDestination`). When their box lands somewhere new, `CybermanLink.sync` calls the new
   `TimeTravel.arrive` with everyone in their interior, as our own flights do. Their interiors are timeless
   (`PastWorlds.addTimeless`), and `TimeTravel.console` finds our console in their interior (`addConsoleLocator`,
   remembered on the first click). GameTest `CybermanTests.theirTardisLandsInThePast`: aimed at the world's first
   moment, it takes off, lands in that past, and the pilot aboard is in that moment.
   Also fixed on the way: Immersive Portals 6.0.7 renumbers dimensions by removing from the map it iterates, which
   crashed the server when their interiors had unloaded and a past then closed; `compat/immportals/PastDimensions`
   now takes gone dimensions out first.
   Not yet: fuel (Kayla: later), our exterior windows in their interior (they look out of where the record says the
   box stands, drawn as our police box's windows).
4. **The starting TARDIS is theirs** (built 2026-12-11 after Kayla found her crash-site TARDIS still had our exterior;
   `compat/cyberman/CybermanCrashSite` through the new `CrashSite.addPlacer`): with their mod installed, the crash
   site places their police box and door with our wrecked console room inside (`tardis_rb:wreck_console_room`),
   linked to the wreck record, so repairs, energy and our console apply. Their machine's owner is the nobody-id until
   the first player stands inside, who claims both (untested in play). If their TARDIS can't be made, ours lands.
   GameTest `CybermanTests.theCrashSiteIsTheirTardis`.
5. **Everything is their TARDIS** (built 2026-12-11; Kayla: "get rid of our Tardis as a block. everything should use
   their Tardis (exterior). we use their dimension as well, but with the option to have our interiors, and allow
   regenerating. Use their flight, but allow their flight to be compatible in our vortex ... we need to use their
   immersive portals design ... their Tardis needs to be able to go through space and wormhole portals"):
   - Their mod is **required**, and Immersive Portals is their patched 6.0.7 from inside their jar (build unpacks
     their jar-in-jar to compile against; no standalone IP). The pack must not carry a standalone IP jar.
   - **Exterior**: `block/Exteriors` places through a `Shell`; `compat/cyberman/CybermanShell` stands their exterior,
     bound to the machine linked to our record (made the first time, with one of our rooms: data
     `tardis/cyberman_rooms`, Capaldi when claimed, the wreck room when not), lands it with their rematerialisation,
     turns it so its doors face our way (their heading is the model's; read back from their portal frame), and while
     our flight carries it (vortex, loose, wormhole) holds the machine in their IN_FLIGHT phase as a manual flight with
     no landing asked. Our police box block is only the fallback with no shell; one in a saved world turns into theirs
     when its chunk loads. Their old interiors are not moved: an old world's TARDIS gets a fresh interior of theirs
     with our room, and what was in our old plot stays there.
   - **Doors** (`Doors.addHost`): their doors on a standing box; our doorway still follows a loose box, to the room in
     their interior.
   - **Interiors** (`Interiors.Home`: level, origin, spawn, room): our rooms, Architect, Regenerator, time travel,
     sounds and the crew list find a record's interior in their dimension. Their interiors share one dimension
     (`cybermanmod:tardis_interiors`), a cell each; the record for a spot is the machine whose cell middle is
     nearest. The Regenerator rebuilds from the room it was built from and leaves their blocks (door, monitor) alone.
   - **Their flight in our vortex** (`CybermanVortex`): our lever starts their take-off and remembers the course; once
     their box is in flight, the crew member at the lever flies it down our vortex (arcs, wormholes, crash landings),
     their checklist held off; the vortex lands it through the shell, ending their flight with their
     rematerialisation. With nobody at the lever, the vortex off, or the hop/jump not unlocked, their own flight lands
     it. The loose box draws as their exterior model (`compat/cyberman/client/CybermanClient`, their renderer on a
     stand-in block entity, as their own flying box does).
   - **Space** (`CybermanSpace`, `SpaceTravel.Carrier`): their flying box, pilot riding, goes up into the orbit layer,
     round the globe and down like any loose entity; it can't climb past build height, so it goes up `below_top`
     blocks under the top (data `tardis/cyberman_space`). Each move updates their machine's dimension.
   - **Flying by hand** (Kayla 2026-12-11: "make sure my controls hook into their mod's flight"): our flight yoke
     (`pilot`) and thrusters switch call their `TardisManualFlight.start`, as their manual flight panel does: the box
     lifts off as their flying entity with the crew member riding it, steered and landed with their flight keys.
     Their checks apply (doors shut first, hull 20+, companion permission, room to lift off).
   - **Chameleon circuit** (Kayla 2026-12-11): the Outside station's chameleon dial, reset button and lever pick and
     put on one of their exteriors (their XP unlock); notes in `tardis/docs/console.md`. PR 246 is merged into this
     branch for its console spacing.
   - **Crew and hull** (Kayla 2026-12-11: "continue meshing the mods together"): their companions are our crew
     (`CybermanCrew`): our record's owner and crew follow their owner and companion list each second, and our rights
     (`core/Crew`: console, repair, rooms) ask their permissions, the console their "Operate TARDIS controls", repair
     and rooms two permissions of ours added to their companion screen. One hull (`CybermanHull`): their 0-100 hull
     and our health are one share; whichever changed since the last look sets the other. Tests
     `theirCompanionsAreOurCrew`, `theirHullIsOurHealth`; 109/109 pass.
   - GameTests: `everyBoxIsTheirsWithOurRoomThatRegenerates`, `theirFlightGoesThroughOurVortex`,
     `theirFlyingBoxGoesUpIntoSpace`, `ourYokeFliesTheirBoxByHand`, `ourChameleonCircuitChangesTheirExterior`;
     107/107 pass with 246 merged in.
   - Not yet: while their box flies, our record still holds where it took off (the monitor says "landed"); the
     `TardisHost` interface of the bridge section is not built (each concern has its own hook instead: `Exteriors.Shell`,
     `Doors.Host`, `Interiors.addHome`, `Crew.Judge`, `Chameleon.Circuit`, `SpaceTravel.Carrier`).
   - Not yet / untested: nothing seen in a client (their model on our loose box, door facing, space with a real
     client); our loose box (free flight) doesn't go up into space yet (piloting needs the camera carried too);
     exterior looks from repairs don't change their model; `Protection` still compares against the tuning's room;
     fuel (Kayla: later).

6. **Solid foundations** (2026-12-15; Kayla: "make my tardis mod and the cybermen mod extremely compatible ... focus on
   solid foundations rather than adding anything new"):
   - **One destination** (`CybermanCourse`; "making our xyz controls work even though theirs uses a textbox"): our
     coordinate levers, dimension dial and facing compass write their aim onto their machine (`selectedDimension`,
     `selectedPos`, `selectedHeading`) as they turn (`ConsoleControls.addCourseListener`, run after every click the
     console handles itself), so their monitor, their throttle and our take-off lever fly to the same place. The last
     one set wins: what we wrote is kept in the record (`moduleData("cybermanmod").course`); when their destination
     differs from it, someone set it on their side (monitor text box, their buttons) and our take-off lever flies
     that, and our monitor's Where/When sides say "Monitor set ... (flown next)", until our controls move again.
     Following never loads terrain (`ConsoleControls.aim(..., loadTerrain false)`: land-on-ground only finds the
     ground in loaded chunks; take-off finds it properly). Our monitor's Outside side shows their phase and hull
     (`ConsoleControls.addReadoutPart`), fixing "the monitor says landed while their box flies".
   - **A control of ours for each of theirs**: their checklists (`TardisFlightEvents`) ask for throttle, handbrake,
     phase, vector, stabiliser, drift, return and six regulators. Ours, in `tardis/cyberman_roles/console.json`:
     take-off lever, handbrake, phase lever (back on Go), new vector and drift levers flanking the handbrake, new
     stabiliser dial by the phase lever, fast return, and a new regulator bank (six buttons, on When: Go is full at the
     shared control scale). The old map that made the land switch, relative switch and randomiser into regulators is
     gone. New controls use `role_*` actions (`ConsoleControls.isRole`): they only answer a checklist and say "No
     flight check is waiting" otherwise; the stabiliser with an iron ingot patches the hull 10 while landed, as
     their stabiliser does. Their own rooms' checklists only include controls their scanner finds as blocks, so in
     our rooms their prepare/landing checks are still the throttle alone and transit checks don't come up; the
     controls are ready for whenever they do (players placing their control blocks, a later flight profile).
   - **The door fit** (Kayla: "doesn't have empty space around the sides"): their interior door's leaves stand a
     little back in our one-block doorway and are narrower than it, so the open alcove behind our old door showed
     round them. The Create room (and the wreck made from it) now has solid casing behind the doorway, as their own
     rooms have; the Capaldi room was already backed. Existing interiors get it with the Regenerator. In-game
     shots: `tools/cyberman_shots.py` (project files `cyberman-addon/door/`).
     That only backed the door: the slot beside and above the leaves was still open, because the leaves are
     narrower and shorter than the block their door stands in and no block can fill part of it (Kayla: "the gap is
     still there"). `compat/cyberman/client/DoorSurround` (called after their door renderer by a client mixin that
     is optional, so a change in their alpha only turns it off) draws each solid neighbour of the doorway on into it
     up to the leaves, measured from their model closed, so every exterior the chameleon circuit picks fits and any
     room's wall material is used. It never draws into a real block over the door.
     Kayla then saw "dithering": the pieces' faces shared the wall's plane (now set back 1/64 from it and from the
     leaves), and Create's brass is a connected texture whose particle sprite is the whole tile sheet, so the pieces
     take each side's texture from the wall model's own quad on that side. Not drawn during their portal mask pass.
     Close-up shots `edge_left`/`edge_right` in `tools/cyberman_shots.py`.
     Then "still not seamless with the blocks": a strip of a block's texture beside the leaves showed as a second
     border. Now the wall's room-facing faces round the doorway are drawn again 1/256 in front of themselves,
     stretched so each block (and the row over the door) runs to the leaves with its whole texture, lit and shaded as
     the world shades block faces; the depth boxes keep only the reveal faces seen past the leaves.
     Kayla 2026-12-16: "it looks out of place, maybe make a custom entrance model?". Replaced by an entrance: a frame
     built round the measured leaves (posts on plinths, a head with a ledge, standing out of the wall; a dark iron
     reveal behind). Sizes and textures: `assets/tardis_rb/entrance/default.json`, written with the textures by
     `tools/entrance.py`. Next if wanted: a style per room, or Kayla's own Blockbench parts.
   - **Stability**: the per-tick jobs on their machines (vortex, sync, crash site) and each record's sync run guarded
     (`CybermanLink.guarded`): an alpha update that breaks one logs once a minute instead of crashing the server
     every tick; a failing console route answers the click instead of throwing out of the network handler; the hull
     share skips a TARDIS with no health yet (it divided by zero); our console is only read where its chunk is loaded.
   - GameTests: `everyFlightRoleHasOurControl`, `ourCoordinatesAreTheirDestination`, `ourFlightChecksAnswerTheirEvents`.
7. **Our own exteriors** (2026-12-17, Kayla: "can you make a steampunk exterior"): exteriors are their data, so ours
   are `data/tardis_rb/cybermanmod/tardis_exterior/<id>.json` with a GeckoLib model, door animations and textures in
   `assets/tardis_rb/{geo,animations,textures}/tardis/`. The first, **Steampunk** (`tardis_rb:steampunk`), is written
   by `tools/steampunk_exterior.py` (our own art: dark iron columns and plinth, riveted copper walls with brass bands,
   oak and brass doors with porthole windows, a glowing vacuum-tube sign, gauge, valve wheel, exhaust pipe and
   chimney, stepped roof with a cog-ringed lamp; glass glows through `emissive_texture`). Rules for any exterior:
   - Door leaves are bones `doorleft`/`doorright` (their names); the door is the same size outside and in (15 x 30
     pixels here), or the Immersive Portals view through it is scaled. Interior doors are the leaves only, standing
     5 pixels into the doorway block like theirs; our entrance frame (`DoorSurround`) is built round them.
   - Their mod read an exterior's model and animation from its own jar only (a class resource), so every other mod's
     exterior was "missing geometry" and their box wore the TT Capsule. Fixed by two optional common mixins
     (`DoorGeometryMixin`, `TardisExteriorsMixin`) asking `compat/cyberman/ModAssets`, which reads `assets/` from any
     mod. Not covered: OBJ meshes (`obj_model`) of other mods, read by `TardisModelHitboxes` the same way.
   - `/tardis disguise <exterior>` puts one on your TARDIS (free, as commands are). GameTest
     `ourSteampunkExteriorIsOneOfTheirs`; in-game shots `tools/exterior_shots.py` (project files
     `steampunk-exterior/`).

## Risks
- **It crashes in Kayla's profile today** (found by the install thread, 2026-12-11): 0.0.1B-6-ALPHA's Create:
  Aeronautics/Sable support (`cybermanmod.aeronautics.mixins.json`, applied whenever Aeronautics is installed) needs
  an Immersive Portals class, `PortalChunkTracking`, that no released IP has. It is set aside in her profile until a
  newer Cyberman Mod or no Aeronautics. Cause found the same day: the mod carries its own patched IP inside its jar
  (`META-INF/jarjar/immersive_portals-6.0.7.jar`, built 2026-10-25, has `PortalChunkTracking`); a standalone IP jar in
  the mods folder wins over it. With that bundled IP as the only IP (`-PipJar=<extracted jar> -Pcyberman
  -Paeronautics`) the GameTest server boots, and only `stationOrbitKeepsItsFloorDown` fails, as it does with
  `-Paeronautics` alone. Workaround: no standalone IP jar in the pack (costs the Sodium-fork IP used with Iris;
  client untested).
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
