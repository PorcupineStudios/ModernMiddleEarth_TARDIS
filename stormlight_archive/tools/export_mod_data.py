"""Write the Stormlight Archive mod's data from the map generators' output.

    python3 export_mod_data.py <globe_dir> <shadesmar_dir> <mod_folder>

globe_dir     output of roshar_globe_gen.py (roshar_biomes.png, roshar_height.png, roshar_globe.json)
shadesmar_dir output of shadesmar_warp.py (shadesmar_biomes_warped.png, shadesmar_warp.bin)
mod_folder    stormlight_archive/ in the repo; everything goes into src/generated/resources/

Writes the bundled map (data/stormlight_archive/map/), biomes, noise settings, dimension types, dimensions, the world
type, block models, generated 16x16 textures and en_us names. Tuning lives in the tables below and in the map JSON;
re-run after changing them. Ground mixes (bare stone / crem / stonegrass) are the field guide's design targets.
"""
import json, math, os, shutil, sys
from statistics import NormalDist
import numpy as np
from PIL import Image

GD, SD, MOD = sys.argv[1:4]
NS = "stormlight_archive"
RES = os.path.join(MOD, "src", "generated", "resources")
DATA = os.path.join(RES, "data", NS)
ASSETS = os.path.join(RES, "assets", NS)
meta = json.load(open(os.path.join(GD, "roshar_globe.json")))

BLOCKS_PER_PIXEL = 64
SEA = 63
HV = 24

def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")

def title(s):
    return " ".join(w if w in ("of", "the") else w.capitalize() for w in s.replace("/", " ").split("_"))

# ------------------------------------------------------------------ ground palettes (the field guide)
# biome: (rock, stonegrass share, crem share, special)
#   special: soil = grass and dirt (Shinovar only); snow = snow over rock; sand = sand tops; ice = packed ice and snow;
#            sea = sand and gravel floor; obsidian / beads = Shadesmar
GROUND = {
    "shinovar": ("stone", 0, 0, "soil"), "misted_mountains": ("stone", 0, 0.05, "snow"),
    "misted_foothills": ("andesite", 0.3, 0.15, None), "steen_coast": ("andesite", 0.15, 0.25, None),
    "iri_plains": ("smooth_sandstone", 0.45, 0.2, None), "rira_woods": ("stone", 0.3, 0.3, None),
    "babatharnam_jungle": ("stone", 0.3, 0.45, None), "makabak_plains": ("sandstone", 0.2, 0.25, None),
    "azir_scrubland": ("red_sandstone", 0.1, 0.3, None), "emul_rocklands": ("red_sandstone", 0.05, 0.15, None),
    "marat_steppe": ("tuff", 0.5, 0.15, None), "purelake_shores": ("stone", 0.2, 0.6, None),
    "reshi_coast": ("sandstone", 0.4, 0.25, "sand"), "central_highlands": ("andesite", 0.35, 0.2, None),
    "hexi_highlands": ("granite", 0.15, 0.2, None), "urithiru_peaks": ("calcite", 0, 0, "snow"),
    "urithiru_foothills": ("stone", 0.05, 0.05, None), "jah_keved": ("andesite", 0.4, 0.25, None),
    "horneater_peaks": ("basalt", 0, 0.05, "snow"), "horneater_foothills": ("tuff", 0.2, 0.1, None),
    "northern_highlands": ("tuff", 0.2, 0.2, None), "kharbranth_cliffs": ("andesite", 0, 0.15, None),
    "herdaz_crags": ("granite", 0.1, 0.15, None), "alethkar": ("stone", 0.3, 0.2, None),
    "unclaimed_hills": ("tuff", 0.2, 0.2, None), "shattered_plains": ("tuff", 0.02, 0.18, None),
    "storm_barrens": ("smooth_basalt", 0, 0.08, None), "natanatan": ("tuff", 0.1, 0.2, None),
    "frostlands": ("diorite", 0.1, 0.2, None), "thaylen_highlands": ("andesite", 0.15, 0.25, None),
    "thaylen_peaks": ("stone", 0, 0, "snow"), "reshi_isles": ("stone", 0.4, 0.3, None),
    "aimia": ("deepslate", 0.05, 0.2, None), "uncharted_isles": ("stone", 0.3, 0.1, None),
    "ocean": ("stone", 0, 0, "sea"), "shallow_sea": ("stone", 0, 0, "sea"), "purelake": ("stone", 0, 0, "sea"),
    "pack_ice": ("stone", 0, 0, "sea"), "polar_ice_sheet": ("packed_ice", 0, 0, "ice"),
}
# hills: blocks of relief from the noise (the biome's "roughness" in the globe generator, scaled)
ROUGH = {b: 0 for b in GROUND}
ROUGH.update({"misted_mountains": 14, "urithiru_peaks": 12, "horneater_peaks": 12, "thaylen_peaks": 10,
              "misted_foothills": 8, "horneater_foothills": 8, "urithiru_foothills": 8, "emul_rocklands": 8,
              "herdaz_crags": 9, "hexi_highlands": 7, "kharbranth_cliffs": 8, "northern_highlands": 7,
              "storm_barrens": 7, "unclaimed_hills": 7, "thaylen_highlands": 7, "central_highlands": 6,
              "jah_keved": 5, "alethkar": 4, "rira_woods": 5, "azir_scrubland": 5, "frostlands": 4, "aimia": 6,
              "natanatan": 5, "uncharted_isles": 6, "steen_coast": 4, "shinovar": 4, "iri_plains": 3,
              "makabak_plains": 3, "marat_steppe": 2, "babatharnam_jungle": 3, "reshi_coast": 2, "reshi_isles": 3,
              "purelake_shores": 1, "shattered_plains": 1, "polar_ice_sheet": 1})
