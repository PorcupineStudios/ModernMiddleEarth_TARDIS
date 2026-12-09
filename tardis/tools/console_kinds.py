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
# normal and every moving part moves IN the panel's plane (turns about y, slides along x or z).
#
# Second pass (2026-12-09, docs/plans/console-feel.md, "why it doesn't feel right", measured): no plate per control
# (the body sets each GROUP of controls in one dark inlay with a brass bezel, tools/create_console.py); every kind
# drawn at one scale (0.5: 32 texels a block); moving parts 2-3 px proud so they cast a silhouette; handles in
# brass, iron and ivory so they stand out at least 3:1 against the dark inlay; and each kind its own outline (long
# bar, T-bar, slot, spoked ring, knurled knob with a pointer, square cap, half-moon gauge...), so a glance tells
# them apart.
B = 0.3      # the inlay the controls sit on stands this proud of the panel (px)
FLAT = B     # kept for older callers


def lamp(x, z, colour="glow_amber", s=1.2):
    """A pilot lamp: a brass cup with a glowing lens."""
    return [box((x - s / 2 - 0.3, B, z - s / 2 - 0.3), (x + s / 2 + 0.3, B + 0.6, z + s / 2 + 0.3), "brass_dark"),
            box((x - s / 2, B + 0.6, z - s / 2), (x + s / 2, B + 1.1, z + s / 2), colour)]


def pip(x, z, colour="brass_light", s=0.6):
    return box((x - s / 2, B, z - s / 2), (x + s / 2, B + 0.25, z + s / 2), colour)


def ring(r, w, y0, y1, colour, n=8):
    """A flat ring of n bars (a polygon outline) of radius r and width w, lying on the panel."""
    side = 2 * r * math.tan(math.pi / n) + 0.1
    return [box((-side / 2, y0, -r - w / 2), (side / 2, y1, -r + w / 2), colour, ("y", 360 / n * i, (0, 0, 0)))
            for i in range(n)]


# ---------------------------------------------------------------- levers: lie along the slope, swing within it

def lying_lever(kid, name, does, length, swing, hero=False):
    """A lever lying flat along the slope, its hub up-slope (-z) and its grip toward the operator (+z); it swings
    sideways about the panel's normal, between the off pip (left, red) and the on pip (right)."""
    c = kind(kid, name, does)
    hz = -length / 2
    sx, sz = math.sin(math.radians(swing)) * length, hz + math.cos(math.radians(swing)) * length
    base = [box((-2.0, B, hz - 2.0), (2.0, B + 1.0, hz + 2.0), "brass_dark"),
            pip(-sx, sz + 1.6, "red", 0.9), pip(sx, sz + 1.6, "brass_light", 0.9)]
    # the arc the grip travels, marked in the inlay
    for i in range(-3, 4):
        a = math.radians(swing * i / 3)
        base.append(pip(math.sin(a) * (length + 0.4), hz + math.cos(a) * (length + 0.4), "brass_dark", 0.5))
    c.part("base", (0, 0, 0), *base)
    if hero:
        c.part("cog", (0, B, hz), *cog(0, B + 1.2, hz, 4.2, "y", colour="iron", hub="brass_dark", thick=1.0, teeth=10))
        handle = [box((-1.6, B + 1.6, hz - 1.6), (1.6, B + 3.0, hz + 1.6), "brass_light"),
                  box((-1.0, B + 1.4, hz), (1.0, B + 2.6, hz + length - 1.5), "brass"),
                  box((-3.5, B + 1.0, hz + length - 2.2), (3.5, B + 3.0, hz + length), "cream"),
                  box((-3.9, B + 1.2, hz + length - 2.0), (-3.3, B + 2.8, hz + length - 0.2), "brass_dark"),
                  box((3.3, B + 1.2, hz + length - 2.0), (3.9, B + 2.8, hz + length - 0.2), "brass_dark")]
    else:
        handle = [box((-1.3, B + 1.0, hz - 1.3), (1.3, B + 2.2, hz + 1.3), "brass_light"),
                  box((-0.7, B + 0.8, hz), (0.7, B + 2.0, hz + length - 2.2), "brass"),
                  box((-1.4, B + 0.4, hz + length - 2.8), (1.4, B + 2.8, hz + length), "cream"),
                  box((-1.0, B + 2.8, hz + length - 2.4), (1.0, B + 3.0, hz + length - 0.4), "iron")]
    c.part("handle", (0, B, hz), *handle)
    c.part("lamp", (0, 0, 0), *lamp(0, hz - 3.4))
    moves = {"handle": {"axis": "y", "off": swing, "on": -swing}}
    if hero:
        moves["cog"] = {"axis": "y", "off": -swing * 2.5, "on": swing * 2.5}
    c.action("handle", "toggle", 10 if hero else 8, moves, lit={"lamp": "on"})
    return c


