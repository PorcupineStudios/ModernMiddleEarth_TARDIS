"""
The dead TARDIS's console room (Kayla, 2026-12-09, docs/plans/dead-tardis.md): "a ruined version that barely has
structural integrity and is very scrappy. it needs to be very plain since it will be the base that
repair-characteristics replace". Reference: the plain grey picture in the project files
(console-redesign/dead-tardis/reference_plain.png).

It is the Create room's frame (create_room.build(): the same hall, dome, gallery, hallways, engine pit, ports and ducts,
so everything that works in that room works here) stripped to the plain hull (wall panel, floor plate, frame, the
Capaldi room's grille) and then wrecked:
  - holes torn through the dome and the walls, their rims torn_hull blocks with jagged teeth toward the hole (custom
    models written here), an invisible breach_barrier behind every hole so nobody falls into the void;
  - deck plates and grating missing over the service ducts, rims torn_floor, always with a floor below the gap;
  - no roundels or trim: one plain wall panel everywhere, the dome's ribs and brass in frame;
  - the gallery's railings broken in runs, the chandelier gone (a few bare chains left), no windows, no lanterns:
    only dim light (light blocks) where the holes let the sky in.
Big shapes only ("finer details are not suitable for minecraft"): a few large holes, not noise.

Writes data/tardis_rb/structure/interior/console_room_wreck.nbt, the torn blocks' models and blockstates, and
tools/wreck_room/cells.json. Use it: tuning "interior": {"room": "tardis_rb:interior/console_room_wreck"}.
See it in the game: python3 tardis/tools/room_shots.py interior/console_room_wreck <out dir>.

Run from the repo root: python3 tardis/tools/wreck_room.py
"""
import json
import math
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import create_room as cr  # noqa: E402

cap = cr.cap
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "wreck_room")
ASSETS = os.path.join(cap.DATA, "..", "..", "assets", "tardis_rb")
NS = "tardis_rb"

WALL = f"{NS}:wall_panel"
FLOOR = f"{NS}:floor_plate"
FRAME = f"{NS}:frame"
ROUNDEL = f"{NS}:roundel_wall"
GRILLE = f"{NS}:grille_plate"
BARRIER = f"{NS}:breach_barrier"
TORN = f"{NS}:torn_hull"
TORN_FLOOR = f"{NS}:torn_floor"
BARS = "minecraft:iron_bars"

# what each of the Create room's blocks becomes in the plain wreck (anything not named and not kept is wall)
PLAIN = {
    "create:weathered_iron_block": WALL, "create:industrial_iron_block": WALL, "create:copper_casing": WALL,
    "create:railway_casing": WALL, "create:andesite_casing": WALL, "create:brass_block": FRAME,
    "create:polished_cut_andesite": FLOOR, "create:waxed_copper_tiles": WALL, "create:waxed_exposed_copper_tiles": WALL,
    "create:waxed_weathered_copper_tiles": WALL, "create:waxed_oxidized_copper_tiles": WALL,
    f"{NS}:exterior_window": WALL, f"{NS}:catwalk": GRILLE, "minecraft:magma_block": FRAME,
}
# the Create room's boiler is Create's basement, not the base's (Kayla 2026-12-10: "It needs to be something more
# neutral than a steam-engine"): the empty heart cradle stands in its place (tools/heart_cradle.py), and its five
# ports, which only feed a boiler, are gone; their runs under the deck are plain wall like the rest
SWAP = {"tardis_rb:engine": f"{NS}:heart_cradle", "tardis_rb:engine_top": f"{NS}:heart_cradle_top",
        "tardis_rb:engine_neck": f"{NS}:core_casing"}
PORTS = ("tardis_rb:fuel_hatch", "tardis_rb:water_inlet", "tardis_rb:steam_outlet", "tardis_rb:drive_input",
         "tardis_rb:drive_output")
KEEP = ("tardis_rb:console", "tardis_rb:interior_door", "tardis_rb:core_casing",
        "tardis_rb:duct_grating", "tardis_rb:grille_plate", "minecraft:iron_bars", "minecraft:air")
GONE = ("minecraft:lantern",)

# the holes: (centre x, y, z, radius x-ish, radius y-ish); dome holes are found by their (x, z) on the dome
DOME_HOLES = [(-6, -5, 3.2), (7, 3, 2.6), (-2, 8, 2.2)]          # x, z, radius over the dome's surface
WALL_HOLES = [("north", 7, 8, 2.4, 2.0), ("west", -4, 9, 2.0, 2.6), ("east", 6, 9, 1.8, 1.6)]  # wall, along, y, rw, rh
# x, z, radius on the deck (y -4): over the service ducts, so a gap shows the duct below and never the void
FLOOR_GAPS = [(-7.5, -3, 1.8), (7.5, 2, 1.6), (3, -8.5, 1.8)]
DECK_Y = -4
SEED = 20261209