# climate per biome: (temperature, downfall)
CLIMATE = {"frostlands": (0.1, 0.3), "polar_ice_sheet": (-0.5, 0.4), "pack_ice": (-0.2, 0.4),
           "misted_mountains": (0.0, 0.5), "urithiru_peaks": (-0.3, 0.4), "urithiru_foothills": (0.2, 0.3),
           "horneater_peaks": (0.1, 0.4), "thaylen_peaks": (0.2, 0.5), "shinovar": (0.7, 0.7),
           "babatharnam_jungle": (0.95, 0.9), "reshi_isles": (0.95, 0.9), "reshi_coast": (0.9, 0.8),
           "azir_scrubland": (1.2, 0.2), "emul_rocklands": (1.3, 0.1), "makabak_plains": (1.0, 0.3),
           "purelake": (0.9, 0.6), "purelake_shores": (0.9, 0.6)}

def surface_rules(stone_ns, ground, crem_block, stonegrass, beads=None):
    """Per-biome surface rules: floor block chosen by two noises (stonegrass share, crem share), rock beneath."""
    rules = []
    norm = NormalDist(0, 0.33)            # the surface noises are roughly normal round 0
    for biome, (rock, g, c, special) in ground.items():
        rock_state = {"Name": f"minecraft:{rock}"} if ":" not in rock else {"Name": rock}
        floor_seq = []
        under = {"type": "minecraft:block", "result_state": rock_state}
        if special == "soil":
            floor_seq = [{"type": "minecraft:block", "result_state": {"Name": "minecraft:grass_block", "Properties": {"snowy": "false"}}}]
            under = {"type": "minecraft:block", "result_state": {"Name": "minecraft:dirt"}}
        elif special == "snow":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:y_above", "anchor": {"absolute": 150}, "surface_depth_multiplier": 0, "add_stone_depth": False},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:snow_block"}}}]
        elif special == "sand":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:not", "invert": {"type": "minecraft:y_above", "anchor": {"absolute": SEA + 3}, "surface_depth_multiplier": 0, "add_stone_depth": False}},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:sand"}}}]
        elif special == "ice":
            floor_seq = [{"type": "minecraft:block", "result_state": {"Name": "minecraft:snow_block"}}]
            under = {"type": "minecraft:block", "result_state": {"Name": "minecraft:packed_ice"}}
        elif special == "sea":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface", "min_threshold": 0.0, "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:gravel"}}},
                         {"type": "minecraft:block", "result_state": {"Name": "minecraft:sand"}}]
            under = {"type": "minecraft:block", "result_state": {"Name": "minecraft:sandstone"}}
        if special not in ("soil", "ice", "sea"):
            if g > 0:
                floor_seq.append({"type": "minecraft:condition",
                                  "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface",
                                              "min_threshold": round(norm.inv_cdf(1 - g), 3), "max_threshold": 1e9},
                                  "then_run": {"type": "minecraft:block", "result_state": {"Name": stonegrass}}})
            if c > 0:
                floor_seq.append({"type": "minecraft:condition",
                                  "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface_secondary",
                                              "min_threshold": round(norm.inv_cdf(1 - c), 3), "max_threshold": 1e9},
                                  "then_run": {"type": "minecraft:block", "result_state": {"Name": crem_block}}})
            floor_seq.append({"type": "minecraft:block", "result_state": rock_state})
        rules.append({"type": "minecraft:condition",
                      "if_true": {"type": "minecraft:biome", "biome_is": [f"{stone_ns}{biome}"]},
                      "then_run": {"type": "minecraft:sequence", "sequence": [
                          {"type": "minecraft:condition",
                           "if_true": {"type": "minecraft:stone_depth", "offset": 0, "add_surface_depth": False,
                                       "secondary_depth_range": 0, "surface_type": "floor"},
                           "then_run": {"type": "minecraft:sequence", "sequence": floor_seq}},
                          {"type": "minecraft:condition",
                           "if_true": {"type": "minecraft:stone_depth", "offset": 3, "add_surface_depth": True,
                                       "secondary_depth_range": 0, "surface_type": "floor"},
                           "then_run": under}]}})
    return rules

