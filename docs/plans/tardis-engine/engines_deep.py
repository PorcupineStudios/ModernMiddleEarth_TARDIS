"""The four engines that don't burn anything, each with parts that change each other. See ../tardis-engine-webs.md.

Like chamber_test.py: no part gives a bonus. Each engine is stepped through time, and its trouble comes out of its own loops:
plates drown or dry out, an ember smothers itself in ash or runs away, a wheel stalls and slows its own ship, a ring loses its cold and drifts out of tune.
All numbers are invented: only comparisons mean anything.
Run: python3 engines_deep.py breed|follow|tied <plates|ember|wheel|ring> [seed]        each under a minute on four cores
"""
import multiprocessing
import sys

import numpy as np

JOBS = ["power", "tiny", "thrifty", "quiet", "nimble", "lasting", "rough"]
ROOM, SMALL = 260, 45


def pick(i, *v):
    return np.array(v, float)[i.astype(int)]


def zones(m, v):
    return np.full((m, 3), float(v))


# ---------------------------------------------------------------- plates
PLATES = {
    "sheets": (4, 40, 1), "width": (1, 4, 1), "thick": (0, 1, 1), "gap": (.3, 2, 0), "feed": (.2, 3, 0), "return pump": (0, 1, 0), "flush": (0, 1, 0), "coolant": (0, 3, 0),
    "coolant enters": (0, 2, 1), "warm coolant": (0, 1, 0), "jacket": (0, 3, 1), "filter": (0, 3, 1), "draw": (.1, 3, 0), "wired": (0, 2, 1), "cells": (0, 6, 1), "fuel": (0, 3, 1), "wick": (0, 3, 1),
}


