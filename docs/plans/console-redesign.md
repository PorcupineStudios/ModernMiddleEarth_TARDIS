# TARDIS console redesign: layout, control tiers, interior styles (2026-12-08)

Status: plan, nothing built yet. Replaces the 2026-11-08 "blank slate + themed sides" console (`tardis/docs/console.md`)
and its 39 one-off control models (`tardis/docs/flight-controls.md`).

## Decisions (2026-12-08)
- The control **layout** and the control **models** are both redone from scratch: the current console is not fun,
  not intuitive and doesn't live up to the 1.7.10 original.
- One fixed layout for every TARDIS; **interior styles** swap only models and textures. The style system lives in the
  shared API so packs and other mods can add custom interiors.
- A TARDIS is repaired "in the style of the dimension you used to repair it": Middle-earth, a standard Doctor Who-like
  style, a Rosharan (Stormlight) style, more later. Start with **one style**, but build everything so a **patchwork**
  (each repaired part in its own style) can be switched on later without a rewrite.
- **Control tiers**: controls upgrade as the TARDIS is repaired and upgraded, from hard to use, to easy, to
  overpowered (open a map of the dimension and click where to land). Progression first: difficult at the start.

## 1. What the original did right (read from DarkholmeTenk/TardisMod's `ConsoleRenderer` / `ConsoleTileEntity`)
- **Few control kinds, all big.** Lever, wheel, button, push switch, gauge, screen; levers at 0.6 scale. A kind always
  meant one kind of job (levers set numbers, wheels multiply, buttons do once), so position told you the rest.
- **A take-off ritual across panels**: prime (button 40) -> regulate (lever 41) -> take off (special lever 42), each on
  a different panel. During flight random small levers turned "unstable" and had to be pressed.
- **Readouts beside the inputs**: the X panel had its own coordinate screen; gauges sat together on the front.
- **Height**: big levers stood on the rim lip, so the console had a silhouette.

What ours does instead: 39 unique tiny models (4-7 px) in flat rows, no grammar between them; one lever takes off;
every reading goes to one swinging monitor; X, Z, Y and time sit on four different sides.

## 2. The layout
Picture: `console-redesign/layout_v1.png` (generator `console-redesign/layout_v1.py`, plain SVG, no game needed).

Six panels, panel 0 faces the main door. Each panel is one **station** with three **zones**:
- **Rim**: one big "hero" control standing on the lip (the station's main act).
- **Working row**: the station's inputs, at most ~6, one kind per row, about twice today's size.
- **Readout**: by the rotor: that station's own screen, gauges or lamps.

| Panel | Station | Rim | Working row | Readout |
|---|---|---|---|---|
| 0 (door) | OUTSIDE | Door | facing, phase key + lever, thrusters, yoke | exterior lamps |
| 1 | WHERE: X | 2 Regulate | X levers and wheels | X total |
| 2 | WHERE: Z + Y | Target screen | Z levers and wheels, Y, land, relative | Z / Y total |
| 3 (faces the door) | GO | 3 Dematerialise | handbrake, throttle, randomiser, fast return, stabilisers | charge and regulator needle |
| 4 | WHEN | Dimension dial | time drums, unit, ago/from, telepathic circuits | target time |
| 5 | SHIP | 1 Prime | memory bank + save/load, room chooser, delete room | charge, health, rooms |

Take-off: Prime (5), Regulate (1), Dematerialise (3) on alternate rim corners, with no lamps guiding the order (a
launch board that lights what is still missing was considered and turned down, 2026-12-08). A crew can
split it; the number of steps comes from the GO tier (section 3).

## 3. Control tiers (progression)
A station's tier is **computed** from the record every time (highest tier whose `requirements` hold, the same
conditions as unlocks: subsystem levels, research, milestones). Nothing about tiers is stored. Each tier maps the
station's sockets to controls; a socket can be empty at low tiers.