lying_lever("lever", "Lever", "A lever lying along the slope with an ivory grip, swung left (off) or right (on): "
            "handbrake, phase, yoke, ago/from.", 10.0, 25)
lying_lever("hero_lever", "Great Lever", "The rim's long T-handled lever (Dematerialise); the toothed wheel at its "
            "hub turns as it swings.", 13.0, 22, hero=True)

(kind("fader", "Fader", "An ivory-topped grip sliding along a brass-railed slot: one notch per click "
      "(coordinates; the red tick is zero).")
 .part("base", (0, 0, 0),
       box((-2.1, B, -6.6), (-1.3, B + 0.8, 6.6), "brass"), box((1.3, B, -6.6), (2.1, B + 0.8, 6.6), "brass"),
       box((-1.3, B, -6.6), (1.3, B + 0.1, 6.6), "black"),
       box((-2.1, B, -7.3), (2.1, B + 1.0, -6.6), "brass_dark"), box((-2.1, B, 6.6), (2.1, B + 1.0, 7.3), "brass_dark"),
       *[pip(-3.0 if (n - 6) % 3 else -3.3, -5.4 + n * 0.9, "red" if n == 6 else "brass_light",
             0.45 if (n - 6) % 3 else 0.8) for n in range(13)])
 .part("handle", (0, B, 0),
       box((-2.8, B + 0.6, -1.3), (2.8, B + 2.4, 1.3), "copper"),
       box((-2.6, B + 2.4, -0.9), (2.6, B + 3.0, 0.9), "cream"),
       box((-0.5, B + 0.2, -1.6), (0.5, B + 0.8, 1.6), "copper_dark"))
 .action("handle", "steps", 4, {"handle": {"move_step": [0, 0, -0.9]}}, count=13))

# ---------------------------------------------------------------- wheels and dials: flat, turning about the normal

(kind("wheel", "Crank Wheel", "A toothed iron wheel turned by its ivory crank knob: one eighth of a turn per click "
      "(power wheels).")
 .part("base", (0, 0, 0), box((-1.6, B, -1.6), (1.6, B + 0.6, 1.6), "brass_dark"),
       *[pip(math.sin(math.radians(a)) * 4.7, -math.cos(math.radians(a)) * 4.7,
             "red" if a == 0 else "brass_light", 0.6) for a in range(0, 360, 45)])
 .part("wheel", (0, 0, 0), *cog(0, B + 1.0, 0, 3.8, "y", colour="iron", hub="brass", thick=1.2, teeth=10),
       box((-0.4, B + 1.6, -3.4), (0.4, B + 1.9, -1.2), "red"),
       box((1.6, B + 1.6, -0.9), (3.5, B + 3.0, 0.9), "cream"))
 .action("wheel", "steps", 6, {"wheel": {"axis": "y", "step": -45}}, count=8))