def plates(g, bad, steps=(60, 180)):
    """Fuel goes in at the front and out at the end. Making charge makes heat and dew. Too much dew drowns a sheet, too little dries it, and either one makes more heat."""
    m = len(g["sheets"])
    n, w, thick, fuel = g["sheets"], g["width"], g["thick"], g["fuel"]
    area, third = w ** 2, n / 3
    rich, dirt = pick(fuel, 1, 1.35, 1.2, .8), pick(fuel, .10, .22, .45, .04) + .35 * bad
    dirt = dirt * .45 ** g["filter"]
    warm, wet, soot, burnt = zones(m, .35), zones(m, .5), zones(m, 0), zones(m, 0)
    junk, store, flow = np.zeros(m), np.zeros(m), np.full(m, .1)
    log, wear, noise, used = [], np.zeros(m), np.zeros(m), np.zeros(m)
    where = np.stack([g["coolant enters"] == i for i in range(3)], 1)
    cooling = .35 + .65 * np.where(where, 1.6, np.where(g["coolant enters"][:, None] == 1, .8, np.abs(np.arange(3) - g["coolant enters"][:, None]) * -.45 + 1.15))
    path = np.stack([g["wired"] == i for i in range(3)], 1)                           # in a line, in three blocks side by side, all side by side
    for t in range(sum(steps)):
        ask = g["draw"] * (.25 if t < steps[0] else 1)
        # flow: the pump and the flush push fuel along narrow gaps; dew and soot narrow them further
        open_gap = g["gap"][:, None] * np.clip(1.15 - .6 * np.clip(wet - .7, 0, 1.2), .1, 1) * np.clip(1 - soot, .15, 1)
        flow = flow + .07 * (g["feed"] * (.4 if t < steps[0] else 1) * (1 + 1.2 * g["return pump"]) * np.minimum(open_gap.min(1), 1.3) / (1 + .06 * n) * 3 - flow)      # the gaps take time to fill
        left, made = np.ones(m), np.zeros((m, 3))
        need = np.zeros((m, 3))
        pure = np.clip(1 - junk, .1, 1)
        for z in range(3):
            reach = np.clip(open_gap[:, z] / (.22 + .30 * w), .1, 1.2)                # the middle of a wide sheet is far from the edge
            alive = np.clip(1 - burnt[:, z], .05, 1)
            damp = np.clip(1.15 - 2.2 * (wet[:, z] - .55) ** 2, .05, 1.1)            # best a little wet
            heat_ok = np.clip(1.1 - 1.6 * (warm[:, z] - .9) ** 2, .15, 1.1)
            can = area * reach * alive * damp * heat_ok * np.where(thick == 1, .7, 1) * .16 * np.clip(left * pure, 0, 1) ** .7
            want = ask * area * .10
            got = np.minimum(np.minimum(want, can), left * np.maximum(flow * 3.0 * rich, .02) / third)
            need[:, z] = np.minimum(want / np.maximum(can, 1e-3), 4)
            made[:, z] = got
            left = np.clip(left - got * third / np.maximum(flow * 3.0 * rich, .02), .0, 1)
        weakest = made.min(1)
        inline = np.where(path[:, 0:1], weakest[:, None], np.where(path[:, 1:2], .6 * weakest[:, None] + .4 * made, made))     # in a line the weakest sheet holds back all
        force = 1 - .32 * np.clip(need, 0, 1.6) - .10 * (1 + .6 * (thick == 1))[:, None] * np.clip(1.4 - wet, 0, 2)      # drawing harder drops the push; dry sheets resist
        force = np.clip(force, .05, 1)
        lost_wire = np.clip(pick(g["wired"], .0, .03, .08) * inline.sum(1) + pick(g["wired"], .009, .003, 0) * n * wet.mean(1), 0, .6)     # side by side: less push, thicker flow, hotter wires
        charge = (inline * force).sum(1) * third * (1 - lost_wire) * rich ** .5 * 1.4
        starved = np.clip(need - 1.05, 0, 2)
        waste = made * (1.15 - force) * 3.2 / area[:, None] + .9 * starved * .1
        cool = g["coolant"][:, None] * cooling * (warm - .55 * g["warm coolant"][:, None]) * .16
        skin = (.10 / (1 + .8 * g["jacket"]))[:, None] * np.array([1.5, .7, 1.5]) * warm / (w ** .5)[:, None]       # the ends lose more heat
        flow_heat = np.stack([warm[:, 1] - warm[:, 0], warm[:, 0] + warm[:, 2] - 2 * warm[:, 1], warm[:, 1] - warm[:, 2]], 1) * .05
        warm = np.clip(warm + (waste * 1.1 - cool - skin + flow_heat) / (1 + .5 * thick)[:, None] * .5, .05, 3)
        dry = (.10 + .22 * warm ** 2) * wet * (.45 + .30 * np.minimum(flow[:, None], 2)) * (1 - .45 * g["return pump"])[:, None] + .10 * g["flush"][:, None] * wet
        dew = made / area[:, None] * 1.05 + .12 * g["return pump"][:, None] * wet + .02 * (g["fuel"] == 3)[:, None]
        soak = .05 * g["wick"][:, None] * (wet.mean(1, keepdims=True) - wet) * 3 + .02 * g["wick"][:, None] * (.6 - wet)     # a wick shares dew out
        wet = np.clip(wet + (dew - dry) * .5 + soak, 0, 2)
        soot = np.clip(soot + .010 * dirt[:, None] * np.array([1.6, .9, .5]) * flow[:, None] * (1.4 if bad else 1) - .010 * g["flush"][:, None] * soot * 3, 0, .9)
        junk = np.clip(junk + .05 * g["return pump"] * (dirt + .15) - .30 * g["flush"] * junk - .04 * (1 - g["return pump"]) * junk, 0, .9)
        hurt = .010 * starved + .012 * np.clip(warm - 1.35, 0, 2) + .008 * np.clip(.18 - wet, 0, 1) * 4
        burnt = np.clip(burnt + hurt * .15 * np.where(thick == 1, .5, 1)[:, None], 0, 1)
        pumps = .012 * g["feed"] * n * area ** .5 * .35 / g["gap"] ** .8 + .05 * g["coolant"] * n ** .5 * .5 + .10 * g["return pump"] * g["feed"]
        out = np.maximum(charge - pumps - .1, 0)
        room = 6.0 * g["cells"]
        full = store
        give = np.where(t == steps[0], np.minimum(full, 2.0 * g["cells"]), 0)
        store = np.clip(store + .1 * out * (store < room) - give, 0, room)
        log.append(out * np.where(store < room, .95, 1) + np.where((t >= steps[0]) & (t < steps[0] + 25), .35 * g["cells"], 0))
        if t >= sum(steps) - 40:
            wear += (40 * hurt.sum(1) + 1.2 * soot.max(1) + .10 * ask + burnt.max(1) + np.where(thick == 1, .03, .12) * (g["flush"] + .5 * g["feed"])) / 40
            noise += (.05 * flow * n ** .5 / g["gap"] + .30 * g["flush"] * n ** .5 + .08 * g["coolant"] ** 1.5 + .25 * g["return pump"] * g["feed"] + .02 * (skin.sum(1) * area * third)) / 40
            used += (flow * 3.0 * (1 - left * g["return pump"] * .92) + g["flush"] * .8 * g["feed"] + 0) * pick(fuel, 1, 1.7, .85, .8) / 40
    blocks = n * area * (.28 + .12 * thick + .10 * g["gap"]) + 6 * g["filter"] + 3 * g["cells"] + 3 * g["jacket"] * w ** .5 + 4 * g["coolant"] + 5 * (g["return pump"] > .05) + 2 * g["wick"] * w ** .5 + 2 * g["feed"] + 4
    return dict(log=np.array(log), blocks=blocks, use=used, noise=noise + .02, wear=wear, warm=warm.mean(1), wet_first=wet[:, 0], wet_last=wet[:, 2], soot=soot.max(1), junk=junk, burnt=burnt.max(1), need=need.max(1), left=left, start=steps[0])


# ---------------------------------------------------------------- ember
EMBER = {
    "ore": (3, 60, 1), "shape": (0, 2, 1), "spacing": (0, 2, 1), "kind": (0, 2, 1), "cover": (0, 1, 0), "mirror": (0, 3, 1), "coolant": (0, 2, 1), "pump": (0, 3, 0), "pump runs on": (0, 1, 1), "rise": (0, 5, 1),
    "boiler": (0, 12, 1), "wick": (0, 6, 1), "pressure": (.3, 2, 0), "fins": (0, 6, 1), "blanket": (0, 2, 1), "gear": (.3, 9, 0), "follower": (0, 1, 0),
}


