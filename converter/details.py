"""
The remaining world details of LOTR's (issue #56 and #57's sky items that are worldgen; 2026-11-30 worldgen audit):
mountain streams, Mordor's lava falls, skull piles, obsidian gravel and scorched patches, troll hoards, Ent jars,
cave cobwebs, and the air of some lands (Mordor's ash, Harad's dust, Forodwaith's snow, the Dead Marshes' lights).

In 1.21 terms: LOTR's LOTRWorldGenStreams were water placed in mountain sides to run down them, which is vanilla's
spring feature (it places a source only where rock holds it on all sides but one, so it pours out of a face); the rest
are small configured features (patches of blocks, disks of ground) placed per chunk with a rarity, added to their
lands by NeoForge biome modifiers; the air is the biome's ambient particle (biome effects). Numbers and lands are
this port's (LOTR's own code for them was not read).

Writes configured/placed features under details/, biome modifiers neoforge/biome_modifier/details/*.json, and the
particle into each listed biome (before regions.py, so the sub-biomes painted over them take it too); idempotent;
also alone: python details.py.
"""
import glob
import json
import os

from woodsets import OUT, write_json

NS = "lotr_port"

MOUNTAINS = ["misty_mountains", "white_mountains", "blue_mountains", "grey_mountains", "angmar_mountains",
             "forodwaith_mountains", "red_mountains", "wind_mountains", "harad_mountains", "mirkwood_mountains",
             "misty_mountains_foothills", "white_mountains_foothills", "blue_mountains_foothills",
             "grey_mountains_foothills", "red_mountains_foothills", "wind_mountains_foothills", "iron_hills",
             "rivendell_hills", "far_harad_jungle_mountains", "emyn_muil", "ettenmoors", "coldfells", "erebor"]
DARK = ["mordor", "gorgoroth", "udun", "nan_ungol", "morgul_vale", "dagorlad", "eastern_desolation", "nurn"]


def provider(state):
    """A block state provider: a plain state becomes a simple one."""
    return state if "type" in state else {"type": "minecraft:simple_state_provider", "state": state}


def patch(state, tries, spread, on=None):
    """A random patch of one block on the ground (on: the ground blocks it may stand on)."""
    pred = [{"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}]
    if on:
        pred.append({"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": on})
    else:
        pred.append({"type": "minecraft:solid", "offset": [0, -1, 0]})
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": spread, "y_spread": 2,
            "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": provider(state)}},
                        "placement": [{"type": "minecraft:block_predicate_filter",
                                       "predicate": {"type": "minecraft:all_of", "predicates": pred}}]}}}


def weighted(*entries):
    return {"type": "minecraft:weighted_state_provider",
            "entries": [{"data": d, "weight": w} for d, w in entries]}


def disk(state, targets, radius):
    return {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": provider(state), "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": targets},
        "radius": {"type": "minecraft:uniform", "min_inclusive": radius[0], "max_inclusive": radius[1]},
        "half_height": 1}}