hw = kind("hero_wheel", "Great Handwheel", "The rim's big spoked valve wheel (Door): half a turn opens, half closes.")
hw.part("base", (0, 0, 0), box((-2.2, B, -2.2), (2.2, B + 0.8, 2.2), "brass_dark"),
        pip(-8.6, 0, "red", 1.0), pip(8.6, 0, "brass_light", 1.0))
hw.part("wheel", (0, 0, 0), *ring(7.0, 1.6, B + 1.0, B + 2.8, "brass", n=12),
        *[box((-0.6, B + 1.2, -6.4), (0.6, B + 2.2, 0), "brass_dark", ("y", a, (0, 0, 0))) for a in (0, 120, 240)],
        box((-1.6, B + 1.0, -1.6), (1.6, B + 2.8, 1.6), "brass_light"),
        box((-0.9, B + 2.8, -7.6), (0.9, B + 3.4, -6.4), "red"))
hw.part("lamp", (0, 0, 0), *lamp(6.6, 6.6))
hw.action("wheel", "toggle", 8, {"wheel": {"axis": "y", "off": 0, "on": -180}}, lit={"lamp": "on"})


def knob(kid, name, does, r, hero):
    """A knurled knob (an octagon with ridges) and a long pointer over a scale of ticks."""
    c = kind(kid, name, does)
    marks = [pip(math.sin(math.radians(a)) * (r + 0.9), -math.cos(math.radians(a)) * (r + 0.9),
                 "red" if a == 0 else "brass_light", 0.7 if a % 90 == 0 else 0.45) for a in range(0, 360, 45)]
    base = [box((-r * 0.5, B, -r * 0.5), (r * 0.5, B + 0.4, r * 0.5), "brass_dark")] + marks
    if hero:
        base += ring(r + 2.6, 0.8, B, B + 0.5, "brass_dark", n=16)
    c.part("base", (0, 0, 0), *base)
    body = [box((-r * 0.7, B + 0.4, -r * 0.7), (r * 0.7, B + 2.4, r * 0.7), "brass"),
            box((-r * 0.7, B + 0.4, -r * 0.7), (r * 0.7, B + 2.4, r * 0.7), "brass", ("y", 45, (0, 0, 0))),
            box((-r * 0.45, B + 2.4, -r * 0.45), (r * 0.45, B + 2.8, r * 0.45), "cream"),
            box((-0.45, B + 1.0, -r - 0.5), (0.45, B + 1.8, -r * 0.6), "red")]
    if hero:
        body += [box((-r * 0.85, B + 0.6, -0.6), (r * 0.85, B + 3.0, 0.6), "brass_light"),
                 box((-0.6, B + 0.6, -r * 0.85), (0.6, B + 3.0, r * 0.85), "brass_light")]
    c.part("knob", (0, 0, 0), *body)
    c.action("knob", "steps", 5, {"knob": {"axis": "y", "step": -45}}, count=8)
    return c


knob("dial", "Dial", "A knurled brass knob with an ivory cap and a red pointer over its scale: one notch per click "
     "(facing, time unit, Y digits).", 2.6, False)
knob("hero_dial", "Great Dial", "The rim's big cross-handled dial in its scale ring (Dimension).", 4.6, True)

# ---------------------------------------------------------------- buttons, switches

(kind("button", "Button", "A square copper push cap in a brass collar: does one thing per press (randomiser, fast "
      "return, rooms).")
 .part("base", (0, 0, 0), box((-2.2, B, -2.2), (2.2, B + 0.9, 2.2), "brass"),
       box((-1.7, B + 0.9, -1.7), (1.7, B + 1.0, 1.7), "black"))
 .part("button", (0, 0, 0), box((-1.5, B + 0.9, -1.5), (1.5, B + 2.4, 1.5), "copper"),
       box((-1.0, B + 2.4, -1.0), (1.0, B + 2.6, 1.0), "brass_light"))
 .action("button", "press", 5, {"button": {"move": [0, -1.0, 0]}}))

