"""
Console control KINDS for one interior style (docs/plans/console-redesign.md): a style supplies one model per kind
(lever, wheel, button, ...) instead of one model per control. This writes the Create style (2026-12-08: "start with
a Create style Tardis"): andesite casing, brass trim, exposed cogs and shafts, spruce grips, amber lamps. Our own
shapes in the spirit of the Create mod; nothing is copied from its jar (its assets are all rights reserved).

Every kind keeps the same clickable part names in every style (the control files bind actions to them):
  lever, hero_lever, fader: "handle"   wheel, hero_wheel: "wheel"   dial, hero_dial: "knob"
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


# Every kind lies against its panel (2026-12-08: "large but thin ... most controls shouldn't go OUT, out is
# obstructive ... the console is slanted ... I want things to lay down against the console"). y is the panel's
# normal, so nothing here stands up off the slope: plates are 0.3-0.5 px proud of it, grips at most ~2 px, and every
# moving part moves IN the panel's plane (turns about y, slides along x or z), never out of it. Players from 1.5 to
# 3 blocks tall look at them from the rim; tools/console_stations.py checks they can all see every socket.
FLAT = 0.4   # how proud of the panel an inset plate stands, px


def plate(w, d, colour="andesite", trim="brass"):
    """The inset plate a control sits on: a brass edge and an andesite face, FLAT px proud."""
    return [box((-w / 2, 0, -d / 2), (w / 2, FLAT * 0.6, d / 2), trim),
            box((-w / 2 + 0.3, FLAT * 0.6, -d / 2 + 0.3), (w / 2 - 0.3, FLAT, d / 2 - 0.3), colour)]


def lamp(x, z, colour="glow_amber", s=0.8):
    return box((x - s / 2, FLAT, z - s / 2), (x + s / 2, FLAT + 0.3, z + s / 2), colour)


def pip(x, z, colour="brass_light", s=0.5):
    return box((x - s / 2, FLAT, z - s / 2), (x + s / 2, FLAT + 0.15, z + s / 2), colour)


# ---------------------------------------------------------------- levers: lie along the slope, swing within it

def lying_lever(kid, name, does, length, grip, swing, hub_cog=False):
    """A lever lying flat along the slope, its hub up-slope (-z) and its grip toward the operator (+z); it swings
    sideways about the panel's normal, between the off pip (left) and the on pip (right)."""
    c = kind(kid, name, does)
    hz = -length / 2
    w = 2 * math.sin(math.radians(swing)) * length + 3
    c.part("base", (0, 0, 0), *plate(w, length + 3),
           pip(-math.sin(math.radians(swing)) * length * 0.8, hz + math.cos(math.radians(swing)) * length * 0.8,
               "red"),
           pip(math.sin(math.radians(swing)) * length * 0.8, hz + math.cos(math.radians(swing)) * length * 0.8,
               "brass_light"))
    if hub_cog:
        c.part("cog", (0, FLAT, hz), *cog(0, FLAT + 0.3, hz, 2.4, "y", colour="andesite_dark", thick=0.6))
    c.part("handle", (0, FLAT, hz),
           box((-0.9, FLAT, hz - 0.9), (0.9, FLAT + 0.9, hz + 0.9), "brass"),
           box((-0.4, FLAT + 0.2, hz), (0.4, FLAT + 0.8, hz + length - grip[1]), "brass_dark"),
           box((-grip[0] / 2, FLAT + 0.1, hz + length - grip[1]), (grip[0] / 2, FLAT + grip[2], hz + length),
               "spruce"))
    c.part("lamp", (0, 0, 0), lamp(0, hz - 1.4))
    moves = {"handle": {"axis": "y", "off": swing, "on": -swing}}
    if hub_cog:
        moves["cog"] = {"axis": "y", "off": -swing * 2, "on": swing * 2}
    c.action("handle", "toggle", 8, moves, lit={"lamp": "on"})
    return c


lying_lever("lever", "Lever", "A lever lying along the slope, swung left (off) or right (on): handbrake, phase, "
            "yoke, ago/from.", 6.0, (1.6, 1.6, 1.5), 25)
lying_lever("hero_lever", "Great Lever", "The rim's long lever (Dematerialise), with a cog at its hub that turns "
            "as it swings.", 8.0, (3.6, 1.6, 1.8), 22, hub_cog=True)