# ---------------------------------------------------------------------------------------------- torn-edge models
SIDES = ("up", "right", "down", "left")


def torn_mask(mask, seed):
    """A 16 x 16 plate (u right, v down as you look at it) with jagged bites on the torn sides; True = metal."""
    rnd = random.Random(seed)
    keep = [[True] * 16 for _ in range(16)]
    for side in SIDES:
        if not mask[side]:
            continue
        # big bites, not splinters ("finer details are not suitable for minecraft"): a depth per 3-6 px run
        depth = []
        while len(depth) < 16:
            depth += [rnd.choice((3, 5, 7, 9, 11))] * rnd.randint(3, 6)
        depth = depth[:16]
        for i in range(16):
            for k in range(depth[i]):
                u, v = {"up": (i, k), "down": (i, 15 - k), "left": (k, i), "right": (15 - k, i)}[side]
                keep[v][u] = False
    return keep


def boxes(keep):
    """Rectangles covering the metal: runs per row, merged down while the run is the same."""
    out, open_ = [], {}
    for v in range(17):
        runs = set()
        if v < 16:
            u = 0
            while u < 16:
                if keep[v][u]:
                    s = u
                    while u < 16 and keep[v][u]:
                        u += 1
                    runs.add((s, u))
                else:
                    u += 1
        for run in list(open_):
            if run not in runs:
                out.append((run[0], open_.pop(run), run[1], v))
        for run in runs:
            open_.setdefault(run, v)
    return out


def torn_model(texture, mask, seed):
    """A north-facing plate (front at z 0): u right = -x, v down = -y."""
    elements = []
    for u0, v0, u1, v1 in boxes(torn_mask(mask, seed)):
        x0, x1 = 16 - u1, 16 - u0
        y0, y1 = 16 - v1, 16 - v0
        faces = {f: {"texture": "#t"} for f in ("north", "south", "east", "west", "up", "down")}
        elements.append({"from": [x0, y0, 0], "to": [x1, y1, 16], "faces": faces})
    return {"parent": "block/block", "textures": {"t": texture, "particle": texture}, "elements": elements}


# blockstate rotation per facing, for a model whose front is north (x first, then y, as Minecraft does)
ROT = {"north": (0, 0), "east": (0, 90), "south": (0, 180), "west": (0, 270), "up": (270, 0), "down": (90, 0)}