(kind("switch", "Switch", "A slide switch with an iron grip in a brass-lipped slot, its blue lamp lit while on "
      "(relative, land, save, thrusters).")
 .part("base", (0, 0, 0),
       box((-3.6, B, -1.6), (3.6, B + 0.7, -1.0), "brass"), box((-3.6, B, 1.0), (3.6, B + 0.7, 1.6), "brass"),
       box((-3.6, B, -1.0), (3.6, B + 0.1, 1.0), "black"),
       pip(-4.4, 0, "red", 0.7), pip(4.4, 0, "brass_light", 0.7))
 .part("switch", (0, 0, 0), box((-3.2, B + 0.2, -1.0), (-1.0, B + 2.2, 1.0), "iron"),
       box((-2.8, B + 2.2, -0.5), (-1.4, B + 2.6, 0.5), "black"))
 .part("lamp", (0, 0, 0), *lamp(0, -3.0, "glow_blue", 1.0))
 .action("switch", "toggle", 4, {"switch": {"move_on": [4.0, 0, 0]}}, lit={"lamp": "on"}))

# ---------------------------------------------------------------- composite kinds

drums = kind("drums", "Time Drums", "Three ivory number drums half sunk in a brass cradle: one digit per click each "
             "(target time).")
drums.part("base", (0, 0, 0), box((-6.6, B, -2.6), (-5.6, B + 2.0, 2.6), "brass"),
           box((5.6, B, -2.6), (6.6, B + 2.0, 2.6), "brass"),
           box((-5.6, B, -2.6), (5.6, B + 0.4, -2.0), "brass_dark"), box((-5.6, B, 2.0), (5.6, B + 0.4, 2.6),
                                                                         "brass_dark"),
           box((-5.6, B + 1.0, -0.3), (5.6, B + 1.4, 0.3), "iron"))
for i in range(3):
    x = -3.6 + i * 3.6
    drums.part(f"drum_{i + 1}", (x, B + 0.6, 0),
               box((x - 1.6, B - 0.6, -1.8), (x + 1.6, B + 1.8, 1.8), "cream"),
               box((x - 1.6, B - 0.6, -1.8), (x + 1.6, B + 1.8, 1.8), "cream", ("x", 45, (x, B + 0.6, 0))),
               box((x - 1.65, B + 1.2, -0.4), (x + 1.65, B + 2.0, 0.4), "black"))
    drums.action(f"drum_{i + 1}", "steps", 5, {f"drum_{i + 1}": {"axis": "x", "step": -36}}, count=10)

memory = kind("memory", "Memory Bank", "Twenty ivory typewriter keys in brass rings on a spruce board (save / load "
              "coordinates).")
memory.part("base", (0, 0, 0), box((-7.6, B, -6.2), (7.6, B + 0.6, 6.2), "spruce_dark"),
            box((-7.0, B + 0.6, -5.6), (7.0, B + 0.8, 5.6), "spruce"))
for r in range(4):
    for col in range(5):
        i = r * 5 + col
        x, z = -5.6 + col * 2.8 + (0.7 if r % 2 else 0), -4.2 + r * 2.8
        memory.part(f"slot_{i}", (x, B, z), box((x - 1.1, B + 0.8, z - 1.1), (x + 1.1, B + 1.4, z + 1.1), "brass"),
                    box((x - 0.8, B + 1.4, z - 0.8), (x + 0.8, B + 2.2, z + 0.8), "cream"))
        memory.action(f"slot_{i}", "press", 4, {f"slot_{i}": {"move": [0, -0.7, 0]}})