def bedrock(min_y):
    return {"type": "minecraft:condition",
            "if_true": {"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
                        "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
            "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:bedrock"}}}

def router(realm, min_y, top):
    terrain = {"type": "minecraft:flat_cache", "argument": {"type": f"{NS}:map_terrain", "realm": realm}}
    # density = (surface - y) / 8: positive is solid. Linear in y, so every column crosses zero once: no floating rock.
    final = {"type": "minecraft:interpolated", "argument": {"type": "minecraft:mul", "argument1": 0.125, "argument2": {
        "type": "minecraft:add", "argument1": terrain,
        "argument2": {"type": "minecraft:y_clamped_gradient", "from_y": min_y, "to_y": top,
                      "from_value": -min_y, "to_value": -top}}}}
    zero = 0.0
    return {"barrier": zero, "fluid_level_floodedness": zero, "fluid_level_spread": zero, "lava": zero,
            "temperature": zero, "vegetation": zero, "continents": zero, "erosion": zero, "depth": zero,
            "ridges": zero, "initial_density_without_jaggedness": final, "final_density": final,
            "vein_toggle": zero, "vein_ridged": zero, "vein_gap": zero}

def biome_json(temp, down, colour, sky, fog, water=(63, 118, 228), water_fog=(5, 5, 51), precip=True, grass=None):
    to_int = lambda c: (c[0] << 16) | (c[1] << 8) | c[2]
    eff = {"fog_color": to_int(fog), "sky_color": to_int(sky), "water_color": to_int(water),
           "water_fog_color": to_int(water_fog),
           "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}
    if grass:
        eff["grass_color"] = to_int(grass); eff["foliage_color"] = to_int(grass)
    return {"has_precipitation": precip, "temperature": temp, "downfall": down, "effects": eff,
            "spawners": {}, "spawn_costs": {}, "carvers": {}, "features": []}

# ------------------------------------------------------------------ the map files
mapdir = os.path.join(DATA, "map")
os.makedirs(mapdir, exist_ok=True)
shutil.copy(os.path.join(GD, "roshar_biomes.png"), os.path.join(mapdir, "roshar_biomes.png"))
shutil.copy(os.path.join(GD, "roshar_height.png"), os.path.join(mapdir, "roshar_height.png"))
shutil.copy(os.path.join(SD, "shadesmar_biomes_warped.png"), os.path.join(mapdir, "shadesmar_biomes.png"))
shutil.copy(os.path.join(SD, "shadesmar_warp.bin"), os.path.join(mapdir, "shadesmar_warp.bin"))
kholinar = next(w for w in meta["waypoints"] if w["id"] == "kholinar")
legend = [{"color": c, "biome": f"{NS}:{b}", "variation": ROUGH.get(b, 0)} for c, b in meta["biomes"].items()]
legend.sort(key=lambda e: e["biome"] != f"{NS}:ocean")     # ocean first: unknown colours read as ocean
BEAD_PREFIXES = ("sea_", "bead_", "luminous", "radiant", "empyrean", "astral", "basin", "glasswater", "salavashi",
                 "lost_bead")
sm_legend = [{"color": c, "biome": f"{NS}:shadesmar/{b}", "beads": b.startswith(BEAD_PREFIXES)}
             for c, b in meta["shadesmar_biomes"].items()]
write(os.path.join(mapdir, "roshar_map.json"), {
    "_comment": "Written by stormlight_archive/tools/export_mod_data.py. origin = Roshar map pixel at world 0, 0 (Kholinar).",
    "blocks_per_pixel": BLOCKS_PER_PIXEL, "origin": [round(kholinar["x"], 2), round(kholinar["z"], 2)], "sea_level": SEA,
    "noise": {"seed": meta["seed"], "scale_blocks": 160, "octaves": 3, "blend_pixels": 3},
    "height_compression": {"hv": HV},
    "roshar": {"biomes": "roshar_biomes.png", "height": "roshar_height.png", "height_units_per_block": 64,
               "height_offset": -64, "legend": legend},
    "shadesmar": {"biomes": "shadesmar_biomes.png", "warp": "shadesmar_warp.bin", "obsidian_height": 3,
                  "obsidian_variation": 2, "bead_min_depth": 3, "legend": sm_legend},
})

# ------------------------------------------------------------------ biomes
lang = {"itemGroup.stormlight_archive": "Stormlight Archive",
        "generator.stormlight_archive.roshar": "Roshar",
        "stormlight_archive.configuration.title": "Stormlight Archive",
        "stormlight_archive.configuration.world": "World",
        "stormlight_archive.configuration.wrap_world": "Roshar and Shadesmar loop",
        "stormlight_archive.configuration.realm_command_level": "Permission level for /stormlight realm",
        "commands.stormlight_archive.realm.failed": "Could not cross: the other realm isn't loaded in this world",
        "block.stormlight_archive.stonegrass": "Stonegrass", "block.stormlight_archive.crem": "Crem",
        "block.stormlight_archive.crem_layer": "Crem Layer", "block.stormlight_archive.rockbud": "Rockbud",
        "block.stormlight_archive.beads": "Shadesmar Beads"}
SKY_R, FOG_R = (122, 168, 214), (196, 206, 214)
for c, b in meta["biomes"].items():
    rgb = tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))
    t, dwn = CLIMATE.get(b, (0.6, 0.4))
    grass = None if b == "shinovar" else tuple(int(v * 0.6 + g * 0.4) for v, g in zip(rgb, (96, 140, 70)))
    write(os.path.join(DATA, "worldgen", "biome", f"{b}.json"),
          biome_json(t, dwn, rgb, SKY_R, FOG_R, precip=t < 1.1, grass=grass))
    lang[f"biome.{NS}.{b}"] = title(b)
