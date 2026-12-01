"""
Variety patches for the biomes that had none (2026-11-30 worldgen audit: only the Shire, its marshes, Eriador,
Minhiriath and Enedwaith had LOTR's biome variants, so 108 biomes whose woods LOTR grew in variant patches got one
tree per 10 chunks, and Rohan, Gondor, Rhun, Harad and Wilderland looked the same for hundreds of kilometres).

LOTR's LOTRBiomeVariant gave most biomes a set of variant patches (woods, light woods, hills, wooded hills, flower
meadows, dunes, scrubland, wasteland, steppe, orchards...). The patches here follow that idea by family of land (the
lists below are this port's: LOTR's own per-biome variant lists were not read for them): each family's kinds, with
each biome's OWN trees (its trees/<biome> mix) and flowers, so Gondor's woods are Gondor's trees and Harad's scrub
Harad's. Terrain kinds (hills, dunes, flats) scale the biome's hilliness through map/Variants. Forest biomes get
glades: their own trees are kept out of them (lotr_port:in_variant on trees/<biome>, every kind but the glade).

Writes, per biome (sub-biomes painted over a base take the base's set):
  map.json "variants": its patch grid and kinds' terrain
  placed_feature/trees/variant/<biome>/<kind>.json   the patch's trees (named under trees/, so compat.py's "no LOTR
                                                     trees when the mod is installed" modifiers take them too)
  placed_feature/<biome>_variant/<kind>_*.json       meadows' flowers, tall grass and the extras (boulders...)
and appends them to the biome's vegetal step. Runs after regions.py, edges.py and wilds.py (generate.py); idempotent;
also alone: python variety.py.
"""
import json
import os

from woodsets import OUT, write_json

NS = "lotr_port"
VEG = 9  # GenerationStep.Decoration.VEGETAL_DECORATION