def ember(g, bad, steps=(80, 200)):
    """Rays wake the ore next to them. Work leaves ash that eats rays, and only rays burn it off. Coolant carries heat off, but hot coolant is thinner, and rays care about that."""
    m, ore, w = len(g["ore"]), g["ore"], None
    strong, ash_rate, life = pick(g["kind"], 1, 1.45, .6), pick(g["kind"], 1, 1.7, .4), pick(g["kind"], 1, .55, 2.2)
    snug = pick(g["shape"], .45, .75, 1.0)                                              # a rod, a slab, a lump: how many rays find more ore before they leave
    hold = snug * (1 - np.exp(-(ore / 9) ** .8)) + .17 * g["mirror"] * (1.1 - snug)
    near = pick(g["spacing"], 1.0, .85, .62)
    room_for_flow = pick(g["spacing"], .45, .9, 1.4) * pick(g["shape"], 1.5, 1.1, .75)
    calm, takes, boils = pick(g["coolant"], .55, .10, -.30), pick(g["coolant"], 1.0, .75, 1.35), pick(g["coolant"], 1.0, 2.6, 1.5)   # water-like, molten, oil-like
    rays, ash, seed, temp, liquid, boiler = np.full(m, .4), np.full(m, .3), np.full(m, .3), np.full(m, .9), np.full(m, .6), np.full(m, .6)
    spin, flow, shut = np.full(m, .5), np.full(m, .4), g["cover"].copy()
    log, wear, noise, used, burst = [], np.zeros(m), np.zeros(m), np.zeros(m), np.zeros(m)
    for t in range(sum(steps)):
        ask = .25 if t < steps[0] else 1.0
        if bad and t % 40 == 30:                                                     # a knock stops the pump for a moment
            flow = flow * .25
        # a cover that follows what is asked opens and closes by itself; one that doesn't stays where you left it
        aim = np.clip((np.maximum(g["cover"], .6) if t < steps[0] else g["cover"]) + g["follower"] * (.45 * (1 - ask) + .5 * (temp - 1.5)), 0, 1)
        shut = shut + (aim - shut) * .12
        thin = np.clip(liquid - .8, -.5, 2) * .30                                       # hot coolant thins out
        slow = np.clip(1 - calm * thin, .3, 1.7)                                       # the first coolant wakes ore, so thinner means calmer; the last one eats rays, so thinner means wilder
        grow = 2.7 * hold * near * slow * (1 - .75 * shut) * (1 - .06 * np.clip(temp - .8, 0, 5)) - .85 * ash * strong ** .3
        rays = np.clip(.55 * rays + .45 * (.22 + rays * np.clip(grow, 0, 1.25)) - .004 * rays ** 3, .02, 6)
        seed = seed + (.9 * rays * ash_rate - seed) * .035                             # ash arrives late, so slowing down leaves you with yesterday's ash
        ash = np.clip(ash + .06 * (seed * .55 - ash * (.25 + .75 * rays)), 0, 3)
        work = strong * (.35 + rays)
        # flow: a pump pushes, and hot liquid rises by itself if there is height
        lift = g["pump"] * np.where(g["pump runs on"] == 1, np.clip(spin * 1.1, 0, 1.3), 1) + .22 * g["rise"] ** .7 * np.clip(liquid - boiler * .8, 0, 2)
        flow = flow + (lift * room_for_flow / (1 + .5 * lift) - flow) * .2
        carry = np.minimum(flow * takes * 1.3 + .05, 2.2) * (temp - liquid)
        gas = np.clip(liquid - boils, 0, 3)                                            # past boiling it turns to gas and stops carrying
        carry = carry * np.clip(1 - 1.1 * gas, .1, 1)
        shed = .06 * temp / (1 + 1.2 * g["blanket"]) * pick(g["shape"], 1.6, 1.2, .8)
        temp = np.clip(temp + (work * .33 - carry - shed) * .28, .1, 9)
        # boiler: needs heat above its pressure; a high pressure gets more out of the same heat but needs it hotter
        steam = np.clip(liquid - .45 - .50 * g["pressure"], 0, 3) * g["boiler"] * .34
        steam = steam * (.25 + .75 * ask)                                              # nobody asks for power, so the steam and its heat stay put
        steam = np.minimum(steam, carry * ore / 8 + .3)
        good = .16 + .24 * g["pressure"] ** .6
        dry = g["wick"] * .030 * liquid
        fins = .035 * g["fins"] * liquid
        got_in = carry
        liquid = np.clip(liquid + (got_in - (steam + dry + fins) * 8 / ore) * .30, .1, 6)
        boiler = boiler + (np.clip(liquid - steam * .5, .1, 5) - boiler) * .2
        push = steam * good * 11.0
        load = g["gear"] * spin ** 2 * (.45 + .55 * ask)
        spin = np.clip(spin + (push / np.maximum(spin, .35) - load * 2.0 - .06 * spin) * .10 / (1 + .3 * g["boiler"] ** .5), .05, 4)
        eaten = .22 * g["pump"] ** 1.5 * (1 + ore / 20) * np.where(g["pump runs on"] == 1, .7, 1)
        over = np.clip(spin - 2.2, 0, 3)
        out = np.maximum(load * spin * 2.0 * np.clip(1.25 - .25 * spin, .3, 1) + dry * .30 * 3.0 - eaten, 0)
        burst = np.maximum(burst, steam)
        log.append(out)
        hurt = 1.6 * np.clip(temp - 2.6, 0, 6) + .5 * gas + .8 * over + .10 * g["pressure"] ** 2
        peak = np.maximum(peak, hurt) if t > 30 else np.zeros(m)
        if t >= sum(steps) - 40:
            wear += (hurt + .12 * work + .25 * peak) / 40
            noise += (.55 * steam * g["pressure"] ** .5 + .12 * spin ** 2 * (g["boiler"] > 0) + .10 * g["pump"] ** 1.3 + .20 * rays * ore ** .5 * (1 - .8 * shut) * (1 - snug * .5) * .5 + .3 * gas + .05 * fins * 4) / 40
            used += (.30 * work ** 1.35 * ore / 8 / life) / 40
    blocks = ore * pick(g["spacing"], 1, 1.6, 2.4) + .9 * g["mirror"] * ore ** .67 * pick(g["shape"], 1.5, 1.2, .8) + 5 * g["boiler"] + 2 * g["wick"] + 3 * g["fins"] + 4 * g["pump"] + 10 * g["rise"] + .25 * ore * g["blanket"] + 3 * g["gear"] ** .5 + 4 * (g["follower"] > .05) + 4
    return dict(log=np.array(log), blocks=blocks, use=used, noise=noise + .03, wear=wear, rays=rays, ash=ash, temp=temp, liquid=liquid, flow=flow, spin=spin, gas=gas, shut=shut, start=steps[0])