for c, b in meta["shadesmar_biomes"].items():
    rgb = tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))
    write(os.path.join(DATA, "worldgen", "biome", "shadesmar", f"{b}.json"),
          biome_json(0.5, 0.0, rgb, (4, 3, 10), (34, 26, 60), water=rgb, water_fog=(20, 16, 40), precip=False))
    lang[f"biome.{NS}.shadesmar.{b}"] = title(b)

# ------------------------------------------------------------------ noise settings, dimensions, world type
ground_r = {b: v for b, v in GROUND.items()}
write(os.path.join(DATA, "worldgen", "noise_settings", "roshar.json"), {
    "sea_level": SEA, "disable_mob_generation": False, "aquifers_enabled": False, "ore_veins_enabled": False,
    "legacy_random_source": False, "default_block": {"Name": "minecraft:stone"},
    "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
    "noise": {"min_y": -64, "height": 512, "size_horizontal": 1, "size_vertical": 2},
    "noise_router": router("roshar", -64, 448), "spawn_target": [],
    "surface_rule": {"type": "minecraft:sequence", "sequence": [bedrock(-64), {
        "type": "minecraft:condition", "if_true": {"type": "minecraft:above_preliminary_surface"},
        "then_run": {"type": "minecraft:sequence", "sequence": surface_rules(f"{NS}:", ground_r, f"{NS}:crem", f"{NS}:stonegrass")}}]}})
