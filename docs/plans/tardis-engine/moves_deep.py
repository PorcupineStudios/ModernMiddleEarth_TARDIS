"""Ten machines that use the engine's power, five to push and five to turn, each with parts that change each other. See ../tardis-moving-webs.md.

Like engines_deep.py: no part gives a bonus, and trouble comes out of each machine's own loops. Every machine is bolted to a simple ship and flown:
pushers start from a standstill, cruise, get little power for a bend, then cruise again; turners fly a long bend and a zigzag.
`compare push|turn [seed]` sets the best of each machine side by side at every job, about five minutes.
All numbers are invented: only comparisons mean anything.
Run: python3 moves_deep.py breed|follow|tied <screw|vent|coil|sail|kicker|vane|gyro|sidevent|swivel|hook> [seed]        breed and tied: about a minute each on four cores
"""
import multiprocessing
import sys

import numpy as np

import engines_deep as deep
from engines_deep import pick

clip, exp = np.clip, np.exp
PUSH_JOBS = ["fast", "heavy", "tiny", "thrifty", "quiet", "quick", "lasting", "weak flow"]
TURN_JOBS = ["sharp", "slow", "fast", "tiny", "thrifty", "quiet", "steady", "lasting"]
SUPPLY = 14.0


# ================================================================ pushing. Each: (genes, blocks, start, step). step gives push, power taken, noise, wear
SCREW = {"blades": (2, 8, 1), "size": (1, 5, 0), "pitch": (.2, 1.8, 0), "gear": (.3, 3, 0), "power": (1, 14, 0), "shaft": (1, 8, 1), "thick": (0, 2, 1), "duct": (0, 2, 1), "second": (0, 1, 1), "rubber": (0, 3, 1), "width": (.3, 1.5, 0)}


def screw_blocks(g):
    return g["blades"] * g["size"] * g["width"] * (.5 + .2 * g["thick"]) * (1 + g["second"]) + 1.2 * g["shaft"] * (1 + .5 * g["thick"]) + g["duct"] * g["size"] * 2.2 + 2 + .5 * g["power"] + g["rubber"] + 2 * g["second"]


def screw_start(g, m):
    return dict(spin=np.full(m, .2), torn=np.zeros(m), shake=np.zeros(m), bent=np.zeros(m))


def screw(g, s, ask, v, flow, t):
    """It must turn faster than the ship moves. Pushed too hard it tears hollows in the vortex; a blade in a hollow grips nothing, so it races and tears more."""
    size, spin = g["size"], s["spin"]
    near = exp(-g["shaft"] / 2.5)                                                     # close to the hull the vortex is slow and stirred
    ahead = v * (1 - .45 * near)
    tip = spin * size * 9
    bite = clip(g["pitch"] * .75 - ahead / np.maximum(tip, 2) * .9, -.5, 1.3)         # how steeply the blade meets the vortex
    solid = g["blades"] * g["width"] / (2.2 * size)
    bite = bite - s["bent"]                                                           # long thin blades bend flat under load
    grip = clip(np.where(bite < .55, 1.7 * bite, .93 - .9 * (bite - .55)), -.6, 1) * solid / (1 + .55 * solid)
    pull = grip * tip ** 2 * size ** 2 * .0042 * flow
    s["bent"] = s["bent"] + (clip(np.maximum(pull, 0) / g["blades"] * size ** 1.6 * .012 / (g["width"] ** 1.3 * (1 + 1.2 * g["thick"])), 0, .6) - s["bent"]) * .3
    crowd = np.maximum(pull, 0) / (size ** 2 * (.7 + .3 * solid) * flow) + (tip / 55) ** 2 * (1.25 - .15 * g["thick"]) * (1 - .30 * g["duct"])
    s["torn"] = s["torn"] + (clip(1.5 * (crowd * (1 - .13 * g["duct"]) - .85) + .45 * s["torn"], 0, 1) - s["torn"]) * .25
    left = 1 - .85 * s["torn"]
    twist = .30 * solid / (1 + solid) + .12 * g["pitch"]                               # power that goes into turning the vortex, not the ship
    push = pull * left * (1 - twist * (1 - .75 * g["second"])) * (1 + .28 * g["second"] * (1 - .8 * s["torn"])) - g["duct"] * size * v ** 2 * .0009 - g["second"] * v ** 2 * .0004
    load = (np.maximum(pull, 0) * (.35 + g["pitch"]) * left * .10 + .00016 * tip ** 2 * solid * size * (1 + .5 * g["thick"])) * (1 + .7 * g["second"])
    want = np.minimum(g["power"], SUPPLY) * ask
    drive = np.minimum(want / np.maximum(spin * g["gear"] * 2.4, .3), 6 / g["gear"]) * g["gear"] * .30
    stiff = (1 + .5 * g["thick"]) * 22 / (g["shaft"] + 2.5) ** 1.2 / (1 + .15 * size)
    whip = exp(-((spin * 3.1 / stiff - 1) / .22) ** 2)
    beat = near * g["blades"] ** -.5 * np.maximum(pull, 0) ** .5
    s["shake"] = s["shake"] + (whip * (.8 + .1 * tip) + .7 * beat + 2.2 * s["torn"] * (pull > 0) - s["shake"]) * .3
    s["spin"] = clip(spin + (drive - load) * .12 / (.25 + .025 * g["blades"] * size ** 2 * g["width"] * (1 + .4 * g["thick"]) * (1 + g["second"])), .02, 12)
    felt = s["shake"] * .62 ** g["rubber"]
    lost = .02 * g["rubber"] * np.maximum(push, 0)
    used = np.minimum(want, drive * spin * 3.4)
    return push - lost, used, .05 + felt * .8 + .012 * tip * (1 - .3 * g["duct"]), .06 + 1.6 * s["torn"] / (1 + .5 * g["thick"]) + .30 * felt + .5 * whip + .03 * spin * g["shaft"] ** .5 + .05 * g["rubber"] * np.maximum(push, 0) ** .5 * .3


VENT = {"feed": (.2, 4, 0), "heat": (1, 14, 0), "throat": (.2, 2.5, 0), "bell": (0, 6, 0), "vents": (1, 5, 1), "gap": (0, 3, 1), "loop": (0, 1, 0), "wall": (0, 2, 1), "pump": (.5, 5, 0), "choke": (0, 1, 0), "fuel": (0, 2, 1)}


def vent_blocks(g):
    return g["vents"] * (1.5 + g["throat"] + .7 * g["bell"] * (.5 + .5 * g["throat"]) + .8 * g["wall"] + 1.2 * g["loop"]) + g["gap"] * (g["vents"] - 1) * .7 + 1.5 * g["pump"] + .45 * g["heat"] + 2 + g["choke"] + 5 * g["feed"]      # it throws its fuel away, so it has to carry a lot


def vent_start(g, m):
    return dict(temp=np.full(m, .5), press=np.full(m, .3), haze=np.zeros(m), into=np.full(m, .1), wall=np.full(m, .4), line=np.full(m, .1))