# ---------------------------------------------------------------- wheel
WHEEL = {
    "blades": (2, 9, 1), "length": (1, 4, 0), "steep": (.1, 1, 0), "twist": (0, 1, 0), "stiff": (0, 1, 0), "chord": (.3, 1.5, 0), "second": (0, 2, 1), "between": (.5, 4, 0), "funnel": (0, 3, 1), "tail": (0, 3, 1),
    "gear": (.2, 4, 0), "magnets": (1, 6, 1), "rim": (0, 4, 1), "grease": (0, 2, 1), "arm": (0, 4, 1), "cage": (0, 1, 1),
}


def wheel(g, bad, steps=(80, 200)):
    """The vortex turns the blades, but only at the right angle, and the angle depends on how fast the wheel already turns. What it takes, the ship pays for in speed."""
    m, b, long = len(g["blades"]), g["blades"], g["length"]
    solid = b * g["chord"] / (3.14 * long) * .55
    sweep = 3.14 * (long ** 2 - .12) * .8
    spin, ship, heat, bend, wake, second = np.full(m, .3), np.ones(m), np.full(m, .3), np.zeros(m), np.zeros(m), np.zeros(m)
    log, wear, noise, used = [], np.zeros(m), np.zeros(m), np.zeros(m)
    rng = np.random.default_rng(3)
    gusts = 1 + (.17 + .25 * bad) * np.convolve(rng.normal(0, 1, sum(steps) + 8), np.ones(5) / 5, "valid")[:sum(steps)] * 1.6
    thick = pick(g["grease"], .02, .05, .11)
    natural = (.6 + 2.6 * g["stiff"]) / long ** 1.1 * (1 + .4 * g["chord"])               # long soft blades sway slowly
    passing = np.where(g["second"] == 2, 1.8, 1)                                      # two wheels turning against each other pass their magnets twice as fast
    for t in range(sum(steps)):
        wind = (.55 if t < steps[0] else 1.0) * ship * (1 + (gusts[t] - 1) * np.where(g["cage"] == 1, .55, 1))
        near_hull = np.clip(.62 + .10 * g["arm"], 0, 1)                                  # close to the hull the vortex is slowed and stirred
        speedup = 1 + .16 * g["funnel"] * np.clip(1.2 - 1.3 * solid, .2, 1) + .10 * g["tail"] * np.clip(1 + .15 * g["funnel"], 1, 1.5)
        blow = wind * near_hull * speedup * (1 - wake * .5) * np.clip(1.05 - .32 * solid * (1 + .5 * np.minimum(spin * long / 3, 1.5)), .3, 1) * np.where(g["cage"] == 1, .92, 1)
        tip = spin * long / np.maximum(blow, .1)                                        # how fast the tips run compared to the vortex
        bent = bend * (1 - g["stiff"]) * .5
        angle = np.arctan2(1, np.maximum(tip * .75, .05)) - (.95 * g["steep"] + bent * .6)       # the angle the vortex meets the blade at
        spread = np.arctan2(1, np.maximum(tip * .35, .05)) - np.arctan2(1, np.maximum(tip * 1.0, .05))
        uneven = np.abs(spread - .7 * g["twist"])                                       # root and tip meet it at different angles unless the blade is twisted
        lift = np.where(angle < .32, 3.1 * angle, np.clip(1.0 - 2.6 * (angle - .32), .25, 1))      # past a point the flow lets go: a stall
        stalled = np.clip((angle - .32) * 3, 0, 1)
        lift = lift * np.clip(1 - .5 * uneven, .3, 1) * np.clip(1 - .035 * (b - 2) * g["chord"] ** .5, .4, 1)      # crowded blades spoil each other
        slip = .035 + .10 * stalled + .012 * tip ** 1.2 * g["chord"] * .5
        meet = blow ** 2 * (1 + (tip * .7) ** 2)
        turn = .5 * solid * sweep * meet * (lift * np.sin(np.arctan2(1, np.maximum(tip * .75, .05))) - slip * np.cos(np.arctan2(1, np.maximum(tip * .75, .05)))) * .75
        most = sweep * blow ** 3 * .42 / np.maximum(spin, .15)                            # it can't take more than is there
        turn = np.minimum(turn, most)
        loaded = np.clip(turn * spin / np.maximum(sweep * blow ** 3 * .42, .05), 0, 1)
        wake = wake + (.55 * loaded * np.clip(1 - .22 * g["tail"], .2, 1) - wake) * .15
        # a second wheel lives in what the first leaves: turning the same way it gets twisted scraps, turning the other way it uses the twist
        left = np.clip(1 - .75 * loaded, .1, 1)
        two = np.where(g["second"] == 0, 0, np.where(g["second"] == 2, .62 * left + .30 * loaded * np.exp(-g["between"] / 2.5), .50 * left * np.clip(.4 + .2 * g["between"], 0, 1.1)))
        turn_all = turn * (1 + two)
        film = thick ** .5 * np.clip(1.5 - .6 * heat, .15, 1.5) * np.clip(spin, .15, 1.5) ** .3
        rub = thick * np.clip(1.5 - .8 * heat, .3, 1.5) * (1 + .3 * long) * spin + .16 * long * np.clip(.30 + 1.0 * bend + .12 * b * g["chord"] ** 1.5 * long / 5 - 2.6 * film, 0, 1.5)      # a thin film can't carry a bent, heavy blade; a hot one runs thin
        ask = .3 if t < steps[0] else 1
        hold = .035 * g["magnets"] * g["gear"] ** .5 / (1 + spin) + g["gear"] * ask * np.minimum(spin * passing * g["gear"] * .8, 1.0 * g["magnets"] / g["gear"].clip(.5)) * .55
        inertia = .4 + .18 * b * g["chord"] * long ** 1.6 * (.6 + .4 * g["stiff"]) + .5 * (g["second"] > 0) * long + .7 * g["rim"] * long
        spin = np.clip(spin + (turn_all - hold - rub) / inertia * .12, .02, 8)
        rate = b * spin / 6.0
        shiver = np.exp(-((rate / natural - 1) / .28) ** 2) * (.4 + .8 * loaded)         # blades passing in step with their own sway
        flutter = np.clip(spin * long * (1.25 - g["stiff"]) - 3.6, 0, 4) * .5
        beat = np.where(g["second"] > 0, 1.0 * np.exp(-g["between"] / 1.3) * loaded, 0)
        bend = bend + (np.clip(.55 * lift * blow ** 2 * (1 + tip ** 2) * long * g["chord"] * .13, 0, 2) - bend) * .3
        heat = np.clip(heat + (.9 * rub * spin + .25 * (hold * spin) / g["magnets"] ** 1.1 * .35 - heat * (.07 + .05 * blow)) * .2, .05, 4)
        fade = np.clip(1.1 - .35 * np.clip(heat - 1, 0, 3), .3, 1)                       # hot magnets grow weak
        out = np.maximum(hold - .035 * g["magnets"] * g["gear"] ** .5 / (1 + spin), 0) * spin * 2.0 * fade * np.clip(1 - .12 * g["gear"] ** .5 * .5, .5, 1) * 1.5
        drag = (.30 * loaded + .12 * solid * stalled + .09 * g["funnel"] + .06 * g["tail"] + .03 * g["arm"] + .05 * (g["second"] > 0) + .05 * g["cage"]) * (1 + two) * sweep * blow ** 2 * .012
        ship = ship + (1 / (1 + drag * 1.6) - ship) * .08
        log.append(out)
        if t >= sum(steps) - 40:
            force = bend * (1.3 - g["stiff"] * .5)
            wear += (.9 * shiver * long ** .5 + 1.2 * flutter + 1.1 * np.clip(heat - 1.1, 0, 3) + .35 * beat + .12 * force * long * (.6 if not bad else 1.4) * np.where(g["cage"] == 1, .35, 1) + .16 * long * g["arm"] * .5 + .04 * spin + .05 * (g["funnel"] + g["tail"]) * long * .5) / 40
            noise += (.05 * (spin * long) ** 2 * b ** -.3 + .5 * shiver + .8 * flutter + .45 * beat * b ** .5 * .5 + .35 * stalled * solid * blow ** 2) * np.where(g["cage"] == 1, .7, 1) / 40
            used += (1 / np.maximum(ship, .2) - 1) * 14 / 40 + .02 / 40
    blocks = b * long * g["chord"] * .8 + 3 + (g["second"] > 0) * (b * long * g["chord"] * .8 + 2 + g["between"]) + g["funnel"] * long * 3.2 + g["tail"] * long * 3.0 + 2.5 * g["magnets"] + 1.5 * g["rim"] * long ** .5 + 2 * g["arm"] + g["cage"] * long ** 2 * 1.6 + 3 * g["gear"] ** .5
    return dict(log=np.array(log), blocks=blocks, use=used, noise=noise + .02, wear=wear, spin=spin, tip=tip, stalled=stalled, heat=heat, wake=wake, ship=ship, shiver=shiver, flutter=flutter, loaded=loaded, start=steps[0])


