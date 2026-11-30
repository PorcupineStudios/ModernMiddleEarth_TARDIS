"""
Terrain rules without buildings (docs/plans/atmosphere-and-terrain.md; Nora 2026-11-30: "Avoid structures for now, do
everything else"): what gives the mountains and the open lands their character.

- TREELINE (map.json "treeline", world/map/Treeline): where trees stop on the mountains, falling with latitude. Every
  tree (TemplateTreeFeature) thins out under it, stunted wind-bent shrubs grow just over it, nothing higher. Over it,
  alpine meadows' flowers, then scree (filter lotr_port:treeline_band).
- LAND_FORMS (world/feature/LandFormFeature): barrow mounds and stone rings on the Barrow-downs, cairns on hilltops in
  the open lands, fuming vents on Gorgoroth (the client's steam sensor finds their magma).
- The shapes in edges.py's PATCHES (lone hills in Rohan, mesas and buttes in Harad, pits on Gorgoroth, craters on
  Dagorlad) are written there with the oases.

Runs after landmarks.py (generate.py); idempotent; also alone: python terrain_rules.py.
"""
import json
import os

from woodsets import OUT, write_json

NS = "lotr_port"

# block z -> treeline y: Forodwaith's tundra (z -90000) barely wooded; Angmar's latitude (-30000) bare from 135;
# Rivendell and the Misty Mountains (0) from 165; Gondor (40000) 185; Harad 205-215
TREELINE = {"latitude": [[-90000, 72], [-60000, 102], [-30000, 135], [0, 165], [40000, 185], [100000, 205],
                         [160000, 215]],
            "fade": 18, "krummholz": 14, "jitter": 7}
MOUNTAINS = ["misty_mountains", "misty_mountains_foothills", "grey_mountains", "grey_mountains_foothills",
             "blue_mountains", "blue_mountains_foothills", "white_mountains", "white_mountains_foothills",
             "angmar_mountains", "red_mountains", "red_mountains_foothills", "wind_mountains",
             "wind_mountains_foothills", "harad_mountains", "iron_hills", "rivendell_hills", "ettenmoors", "coldfells",
             "ered_luin_pine_slopes", "ered_nimrais_upland_meadows", "grey_mountain_boreal_woods", "ettenmoor_crags",
             "trollshaws", "trollshaw_pinewoods", "emyn_muil", "emyn_muil_crags", "forodwaith_mountains"]
# alpine flowers: blue, white and purple, as in a high meadow
ALPINE_FLOWERS = [("minecraft:cornflower", 3), ("minecraft:azure_bluet", 3), ("minecraft:allium", 1),
                  ("minecraft:oxeye_daisy", 2), ("minecraft:short_grass", 6)]
LAND_FORMS = {
    # barrows: grassy mounds 5-9 across on the downs, a stone ring now and then
    "barrow_mound": {"form": "mound", "main": "minecraft:dirt", "top": "minecraft:grass_block",
                     "accent": "minecraft:mossy_cobblestone", "min": 5, "max": 9,
                     "biomes": ["barrow_downs"], "rarity": 4},
    "stone_ring": {"form": "stone_ring", "main": "minecraft:andesite", "accent": "minecraft:mossy_cobblestone",
                   "min": 5, "max": 8, "biomes": ["barrow_downs", "ettenmoors", "eriador_downs", "coldfells"],
                   "rarity": 22},
    "cairn": {"form": "cairn", "main": "minecraft:cobblestone", "accent": "minecraft:mossy_cobblestone",
              "biomes": ["rohan", "wold", "eriador", "eriador_downs", "lone_lands", "lone_lands_hills", "rivendell_hills",
                         "misty_mountains_foothills", "white_mountains_foothills", "dunland", "ettenmoors",
                         "coldfells", "minhiriath", "enedwaith", "eregion", "angle"],
              "rarity": 18},
    "gorgoroth_vent": {"form": "vent", "main": "minecraft:basalt", "accent": "minecraft:magma_block", "min": 1,
                       "max": 3, "biomes": ["gorgoroth", "udun"], "rarity": 3},
}


def biome_ids(meta, names):
    ids = {b["id"].split(":", 1)[1] for b in meta["biomes"]}
    return [f"{NS}:{n}" for n in names if n in ids]