def vent(g, s, ask, v, flow, t):
    """Power heats fuel and throws it out through a throat. Pressure pushes back on the feed; fuel that cools the walls must keep coming, or they burn."""
    light, soot = pick(g["fuel"], 1, 1.35, .8), pick(g["fuel"], 1, 1.4, .6)
    hole = g["throat"] * g["vents"]
    want = g["feed"] * (.25 + .75 * ask)
    gives = np.maximum(g["pump"] - s["press"], 0)                                      # pressure in the chamber leans against the pump
    aim = np.minimum(want, gives ** .5 * (1.9 - 1.1 * g["choke"]))
    s["line"] = s["line"] + (aim - s["line"]) * np.where(aim > s["line"], .25 / (.4 + g["pump"] * .9), .55) * (1 - .45 * g["choke"])      # a big pump takes time to spin up
    s["into"] = s["into"] + (s["line"] - s["into"]) * .35                              # fuel takes a moment to boil: feed and pressure chase each other
    warm = g["loop"] * np.minimum(s["wall"], 2.5) * .35
    power = np.minimum(g["heat"], SUPPLY) * ask
    hot = clip(power * .55 / np.maximum(s["into"], .08) / 2.2 + warm + .25, .1, 7)
    s["temp"] = s["temp"] + (hot - s["temp"]) * np.where(hot > s["temp"], .05 + .10 * exp(-s["into"]), .2)      # fuel that keeps coming into a cold chamber drowns it, so it wakes slowly
    s["press"] = s["press"] + (s["into"] * s["temp"] ** .5 * light * 1.5 / np.maximum(hole, .2) - s["press"]) * .45
    fast = (s["temp"] * light) ** .5
    outside = flow * (.10 + .00025 * v ** 2)                                           # a fast ship drags a thicker vortex round its tail
    ideal = clip(2.4 * np.log(np.maximum(s["press"] / np.maximum(outside, .02), 1.01)) / 1.6, .2, 6)
    long = g["bell"] - ideal
    peel = clip((long - .7) * .7, 0, 1)                                                # too long a bell and the jet peels off the wall and flaps
    gain = .72 + .42 * (1 - exp(-np.minimum(g["bell"], ideal) / 1.7)) - .35 * peel
    crowd = (g["vents"] > 1) * exp(-g["gap"] / 1.1)
    push = s["into"] * fast * gain * 3.5 * (1 + .06 * crowd * (g["vents"] - 1) ** .5) * clip(1.05 - .25 / np.maximum(s["press"], .15), .1, 1)
    s["haze"] = s["haze"] + (.06 * push / (1 + .12 * v) - s["haze"]) * .1                 # a slow ship sits in its own hot haze, and the jet has less to push against
    push = push / (1 + s["haze"])
    heat_in = s["temp"] ** 1.3 * (.35 + .25 * s["press"]) * (1 + .3 * crowd * (g["vents"] - 1) ** .7)
    cooled = (.18 + 1.5 * g["loop"] * s["into"] / g["vents"] ** .5 / (1 + .10 * g["bell"]) + .10 * g["bell"] ** .5) * s["wall"]
    s["wall"] = clip(s["wall"] + (heat_in - cooled) * .10 / (1 + .8 * g["wall"]), .1, 9)
    chase = np.abs(aim - s["into"])
    limit = 2.1 + .5 * g["wall"]
    burn = clip(s["wall"] - limit, 0, 4)
    noise = .10 * push * (1 - .05 * g["bell"]) / g["vents"] ** .25 + 1.2 * peel * s["press"] ** .5 + 1.5 * chase
    return push * (1 - .2 * np.minimum(burn, 2)), power + 1.6 * s["into"], noise, .08 + .9 * burn + .7 * peel * s["press"] + .8 * chase + .10 * soot * s["into"] + .06 * s["temp"] + .10 * g["loop"] * s["wall"]


COIL = {"rings": (2, 14, 1), "apart": (.3, 2.5, 0), "stretch": (0, 1, 0), "turns": (1, 8, 1), "lead": (0, 1, 0), "listening": (0, 1, 0), "current": (.5, 8, 0), "cells": (0, 6, 1), "chill": (0, 4, 0), "bore": (.5, 3, 0), "shell": (0, 2, 1)}


def coil_blocks(g):
    return g["rings"] * (.6 + .22 * g["turns"]) * g["bore"] ** .8 + g["rings"] * g["apart"] * .7 + 1.5 * g["cells"] + 2.5 * g["chill"] + 2 * (g["listening"] > .05) + 1.2 * g["shell"] * g["bore"] + 3


def coil_start(g, m):
    return dict(hot=np.full(m, .5), charge=np.full(m, .5), late=np.zeros(m), sag=np.ones(m))


def coil(g, s, ask, v, flow, t):
    """Rings pull a slug of vortex along, one after the other. Each must switch as the slug passes. A ring that switches late pulls it back, and that power turns to heat."""
    n, turns, resist = g["rings"], g["turns"], .5 + .5 * s["hot"]
    strong = g["current"] * s["sag"] * ask ** .5 * turns ** .6 / (1 + .10 * (g["bore"] - 1).clip(0) ** 2)
    slug = v + 6 + 1.6 * (strong * n) ** .5                                             # the slug speeds up on its way through
    first, last = v + 8, slug + 2
    # a big coil takes time to fill, more when hot; the lead is how early it is told to
    fill = .11 * turns ** 1.3 * g["bore"] ** .5 * (.7 + .3 * resist)
    gap1, gap2 = g["apart"] * (1 - .5 * g["stretch"]), g["apart"] * (1 + .9 * g["stretch"])      # stretched: the last rings stand further apart
    told = 1.6 * g["lead"]
    off1, off2 = fill - told, fill - told
    known = 1 - .9 * g["listening"] * clip(1.2 - last / 70, 0, 1)                        # listening takes time too: at high speed the slug is gone before the ring hears it
    miss1 = off1 * known * first / 12 / np.maximum(gap1, .15) + (1 - g["listening"]) * .35 * (12 * gap1 / first - .75)
    miss2 = off2 * known * last / 12 / np.maximum(gap2, .15) + (1 - g["listening"]) * .35 * (12 * gap2 / last - .75)
    slow = clip(1.15 - fill * last / 12 / np.maximum(gap2, .15) * .35, .1, 1)            # no time to fill at all
    hit = .5 * (np.cos(clip(miss1 * 1.8, -2.4, 2.4)) + np.cos(clip(miss2 * 1.8, -2.4, 2.4)))
    near = exp(-g["apart"] / .6)                                                       # rings too close pull on each other's slug
    push = .19 * strong * n ** .85 * hit * slow * g["bore"] ** .9 * flow ** .6 * (1 - .5 * near) * clip(1.12 - .16 * gap2, .4, 1) - .0009 * g["bore"] ** 1.5 * v ** 2 * .6
    draw = (.055 * g["current"] ** 2 * resist * n ** .9 * turns ** .35 / g["bore"] ** .2 + .055 * np.maximum(push, 0) * slug ** .5) * ask * s["sag"] ** 2 + .10 * strong * n ** .5 * (1 - hit)
    draw = draw + .35 * g["chill"] + 1.0 * g["listening"]
    room = 1.2 * g["cells"]
    can = SUPPLY * ask + s["charge"] * room * .25
    s["sag"] = s["sag"] + (clip(can / np.maximum(draw, .1), .2, 1) - s["sag"]) * .4
    used = np.minimum(draw, can)
    s["charge"] = clip(s["charge"] + (np.minimum(SUPPLY * ask, used + 2) - used) * .08 / (room + .3), 0, 1)
    waste = .030 * g["current"] ** 2 * resist * turns ** .35 * ask * s["sag"] ** 2 + .09 * strong * (1 - hit) * ask
    s["hot"] = clip(s["hot"] + (waste * 3.2 / (1 + .15 * n) ** .3 - s["hot"] * (.14 + .22 * g["chill"] / n ** .4) / (1 + .25 * g["shell"])) * .10, .05, 6)
    pulse = (1 - .12 * np.minimum(g["cells"], 5)) * draw / 14
    return push, np.minimum(used, SUPPLY), .03 + .05 * strong * (1 - hit) + .55 * pulse * .55 ** g["shell"] + .05 * g["chill"], .05 + .5 * clip(s["hot"] - 1.6, 0, 5) + .10 * strong * (1 - hit) + .25 * pulse + .015 * strong ** 1.3


