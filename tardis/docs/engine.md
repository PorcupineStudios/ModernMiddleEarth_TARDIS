# TARDIS: the engine (furnace-boiler) and its ports
Read when: the engine under the Create room's console, its ports, `engine/`, `tools/engine_room.py`.
Plan and phases: `docs/plans/engine-room-and-rooms.md` (Kayla 2026-12-09). Built: phases 1 (look and places), 2 (fuel,
water, steam, charge) and 3 (SU in and out).

- **Engine** (`engine/EngineBlock`): two blocks on the console's axis in the Create room, `engine` (the firebox, on
  the pit floor at 0,-5,0) and `engine_top` (the drum, 0,-3,0); invisible `core_casing` fills the rest of 3 x 3 x 4.
  and `engine_neck` (0,-2,0, the steam column up to under the grating, Kayla: "add something that connects the
  boiler to the console"). Clicking any of it opens the repairs tree, as the repair core does in the Capaldi room.
  The models reach a block past their own (elements -16..32): one riveted copper octagon from the pit floor up
  (8 slabs, one per side, and a cap; turning whole squares makes a star), the firebox cut into its front (Kayla:
  "blends seamlessly to the copper"): a recessed mouth with a coal bed glowing (emissive), a brass lip, hinges and
  the door swung open, an ash pit behind grate bars; brass bands, a gauge, the column with two side pipes. `tools/engine_room.py` draws every face's texture at the face's own size.
- **Pit**: |x|, |z| <= 3 round the engine, floor y -6, steps down from the south; the platform's posts go down to it.
  The Create room is therefore 2 deeper (corner -15,-6,-15). Console rooms are now placed by their console:
  `Interiors.offset(template)` puts the template's console block on `interior.console` (`room_offset` only for a
  template without one), so a room can reach as deep as it likes.
- **Ports** (`engine/EnginePortBlock`, a kind each, FACING = front): fuel hatch, water inlet, steam outlet, drive
  input, drive output, on the lower deck against the walls (`create_room.py PORTS`). Each has its own run (railway
  casing for fuel, copper casing for water and steam, andesite casing for drive) set flush in the pit floor (Kayla:
  casings standing on it "crowd for no purpose"), through the pit wall and under a grating to the port.
  `Engine.find` = the nearest engine within 16, remembered per port. Test:
  `EngineTests.theCreateRoomHasTheEngineAndFivePortsThatFindIt`.
- **Working** (`engine/EngineBlockEntity` on the firebox, tuning `engine`, off in code, on in `main.json`): fuel
  (furnace burn time) heats; above `boil_heat` water boils to steam; steam charges the TARDIS first
  (`charge_steam_per_tick`, `charge_per_bucket`; kept when the TARDIS is full); the rest waits in the drum. Ports
  (`engine/EnginePorts`, capabilities): fuel hatch = item handler, insert only, fuel only; water inlet = fluid
  handler, fill only, anything tagged water; steam outlet = drain only. Steam = `tardis_rb:steam` (`EngineFluids`, no
  block or bucket, tag `c:steam`, texture `block/engine/steam`). The engine finds its TARDIS by plot (`link` for
  tests). Tests: `EngineTests.fuelAndWaterMakeSteamThatChargesTheTardis`, `steamCanBeDrawnFromTheSteamOutlet`.
- **Drive ports** (`engine/DrivePortBlock`, Create `HorizontalKineticBlock`, shaft only out of the front;
  `client/DrivePortRenderer` turns Create's half shaft there): the drive input (`DriveInputBlockEntity`, the Kinetic
  Port's tier 1) costs `drive_in_stress` SU per RPM and charges the engine's TARDIS |RPM| x
  `drive_in_charge_per_rpm_second` a second; the drive output (`DriveOutputBlockEntity`, a generator) turns at
  `drive_out_rpm` with `drive_out_capacity` SU per RPM while the drum gives it `drive_out_steam_per_tick`.
  Stress values registered in `compat/create/CreateCompat`. Both kinds of port share `EnginePort`. Tests:
  `EngineTests.theDriveInputChargesTheTardisByRotation`, `theDriveOutputTurnsOnSteam` (a creative motor).