# ---------------------------------------------------------------- ring
RING = {
    "size": (3, 12, 1), "coils": (2, 16, 1), "turns": (1, 6, 1), "metal": (0, 2, 1), "chill": (0, 4, 0), "chill runs on": (0, 1, 1), "pushers": (1, 6, 1), "tone": (.4, 1.6, 0), "listening": (0, 1, 0), "push": (.1, 3, 0),
    "taps": (1, 6, 1), "tap place": (0, 1, 1), "draw": (.05, 4, 0), "weights": (0, 4, 1), "braces": (0, 4, 1), "damper": (0, 3, 1), "shield": (0, 3, 1), "jacket": (0, 3, 1), "fuel": (0, 3, 1),
}


def ring(g, bad, steps=(90, 220)):
    """A hum runs round and round. Pushers must push in time with it, but it changes tone as it fills. Coils hold it only while cold, and one that warms up warms the rest."""
    m, size, coils = len(g["size"]), g["size"], g["coils"]
    around = 6.28 * size / 2
    good_cold, hates, brittle = pick(g["metal"], 1.0, 1.75, .5), pick(g["metal"], .85, 1.4, .6), pick(g["metal"], .4, .8, .3)
    crowd = np.clip(coils * 1.25 / around, 0, 1.6)                                        # coils too close heat each other, too far apart let the hum out between them
    leak0 = .005 + .035 * np.clip(.75 - crowd, 0, 1) + .006 * g["taps"] ** .7 + .002 * g["pushers"]
    hum, lop, cold_loss, strain, sore = np.full(m, .15), np.full(m, .03), np.full(m, .25), np.zeros(m), np.zeros(m)
    lost, tapped = np.zeros(m), .3 * g["draw"]
    log, wear, noise, used = [], np.zeros(m), np.zeros(m), np.zeros(m)
    purity, lively = pick(g["fuel"], 1, .75, .45, 1.1), pick(g["fuel"], 1, 1.45, .8, .75)
    same = np.where(g["pushers"] % np.maximum(g["taps"], 1) == 0, 1.0, .0)                 # pushers and taps in step pull the hum lopsided
    for t in range(sum(steps)):
        ask = .3 if t < steps[0] else 1.0
        jolt = .30 if bad and t % 45 == 20 else 0
        most = .75 * coils ** .5 * g["turns"] ** .6 * good_cold * np.clip(1.25 - .75 * cold_loss * hates, 0, 1.2) * np.clip(1 - .15 * np.clip(strain, 0, 3), .4, 1)     # what the coils can hold right now
        tone = (1.25 - .16 * hum ** .8 / (1 + .25 * coils ** .5) + .05 * strain) / (1 + .10 * g["weights"]) - .05 * g["draw"] * ask * g["taps"] ** .5 * .4       # a full ring hums lower; so does a tapped one
        mine = g["tone"] + g["listening"] * (tone - g["tone"]) * .92
        step = np.exp(-((mine - tone) / (.10 + .05 * g["damper"])) ** 2)
        shove = g["push"] * g["pushers"] ** .7 * lively * .085 * step * (.22 + 1.5 * hum / (hum + 2.5))     # the fuller it hums, the better a push takes hold
        fight = g["push"] * g["pushers"] ** .7 * .05 * (1 - step)                          # out of time they work against it, and that comes out as heat
        over = np.clip(hum / np.maximum(most, .05) - 1, 0, 3)
        tapped = tapped + (g["draw"] * ask - tapped) * np.clip(.35 * g["taps"] / (coils * g["turns"] ** 1.2), .01, 1)      # a big coil answers slowly when you ask it for more
        takes = tapped * g["taps"] ** .6 * .030 * hum * np.where(g["tap place"] == 1, 1.45, 1)          # bunched taps catch the hum where it piles up
        rough = lop * (1 + .5 * (g["tap place"] == 1))
        leak = leak0 * hum * (1 + 1.5 * rough) + .010 * g["damper"] * hum + .25 * over * hum
        before = hum
        hum = np.clip(hum + shove - fight * np.minimum(hum, 1) * .5 - leak - takes, .01, 30)
        shift = np.abs(hum - before)
        lop = np.clip(lop + .035 * hum ** .5 * (np.where(g["tap place"] == 1, .5, .08) * g["draw"] * ask + .25 * same * .4 + .3 * brittle * strain * .2) - lop * (.05 + .10 * g["damper"] + .04 * g["braces"]) + jolt * .8, 0, 3)
        field = hum * g["turns"] ** .35
        strain = strain + (.10 * field ** 1.6 / (1 + .9 * g["braces"]) / (.5 + .12 * size) - strain) * .15
        warmth = (.030 + .055 * lop * hum ** .5 + .9 * over * hum ** .5 * .5 + .20 * fight + .11 * shift * g["turns"] ** .8 * coils ** .5 + .004 * g["shield"] * hum + .012 * hum * g["turns"] ** .5 * hates * .5 + .020 * np.clip(crowd - .9, 0, 1) * hum + jolt * .25 + .012 * (1 - purity) * g["push"]) / (1 + .25 * g["jacket"] * .5)
        power_for_chill = np.where(g["chill runs on"] == 1, np.clip(takes * 9, 0, 1), 1)        # feed the chiller from the ring and it dies with the ring
        cools = (.05 + .20 * g["chill"] * power_for_chill) * cold_loss / (.45 + .055 * coils * g["turns"] ** .4)
        outside = (.022 / (1 + .8 * g["jacket"])) * (1.6 - cold_loss).clip(0)
        cold_loss = np.clip(cold_loss + (warmth * 1.3 + outside - cools) * .5, .02, 3)
        gone = (over > .35)
        lost = lost + gone
        cold_loss = np.where(gone, cold_loss + .10, cold_loss)                             # it lets go all at once and dumps everything as heat
        hum = np.where(gone, hum * .72, hum)
        raw = takes * 26
        cost = .16 * g["chill"] ** 1.2 * (1 + coils / 12) * np.where(g["chill runs on"] == 1, .8, 1) + .20 * g["push"] * g["pushers"] ** .7 * .5 + .10 * g["listening"]
        out = np.maximum(raw - cost, 0)
        log.append(out)
        if t >= sum(steps) - 40:
            wear += (.35 * strain * (.5 + brittle) + .8 * lop * hum ** .5 * .5 + 1.5 * gone + .5 * np.clip(cold_loss - .8, 0, 2) + .06 * g["push"]) / 40
            noise += (.30 * field * (1 + lop) * .55 ** g["shield"] * (1 + .5 * (g["tap place"] == 1)) * .5 + .8 * fight + .05 * g["chill"] ** 1.3 + 1.2 * gone + .05) / 40
            used += (g["push"] ** 1.4 * g["pushers"] ** .7 * .9 * pick(g["fuel"], 1, 1.7, .85, .8) + .25 * g["chill"] + .1) / 40
    blocks = around * 1.2 + coils * (1.2 + .7 * g["turns"]) + 4 * g["chill"] + 2 * g["pushers"] + 1.5 * g["taps"] + 2 * g["weights"] + .35 * around * g["braces"] + 2 * g["damper"] + .2 * around * g["shield"] + .4 * around * g["jacket"] + 2 * (g["listening"] > .05) + 4
    return dict(log=np.array(log), blocks=blocks, use=used, noise=noise, wear=wear, hum=hum, most=most, tone=tone, step=step, lop=lop, cold=cold_loss, strain=strain, lost=lost, start=steps[0])