SURFACE = [{"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
           {"type": "minecraft:biome"}]


def rare(n):
    return [{"type": "minecraft:rarity_filter", "chance": n}]


SKULLS = weighted(({"Name": "minecraft:skeleton_skull", "Properties": {"rotation": "3"}}, 3),
                  ({"Name": "minecraft:skeleton_skull", "Properties": {"rotation": "9"}}, 3),
                  ({"Name": "minecraft:skeleton_skull", "Properties": {"rotation": "13"}}, 2),
                  ({"Name": "minecraft:bone_block", "Properties": {"axis": "x"}}, 1),
                  ({"Name": f"{NS}:bone_slab", "Properties": {"type": "bottom", "waterlogged": "false"}}, 1))

# name: (configured feature, placement, step, lands)
FEATURES = {
    # LOTR's streams: water bursting from mountain faces and running down them
    "mountain_springs": ({"type": "minecraft:spring_feature", "config": {
        "state": {"Name": "minecraft:water", "Properties": {"falling": "true"}}, "requires_block_below": False,
        "rock_count": 4, "hole_count": 1,
        "valid_blocks": ["minecraft:stone", "minecraft:andesite", "minecraft:diorite", "minecraft:granite",
                         "minecraft:tuff", "minecraft:deepslate", "minecraft:dirt", "minecraft:snow_block",
                         "minecraft:calcite", f"{NS}:weathered_stone", f"{NS}:lichen_stone"]}},
        [{"type": "minecraft:count", "count": 30}, {"type": "minecraft:in_square"},
         {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                                                       "min_inclusive": {"absolute": 70},
                                                       "max_inclusive": {"absolute": 420}}},
         {"type": "minecraft:biome"}], "fluid_springs", MOUNTAINS),
    # Mordor's mountains run with lava
    "lava_falls": ({"type": "minecraft:spring_feature", "config": {
        "state": {"Name": "minecraft:lava", "Properties": {"falling": "true"}}, "requires_block_below": False,
        "rock_count": 4, "hole_count": 1,
        "valid_blocks": [f"{NS}:mordor_rock", "minecraft:stone", "minecraft:basalt", "minecraft:blackstone"]}},
        [{"type": "minecraft:count", "count": 12}, {"type": "minecraft:in_square"},
         {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                                                       "min_inclusive": {"absolute": 70},
                                                       "max_inclusive": {"absolute": 300}}},
         {"type": "minecraft:biome"}], "fluid_springs", ["mordor_mountains", "gorgoroth", "udun"]),
    # skulls and bones where armies fell or orcs feed
    "skull_pile": (patch(SKULLS, 10, 2), rare(14) + SURFACE, "vegetal_decoration",
                   ["dagorlad", "dead_marshes", "mordor", "gorgoroth", "udun", "eastern_desolation", "brown_lands",
                    "nan_ungol", "ettenmoors", "trollshaws", "angmar", "coldfells", "nurn"]),
    # Gorgoroth's ground: black obsidian gravel and scorched, blasted patches
    "obsidian_gravel": (disk({"Name": f"{NS}:obsidian_gravel"},
                             [f"{NS}:mordor_dirt", f"{NS}:mordor_gravel", f"{NS}:mordor_rock", "minecraft:gravel"],
                             (2, 4)), rare(3) + SURFACE, "local_modifications", ["gorgoroth", "udun"]),
    "blasted_land": (disk({"Name": f"{NS}:scorched_stone"},
                          [f"{NS}:mordor_dirt", f"{NS}:mordor_gravel", f"{NS}:mordor_rock"], (2, 5)),
                     rare(4) + SURFACE, "local_modifications", ["gorgoroth", "udun", "mordor"]),
    # troll hoards: what the trolls kept, heaped where they lair
    "troll_hoard": (patch(weighted(({"Name": f"{NS}:gold_treasure_pile"}, 2), ({"Name": f"{NS}:silver_treasure_pile"},
                                                                               3),
                                   ({"Name": f"{NS}:copper_treasure_pile"}, 3),
                                   ({"Name": "minecraft:skeleton_skull", "Properties": {"rotation": "5"}}, 1)), 12, 2),
                    rare(40) + SURFACE, "vegetal_decoration", ["trollshaws", "ettenmoors", "coldfells"]),
    # the Entwives' gifts? Ent jars left in Fangorn's glades
    "ent_jar": (patch({"Name": f"{NS}:ent_jar"}, 1, 1, ["minecraft:grass_block", "minecraft:podzol"]),
                rare(48) + SURFACE, "vegetal_decoration", ["fangorn", "fangorn_clearing"]),
}
# cobwebs in the corners of caves everywhere in Middle-earth (a biome modifier by the Middle-earth tag)
COBWEBS = ({"type": "minecraft:random_patch", "config": {"tries": 24, "xz_spread": 6, "y_spread": 4, "feature": {
    "feature": {"type": "minecraft:simple_block", "config": {"to_place": {"type": "minecraft:simple_state_provider",
                                                                          "state": {"Name": "minecraft:cobweb"}}}},
    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:cave_air"},
        {"type": "minecraft:solid", "offset": [0, 1, 0]}]}}]}}},
    [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
     {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform", "min_inclusive": {"absolute": -48},
                                                   "max_inclusive": {"absolute": 60}}}])
