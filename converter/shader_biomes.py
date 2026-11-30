"""
Middle-earth's biomes as shader packs see them (docs/plans/shader-visuals.md, step 3). Iris gives packs a
``biome_category`` (CAT_FOREST, CAT_SWAMP, CAT_DESERT...), which it works out from vanilla biome tags, so to a pack
every LOTR biome would be plain or a mountain. This writes assets/lotr_port/shaders/biome_categories.json, the
category of each biome; with Iris loaded, compat/iris/IrisBiomes puts it in Iris's cache of the category on each
biome when a world is joined (a resource pack can change any of them).

Rules, first match wins: the name (ocean, beach, river and lake, marsh, fen and bog, jungle, mountains, hills and
downs, taiga and larch, savanna and bushland, forest and wood names), then the climate in the biome JSON (snow: ICY;
no rain: DESERT, red deserts MESA; hot with rain: SAVANNA), else PLAINS. Iris's names: parsing/BiomeCategories.

Runs on the generated content (``python shader_biomes.py``); generate.py calls it after shaders.py. Idempotent.
"""
import glob
import json
import os
import sys

from woodsets import OUT, write_json

NS = "lotr_port"
# by name, first match wins (a substring of the biome's path)
BY_NAME = [
    ("OCEAN", ["ocean"]),
    ("BEACH", ["beach", "_coast", "coasts"]),
    ("RIVER", ["river", "_lake", "lake", "_mouth", "floodmeadows", "nurnen", "swanfleet"]),
    ("SWAMP", ["marsh", "fens", "bog", "swamp", "muskeg", "reedbeds", "mangrove", "midgewater", "gladden"]),
    ("JUNGLE", ["jungle", "rainforest", "cloud_forest", "tauredain"]),
    ("MOUNTAIN", ["mountains", "erebor", "iron_hills", "emyn_muil", "crags", "volcano", "menel", "pukel"]),
    ("EXTREME_HILLS", ["hills", "downs", "foothills", "fells", "moors", "highlands", "upland", "slopes", "tower_hills"]),
    ("TAIGA", ["taiga", "larch", "pine", "boreal"]),
    ("SAVANNA", ["savanna", "bushland", "arid"]),
    ("FOREST", ["forest", "wood", "fangorn", "mirkwood", "lothlorien", "old_forest", "chetwood", "eryn_vorn",
                "groves", "trollshaws", "dol_guldur", "nan_ungol", "kanuka", "gardens", "rivendell",
                "imladris", "birch", "willow", "hollows", "deadwood"]),
]


def category(path, biome):
    for cat, names in BY_NAME:
        if any(n in path for n in names):
            return cat
    temp = biome.get("temperature", 0.8)
    rain = biome.get("has_precipitation", True)
    if rain and temp < 0.15:
        return "ICY"
    if not rain:
        return "MESA" if "red" in path else "DESERT"
    if temp >= 1.2:
        return "SAVANNA"
    return "PLAINS"


def run(out=OUT):
    biomes = {}
    for f in sorted(glob.glob(os.path.join(out, "data", NS, "worldgen", "biome", "*.json"))):
        path = os.path.splitext(os.path.basename(f))[0]
        with open(f, encoding="utf-8") as fh:
            biomes[f"{NS}:{path}"] = category(path, json.load(fh))
    write_json(os.path.join(out, "assets", NS, "shaders", "biome_categories.json"), {"categories": biomes})
    counts = {}
    for c in biomes.values():
        counts[c] = counts.get(c, 0) + 1
    return {"biomes": len(biomes), "categories": dict(sorted(counts.items()))}


if __name__ == "__main__":
    print(json.dumps(run(sys.argv[1] if len(sys.argv) > 1 else OUT)))