# kinds: (name, weight, {terrain/plants}); trees: (per chunk, "own" | [(tree, weight)]); flowers: own flowers per
# chunk; grass: tall grass patches per chunk; extras: [(variant feature, per chunk, "land" | "plants")]
FAMILIES = {
    "temperate": {"cell": 288, "chance": 0.65, "warp": 0.3, "feather": 24, "kinds": [
        ("forest", 2, {"trees": (8, "own")}),
        ("light_forest", 3, {"trees": (2.5, "own")}),
        ("wooded_hills", 2, {"variation": 1.5, "downs": 1.3, "trees": (4, "own")}),
        ("hills", 2, {"variation": 1.6, "downs": 1.3, "grass": 1}),
        ("meadow", 2, {"variation": 0.8, "flowers": 3, "grass": 2}),
    ]},
    "steppe": {"cell": 480, "chance": 0.6, "warp": 0.35, "feather": 40, "kinds": [
        ("tall_grass", 3, {"variation": 0.8, "grass": 3}),
        ("barren", 2, {"variation": 0.7, "extras": [("coarse_ground", 2, "land")]}),
        ("boulders", 2, {"variation": 1.2, "extras": [("grey_boulder", 1, "land"), ("mossy_boulder", 0.4, "land")]}),
        ("copses", 2, {"trees": (1.5, "own")}),
        ("hills", 2, {"variation": 1.7, "downs": 1.3}),
    ]},
    "desert": {"cell": 384, "chance": 0.7, "warp": 0.4, "feather": 32, "kinds": [
        ("dunes", 4, {"variation": 2.2}),
        ("scrubland", 2, {"trees": (0.6, "own"), "extras": [("brambles", 1, "plants")]}),
        ("rocky", 2, {"variation": 1.3, "extras": [("grey_boulder", 1.5, "land")]}),
        ("flats", 2, {"variation": 0.4}),
    ]},
    "savanna": {"cell": 384, "chance": 0.65, "warp": 0.35, "feather": 32, "kinds": [
        ("woodland", 2, {"trees": (4, "own")}),
        ("scrub", 3, {"trees": (1, "own"), "extras": [("brambles", 1, "plants")]}),
        ("grassland", 3, {"variation": 0.8, "grass": 3}),
        ("hills", 2, {"variation": 1.6}),
        ("rocky", 1, {"extras": [("grey_boulder", 1, "land")]}),
    ]},
    "jungle": {"cell": 256, "chance": 0.55, "warp": 0.3, "feather": 20, "glade": "clearing", "kinds": [
        ("dense", 3, {"trees": (12, "own")}),
        ("hills", 2, {"variation": 1.5, "trees": (4, "own")}),
        ("clearing", 1, {"variation": 0.6, "grass": 3, "flowers": 2}),
    ]},
    "woodland": {"cell": 224, "chance": 0.55, "warp": 0.3, "feather": 20, "glade": "glade", "kinds": [
        ("dense", 3, {"trees": (6, "own")}),
        ("glade", 2, {"variation": 0.7, "grass": 2, "flowers": 2, "extras": [("ferns", 1, "plants")]}),
        ("hills", 2, {"variation": 1.4}),
    ]},
    "cold": {"cell": 384, "chance": 0.6, "warp": 0.35, "feather": 32, "kinds": [
        ("spruce_clumps", 3, {"trees": (3, "own")}),
        ("boulders", 2, {"extras": [("grey_boulder", 1, "land"), ("mossy_boulder", 0.5, "land")]}),
        ("hills", 2, {"variation": 1.6}),
    ]},
    "barren": {"cell": 384, "chance": 0.6, "warp": 0.4, "feather": 32, "kinds": [
        ("wasteland", 3, {"extras": [("coarse_ground", 2, "land"), ("grey_boulder", 0.7, "land")]}),
        ("dead_wood", 2, {"trees": (1.5, [("oak_dead", 3), ("charred", 2), ("spruce_dead", 1)])}),
        ("hills", 2, {"variation": 1.6}),
    ]},
    "foothills": {"cell": 320, "chance": 0.6, "warp": 0.35, "feather": 28, "kinds": [
        ("wooded_slopes", 3, {"trees": (4, "own")}),
        ("crags", 2, {"variation": 1.4, "extras": [("grey_boulder", 1.5, "land"), ("mossy_boulder", 0.5, "land")]}),
        ("hills", 2, {"variation": 1.4}),
    ]},
    "marsh": {"cell": 160, "chance": 0.7, "warp": 0.25, "feather": 16, "kinds": [
        ("lowland", 2, {"variation": 0.5}),
        ("upland", 1, {"variation": 1.3, "trees": (3, "own")}),
    ]},
}
BIOMES = {
    "temperate": ["gondor", "lebennin", "lossarnach", "lamedon", "pinnath_gelin", "blackroot_vale", "dor_en_ernil",
                  "dor_en_ernil_hills", "ithilien", "ithilien_hills", "imloth_melui", "anduin_vale", "anduin_hills",
                  "celebrant", "wilderland", "wilderland_north", "dale", "adornland", "angle", "eriador_downs",
                  "breeland", "lindon", "eregion", "dunland", "rhun_land", "dorwinion", "dorwinion_hills", "wold",
                  "east_bight", "tower_hills", "white_downs", "andrast", "tolfalas", "island", "near_harad_fertile",
                  "rivendell", "lamedon_hills", "pukel"],
    "steppe": ["rohan", "rhun", "rhun_land_steppe", "rhun_land_hills"],
    "desert": ["near_harad", "near_harad_semi_desert", "near_harad_red_desert", "last_desert", "lostladen",
               "near_harad_hills"],
    "savanna": ["far_harad", "far_harad_arid", "far_harad_arid_hills", "far_harad_bushland", "far_harad_bushland_hills",
                "far_harad_kanuka", "harnedor", "harondor", "gulf_harad", "umbar", "umbar_hills"],
    "jungle": ["far_harad_jungle", "far_harad_jungle_edge", "far_harad_cloud_forest"],
    "woodland": ["mirkwood_north", "mirkwood_corrupted", "fangorn", "old_forest", "chetwood", "eryn_vorn",
                 "lindon_woodlands", "gondor_woodlands", "rohan_woodlands", "woodland_realm", "woodland_realm_hills",
                 "rhun_forest", "rhun_red_forest", "near_harad_fertile_forest", "umbar_forest", "gulf_harad_forest",
                 "far_harad_forest", "lothlorien", "lothlorien_edge", "half_troll_forest"],
    "cold": ["tundra", "taiga"],
    "barren": ["mordor", "nurn", "dagorlad", "brown_lands", "eastern_desolation", "pertorogwaith"],
    "foothills": ["blue_mountains_foothills", "white_mountains_foothills", "misty_mountains_foothills",
                  "grey_mountains_foothills", "red_mountains_foothills", "wind_mountains_foothills", "iron_hills",
                  "ettenmoors", "coldfells", "trollshaws", "angmar", "rohan_uruk_highlands", "rivendell_hills"],
    "marsh": ["gladden_fields", "nindalf", "long_marshes", "midgewater", "swanfleet", "nurn_marshes"],
}


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def run(out=OUT):
    data = os.path.join(out, "data", NS)
    gen = os.path.join(data, "worldgen")
    biome_dir = os.path.join(gen, "biome")
    map_path = os.path.join(out, NS, "map", "map.json")
    meta = load(map_path)
    ids = {b["id"].split(":", 1)[1] for b in meta["biomes"]}
    subs = {}  # base -> sub-biomes painted over it (they take its patches)
    own = {n for names in BIOMES.values() for n in names}
    for o in meta.get("overlays", []):
        name = o["biome"].split(":", 1)[1]
        if o["on"] and name not in own:  # a land painted over another (Rivendell's upland, landmarks.py) keeps its own
            subs.setdefault(o["on"][0].split(":", 1)[1], []).append(name)
    on_land = [{"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
               {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]
    on_top = [{"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]

    def count(n):
        return ([{"type": "minecraft:count", "count": round(n)}] if n >= 1
                else [{"type": "minecraft:rarity_filter", "chance": max(1, round(1 / n))}])

    def placed(path, feature, placement):
        write_json(os.path.join(gen, "placed_feature", path + ".json"), {"feature": feature, "placement": placement})
        return f"{NS}:{path}"

    written = {}
    for family, names in BIOMES.items():
        fam = FAMILIES[family]
        for biome in names:
            if biome not in ids:
                raise SystemExit(f"variety: {biome} is not on the map")
            if f"{NS}:{biome}" in meta["variants"] and not meta["variants"][f"{NS}:{biome}"].get("variety"):
                raise SystemExit(f"variety: {biome} already has world.py variants")
            bj = load(os.path.join(biome_dir, biome + ".json"))
            veg = bj["features"][VEG]
            own_trees = f"{NS}:trees/{biome}" if f"{NS}:trees/{biome}" in veg else None
            own_flowers = []
            for f in veg:
                if f.startswith(f"{NS}:plant_flowers/") and len(own_flowers) < 3:
                    own_flowers.append(load(os.path.join(gen, "placed_feature", f.split(":", 1)[1] + ".json"))
                                       ["feature"])
            features = []
            kinds = []
            for name, weight, k in fam["kinds"]:
                gate = {"type": f"{NS}:in_variant", "variants": [name]}
                entry = {"name": name, "weight": weight}
                entry.update({x: k[x] for x in ("downs", "variation") if x in k})
                kinds.append(entry)
                if "trees" in k:
                    n, trees = k["trees"]
                    if trees == "own":
                        feature = own_trees
                    else:
                        total = sum(w for _, w in trees)
                        feats, left = [], 1.0
                        for t, w in trees[:-1]:
                            share = w / total
                            feats.append({"feature": f"{NS}:tree/{t}", "chance": round(min(1.0, share / left), 4)})
                            left -= share
                        write_json(os.path.join(gen, "configured_feature", f"{biome}_variant", name + "_trees.json"),
                                   {"type": "minecraft:random_selector",
                                    "config": {"features": feats, "default": f"{NS}:tree/{trees[-1][0]}"}})
                        feature = f"{NS}:{biome}_variant/{name}_trees"
                    if feature:
                        features.append(placed(f"trees/variant/{biome}/{name}", feature,
                                               count(n) + [{"type": "minecraft:in_square"}, gate] + on_land))
                if k.get("flowers") and own_flowers:
                    for i, fl in enumerate(own_flowers):
                        features.append(placed(f"{biome}_variant/{name}_flowers_{i}", fl,
                                               count(k["flowers"]) + [{"type": "minecraft:in_square"}, gate] + on_top))
                if k.get("grass"):
                    features.append(placed(f"{biome}_variant/{name}_grass", "minecraft:patch_tall_grass",
                                           count(k["grass"]) + [{"type": "minecraft:in_square"}, gate] + on_top))
                for extra, n, how in k.get("extras", []):
                    features.append(placed(f"{biome}_variant/{name}_{extra}", f"{NS}:variant/{extra}",
                                           count(n) + [{"type": "minecraft:in_square"}, gate]
                                           + (on_land if how == "land" else on_top)))
            entry = {"cell": fam["cell"], "chance": fam["chance"], "warp": fam["warp"], "feather": fam["feather"],
                     "variety": family, "list": kinds}
            # a forest's own trees stay out of its glades (everywhere else, plain or patch, they grow as before)
            glade = fam.get("glade")
            if glade and own_trees:
                tp = os.path.join(gen, "placed_feature", "trees", biome + ".json")
                t = load(tp)
                t["placement"] = [p for p in t["placement"] if p.get("type") != f"{NS}:in_variant"]
                keep = ["plain"] + [n for n, _, _ in fam["kinds"] if n != glade]
                t["placement"].insert(1, {"type": f"{NS}:in_variant", "variants": keep})
                write_json(tp, t)
            for b in [biome] + [s for s in subs.get(biome, []) if s in ids]:
                meta["variants"][f"{NS}:{b}"] = entry
                path = os.path.join(biome_dir, b + ".json")
                j = load(path)
                v = j["features"][VEG]
                v[:] = [f for f in v if f not in features] + features
                write_json(path, j)
                written[b] = family
    write_json(map_path, meta)
    return {"biomes": len(written), "families": {f: sum(1 for v in written.values() if v == f) for f in FAMILIES}}


if __name__ == "__main__":
    print(json.dumps(run()))
