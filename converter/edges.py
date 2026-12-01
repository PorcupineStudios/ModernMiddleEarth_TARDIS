"""
LOTR's layer-placed biomes: the nine LOTR biomes that LOTR put by its own generation layers rather than painting
them on its map, and that the port therefore never placed (2026-11-30 worldgen audit: no beach anywhere, no oasis,
no Taurethrim clearing and so no Taurethrim village, no glacier, no riverbank, no Lindon or Forodwaith coast). LOTR's
converter report already said so ("biome beach not on the map"...). In 1.21 there are no GenLayers: the biome source
answers per column, so each layer becomes a rule the map applies as it answers (world/map):

- LOTRGenLayerBeach -> map.json "coasts" (world/map/Coasts): land within `reach` map pixels of the sea whose smoothed
  ground lies in a band round sea level is its land's beach: sand, white sand (Belfalas, Dol Amroth), gravel (cold and
  rocky shores), Lindon's and Forodwaith's own coasts; none where cliffs or marshes meet the sea. The hills' noise is
  calmed there so the shore really is a beach.
- Sea cliffs, this port's own: now and then a stretch of coast is a cliff instead of a beach (Coasts, "cliffs").
- LOTRGenLayerNearHaradRiverbanks -> "coasts.riverbanks": the green banks of rivers through the Near Harad deserts.
- LOTRGenLayerNearHaradOasis + LOTRGenLayerOasisLake -> map.json "patches" (world/map/Patches): seeded oases with a
  pool in a hollow; the Taurethrim's clearings in the Far Harad jungle (where village_tauredain rolls) the same way.
- LOTR's glacier sub-biome of Forodwaith -> painted patches of forodwaith_glacier (regions.py's region layer, like the
  compat sub-biomes), its own higher ground making ice plateaus.

The rules below are this port's (LOTR's own layer code was not read for them): which coasts get which beach follows
the beach biomes' own blocks (white sand, gravel) and Tolkien's geography; sizes and rates are chosen so each kind is
met often while travelling. Runs on the generated data after regions.py (it reads the sub-biomes, which inherit their
base's beach); regions.py calls extend() for the glaciers. Idempotent; also alone: python edges.py.
"""
import gzip
import json
import os
import random

from woodsets import OUT, write_json

NS = "lotr_port"

# Beaches: the land's beach biome, by land; everything else gets DEFAULT unless in NONE.
BEACHES = {
    "lindon_coast": ["lindon", "lindon_woodlands", "tower_hills"],
    "forodwaith_coast": ["forodwaith", "forodwaith_glacier", "tundra"],
    "beach_white": ["dor_en_ernil", "dor_en_ernil_hills", "andrast", "tolfalas", "island", "meneltarma", "lebennin",
                    "pelargir"],
    "beach_gravel": ["blue_mountains", "blue_mountains_foothills", "taiga", "eryn_vorn", "far_harad_volcano",
                     "white_mountains_foothills", "angmar", "coldfells", "rhun_island", "pertorogwaith"],
}
DEFAULT_BEACH = "beach"
# where cliffs, marshes or a coast biome of its own meet the sea, and what isn't land
NONE = ["ocean", "river", "lake", "far_harad_coast", "far_harad_mangrove", "far_harad_swamp", "anduin_mouth",
        "entwash_mouth", "ethir_anduin_marshes", "dead_marshes", "nindalf", "long_marshes", "nurn_marshes",
        "midgewater", "shire_marshes", "gladden_fields", "swanfleet", "misty_mountains", "grey_mountains",
        "forodwaith_mountains", "angmar_mountains", "white_mountains", "mordor_mountains", "red_mountains",
        "wind_mountains", "harad_mountains", "mirkwood_mountains", "far_harad_jungle_mountains", "nurnen"]