def rotate(v, rx, ry):
    x, y, z = v
    for _ in range(rx // 90):        # x 90: up -> north, north -> down
        y, z = z, -y
    for _ in range(ry // 90):        # y 90: north -> east, east -> south
        x, z = -z, x
    return (x, y, z)


def local_axes(facing):
    """World vectors of the plate's up and right for a facing (right is -x on the north-facing model)."""
    rx, ry = ROT[facing]
    return rotate((0, 1, 0), rx, ry), rotate((-1, 0, 0), rx, ry)


def write_torn_blocks(lang):
    models = os.path.join(ASSETS, "models", "block", "wreck")
    os.makedirs(models, exist_ok=True)
    for block, tex in ((TORN, f"{NS}:block/capaldi/wall_panel"), (TORN_FLOOR, f"{NS}:block/capaldi/floor_plate")):
        name = block.split(":")[1]
        variants = {}
        for bits in range(16):
            mask = {s: bool(bits >> i & 1) for i, s in enumerate(SIDES)}
            model = f"{name}_{bits}"
            cap_write(os.path.join(models, model + ".json"), torn_model(tex, mask, SEED + bits * 31 + len(name)))
            for facing, (rx, ry) in ROT.items():
                key = f"down={str(mask['down']).lower()},facing={facing},left={str(mask['left']).lower()}," \
                      f"right={str(mask['right']).lower()},up={str(mask['up']).lower()}"
                v = {"model": f"{NS}:block/wreck/{model}"}
                if rx:
                    v["x"] = rx
                if ry:
                    v["y"] = ry
                variants[key] = v
        cap_write(os.path.join(ASSETS, "blockstates", name + ".json"), {"variants": variants})
        cap_write(os.path.join(ASSETS, "models", "item", name + ".json"), {"parent": f"{NS}:block/wreck/{name}_5"})
    cap_write(os.path.join(ASSETS, "blockstates", "breach_barrier.json"),
              {"variants": {"": {"model": f"{NS}:block/capaldi/invisible"}}})
    lang[f"block.{NS}.torn_hull"] = "Torn Hull"
    lang[f"block.{NS}.torn_floor"] = "Torn Floor Plate"
    lang[f"block.{NS}.breach_barrier"] = "Hull Breach"


def cap_write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=1)
        f.write("\n")


# ---------------------------------------------------------------------------------------------- the room
def plain(cells):
    out = {}
    for p, state in cells.items():
        name = state.split("[")[0]
        if name in GONE or name in PORTS:
            continue
        if name in SWAP:
            out[p] = SWAP[name]
            continue
        if name.startswith(KEEP):
            out[p] = state
        elif name == "minecraft:chain":
            out[p] = state
        elif name == "create:brass_bars":
            out[p] = BARS + "[" + state.split("[", 1)[1] if "[" in state else BARS
        elif name.endswith("_stairs"):
            out[p] = f"{NS}:floor_plate_stairs[" + state.split("[", 1)[1]
        else:
            out[p] = PLAIN.get(name, WALL)
    return out


def solid(state):
    return state is not None and state != "minecraft:air" and not state.startswith(BARRIER)


def tear(cells, hole, facing_of):
    """Turns the hole into an invisible barrier (open to the eye, closed to the feet) and each metal block round it
    into torn hull, its teeth toward the hole."""
    hole = {p for p in hole if solid(cells.get(p))}
    for p in hole:
        cells[p] = BARRIER
    rim = {}
    for p in hole:
        f = facing_of(p)
        up, right = axes_for(f)
        for d in (up, right, neg(up), neg(right)):
            q = add(p, d)
            if q not in hole and solid(cells.get(q)) and cells[q].split("[")[0] in (WALL, FRAME, ROUNDEL, FLOOR):
                rim[q] = f
    for q, f in rim.items():
        up, right = axes_for(f)
        bits = {"up": add(q, up) in hole, "right": add(q, right) in hole, "down": add(q, neg(up)) in hole,
                "left": add(q, neg(right)) in hole}
        block = TORN_FLOOR if cells[q].startswith(FLOOR) else TORN
        props = ",".join(f"{k}={str(v).lower()}" for k, v in sorted(bits.items()))
        cells[q] = f"{block}[facing={facing_name(f)},{props}]"
    return hole


def add(a, b):
    return (a[0] + b[0], a[1] + b[1], a[2] + b[2])


def neg(a):
    return (-a[0], -a[1], -a[2])


FACINGS = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0),
           "down": (0, -1, 0)}


def facing_name(v):
    return next(k for k, d in FACINGS.items() if d == v)


def axes_for(f):
    return local_axes(facing_name(f))


def dome_holes(cells):
    holes = []
    for hx, hz, r in DOME_HOLES:
        hole, ys = set(), {}
        for (x, y, z), s in cells.items():
            if y >= 9 and math.hypot(x - hx, z - hz) <= r and solid(s) and cells.get((x, y - 1, z)) in (None,
                    "minecraft:air") and cr.inside(x, z):
                hole.add((x, y, z))
        holes.append(tear(cells, hole, lambda p: (0, -1, 0)))
    return holes


def wall_holes(cells):
    holes = []
    for wall, along, cy, rw, rh in WALL_HOLES:
        inward = {"north": (0, 0, 1), "west": (1, 0, 0), "east": (-1, 0, 0)}[wall]
        hole = set()
        for (x, y, z), s in list(cells.items()):
            if not solid(s) or not cr.wall(x, z) or y < 5:
                continue
            if wall == "north" and z != cr.Z0 - 1 or wall == "west" and x != -cr.HX - 1 \
                    or wall == "east" and x != cr.HX + 1:
                continue
            a = x if wall == "north" else z
            if ((a - along) / rw) ** 2 + ((y - cy) / rh) ** 2 <= 1:
                hole.add((x, y, z))
        holes.append(tear(cells, hole, lambda p, f=inward: f))
    return holes


def floor_gaps(cells):
    gaps = []
    for gx, gz, r in FLOOR_GAPS:
        hole = set()
        for (x, y, z), s in list(cells.items()):
            if y == DECK_Y and math.hypot(x - gx, z - gz) <= r and s.startswith((FLOOR, f"{NS}:duct_grating")) \
                    and below(cells, (x, y, z)):
                hole.add((x, y, z))
        gap = {p for p in hole if solid(cells.get(p))}
        for p in gap:
            cells[p] = "minecraft:air"
        for p in gap:
            for d in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1)):
                q = add(p, d)
                if q in gap or not (cells.get(q) or "").startswith(FLOOR):
                    continue
                up, right = local_axes("up")
                bits = {"up": add(q, up) in gap, "right": add(q, right) in gap, "down": add(q, neg(up)) in gap,
                        "left": add(q, neg(right)) in gap}
                props = ",".join(f"{k}={str(v).lower()}" for k, v in sorted(bits.items()))
                cells[q] = f"{TORN_FLOOR}[facing=up,{props}]"
        gaps.append(gap)
    return gaps


