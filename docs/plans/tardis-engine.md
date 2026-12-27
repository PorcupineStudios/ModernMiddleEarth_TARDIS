# TARDIS engine: parts and where the wires go

Every wire goes to the part it controls. The throttle plugs into the thruster, cooling into the heat sinks, and the heat
reading comes off the chamber. The chamber makes the power, conduit carries it out, and dividers on the conduit share it.

Status: design, 2026-12-27. Nothing here is built. **Owner's idea** marks what was asked for; the rest is a suggestion.
Builds on `tardis-power.md` (pull request 302) and `tardis-wiring.md` (pull request 303), and replaces the wiring plan's
engine with all its ports on one block. Readable copy: https://claude.ai/artifact/V8HXRPePbm9CP8xFP48oV1 (change both).

![The engine's parts, each with its own ports, wired to one console](tardis-engine/engine-parts.jpg)

## What each part does, and its wires

| Part | What it does | Wires in | Wires out | If missing or broken |
|---|---|---|---|---|
| Chamber | Burns Artron to make drive power; the heat comes from here | None (Artron by conduit) | Heat, Power use | No thrust: drifts on the currents, can still land |
| Power divider | Splits a conduit and sets how much goes each way | Share, one for each way out | None | Everything past it goes dead |
| Thruster | Turns drive power into movement; build as many as you like | Throttle | Speed (what this one adds) | Less thrust, or none |
| Steering ring | Turns every thruster's push the way you want to go | Heading, or Target X and Z; Known X and Z | Over target | Each thruster pushes the way it was built to face |
| Dematerialisation circuit | Leaves the world and comes back | Take off, Land, Brake, Clear, Target Y or floor | In flight, Arrived, Start X, Start Z | Can't take off; the emergency landing still works |
| Heat sinks | Pull heat out of what they touch | Cooling, one port for each group | None | Fine for short trips, overheats on long ones |

- Every part also has an on/off **Fault** output, so lamps can show which part is hurt.
- The dimension circuit stays a separate machine. Its Locked output wires to Clear.

If a wire is cut in flight (both behaviours are decided, which port gets which is a suggestion):

| Port | What happens |
|---|---|
| Heading, Target X/Y/Z, Known X/Z | Keeps its last value |
| Throttle | Drops to 0 |
| Share | Goes back to an even part of what is left |
| Cooling | Drops to the slow, free cooling |
| Brake, Clear | Goes to off; only matters at the next take-off |

## How the parts join
- **Power goes through conduit.** Parts on the same run of conduit are one engine. No fixed shape.
- **Heat goes by touch.** A sink cools only what it, or its line of sinks, is pressed against.
- **Orders and readings go through wires.** One bus leaves the console and branches at a hub. Wiring by name pairs a
  control with the port of that name on any part of the engine (Throttle 1, Throttle 2).

## Sharing power
**Owner's idea:** power leaves the engine by conduit, with splitters on it controlled by input wires. They are called
dividers here, since the wiring already has a Splitter for signals.
- Each way out has a Share port, 0 to 100%. Unwired ways out split what is left evenly, so nothing wired means equal parts.
- It only matters when power is short: the chamber has a most it can make at once, and unused power isn't burned.
- Share is the limit; Throttle is how much of it is used.
- A cut conduit kills everything after the cut.
- Shields charge or you fly, never both. So that an even split doesn't break this, charging needs nearly all of one chamber's
  power. A second chamber could do both.
- Life support and gravity don't hang off this conduit.

## Finding your way
**Owner's idea:** the parts decide the order. A compass dial is easy to get, so players point and go first. Exact
coordinates come from a circuit they build, with dials as multipliers, true or relative as they wire it. A saved home is
only a value in a Memory or Constant node, not a feature of its own.

| Way of steering | Wire | Needs |
|---|---|---|
| By compass | One dial to Heading; 16 steps are the compass points | A dial and one wire |
| By coordinates | Dials through a logic panel to Target X and Z | More dials, a logic panel, number wires |
| Home button | A saved place to Target X and Z | A Memory, or a Constant |

One axis, from nodes the breadboard has (not run yet): three dials x1000, x100 and x10 into Add; Multiply by +1 or -1 (minus
switch); Add Start X or 0 (relative or true); Switch between that and the Memory "Home X"; then Target X.

- Start X and Z are the place the ship stands while parked, and stay there in flight, so they never give its position away.
- The ring aims by adding up speed and time from the start and can't feel the currents. A position fix sends its X and Z to
  Known X and Z, and the sums start again from there.
- Over target turns on when the ring believes it has arrived. Wired to Land, short trips fly themselves.
- Heading wins over Target X and Z while it has a signal.

## What this lets players build

| Engine | Parts | How it flies |
|---|---|---|
| First ship | Chamber, dematerialisation circuit, one thruster | Pushes one way only; ride the currents for the rest |
| Aimed thrusters | A thruster facing each way you want to go | A lever each; half north and half east goes north-east |
| Steering ring | The ring and a compass dial | All thrusters push together on one heading |
| Coordinates | Dials and a logic panel | Set X and Z, correct for the currents |
| Paired engine | Two chambers with their own thrusters and sinks | Run one while the other cools |

What makes a layout good: sinks need open air on a side, so they get hit most; a thruster needs clear space in front of its
mouth; a tight engine saves room but one hit damages several parts.

## Progression test
Scored with `.claude/skills/progression-design` (pull request 300), out of 2 each in its order:
- Aimed thrusters, then the ring: 2 2 2 2 2 1 1 2 = 14.
- Compass, then coordinates: 2 2 2 2 2 1 1 2 = 14.

## Open questions
1. Do thrusters push the way they face until there is a steering ring? Suggested: yes.
2. Does the ship always know where it is while parked? Suggested: yes; home and relative coordinates need it.
3. Can one engine spread over several rooms? Suggested: yes, wherever conduit joins it.
4. Is a bad layout only weaker, or dangerous? Suggested: only weaker, with overheating as the one danger.