SAIL = {"area": (2, 40, 0), "sails": (1, 5, 1), "gap": (.5, 5, 0), "belly": (0, 1, 0), "stiff": (0, 1, 0), "mast": (1, 8, 0), "bend": (0, 1, 0), "trim": (0, 1, 0), "self trim": (0, 1, 1), "holes": (0, .6, 0), "keel": (0, 4, 1), "power": (0, 6, 0)}


def sail_blocks(g):
    return g["area"] * g["sails"] ** .15 * (.5 + .25 * g["stiff"]) + g["mast"] * g["sails"] * (1.3 - .4 * g["bend"]) + .6 * g["gap"] * (g["sails"] - 1) + 2 * g["keel"] + 3 * g["self trim"] + .6 * g["power"] + 1


def sail_start(g, m):
    return dict(full=np.full(m, .3), lean=np.zeros(m), flap=np.zeros(m), round=np.zeros(m), set=g["trim"].copy(), charged=np.zeros(m))


def sail(g, s, ask, v, flow, t):
    """The current comes from behind and to one side. The faster the ship goes, the further round to the front it seems to come from, so yesterday's trim is wrong."""
    gust = 1 + .22 * np.sin(t * .37) * np.sin(t * .11 + 1)
    wind = 26 * flow * gust
    s["round"] = s["round"] + ((ask < .9) * 1.6 - s["round"]) * .2                       # in a bend the ship swings, so the current comes from somewhere else
    ax, ay = wind * np.cos(1.15 + s["round"]) - v, wind * np.sin(1.15 + s["round"])                               # what the ship feels
    felt, angle = np.hypot(ax, ay), np.arctan2(ay, ax)                                  # 0 = from right behind, pi = from the front
    best = clip(1 - angle / 3.0, 0, 1)
    haul = .022 / (1 + .10 * g["area"] / g["sails"]) * (1 + 1.5 * g["self trim"])        # let out for a bend, then hauled in again: big cloth is slow to haul
    s["set"] = s["set"] + np.where(ask < .9, -.05, clip(np.where(g["self trim"] == 1, best, g["trim"]) - s["set"], -haul, haul))
    s["set"] = np.maximum(s["set"], 0)
    charged = 1 + .10 * np.minimum(g["power"], SUPPLY) * ask / (1 + .04 * g["area"])       # power through the cloth thickens the vortex round it
    area = g["area"] / g["sails"]
    lean = s["lean"]
    shade = 1 - .55 * (1 - 1 / g["sails"]) * exp(-g["gap"] / (.45 * area ** .5)) * (1 - .6 * g["holes"])
    aim = clip(g["belly"] * (1.2 - .7 * g["stiff"]) + .02 * felt * (1 - g["stiff"]) * charged - .5 * g["holes"], 0, 1.3)
    s["full"] = s["full"] + (aim * (1 - s["flap"]) - s["full"]) * np.where(s["flap"] > .15, .3, .04 + .10 * g["stiff"])                                      # the harder it blows the deeper it bellies
    off = s["set"] - best
    flat = clip(.32 - s["full"], 0, 1)
    flapping = clip(3 * (np.abs(off) - .16 - .15 * s["full"] - .15 * g["holes"]) + 1.2 * flat * felt / 25 * (1 - g["stiff"]), 0, 1)
    s["flap"] = s["flap"] + (flapping - s["flap"]) * .3
    grip = (.45 + 1.1 * s["full"] - .55 * s["full"] ** 2) * clip(1 - 2.2 * np.maximum(np.abs(off) - .05, 0), .05, 1) * (1 - .6 * s["flap"]) * (1 - .55 * g["holes"])
    force = .00095 * felt ** 2 * area * g["sails"] * shade * grip * charged * clip(1.1 - lean * .7, .2, 1.05)
    ahead = clip(np.cos(angle * .5) * (1.15 - .35 * s["full"] * (angle > 1.6)), 0, 1.1)
    drag = .0006 * felt ** 1.5 * area * g["sails"] * (.2 + s["full"] ** 2 + g["holes"] * .4) * (angle > 1.7)
    side = force * np.sin(angle * .5) * 1.0
    slide = side / (3 + 3.5 * g["keel"] * clip(v / 14, .05, 1.2))                                               # pushed sideways, the ship scrapes along at an angle
    push = force * ahead - drag - 3 * slide * (np.maximum(v, 14) / 12) - .0010 * g["keel"] * v ** 2 * .5
    tall = area ** .5 * 1.4
    give = (.25 + g["bend"]) / g["mast"] ** 1.1
    s["lean"] = s["lean"] + (clip(force / g["sails"] * tall * give * .14, 0, 1.5) - s["lean"]) * .25     # a mast that bends spills the gust by itself
    stress = force / g["sails"] * tall / g["mast"] ** 1.5 * (1 - .55 * g["bend"]) * .5
    used = np.minimum(g["power"], SUPPLY) * ask + .3 * g["self trim"]
    return push, used, .04 + .5 * s["flap"] * (area * g["sails"]) ** .3 + .012 * felt * g["holes"] + .03 * g["power"], .05 + .8 * clip(stress - .7, 0, 5) + .5 * s["flap"] * (1 - .3 * g["stiff"]) + .08 * lean + .012 * g["area"] ** .7 + .10 * g["self trim"]


KICKER = {"kickers": (1, 6, 1), "weight": (.5, 6, 0), "spring": (.5, 6, 0), "wind": (1, 14, 0), "let go": (.3, 1, 0), "in turn": (0, 1, 0), "mount": (.1, 1, 0), "damper": (0, 1, 0), "fins": (0, 4, 1), "stroke": (.5, 3, 0), "catch": (0, 1, 0)}


def kicker_blocks(g):
    return g["kickers"] * (1 + .8 * g["weight"] + .7 * g["spring"] + g["stroke"] + .5 * g["fins"]) + .4 * g["wind"] + 2 * g["damper"] + 2 * g["mount"] + 1.5 * g["catch"] + 1


def kicker_start(g, m):
    r = np.arange(6)[None] * g["in turn"][:, None] / np.maximum(g["kickers"], 1)[:, None]
    return dict(load=r * g["let go"][:, None], hot=np.full(m, .4), at=np.zeros(m), going=np.zeros(m), back=np.zeros((m, 6)))


