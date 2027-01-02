"""Pushing and turning: what takes the engine's power. Five principles each, three kinds of each, and three sub-systems they share (how the power gets
there, how they are mounted, how far off centre they stand). Used by families_test.py from round 9. See ../tardis-moving.md. All numbers are invented.
"""
import numpy as np

THRUST, TURN = ["screw", "vent", "coil", "sail", "kicker"], ["vane", "gyro", "side vent", "swivel", "hook"]
THRUST_KINDS = {"screw": ["wide", "narrow", "ducted"], "vent": ["plain", "hot", "fine"], "coil": ["short", "long", "chilled"], "sail": ["broad", "folding", "stiff"], "kicker": ["heavy", "quick", "soft"]}
TURN_KINDS = {"vane": ["broad", "balanced", "split"], "gyro": ["heavy", "light", "tilting"], "side vent": ["plain", "tunnel", "twin"], "swivel": ["quick", "strong", "sprung"], "hook": ["chain", "sprung", "brake"]}
FEEDS, MOUNTS = ["shaft", "belt", "wire", "hot pipe"], ["bolted", "rubber", "braced"]
GENES = {**{k: (0, 6, 1) for k in THRUST + TURN}, "thrust kind": (0, 2, 1), "turn kind": (0, 2, 1), "feed": (0, 3, 1), "mount": (0, 2, 1), "spread": (0, 6, 1)}
START = {"screw": 3, "gyro": 1, "vane": 1, "spread": 2}


def pick(kind, *values):
    return np.array(values, float)[kind.astype(int)]


def size(g):
    """Blocks and weight. The further out they stand, the more frame it takes to hold them."""
    n = {k: g[k] for k in THRUST + TURN}
    blocks = 2 * n["screw"] + 1.5 * n["vent"] + 2 * n["coil"] + 2 * n["sail"] + 2.5 * n["kicker"] + n["vane"] + 2 * n["gyro"] + 1.2 * n["side vent"] + 1.5 * n["swivel"] + 1.5 * n["hook"]
    mass = 4 * n["screw"] + 1.5 * n["vent"] + 4 * n["coil"] + 2 * n["sail"] + 4 * n["kicker"] + 1.5 * n["vane"] + n["gyro"] * pick(g["turn kind"], 9, 4, 7) + 2 * n["side vent"] + 3 * n["swivel"] + 2.5 * n["hook"]
    some = np.maximum(sum(n.values()), 1) ** .5
    return blocks + .5 * g["spread"] * some * .6, mass + g["spread"] * some * pick(g["mount"], .5, .5, 1.2)


def ask(g, bend, speed):
    """Power each of the ten would like now: (cases, 10)."""
    tk, uk = g["thrust kind"], g["turn kind"]
    calm = np.where(bend, .35, 1)
    push = [g["screw"] * pick(tk, 5, 6, 7) * calm, g["vent"] * pick(tk, 7, 5, 3.5) * calm, g["coil"] * pick(tk, 5, 6, 4) * calm, 0 * speed, g["kicker"] * pick(tk, 5, 4, 4)]      # a kicker loads up all the time
    turn = [g["vane"] * pick(uk, .8, .3, .7) * np.where(bend, 1, .1), g["gyro"] * np.where(bend, pick(uk, 2.2, 2.6, 1.0), .5), g["side vent"] * pick(uk, 5.5, 4, 6) * bend,
            g["swivel"] * .4 * bend, 0 * speed]
    # with a swivel the push itself does the turning, so it keeps running in a bend
    lead = np.minimum(g["swivel"] / np.maximum(sum(g[k] for k in THRUST[:3]), 1), 1)
    for i in range(3):
        push[i] = np.where(bend, push[i] * (1 + 1.5 * lead), push[i])
    return np.stack(push + turn, 1), lead


def feed(g, spin_share, temp):
    """How much of the power survives the way there, by feed and by what each of the ten wants to be fed with."""
    f, spin = g["feed"], spin_share
    to_spin = pick(f, 1, .95, .86, .7) * spin + pick(f, .8, .78, .88, .7) * (1 - spin)
    to_charge = pick(f, .78, .78, .90, .7) * spin + pick(f, .72, .72, 1, .7) * (1 - spin)
    to_heat = pick(f, .75, .75, .88, 1) * (.75 + .004 * np.clip(temp - 30, 0, 100) * (f == 3) * 1.5)
    reach = 1 - g["distance"] * pick(f, .025, .015, .004, .03)
    return np.stack([to_spin, to_heat, to_charge, 0 * spin + 1, to_charge, 0 * spin + 1, to_spin, to_heat, to_charge, 0 * spin + 1], 1) * reach[:, None]


