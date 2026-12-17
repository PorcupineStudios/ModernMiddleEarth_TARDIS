"""
The heart cradle: what stands under the console of the dead TARDIS in place of an engine (Kayla, 2026-12-10, on the
Create boiler in the wreck: "It needs to be something more neutral than a steam-engine. that's create's basement").
Plan: docs/plans/dead-tardis.md. The base TARDIS has no consciousness, so its basement holds the empty cradle where
the old one sat: a low plinth, a pedestal and cup, four claws open round nothing, and a dead conduit up to the
console. Plain hull steel and the hull's dark frame, no style's colours; what the player installs in the socket
(and the style it repairs in) replaces it, e.g. the Create style's boiler (tools/engine_room.py).

Two blocks whose models reach over the invisible core casing round them, as the engine's do:
  - heart_cradle on the pit floor (y 0 = the pit floor, 32 = a block over the deck's floor): plinth and pedestal;
  - heart_cradle_top (y 0 = the deck's floor + 1, 32 = the grating's underside): cup, claws, crown ring, conduit.
Textures are drawn at each face's size (engine_room's box and octagon helpers), so nothing stretches.

Run from the repo root: python3 tardis/tools/heart_cradle.py
"""
import json
import os

import engine_room as er

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = er.ASSETS
TEX = os.path.join(ASSETS, "textures", "block", "heart")
MODELS = os.path.join(ASSETS, "models", "block", "heart")
NAMES = {"heart_cradle": "Heart Cradle", "heart_cradle_top": "Heart Cradle"}

# the plain hull's colours (textures/block/capaldi: wall_panel, floor_plate, frame), so it sits in any room
STEEL = (158, 160, 165)
STEEL_L = (183, 186, 191)
STEEL_D = (122, 124, 132)
STEEL_DD = (96, 102, 112)
DARK = (51, 61, 79)
DARK_L = (81, 94, 114)
DARK_D = (33, 40, 53)
SOCKET = (24, 27, 34)

KINDS = {
    "steel": lambda w, h: er.plate(w, h, STEEL, STEEL_L, STEEL_D, STEEL_DD),
    "smooth": lambda w, h: er.plate(w, h, STEEL, STEEL_L, STEEL_D, STEEL_D, rivets=False),
    "dark": lambda w, h: er.plate(w, h, DARK, DARK_L, DARK_D, DARK_D, rivets=False),
    "socket": lambda w, h: er.plate(w, h, SOCKET, DARK_D, SOCKET, SOCKET, rivets=False),
}
WRITTEN = set()


def tex(kind, w, h):
    w, h = max(1, round(w)), max(1, round(h))
    name = f"{kind}_{w}x{h}"
    if name not in WRITTEN:
        KINDS[kind](w, h).save(os.path.join(TEX, name + ".png"))
        WRITTEN.add(name)
    return f"tardis_rb:block/heart/{name}"


er.tex = tex                     # engine_room's box() draws through this
box, octagon, model = er.box, er.octagon, er.model
CLAWS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}


def cradle():
    """The plinth and the pedestal (y 0 = the pit floor)."""
    e = []
    e.extend(octagon(0, 4, 22, {"side": "steel", "down": None, "up": "steel"}))       # the plinth
    e.extend(octagon(4, 6, 17, {"side": "dark", "down": None, "up": "dark"}))         # a step in
    e.extend(octagon(6, 32, 6, {"side": "smooth", "down": None, "up": None}))         # the pedestal
    for y in (12, 24):
        e.extend(octagon(y, y + 2, 7.5, {"side": "dark", "down": "dark", "up": "dark"}))   # its collars
    for sx in (-1, 1):                                                               # four struts round it
        for sz in (-1, 1):
            x, z = 8 + sx * 15, 8 + sz * 15
            e.append(box((x - 1.5, 4, z - 1.5), (x + 1.5, 32, z + 1.5), {"side": "dark", "down": None}))
            e.append(box((x - 2.5, 4, z - 2.5), (x + 2.5, 7, z + 2.5), "steel"))     # their feet on the plinth
    return model(e)


def cradle_top():
    """The cup, the claws open round the empty socket, the crown ring and the dead conduit (y 0 = the deck's floor
    + 1, 32 = the grating's underside)."""
    e = []
    e.extend(octagon(0, 3, 9, {"side": "steel", "down": "steel", "up": "socket"}))    # the cup the heart sat in
    e.extend(octagon(3, 5, 10, {"side": "dark", "down": "dark", "up": None}))         # its rim, open in the middle
    for face, (dx, dz) in CLAWS.items():                                             # claws, open, holding nothing
        cx, cz = 8 + dx * 8.5, 8 + dz * 8.5
        axis = "x" if dz else "z"
        angle = 22.5 * (dz if dz else -dx)                                           # tilted out from the socket
        e.append(box((cx - 1.5, 4, cz - 1.5), (cx + 1.5, 20, cz + 1.5), "steel",
                     rot={"origin": [cx, 4, cz], "axis": axis, "angle": angle}))
    for sx in (-1, 1):                                                               # the struts, on up
        for sz in (-1, 1):
            x, z = 8 + sx * 15, 8 + sz * 15
            e.append(box((x - 1.5, 0, z - 1.5), (x + 1.5, 22, z + 1.5), {"side": "dark", "up": None, "down": None}))
    e.extend(octagon(22, 25, 16, {"side": "steel", "up": None, "down": None}))     # the crown ring, hollow
    for frm, to in (((-7, 22, 6.5), (23, 25, 9.5)), ((6.5, 22, -7), (9.5, 25, 23))):   # its cross braces
        e.append(box(frm, to, "dark"))
    e.append(box((5, 25, 5), (11, 30, 11), {"side": "smooth", "down": "dark"}))      # the dead conduit
    e.append(box((2, 30, 2), (14, 32, 14), {"side": "dark", "down": "dark", "up": None}))   # its flange
    return model(e)


def main():
    for d in (TEX, MODELS):
        os.makedirs(d, exist_ok=True)
        for f in os.listdir(d):
            os.remove(os.path.join(d, f))
    for name, fn in (("heart_cradle", cradle), ("heart_cradle_top", cradle_top)):
        er.TEXREFS.clear()
        with open(os.path.join(MODELS, name + ".json"), "w") as f:
            json.dump(fn(), f, indent=2)
        with open(os.path.join(ASSETS, "blockstates", name + ".json"), "w") as f:
            json.dump({"variants": {"": {"model": f"tardis_rb:block/heart/{name}"}}}, f, indent=2)
    path = os.path.join(ASSETS, "lang", "en_us.json")
    lang = json.load(open(path, encoding="utf-8"))
    for k, v in NAMES.items():
        lang[f"block.tardis_rb.{k}"] = v
    with open(path, "w", encoding="utf-8") as f:
        json.dump(dict(sorted(lang.items())), f, indent=2, ensure_ascii=False)
        f.write("\n")
    print(f"heart cradle: {len(WRITTEN)} textures")


if __name__ == "__main__":
    main()
    import zfight  # no clipping faces in anything written (2026-12-10)
    zfight.fix_all()