# the air: a biome's ambient particle
PARTICLES = {
    "minecraft:ash": ({"mordor": 0.025, "gorgoroth": 0.05, "udun": 0.045, "mordor_mountains": 0.03, "nan_ungol": 0.02,
                       "dagorlad": 0.006, "eastern_desolation": 0.01}),
    "minecraft:white_ash": ({"near_harad": 0.004, "near_harad_semi_desert": 0.003, "near_harad_red_desert": 0.004,
                             "last_desert": 0.006, "lostladen": 0.004, "brown_lands": 0.003}),
    "minecraft:snowflake": ({"forodwaith": 0.006, "forodwaith_glacier": 0.01, "forodwaith_mountains": 0.008,
                             "forodwaith_coast": 0.006}),
    "minecraft:glow": ({"dead_marshes": 0.002, "dead_marshes_bogs": 0.003}),
}


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def run(out=OUT):
    data = os.path.join(out, "data", NS)
    gen = os.path.join(data, "worldgen")
    biome_dir = os.path.join(gen, "biome")
    mods = os.path.join(data, "neoforge", "biome_modifier", "details")
    for old in glob.glob(os.path.join(mods, "*.json")):
        os.remove(old)
    meta = load(os.path.join(out, NS, "map", "map.json"))
    subs = {}
    for o in meta.get("overlays", []):
        if o["on"]:
            subs.setdefault(o["on"][0].split(":", 1)[1], []).append(o["biome"].split(":", 1)[1])

    def lands(names):
        out_names = []
        for n in names:
            if not os.path.exists(os.path.join(biome_dir, n + ".json")):
                raise SystemExit(f"details: no biome {n}")
            out_names += [n] + [s for s in subs.get(n, []) if os.path.exists(os.path.join(biome_dir, s + ".json"))]
        return [f"{NS}:{n}" for n in dict.fromkeys(out_names)]

    for name, (configured, placement, step, names) in FEATURES.items():
        write_json(os.path.join(gen, "configured_feature", "details", name + ".json"), configured)
        write_json(os.path.join(gen, "placed_feature", "details", name + ".json"),
                   {"feature": f"{NS}:details/{name}", "placement": placement})
        write_json(os.path.join(mods, name + ".json"), {"type": "neoforge:add_features", "biomes": lands(names),
                                                        "features": f"{NS}:details/{name}", "step": step})
    write_json(os.path.join(gen, "configured_feature", "details", "cave_cobwebs.json"), COBWEBS[0])
    write_json(os.path.join(gen, "placed_feature", "details", "cave_cobwebs.json"),
               {"feature": f"{NS}:details/cave_cobwebs", "placement": COBWEBS[1]})
    write_json(os.path.join(mods, "cave_cobwebs.json"),
               {"type": "neoforge:add_features", "biomes": f"#{NS}:middle_earth",
                "features": f"{NS}:details/cave_cobwebs", "step": "underground_decoration"})
    particles = 0
    for particle, per in PARTICLES.items():
        for biome, probability in per.items():
            for b in lands([biome]):
                path = os.path.join(biome_dir, b.split(":", 1)[1] + ".json")
                j = load(path)
                if j["effects"].get("particle", {}).get("options", {}).get("type") not in (None, particle):
                    continue  # a sub-biome with its own (Enchanted Mirkwood's spores) keeps it
                j["effects"]["particle"] = {"options": {"type": particle}, "probability": probability}
                write_json(path, j)
                particles += 1
    return {"features": len(FEATURES) + 1, "particles": particles}


if __name__ == "__main__":
    print(json.dumps(run()))
