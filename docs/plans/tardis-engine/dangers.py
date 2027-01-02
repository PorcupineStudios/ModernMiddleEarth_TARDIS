"""Vortex dangers and engine damage as data, as a data pack would hold them. See ../tardis-dangers.md; variety_test.py checks and flies them."""

# The five places where the ship touches the vortex, and what closing each one costs.
WAYS = {
    "drive": "drifts with the current",
    "fins": "the engine heats up",
    "vents": "nothing can be dumped",
    "wall": "parts must sit deeper inside, which takes room and pipe",
    "fuel": "less range",
}

# damage: (part, what the needles show, what a person sees, what stops it, how it grows)
FAULTS = {
    "hot spot": ("chamber", "hot", "one patch glows", "shut the fuel and flood it until it is really cold", "its heat makes more heat"),
    "crusted fins": ("fins", "hot", "white crust on the fins", "shut the fins and let it melt", "crust makes the fins colder"),
    "torn fin": ("fins", "hot", "a fin is missing", "less throttle, then a new fin", "the next one works harder"),
    "cracked pipe": ("pipe", "hot", "steam from one pipe", "shut that line, use the other", "flow widens it"),
    "steam lock": ("pump", "hot", "the pump screams and nothing moves", "stop the pump and bleed the steam out", "no flow, so more boils"),
    "cracked chamber": ("chamber", "hot", "light leaks out of the chamber wall", "run below half until it is patched", "each hot and cold swing"),
    "surging fuel": ("chamber", "power low", "the flame pulses", "choke the fuel until calm", "each swing is bigger"),
    "clogged pipe": ("pipe", "power low", "a thin, steady flame", "blow the pipe back", "it packs tighter"),
    "power leech": ("cable", "power low", "one cable flickers", "cut that machine until it starves", "it grows on what it eats"),
    "flame-out": ("chamber", "power low", "the chamber goes dark", "relight it with a burst from a power cell", "cells empty meanwhile"),
    "flooded chamber": ("chamber", "power low", "thick dark smoke", "shut the fuel, open a vent until clear", "unburned fuel can flash"),
    "arcing cell": ("power cell", "power low", "sparks from one cell", "cut it off with the divider", "sparks reach the next cell"),
    "tripped machine": ("machine", "power low", "one machine is dead", "switch it back on", "others carry its load"),
    "loose joint": ("pipe", "fuel dropping", "drips between two pipes", "push the joint together by hand", "it shakes wider at high flow"),
    "split tank": ("tank", "fuel dropping", "a wet line down the tank", "pump the fuel to another tank", "a fuller tank leaks faster"),
    "nest in the tank": ("tank", "fuel dropping", "something moves behind the glass", "drain it out of a vent", "it breeds"),
    "flash": ("tank", "fuel dropping", "the fuel lights up", "shut every valve on that tank", "it travels along open pipes"),
    "drive out of step": ("drive", "off course", "one side runs ahead", "throttle that side down until they match", "the pull grows"),
    "knocked off heading": ("drive", "off course", "the stars swing past", "take a new fix, set the heading again", "every second is distance"),
    "blocked drive": ("drive", "off course", "a grinding noise on one side", "run it backwards for a moment", "it wears the drive"),
    "stiff valve": ("valve", "won't obey", "the wheel turns slowly", "work it back and forth by hand", "it slows until it seizes"),
    "repeating valve": ("valve", "won't obey", "it moves by itself, as before", "hold it still through one repeat", "the repeats get closer"),
    "reversed pump": ("pump", "won't obey", "the pump turns the wrong way", "stop it fully, then start again", "it empties what it should fill"),
    "jammed vent": ("vent", "won't obey", "something is wedged in it", "blast it out with pressure", "pressure backs up behind it"),
    "drifting gauge": ("gauge", "reads wrong", "it disagrees with the one beside it", "set it again from a good gauge", "the error grows"),
    "late gauge": ("gauge", "reads wrong", "it shows what was true before", "run by eye until out of the loop", "it falls further behind"),
    "blind gauge": ("gauge", "reads wrong", "the needle spins", "unplug it, then plug it in", "its circuit acts on nonsense"),
    "dented pipe": ("pipe", "hot", "a pipe is pinched", "swap that piece", "pressure builds before the dent"),
    "overcharged cell": ("power cell", "about to burst", "a cell shines white", "spend power, fast", "it keeps filling"),
    "burst pipe": ("pipe", "about to burst", "a bulge, then a spray", "open a valve to let pressure out", "only full, hot pipes"),
    "hole in the wall": ("wall", "about to burst", "the vortex shows through", "patch it, or empty that room", "every beat hits harder there"),
}

