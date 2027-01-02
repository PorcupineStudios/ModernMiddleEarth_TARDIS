# Plans and roadmaps

Every plan and roadmap for the project lives in this repo (Aaron, 2026-11-20). Edit them here. Don't keep a plan only
in a claude.ai doc or artifact: Claude sessions often cannot open those.

| Plan | File |
|---|---|
| Colony core, hired units, multiplayer, colonists (2026-11-10) | `docs/plans/colony-core.md` |
| Roads that change: caravans wear paths, waymakers build roads, tunnels (2026-11-20) | `docs/plans/roads.md` |
| TARDIS free flight (built in slices 2-4) | `tardis/docs/free-flight-plan.md` |
| LOTR feature audit: every LOTR 1.7.10 class sorted into a feature, with its port status and the biggest gaps (2026-11-26) | `docs/plans/lotr-feature-audit.md` |
| Read LOTR's files from the player's jar instead of shipping them: what's left and the steps (2026-11-27) | `docs/plans/legacy-jar-references.md` |
| User stories for the partial and not-started work in every plan and design doc, with done-when, size and status (2026-11-27) | `docs/plans/user-stories.md` |
| Rivendell as a hidden valley: the landmark terrain, falls, ways in, the Last Homely House and structure rules (2026-11-30) | `docs/plans/rivendell.md` |
| Atmosphere and visual effects built for both the vanilla pipeline and Iris shader packs; terrain rules without structures (2026-11-30) | `docs/plans/atmosphere-and-terrain.md` |
| Regional visuals under shader packs: how Iris and Complementary treat a mod's effects, how other mods do it, what we build (2026-11-30) | `docs/plans/shader-visuals.md` |
| Palantíri: seven seeing-stones plus crafted ones, vague and clear visions, battles of wills, the Eye (2026-12-01) | `docs/plans/palantiri.md` |
| Weather that moves: a simulated atmosphere over the map, storms steered by the wind and turned by mountains, rain shadows, local weather for players (2026-11-30) | `docs/plans/weather.md` |
| Seasons: research on season mods to build on; weather, snow and ice, colours, shaders and textures through the Shire Reckoning year (2026-12-01) | `docs/plans/seasons.md` |
| Climate hooks: Tolkien's weather researched, every armour set and race rated, food and drink, crops, hard winters, the lands' own weather (2026-12-02) | `docs/plans/climate-hooks.md` |
| Time travel on 1.21.1: review of the 1.7.10 addon (inaccuracies, bloat, memory), the new design (shared clock with seasonal days, time layers, weather runs, alignment through time), what is in and left out (2026-12-02) | `docs/plans/time-travel.md` |
| Half-life ores: review of the 1.7.10 numbers, a Middle-earth redesign (the fading of the Ages), values and costs spaced along the TARDIS stages, played-time clock (2026-12-02); built, section 6 | `docs/plans/half-life-ores.md` |
| Past worlds (a portal in the past leads to the past of the other dimension, Immersive Portals included) and paradox (open rules, consequences that build, a harder escape through the vortex) (2026-12-02); built with the full block recorder | `docs/plans/past-worlds-and-paradox.md` |
| The Goblin King fight: start/stop hooks, sweeping attacks, climbing hordes, phases, multiplayer (2026-12-02) | `docs/plans/goblin-king-fight.md` |
| The Goblin Town chase: the town hunts you to the way out, waves ahead and behind, leaps and climbs, bridges cut (2026-12-02) | `docs/plans/goblin-town-chase.md` |
| Ring Realms, the colony and kingdoms mod (a fifth mod): races, needs and mood, policies, rule blocks, research, economy, caravans, influence, war and sieges, diplomacy, dimensions; phases 1 (one colony's survival) and 2 (research and machines) built 2026-12-03 in `ringrealms/` | `docs/plans/ring-realms.md` (Aaron's answers: `ring-realms-interview.md`) |
| Ring Realms shared routes (trunk paths, path budget) and real work (quarries dig, land yields what is really there, owed work done on arrival) | `docs/plans/ring-realms-real-work.md` |
| Ring Realms workplace chests, storehouses and couriers (depots, requests and offers, round trips, chests mirrored) | `docs/plans/ring-realms-logistics.md` |
| Ring Realms phase 4: markets the owner trades at (policies), regional goods per land, caravan prefabs in rules, roads and bridges | `docs/plans/ring-realms-trade.md` |
| Ring Realms watch parity (core rule: watching changes nothing): one work ledger for bodies and the step, fields on one clock, caravans gathering and seen on their route | `docs/plans/ring-realms-watch-parity.md` |
| Virtual playthrough (2026-12-11): what a survival player can't reach across all mods (Ring Realms start, no zinc in Middle-earth, rifts, command-only milestones, boss trigger, NPCs that never spawn, colony upgrades), ordered by how badly it blocks | `docs/plans/virtual-playthrough-2026-12-11.md` |
| Ring Realms virtual playthrough (2026-12-11): the mod traced as a survival player; two colony systems ship, no Town Hall recipe, LOTR furniture not counted, random-race newcomers, unreachable Royal Charter | `docs/plans/ring-realms-playthrough-2026-12-11.md` |
| Ring Realms player's-eye audit (2026-12-04): the experience so far, what holds it back, proposals from a first-hour fix to threats, visitors and earned prestige | `docs/plans/ring-realms-player-audit.md` |
| Ring Realms next to other colony mods and games (2026-12-18): MineColonies, Millénaire, MCA, TekTopia, Recruits; RimWorld, Banished, Dwarf Fortress, Frostpunk, Manor Lords; rules to add (births and families, seasons, threats, requests, building designs) and screens to rework (work page, explained numbers, laws book, research tree) | `docs/plans/ring-realms-comparison.md` |
| Ring Realms screens and buildings without a wiki (2026-12-06; Ledger, key, auto-measure and plaque labels built 12-07): a Ledger item and key for the colony screen, plan-first plaques with live requirements and room outlines, auto-measure, in-world labels, plain clicks on colonists and merchants, a self-ticking first-steps list | `docs/plans/ring-realms-ux.md` |
| Ring Realms founding with countries (2026-12-06, Aaron chose 12-07: found a country, join one you are pledged to as its governor, or stay a free town; founding in another country costs alignment): every colony in a country (players' or from data, Middle-earth's through LOTR data), a Charter with a founding screen, later colonies settled by expeditions, territory through the API | `docs/plans/ring-realms-founding.md` |
| TARDIS console redesign: one fixed layout of six stations, control tiers that upgrade with repairs (hard to overpowered), interior styles in the shared API built for a patchwork later (2026-12-08) | `docs/plans/console-redesign.md` (research: `console-redesign-research.md`; why it felt wrong, measured: `console-feel.md`; console rooms measured: `console-room-research.md`) |
| Large creature navigation (shared, in `api`): size profiles, clearance grid and height field, steering, crushing, climbing, flight, for chasmfiends, dragons, stone giants and ents (2026-12-05) | `docs/plans/large-creature-navigation.md` |
| Stormlight Archive (a sixth mod): Roshar as a looping globe, stone ground with stonegrass and crem, Shadesmar as a cartogram of attention, highstorms, flora and fauna, perpendicularities; phase 1 (the world) built 2026-12-04 in `stormlight_archive/` | `docs/plans/stormlight-archive.md` |
| Roshar fauna detail pass: axehounds, chasmfiends, skyeels (rigs, AI, storm reactions, canon review), 2026-12-16 | `docs/plans/roshar-fauna.md` |
| Highstorms in play (2026-12-10, proposal): what the inside of a highstorm is like from the books, and how shelter, push, damage, crem laying, Stormlight refilling and plants and animals should work in Minecraft, with questions for Aaron | `docs/plans/highstorm-gameplay.md` |
| Ink map (2026-12-17): one map for every mod in the API, replacing JourneyMap and Xaero's: explored chunks in ink over each world's painted map, styles, layers and markings, fog of war, waypoints; slice 1 built | `docs/plans/ink-map.md` (how to use: `api/docs/ink-map.md`) |
| Highstorm shelter (2026-12-17): the storm shadow map, one lee-line height per column swept from the east, kept up to date on block changes; shelter, basins, doorways, and the agreed rules for destruction, crem and the Everstorm. Map and player exposure built | `docs/plans/highstorm-shelter.md` |
| Which world is which (2026-12-08, proposal): Middle-earth, Roshar and the vanilla Overworld as fixed dimensions with a start-world setting, instead of world types that replace the Overworld | `docs/plans/world-structure.md` |
| TARDIS engine and rooms (2026-12-09): the repair core as a 3D furnace-boiler under the console, five ports (fuel, water, steam, SU in, SU out) apart from it, preset and hand-built rooms joined by service ducts, no teleporting | `docs/plans/engine-room-and-rooms.md` |
| TARDIS Architect: rearrange the interior's rooms on a grid, corridors as tiles, rooms moved with their contents (2026-12-09) | `docs/plans/tardis-architect.md` |
| TARDIS energy: every cost in kinetic, artron or rift energy; rifts (2026-12-09) | `docs/plans/tardis-energy.md` |
| **TARDIS detector (2026-12-28, not built)**: players find dangers with emitters, swivels, scopes and filters that give one flash when the signal comes back; the owner's port list | `docs/plans/tardis-sensors.md` |
| **TARDIS vortex dangers, hull, shields and torn rooms (2026-12-27, not built)**: why the vortex reaches the engine, nine dangers, 31 kinds of damage, integrity and stability, filtered shields, a pumped hull, airlocks, regrowing rooms | `docs/plans/tardis-dangers.md` |
| **TARDIS dangers, second concept (2026-12-28, not approved)**: a flat space where everything lost lies pressed flat; each place leaves something aboard that goes for the engine | `docs/plans/tardis-dangers-flat.md` |
| **TARDIS engine parts (2026-12-27, current design, not built)**: general parts (tank, pipe, valve, pump, chamber, fins, turbine, gauge) that players wire into contraptions such as an emergency coolant dump, checked in a simulator | `docs/plans/tardis-engine-parts.md` |
| **TARDIS engine loop (2026-12-29, design, not built)**: parts whose shape matters, three grades, and six simulated engines that are each best at something, found by breeding engines and changing the rules for ten rounds | `docs/plans/tardis-engine-loop.md` |
| **Starting the TARDIS engine, gravity feed, fuels and spreading heat (2026-12-29, design, not built)**: a hard startup with each engine's own numbers, scoops before valves before pumps, four fuels, and hot liquid that wears pipes, each simulated | `docs/plans/tardis-engine-startup.md` |
| **TARDIS engine families (2026-12-29, design, not built)**: five different ways to make power (chamber, plates, ember, vortex wheel, ring), and methods for fuel, storage, pumping, cooling, pipes and finding damage that mix freely, simulated over seven rounds | `docs/plans/tardis-engine-families.md` |
| **TARDIS engine layers (2026-12-29, turned down)**: each way to make power as a machine you build from layers, where size, order and use change what it does, after From the Depths' APS cannons, simulated | `docs/plans/tardis-engine-layers.md` |
| **TARDIS one engine (2026-12-29, current engine design, not built)**: no engine types, but sources, machines and stores that share ten values, each source with its own habit (ash, stalling, damp, tuning, knocking); every part has its own limits, and the same trouble breaks the same kind of part and has the same cure, simulated | `docs/plans/tardis-one-engine.md` |
| **TARDIS engine chamber (2026-12-29, replaced by the one engine)**: the burning engine in depth, where every part changes what the others must deal with, followed step by step through adding a blower | `docs/plans/tardis-engine-chamber.md` |
| **TARDIS engine webs (2026-12-29, replaced by the one engine)**: plates, ember, vortex wheel and ring in depth, each going wrong through its own chain reactions, each broken once and saved in several ways, simulated | `docs/plans/tardis-engine-webs.md` |
| **TARDIS thrust and turning (2026-12-29, design, not built)**: the engine only makes power; five ways to push and five ways to turn use it, with kinds, feeds and mounts to mix, and engines that handle swings in use differently | `docs/plans/tardis-moving.md` |
| **TARDIS moving webs (2026-12-29, design, not built)**: the same ten ways to push and turn in depth, each going wrong through its own chain reactions, each broken once and saved in several ways, simulated | `docs/plans/tardis-moving-webs.md` |
| **TARDIS whole ship (2026-12-30, design, not built)**: the shared engine feeding a pusher and a turner through whole trips; an engine that is safe going straight but bursts at a sudden stop, and which ship suits which route, simulated | `docs/plans/tardis-whole-ship.md` |
| **TARDIS cold starts (2026-12-30, design, not built)**: waking the shared engine, what cold does to each part, six engines started by hand and by circuit, staying warm or going cold, and what the start does to which ship is best | `docs/plans/tardis-cold-start.md` |
| **TARDIS calm stretches (2026-12-30, suggestion, not approved, not built)**: places where the vortex hardly moves, a free wheel ship that gets stranded there and four ways out, and why the plates are the part that is too good | `docs/plans/tardis-calm.md` |
| **TARDIS plates: what they cost (2026-12-30, design, not built)**: plates that starve on sudden pulls, get thirsty and need refined fuel, one plate ship followed and saved, and the count of really good engines | `docs/plans/tardis-plates-price.md` |
| **TARDIS engine build tutorial (2026-12-31, design, not built)**: the Doctor Who version built block by block, six joining rules, a simulated run after each part, and how the weak point moves when one part changes size | `docs/plans/tardis-engine-tutorial.md` |
| **TARDIS dematerializing and low power (2026-12-29, design, not built)**: five ways in and out of the vortex, and which parts cope with low power, shut off or get damaged by it | `docs/plans/tardis-dematerializing.md` |
| **TARDIS systems to decide (2026-12-29)**: fifteen systems, what is settled in each, what the owner still decides, and a suggestion | `docs/plans/tardis-systems.md` |
| TARDIS engine (2026-12-27, design, not built): engine, drive, helm, transmission and dematerialiser built from 20 one-block parts that work by touching, as in From the Depths; compass first, then coordinates from dials | `docs/plans/tardis-engine.md` |
| Review of that engine kit (2026-12-27, proposals): why one pattern wins, a comparison with From the Depths, holes in each machine, and tested fixes such as drive coils that fire on a beat | `docs/plans/tardis-engine-review.md` |
| Deep mechanics for that engine (2026-12-27, research and proposals): real machines (accelerators, compound steam engines, ship shafts), gritty engineering games, and tested rules for stages that grow, drive coils in step and shafts that shake | `docs/plans/tardis-engine-mechanics.md` |
| The dead TARDIS: a wreck room and gutted console rebuilt piece by piece, the consciousness that sets its type (2026-12-09) | `docs/plans/dead-tardis.md` |
| Cybermen: a Cyber version of every mob and NPC, skins painted at runtime from each mob's model (9-slice plating, rivets, faces), conversion on kill (2026-12-10); phase 1 built | `docs/plans/cybermen.md` |
| The Nerdverse as a standalone Godot game (2026-12-18, proposal): an original paid game with mod support, engine choices, how each `api/` system carries over, milestones | `docs/plans/godot-standalone.md` |