(kind("fader", "Fader", "A grip sliding up and down a slot in the slope: one notch per click (coordinates).")
 .part("base", (0, 0, 0), *plate(3.0, 14.0),
       box((-0.35, FLAT, -6.0), (0.35, FLAT + 0.05, 6.0), "black"),
       *[pip(-1.0 if n % 2 else -0.9, -6.0 + n, "brass_light" if n != 6 else "red", 0.4) for n in range(13)])
 .part("handle", (0, FLAT, 0),
       box((-1.1, FLAT, -0.8), (1.1, FLAT + 1.3, 0.8), "copper"),
       box((-1.15, FLAT + 1.3, -0.3), (1.15, FLAT + 1.5, 0.3), "brass_light"))
 .action("handle", "steps", 4, {"handle": {"move_step": [0, 0, -0.9]}}, count=13))

# ---------------------------------------------------------------- wheels and dials: flat, turning about the normal


def flat_cog_kind(kid, name, does, r, kind_type, move, **extra):
    c = kind(kid, name, does)
    c.part("base", (0, 0, 0), *plate(r * 2 + 1.2, r * 2 + 1.2, "andesite_dark"),
           *[pip(math.sin(math.radians(a)) * (r + 0.2), -math.cos(math.radians(a)) * (r + 0.2),
                 "red" if a == 0 else "brass_light", 0.4) for a in range(0, 360, 45)])
    c.part("wheel", (0, 0, 0), *cog(0, FLAT + 0.35, 0, r, "y", colour="brass", hub="brass_dark", thick=0.7),
           box((-0.3, FLAT + 0.7, -r * 0.95), (0.3, FLAT + 1.0, -r * 0.3), "red"),
           box((r * 0.55 - 0.6, FLAT + 0.7, -0.6), (r * 0.55 + 0.6, FLAT + 1.7, 0.6), "spruce"))
    c.part("lamp", (0, 0, 0), lamp(r + 0.1, r + 0.1))
    c.action("wheel", kind_type, 6, {"wheel": move}, **extra)
    return c


flat_cog_kind("wheel", "Crank Wheel", "A flat cog turned by its handle: one eighth of a turn per click (power "
              "wheels).", 2.6, "steps", {"axis": "y", "step": -45}, count=8)
flat_cog_kind("hero_wheel", "Great Crank", "The rim's big flat cog (Door): half a turn opens, half closes.",
              4.6, "toggle", {"axis": "y", "off": 0, "on": -180}, lit={"lamp": "on"})


def flat_dial_kind(kid, name, does, r, rim_cog):
    c = kind(kid, name, does)
    marks = [pip(math.sin(math.radians(a)) * (r + 0.1), -math.cos(math.radians(a)) * (r + 0.1),
                 "red" if a == 0 else "brass_light", 0.45) for a in range(0, 360, 45)]
    c.part("base", (0, 0, 0), *plate(r * 2 + 1.4, r * 2 + 1.4), *marks)
    disc = cog(0, FLAT + 0.3, 0, r * 0.85, "y", colour="brass", hub="brass_dark", thick=0.6) if rim_cog else \
        [box((-r * 0.65, FLAT, -r * 0.65), (r * 0.65, FLAT + 0.6, r * 0.65), "brass"),
         box((-r * 0.65, FLAT, -r * 0.65), (r * 0.65, FLAT + 0.6, r * 0.65), "brass", ("y", 45, (0, 0, 0)))]
    c.part("knob", (0, 0, 0), *disc,
           box((-0.35, FLAT + 0.6, -r * 0.8), (0.35, FLAT + 0.9, 0.0), "red"),
           box((-r * 0.25, FLAT + 0.6, -0.5), (r * 0.25, FLAT + 1.4, 0.5), "spruce"))
    c.action("knob", "steps", 5, {"knob": {"axis": "y", "step": -45}}, count=8)
    return c


flat_dial_kind("dial", "Dial", "A flat turning dial: one notch per click (facing, time unit, Y digits).", 2.2, False)
flat_dial_kind("hero_dial", "Great Dial", "The rim's big flat cog dial (Dimension), with a pointer.", 4.2, True)

# ---------------------------------------------------------------- buttons, switches: flush

(kind("button", "Button", "A flush copper push button: does one thing per press (randomiser, fast return, rooms).")
 .part("base", (0, 0, 0), *plate(3.4, 3.4),
       box((-1.4, FLAT, -1.4), (1.4, FLAT + 0.3, 1.4), "brass_dark"))
 .part("button", (0, 0, 0), box((-1.0, FLAT + 0.3, -1.0), (1.0, FLAT + 1.0, 1.0), "copper"),
       box((-0.6, FLAT + 1.0, -0.6), (0.6, FLAT + 1.1, 0.6), "copper_dark"))
 .action("button", "press", 5, {"button": {"move": [0, -0.6, 0]}}))

