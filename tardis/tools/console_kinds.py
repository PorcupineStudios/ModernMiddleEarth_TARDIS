"""
Console control KINDS for one interior style (docs/plans/console-redesign.md): a style supplies one model per kind
(lever, wheel, button, ...) instead of one model per control. This writes the Create style (2026-12-08: "start with
a Create style Tardis"): andesite casing, brass trim, exposed cogs and shafts, spruce grips, amber lamps. Our own
shapes in the spirit of the Create mod; nothing is copied from its jar (its assets are all rights reserved).

Every kind keeps the same clickable part names in every style (the control files bind actions to them):
  lever, hero_lever, notched_lever: "handle"   wheel, hero_wheel: "wheel"   dial, hero_dial: "knob"
  button: "button"   switch: "switch"   drums: "drum_1".."drum_3"   memory: "slot_0".."slot_19"
  screen: "screen"   gauge: nothing (a needle that shows a value)

Writes:
  assets/tardis_rb/console/controls/create/<kind>.json   game models (format of tools/flight_controls.py)
  assets/tardis_rb/console/style/create.json             the style: texture + kind -> model
  assets/tardis_rb/textures/entity/controls/create.png (+ _glow)
  tools/console_kinds/create/<kind>.bbmodel             for Blockbench
  tools/console_kinds/create_preview.png                 every kind off and on

Run from the repo root: python3 tardis/tools/console_kinds.py
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import flight_controls as fc  # noqa: E402

STYLE = "create"
ASSETS = fc.ASSETS
MODELS = os.path.join(ASSETS, "console", "controls", STYLE)
STYLES = os.path.join(ASSETS, "console", "style")
OUT = os.path.join(HERE, "console_kinds", STYLE)
TEXTURE = f"tardis_rb:textures/entity/controls/{STYLE}.png"
GLOW = f"tardis_rb:textures/entity/controls/{STYLE}_glow.png"

# the Create style's palette (4 x 4 swatches on 32 x 32, as flight_controls.py)
fc.COLOURS = {
    "andesite": (132, 134, 128), "andesite_dark": (86, 88, 84), "andesite_light": (168, 170, 162),
    "brass": (204, 160, 72), "brass_dark": (140, 100, 40), "brass_light": (236, 206, 120),
    "copper": (190, 104, 66), "copper_dark": (122, 62, 40), "spruce": (110, 76, 46), "spruce_dark": (70, 48, 30),
    "iron": (200, 200, 196), "cream": (232, 220, 186), "red": (176, 46, 38), "black": (34, 32, 30),
    "glow_amber": (255, 186, 70), "glow_blue": (120, 210, 255),
}
fc.GLOWS = {k for k in fc.COLOURS if k.startswith("glow_")}
fc.SLOT = {name: i for i, name in enumerate(fc.COLOURS)}

box = fc.box
KINDS = []


def kind(kid, name, does):
    c = fc.Control(kid, name, "Create style", does, group=STYLE)
    KINDS.append(c)
    return c


def cog(cx, cy, cz, r, axis, colour="andesite", hub="brass", teeth=8, thick=1.0):
    """A cogwheel: a square body turned to look round, a hub and teeth, turning on `axis` ('y' flat, 'z' facing
    the operator, 'x' facing sideways). Boxes only, so it stays Minecraft-like."""
    if axis == "x":
        out = []
        for b in cog(cx, cy, cz, r, "z", colour, hub, teeth, thick):
            f = [cx + (b["from"][2] - cz), b["from"][1], cz + (b["from"][0] - cx)]
            t = [cx + (b["to"][2] - cz), b["to"][1], cz + (b["to"][0] - cx)]
            rot = ("x", -b["rot"][1], (cx, cy, cz)) if b["rot"] else None
            out.append(box([min(f[i], t[i]) for i in range(3)], [max(f[i], t[i]) for i in range(3)], b["colour"], rot))
        return out
    out = []
    h = thick / 2
    for turn in (0, 45):
        if axis == "y":
            out.append(box((cx - r * 0.72, cy - h, cz - r * 0.72), (cx + r * 0.72, cy + h, cz + r * 0.72), colour,
                           ("y", turn, (cx, cy, cz))))
        else:
            out.append(box((cx - r * 0.72, cy - r * 0.72, cz - h), (cx + r * 0.72, cy + r * 0.72, cz + h), colour,
                           ("z", turn, (cx, cy, cz))))
    tw = max(0.5, r * 0.32)
    for i in range(teeth):
        a = 360 / teeth * i
        if axis == "y":
            out.append(box((cx - tw / 2, cy - h, cz - r), (cx + tw / 2, cy + h, cz - r * 0.7), colour,
                           ("y", a, (cx, cy, cz))))
        else:
            out.append(box((cx - tw / 2, cy + r * 0.7, cz - h), (cx + tw / 2, cy + r, cz + h), colour,
                           ("z", a, (cx, cy, cz))))
    hr = r * 0.32
    if axis == "y":
        out.append(box((cx - hr, cy - h - 0.1, cz - hr), (cx + hr, cy + h + 0.15, cz + hr), hub))
    else:
        out.append(box((cx - hr, cy - hr, cz - h - 0.1), (cx + hr, cy + hr, cz + h + 0.15), hub))
    return out


def casing(w, d, h=1.0, top="andesite"):
    """The andesite-and-brass plinth every control stands on."""
    return [box((-w / 2, 0, -d / 2), (w / 2, h * 0.35, d / 2), "andesite_dark"),
            box((-w / 2 + 0.2, h * 0.35, -d / 2 + 0.2), (w / 2 - 0.2, h, d / 2 - 0.2), top),
            box((-w / 2, h * 0.35, d / 2 - 0.35), (w / 2, h * 0.6, d / 2), "brass")]


def lamp(x, z, y, colour="glow_amber", s=0.7):
    return box((x - s / 2, y, z - s / 2), (x + s / 2, y + 0.5, z + s / 2), colour)


# ---------------------------------------------------------------- levers

(kind("lever", "Lever", "A two-way lever: on or off (handbrake, phase lever, yoke, ago/from).")
 .part("base", (0, 0, 0), *casing(4, 5),
       box((-1.6, 1, -1), (-1.0, 3, 1), "brass"), box((1.0, 1, -1), (1.6, 3, 1), "brass"),
       box((-1.0, 2.0, -0.3), (1.0, 2.6, 0.3), "iron"))
 .part("handle", (0, 2.3, 0),
       box((-0.4, 2.3, -0.4), (0.4, 6.5, 0.4), "brass_dark"), box((-0.8, 6.5, -0.8), (0.8, 8.2, 0.8), "spruce"),
       box((-0.85, 8.2, -0.85), (0.85, 8.5, 0.85), "brass"))
 .part("lamp", (0, 0, 0), lamp(1.4, 1.8, 1.0))
 .action("handle", "toggle", 6, {"handle": {"axis": "x", "off": 30, "on": -30}}, lit={"lamp": "on"}))

(kind("hero_lever", "Great Lever", "The big rim lever (Dematerialise): a cog turns with it.")
 .part("base", (0, 0, 0), *casing(7, 7, 1.4),
       box((-2.8, 1.4, -1.6), (-2.0, 5.2, 1.6), "brass"), box((2.0, 1.4, -1.6), (2.8, 5.2, 1.6), "brass"),
       box((-2.0, 3.6, -0.4), (2.0, 4.4, 0.4), "iron"))
 .part("cog", (3.4, 4.0, 0), *cog(3.4, 4.0, 0.0, 2.4, "x", thick=0.8))
 .part("handle", (0, 4, 0),
       box((-0.55, 4, -0.55), (0.55, 11.5, 0.55), "brass_dark"),
       box((-2.6, 11.5, -0.75), (2.6, 12.9, 0.75), "spruce"),
       box((-3.0, 11.4, -0.85), (-2.6, 13.0, 0.85), "brass"), box((2.6, 11.4, -0.85), (3.0, 13.0, 0.85), "brass"))
 .part("lamp", (0, 0, 0), lamp(-2.4, 2.8, 1.4, s=0.9), lamp(2.4, 2.8, 1.4, s=0.9))
 .action("handle", "toggle", 10, {"handle": {"axis": "x", "off": 35, "on": -35}}, lit={"lamp": "on"}))

(kind("notched_lever", "Notched Lever", "A lever on a brass quadrant: one notch per click (coordinates).")
 .part("base", (0, 0, 0), *casing(3.4, 4),
       *[box((-1.3, 1.0, -0.35), (1.3, 1.6, 0.35), "brass", ("x", a, (0, 1.0, 0))) for a in range(-60, 61, 20)],
       box((-0.6, 1.0, -0.6), (0.6, 2.2, 0.6), "iron"))
 .part("handle", (0, 1.6, 0),
       box((-0.3, 1.6, -0.3), (0.3, 6.0, 0.3), "brass_dark"), box((-0.7, 6.0, -0.7), (0.7, 7.2, 0.7), "copper"))
 .action("handle", "steps", 4, {"handle": {"axis": "x", "step": -10}}, count=13))

# ---------------------------------------------------------------- wheels and dials


def standing_cog_kind(kid, name, does, r, kind_type, move):
    c = kind(kid, name, does)
    c.part("base", (0, 0, 0), *casing(r * 2 + 0.4, 3.4),
           box((-0.9, 1, -1.2), (0.9, r + 1.4, 0.0), "andesite_light"))
    c.part("wheel", (0, r + 1.4, 0.6), *cog(0, r + 1.4, 0.6, r, "z", thick=1.0),
           box((r * 0.55 - 0.4, r + 1.0, 1.1), (r * 0.55 + 0.4, r + 1.8, 2.6), "spruce"))
    c.part("lamp", (0, 0, 0), lamp(r * 0.8, 1.6, 1.0))
    c.action("wheel", kind_type, 6, {"wheel": move}, **({"count": 8} if kind_type == "steps" else
                                                        {"lit": {"lamp": "on"}}))
    return c


standing_cog_kind("wheel", "Crank Wheel", "A hand-cranked cog: one eighth of a turn per click (power wheels).",
                  2.2, "steps", {"axis": "z", "step": -45})
standing_cog_kind("hero_wheel", "Great Crank", "The big rim crank (Door): half a turn opens, half closes.",
                  4.2, "toggle", {"axis": "z", "off": 0, "on": -180})


def flat_dial_kind(kid, name, does, r, rim_cog):
    c = kind(kid, name, does)
    marks = [box((-0.2, 1.0, -r - 0.3), (0.2, 1.3, -r + 0.4), "brass_light", ("y", a, (0, 0, 0)))
             for a in range(0, 360, 45)]
    c.part("base", (0, 0, 0), *casing(r * 2 + 1.4, r * 2 + 1.4), *marks)
    knob = cog(0, 1.5, 0, r * 0.8, "y", colour="brass", hub="brass_dark", thick=0.9) if rim_cog else \
        [box((-r * 0.6, 1.0, -r * 0.6), (r * 0.6, 1.9, r * 0.6), "brass")]
    c.part("knob", (0, 0, 0), *knob,
           box((-0.35, 1.9, -r * 0.75), (0.35, 2.4, 0.2), "red"),
           box((-0.5, 1.9, -0.5), (0.5, 3.0, 0.5), "spruce"))
    c.action("knob", "steps", 5, {"knob": {"axis": "y", "step": -45}}, count=8)
    return c


flat_dial_kind("dial", "Dial", "A turning dial: one notch per click (facing, time unit).", 2.2, False)
flat_dial_kind("hero_dial", "Great Dial", "The big rim dial (Dimension): a brass cog with a pointer.", 3.8, True)

# ---------------------------------------------------------------- buttons, switches

(kind("button", "Button", "Does one thing once per press (randomiser, fast return, room buttons).")
 .part("base", (0, 0, 0), *casing(3.4, 3.4),
       box((-1.3, 1.0, -1.3), (1.3, 1.5, 1.3), "brass"))
 .part("button", (0, 0, 0), box((-0.9, 1.5, -0.9), (0.9, 2.4, 0.9), "copper"),
       box((-0.6, 2.4, -0.6), (0.6, 2.6, 0.6), "copper_dark"))
 .action("button", "press", 5, {"button": {"move": [0, -0.7, 0]}}))

(kind("switch", "Switch", "A small brass toggle with its lamp (modes: relative, land, save, thrusters).")
 .part("base", (0, 0, 0), *casing(3, 3.6),
       box((-0.8, 1.0, -0.9), (0.8, 1.6, 0.9), "brass_dark"))
 .part("switch", (0, 1.5, 0), box((-0.3, 1.5, -0.3), (0.3, 4.2, 0.3), "iron"),
       box((-0.5, 4.2, -0.5), (0.5, 4.8, 0.5), "black"))
 .part("lamp", (0, 0, 0), lamp(0, 1.3, 1.0, "glow_blue", s=0.8))
 .action("switch", "toggle", 4, {"switch": {"axis": "x", "off": 25, "on": -25}}, lit={"lamp": "on"}))

# ---------------------------------------------------------------- composite kinds

drums = kind("drums", "Time Drums", "Three number drums: one digit per click each (target time).")
drums.part("base", (0, 0, 0), *casing(8, 4),
           box((-3.9, 1, -1.2), (-3.3, 3.8, 1.2), "brass"), box((3.3, 1, -1.2), (3.9, 3.8, 1.2), "brass"),
           box((-3.3, 1.0, 1.0), (3.3, 1.6, 1.4), "brass_dark"))
for i in range(3):
    x = -2.2 + i * 2.2
    drums.part(f"drum_{i + 1}", (x, 2.4, 0),
               box((x - 0.9, 1.4, -1.0), (x + 0.9, 3.4, 1.0), "cream"),
               box((x - 0.9, 1.4, -1.0), (x + 0.9, 3.4, 1.0), "cream", ("x", 45, (x, 2.4, 0))),
               box((x - 0.95, 3.0, -0.2), (x + 0.95, 3.5, 0.2), "black"))
    drums.action(f"drum_{i + 1}", "steps", 5, {f"drum_{i + 1}": {"axis": "x", "step": -36}}, count=10)

memory = kind("memory", "Memory Bank", "Twenty brass keys on a spruce board (save / load coordinates).")
memory.part("base", (0, 0, 0), box((-3.8, 0, -3.1), (3.8, 0.6, 3.1), "spruce_dark"),
            box((-3.5, 0.6, -2.8), (3.5, 1.0, 2.8), "spruce"),
            box((-3.8, 0.6, 2.7), (3.8, 1.0, 3.1), "brass"))
for r in range(4):
    for col in range(5):
        i = r * 5 + col
        x, z = -2.8 + col * 1.4, -2.1 + r * 1.4
        memory.part(f"slot_{i}", (x, 1, z), box((x - 0.5, 1.0, z - 0.5), (x + 0.5, 1.7, z + 0.5), "brass"))
        memory.action(f"slot_{i}", "press", 4, {f"slot_{i}": {"move": [0, -0.6, 0]}})

(kind("gauge", "Gauge", "A brass-rimmed dial with a needle that shows one value (charge, rooms).")
 .part("base", (0, 0, 0), *casing(5, 2.4),
       box((-2.2, 1.0, -0.6), (2.2, 5.4, 0.2), "brass"), box((-1.8, 1.4, 0.2), (1.8, 5.0, 0.4), "cream"),
       *[box((-0.12, 4.3, 0.4), (0.12, 4.8, 0.5), "black", ("z", a, (0, 2.8, 0))) for a in range(-60, 61, 30)])
 .part("needle", (0, 2.8, 0.5), box((-0.15, 2.8, 0.45), (0.15, 4.6, 0.6), "red"),
       box((-0.35, 2.55, 0.45), (0.35, 3.05, 0.7), "black"))
 .action(None, "gauge", 10, {"needle": {"axis": "z", "from": 60, "to": -60}}))

(kind("screen", "Screen", "A brass-framed glass screen that lights while in use (scanner).")
 .part("base", (0, 0, 0), *casing(7, 3),
       box((-3.2, 1.0, -0.8), (3.2, 5.6, 0.0), "brass_dark"), box((-3.4, 5.6, -0.9), (3.4, 6.0, 0.1), "brass"))
 .part("screen", (0, 0, 0), box((-2.8, 1.4, 0.0), (2.8, 5.2, 0.15), "glow_blue"))
 .action("screen", "toggle", 4, {}, lit={"screen": "on"}))

# the great lever's cog turns with the handle
next(k for k in KINDS if k.id == "hero_lever").actions[0]["moves"]["cog"] = {"axis": "x", "off": -70, "on": 70}


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(STYLES, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    tex = fc.palette(False)
    tex.save(os.path.join(fc.TEXTURES, f"{STYLE}.png"))
    fc.palette(True).save(os.path.join(fc.TEXTURES, f"{STYLE}_glow.png"))
    kinds = {}
    for c in KINDS:
        g = fc.game_json(c)
        g["_comment"] = "Made by tardis/tools/console_kinds.py; edit the script, not this file."
        g["texture"], g["glow_texture"] = TEXTURE, GLOW
        with open(os.path.join(MODELS, c.id + ".json"), "w") as f:
            json.dump(g, f, separators=(",", ":"))
        bb = fc.bbmodel(c, tex)
        with open(os.path.join(OUT, c.id + ".bbmodel"), "w") as f:
            json.dump(bb, f, indent=1)
        kinds[c.id] = f"{STYLE}/{c.id}"
    style = {"_comment": "Made by tardis/tools/console_kinds.py. An interior style: one model per control kind.",
             "name": "Create", "body": "create", "texture": TEXTURE, "glow_texture": GLOW, "kinds": kinds}
    with open(os.path.join(STYLES, STYLE + ".json"), "w") as f:
        json.dump(style, f, indent=2)
    fc.preview(KINDS).save(os.path.join(HERE, "console_kinds", f"{STYLE}_preview.png"))
    print(f"{len(KINDS)} kinds written for style {STYLE}")


if __name__ == "__main__":
    main()
