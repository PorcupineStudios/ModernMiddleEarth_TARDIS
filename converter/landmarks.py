"""
Designed places (docs/plans/rivendell.md). Nora (2026-11-30): "rivendell should be a valley surrounded by mountains
and waterfalls ... i want YOU to decide the best way to implement rivendell as the hidden city". LOTR's map paints
Rivendell as a flat lowland 3.7 km by 1.4 km in the fork of the Bruinen; here it becomes a glacial trough after
Lauterbrunnen (the valley Tolkien walked in 1911), cut 70 blocks deep into upland along the Bruinen's southern fork,
with a terrace for the Last Homely House, switchback paths cut into its north wall and waterfalls off both rims.

- extend(regions, overlays): called by regions.py, last: the old lowland and the southern fork inside it become a
  region, painted rivendell_hills (upland) by an overlay, so the map has no lowland left there.
- run(): map.json "landmarks" (world/map/Landmarks.java: the spine, cross-section, terrace, paths, falls, biomes,
  sites), the falls and paths features, and the Last Homely House structure (world/structure/LandmarkSite).

Runs after regions.py and edges.py (generate.py); idempotent; also alone: python landmarks.py.
"""
import gzip
import json
import math
import os

from woodsets import OUT, write_json

NS = "lotr_port"

# Rivendell. Points in map pixels (128 blocks), west (the mouth, in the joined Bruinen) to east (the head, in the
# southern fork as it leaves the foothills); the west part follows LOTR's Bruinen path (its road ends at 1173.3,
# 721.5, LOTR's Rivendell), the east part the southern fork. Per point: the floor's half-width (blocks) and height.
SPINE = [
    # x, z, half-width, floor
    (1161.8, 723.7, 30, 64),
    (1163.5, 723.5, 30, 64),
    (1166.0, 723.0, 40, 64),
    (1168.4, 722.5, 62, 65),
    (1170.9, 722.0, 92, 65),
    (1173.3, 721.6, 116, 66),   # the Last Homely House's terrace, on the north wall
    (1176.0, 721.6, 120, 66),
    (1179.0, 722.0, 110, 67),
    (1182.0, 722.5, 90, 67),
    (1185.0, 723.1, 64, 68),
    (1188.0, 723.6, 40, 69),
    (1191.0, 723.6, 28, 70),
    (1194.0, 723.3, 24, 70),
]
HOUSE = 5  # the spine point the terrace and the house are centred on
STEP = 24  # blocks between the spine's points once smoothed
RIVENDELL = {
    "name": "rivendell",
    # cross-section: scree 12 wide rising 9, then a face 9 blocks across up to the upland (about 7 blocks of height per
    # block), its line wiggled +-10 blocks at ~70 into bays; the upland's hills calm over 40 blocks past the rim; small
    # seeps on the faces (CliffFaceFeature) at 0.15 a chunk, the big falls being the landmark's own
    "wall": {"talus_width": 12, "talus_height": 9, "face": 9, "wiggle": 10, "wiggle_scale": 70, "rim_calm": 40,
             "seep": 0.15,
             # inner cliff bands (Nora 2026-11-30: "a custom seeded algorithm make inner-cliffs ... around the valley"):
             # a lower ledge at 30-45% of the wall's height up to 14 wide, an upper one at 62-78% up to 10, each there
             # along about half the valley (a seeded noise along the spine, ~160 and ~120 blocks), so walls step back
             # in tiers in places and stand sheer in others; trees take root on the ledges
             "tiers": [{"height": [0.3, 0.45], "width": 14, "scale": 160, "threshold": 0.0, "blend": 0.35},
                       {"height": [0.62, 0.78], "width": 10, "scale": 120, "threshold": 0.1, "blend": 0.3}]},
    # the floor: gently uneven; its plants a meadow's with groves in about 30% (the variants' "meadow" and
    # "light_forest"), as the paintings show it, not the map's forest variants; LOTR's structures 10 or more from the
    # scree
    # inner ridges (Nora 2026-11-30: "cliff ridges inside the valley so even if the whole valley cant be hidden it
    # adds more hidden nooks and crannies"), seeded per world. A space stops feeling enclosed when it is about four
    # times as wide as its walls are high (urban design's distance-to-height ratio: 1 full enclosure, 2 the threshold,
    # 3 the least, 4 none); the floor round the house is 240 wide under 70-high walls, so it is broken into rooms:
    # - spurs from alternate walls every 260-380 blocks, interlocking like a young valley's (each blocks the view along
    #   the floor; the stream winds round their tips): 38-62% of the floor's width, crests 35-65% of the wall's height
    #   at the wall falling to the tip, sides as steep as 3 blocks a block, bent downstream;
    # - knolls (roches moutonnees: gentle upstream, sheer downstream) on the wide floor away from the stream;
    # - coves: the wall stepping back 22-42 blocks over 30-52 either side, a pocket with a fall at its back.
    # Their tops broken +-3 blocks; cut back 6-14 blocks from a road.
    "inner": {"spurs": {"spacing": [260, 380], "min_half_width": 55, "reach": [0.38, 0.62], "thickness": [11, 18],
                        "height": [0.35, 0.65], "skew": 0.35, "steep": 3.0},
              "knobs": {"spacing": [170, 290], "min_half_width": 75, "length": [26, 56], "width": [10, 20],
                        "height": [8, 20]},
              "coves": {"spacing": [420, 650], "depth": [22, 42], "span": [30, 52]},
              "rough": 3, "road_gap": [6, 14]},
    "floor": {"rough": 1.2, "rough_scale": 45, "structure_margin": 10, "variant": "meadow", "groves": "light_forest",
              "grove_share": 0.3, "grove_scale": 110},
    # the Bruinen: 12 blocks wide at sea level, its bed 6 under, banks 4 wide, south of the middle (the road keeps the
    # north half), meandering over 520 blocks
    "stream": {"half_width": 6, "bank": 4, "bed": 56, "bias": -0.35, "meander": 0.22, "wavelength": 520,
               "phase": 0.0},
    "biomes": {"floor": "rivendell", "woods": "imladris_autumn_woods", "woods_share": 0.22, "woods_scale": 140,
               "face": "rivendell"},
    # falls off both rims every 130-220 blocks (seeded per world) where the wall is 40 or more high; 1-3 wide; their
    # streams run back 8-16 blocks into the upland
    "falls": {"spacing": [130, 220], "min_drop": 40, "width": [1, 3], "back": [8, 16], "end_gap": 80},
}
# The terrace (side 1: the north wall, facing south): from 150 blocks west of the house point to 120 east, 28 over the
# floor, a shelf 64 deep between a lower face 7 and an upper face 8 across, rounded over 40 at its ends; its stream
# crosses it at the house point and falls off its front in three strands 5 apart.
TERRACE = {"side": 1, "from": -150, "to": 120, "height": 28, "depth": 64, "lower_face": 7, "upper_face": 8,
           "round": 40, "stream": 0, "strands": [-5, 0, 5]}