COASTS = {"reach": 2, "above": 4, "below": 8, "flatten": 0.75, "fade": 10}
# Sea cliffs (Nora 2026-11-30: "cliff-side coasts as a special generation, just occasionally and intentionally done
# well"): about one stretch of coast in six (a seeded noise at 2.4 km past 0.38, eased over 0.18), the shore line at
# sea level - 1.5 +- 2.5 blocks of smoothed height (coves and headlands at ~90 blocks), tops 12-28 blocks over the sea
# (varying at ~700 blocks, broken by +-4 at ~40), a face 1.5 blocks wide easing back to the land over 56 blocks, the
# hills 70% calmed at the edge, shingle at a dry foot, and a sea stack in about one 40-block cell in five where the
# cliff stands, 4-26 blocks offshore.
CLIFFS = {"scale": 2400, "threshold": 0.38, "blend": 0.18, "cut": -1.5, "wiggle": 2.5, "wiggle_scale": 90,
          "min_height": 12, "extra": 16, "height_scale": 700, "rough": 4, "rough_scale": 40, "face": 1.5,
          "inland": 56, "calm": 0.7, "foot": "beach_gravel",
          "stacks": {"cell": 40, "chance": 0.22, "radius": [2.5, 4.5], "offshore": [4, 26]}}
# Desert rivers' green banks: river widths for the small rivers, blocks from a river painted on the map
RIVERBANKS = {"width": 3.0, "reach": 40,
              "on": ["near_harad", "near_harad_semi_desert", "haradwaith_drylands", "near_harad_red_desert",
                     "last_desert"],
              "biome": "near_harad_riverbank"}