## Tickets

Work items are GitHub issues in the project "Ring Bearer sprints" (https://github.com/users/PorcupineStudios/projects/1).
An issue body has the headings `### Story`, `### Mod`, `### Done when`, `### Size` and `### Plan it comes from`, and the
labels `story`, `mod:<api|tardis|lotr|harness|ringrealms>` and `size:S/M/L`. New ones go in with Status Todo and no milestone; a
sprint gives them its milestone. Ring Realms' stories are #191 to #232 (`docs/plans/user-stories.md`, RR-). LOTR's missing features (from the audit above) are issues #14 to #72. Filing by
script: `gh issue create --repo PorcupineStudios/ModernMiddleEarth_TARDIS ...`, then `gh project item-add 1 --owner
PorcupineStudios --url <issue>`.

## Still only on claude.ai

These are linked from the CLAUDE.md files, but this session could not open them, so they are not copied here yet.
To bring one in: open it, use Export > Markdown, and save it here under the file name given (or paste it into a
session and ask for it to be saved).

| Plan | Link | Save as |
|---|---|---|
| Shared roadmap, both mods in one order | https://claude.ai/artifact/H9foA8JKxCZEc4ArAyaXjZ | `docs/plans/roadmap.md` |
| Plan review that shaped the roadmap | https://claude.ai/artifact/1BciPgPdz8FbnnamU9E2Rs | `docs/plans/plan-review.md` |
| TARDIS port plan (decisions, progression, phases) | https://claude.ai/artifact/DD8D3rShdupt1xVSpx16XZ | `docs/plans/tardis-port-plan.md` |
| TARDIS code architecture and hooks | https://claude.ai/artifact/ELT5R1mp3XythfpsNpyKJE | `docs/plans/tardis-architecture.md` |
| LOTR class map | https://claude.ai/artifact/KqhSSTCuKXGuwKHBoYJdcu | `docs/plans/lotr-class-map.md` |
| RingRealms colonies (referenced by `lotr/docs/colonies.md`) | https://claude.ai/artifact/VLwZ5N7pkVMJW4PCYXh41G | `docs/plans/colonies-design.md` |
| Creature rigs proposal (referenced by `api/docs/rigs.md`) | https://claude.ai/artifact/SAvtwnRnAbBWj2ZwUMXNbX | `docs/plans/rig-proposal.md` |

When one is copied in, move its row to the table above and point the CLAUDE.md or doc that links it at the file.
| The Cyberman Mod as our base (2026-12-11, proposal): private dependency, what its TARDIS opens to addons, our systems mapped onto it, the `TardisHost` bridge, phases and risks | `docs/plans/cyberman-addon.md` |