# The ways down (The Hobbit: "the steep zig-zag path into the secret valley"): ledges 3 wide; the faces round them
# widen 3.5 times (a steep slope a ledge can be cut into). From the rim (135) down the upper face to the shelf in three
# legs, and from the shelf's front down the lower face to the floor in two. Legs: s from, s to (relative to the house
# point), height from, height to.
UPPER_FLIGHT = [(-105, -60, 135, 121.5), (-60, -105, 121.5, 108), (-105, -60, 108, 94.5)]
LOWER_FLIGHT = [(-75, -112, 93.5, 80), (-112, -75, 80, 67)]
PATH = {"side": 1, "width": 3, "widen": 3.5, "margin": 24, "landing": 3}
# The Last Homely House (world/structure/LandmarkSite): parts in the terrace's frame, "along" blocks east of the house
# point and "back" blocks in from the shelf's front edge. Templates face the valley ("turn" quarter turns more);
# the arcaded bridge spans the terrace stream; the pavilion stands near the front edge; walks pave between them.
HOUSE_PARTS = [
    {"type": "template", "id": "rivendell_house/0", "along": -22, "back": 26, "turn": 0},
    {"type": "template", "id": "rivendell_house/1", "along": -42, "back": 32, "turn": 0},
    {"type": "template", "id": "rivendell_forge/0", "along": -32, "back": 50, "turn": 0},
    {"type": "template", "id": "rivendell_house/2", "along": 22, "back": 26, "turn": 0},
    {"type": "template", "id": "rivendell_house/0", "along": 42, "back": 32, "turn": 0},
    {"type": "bridge", "along": 0, "back": 14, "span": 9, "width": 3},
    {"type": "pavilion", "along": 18, "back": 7, "radius": 4},
    {"type": "walk", "points": [[-75, 3], [-60, 14], [-5, 14]], "width": 3},
    {"type": "walk", "points": [[-60, 62], [-60, 14]], "width": 3},
    {"type": "walk", "points": [[5, 14], [58, 14]], "width": 3},
    {"type": "walk", "points": [[18, 11], [18, 14]], "width": 3},
]
# What the falls and paths are made of (world/feature/LandmarkFallsFeature, LandmarkPathsFeature)
FALLS = {"bed": "minecraft:gravel", "bank": "minecraft:mossy_cobblestone", "pool": "minecraft:gravel",
         "spring": "minecraft:moss_block"}