def below(cells, p):
    """A solid floor within 4 blocks under p, so a gap never opens onto the void."""
    return any(solid(cells.get((p[0], p[1] - d, p[2]))) for d in range(1, 5))


def railings(cells):
    rnd = random.Random(SEED)
    bars = sorted(p for p, s in cells.items() if s.startswith(BARS))
    i = 0
    while i < len(bars):
        if rnd.random() < 0.18:
            for p in bars[i:i + rnd.randint(2, 4)]:
                cells[p] = "minecraft:air"
            i += 4
        i += 1


def chandelier(cells):
    """Most of the chains go with the lanterns; a few bare ones hang on, short."""
    chains = sorted((p for p, s in cells.items() if s.startswith("minecraft:chain")), key=lambda p: -p[1])
    rnd = random.Random(SEED + 1)
    for p in chains:
        if rnd.random() < 0.7 or p[1] < 12:
            cells[p] = "minecraft:air"


def roundels(cells):
    """Roundels on the walls between the gallery and the dome, some cracked off (plain wall)."""
    rnd = random.Random(SEED + 2)
    for (x, y, z), s in list(cells.items()):
        if s == WALL and cr.wall(x, z) and 6 <= y <= 9 and (x + z) % 3 == 0 and rnd.random() < 0.6:
            cells[(x, y, z)] = ROUNDEL


def light(cells, holes):
    """Dim light where the sky comes in: a light block a little inside each hole."""
    for hole in holes:
        if not hole:
            continue
        cx = sum(p[0] for p in hole) / len(hole)
        cy = sum(p[1] for p in hole) / len(hole)
        cz = sum(p[2] for p in hole) / len(hole)
        best = min((p for p in cells if cells[p] == "minecraft:air"),
                   key=lambda p: (p[0] - cx * 0.8) ** 2 + (p[1] - cy + 2) ** 2 + (p[2] - cz * 0.8) ** 2)
        cells[best] = "minecraft:light[level=9,waterlogged=false]"


def check(cells, holes, gaps):
    for hole in holes:
        for p in hole:
            assert cells[p] == BARRIER, f"hole cell {p} is open"
    for gap in gaps:
        for p in gap:
            assert below(cells, p), f"floor gap at {p} opens onto nothing"
    for p, s in cells.items():
        if s.startswith(BARRIER):
            continue


def build():
    cells = plain(cr.build())
    holes = dome_holes(cells) + wall_holes(cells)
    gaps = floor_gaps(cells)
    railings(cells)
    chandelier(cells)
    light(cells, holes)
    check(cells, holes, gaps)
    return cells, holes, gaps


def write(cells):
    palette, index, blocks = [], {}, []
    mx, my, mz = cr.ROOM_MIN
    sx, sy, sz = cr.SIZE
    for x in range(mx, mx + sx):
        for y in range(my, my + sy):
            for z in range(mz, mz + sz):
                state = cells.get((x, y, z), "minecraft:air")
                if state not in index:
                    index[state] = len(palette)
                    name, _, props = state.partition("[")
                    entry = {"Name": name}
                    if props:
                        entry["Properties"] = dict(p.split("=") for p in props.rstrip("]").split(","))
                    palette.append(entry)
                blocks.append({"pos": [cap.nbt.Int(x - mx), cap.nbt.Int(y - my), cap.nbt.Int(z - mz)],
                               "state": cap.nbt.Int(index[state])})
    out = os.path.join(cap.DATA, "structure", "interior", "console_room_wreck.nbt")
    cap.nbt.write(out, {"DataVersion": cap.nbt.Int(cap.DATA_VERSION), "size": [cap.nbt.Int(v) for v in cr.SIZE],
                        "palette": palette, "blocks": blocks, "entities": []})
    return len(palette)


def main():
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path, encoding="utf-8") as f:
        lang = json.load(f)
    write_torn_blocks(lang)
    with open(lang_path, "w", encoding="utf-8") as f:
        json.dump(dict(sorted(lang.items())), f, indent=2, ensure_ascii=False)
        f.write("\n")
    cells, holes, gaps = build()
    n = write(cells)
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "cells.json"), "w") as f:
        json.dump({f"{x},{y},{z}": s for (x, y, z), s in cells.items()}, f)
    print(f"wreck room: {sum(1 for s in cells.values() if s != 'minecraft:air')} blocks, {n} block states, "
          f"{sum(len(h) for h in holes)} hole cells in {len(holes)} holes, {sum(len(g) for g in gaps)} floor gap cells")


if __name__ == "__main__":
    main()
    import zfight  # no clipping faces in anything written (2026-12-10)
    zfight.fix_all()
