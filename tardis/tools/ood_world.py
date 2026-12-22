"""
The Ood Sphere's world data (docs/ood.md): dimension, its type, noise settings, biomes, structures and their sets.
The noise is ours to tune here: vanilla's amplified shape functions (by id) give the cliffs and ice arches, with our own
slides, caves and surface.

Run from the repo root: python3 tardis/tools/ood_world.py
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "data", "tardis_rb")


def write(path, data):
    path = os.path.join(ROOT, path + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def op(kind, a, b):
    return {"type": "minecraft:" + kind, "argument1": a, "argument2": b}


def one(kind, a):
    return {"type": "minecraft:" + kind, "argument": a}


def ramp(y0, y1, v0, v1):
    return {"type": "minecraft:y_clamped_gradient", "from_y": y0, "to_y": y1, "from_value": v0, "to_value": v1}


def slide(d):
    """Solid at the very bottom, open at the very top."""
    d = op("add", -0.078125, op("mul", ramp(304, 320, 1, 0), op("add", 0.078125, d)))
    return op("add", 0.1171875, op("mul", ramp(-64, -40, 0, 1), op("add", -0.1171875, d)))


SHAPE = "minecraft:overworld_amplified/"
OVER = "minecraft:overworld/"
factor = one("cache_2d", SHAPE + "factor")
rough = op("add", -0.703125, op("mul", 4, one("quarter_negative", op("mul", SHAPE + "depth", factor))))
rock = op("min", SHAPE + "sloped_cheese", op("mul", 5, OVER + "caves/entrances"))
solid = one("squeeze", op("mul", 0.64, one("interpolated", one("blend_density", slide(rock)))))


def climate(noise):
    return {"type": "minecraft:shifted_noise", "noise": noise, "xz_scale": 0.25, "y_scale": 0,
            "shift_x": "minecraft:shift_x", "shift_y": 0, "shift_z": "minecraft:shift_z"}


def block(name):
    return {"type": "minecraft:block", "result_state": {"Name": "minecraft:" + name}}


def when(cond, then):
    return {"type": "minecraft:condition", "if_true": cond, "then_run": then}


def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}


def depth(offset, surface_depth=False):
    return {"type": "minecraft:stone_depth", "offset": offset, "surface_type": "floor",
            "add_surface_depth": surface_depth, "secondary_depth_range": 0}


def noise(name, lo, hi):
    return {"type": "minecraft:noise_threshold", "noise": "minecraft:" + name, "min_threshold": lo, "max_threshold": hi}


glacier = {"type": "minecraft:biome", "biome_is": ["tardis_rb:ood_glacier"]}
surface = seq(
    when({"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
          "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}}, block("bedrock")),
    when({"type": "minecraft:above_preliminary_surface"}, seq(
        when(depth(0), seq(
            when({"type": "minecraft:steep"}, seq(when(noise("packed_ice", -0.1, 0.25), block("blue_ice")),
                                                 block("packed_ice"))),
            when(glacier, seq(when(noise("ice", 0.1, 0.45), block("blue_ice")),
                              when(noise("packed_ice", 0.0, 1.0), block("packed_ice")))),
            block("snow_block"))),
        when(depth(0, True), seq(when(glacier, block("packed_ice")), block("snow_block"))),
        when(depth(6, True), block("packed_ice")))),
    when({"type": "minecraft:vertical_gradient", "random_name": "minecraft:deepslate",
          "true_at_and_below": {"absolute": 0}, "false_at_and_above": {"absolute": 8}}, block("deepslate")))

write("worldgen/noise_settings/ood_sphere", {
    "aquifers_enabled": False, "ore_veins_enabled": False, "disable_mob_generation": False,
    "legacy_random_source": False, "sea_level": 63, "spawn_target": [],
    "default_block": {"Name": "minecraft:stone"},
    "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
    "noise": {"min_y": -64, "height": 384, "size_horizontal": 1, "size_vertical": 2},
    "noise_router": {
        "barrier": 0, "fluid_level_floodedness": 0, "fluid_level_spread": 0, "lava": 0,
        "vein_toggle": 0, "vein_ridged": 0, "vein_gap": 0,
        "temperature": climate("minecraft:temperature"), "vegetation": climate("minecraft:vegetation"),
        "continents": OVER + "continents", "erosion": OVER + "erosion", "depth": SHAPE + "depth",
        "ridges": OVER + "ridges",
        "initial_density_without_jaggedness": slide(rough),
        "final_density": op("min", solid, OVER + "caves/noodle")},
    "surface_rule": surface})

write("dimension_type/ood_sphere", {
    "ultrawarm": False, "natural": True, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False,
    "ambient_light": 0.05, "monster_spawn_light_level": {"type": "minecraft:uniform", "min_inclusive": 0,
                                                         "max_inclusive": 7},
    "monster_spawn_block_light_limit": 0, "piglin_safe": False, "bed_works": True, "respawn_anchor_works": False,
    "has_raids": False, "logical_height": 384, "min_y": -64, "height": 384,
    "infiniburn": "#minecraft:infiniburn_overworld", "effects": "minecraft:overworld"})


def near(value):
    return {"temperature": value, "humidity": [-1, 1], "continentalness": [-1.2, 1.2], "erosion": [-1, 1],
            "weirdness": [-1, 1], "depth": 0, "offset": 0}


write("dimension/ood_sphere", {
    "type": "tardis_rb:ood_sphere",
    "generator": {"type": "minecraft:noise", "settings": "tardis_rb:ood_sphere", "biome_source": {
        "type": "minecraft:multi_noise", "biomes": [
            {"biome": "tardis_rb:ood_snowfields", "parameters": near([-1, 0.1])},
            {"biome": "tardis_rb:ood_glacier", "parameters": near([0.1, 1])}]}}})

ORES = ["ore_dirt", "ore_gravel", "ore_granite_lower", "ore_diorite_lower", "ore_andesite_lower", "ore_tuff",
        "ore_coal_upper", "ore_coal_lower", "ore_iron_upper", "ore_iron_middle", "ore_iron_small", "ore_gold",
        "ore_gold_lower", "ore_redstone", "ore_redstone_lower", "ore_diamond", "ore_diamond_medium",
        "ore_diamond_large", "ore_diamond_buried", "ore_lapis", "ore_lapis_buried", "ore_copper"]


def spawn(kind, weight, lo, hi):
    return {"type": kind, "weight": weight, "minCount": lo, "maxCount": hi}


def biome(sky, fog, surface_features, ood):
    mc = lambda names: ["minecraft:" + n for n in names]
    return {
        "temperature": -0.6, "downfall": 0.6, "has_precipitation": True, "creature_spawn_probability": 0.07,
        "carvers": {"air": ["minecraft:cave", "minecraft:canyon"]},
        "effects": {"sky_color": sky, "fog_color": fog, "water_color": 0x3D6E8C, "water_fog_color": 0x0B1F2E,
                    "particle": {"options": {"type": "minecraft:white_ash"}, "probability": 0.008},
                    "ambient_sound": "minecraft:ambient.soul_sand_valley.loop",
                    "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8,
                                   "offset": 2.0}},
        "features": [[], [], mc(["amethyst_geode"]), [], mc(surface_features), [], mc(ORES), [], [],
                     mc(["glow_lichen"]), mc(["freeze_top_layer"])],
        "spawn_costs": {},
        "spawners": {
            "monster": [spawn("minecraft:stray", 60, 1, 3), spawn("minecraft:spider", 40, 1, 2),
                        spawn("minecraft:enderman", 5, 1, 1)],
            "creature": [spawn("tardis_rb:ood", ood, 2, 4), spawn("minecraft:rabbit", 4, 2, 3),
                         spawn("minecraft:polar_bear", 2, 1, 2)],
            "ambient": [], "axolotls": [], "misc": [], "underground_water_creature": [
                spawn("minecraft:glow_squid", 10, 2, 4)], "water_ambient": [], "water_creature": []}}


write("worldgen/biome/ood_snowfields", biome(0xA9C4DA, 0xD5E3EC, ["ice_patch"], 10))
write("worldgen/biome/ood_glacier", biome(0x8FB3D1, 0xC3D9E8, ["ice_spike", "ice_patch"], 5))

BIOMES = ["tardis_rb:ood_snowfields", "tardis_rb:ood_glacier"]
write("tags/worldgen/biome/is_ood_sphere", {"values": BIOMES})
for name, slope in (("circle", 7), ("compound", 14)):
    write("worldgen/structure/ood_" + name, {
        "type": "tardis_rb:ood", "kind": name, "max_slope": slope, "biomes": "#tardis_rb:is_ood_sphere",
        "step": "surface_structures", "spawn_overrides": {}})
    write("tags/worldgen/structure/ood_" + name, {"values": ["tardis_rb:ood_" + name]})
write("worldgen/structure_set/ood_circles", {
    "structures": [{"structure": "tardis_rb:ood_circle", "weight": 1}],
    "placement": {"type": "minecraft:random_spread", "salt": 700134001, "spacing": 14, "separation": 5}})
write("worldgen/structure_set/ood_compounds", {
    "structures": [{"structure": "tardis_rb:ood_compound", "weight": 1}],
    "placement": {"type": "minecraft:random_spread", "salt": 700134002, "spacing": 26, "separation": 10,
                  "exclusion_zone": {"other_set": "tardis_rb:ood_circles", "chunk_count": 3}}})