def state(block):
    return {"Name": block}


def run(out=OUT):
    map_dir = os.path.join(out, NS, "map")
    path = os.path.join(map_dir, "map.json")
    with open(path, encoding="utf-8") as f:
        meta = json.load(f)
    meta["treeline"] = TREELINE
    write_json(path, meta)
    data = os.path.join(out, "data", NS)
    gen = os.path.join(data, "worldgen")
    mods = os.path.join(data, "neoforge", "biome_modifier", "terrain")
    mountains = biome_ids(meta, MOUNTAINS)
    # alpine meadows just over the treeline
    write_json(os.path.join(gen, "configured_feature", "terrain", "alpine_flowers.json"), {
        "type": "minecraft:random_patch",
        "config": {"tries": 48, "xz_spread": 6, "y_spread": 2, "feature": {
            "feature": {"type": "minecraft:simple_block", "config": {"to_place": {
                "type": "minecraft:weighted_state_provider",
                "entries": [{"data": state(b), "weight": w} for b, w in ALPINE_FLOWERS]}}},
            "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {
                "type": "minecraft:all_of", "predicates": [
                    {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                    {"type": "minecraft:matching_blocks", "offset": [0, -1, 0],
                     "blocks": ["minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt"]}]}}]}}})
    write_json(os.path.join(gen, "placed_feature", "terrain", "alpine_flowers.json"), {
        "feature": f"{NS}:terrain/alpine_flowers",
        "placement": [{"type": "minecraft:count", "count": 3}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
                      {"type": f"{NS}:treeline_band", "from": 0, "to": 45}, {"type": "minecraft:biome"}]})
    # scree higher up: gravel and andesite spilt over the slopes
    write_json(os.path.join(gen, "configured_feature", "terrain", "scree.json"), {
        "type": "minecraft:disk",
        "config": {"state_provider": {"fallback": {"type": "minecraft:weighted_state_provider", "entries": [
            {"data": state("minecraft:gravel"), "weight": 3}, {"data": state("minecraft:andesite"), "weight": 2},
            {"data": state("minecraft:cobblestone"), "weight": 1}]}, "rules": []},
            "target": {"type": "minecraft:matching_blocks",
                       "blocks": ["minecraft:grass_block", "minecraft:dirt", "minecraft:coarse_dirt",
                                  "minecraft:stone", "minecraft:podzol"]},
            "radius": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 4}, "half_height": 1}})
    write_json(os.path.join(gen, "placed_feature", "terrain", "scree.json"), {
        "feature": f"{NS}:terrain/scree",
        "placement": [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"},
                      {"type": f"{NS}:treeline_band", "from": 30, "to": 160}, {"type": "minecraft:biome"}]})
    write_json(os.path.join(mods, "alpine.json"), {
        "type": "neoforge:add_features", "biomes": mountains,
        "features": [f"{NS}:terrain/alpine_flowers", f"{NS}:terrain/scree"], "step": "vegetal_decoration"})
    forms = {}
    for name, f in LAND_FORMS.items():
        cfg = {"form": f["form"], "main": state(f["main"])}
        for k in ("top", "accent"):
            if k in f:
                cfg[k] = state(f[k])
        for k in ("min", "max"):
            if k in f:
                cfg[k] = f[k]
        write_json(os.path.join(gen, "configured_feature", "terrain", name + ".json"),
                   {"type": f"{NS}:land_form", "config": cfg})
        write_json(os.path.join(gen, "placed_feature", "terrain", name + ".json"), {
            "feature": f"{NS}:terrain/{name}",
            "placement": [{"type": "minecraft:rarity_filter", "chance": f["rarity"]}, {"type": "minecraft:in_square"},
                          {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
                          {"type": "minecraft:biome"}]})
        biomes = biome_ids(meta, f["biomes"])
        write_json(os.path.join(mods, name + ".json"), {
            "type": "neoforge:add_features", "biomes": biomes, "features": f"{NS}:terrain/{name}",
            "step": "local_modifications"})
        forms[name] = len(biomes)
    return {"treeline": len(TREELINE["latitude"]), "alpine_biomes": len(mountains), "land_forms": forms}


if __name__ == "__main__":
    print(json.dumps(run()))