| Station | Tier 1: hard (the wreck) | Tier 2: calibrated | Tier 3: overpowered |
|---|---|---|---|
| WHERE | the 1.7.10 lever-and-power-wheel maths; readout only shows a rough total (+/- the TARDIS inaccuracy) | digit wheels per axis, exact live totals, relative switch | map table: open the dimension's map, click where to land (Y = the ground) |
| WHEN | time drums in days, "ago" only | unit dial, "from the beginning", fast return | pick a moment straight from the timeline and its markers |
| GO | full ritual: Prime, Regulate, Dematerialise, and unstable controls to catch in flight | Prime + Dematerialise; stabilisers skip the unstable controls | one lever; randomiser and fast return |
| OUTSIDE | hand-cranked door, facing wheel | door switch, phase key + lever, thrusters | flight yoke piloting |
| SHIP | gauges only, 5 memory slots | 20 memory slots, room chooser | room map screen |

All numbers (slot counts, error band, ritual length, which conditions) are data.

## 3a. Design rules (from `console-redesign-research.md`, chosen 2026-12-08)
- **Hard means less information, not fiddly clicking** (Iron Lung). Low tiers give rough readouts and leave the
  plotting to the player; click boxes stay big and clean at every tier.
- **Steps take skill, not just order** (DCS). Regulate = bring a needle into a green band whose width shrinks with
  jump distance and grows with charge and stabilisers; outside the band the jump still goes, but drifts or crashes.
- **Automation is the upgrade; manual still pays** (Barotrauma, KSP, Silent Hunter): the highlight of the design.
  Tier 2/3 controls are automation, arriving with repairs. The manual controls stay usable at every tier and give a
  data-tuned bonus (e.g. a hand-regulated jump spends less charge or lands closer; a hand-plotted course beats the
  map table's accuracy). Each automated control is an `auto` mode of its station, so a player can switch back.
- **Shape coding** (aircraft knobs): every control kind keeps its silhouette in every style; a style changes
  material and detail only. Style files are checked against each kind's envelope.
- **One new control per repair** (Papers, Please): a repair that adds a control shows it once on the monitor with a
  one-line hint. **Trade-offs, not free information** (Barotrauma sonar). **Crew play** (Spaceteam, Artemis): unstable
  controls in flight can light on any station. **Failure is a story** (KSP): a bad jump drifts or crash-lands.

## 4. Data and code shape
- **Sockets** (`tardis/console/layout.json`, fixed): id, panel, zone, u, v, kind, size. Hit boxes come from the socket
  and the kind's envelope, **never from a style's model**, so no style can break clicking or Jade.
- **Stations** (`tardis/console/station/<id>.json`): `tiers: [{requirements, controls: {socket: control}}]`.
- **Controls** (`tardis/control/<id>.json`): keep `actions`, `shows`, roles and `ConsoleControls`; `model`, `panel`,
  `u`, `v` give way to `kind` (+ an optional tier variant). `ConsoleAim`, Jade, `ConsoleBlockEntity` state by role,
  memory slots and the monitor stay.
- **Kinds**: lever, notched lever, wheel, button, push switch, dial, drums, gauge, screen, lamp row, grid (memory),
  hero lever, hero dial. One animation contract per kind (toggle / steps / press / spin / gauge), as today.

## 5. Interior styles (shared API, patchwork-ready)
- `api/interior`: `InteriorStyle` data at `data/<ns>/ringbearer/interior_style/<id>.json`: console body per panel,
  rim, rotor, one model per control kind (+ optional per-tier variants, e.g. a Tier 1 lever looks scavenged), room
  shell block palette, sounds. A style may leave a kind out and fall back to the default style's model.
- **Parts**: named pieces a style can dress: `console/panel/0..5`, `console/rotor`, `console/rim`, room parts later.
- **`StyleResolver`** (provider, registered on the mod bus): `(tardis, part) -> style id`. The first resolver returns one
  style for the whole TARDIS. The patchwork resolver later returns, per part, the style of the dimension its repair
  was done with: the only stored data is one style id per repaired part (a delta), written by the repair.
- Each mod ships its own style as data + assets: the TARDIS mod the standard style, `lotr_port` the Middle-earth
  style (the TARDIS mod never depends on LOTR; it only reads style ids). All art is our own: nothing copied from
  Doctor Who, Stormlight or the TARDIS Mod.

## 5a. The first style: Create (chosen 2026-12-08)
- The first style is a **Create-style TARDIS**: brass and andesite casing, cogs and shafts, gauges and belts, built
  in the spirit of the Create mod (our hard dependency). Our own models and textures only: Create's code is MIT but
  its assets are all rights reserved, so nothing is copied from its jar.
- It ships in the TARDIS mod as style `tardis_rb:create`. Middle-earth, standard and Rosharan styles come later.

## 5b. The style's special control (Kayla, 2026-12-08: "reserve a spot for a 'TARDIS style' special control. so each style of Tardis has a special feature")
One socket, `style` on the Go panel (behind the two levers), belongs to the interior style: each style supplies the
control's model (kind `style` in its style file) and its feature. Reserved now: a blanking plate until a feature is
built. Plan for wiring it: a server data file per style names its special control (`tardis/style/<style>.json`:
`{"special": "tardis_rb:kinetic_governor"}`), the Go station's tiers put that control in the socket once the panel
is repaired in that style, and the feature's numbers live in data. Each feature has the same three tiers as every
control (hard, easy, overpowered) and a cost or risk, so it is a reason to choose a style, not a free bonus.

**Create: the Kinetic Governor.** A flyball governor lying along the slope, its spindle driven by a Create shaft fed
into the console's foot (the pedestal machinery already turns). The balls fly out as the speed rises.
- Tier 1: rotation charges the TARDIS (stress units to time energy, rate in data), so a water wheel or windmill
  farm can fuel it.
- Tier 2, Overdrive: engaged in the vortex, the network's stress replaces fuel and steadies the flight. Too little
  stress stalls it; too much overspeeds the governor and jams it (instability spike, cooldown).
- Tier 3: reverse it, so the parked TARDIS becomes a power source for the room's machines (through the API's power
  providers).