def kicker(g, s, ask, v, flow, t):
    """Wind up a spring, let go, throw a weight at the vortex. Each kick throws the whole mount back, and the next one lands while it is still swinging."""
    k = g["kickers"]
    here = np.arange(6)[None] < k[:, None]
    soft = 1 / (1 + .80 * clip(s["hot"] - .8, 0, 5))                                    # a hot spring goes soft
    most = .5 * g["spring"] * soft * g["stroke"] ** 1.6 * 1.6
    power = np.minimum(g["wind"], SUPPLY) * ask
    rattle = np.minimum(np.abs(s["going"]), 3)
    slips = rattle * .22 * (1 - .7 * g["catch"])                                       # shaking makes the winding slip
    ready = here & (s["back"] <= 0)                                                    # a thrown weight has to come home before its spring can be wound
    s["back"] = np.maximum(s["back"] - 1, 0)
    waiting = np.maximum(ready.sum(1), 1)
    each = power / waiting * .11 * clip(1 - slips, .1, 1)                              # the winder's power goes to whichever springs are ready
    wound = s["load"] + ready * each[:, None] * (1.25 - .5 * s["load"]) / np.maximum(most, .1)[:, None]
    spilt = (np.maximum(wound - 1, 0) * here).sum(1) * most + .11 * power * (ready.sum(1) == 0)     # a full spring takes no more: the rest grinds away as heat
    s["load"] = np.minimum(wound, 1)
    fires = here & (s["load"] >= g["let go"][:, None])
    energy = (np.where(fires, np.maximum(s["load"], 0) ** 1.6, 0) * most[:, None]).sum(1)
    n = fires.sum(1)
    s["load"] = np.where(fires, -.08 * g["weight"][:, None], s["load"])                   # a heavy weight takes a while to haul back
    away = 1 + 1.1 * g["stroke"] * g["weight"] ** .5                                    # long throws and heavy weights are away for longer
    s["back"] = np.where(fires, away[:, None], s["back"])
    speed = (2 * energy / np.maximum(n, 1) / g["weight"]) ** .5 * 14                     # light weights fly off fast
    grips = clip(1.15 - v / np.maximum(speed, 1) * .75, 0, 1) * clip(1.3 - speed / 90, .3, 1) * flow ** .5     # slower than the ship: no push. Too fast: it tears through
    timing = clip(1 + .30 * s["going"], .35, 1.5)                                      # landing as the mount swings forward helps, swinging back it's wasted
    kick = (2 * energy * n * g["weight"]) ** .5 * 6.4 * grips * timing                    # the same energy pushes harder on a heavy, slow weight, until the ship outruns it
    stiff = .15 + 2.2 * g["mount"] ** 2
    s["going"] = s["going"] + (-stiff * s["at"] - (.10 + .8 * g["damper"]) * s["going"]) * .5 - kick * .045
    s["at"] = clip(s["at"] + s["going"] * .5, -6, 6)
    s["going"] = clip(s["going"], -5, 5)
    s["hot"] = clip(s["hot"] + (energy * .55 * (1 + .5 * g["let go"]) / k ** .8 / g["spring"] ** .5 + slips * power * .02 + spilt * .12 / k ** .5 - s["hot"] * (.05 + .035 * g["fins"])) * .5, .1, 6)
    felt = np.abs(s["going"]) * (.35 + .65 * g["mount"])
    return kick * (1 - .15 * g["damper"]), power, .04 + .12 * kick ** .7 + .35 * felt, .05 + .5 * felt * (1 - .4 * g["damper"]) + .6 * clip(s["hot"] - 1.8, 0, 5) + .25 * np.where(n > 0, (g["let go"] ** 3) * most ** .5, 0) + .10 * (np.abs(s["at"]) > 3) + .10 * g["catch"] * n


PUSHERS = {"screw": (SCREW, screw_blocks, screw_start, screw), "vent": (VENT, vent_blocks, vent_start, vent), "coil": (COIL, coil_blocks, coil_start, coil),
           "sail": (SAIL, sail_blocks, sail_start, sail), "kicker": (KICKER, kicker_blocks, kicker_start, kicker)}


def fly(kind, g, case):
    """case 0: a middling ship. 1: a heavy one. 2: hardly any vortex."""
    genes, blocks, start, step = PUSHERS[kind]
    m = len(next(iter(g.values())))
    s, v, size = start(g, m), np.full(m, 1.0), blocks(g)
    mass, flow = (18 + .15 * size) * (5 if case == 1 else 1), .4 if case == 2 else 1.0
    log, way, used, noise, wear = [], [], np.zeros(m), np.zeros(m), np.zeros(m)
    for t in range(330):
        ask = .25 if 190 <= t < 220 else 1.0
        push, power, loud, hurt = step(g, s, np.full(m, ask), v, flow, t)
        v = clip(v + (push - (.007 + .00002 * size) * v ** 2 - .02 * v) / mass, 0, 80)
        log.append(push)
        way.append(v)
        if t < 190:
            wear = wear + hurt / 190                                                    # getting going is hard on everything
        if 130 <= t < 190:
            used, noise = used + power / 60, noise + loud / 60
    log, way = np.array(log), np.array(way)
    end = log[130:190].mean(0)
    lag = clip((end - log[220:300]).sum(0) / np.maximum(end, .1), 0, 80)                # how many moments of push went missing after the bend
    return dict(log=log, way=way, push=end, speed=way[189], early=way[60], blocks=size, use=used, noise=noise, wear=wear, lag=lag)


class Pusher(deep.Engine):
    jobs, room, small, people, rounds = PUSH_JOBS, 75, 24, 500, 26

    def __init__(self, name):
        self.name, self.genes = name, (PUSHERS | TURNERS)[name][0]
        self.names = list(self.genes)
        self.low, self.high, self.whole = (np.array([v[i] for v in self.genes.values()], float) for i in range(3))

    def run(self, x, case=0):
        return fly(self.name, {k: x[:, i] for i, k in enumerate(self.names)}, case)

    def exact(self, x, job, roomy=False):
        o = self.run(x, {"heavy": 1, "weak flow": 2}.get(job, 0))
        fits = 1.0 * (o["blocks"] <= (self.small if job == "tiny" else self.room) * (1.5 if roomy else 1))
        p = np.maximum(o["push"], 0)
        enough, easy = clip(p / 3, 0, 1) ** 1.5, fits / (1 + .5 * o["wear"])
        if job == "fast":
            return o["speed"] ** 1.5 * easy
        if job == "heavy":
            return o["early"] ** 1.5 * easy
        if job in ("tiny", "weak flow"):
            return p * easy
        return {"thrifty": lambda: enough * p ** .3 * easy / (o["use"] + 1), "quiet": lambda: enough * p ** .3 * easy / (.15 + o["noise"]), "quick": lambda: enough * p ** .5 * easy / (2 + o["lag"]),
                "lasting": lambda: enough * p ** .3 * fits / (.12 + o["wear"])}[job]()


