# The TARDIS engine (furnace-boiler) and rooms joined by real lines (2026-12-09)

Kayla, 2026-12-09, on the Create console room: "can you make the basement console (not sure the name) look like a
furnace-boiler ... preferably this would actually be 3d directly underneath the console. There should be a way to
feed SU, take SU, feed Water, take steam, feed fuel. every input/output should have a 'port' that is connected to the
furnace but not actually part of the furnace so the transport-lines aren't crowded. Also we need to figure out how
adding rooms works (i want compatibility for both preset rooms and custom rooms build from hand in survival by
building over the void). we will need a good way to transport items, fluids, and energy between rooms without
teleporting it, it should be uninterrupted lines". Reference: a riveted copper boiler over a firebox with its door
open, a flue going up, pipes and gauges round it.

## 1. The engine: the repair core as a furnace-boiler

The "basement console" is the **repair core** (`block/RepairCoreBlock`, under the console's grating; it opens the
repairs and upgrades tree). In the Create room it becomes the **TARDIS engine**, a 3D furnace-boiler standing right
under the console. Its clicks and its tree stay the same, so nothing about repairs changes.

- **Look per interior style**: the core block stays one block, and its renderer picks a look by the room's style
  (`console_room_create` draws the boiler; the Capaldi room keeps the hex column). A style names its core look in
  data, so Middle-earth and Roshar looks plug in later.
- **Shape** (Create room): the lower deck under the console is dug 2 blocks deeper (a firebox pit, y -6 to -4) so
  the engine is 3 x 3 across and 4 tall: a firebox with a hinged iron door glowing when lit and an ash grate under
  it, a riveted copper drum with brass bands, and a flue that rises through the grating into the console's column.
  A pressure gauge and a sight glass sit on the drum and show the real numbers (heat, water, steam).
- **What it does** (every number in data, `tardis/engine.json`, reloadable):
  - **Fuel** (any furnace fuel; burn time = heat) keeps the firebox hot.
  - **Water** + heat = **steam** in the drum (mB per tick from heat; a drum that runs dry stops making steam).
  - Steam goes, in this order: the TARDIS's own **charge** (steam to artron at a rate, so a fed boiler powers the
    TARDIS), then to the **SU output** (a steam engine: steam per tick for a stress capacity), then out of the
    **steam outlet** for other machines.
  - **SU input**: Create rotation fed in charges the TARDIS directly by stress, as the planned Kinetic Port's tier
    1 (docs/plans/console-redesign.md 5b): below the asked stress it charges slowly, above it quickly. The Kinetic
    Port is folded into this engine.
  - Tiers come from repairs and upgrades (a bigger drum, hotter firebox, SU output's capacity), computed, never
    stored.
- **Steam** is our fluid `tardis_rb:steam`, tagged `c:steam`, so other mods' steam machines take it and give it.

## 2. Ports: one per input and output, apart from the engine

Five port blocks, each its own block on the lower deck, joined to the engine by a fixed run (a riveted conduit for
fuel, a pipe for water and steam, a shaft housing for SU) drawn from the engine to the port. The ports stand spread
round the basement walls, one to a wall bay, so lines to each have room and never cross.

| Port | Takes / gives | Connects to |
|---|---|---|
| Fuel hatch | items in (furnace fuel) | hoppers, chutes, belts, any item pipe (item handler, insert only) |
| Water inlet | water in | any fluid pipe or pump (fluid handler, fill only, water tag `c:water`) |
| Steam outlet | steam out | any fluid pipe (fluid handler, drain only) |
| Drive input | SU in | Create shafts and cogs (a kinetic consumer on its axis) |
| Drive output | SU out | Create shafts and cogs (a kinetic generator on its axis) |

- A port links to the TARDIS it stands in (by plot, as the winder does) and works while the engine is built; a port
  with no engine, or outside a TARDIS, does nothing and says why on hover (Jade).
- Ports are built into the room and protected like the rest of it (they can't be mined); later, a "port" item lets
  a player add more of one kind anywhere in the basement, each with its own run.

## 3. Rooms: preset rooms and rooms built by hand

Today a room is a preset template, bought and built at the end of a lower-deck hallway (`interior/Rooms`); the
interior is one void dimension with a plot per TARDIS 1024 blocks apart, so there is room to build.

- **Preset rooms** stay as they are: bought from the tree, built along the hallways, counted against the room cap.
- **Rooms built by hand** (survival, over the void): players build out from a hallway's open end or any wall into
  the plot's void. See the open question below for how the TARDIS knows about such a room (proposal: a **Room
  Marker** block placed inside it claims the space it encloses, up to a size from the room cap and upgrades; a
  claimed room gets the TARDIS's light, air and time layer, a name in the room list, and counts against the cap).
  Building is limited to the plot (blocks can't be placed past the plot's edge).
- **Lines between rooms, never teleported**: every room is in the same dimension and joined by real space, so items,
  fluids and energy go by real pipes, belts, chutes and cables. To keep them uninterrupted:
  - Every hallway and preset room gets a **service duct**: a 2-wide, 2-deep channel under the floor along its length,
    covered by a removable catwalk grating (players' own to lift, unlike the room's protected blocks), from the
    basement's port bays to each room's far wall. Lines run in the duct and come up through the floor anywhere.
  - Preset rooms' ducts line up with the hallway's, so a room built at the end of a hallway continues the duct.
  - Hand-built rooms start from a duct end (every hallway end and every preset room's back wall leaves its duct
    open), so a player extends it like any other floor.
  - Nothing moves items, fluids or energy between rooms by itself: no linked chests, no wireless power, no ports
    in two places at once.

## 4. Phases (each ends with a GameTest)
1. **The engine's look and the ports' places**: the Create room's deeper pit, the boiler drawn under the console,
   the five port blocks in their bays with their runs. Done when: the room builds with the engine and five ports,
   each port finds the TARDIS and the engine (`EngineTests`).
2. **Fuel, water, steam, charge**: the drum's sim from `engine.json`, the fuel hatch, water inlet and steam outlet
   as capability handlers, steam to charge. Done when: fuel and water put in make steam and raise the charge; steam
   can be drained from the outlet.
3. **SU in and out**: the drive ports as Create kinetic blocks. Done when: a fed drive input charges the TARDIS by
   stress, and the drive output turns a shaft paid from steam.
4. **Service ducts**: ducts in the Create room's hallways and the preset room templates, lined up. Done when: a
   duct runs unbroken from the basement to a built preset room.
5. **Hand-built rooms**: as decided below. Done when: a hand-built room is recognised and a line through the duct
   reaches it.

## 5. Open question for Kayla
- How should the TARDIS know about a hand-built room? Proposal: a Room Marker claims it (recommended), or the void
  is simply free to build with no claim, or a bare preset "shell" room is bought and filled by hand.