PATCHES = {
    # about one oasis per 2.4 km2 of desert (Near Harad's deserts are ~9,000 km2): a hollow with a pool 4 deep
    "near_harad_oasis": {"biome": "near_harad_oasis",
                         "on": ["near_harad", "near_harad_semi_desert", "haradwaith_drylands", "near_harad_red_desert",
                                "lostladen", "last_desert"],
                         "cell": 1536, "chance": 0.45, "radius": 44, "ragged": 0.25, "road_gap": 16,
                         "bowl": {"floor": 58, "pond": 0.35}},
    # Taurethrim clearings: wide enough for a village (69 x 76) with the jungle's hills calmed under it
    "tauredain_clearing": {"biome": "tauredain_clearing",
                           "on": ["far_harad_jungle", "taurethrim_rainforest"],
                           "cell": 1024, "chance": 0.35, "radius": 88, "ragged": 0.2, "flat": 0.7},
    # shapes only, keeping the land's biome (docs/plans/atmosphere-and-terrain.md, Nora 2026-11-30): lone hills on
    # Rohan's plains (Edoras' kind, 24 high, about one in 1.3 km cells by two); mesas (28 high, stepped cliffs) and
    # tall narrow buttes in the Harad deserts; pits on the plain of Gorgoroth and craters on the Dagorlad
    "rohan_lone_hill": {"on": ["rohan", "eastemnet_tall_grass", "wold"], "cell": 1300, "chance": 0.5,
                        "radius": 75, "ragged": 0.3, "road_gap": 20, "shape": {"kind": "dome", "height": 24}},
    "harad_mesa": {"on": ["near_harad", "near_harad_semi_desert", "near_harad_red_desert", "far_harad_arid",
                          "last_desert", "haradwaith_drylands"],
                   "cell": 800, "chance": 0.4, "radius": 60, "ragged": 0.35, "road_gap": 16,
                   "shape": {"kind": "mesa", "height": 28, "terraces": 3}},
    "harad_butte": {"on": ["near_harad_red_desert", "far_harad_arid", "near_harad_hills", "far_harad_arid_hills"],
                    "cell": 420, "chance": 0.35, "radius": 22, "ragged": 0.25, "road_gap": 12,
                    "shape": {"kind": "mesa", "height": 34, "terraces": 2}},
    "gorgoroth_pit": {"on": ["gorgoroth", "udun"], "cell": 240, "chance": 0.5, "radius": 18, "ragged": 0.3,
                      "road_gap": 10, "shape": {"kind": "pit", "height": 10}},
    "dagorlad_crater": {"on": ["dagorlad"], "cell": 320, "chance": 0.45, "radius": 15, "ragged": 0.2,
                        "road_gap": 10, "shape": {"kind": "pit", "height": 6}},
}
# Sheer walls where low land meets high (Nora 2026-11-30: "cliffs surrounding Rivendell", rivers between walls of rock
# "in certain areas" after the Argonath): the Bruinen where it runs between Rivendell's hills; the Anduin through the
# Emyn Muil (Sarn Gebir down to the Argonath at Nen Hithoel, and past Rauros), its rims lifted 18 over the hills' height
# for 25-30 block walls. Rivendell itself is a designed valley now (landmarks.py; its "rivendell" wall kind went
# 2026-11-30).
WALLS = {
    "bruinen_gorge": {"low": ["river"], "high": ["rivendell_hills"], "cut": 0.25, "min_rise": 20, "max_wall": 45,
                      "wiggle": 3, "wiggle_scale": 60, "face": 1.5, "inland": 36, "floor": 0, "calm": 0.8,
                      "falls": 1.5},
    "anduin_gorge": {"low": ["river"], "high": ["emyn_muil"], "cut": 0.55, "min_rise": 20, "max_wall": 45,
                     "rise": 18, "wiggle": 2, "wiggle_scale": 80, "face": 1.5, "inland": 48, "floor": 0,
                     "calm": 0.85, "falls": 0.4},
}
# Small rivers in canyons in rocky hill country: in seeded stretches (half the length, at 1.5 km) the banks are walls
# about a block and a half wide at the water's edge, the rims lifted 10-24 blocks and easing back over 3.5 river widths.
CANYONS = {"scale": 1500, "threshold": 0.0, "blend": 0.25, "wall": 1.15, "rim": 3.5, "lift": [10, 24],
           "lift_scale": 500, "calm": 0.85,
           "biomes": ["emyn_muil", "ettenmoors", "coldfells", "trollshaws", "lone_lands_hills", "angmar",
                      "rohan_uruk_highlands", "near_harad_hills", "umbar_hills", "blue_mountains_foothills",
                      "white_mountains_foothills", "misty_mountains_foothills", "grey_mountains_foothills",
                      "red_mountains_foothills", "wind_mountains_foothills", "iron_hills", "far_harad_arid_hills",
                      "far_harad_bushland_hills", "rhun_land_hills"]}
# How the faces of those steep places are dressed (world/feature/CliffFaceFeature): rock in bands from a palette by
# region (after Nora's Dol Amroth reference: warm tan and grey rock, green ledges, rocks in the surf), green ledges,
# vines in the temperate and wet lands, waterfalls at the walls' own rates, rocks in the surf under sea cliffs.
def _p(*rock, vines=True):
    return {"rock": [{"block": {"Name": b}, "weight": w} for b, w in rock], "vines": vines}