# ================================================================ turning. step gets how hard the pilot wants to turn (-1..1), how fast the ship turns, its speed. It gives turning force, power, noise, wear, drag
VANE = {"vanes": (1, 4, 1), "area": (.5, 8, 0), "narrow": (0, 1, 0), "hinge": (0, .5, 0), "motor": (.2, 6, 0), "most": (.1, 1, 0), "slot": (0, 1, 1), "stiff": (0, 1, 0), "back": (0, 6, 1), "stop": (0, 1, 0), "eager": (.2, 3, 0)}


def vane_blocks(g):
    return g["vanes"] * (g["area"] * (.7 + .8 * g["stiff"]) + 1 + g["slot"] * .4 * g["area"]) + g["motor"] * 1.2 + 2.2 * g["back"] + g["stop"] + 1


def vane_start(g, m):
    return dict(at=np.zeros(m), going=np.zeros(m), grip=np.ones(m))


def vane(g, s, want, turn, v, t):
    """A rudder. The faster the ship, the harder the vortex pushes it back to straight; turned too far, the vortex lets go of it."""
    arm = 1 + .28 * g["back"]
    aim = clip(want * g["eager"] - .5 * turn * (g["eager"] > 0), -1, 1) * g["most"]
    swing = turn * arm * 5.5 / np.maximum(v, 3)                                         # the tail swings out, so the vane meets the vortex less steeply
    meets = s["at"] - swing * .6
    lets_go = .38 + .22 * g["slot"] - .10 * g["narrow"]
    over = np.abs(meets) > lets_go
    s["grip"] = s["grip"] + (np.where(over, .35, 1.0) - s["grip"]) * np.where(over, .5, .12)      # quick to let go, slow to take hold again
    force = (v / 20) ** 2 * g["area"] * (1.6 + 1.0 * g["narrow"]) * (1 - .12 * g["slot"]) * np.sin(clip(meets, -1.4, 1.4)) * s["grip"] * (1 - .25 * exp(-g["back"] / 1.5))
    bend = np.abs(force) * g["area"] ** .5 * (.3 + g["narrow"]) * (1 - g["stiff"]) * .05
    force = force / (1 + bend)
    hinge = force * (.30 - g["hinge"]) * g["area"] ** .5 * 1.2                            # hinged further back it's easy to turn, past a point it snatches
    motor = clip((aim - s["at"]) * 9, -1, 1) * g["motor"]
    flutter = clip((v / 20) ** 2 * (1 - g["stiff"]) * (.4 + g["narrow"]) * (.3 + g["hinge"]) - .5, 0, 3) * (1 - .7 * g["stop"])
    s["going"] = clip((s["going"] + (motor - hinge) * .14 / (.4 + .12 * g["area"])) * (.72 - .35 * g["stop"]), -.5, .5)
    s["at"] = clip(s["at"] + s["going"] + .08 * flutter * np.sin(t * 2.1), -1.2, 1.2)
    total = force * g["vanes"] * (1 - .08 * (g["vanes"] - 1)) * arm
    drag = g["vanes"] * g["area"] * (.02 + .5 * np.sin(np.abs(meets)) ** 2 + .1 * over) * (v / 20) ** 2 + .03 * g["slot"] * g["area"] * g["vanes"] * (v / 20) ** 2
    return total, .10 * g["motor"] + np.abs(motor * s["going"]) * 6, .02 + .5 * flutter + .15 * over * (v / 20) ** 2 * g["area"] ** .5 + .15 * np.abs(s["going"]), .03 + .6 * flutter + .05 * np.abs(force) ** 1.2 / (.5 + g["stiff"]) + .2 * over * (v / 20) ** 2 + .3 * np.abs(s["going"]), drag


GYRO = {"wheels": (1, 6, 1), "weight": (.5, 5, 0), "spin": (.3, 3, 0), "tilt": (.1, 2, 0), "motor": (.5, 8, 0), "pairs": (0, 1, 1), "bearing": (0, 2, 1), "oil": (0, 1, 0), "frame": (0, 3, 1), "unwind": (0, 1, 0), "eager": (.2, 3, 0)}


def gyro_blocks(g):
    return g["wheels"] * (1 + 1.6 * g["weight"] + .5 * g["bearing"]) + 1.1 * g["motor"] + 1.5 * g["frame"] + 1 + g["wheels"] * .5 * g["pairs"] + 2 * g["oil"]


def gyro_start(g, m):
    return dict(lean=np.zeros(m), spin=.6 * g["spin"], hot=np.full(m, .4), shake=np.zeros(m))


def gyro(g, s, want, turn, v, t):
    """Tilt a spinning wheel and the ship turns the other way. Once it lies flat there is nothing left to tilt, and it has to be stood up again on the straight."""
    push = clip(want * g["eager"] - .5 * turn, -1, 1)
    inside = s["spin"] * g["weight"]
    rub = pick(g["bearing"], .10, .06, .03) * (1 + .5 * s["hot"] - .6 * g["oil"] * exp(-(s["hot"] - 1) ** 2)) * g["weight"] ** .7      # oil works best warm, not cold, not hot
    power = np.minimum(g["motor"], SUPPLY)
    left = np.cos(clip(s["lean"], -1.57, 1.57))
    idle = np.abs(want) < .05
    rate = np.where(idle, clip(-s["lean"] * 2, -1, 1) * g["unwind"] * .35, push * g["tilt"]) / (1 + .12 * inside)
    rate = np.where((np.abs(s["lean"]) > 1.45) & (np.sign(rate) == np.sign(s["lean"])), 0, rate)
    force = rate * inside * left * g["wheels"] * 2.2 - np.where(idle, turn * inside * g["wheels"] * .5, 0)      # spinning wheels hold the ship straight; standing it up again pushes the ship back
    lost = np.abs(rate) * inside * .10 + rub * s["spin"]
    s["spin"] = clip(s["spin"] + (clip((g["spin"] - s["spin"]) * 4, 0, 1) * power / g["wheels"] * .30 - lost) * .10 / g["weight"] ** .9, .05, 3.2)
    s["lean"] = clip(s["lean"] + rate * .10, -1.57, 1.57)
    side = np.abs(np.sin(s["lean"]) * rate) * inside * g["wheels"] * np.where((g["pairs"] == 1) & (g["wheels"] >= 2), .12, 1)     # wheels in pairs cancel each other's sideways shove
    stiff = 1.0 + .7 * g["frame"]
    ring = exp(-((s["spin"] / stiff - 1) / .18) ** 2) * g["weight"] ** .5
    s["shake"] = s["shake"] + (.25 * side + .8 * ring - s["shake"]) * .3
    s["hot"] = clip(s["hot"] + (rub * s["spin"] ** 2 * 5 + .3 * side - s["hot"] * .35) * .06, .05, 5)
    used = clip((g["spin"] - s["spin"]) * 4, .05, 1) * power + np.abs(rate * inside) * g["wheels"] * .5
    return force, used, .03 + .25 * s["shake"] + .05 * s["spin"] * g["wheels"] ** .5 * (1 - .3 * g["oil"]), .04 + .4 * s["shake"] + .5 * clip(s["hot"] - 1.6, 0, 5) + .04 * side + .05 * s["spin"] ** 2 / (1 + g["bearing"]), 0 * v