sm_rules = []
for c, b in meta["shadesmar_biomes"].items():
    is_beads = b.startswith(BEAD_PREFIXES)
    top = "minecraft:obsidian" if is_beads else ("minecraft:packed_ice" if b == "frosted_obsidian" else "minecraft:obsidian")
    sm_rules.append({"type": "minecraft:condition", "if_true": {"type": "minecraft:biome", "biome_is": [f"{NS}:shadesmar/{b}"]},
                     "then_run": {"type": "minecraft:condition",
                                  "if_true": {"type": "minecraft:stone_depth", "offset": 0, "add_surface_depth": False,
                                              "secondary_depth_range": 0, "surface_type": "floor"},
                                  "then_run": {"type": "minecraft:sequence", "sequence": [
                                      {"type": "minecraft:condition",
                                       "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface",
                                                   "min_threshold": 0.45, "max_threshold": 1e9},
                                       "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:crying_obsidian"}}},
                                      {"type": "minecraft:block", "result_state": {"Name": top}}]}}})
write(os.path.join(DATA, "worldgen", "noise_settings", "shadesmar.json"), {
    "sea_level": SEA, "disable_mob_generation": True, "aquifers_enabled": False, "ore_veins_enabled": False,
    "legacy_random_source": False, "default_block": {"Name": "minecraft:obsidian"},
    "default_fluid": {"Name": f"{NS}:beads"},
    "noise": {"min_y": -32, "height": 192, "size_horizontal": 1, "size_vertical": 2},
    "noise_router": router("shadesmar", -32, 160), "spawn_target": [],
    "surface_rule": {"type": "minecraft:sequence", "sequence": [bedrock(-32), {
        "type": "minecraft:condition", "if_true": {"type": "minecraft:above_preliminary_surface"},
        "then_run": {"type": "minecraft:sequence", "sequence": sm_rules}}]}})
write(os.path.join(DATA, "dimension_type", "roshar.json"), {
    "ultrawarm": False, "natural": True, "coordinate_scale": 1.0, "has_skylight": True, "has_ceiling": False,
    "ambient_light": 0.0, "monster_spawn_light_level": {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 7},
    "monster_spawn_block_light_limit": 0, "piglin_safe": False, "bed_works": True, "respawn_anchor_works": False,
    "has_raids": True, "logical_height": 512, "min_y": -64, "height": 512,
    "infiniburn": "#minecraft:infiniburn_overworld", "effects": "minecraft:overworld"})