def move(g, got, lead, bend, speed, flow, temp, cold, full, store, step):
    """got: power that arrived at each of the ten. full: how far the gyros have run up. store: what the kicker has loaded.
    Gives push, turning force, and the side effects: shake, stray, fuel, heat, strain on the drive and on the helm."""
    tk, uk = g["thrust kind"], g["turn kind"]
    v = np.maximum(speed, 1)
    each = got[:, 0] / np.maximum(g["screw"], .5)
    limit = pick(tk, 4, 5, 6.5) * np.clip(.4 + .6 * flow, .4, 1.2)                      # pushed harder than this a screw slips
    slip = np.maximum(each - limit, 0) * g["screw"]
    screw = (got[:, 0] - .8 * slip) * pick(tk, 1.9, 1.7, 1.5) / (1 + (v / pick(tk, 17, 32, 24)) ** 2) * np.clip(.5 + .5 * flow, .5, 1.15)
    vent = got[:, 1] * pick(tk, 1.3, .9, .95) * np.where(tk == 1, 1 + .012 * np.clip(temp - 40, 0, 80), 1)      # works anywhere, whatever the speed
    coil = got[:, 2] * np.where(tk == 2, 1.5 * np.clip(1.5 - cold / 45, .2, 1), pick(tk, 1.2, 1.45, 1)) * np.clip(v / pick(tk, 12, 24, 18), .3, 1.15)
    sail = g["sail"] * pick(tk, .55, .42, .42) * flow ** 1.4 * np.clip(1.2 - v / pick(tk, 24, 24, 38), 0, 1) * np.where(bend, pick(tk, .15, .8, .3), 1)
    store = store + got[:, 4] * step
    kick = np.where(bend, 0, store * .35)                                                # held back in a bend, let go after it
    store = store - kick
    kicker = kick / step * pick(tk, 1.5, 1.35, 1.3)
    push = screw + vent + coil + sail + kicker

    room = np.clip(1 - full, 0, 1)
    arm = .75 + .11 * g["spread"]                                                        # further out, more leverage
    vane = g["vane"] * pick(uk, 2.1, 1.5, 1.5) * np.clip(v / np.where(uk == 2, 14, 21), .05, 1.5) * np.clip(flow, .3, 1.3) * arm
    gyro = got[:, 6] * pick(uk, .95, .95, 2.4) * np.minimum(room * 4, 1)
    side = got[:, 7] * pick(uk, .62, .75, .72) / (1 + (v / pick(uk, 20, 30, 20)) ** 2) * arm * 1.4
    swivel = lead * (screw + vent + coil) * pick(uk, .8, 1.0, .75) * bend * arm
    hook = g["hook"] * pick(uk, 3.0, 2.4, 2.2) * bend * np.clip(flow, .2, 1.2) * np.clip(v / 14, .3, 1.3)
    turn = vane + gyro + side + swivel + hook
    full = np.clip(full + step * (np.where(bend, 1, 0) * (g["gyro"] > 0) * pick(uk, .012, .03, .02) - .012 * (~bend) * np.clip((vane + side + 1) / 4, .2, 1)), 0, 1)

    soft = pick(g["mount"], 1, .55, .9)
    shake = (.10 * got[:, 0] * pick(tk, .5, .7, .3) + .35 * slip + .12 * got[:, 1] + .30 * kicker * pick(tk, 1, .5, .25) + .06 * got[:, 7] + pick(g["feed"], .05, .01, 0, .02) * got.sum(1)) * soft
    stray = .10 * got[:, 2] + .06 * got[:, 4] + .05 * got[:, 6] + (g["feed"] == 2) * .04 * got.sum(1)
    fuel = .16 * got[:, 1] * pick(tk, 1, 1, .3) + .16 * got[:, 7]
    drag = 1 + .012 * g["vane"] * pick(uk, 1.6, 1, 1.1) + .03 * g["hook"] * (uk == 2) * 0
    drive = .35 * slip + .10 * got[:, 1] + .12 * kicker * pick(tk, 1, .8, .4) + .5 * g["sail"] * np.clip(flow - 1, 0, 1) * pick(tk, 1, .8, .4)
    drive = drive + np.where(g["mount"] == 1, .06 * got[:, :5].sum(1), 0)                # rubber mounts give
    helm = .08 * got[:, 6] * pick(uk, 1, .8, 2.2) + .10 * got[:, 7] + .30 * swivel * pick(uk, .8, .7, .4) + 2.2 * hook * pick(uk, 1, .6, .8) * v / 20
    helm = helm + .02 * g["spread"] * (side + swivel + vane) * pick(g["mount"], 1, 1.3, .3)
    back = hook * (uk == 1) * .9                                                         # a sprung hook gives the energy back
    return dict(push=push, turn=turn, shake=shake, stray=stray, fuel=fuel, drag=drag, drive=drive, helm=helm, back=back, full=full, store=store,
                pushes=np.stack([screw, vent, coil, sail, kicker], 1), turns=np.stack([vane, gyro, side, swivel, hook], 1) * bend[:, None])


def outside(g):
    """How much more often the drive and the helm are hit, for what sticks out of the ship."""
    return .12 * g["sail"] * pick(g["thrust kind"], 1.2, .8, .6), .10 * g["vane"] + .08 * g["hook"] + .04 * g["spread"]