SIDEVENT = {"vents": (1, 5, 1), "throat": (.1, 2, 0), "tank": (.5, 8, 0), "pump": (.5, 8, 0), "heater": (0, 6, 0), "valve": (.1, 1, 0), "tunnel": (0, 2, 1), "back": (0, 6, 1), "thick": (0, 2, 1), "pulse": (0, 1, 1), "eager": (.2, 3, 0)}


def sidevent_blocks(g):
    return g["vents"] * (1 + g["throat"] + g["tunnel"]) + g["tank"] * (1 + .25 * g["thick"]) + 1.1 * g["pump"] + .7 * g["heater"] + 2.2 * g["back"] + 1


def sidevent_start(g, m):
    return dict(gas=.6 * g["tank"], temp=np.full(m, 1.0), open=np.zeros(m), ice=np.zeros(m), stuck=np.zeros(m), hammer=np.zeros(m))


def sidevent(g, s, want, turn, v, t):
    """A tank of pressed gas and a valve. Letting gas out chills what is left, so the pressure falls faster than the gas does. Slamming the valve hammers the pipes."""
    arm = 1 + .28 * g["back"]
    press = s["gas"] / g["tank"] * s["temp"]
    ask = np.abs(clip(want * g["eager"] - .5 * turn, -1, 1))
    side = np.sign(want * g["eager"] - .5 * turn)
    ask = np.where(g["pulse"] == 1, np.where((t % 6) < 6 * ask, 1.0, 0.0), ask)
    s["ice"] = clip(s["ice"] + (clip(.95 - s["temp"], 0, 1) * 1.2 - s["ice"] * .5) * .15, 0, 1)     # cold gas ices up the valve: it moves slowly and doesn't quite shut
    quick = g["valve"] * (1 - .85 * s["ice"])
    move = clip(ask - s["open"], -quick, quick)
    s["stuck"] = np.where(np.abs(want) > .05, side * s["open"], s["stuck"] * .97)
    s["open"] = s["open"] + move
    leak = np.where(np.abs(want) > .05, 0, .5 * s["ice"] * s["stuck"])
    out = np.abs(side * s["open"] + leak) * g["throat"] * g["vents"] * press * .16
    side = np.sign(side * s["open"] + leak)
    slam = np.abs(move) * press * g["throat"] ** .5 * 1.5
    s["hammer"] = s["hammer"] * .7 + slam * (1 - .3 * g["thick"])
    limit = 1.3 + .7 * g["thick"]
    into = np.minimum(g["pump"], SUPPLY) * .047 * clip(1.4 * (1 + .3 * g["thick"]) - press, 0, 1)      # the fuller the tank the harder to press more in
    s["temp"] = clip(s["temp"] + (into * .5 - out * .55 * s["temp"]) / np.maximum(s["gas"], .2) + np.minimum(g["heater"], SUPPLY) * .012 / (1 + .3 * s["gas"]) - (s["temp"] - 1) * .04, .15, 3)
    s["gas"] = np.maximum(s["gas"] + into - out, .02)
    swept = (v / 20) ** 1.5 * .55 / (1 + 1.1 * g["tunnel"]) / np.maximum(press * s["temp"], .15) ** .5            # the vortex rushing past bends the jet flat
    puff = 2.0 * s["hammer"] * np.sin(t * 1.9)                                         # the hammering keeps puffing at the vent after it shuts
    force = puff * g["throat"] ** .5 + .5 * swept * g["vents"] * g["throat"] ** .5 * np.sin(t * .9) + side * out * 17 * s["temp"] ** .5 / (1 + swept) * arm * (1 - .10 * g["tunnel"]) * clip(1.1 - .06 * g["throat"] ** 2, .5, 1)
    heat = np.minimum(g["heater"], SUPPLY) * (s["temp"] < 2.5)
    burst = clip(press - limit, 0, 3)
    return force, np.minimum(g["pump"], SUPPLY) * clip(into * 20, .1, 1) + heat + out * 5, .02 + .7 * s["hammer"] + .5 * out * press ** .5, .03 + .9 * s["hammer"] + 1.5 * burst + .5 * clip(.5 - s["temp"], 0, 1) + .15 * out, .05 * g["tunnel"] * g["vents"] * (v / 20) ** 2


SWIVEL = {"push": (2, 14, 0), "most": (.1, 1.2, 0), "motor": (.3, 6, 0), "ring": (0, 3, 1), "springy": (0, 1, 0), "damper": (0, 1, 0), "back": (0, 6, 1), "hose": (0, 2, 1), "kind": (0, 2, 1), "eager": (.2, 3, 0), "boost": (0, 1, 0)}


def swivel_blocks(g):
    return 3 + .9 * g["push"] + 1.3 * g["motor"] + 1.5 * g["ring"] + g["damper"] + 2.2 * g["back"] + 3 * g["hose"] + g["springy"]


def swivel_start(g, m):
    return dict(at=np.zeros(m), going=np.zeros(m), leak=np.zeros(m), power=np.ones(m))


def swivel(g, s, want, turn, v, t):
    """Tilt what already pushes the ship: a screw (0), a vent (1) or a coil (2). Push that goes sideways no longer goes forward, and a swinging mount swings the ship."""
    arm = 1 + .28 * g["back"]
    slows = np.select([g["kind"] == 0, g["kind"] == 1], [v / 45, .05 + 0 * v], .2 * exp(-v / 12))
    aim = clip(want * g["eager"] - .5 * turn, -1, 1) * g["most"]
    more = 1 + g["boost"] * .8 * np.minimum(np.abs(want), 1)                            # push harder in the bend, if the engine can follow
    s["power"] = s["power"] + (more - s["power"]) * .12
    s["leak"] = np.abs(s["at"]) ** 1.5 * pick(g["hose"], .35, .15, .05)                 # what feeds it has to bend along
    thrust = np.minimum(g["push"] * s["power"], SUPPLY) * clip(1 - slows, .15, 1) * (1 - s["leak"])
    fights = pick(g["kind"], .35, .12, .05) * thrust * (1 + 2 * np.abs(turn)) * .35         # a spinning screw doesn't want to be tilted
    reach = np.maximum(g["motor"] * (1 + .35 * g["ring"]) - fights, .05)
    hold = .8 + 3.0 * (1 - g["springy"])
    s["going"] = clip((s["going"] + clip((aim - s["at"]) * hold, -1, 1) * reach * .05 / (.5 + .04 * g["push"]) - .05 * thrust * .03 * np.sin(s["at"])) * (.93 - .55 * g["damper"]), -.4, .4)
    s["at"] = clip(s["at"] + s["going"], -1.3, 1.3)
    force = thrust * np.sin(s["at"]) * arm * 1.05
    rub = np.abs(s["going"]) * thrust * .5 / (1 + g["ring"])
    return force, .35 * thrust * np.abs(np.sin(s["at"])) + .15 * g["motor"] + np.maximum(s["power"] - 1, 0) * g["push"] * .6, .03 + .8 * np.abs(s["going"]) * thrust ** .5 * (1 - .5 * g["springy"]) + pick(g["kind"], .06, .12, .02) * np.maximum(s["power"] - 1, 0) * g["push"] + .3 * s["leak"], \
        .03 + rub + .05 * np.abs(force) / (1 + .6 * g["ring"]) * (1 - .4 * g["springy"]) + .8 * s["leak"] + .02 * g["back"], thrust * (1 - np.cos(s["at"])) * 1.0