write(os.path.join(DATA, "dimension_type", "shadesmar.json"), {
    "ultrawarm": False, "natural": False, "coordinate_scale": 1.0, "has_skylight": False, "has_ceiling": False,
    "ambient_light": 0.2, "fixed_time": 18000,
    "monster_spawn_light_level": {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 0},
    "monster_spawn_block_light_limit": 0, "piglin_safe": False, "bed_works": False, "respawn_anchor_works": False,
    "has_raids": False, "logical_height": 192, "min_y": -32, "height": 192,
    "infiniburn": "#minecraft:infiniburn_end", "effects": "minecraft:the_end"})
roshar_dim = {"type": f"{NS}:roshar", "generator": {"type": "minecraft:noise", "settings": f"{NS}:roshar",
                                                     "biome_source": {"type": f"{NS}:roshar"}}}
write(os.path.join(DATA, "dimension", "roshar.json"), roshar_dim)
write(os.path.join(DATA, "dimension", "shadesmar.json"), {
    "type": f"{NS}:shadesmar", "generator": {"type": "minecraft:noise", "settings": f"{NS}:shadesmar",
                                            "biome_source": {"type": f"{NS}:shadesmar"}}})
vanilla_other = {
    "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {"type": "minecraft:noise", "settings": "minecraft:nether",
                             "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:nether"}}},
    "minecraft:the_end": {"type": "minecraft:the_end", "generator": {"type": "minecraft:noise", "settings": "minecraft:end",
                          "biome_source": {"type": "minecraft:the_end"}}}}
write(os.path.join(DATA, "worldgen", "world_preset", "roshar.json"),
      {"dimensions": {"minecraft:overworld": roshar_dim, **vanilla_other}})
write(os.path.join(RES, "data", "minecraft", "tags", "worldgen", "world_preset", "normal.json"),
      {"replace": False, "values": [f"{NS}:roshar"]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "climbable.json"), {"replace": False, "values": [f"{NS}:beads"]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"replace": False, "values": [f"{NS}:stonegrass", f"{NS}:rockbud"]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "shovel.json"),
      {"replace": False, "values": [f"{NS}:crem", f"{NS}:crem_layer", f"{NS}:beads"]})

# ------------------------------------------------------------------ textures (16x16, made here, not copied)
rng = np.random.default_rng(1173)
tex = os.path.join(ASSETS, "textures", "block")
os.makedirs(tex, exist_ok=True)

def save(name, arr):
    Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8)).save(os.path.join(tex, name + ".png"))

def stone_base(seed, base=(124, 124, 120), var=20):
    r = np.random.default_rng(seed)
    n = r.normal(0, var * 0.6, (16, 16)) + np.kron(r.normal(0, var * 0.5, (4, 4)), np.ones((4, 4)))
    return np.stack([np.full((16, 16), base[i], float) + n for i in range(3)], -1)

st = stone_base(1)
top = st.copy()
holes = rng.random((16, 16)) < 0.16
top[holes] = [62, 64, 58]                                            # pinholes
tufts = rng.random((16, 16)) < 0.42
greens = np.stack([rng.integers(70, 120, (16, 16)), rng.integers(128, 176, (16, 16)), rng.integers(50, 84, (16, 16))], -1)
top[tufts & ~holes] = greens[tufts & ~holes]
save("stonegrass_top", top)
side = stone_base(2)
for x in range(16):                                                   # a fringe of blades over the top edge
    h = rng.integers(0, 4)
    for y in range(h):
        side[y, x] = greens[y, x]