ENGINES = {"plates": (PLATES, plates), "ember": (EMBER, ember), "wheel": (WHEEL, wheel), "ring": (RING, ring)}


# ---------------------------------------------------------------- the same tests for all
class Engine:
    jobs, people, rounds = JOBS, 700, 34

    def __init__(self, name):
        self.name, (self.genes, self.step) = name, ENGINES[name]
        self.names = list(self.genes)
        self.low, self.high, self.whole = (np.array([v[i] for v in self.genes.values()], float) for i in range(3))

    def tidy(self, x):
        x = np.clip(x, self.low, self.high)
        return np.where(self.whole == 1, np.round(x), x)

    def run(self, x, bad=0):
        o = self.step({k: x[:, i] for i, k in enumerate(self.names)}, bad)
        log = o["log"]
        end = log[-40:].mean(0)
        o["swing"] = log[-40:].std(0) / (end + .05)
        after = log[o["start"]:]
        # awake once it gets to 85% and stays there
        low = after < .75 * end
        o["lag"] = np.where(low.any(0), len(after) - low[::-1].argmax(0), 0) + 1.0
        o["raw"] = end
        o["power"] = end * (1 - np.clip(o["swing"], 0, .8) * .7) / (1 + np.clip(o["wear"] - 1.6, 0, 9))
        return o

    def score(self, x, job, roomy=False):
        """Half the average, half the worst, over the settings as they are and three times slightly off: nobody sets a dial perfectly."""
        off = np.random.default_rng(5).choice([-.03, .03], (3, len(self.names))) * (1 - self.whole) * (self.high - self.low)
        every = np.concatenate([x] + [self.tidy(x + d) for d in off])
        s = self.exact(every, job, roomy).reshape(4, -1)
        return .5 * s.mean(0) + .5 * s.min(0)

    def exact(self, x, job, roomy=False):
        o = self.run(x)
        p = o["power"]
        fits = 1.0 * (o["blocks"] <= (SMALL if job == "tiny" else ROOM) * (1.5 if roomy else 1))
        enough, easy = np.clip(p / 3.0, 0, 1) ** 1.5, 1 / (1 + .35 * o["wear"])
        if job in ("power", "tiny"):
            return p * fits * easy
        if job == "thrifty":
            return p / (o["use"] + .4) * enough * fits * easy
        if job == "quiet":
            return enough * fits * easy / (.3 + o["noise"])
        if job == "nimble":
            return enough * fits * easy * p ** .4 / (6 + o["lag"])
        if job == "lasting":
            return enough * fits * p ** .2 / (.15 + o["wear"])
        hard = self.run(x, 1)
        return np.minimum(np.minimum(hard["power"], p), 12) ** .7 * fits / (.6 + hard["wear"])

    def show(self, x):
        return ", ".join(f"{k} {v:.0f}" if w else f"{k} {v:.2f}" for k, v, w in zip(self.names, x, self.whole))