# danger: why it exists, where, what is certain, seconds between beats, does speed matter, and twelve cards: (damage, way in, how many)
DANGERS = {
    "time wind": dict(where="fast streams", certain="whatever faces out wears; harder the faster you fly", beat=10, speed=True,
                      cards=[("cracked pipe", "wall", 5), ("torn fin", "fins", 2), ("loose joint", "wall", 2), ("drifting gauge", "wall", 1), ("knocked off heading", "drive", 1)]),
    "shear": dict(where="seams between two currents", certain="front and back of the ship age at different speeds", beat=9, speed=True,
                  cards=[("loose joint", "wall", 4), ("drive out of step", "drive", 4), ("stiff valve", "wall", 2), ("split tank", "wall", 1)]),
    "hot water": dict(where="currents press together", certain="fins shed only half their heat", beat=12, speed=False,
                      cards=[("hot spot", "drive", 5), ("steam lock", "fins", 3), ("burst pipe", "wall", 2), ("flooded chamber", "fuel", 1)]),
    "thin water": dict(where="currents pull apart", certain="fins chill, and the drive slips", beat=12, speed=False,
                       cards=[("crusted fins", "fins", 5), ("flame-out", "drive", 3), ("clogged pipe", "fuel", 2), ("cracked chamber", "fins", 1)]),
    "still water": dict(where="the middle of big loops", certain="something living takes hold", beat=15, speed=False,
                        cards=[("power leech", "wall", 4), ("clogged pipe", "vents", 3), ("nest in the tank", "vents", 2), ("blocked drive", "drive", 2)]),
    "echo": dict(where="small tight whirls", certain="the last ten seconds of signals play again", beat=12, speed=False,
                 cards=[("repeating valve", "drive", 5), ("late gauge", "wall", 3), ("surging fuel", "fuel", 2), ("reversed pump", "drive", 1)]),
    "storm": dict(where="moves along the currents", certain="a strike after five seconds of warning", beat=14, speed=False,
                  cards=[("tripped machine", "drive", 4), ("blind gauge", "wall", 3), ("arcing cell", "fins", 2), ("reversed pump", "drive", 1), ("flash", "fuel", 1)]),
    "wreckage": dict(where="where drifting things gather", certain="a knock every few seconds; salvage floats here", beat=6, speed=True,
                     cards=[("dented pipe", "wall", 3), ("torn fin", "fins", 2), ("jammed vent", "vents", 2), ("blocked drive", "drive", 2), ("hole in the wall", "wall", 1)]),
    "bloom": dict(where="around rifts", certain="tanks and cells fill by themselves", beat=12, speed=False,
                  cards=[("flooded chamber", "fuel", 4), ("overcharged cell", "fins", 3), ("surging fuel", "fuel", 3), ("hot spot", "drive", 1)]),
}
DECK = 12                          # cards in each danger's deck; what the list leaves over is "nothing breaks this time"

# The machine's own malfunctions: nothing to do with the place, only with how long it runs and how it is built. Also twelve cards.
MALFUNCTIONS = [("stiff valve", 2), ("drifting gauge", 2), ("hot spot", 2), ("surging fuel", 1), ("flame-out", 1), ("steam lock", 1),
                ("loose joint", 1), ("tripped machine", 1), ("arcing cell", 1)]

# What one beat of each danger throws at the ship, in the six kinds of damage a shield and a hull deal with.
KINDS = ("wear", "force", "heat", "charge", "life", "echo")
VALUES = {
    "time wind": {"wear": 3, "force": 1},
    "shear": {"force": 3, "wear": 1},
    "hot water": {"heat": 3, "force": 1},
    "thin water": {"heat": -3},                                   # cold is heat the other way
    "still water": {"life": 3},
    "echo": {"echo": 3},
    "storm": {"charge": 4, "force": 1},
    "wreckage": {"force": 4, "wear": 1},
    "bloom": {"charge": 2, "heat": 1},
}