save("stonegrass_side", side)
crem = np.zeros((16, 16, 3))
for y in range(16):
    band = [(176, 146, 108), (164, 132, 96), (186, 160, 122)][(y // 3) % 3]
    crem[y] = band
crem += rng.normal(0, 6, (16, 16, 1))
save("crem", crem)
rb = stone_base(3, (122, 116, 102), 14)
for y in range(16):
    for x in range(16):
        if (x - 7.5) ** 2 + (y - 7.5) ** 2 < 10 and (x + y) % 5 == 0:
            rb[y, x] = [104, 150, 82]                                 # tendrils at the seams
save("rockbud", rb)
beads = np.zeros((16, 16, 4))
pal = np.array([[70, 60, 150], [40, 100, 170], [120, 60, 150], [90, 150, 200], [230, 160, 90]])
for by in range(0, 16, 4):
    for bx in range(0, 16, 4):
        c = pal[rng.choice(len(pal), p=[0.3, 0.3, 0.2, 0.15, 0.05])]
        for y in range(4):
            for x in range(4):
                d = (x - 1.5) ** 2 + (y - 1.5) ** 2
                if d < 3.2:
                    shade = 1.25 if (x == 1 and y == 1) else 1.0 - d * 0.08
                    beads[by + y, bx + x, :3] = c * shade
                    beads[by + y, bx + x, 3] = 225
                else:
                    beads[by + y, bx + x] = [20, 18, 40, 170]
Image.fromarray(np.clip(beads, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(tex, "beads.png"))

# ------------------------------------------------------------------ models and blockstates
def model(name, obj):
    write(os.path.join(ASSETS, "models", "block", f"{name}.json"), obj)

def item(name, parent=None):
    write(os.path.join(ASSETS, "models", "item", f"{name}.json"), {"parent": parent or f"{NS}:block/{name}"})

def state(name, variants):
    write(os.path.join(ASSETS, "blockstates", f"{name}.json"), {"variants": variants})

model("stonegrass", {"parent": "minecraft:block/cube_bottom_top", "textures": {
    "top": f"{NS}:block/stonegrass_top", "side": f"{NS}:block/stonegrass_side", "bottom": "minecraft:block/stone"}})
state("stonegrass", {"": {"model": f"{NS}:block/stonegrass"}})
item("stonegrass")
model("crem", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/crem"}})
state("crem", {"": {"model": f"{NS}:block/crem"}})
item("crem")
layers = {}
for n in range(1, 9):
    name = f"crem_height{2 * n}" if n < 8 else "crem"
    if n < 8:
        model(name, {"parent": f"minecraft:block/snow_height{2 * n}",
                     "textures": {"texture": f"{NS}:block/crem", "particle": f"{NS}:block/crem"}})
    layers[f"layers={n}"] = {"model": f"{NS}:block/{name}"}
state("crem_layer", layers)
item("crem_layer", f"{NS}:block/crem_height2")
model("rockbud", {"parent": "minecraft:block/block", "textures": {"all": f"{NS}:block/rockbud", "particle": f"{NS}:block/rockbud"},
                  "elements": [{"from": [3, 0, 3], "to": [13, 6, 13], "faces": {d: {"texture": "#all", "uv": [3, 3, 13, 13] if d in ("up", "down") else [3, 10, 13, 16]} for d in ("north", "south", "east", "west", "up", "down")}},
                               {"from": [5, 6, 5], "to": [11, 8, 11], "faces": {d: {"texture": "#all", "uv": [5, 5, 11, 11] if d in ("up", "down") else [5, 8, 11, 10]} for d in ("north", "south", "east", "west", "up")}}]})
state("rockbud", {"": {"model": f"{NS}:block/rockbud"}})
item("rockbud")
model("beads", {"parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent",
                "textures": {"all": f"{NS}:block/beads"}})
state("beads", {"": {"model": f"{NS}:block/beads"}})
item("beads")
write(os.path.join(ASSETS, "lang", "en_us.json"), dict(sorted(lang.items())))
print("wrote", RES)
