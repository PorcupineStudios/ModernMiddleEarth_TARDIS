# TARDIS: the console model and its controls
Read when: the console block/renderer, console controls (data `tardis/control/`), clicking controls, the course.

- **2026-12-15: flight checks and one destination** (docs/plans/cyberman-addon.md phase 6). Go: drift lever, handbrake,
  vector lever in one inlay; stabiliser + phase lever beside randomiser/fast return. When: regulator bank (six
  buttons). Their actions are `role_*` (`ConsoleControls.isRole`), answered by `compat/cyberman/CybermanConsole` through
  data `tardis/cyberman_roles/`. Hooks for other TARDISes: `addRoute` (take a click), `addCourseListener` (after the
  console's own action; must not load terrain), `addReadoutPart` (change monitor lines); all three are guarded.
- **2026-12-11: chameleon circuit** (Kayla: "add in some additional controls and reorganize our console to fit the
  chameleon circuit"): the Outside station (panel 0) lost the phase key and lever (the box flies by The Cyberman
  Mod's flight; files kept for a later tier). Rim row: door wheel, facing compass, thrusters + flight yoke (both start
  their manual flight). Row above: chameleon dial (`chameleon`, sneak back), reset button (`chameleon_home`: dial back
  to the worn disguise), chameleon lever (`chameleon_set`). `console/Chameleon` is the socket: a `Circuit`
  (`addCircuit`) lists disguises, the one worn, and puts one on; `compat/cyberman/CybermanChameleon` offers their
  exterior registry, each unlocked per player for their XP cost (`TardisCustomization.choose`; ops/commands free).
  Only the dial's place is stored (console state `chameleon`). Monitor over Outside: "Disguise  worn > dialled".
  Test `CybermanTests.ourChameleonCircuitChangesTheirExterior`.
- **2026-12-08: redesign, phase 1** (plan `docs/plans/console-redesign.md`): stations, sockets, kinds, styles.
  - **Stations** (data `tardis/station/<id>.json`, `progression/Station`, written by `tools/console_stations.py`): one
    per panel: 0 outside, 1 where X, 2 where Z+Y, 3 go, 4 when, 5 ship. `sockets` (kind, u, v, turn, scale) are the
    fixed layout; `tiers` (lowest first, `requirements`, socket -> control) are worked out each time
    (`Station.tier`: highest whose requirements hold), nothing stored. Phase 1 ships one tier per station; empty rim
    sockets on X and ship wait for Regulate / Prime. Validator: unknown socket/control, kind mismatch.
  - **Controls** name a `kind` (no model/panel/u/v) and optional `notch` (degrees per step). A control any station
    names only appears through its station; controls with their own `model` (monitor, packs) stand as before.
    Parts clicked are the kind's (`handle`, `wheel`, `knob`, `button`, `switch`, `drum_1..3`, `slot_0..19`, `screen`).
    The schema chooser became four buttons (`room_prev/next/build/info`), the twin gauge two gauges.
  - **Styles**: `console/ConsoleStyles.style(tardis, part)` (part `console/panel/<k>`; resolvers can register, else
    tuning `console.style`, default `tardis_rb:create`): patchwork-ready. `Shown.style` + `model` = kind; the client
    maps kind -> model with `assets/<ns>/console/style/<style>.json` (`ControlModels.get(Shown)`), falling back to
    the Create style; each model names its own texture. Kinds: `tools/console_kinds.py` (13 Create kinds, preview
    `tools/console_kinds/create_preview.png`). Moves to the shared API in plan phase 4.
  - Monitor readout follows the stations (home side 1 = X). `tools/console_layout.py` is retired (it would delete
    the station controls).
  - **Bigger Create body** (chosen 2026-12-08: "Bigger console, about 3.6 blocks"): `tools/create_console.py` writes
    `console/create.json` (body, own rotor glass/column with `body_texture` `textures/entity/console/create.png`,
    panels 1.8 out, 1.34 deep, rim lip at y 0.98; ceiling rings, arches and monitor copied from capaldi.json). The
    style file's `body` picks it; `ConsoleBlockEntity.style` (synced, `ConsoleStyles.BODY`) tells the client which.
    Hull: 24 `console_hull` cells (5 x 5 ring, apothem 1.74, 16 px) in `capaldi.py` and `ConsoleHullBlock`;
    `ConsoleLayout.RADIUS` 2.2. Controls now stand at 0.7-1.0 scale. Pictures without the game:
    `tools/console_preview.py` -> `tools/console_stations/preview_*.png`. Untried in a real client.

- **2026-11-08: blank slate + themed sides** (Aaron: "a plain texture ... a blank slate for us to add the controls on
  top ... hit boxes that are WAILA compatible"; "each side of the console should have a theme and the monitor should
  say different things depending on what console side its at"; then the sides: "1. X coords (see tardis mod 1.7.10
  for the XYZ coord controls) 2. Z coords 3. Dimension + Time controls 4. Exterior controls (facing direction,
  dematerialization, entity, physics object) 5. Y + save/load coord controls 6. Room controls", plus "additional
  controls in each side that are the exception to the rules"; "Feel free to make new models").
  - `tools/capaldi.py` leaves the hand-built model's controls out (all but the monitor `ctl_screen_1`) and gives the
    body `textures/entity/capaldi/console_plain.png` (one colour). It also writes each panel's frame (`panels`:
    origin = middle of the outer edge on the top, right, normal, down-slope; the top rises 15 degrees (Create body; 21.6 on Capaldi) from the
    outer edge at 1.31 blocks from the rotor axis) and the monitor's stand (`monitor`: tilt, lift, inward).
  - `tools/console_layout.py` places the small models (`docs/flight-controls.md`, 39 now) on the sides and writes
    the control data files (old ones deleted), lang (`tardis_rb.control.<id>`, `action/click/side.*`) and the review
    pictures `tools/console_layout/side_<k>.png` + `overview.png`. Rows stack up from the operator's edge; a side
    that doesn't fit shrinks (not below 0.6). Sides: 0 X (door side; exception: relative switch), 1 Z (exception:
    randomiser), 2 Dimension & time, 3 Exterior, 4 Y & memory, 5 Rooms (exceptions: door control, twin gauge).
  - Coordinates (after the 1.7.10 console, tuning `console.coordinates`): X and Z have 7 slots each: levers 1-4
    (-6..6; lever 1 x 4^(wheel 1 + 1), lever 2 x 2^(wheel 2 + 1), lever 3 x 6, lever 4 x 1), power wheels 1-2
    (0..7, go round) and lever 5 (x 71); Y has 4 base-4 digits (x64, x16, x4, x1) + `y_offset` -64. Relative switch
    (default on: X/Z count from where the TARDIS stands), land-on-ground switch (default on: Y = the surface).
    Sneak-click turns a slot down. Memory bank: 20 slots, save switch on = a button saves, off = loads.
  - Control data (`progression/Control`): `model`, `panel`, `u`, `v`, `turn`, `scale`, `actions` (clickable part ->
    action; slot actions `x0`..`x6`, `z0`.., `y0`..), `shows` (gauges), `requirements`. `model: monitor` = the console's
    own monitor. Controls show from navigation 1 (dimension dial from milestone restored_core).
  - Actions (`ConsoleControls`): coordinate slots, relative, land, save, memory, facing (doors on landing, 0-3 =
    S W N E), destination (dimension, sneak back), random (the small levers), jump (= take off: hop in this dimension
    or jump to the picked one, `takeOff`), handbrake, door, screen, none. Old course actions still load.
  - State: `ConsoleBlockEntity.state` holds every setting by role (+ the value before, for animating); a part bound to
    a role is drawn at its value (`ControlModels.pose`), others by their click count. Memory slots in the block entity.
    Block entity data version 2. Uses/last use per part keyed `<control id>|<part>`.
  - `Flight.hop/jump` take an optional landing facing.
  - Client: `ControlModels` (load + pose), `ConsoleModel.placement` / `monitorMatrix`, `ConsoleAim` (the one hit test:
    each clickable part's posed box in the control's own space against the view ray turned into that space), used
    by `ConsoleInput` (sends `ConsoleNet.Press(pos, "<id>|<part>")`) and Jade. The client reads the coordinate rules
    from its own tuning copy (the defaults on a dedicated server), only for Jade's totals.
  - **Monitor per side**: `ConsoleControls.readout` picks the side from the monitor angle (`ConsoleLayout.side`,
    home = side 1) and shows that theme's lines. The monitor always stands raised.
  - Aaron 2026-11-08 20:10: the monitor stays level as it turns, high enough to clear the controls: upright glass
    (`MONITOR` tilt 68.4 in capaldi.py) lifted 0.65, so it spans y 1.41-1.91 over the console block on every side
    (tallest control top 1.31, exterior side). Readouts lead with the target: "Target X n", "Target Z n",
    "Target Y n" / "Target Y: the ground", "Target <name>[<dimension id>]" and "Target time: ...".
  - **Target time** (side 2, tuning `console.time`): time drums `time0..time2` (digits 0-9, first highest), time
    unit dial `time_unit` (minutes 1200 ticks, hours, days 24000, years; the model has 4 notches), time lever
    `time_from` (off: "12 minutes ago", on: "12 minutes from the beginning of time"). `ConsoleControls.targetTick`
    gives the tick (clamped 0..now). Stored, shown and saved in memory slots only: time travel isn't built yet. When it is: register a
    `TimeProvider` and post `TimeShiftEvent` / `HistoryRewindEvent` (shared API, root CLAUDE.md "history"): the LOTR map
    then shows a visitor the borders of that tick and a rewind rolls them back.
  - **Jade** (`compat/jade`, compile only `maven.modrinth:jade`, CI puts its jar in the test-build release): a ray
    trace callback hands Jade the console block when `ConsoleAim` finds a control nearer than any block; the tooltip
    names the control (and part), its setting (with the axis total), what a click does and its side.
  - **Fast return** (side 2, `fast_return`): arms going back; `takeOff` then flies to where the console last took
    off from (`ConsoleControls.lastSpot`, saved in the record's module data `console`: `last_dimension`, `last_pos`),
    a hop or a jump through an open destination in that dimension, and disarms. **Schema chooser** (side 5):
    `schema_prev`/`schema_next` page the room plans (id order, role `schema`), `add_room` builds it (`Rooms.add`,
    paid like the repair screen), `schema_info` says why it can't be added. Still planned: room deleter, sonic holder,
    telepathic circuits, Phase key/lever, thrusters and the flight yoke work: docs/free-flight-plan.md.
  - Test: `ConsoleTests` (X levers = +10, monitor over side 0 shows the target X, target time ago/from the beginning, fast return, schema paging, memory save/load, handbrake, the
    dematerialisation lever flies there). Rendering, clicking and Jade are untried in a client, and none of this has
    compiled yet (CI blocked by GitHub billing, 2026-11-08).
- Older notes below describe the hand-built controls (`part`, `ctl_*` click boxes): replaced by the above.

- **2026-11-04: the Capaldi console room** (hand-built in another thread, sources in `tools/capaldi/`,
  `python3 tardis/tools/capaldi.py` writes everything). Aaron: what looks like full blocks is real blocks (structure
  `interior/console_room_capaldi`, blocks floor_plate, wall_panel, frame, roundel_wall(_lit), light_strip,
  grille_plate, frame/floor_plate stairs, frame_slab; glowing ones have a full-bright overlay element via
  `neoforge_data`), only non-cubes stay models: console + pedestal down to the lower deck, time rotor, arches, all
  drawn by `ConsoleRenderer` from `assets/tardis_rb/console/capaldi.json` (`client/ConsoleModel`, quads in blocks from
  the console block's corner; OBJ faces mapped to bbmodel elements in order to get the `ctl_*` groups). Invisible
  `collision_post` (arch pillars), `collision_pillar` (pedestal) and `console_hull[part]` (8 cells round the console,
  hexagon apothem 1.12, 19 px tall; `ConsoleHullBlock`) give collision with no outline, so they never block clicks.
- Controls name their model part (`part`; 12 working ones mapped in `tools/capaldi.py` CONTROL_PARTS, the other 16
  are `decor_*` with action `none`, shown from navigation 1). Click boxes come from the model file; the server checks
  reach from the console's centre (`ConsoleLayout.REACH + RADIUS`). Used controls sink, levers/switches lean 35
  degrees while flipped (odd use count), rotor column bobs, ceiling rings spin. Untried in a client.
- **No console screen** (Aaron 2026-11-04: 100% physical controls like the 1.7.10 mod). `ConsoleNet` has only
  `Press`. The monitor (`screen_1`, action `screen`: says where the TARDIS is) shows `ConsoleControls.readout` (name,
  position, dimension, course, picked destination, charge), worked out on the server every 20 ticks and synced in the
  block entity; `ConsoleRenderer` writes it on the glass (`ConsoleModel.Glass`, the highest big face of the part).
- **Monitor faces you**: clicking the time rotor's column (client ray test against a 0.4-radius box round the pivot,
  sent as the pseudo-control `column`) or the console block sets `monitor_angle` (`ConsoleControls.faceMonitor`,
  atan2 from `ConsoleLayout.PIVOT_X/Z`). The renderer eases toward it and turns `screen_1` round the pivot, raised
  `ConsoleModel.MONITOR_LIFT` (0.5) once off its panel so it clears the other panels' controls; its click box turns
  the same way (`ConsoleModel.monitorBox`). Untried in a client.
- Old notes (the placeholder console, 2026-11-03):
- Aaron 2026-11-03: a console like the original mod's, a custom model with buttons, levers and dials that don't follow
  block shapes; controls appear on it only once repaired. The block is just the central column
  (`block/ConsoleBlock`, render shape ENTITYBLOCK_ANIMATED); `client/ConsoleRenderer` draws the plinth, six sloped
  panels, a bobbing rotor and each control (ModelPart layer `tardis_rb:console`, texture `textures/entity/console.png`,
  placeholder colours for Aaron's art). (The flight screen it opened is gone.)
- Shape math shared by renderer, click test and server reach check: `console/ConsoleLayout` (panel 0 faces +z, each
  next one +60 degrees; `point(panel, u, v)` is a control's centre from the block's corner).
- Controls are data: `tardis/control/<id>.json` = kind (button/lever/dial/monitor), action, panel 0-5, u, v,
  requirements. Actions in `console/ConsoleControls.ACTIONS`: screen, x/y/z_up/down, step, reset, hop, destination,
  jump. Step sizes: tuning `console.steps`. The wreck shows only the monitor; navigation 1 brings the course buttons,
  step dial and hop lever; milestone restored_core brings the destination dial and jump lever.
- `ConsoleBlockEntity` refreshes its shown list every 20 ticks on the server (`ConsoleControls.shown`) and syncs it with
  the course (dx/dy/dz, step, destination) and per-control last use/use count (button sink, lever flip, dial turn).
- Clicks: `client/ConsoleInput` catches right-click, ray-tests each shown control's box (`HIT` half size, `REACH`) on
  loaded consoles, and sends `ConsoleNet.Press(pos, id)`; a block in front wins. The server checks crew, that the
  control is shown, and reach, then `ConsoleControls.use`.
- Test: `gametest/ConsoleTests` (controls appear with the navigation repair; dial + button set a course; lever hops).
  Rendering and clicking are untried in a client.

- Monitor readout (2026-11-19, Aaron: "same information, neater display"): `ConsoleControls.readout` gives a title
  line, then "label<TAB>value" lines; `client/ConsoleRenderer.readout` draws the title centred and underlined (gold),
  then two aligned columns: labels dim blue, values bright, ON green, off grey, values ending in "!" red. Sized to the
  glass as before. Tests match the tab form (`Target X\t1210`).

- Layout after the 1.7.10 console (2026-11-19, Aaron: "review its entire console ... well organized and its hit
  boxes never felt like they interfered"; read from DarkholmeTenk/TardisMod's ConsoleRenderer, nothing copied):
  one kind of control per row at an even spread, big controls at the row ends (X/Z power wheels flank the row
  behind the levers), and the small switches in their own lane: a "ladder" of pull-switches up each panel's right
  edge (`SIDES[k]["ladder"]` in `tools/console_layout.py`), the rows shifted left clear of it.
- Pull switches (`pull_switch`, `tools/flight_controls.py`): 1.7.10's little pull-switches (its renderPushSwitch: a
  cream socket, a thin light-grey rod, a green 2 x 2 knob pulled out 0.3 block when on), at half size. Relative
  coordinates (X side) and land on ground (Y side, where 1.7.10 had switch 34). Coordinated / uncoordinated flight
  is left out for now (Aaron 2026-11-19).

## Low-profile controls (2026-12-09)
Every Create kind lies against its panel and moves within it (y = panel normal, about 0.4 px proud for most): levers
swing sideways, faders slide up the slope (`fader` replaced `notched_lever`), wheels and dials turn flat, switches
slide. Nothing stands up or out, so controls don't hide each other. The body is low (rim lip 0.72, panels 15 degrees,
top about 1.05) so a 1.5-block player sees the far edge. `console_stations.py` staggers every other row by half a
step and fails if any socket is seen at less than 14 degrees by a hobbit (eyes 1.3), player (1.62) or tall player
(2.6) standing at the rim; `console_preview.py` renders each station from those three heights.

## Machinery, vacuum tube, groups, shaders (2026-12-09)
Kayla: "plan it around some exposed steam-punk machinery ... make the middle console a vacuum tube. make everything
shader compatible"; measured targets in `docs/plans/console-feel.md`.
- `tools/console_stations.py` lays each station out as GROUPS (close inside, far apart, rows pushed left/right/centre)
  at ONE scale for every panel (the largest that fits all six, now 0.425) and writes `console_stations/groups.json`;
  `tools/create_console.py` reads it and sets each group in a slate inlay with a brass bezel (empty sockets get a
  riveted blanking plate), and fills free panel space with gear windows. Run kinds, stations, console, preview.
- Body JSON keys (ConsoleModel): `machines` (part, pivot, axis, ratio; or `move` for a piston), `drive` (degrees per
  tick idle/flight; `ConsoleControls.values` gives the console `flight` 1 in the vortex or free flight), `emissive`
  (parts drawn only lit), `glow` (their brightness idle/flight), `rotor_bob`. The drive eases between speeds per
  frame on the client (`ConsoleBlockEntity.drive`).
- Shaders (Iris/Oculus): vanilla entity render types only. Solids `entityCutoutNoCull`, the rotor glass one
  `entityTranslucent` pass, every glow (`_glow` textures, control lamps, the filament and halo) `RenderType.eyes`,
  so packs treat it as emissive and nothing is drawn twice at the same depth. Glow textures must be transparent
  BLACK where nothing glows (eyes adds colour).
- Style-special controls (2026-12-08) were briefly a `style` socket on the Go panel; Kayla moved them off the console
  the same day ("a Tardis to have all of these ... store them somewhere else"): they are TARDIS systems installed
  around the repair core (`docs/plans/console-redesign.md` 5b). Empty sockets take their name from `socket=`.
- **Shell** (2026-12-09): `arches`, `rotor_spinners`, `rotor_spinner_mid` are the console style's own shell, drawn
  while tuning `interior.console_shell` is true (value `no_shell`, synced even for a console outside a TARDIS). A
  style with its own texture (`own_rotor`) draws its shell on it. The Create shell is a steampunk dome framework
  (Kayla: "remove capaldi arcs but a steampunk dome-framework could be cool"): four riveted iron ribs from the deck
  round the platform's corners to a copper crown, a brass ring with cogs at the joints above the tallest player, a
  tilted armillary ring and a crown cog turning (`create_console.py framework()`).

## No overlaps, no clipping (2026-12-10)
Kayla: "the Tardis controls overlap eachother" and "texture clipping in almost every model you made".
- `console_stations.py` sizes each control by everything it sweeps (`reach`: a lever's swing, a fader's -6..6 slide,
  a thrown switch) and keeps inlays (PAD + BEZEL) CLEAR of each other, the seam shafts (SEAM), rim and crown gear;
  `check_overlap` fails the script otherwise. That costs scale: 0.36 (0.425 fitted only by overlapping). Gear windows
  in `create_console.py` keep the same clearances and hold their cogs.
- `tools/zfight.py` finds same-plane, same-facing overlapping faces in every block and quad model and lifts the
  smaller face by a hair (0.003 blocks; 3x for control kinds, drawn at a third size). Every model generator calls
  `zfight.fix_all()` last; run `python3 tardis/tools/zfight.py` to check (exit 1 if anything clips).
- Sneak-clicking the monitor opens the blind flight chart (`docs/blind-flight.md`), until it gets controls of its own.