def breed(args):
    make, name, job, seed = args
    e = make(name)
    people, rounds = e.people, e.rounds
    rng = np.random.default_rng(1000 * seed + e.jobs.index(job))
    many = len(e.names)
    x = e.tidy(rng.uniform(e.low - .49 * e.whole, e.high + .49 * e.whole, (people * 4, many)))
    v = e.score(x, job)
    for t in range(rounds):
        top = np.argsort(-v)[:100]
        best, bv = x[top], v[top]
        a, b = (best[(rng.random(people) ** 1.5 * 100).astype(int)] for _ in range(2))
        kid = np.where(rng.random(a.shape) < .75, a, b) + (rng.random(a.shape) < .15) * rng.normal(0, 1, a.shape) * (e.high - e.low) * (.3 if t < 18 else .1)
        kid = e.tidy(np.where(rng.random(a.shape) < .02, rng.uniform(e.low, e.high, a.shape), kid))
        x, v = np.concatenate([best, kid]), np.concatenate([bv, e.score(kid, job)])
    return x[v.argmax()], v.max()


def ties(args):
    """Change A. How much of this engine's score comes back by then changing B as well, beyond what B could have won anyway? Changes that break the engine count too."""
    make, name, x, job = args
    e = make(name)
    n = len(e.names)
    levels = [np.arange(lo, hi + 1)[np.linspace(0, hi - lo, min(int(hi - lo) + 1, 6)).round().astype(int)] if w else np.linspace(lo, hi, 7) for lo, hi, w in e.genes.values()]

    def with_(base, i, v):
        y = np.repeat(base[None], len(v), 0)
        y[:, i] = v
        return y
    home = e.score(x[None], job, True)[0]
    alone = [e.score(with_(x, i, v), job, True) / home for i, v in enumerate(levels)]
    lost = np.zeros((n, n))
    for i in range(n):
        ok = [j for j in np.argsort(np.abs(levels[i] - x[i])) if abs(alone[i][j] - 1) > .01][:4]
        if not ok:
            continue
        s = e.score(np.concatenate([with_(with_(x, i, [levels[i][j]])[0], b, levels[b]) for j in ok for b in range(n)]), job, True) / home
        at = 0
        for j in ok:
            for b in range(n):
                got = s[at:at + len(levels[b])].max()
                at += len(levels[b])
                if b != i:
                    lost[i, b] = max(lost[i, b], got - alone[i][j] - max(alone[b].max() - 1, 0))
    return lost