**Middle-earth: the Palantir.** A seeing-stone in a carved cradle set into the panel.
- Tier 1: look through it before a jump to see the landing spot from above (a still view), so blind landings stop.
- Tier 2: the view shows who holds the area: faction banners, hostile or friendly, from the LOTR port's data.
- Tier 3: scry any player or waypoint you have seen.
- Risk: every look feeds "the Eye". Past a threshold the next landing gets a hostile welcome (an ambush from the
  enemy faction of your alignment) and the stone needs time to clear.

**Roshar: the Fabrial Lattice.** Ten gem sockets in a lattice of brass, one per Essence; gems are infused by leaving
the TARDIS out in a highstorm and go dun as they are spent.
- Tier 1, Oathgate marks: mark up to ten landing places; spend an infused gem to jump between marks instantly,
  with no vortex and no fuel.
- Tier 2, Lashing: spend Stormlight to lash the TARDIS (the gravity tilt system already exists): hover, fall
  sideways, or land on walls and ceilings.
- Tier 3, Stormwall riding: launch into a highstorm and ride the stormwall across the continent for free, if you
  survive the storm.

## 6. Phases (each ends with a GameTest)
1. Sockets, stations and kinds with generated placeholder models in one style; rewire today's actions onto them.
   Done when: every socket resolves to a control or empty, and the existing `ConsoleTests` pass on the new layout.
2. Tiers per station. Done when: raising navigation switches WHERE from tier 1 to tier 2 with no stored tier.
3. Take-off ritual, the regulator needle, unstable controls in flight. Done when: take-off needs the steps in order.
4. `api/interior` + single-style resolver; the first real style. Done when: a datapack style changes the models and
   the clicks still land.
5. Tier 3 map landing, timeline picking. 6. Patchwork resolver (repairs record their style).

## Open
- Who makes the final art; until then models come from a generator script, like `tools/flight_controls.py`.