HOOK = {"hooks": (1, 5, 1), "line": (1, 10, 0), "stretch": (0, 1, 0), "thick": (.3, 4, 0), "claws": (1, 8, 1), "bite": (0, 1, 0), "reel": (0, 6, 0), "slip at": (.2, 3, 0), "wing": (0, 5, 1), "damper": (0, 1, 0), "eager": (.2, 3, 0)}


def hook_blocks(g):
    return g["hooks"] * (1 + .25 * g["line"] * g["thick"] ** .5 + .5 * g["claws"]) + g["reel"] * 1.2 + 2.4 * g["wing"] + 1 + g["damper"]


def hook_start(g, m):
    return dict(held=np.zeros(m), pull=np.zeros(m), long=g["line"].copy(), hot=np.full(m, .3), tired=np.zeros(m), was=np.zeros(m))


def hook(g, s, want, turn, v, t):
    """Throw a line into the vortex and swing round it. The shorter and faster the swing the harder it pulls; claws that slip get hot, and hot claws slip more."""
    ask = clip(want * g["eager"] - .4 * turn, -1, 1)
    on = np.abs(want) > .05
    fresh = on & (s["was"] < .5)
    s["was"] = np.where(on, 1.0, 0.0)
    s["held"] = np.where(on, np.minimum(s["held"] + .10 + .15 * g["bite"], 1), s["held"] * .93 * g["bite"])      # claws that bite deep are slow to let go
    s["long"] = np.where(fresh, g["line"], s["long"])
    s["long"] = np.where(on, np.maximum(s["long"] - np.minimum(g["reel"], SUPPLY) * .06 / (1 + .15 * s["pull"]), .8), s["long"])
    need = (v / 20) ** 2 * 22 / (s["long"] + 1.5) * np.abs(ask)                          # what it takes to swing this ship on this line
    grip = g["hooks"] ** .85 * g["claws"] ** .7 * (.8 + .9 * g["bite"]) * clip(1.35 - .45 * s["hot"], .15, 1.2) * clip(v / 10, .3, 1)
    limit = np.minimum(grip, 2.5 * g["slip at"] * g["hooks"])
    jerk = np.where(fresh, need * (1.2 - g["stretch"]) * 2.4, 0)
    aim = np.minimum(need, limit) * s["held"]
    s["pull"] = s["pull"] + (aim - s["pull"]) * (.75 - .6 * g["stretch"])
    slides = np.maximum(need - limit, 0) * on
    s["hot"] = clip(s["hot"] + (slides * .30 / g["claws"] ** .5 + .02 * s["pull"] * np.minimum(g["reel"], SUPPLY) ** .5 * .3 - s["hot"] * .10) * .3, .05, 4)
    lever = .35 + .22 * g["wing"]
    bounce = g["stretch"] * (1 - .75 * g["damper"]) * .35 * np.sin(t * .8 / (1 + .15 * s["long"])) * s["pull"]
    after = np.where(~on, s["pull"] * np.maximum(g["stretch"], .9 * s["held"]) * (1 - .8 * g["damper"]), 0)             # a stretched line lets the ship go with a snap
    force = np.sign(want + 1e-9) * (s["pull"] * on * lever * 1.35 + bounce * on) + np.sign(turn) * after * .35
    strain = s["pull"] / (g["hooks"] * g["thick"])
    tears = slides * g["bite"] * .20
    return force, np.minimum(g["reel"], SUPPLY) * on * .8 + .1, .03 + .10 * slides + .5 * jerk * .3 + .05 * np.abs(bounce), .03 + .9 * clip(strain - .9, 0, 5) + .25 * jerk + tears + .4 * clip(s["hot"] - 1.2, 0, 3) + .04 * s["pull"] * (.5 + .12 * g["wing"]), .12 * slides + .05 * g["hooks"] * g["claws"] ** .5 * on * (v / 20) ** 2 + .07 * g["wing"] * (v / 20) ** 2


TURNERS = {"vane": (VANE, vane_blocks, vane_start, vane), "gyro": (GYRO, gyro_blocks, gyro_start, gyro), "sidevent": (SIDEVENT, sidevent_blocks, sidevent_start, sidevent),
           "swivel": (SWIVEL, swivel_blocks, swivel_start, swivel), "hook": (HOOK, hook_blocks, hook_start, hook)}
ROUTE = np.concatenate([np.zeros(15), np.ones(80), np.zeros(45), np.ones(35), np.zeros(15), -np.ones(20), np.ones(20), -np.ones(20), np.zeros(30)])


def bend(kind, g, speed):
    genes, blocks, start, step = TURNERS[kind]
    m = len(next(iter(g.values())))
    s, turn, v, size = start(g, m), np.zeros(m), np.full(m, float(speed)), blocks(g)
    log, way, use, noise, wear = [], [], np.zeros(m), np.zeros(m), np.zeros(m)
    heavy = 14 + .12 * size
    for t, want in enumerate(ROUTE):
        force, power, loud, hurt, drag = step(g, s, np.full(m, want), turn, v, t)
        turn = clip(turn + (force - (1.5 + .12 * v) * turn * 3) / heavy, -3, 3)
        v = clip(v + ((speed - v) * .05 - drag * .06), 2, 80)
        log.append(turn)
        way.append(v)
        use, noise, wear = use + power / len(ROUTE), noise + loud / len(ROUTE), wear + hurt / len(ROUTE)
    log, way = np.array(log), np.array(way)
    pull = log * ROUTE[:, None]
    long = pull[15:95].mean(0)
    again, zig = pull[140:175].mean(0), pull[190:250].mean(0)
    stray = np.abs(log[ROUTE == 0][15:]).mean(0) + np.abs(np.diff(log[40:95], 2, axis=0)).mean(0) * 4
    return dict(log=log, way=way, long=long, zig=zig, late=pull[75:95].mean(0), again=again, turn=.25 * long + .25 * np.maximum(pull[75:95].mean(0), 0) + .25 * np.maximum(again, 0) + .25 * np.maximum(zig, 0), stray=stray, kept=way.mean(0) / speed, blocks=size, use=use, noise=noise, wear=wear)


class Turner(Pusher):
    jobs, room, small = TURN_JOBS, 45, 14

    def run(self, x, speed=20):
        return bend(self.name, {k: x[:, i] for i, k in enumerate(self.names)}, speed)

    def exact(self, x, job, roomy=False):
        o = self.run(x, {"slow": 6, "fast": 40}.get(job, 20))
        fits = 1.0 * (o["blocks"] <= (self.small if job == "tiny" else self.room) * (1.5 if roomy else 1))
        p = np.maximum(o["turn"], 0) * o["kept"] / (1 + o["stray"])
        enough, easy = clip(p / .35, 0, 1) ** 1.5, fits / (1 + .5 * o["wear"])
        if job in ("sharp", "slow", "fast", "tiny"):
            return p * easy
        return {"thrifty": lambda: enough * p ** .3 * easy / (o["use"] + .6), "quiet": lambda: enough * p ** .3 * easy / (.08 + o["noise"]), "steady": lambda: enough * p ** .3 * easy / (.05 + o["stray"]),
                "lasting": lambda: enough * p ** .3 * fits / (.08 + o["wear"])}[job]()