(kind("switch", "Switch", "A slide switch: the grip slides across its slot, its lamp lit while on (relative, land, "
      "save, thrusters).")
 .part("base", (0, 0, 0), *plate(5.0, 3.0),
       box((-1.6, FLAT, -0.25), (1.6, FLAT + 0.05, 0.25), "black"),
       pip(-2.0, 0.9, "red", 0.45), pip(2.0, 0.9, "brass_light", 0.45))
 .part("switch", (0, 0, 0), box((-1.9, FLAT, -0.8), (-0.5, FLAT + 1.0, 0.8), "iron"),
       box((-1.6, FLAT + 1.0, -0.5), (-0.8, FLAT + 1.2, 0.5), "black"))
 .part("lamp", (0, 0, 0), lamp(0, -1.2, "glow_blue", 0.7))
 .action("switch", "toggle", 4, {"switch": {"move_on": [2.4, 0, 0]}}, lit={"lamp": "on"}))

# ---------------------------------------------------------------- composite kinds

drums = kind("drums", "Time Drums", "Three number drums half sunk in the slope: one digit per click each "
             "(target time).")
drums.part("base", (0, 0, 0), *plate(8.4, 4.0),
           box((-4.2, FLAT, -1.8), (-3.6, FLAT + 0.9, 1.8), "brass"), box((3.6, FLAT, -1.8), (4.2, FLAT + 0.9, 1.8),
                                                                          "brass"))
for i in range(3):
    x = -2.3 + i * 2.3
    drums.part(f"drum_{i + 1}", (x, FLAT, 0),
               box((x - 1.0, FLAT - 0.6, -1.2), (x + 1.0, FLAT + 0.6, 1.2), "cream"),
               box((x - 1.0, FLAT - 0.6, -1.2), (x + 1.0, FLAT + 0.6, 1.2), "cream", ("x", 45, (x, FLAT, 0))),
               box((x - 1.05, FLAT + 0.45, -0.25), (x + 1.05, FLAT + 0.85, 0.25), "black"))
    drums.action(f"drum_{i + 1}", "steps", 5, {f"drum_{i + 1}": {"axis": "x", "step": -36}}, count=10)

memory = kind("memory", "Memory Bank", "Twenty flush brass keys on a spruce board (save / load coordinates).")
memory.part("base", (0, 0, 0), *plate(7.6, 6.2, "spruce", "spruce_dark"))
for r in range(4):
    for col in range(5):
        i = r * 5 + col
        x, z = -2.8 + col * 1.4, -2.1 + r * 1.4
        memory.part(f"slot_{i}", (x, FLAT, z), box((x - 0.5, FLAT, z - 0.5), (x + 0.5, FLAT + 0.7, z + 0.5), "brass"))
        memory.action(f"slot_{i}", "press", 4, {f"slot_{i}": {"move": [0, -0.5, 0]}})

(kind("gauge", "Gauge", "A dial face set into the slope, its needle turning within it to show one value (charge, "
      "rooms).")
 .part("base", (0, 0, 0), *plate(5.0, 5.0, "brass", "brass_dark"),
       box((-2.0, FLAT, -2.0), (2.0, FLAT + 0.1, 2.0), "cream"),
       *[box((-0.12, FLAT + 0.1, -1.9), (0.12, FLAT + 0.15, -1.4), "black", ("y", a, (0, 0, 0)))
         for a in range(-90, 91, 30)])
 .part("needle", (0, 0, 0), box((-0.15, FLAT + 0.15, -1.7), (0.15, FLAT + 0.35, 0.1), "red"),
       box((-0.35, FLAT + 0.15, -0.35), (0.35, FLAT + 0.45, 0.35), "black"))
 .action(None, "gauge", 10, {"needle": {"axis": "y", "from": 90, "to": -90}}))

(kind("screen", "Screen", "A glass screen set flush into the slope, lit while in use (scanner).")
 .part("base", (0, 0, 0), *plate(7.0, 5.0, "brass_dark", "brass"))
 .part("screen", (0, 0, 0), box((-3.0, FLAT, -2.0), (3.0, FLAT + 0.1, 2.0), "glow_blue"))
 .action("screen", "toggle", 4, {}, lit={"screen": "on"}))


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