PATHS = {"paving": f"{NS}:high_elven_brick", "steps": f"{NS}:high_elven_brick_stairs",
         "parapet": f"{NS}:high_elven_brick_wall", "parapet_drop": 3, "mossy": f"{NS}:mossy_high_elven_brick",
         "mossy_share": 0.2}
# Repainted as upland: the map's Rivendell pixels in this box, and the southern fork's pixels inside it (rows 722-724
# east of the joined Bruinen at x 1162, west of where the valley's head meets the fork at x 1193)
BOX = (1150, 698, 1205, 732)
FORK = {"rows": (722, 724), "x": (1164, 1192)}
SALT = 1873458


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def _meta(out):
    map_dir = os.path.join(out, NS, "map")
    meta = load(os.path.join(map_dir, "map.json"))
    with gzip.open(os.path.join(map_dir, "biomes.bin.gz")) as f:
        raw = f.read()
    return map_dir, meta, raw


def lowland(meta, raw):
    """The map pixels painted over as upland: Rivendell's lowland and the southern fork through it."""
    ids = [b["id"].split(":", 1)[1] for b in meta["biomes"]]
    width = meta["width"]
    x0, z0, x1, z1 = BOX
    out = []
    for z in range(z0, z1 + 1):
        for x in range(x0, x1 + 1):
            b = ids[raw[z * width + x]] if raw[z * width + x] < len(ids) else None
            fork = FORK["rows"][0] <= z <= FORK["rows"][1] and FORK["x"][0] <= x <= FORK["x"][1]
            if b == "rivendell" or (b == "river" and fork):
                out.append((x, z))
    return out


def extend(regions, overlays, out=OUT):
    """Adds the old lowland to regions.py's region layer and paints it rivendell_hills (after every other overlay)."""
    if any(r["name"] == "imladris" for r in regions):
        return
    _, meta, raw = _meta(out)
    regions.append({"name": "imladris", "pixels": lowland(meta, raw)})
    overlays.append({"region": "imladris", "on": ["rivendell", "imladris_autumn_woods", "river"],
                     "biome": "rivendell_hills"})


def catmull(points, step):
    """The points as a smooth line (Catmull-Rom), about `step` apart, with the extra values interpolated linearly."""
    out = []
    n = len(points)
    for i in range(n - 1):
        p0 = points[max(0, i - 1)]
        p1 = points[i]
        p2 = points[i + 1]
        p3 = points[min(n - 1, i + 2)]
        seg = math.hypot(p2[0] - p1[0], p2[1] - p1[1])
        k = max(1, int(round(seg / step)))
        for j in range(k):
            t = j / k
            t2, t3 = t * t, t * t * t
            pt = []
            for c in range(2):
                pt.append(0.5 * (2 * p1[c] + (-p0[c] + p2[c]) * t + (2 * p0[c] - 5 * p1[c] + 4 * p2[c] - p3[c]) * t2
                                 + (-p0[c] + 3 * p1[c] - 3 * p2[c] + p3[c]) * t3))
            for c in range(2, len(p1)):
                pt.append(p1[c] + (p2[c] - p1[c]) * t)
            out.append(pt)
    out.append(list(points[-1]))
    return out