def machine(name):
    return (Pusher if name in PUSHERS else Turner)(name)


# one of each, the change that spoils it, and ways out; each way out starts again from the spoiled one. Last: ship speed for turners, case for pushers
STORIES = {
    "screw": (dict(blades=5, size=4.8, pitch=1.4, gear=.7, power=9.2, shaft=7, thick=1, duct=0, second=0, rubber=0, width=.6), dict(width=.3), [
        ("bigger screw", dict(size=5)), ("rubber mount", dict(rubber=3)), ("more blades", dict(blades=8)), ("thicker blades", dict(thick=2)), ("steeper blades", dict(pitch=1.8)), ("less power", dict(power=7.5)), ("second screw", dict(second=1))], 0),
    "vent": (dict(feed=3.9, heat=9.9, throat=1, bell=2, vents=2, gap=2, loop=.8, wall=2, pump=4.4, choke=.2, fuel=2), dict(throat=.2), [
        ("more heat", dict(heat=14)), ("bigger pump", dict(pump=5)), ("longer bell", dict(bell=4.5)), ("less heat", dict(heat=4.2)), ("more vents", dict(vents=5))], 0),
    "coil": (dict(rings=13, apart=1, stretch=.7, turns=2, lead=.3, listening=.2, current=1.4, cells=3, chill=.2, bore=1.5, shell=0), dict(turns=5), [
        ("more current", dict(current=2.4)), ("chill it", dict(chill=4)), ("rings listen", dict(listening=1)), ("narrower rings", dict(bore=.5)), ("switch earlier", dict(lead=.75))], 0),
    "sail": (dict(area=34.9, sails=3, gap=1.5, belly=.9, stiff=.9, mast=4.4, bend=.2, trim=.2, holes=.3, keel=4, power=5.3) | {"self trim": 0}, dict(belly=0), [
        ("more cloth", dict(area=40)), ("taller mast", dict(mast=8)), ("more power", dict(power=6)), ("one more sail", dict(sails=4)), ("no holes", dict(holes=0)), ("soft cloth", dict(stiff=0)), ("let it out a little", dict(trim=.33)), ("trims itself", {"self trim": 1})], 0),
    "kicker": (dict(kickers=5, weight=.9, spring=1.4, wind=13.8, mount=.3, damper=.8, fins=4, stroke=1.4, catch=.5) | {"let go": .8, "in turn": .2}, dict(weight=6), [
        ("wind harder", dict(wind=14)), ("more damping", dict(damper=1)), ("stronger springs", dict(spring=4.6)), ("longer throw", dict(stroke=3)), ("only one kicker", dict(kickers=1)), ("one more kicker", dict(kickers=6)), ("let go only when full", {"let go": 1.0})], 0),
    "vane": (dict(vanes=3, area=5.6, narrow=0, hinge=.2, motor=.9, most=1, slot=0, stiff=1, back=4, stop=.6, eager=1.6), dict(hinge=0), [
        ("stiffer stops", dict(stop=1)), ("more vanes", dict(vanes=4)), ("bigger vanes", dict(area=8)), ("smaller vanes", dict(area=3)), ("turn it less far", dict(most=.33)), ("bigger motor", dict(motor=4)), ("hinge in the middle", dict(hinge=.5))], 20),
    "gyro": (dict(wheels=5, weight=1.9, spin=1.2, tilt=1.6, motor=3.5, pairs=1, bearing=2, oil=.3, frame=3, unwind=.4, eager=2.8), dict(unwind=0), [
        ("heavier wheels", dict(weight=5)), ("spin faster", dict(spin=3)), ("tilt slower", dict(tilt=.3)), ("stand up a little", dict(unwind=.2)), ("stand up fast", dict(unwind=1))], 20),
    "sidevent": (dict(vents=2, throat=1.1, tank=5.9, pump=8, heater=3.2, valve=.9, tunnel=0, back=6, thick=2, pulse=0, eager=2.1), dict(tank=1, heater=0), [
        ("wider throat", dict(throat=2)), ("more vents", dict(vents=4)), ("narrower throat", dict(throat=.5)), ("heat it again", dict(heater=3.2)), ("slower valve", dict(valve=.2)), ("pulse it", dict(pulse=1)), ("big tank, still cold", dict(tank=5.9))], 20),
    "swivel": (dict(push=10.9, most=.8, motor=3.3, ring=3, springy=1, damper=.9, back=3, hose=2, kind=2, eager=2.3, boost=.5), dict(kind=0), [
        ("push harder", dict(push=14)), ("bigger motor", dict(motor=6)), ("stiff mount", dict(springy=0)), ("no damper", dict(damper=0)), ("further back", dict(back=6)), ("push less", dict(push=7))], 20),
    "hook": (dict(hooks=4, line=3.2, stretch=.2, thick=2.8, claws=5, bite=.4, reel=4.6, wing=5, damper=.7, eager=2.6) | {"slip at": 1.6}, dict(claws=1), [
        ("another hook", dict(hooks=5)), ("thicker line", dict(thick=4)), ("deeper claws", dict(bite=1)), ("longer line", dict(line=10)), ("stop reeling in", dict(reel=0))], 20),
}


def follow(name):
    e = machine(name)
    first, twist, ways, case = STORIES[name]
    base = {k: v[0] for k, v in e.genes.items()} | first
    rows = [("the good machine", base)] + ([("changed: " + ", ".join(f"{k} {v}" for k, v in twist.items()), base | twist)] if twist else []) + [(n, base | twist | d) for n, d in ways]
    o = e.run(e.tidy(np.array([[r[k] for k in e.names] for _, r in rows], float)), case)
    keys = ["push", "speed", "early", "lag"] if name in PUSHERS else ["turn", "long", "late", "again", "zig", "stray", "kept"]
    print(f"{name}\n{'':38}" + "".join(f"{k:>7}" for k in keys + ["use", "noise", "wear", "blocks"]))
    for i, (n, _) in enumerate(rows):
        print(f"{n:38}" + "".join(f"{o[k][i]:7.2f}" for k in keys + ["use", "noise", "wear", "blocks"]))


def compare(which, seed=0, quick=False):
    """The best of each machine at each job, as a share of the best any of them can do there."""
    names, kind = (PUSHERS, Pusher) if which == "push" else (TURNERS, Turner)
    if quick:
        kind.people, kind.rounds = 220, 14
    with multiprocessing.Pool(4) as pool:
        best = pool.map(deep.breed, [(machine, n, j, seed) for n in names for j in kind.jobs], chunksize=1)
    table = np.array([b[1] for b in best]).reshape(len(names), -1)
    print(which, seed, "\n" + " " * 10 + "".join(f"{j:>10}" for j in kind.jobs))
    for n, r in zip(names, table / table.max(0) * 100):
        print(f"{n:10}" + "".join(f"{v:10.0f}" for v in r), flush=True)


if __name__ == "__main__":
    if sys.argv[1] == "compare":
        compare(sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 0, len(sys.argv) > 4)
    else:
        deep.main(machine, follow)