CLIFF_PALETTES = {
    "grey": _p(("minecraft:stone", 2), ("minecraft:andesite", 3), (f"{NS}:weathered_stone", 2), ("minecraft:tuff", 2),
               (f"{NS}:lichen_stone", 1)),
    "warm": _p(("minecraft:stone", 3), ("minecraft:sandstone", 2), ("minecraft:terracotta", 2),
               ("minecraft:granite", 2), ("minecraft:andesite", 1)),
    "elven": _p(("minecraft:stone", 4), ("minecraft:andesite", 2), (f"{NS}:lichen_stone", 2),
                (f"{NS}:weathered_stone", 1), ("minecraft:diorite", 1)),
    "dark": _p(("minecraft:stone", 1), ("minecraft:andesite", 3), ("minecraft:tuff", 3), ("minecraft:deepslate", 1),
               (f"{NS}:weathered_stone", 2), vines=False),
    "northern": _p(("minecraft:stone", 1), ("minecraft:andesite", 2), (f"{NS}:weathered_stone", 3),
                   (f"{NS}:lichen_stone", 2), ("minecraft:tuff", 2), vines=False),
    "desert": _p(("minecraft:sandstone", 4), ("minecraft:terracotta", 2), ("minecraft:smooth_sandstone", 1),
                 ("minecraft:granite", 1), vines=False),
    "red": _p(("minecraft:red_sandstone", 3), ("minecraft:terracotta", 2), ("minecraft:orange_terracotta", 1),
              ("minecraft:granite", 1), vines=False),
    "cold": _p(("minecraft:stone", 3), ("minecraft:diorite", 2), ("minecraft:andesite", 2), ("minecraft:calcite", 1),
               ("minecraft:packed_ice", 1), vines=False),
}
CLIFF_BIOMES = {
    "warm": ["dor_en_ernil", "dor_en_ernil_hills", "andrast", "tolfalas", "lebennin", "pelargir", "gondor", "umbar",
             "umbar_hills", "umbar_forest", "harondor", "harnedor", "gulf_harad", "pinnath_gelin", "lamedon",
             "white_mountains_foothills", "island", "meneltarma"],
    "elven": ["rivendell", "rivendell_hills", "lindon", "lindon_woodlands", "tower_hills", "eregion"],
    "dark": ["emyn_muil", "mordor", "gorgoroth", "far_harad_volcano", "dagorlad", "brown_lands"],
    "northern": ["ettenmoors", "coldfells", "angmar", "trollshaws", "lone_lands_hills", "misty_mountains_foothills",
                 "grey_mountains_foothills", "blue_mountains_foothills", "iron_hills", "rohan_uruk_highlands"],
    "desert": ["near_harad", "near_harad_semi_desert", "near_harad_hills", "near_harad_fertile", "lostladen",
               "last_desert", "near_harad_riverbank", "near_harad_oasis"],
    "red": ["near_harad_red_desert", "far_harad", "far_harad_arid", "far_harad_arid_hills", "far_harad_bushland",
            "far_harad_bushland_hills", "red_mountains_foothills"],
    "cold": ["forodwaith", "forodwaith_glacier", "forodwaith_coast", "tundra", "taiga"],
}
CLIFF_FACE = {"fallback": "grey", "band": 3, "speckle": 0.18, "ledges": 0.5, "vines": 0.12, "surf": 3, "min_drop": 5}
# Forodwaith's glaciers: rough circles on 8-pixel (1024-block) cells of its land
GLACIERS = {"region": "forodwaith_glaciers", "on": ["forodwaith"], "biome": "forodwaith_glacier",
            "share": 0.4, "radius": 4, "seed": 20261130}


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def extend(regions, overlays, out=OUT):
    """Adds the glacier patches to regions.py's region layer and overlays (it paints them)."""
    import compat
    if any(r["name"] == GLACIERS["region"] for r in regions):
        return
    map_dir = os.path.join(out, NS, "map")
    meta = load(os.path.join(map_dir, "map.json"))
    ids = [b["id"].split(":", 1)[1] for b in meta["biomes"]]
    with gzip.open(os.path.join(map_dir, "biomes.bin.gz")) as f:
        raw = f.read()
    rnd = random.Random(GLACIERS["seed"])
    circles = compat.patches(raw, ids, meta["width"], GLACIERS["on"], GLACIERS["share"], GLACIERS["radius"], {},
                             rnd)
    regions.append({"name": GLACIERS["region"], "circles": circles, "rough": 0.35, "seed": GLACIERS["seed"]})
    overlays.append({"region": GLACIERS["region"], "on": list(GLACIERS["on"]), "biome": GLACIERS["biome"]})