def landmark(meta, raw):
    bpp, ox, oz = meta["blocks_per_pixel"], meta["origin_x"], meta["origin_z"]
    blocks = [((x - ox) * bpp, (z - oz) * bpp, w, f) for x, z, w, f in SPINE]
    dense = catmull(blocks, STEP)
    cum = [0.0]
    for a, b in zip(dense, dense[1:]):
        cum.append(cum[-1] + math.hypot(b[0] - a[0], b[1] - a[1]))
    hx, hz = blocks[HOUSE][0], blocks[HOUSE][1]
    house = min(range(len(dense)), key=lambda i: math.hypot(dense[i][0] - hx, dense[i][1] - hz))
    s_house = round(cum[house], 1)
    lm = dict(RIVENDELL)
    lm["spine"] = [[round(p[0], 1), round(p[1], 1), round(p[2], 1), round(p[3], 2)] for p in dense]
    lm["sea_level"] = meta["noise_band"]["sea_level"] if "noise_band" in meta else 62
    lm["biomes"] = {k: (f"{NS}:{v}" if isinstance(v, str) else v) for k, v in RIVENDELL["biomes"].items()}
    t = dict(TERRACE)
    t["from"] = s_house + TERRACE["from"]
    t["to"] = s_house + TERRACE["to"]
    t["stream"] = s_house + TERRACE["stream"]
    lm["terrace"] = t
    legs = [[s_house + a, s_house + b, y0, y1] for a, b, y0, y1 in UPPER_FLIGHT + LOWER_FLIGHT]
    lm["paths"] = [dict(PATH, legs=legs[:len(UPPER_FLIGHT)]), dict(PATH, legs=legs[len(UPPER_FLIGHT):])]
    parts = []
    for p in HOUSE_PARTS:
        q = dict(p)
        if "id" in q:
            q["id"] = f"{NS}:{q['id']}"
        parts.append(q)
    lm["sites"] = [{"name": "homely_house", "s": s_house, "side": TERRACE["side"], "parts": parts}]
    pix = lowland(meta, raw)
    x0 = min(p[0] for p in pix) - 2
    z0 = min(p[1] for p in pix) - 2
    x1 = max(p[0] for p in pix) + 3
    z1 = max(p[1] for p in pix) + 3
    lm["domain"] = [(x0 - ox) * bpp, (z0 - oz) * bpp, (x1 - ox) * bpp - 1, (z1 - oz) * bpp - 1]
    return lm, len(pix), round(cum[-1])


def run(out=OUT):
    map_dir, meta, raw = _meta(out)
    lm, painted, length = landmark(meta, raw)
    meta["landmarks"] = [lm]
    write_json(os.path.join(map_dir, "map.json"), meta)
    data = os.path.join(out, "data", NS)
    # the falls (after the plants, so they clear their way) and the paths' paving (before them, so no tree stands on a
    # ledge), in every Middle-earth biome: each checks the landmark itself
    write_json(os.path.join(data, "worldgen", "configured_feature", "landmark_falls.json"),
               {"type": f"{NS}:landmark_falls", "config": FALLS})
    write_json(os.path.join(data, "worldgen", "placed_feature", "landmark_falls.json"),
               {"feature": f"{NS}:landmark_falls", "placement": []})
    write_json(os.path.join(data, "worldgen", "configured_feature", "landmark_paths.json"),
               {"type": f"{NS}:landmark_paths", "config": PATHS})
    write_json(os.path.join(data, "worldgen", "placed_feature", "landmark_paths.json"),
               {"feature": f"{NS}:landmark_paths", "placement": []})
    write_json(os.path.join(data, "neoforge", "biome_modifier", "landmark_falls.json"),
               {"type": "neoforge:add_features", "biomes": f"#{NS}:middle_earth", "features": f"{NS}:landmark_falls",
                "step": "top_layer_modification"})
    write_json(os.path.join(data, "neoforge", "biome_modifier", "landmark_paths.json"),
               {"type": "neoforge:add_features", "biomes": f"#{NS}:middle_earth", "features": f"{NS}:landmark_paths",
                "step": "local_modifications"})
    # the Last Homely House: one, at its site (the structure checks the chunk itself, like LOTR's structures)
    write_json(os.path.join(data, "worldgen", "structure", "last_homely_house.json"),
               {"type": f"{NS}:landmark_site", "biomes": f"#{NS}:has_structure/last_homely_house",
                "step": "surface_structures", "spawn_overrides": {}, "terrain_adaptation": "none",
                "landmark": "rivendell", "site": "homely_house"})
    write_json(os.path.join(data, "worldgen", "structure_set", "last_homely_house.json"),
               {"structures": [{"structure": f"{NS}:last_homely_house", "weight": 1}],
                "placement": {"type": "minecraft:random_spread", "spacing": 1, "separation": 0, "salt": SALT}})
    write_json(os.path.join(data, "tags", "worldgen", "biome", "has_structure", "last_homely_house.json"),
               {"values": [f"{NS}:rivendell"]})
    return {"landmarks": 1, "rivendell_pixels_painted_over": painted, "spine_blocks": length,
            "spine_points": len(lm["spine"])}


if __name__ == "__main__":
    print(json.dumps(run()))