# One engine of each kind, the change that breaks it, and different ways out. Every line starts again from the broken engine unless it says otherwise.
PLATES_START = dict(sheets=18, width=2, gap=1, feed=1, flush=.73, coolant=.39, filter=1, draw=.43, wick=1) | {"coolant enters": 1}
EMBER_START = dict(ore=24, shape=1, spacing=1, cover=.01, pump=1.2, rise=1, boiler=6, pressure=1.83, gear=3.36, coolant=1) | {"pump runs on": 1}
WHEEL_START = dict(blades=4, length=2, steep=.42, twist=.6, stiff=.7, chord=.7, gear=.76, magnets=4, grease=1, arm=3)
RING_START = dict(size=6, coils=8, turns=2, chill=1, pushers=3, tone=1.06, push=1.5, taps=4, draw=1.2, braces=1, damper=1, jacket=1)
STORIES = {
    "plates": (PLATES_START, dict(draw=.86), [
        ("cool it harder", dict(coolant=2)), ("bigger sheets", dict(width=3)), ("feed twice the fuel", dict(feed=2)), ("pump unused fuel back", {"return pump": .8}),
        ("bright fuel", dict(fuel=1)), ("wire sheets side by side", dict(wired=2))]),
    "ember": (EMBER_START, dict(), [
        ("more ore", dict(ore=40)), ("fierce ore, rays burn ash off", dict(kind=2)), ("cover moves by itself", dict(follower=1)), ("ore further apart", dict(spacing=2)),
        ("water-like coolant", dict(coolant=0)), ("bigger boiler", dict(boiler=10))]),
    "wheel": (WHEEL_START, dict(gear=1.5), [
        ("more blades", dict(blades=8)), ("lighter magnets", dict(magnets=2)), ("second wheel, turning back", dict(second=2)), ("steepest blades", dict(steep=1)),
        ("longer blades", dict(length=3)), ("longer blades and second wheel", dict(length=3, second=2))]),
    "ring": (RING_START, dict(push=3), [
        ("bigger coil", dict(turns=4)), ("chiller fed by the ring", {"chill runs on": 1}), ("stronger chiller", dict(chill=2.5)), ("take more out", dict(draw=2.5)), ("two more taps", dict(taps=6)), ("one pusher fewer", dict(pushers=2)),
        ("more damping", dict(damper=3)), ("thicker jacket", dict(jacket=4))]),
}


def follow(name):
    e = Engine(name)
    first, twist, ways = STORIES[name]
    base = {k: v[0] for k, v in e.genes.items()} | first
    rows = [("the good engine", base), ("changed: " + ", ".join(f"{k} {v}" for k, v in twist.items()), base | twist)][:1 + bool(twist)] + [(n, base | twist | d) for n, d in ways]
    o = e.run(e.tidy(np.array([[r[k] for k in e.names] for _, r in rows], float)))
    settled = o["log"][o["start"] + 60:]
    print(f"{name}\n{'':34} power    low   high   fuel  noise   wear  blocks")
    for i, (n, _) in enumerate(rows):
        print(f"{n:34}{settled[:, i].mean():6.2f} {settled[:, i].min():6.2f} {settled[:, i].max():6.2f} {o['use'][i]:6.2f} {o['noise'][i]:6.2f} {o['wear'][i]:6.2f} {o['blocks'][i]:7.0f}")


def main(make=Engine, tell=follow):
    mode, name, seed = (sys.argv[1:] + ["breed"])[0], (sys.argv[2:] + ["plates"])[0], int((sys.argv[3:] + ["0"])[0])
    e = make(name)
    jobs = e.jobs
    if mode == "follow":
        tell(name)
    if mode == "breed":
        with multiprocessing.Pool(4) as pool:
            got = pool.map(breed, [(make, name, j, seed + 10 * t) for t in range(2) for j in jobs], 1)
        won = [max(got[i::len(jobs)], key=lambda q: q[1]) for i in range(len(jobs))]
        x, top = np.stack([w[0] for w in won]), np.array([w[1] for w in won])
        np.save(f"/tmp/{name}_{seed}.npy", x)
        table = np.stack([e.score(x, j) for j in jobs], 1) / np.maximum(top, 1e-9) * 100
        print(name + "\n" + " " * 9 + "".join(f"{j:>8}" for j in jobs))
        for i, j in enumerate(jobs):
            print(f"{j:9}" + "".join(f"{v:8.0f}" for v in table[i]) + "  " + e.show(x[i]))
        o = e.run(x)
        keys = [k for k in o if k not in ("log", "start", "way")]
        print("\n" + " " * 9 + "".join(f"{k[:7]:>8}" for k in keys))
        for i, j in enumerate(jobs):
            print(f"{j:9}" + "".join(f"{o[k][i]:8.2f}" for k in keys))
    if mode == "tied":
        x = np.load(f"/tmp/{name}_{seed}.npy")
        with multiprocessing.Pool(4) as pool:
            lost = np.stack(pool.map(ties, [(make, name, a, j) for a, j in zip(x, jobs)], 1))
        off = ~np.eye(len(e.names), dtype=bool)
        most = lost.max(0)
        print(f"{name}: {100 * (most[off] > .05).mean():.0f}% of pairs matter by 5% or more somewhere; on one engine {100 * (lost[:, off] > .05).mean():.0f}%")
        print("others worth changing when you change this: " + ", ".join(f"{a} {(most[i] > .05).sum()}" for i, a in enumerate(e.names)))


if __name__ == "__main__":
    main()