def run(out=OUT):
    map_dir = os.path.join(out, NS, "map")
    path = os.path.join(map_dir, "map.json")
    meta = load(path)
    ids = {b["id"].split(":", 1)[1] for b in meta["biomes"]}
    # a sub-biome (painted over a base) takes its base's beach, riverbank and patches
    base_of = {}
    for o in meta.get("overlays", []):
        name = o["biome"].split(":", 1)[1]
        if o["on"] and name not in base_of:
            base_of[name] = o["on"][0].split(":", 1)[1]

    def like(names):
        out_names = [n for n in names if n in ids]
        for sub, base in sorted(base_of.items()):
            if base in names and sub not in out_names and sub in ids:
                out_names.append(sub)
        return out_names

    for name in [DEFAULT_BEACH] + list(BEACHES) + [RIVERBANKS["biome"]] + [p["biome"] for p in PATCHES.values()
                                                                           if "biome" in p]:
        if name not in ids:
            raise SystemExit(f"edges: {name} is not in the map's biome table")
    beaches = {}
    for beach, lands in BEACHES.items():
        for land in like(lands):
            beaches[f"{NS}:{land}"] = f"{NS}:{beach}"
    coasts = dict(COASTS)
    coasts["cliffs"] = dict(CLIFFS, foot=f"{NS}:{CLIFFS['foot']}")
    coasts["default"] = f"{NS}:{DEFAULT_BEACH}"
    coasts["biomes"] = dict(sorted(beaches.items()))
    coasts["none"] = [f"{NS}:{n}" for n in like(NONE)]
    coasts["riverbanks"] = {"width": RIVERBANKS["width"], "reach": RIVERBANKS["reach"],
                            "biomes": {f"{NS}:{n}": f"{NS}:{RIVERBANKS['biome']}" for n in like(RIVERBANKS["on"])}}
    meta["coasts"] = coasts
    patches = {}
    for kind, p in PATCHES.items():
        q = dict(p)
        if "biome" in p:  # shape-only kinds keep the land's biome
            q["biome"] = f"{NS}:{p['biome']}"
        q["on"] = [f"{NS}:{n}" for n in like(p["on"])]
        patches[kind] = q
    meta["patches"] = patches
    walls = {}
    for kind, w in WALLS.items():
        q = dict(w)
        q["low"] = [f"{NS}:{n}" for n in like(w["low"])]
        q["high"] = [f"{NS}:{n}" for n in like(w["high"])]
        walls[kind] = q
    meta["walls"] = walls
    meta["rivers"]["canyons"] = dict(CANYONS, biomes=[f"{NS}:{n}" for n in like(CANYONS["biomes"])])
    write_json(path, meta)
    # the faces' dressing: a configured feature, placed once a chunk, added to every Middle-earth biome
    data = os.path.join(out, "data", NS)
    biomes = {}
    for palette, names in CLIFF_BIOMES.items():
        for n in like(names):
            biomes[f"{NS}:{n}"] = palette
    write_json(os.path.join(data, "worldgen", "configured_feature", "cliff_face.json"), {
        "type": f"{NS}:cliff_face",
        "config": dict(CLIFF_FACE, palettes=CLIFF_PALETTES, biomes=dict(sorted(biomes.items())))})
    write_json(os.path.join(data, "worldgen", "placed_feature", "cliff_face.json"),
               {"feature": f"{NS}:cliff_face", "placement": []})
    write_json(os.path.join(data, "neoforge", "biome_modifier", "cliff_faces.json"),
               {"type": "neoforge:add_features", "biomes": f"#{NS}:middle_earth", "features": f"{NS}:cliff_face",
                "step": "local_modifications"})
    return {"beaches": len(beaches), "none": len(coasts["none"]), "riverbanks": len(coasts["riverbanks"]["biomes"]),
            "patches": list(patches)}


if __name__ == "__main__":
    print(json.dumps(run()))