(kind("gauge", "Gauge", "A half-moon pressure gauge set into the slope, its needle sweeping across it to show one "
      "value (charge, rooms).")
 .part("base", (0, 0, 0),
       *[box((-0.9, B, -5.8), (0.9, B + 1.2, 0.6), "brass", ("y", a, (0, 0, 0.6))) for a in range(-90, 91, 15)],
       *[box((-0.7, B, -4.9), (0.7, B + 1.3, 0.4), "cream", ("y", a, (0, 0, 0.4))) for a in range(-75, 76, 15)],
       box((-5.6, B, 0.0), (5.6, B + 1.2, 1.4), "brass_dark"),
       *[box((-0.15, B + 1.3, -4.7), (0.15, B + 1.4, -3.9), "red" if a > 50 else "black", ("y", a, (0, 0, 0.4)))
         for a in range(-90, 91, 30)])
 .part("needle", (0, 0, 0.4), box((-0.2, B + 1.4, -4.4), (0.2, B + 1.7, 0.4), "red"),
       box((-0.6, B + 1.4, -0.2), (0.6, B + 2.0, 1.0), "black"))
 .action(None, "gauge", 10, {"needle": {"axis": "y", "from": 90, "to": -90}}))

(kind("screen", "Screen", "A glass scope screen in a riveted brass frame, lit while in use (scanner).")
 .part("base", (0, 0, 0), box((-6.4, B, -4.4), (6.4, B + 1.2, -3.4), "brass"),
       box((-6.4, B, 3.4), (6.4, B + 1.2, 4.4), "brass"), box((-6.4, B, -3.4), (-5.4, B + 1.2, 3.4), "brass"),
       box((5.4, B, -3.4), (6.4, B + 1.2, 3.4), "brass"),
       *[pip(x, z, "brass_light", 0.5) for x in (-5.9, 5.9) for z in (-3.9, 3.9)])
 .part("screen", (0, 0, 0), box((-5.4, B, -3.4), (5.4, B + 0.4, 3.4), "glow_blue"))
 .action("screen", "toggle", 4, {}, lit={"screen": "on"}))

# ---------------------------------------------------------------- the style's own special control
# Every interior style fills the "style" socket (Go panel) with its own special control (Kayla 2026-12-08: "each
# style of Tardis has a special feature"; docs/plans/console-redesign.md, section 5b). The Create one is the
# Kinetic Governor: a flyball governor lying along the slope, its spindle turned by a Create shaft fed into the
# console's foot; the balls fly out as the speed rises. Not wired to anything yet.
gov = kind("style", "Kinetic Governor", "The Create style's special control: a flyball governor lying along the "
           "slope that couples the TARDIS to Create rotation (planned; the socket is reserved).")
gov.part("base", (0, 0, 0),
         box((-1.4, B, -9.0), (1.4, B + 2.6, -7.2), "brass_dark"), box((-1.4, B, 7.2), (1.4, B + 2.6, 9.0),
                                                                       "brass_dark"),
         box((-5.6, B, -6.4), (5.6, B + 0.4, 6.4), "brass"),
         *[pip(x, z, "brass_light", 0.6) for x in (-5.0, 5.0) for z in (-5.8, 5.8)],
         box((-6.2, B, 7.8), (-4.4, B + 0.9, 9.0), "copper"))
gov.part("spindle", (0, B + 1.8, 0), box((-0.5, B + 1.3, -8.4), (0.5, B + 2.3, 8.4), "iron"),
         *cog(0, B + 1.8, 6.4, 2.6, "z", colour="brass", hub="iron", teeth=10, thick=0.8),
         box((-0.9, B + 0.9, -2.0), (0.9, B + 2.7, -0.4), "brass_light"),
         box((-3.6, B + 1.5, -1.6), (3.6, B + 2.1, -1.0), "brass"),
         box((-4.8, B + 0.7, -2.4), (-2.6, B + 2.9, -0.2), "copper"), box((2.6, B + 0.7, -2.4), (4.8, B + 2.9, -0.2),
                                                                          "copper"),
         box((-0.9, B + 0.9, 1.6), (0.9, B + 2.7, 3.2), "brass_light"))
gov.part("lamp", (0, 0, 0), *lamp(-5.3, 3.6, "glow_amber", 1.0))
gov.action("spindle", "spin", 12, {"spindle": {"axis": "z", "turn": 360}})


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
