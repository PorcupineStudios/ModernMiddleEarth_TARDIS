"""Write the Stormlight Archive mod's data from the map generators' output.

    python3 export_mod_data.py <globe_dir> <shadesmar_dir> <mod_folder>

globe_dir     output of roshar_globe_gen.py (roshar_biomes.png, roshar_height.png, roshar_globe.json)
shadesmar_dir output of shadesmar_warp.py (shadesmar_biomes_warped.png, shadesmar_warp.bin)
mod_folder    stormlight_archive/ in the repo; everything goes into src/generated/resources/

Writes the bundled map (data/stormlight_archive/map/), biomes, noise settings, dimension types, dimensions, the world
type, block models, generated 16x16 textures and en_us names. Tuning lives in the tables below and in the map JSON;
re-run after changing them. Ground mixes (bare stone / crem / stonegrass) are the field guide's design targets.
"""
import json
import fnmatch, re, math, os, shutil, sys
from statistics import NormalDist
import numpy as np
from PIL import Image, ImageFilter

GD, SD, MOD = sys.argv[1:4]
NS = "stormlight_archive"
RES = os.path.join(MOD, "src", "generated", "resources")
DATA = os.path.join(RES, "data", NS)
ASSETS = os.path.join(RES, "assets", NS)
meta = json.load(open(os.path.join(GD, "roshar_globe.json")))

BLOCKS_PER_PIXEL = 64
SEA = 63
HV = 24

def write(path, obj, compact=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, **({"separators": (",", ":")} if compact else {"indent": 2}))
        f.write("\n")

def title(s):
    return " ".join(w if w in ("of", "the") else w.capitalize() for w in s.replace("/", " ").split("_"))

# ------------------------------------------------------------------ ground palettes (the field guide)
# biome: (rock, stonegrass share, crem share, special). Stonegrass is a tuft that grows on the ground (rock or crem), so
# its share sets how thick the tufts grow (a feature per biome), not a surface block.
#   special: soil = grass and dirt (Shinovar only); snow = snow over rock; sand = sand tops; ice = packed ice and snow;
#            sea = sand and gravel floor; obsidian / beads = Shadesmar
GROUND = {
    "shinovar": ("stone", 0, 0, "soil"), "misted_mountains": ("stone", 0, 0.05, "snow"),
    "misted_foothills": ("andesite", 0.3, 0.15, None), "steen_coast": ("diorite", 0.3, 0.05, None),
    "iri_plains": ("smooth_sandstone", 0.45, 0.2, None), "rira_woods": ("stone", 0.3, 0.3, None),
    "babatharnam_jungle": ("stone", 0.45, 0.2, None), "makabak_plains": ("sandstone", 0.2, 0.25, None),
    "azir_scrubland": (f"{NS}:azish_stone", 0.1, 0.3, None), "emul_rocklands": (f"{NS}:redrock", 0.05, 0.15, None),
    "marat_steppe": ("tuff", 0.5, 0.15, None), "purelake_shores": (f"{NS}:lakebed_stone", 0.25, 0.45, None),
    "reshi_coast": ("sandstone", 0.4, 0.25, "sand"), "central_highlands": ("andesite", 0.35, 0.2, None),
    "hexi_highlands": ("stone", 0, 0.1, None), "urithiru_peaks": ("calcite", 0, 0, "snow"),
    "urithiru_foothills": ("stone", 0.05, 0.05, None), "jah_keved": ("andesite", 0.4, 0.25, None),
    "horneater_peaks": (f"{NS}:horneater_slate", 0.05, 0, "snow"),
    "horneater_foothills": ("tuff", 0.2, 0.1, None),
    "northern_highlands": ("tuff", 0.2, 0.2, None), "kharbranth_cliffs": ("andesite", 0.1, 0.1, None),
    "herdaz_crags": ("granite", 0.4, 0.1, None), "alethkar": ("stone", 0.3, 0.2, None),
    "unclaimed_hills": ("tuff", 0.2, 0.2, None), "shattered_plains": (f"{NS}:hardened_crem", 0.02, 0.35, None),
    "storm_barrens": ("smooth_basalt", 0, 0.04, None), "natanatan": ("tuff", 0.1, 0.2, None),
    "frostlands": (f"{NS}:frostland_shale", 0.03, 0.2, None), "thaylen_highlands": ("andesite", 0.15, 0.25, None),
    "thaylen_peaks": (f"{NS}:thaylen_marble", 0, 0, "snow"), "reshi_isles": (f"{NS}:greatshell_carapace", 0.35, 0.3, None),
    "aimia": ("deepslate", 0.05, 0.2, None), "uncharted_isles": ("stone", 0.3, 0.1, None),
    "ocean": ("stone", 0, 0, "sea"), "shallow_sea": ("stone", 0, 0, "sea"),
    # the Purelake's bed: pale rock, gravel furrows, silt of fresh crem (docs/plans/roshar-regions/purelake.md)
    "purelake": (f"{NS}:lakebed_stone", 0, 0.08, "lakebed"),
    "pack_ice": ("stone", 0, 0, "sea"), "polar_ice_sheet": ("packed_ice", 0, 0, "ice"),
    # the Shattered Plains (placed by world/ShatteredPlains.java, not painted on the map)
    "shattered_plains_chasm": ("tuff", 0, 0, "chasm"),
    "shattered_plains_rockbud_fields": (f"{NS}:hardened_crem", 0.05, 0.3, None),
    "shattered_plains_crem_crust": (f"{NS}:hardened_crem", 0, 0.5, None),
    "shattered_plains_shalebark": (f"{NS}:hardened_crem", 0.02, 0.3, None),
    "shattered_plains_stormseat": ("stone", 0.02, 0.3, None),
}
# ------------------------------------------------------------------ biome variants (docs/plans/roshar-regions/variants.md)
# Patches of a painted biome that read as another of its kind, like the Overworld's forest and flower forest: the map
# keeps its borders, and inside them RosharMap picks a variant per warped cell (about VARIANT_CELL blocks across).
# Each variant keeps its parent's climate, look, settlements and cities; it changes ground, plants and colour.
#   parent, weight (the parent itself weighs VARIANT_PARENT_WEIGHT), ground (as GROUND), tint (colour shift),
#   swap {parent feature key: variant feature key, or None to drop}, add [feature keys, put before the parent's
#   settlements], creatures (else the parent's)
VARIANT_CELL, VARIANT_WARP, VARIANT_PARENT_WEIGHT = 320, 96, 50
VARIANTS = {
    # Alethkar: farm country round towns like Hearthstone (canon: lavis polyp fields feed the town and
    # the army, TWoK 16; the town has a breakwall, the fields don't): lavis farms close together, crem-rich ground, few wild trees
    "alethkar_farmland": {"parent": "alethkar", "weight": 22, "ground": ("stone", 0.25, 0.4, None), "tint": (14, 10, -8),
                          "swap": {"lavis_farms": "lavis_farms_dense", "markel_trees": "markel_trees_scattered"}, "add": ["clampleaves"]},
    # Alethkar's open stonegrass downs (canon: Roshar's grass pulls into the ground when
    # touched and Alethkar's plants are storm-adapted; "stonegrass" is our name for it): rolling
    # grass, little rock showing, no thickets
    "alethkar_stonegrass_downs": {"parent": "alethkar", "weight": 18, "ground": ("stone", 0.6, 0.15, None), "tint": (-6, 12, -4),
                                  "swap": {"snarlbrush_thickets": None, "prickletac_stone": None, "markel_trees": "markel_trees_scattered"}},
    # markel groves (canon: markel trees have stone-coated bark, TWoK 16, and snarlbrush grows thick round them for
    # shelter; groves of them are our guess): close stands of markel in snarlbrush
    "alethkar_markel_groves": {"parent": "alethkar", "weight": 14, "ground": ("stone", 0.35, 0.2, None), "tint": (-10, -2, -10),
                               "swap": {"markel_trees": "markel_groves", "lavis_farms": None}},
    # vivim vales (canon, Coppermind: a valley of vivim forest by Hearthstone; the hedged vales across Alethkar are ours): vivim
    # hedge after hedge, a few markel, no farms
    "alethkar_vivim_vale": {"parent": "alethkar", "weight": 12, "ground": ("stone", 0.45, 0.15, None), "tint": (-8, 4, -10),
                            "swap": {"vivim_thickets": "vivim_vale", "markel_trees": "markel_trees_scattered", "lavis_farms": None}},
    # pass 184: Alethkar's stormward wilds (canon: the highstorms blow from the east and hit hardest on the eastward faces,
    # and rockbuds and shalebark grow wild across eastern Roshar, TWoK 1-2; a strip of Alethkar left unfarmed is ours):
    # no farms, towns or hedges, rockbuds and shalebark thick on bare stone
    "alethkar_stormward_wilds": {"parent": "alethkar", "weight": 12, "ground": ("stone", 0.7, 0.1, None), "tint": (-4, -6, 2),
                                 "swap": {"lavis_farms": None, "alethi_towns": None, "vivim_thickets": None, "markel_trees": None,
                                          "shalebark_sparse": "shalebark_downs", "rockbuds_sparse": "rockbuds_glade"}},
    # pass 192: Azir's sand flats (ours: canon gives Azir a dry west where the storms are weaker, but not its open
    # country): wind-sorted sand over the pale ground, scrub and boulders gone, truthberries and lee vines kept
    "azir_sand_flats": {"parent": "azir_scrubland", "weight": 14, "tint": (16, 12, 2),
                        "swap": {"azish_scrub": None, "azish_boulders": None}},
    # pass 191: Iri's sandstone tors (ours: Iri's inland is barely described past its warmth and gold): squat pale
    # sandstone tors two a chunk on dry upland, fingermoss and frillbloom on the rock, no goldgrass swathes or ponds
    "iri_sandstone_tors": {"parent": "iri_plains", "weight": 14, "tint": (12, 6, 2),
                           "swap": {"iri_boulders": "iri_boulders_tors", "goldgrass_swathes": None, "iri_ponds": None}},
    # pass 190: the northern highlands' boulder fells (ours: the border uplands between Jah Keved and Herdaz are barely
    # described): tuff boulders strewn thick over bare fell, knobweed and blackbane in their lee, no scrub or firemoss
    "northern_boulder_fells": {"parent": "northern_highlands", "weight": 14, "tint": (2, -6, -4),
                               "swap": {"north_boulders": "north_boulders_fells", "ridgebark_scrub": None, "firemoss": None}},
    # pass 189: the central highlands' vinebud downs (vinebuds are a canon Rosharan plant; open downs carpeted with them
    # are ours): vinebuds in every chunk, no
    # stumpweights or scalespray
    "central_vinebud_downs": {"parent": "central_highlands", "weight": 14, "tint": (-4, 8, -2),
                              "swap": {"vinebuds_sparse": "vinebuds_downs", "stumpweight_groves": None, "scalespray_trees": None}},
    # pass 188: Natanatan's ruin country (canon: the fallen Granite Kingdom's land is mostly uninhabited and overgrown,
    # TWoK 36; where its old towns crowd is ours): the old ruins five times as often among lone stormbent trees,
    # no dense stands
    "natanatan_ruin_country": {"parent": "natanatan", "weight": 14, "tint": (4, 0, -6),
                               "swap": {"natan_ruins": "natan_ruins_often", "stormbent_forest": None, "prickletac_tuff": None}},
    # pass 187: the Frostlands' lait country (canon: a lait is a sheltered pocket where plants and people can thrive out of
    # the storms, and the Frostlands hold a few, Defiance's among them, RoW; a stretch where they cluster is ours): lait
    # hollows several times as often, less snow and rime between them
    "frostlands_lait_country": {"parent": "frostlands", "weight": 12, "tint": (-6, 10, -4),
                                "swap": {"lait_hollows": "lait_hollows_often", "frost_snow": None, "rimefrost": None}},
    # pass 186: Jah Keved's estate country (canon: Veden lighteyes hold estates on the wealth of their lands and quarries,
    # House Davar's among them, TWoK 7; a stretch where the estates crowd together is ours): marble-walled estates every
    # few chunks among dense lavis fields, jella and snarlbrush cleared
    "jah_keved_estate_country": {"parent": "jah_keved", "weight": 14, "tint": (10, 6, 2),
                                 "swap": {"veden_estates": "veden_estates_often", "lavis_farms": "lavis_farms_dense",
                                          "jella_trees": None, "snarlbrush_thickets": None}},
    # pass 185: the Unclaimed Hills' windswept tops (canon: the Unclaimed Hills are rocky and wind-scoured, TWoK 2, and lie
    # open to the storms with no kingdom's walls; bare tops with only the hardiest plants are ours): no scrub, prickletac or
    # shalebark, knuckleworts and stonebiters gripping bare tuff
    "unclaimed_hills_windswept_tops": {"parent": "unclaimed_hills", "weight": 14, "ground": ("tuff", 0.7, 0.1, None), "tint": (-2, -8, 0),
                                       "swap": {"snarlbrush_scrub": None, "prickletac_tuff": None, "shalebark_sparse": None},
                                       "add": ["stonebiters_thick", "knuckleworts"]},
    # the Unclaimed Hills' brushlands (canon: rocky hills of retracting grass, spiny plants and scrub, TWoK 2; thick
    # brush is our guess, and prickletac is canon on the Plains next door, TWoK 17): snarlbrush scrub and prickletac in thickets
    "unclaimed_hills_brushland": {"parent": "unclaimed_hills", "weight": 30, "ground": ("tuff", 0.3, 0.2, None), "tint": (-8, 6, -6),
                                  "swap": {"snarlbrush_scrub": "snarlbrush_brush", "prickletac_tuff": "prickletac_tuff_thick", "stormlichen_sparse": None}},
    # the Frostlands' rime flats (canon: cold, barren land; the flats, the rime and frostleaf are our guess, and
    # the snow stays light: canon never mentions much): bare shale
    # crusted with rime, drifted snow, no frostleaf
    "frostlands_rime_flats": {"parent": "frostlands", "weight": 30, "ground": (f"{NS}:frostland_shale", 0.01, 0.1, None), "tint": (16, 18, 22),
                              "swap": {"frostleaf_stands": None, "frostleaf_litter": None, "frost_snow": "frost_snow_drifts",
                                       "rimefrost": "rimefrost_thick"}},
    # pass 93: the Frostlands' ice pans (ours; canon: the land is flat, unusually cold, its storms among the strongest):
    # storm water left in the flat hollows freezes into pans of ice; no frostleaf stands or crustspine, a little snow
    "frostlands_ice_pans": {"parent": "frostlands", "weight": 20, "tint": (8, 12, 18),
                            "swap": {"frostleaf_stands": None, "crustspine": None, "rockbuds_sparse": "rockbuds_off_ice"}},
    # pass 130: the Frostlands' frostleaf drifts (canon: Frostland plants shed leaves easily and the fallen leaves take
    # root, WoR 17 as read in frostlands.md): where the storms pile shed leaves, stands and litter four times as thick,
    # no crustspine or rime
    "frostlands_frostleaf_drifts": {"parent": "frostlands", "weight": 18, "tint": (-6, 4, -2),
                                    "swap": {"frostleaf_stands": "frostleaf_drift_beds", "frostleaf_litter": "frostleaf_litter_thick",
                                             "crustspine": None, "rimefrost": None}},
    # crustspine brakes (canon: crustspine seen on the Frostlands caravan route, WoR 15; brakes are our guess)
    "frostlands_crustspine_brakes": {"parent": "frostlands", "weight": 20, "ground": (f"{NS}:frostland_shale", 0.05, 0.25, None), "tint": (-4, -8, -12),
                                     "swap": {"crustspine": "crustspine_brakes", "frostleaf_stands": None}},
    # Natanatan's thickets (canon: desolate plains and overgrown forests, TWoK 58;
    # "stormbent" is our name): the stormbent
    # stands close up with thick undergrowth
    "natanatan_stormbent_thickets": {"parent": "natanatan", "weight": 30, "ground": ("tuff", 0.2, 0.25, None), "tint": (-14, 6, -10),
                                     "swap": {"stormbent_forest": "stormbent_thicket", "stormbent_undergrowth": "stormbent_undergrowth_thick",
                                              "prickletac_tuff": None}},
    # --- pass 2 (2026-12-21)
    # Shinovar's open meadows (canon: abundant grass that doesn't pull in, TWoK Interlude 4; open meadows
    # are our guess): grass and flowers, almost no trees
    "shinovar_meadows": {"parent": "shinovar", "weight": 30, "tint": (10, 14, -4),
                         "swap": {"shin_trees": None, "shin_forest": None, "shin_forest_ferns": None,
                                  "minecraft:flower_plains": "minecraft:flower_meadow"}},
    # Shin woodland (canon: Shin trees keep their leaves out in the wind, TWoK Interlude 4; where they gather
    # is our guess): stands of Shin trees out in the grass
    # pass 110: Shin sheepwalk downs (canon: Shinovar is grazing country, Szeth's father trained shepherds, Wind and
    # Truth; strawberries are a Shin treat, TWoK 48; open downs grazed short are ours): no trees, the tall grass cropped,
    # pastures every few chunks, wild strawberries thick in the short turf
    "shinovar_sheepwalk": {"parent": "shinovar", "weight": 20, "tint": (6, 16, -2),
                           "swap": {"shin_trees": None, "shin_forest": None, "shin_forest_ferns": None, "minecraft:patch_tall_grass_2": None,
                                    "wild_strawberries": "wild_strawberries_thick", "shin_pastures": "shin_pastures_downs"}},
    # pass 143: Shinovar's farm vales (canon: the Shin honour farmers above all others, TWoK Prologue/Interludes; vales of
    # farmstead after farmstead are ours): farmsteads in about one chunk in eight, the forest gone, a few lone trees
    "shinovar_farm_vales": {"parent": "shinovar", "weight": 16, "tint": (4, 12, -6),
                            "swap": {"shin_forest": None, "shin_forest_ferns": None, "shin_farmsteads": "shin_farmsteads_often"}},
    "shinovar_woodland": {"parent": "shinovar", "weight": 25, "tint": (-14, -6, -10), "swap": {"shin_trees": "shin_woods"}},
    # the Purelake's gnarled shallows (canon: gnarled trees stand in the shallows, roots gripping holes in the bed,
    # OB 92): gnarlroot trees close together
    # pass 91: the Purelake's open waters (canon: further in from the coast the lake is placid and empty, OB 92): no
    # gnarlroots, outcrops or stagm, only the bare bed with its furrows and drain holes, ribbonfrond and pebbles
    "purelake_open_waters": {"parent": "purelake", "weight": 25, "tint": (0, 0, 0),
                             "swap": {"gnarlroot_shallows": None, "lake_outcrops": None, "stagm_shallows": None}},
    # pass 129: the Purelake's village waters (canon: Purelakers live out on the lake in villages of low houses, OB 92):
    # villages twice as often, ribbonfrond and pebbles thick, no outcrops or gnarlroots
    "purelake_village_waters": {"parent": "purelake", "weight": 22, "tint": (-6, 8, -4),
                               "swap": {"ribbonfrond": "ribbonfrond_meadow", "lakebed_pebbles": "lakebed_pebbles_thick",
                                        "lake_outcrops": None, "gnarlroot_shallows": None,
                                        "purelake_villages": "purelake_villages_often"}},
    # pass 154: the Purelake's ridge waters (canon: rock breaks the surface more often near the shores, and stone ridges
    # with crevices give rafts shelter in a storm, holy grottos among them, TWoK Interlude 1; a stretch thick with them
    # is ours): outcrops in most chunks, grottos far more often, no stagm
    "purelake_ridge_waters": {"parent": "purelake", "weight": 16, "tint": (4, -2, -6),
                              "swap": {"lake_outcrops": "lake_outcrops_often", "purelake_grottos": "purelake_grottos_often",
                                       "stagm_shallows": None}},
    "purelake_gnarled_shallows": {"parent": "purelake", "weight": 30, "tint": (-10, 4, -12),
                                  "swap": {"gnarlroot_shallows": "gnarlroot_stands"}},
    # Iri's goldgrass prairie (goldgrass is our Iriali plant, after their golden hair): wide swathes, no ponds
    "iri_goldgrass_prairie": {"parent": "iri_plains", "weight": 30, "tint": (16, 10, -10),
                              "swap": {"goldgrass_swathes": "goldgrass_prairie", "iri_ponds": None}, "add": ["spoolworts"]},
    # Iri's dripgrass fens (Stormlight RPG sourcebook: Lake Iri, on the Rira border, is harvested for
    # dripgrass; fens across Iri's plains are our guess): pond after pond
    # pass 102: Iri's frill gardens (frillbloom and fingermoss are canon Rosharan plants, TWoK 49 and 57; gardens of them
    # in Iri are ours, for a warm land): no goldgrass, frillbloom fans and fingermoss thick on pale stone
    "iri_frill_gardens": {"parent": "iri_plains", "weight": 20, "tint": (10, -2, 8),
                          "swap": {"goldgrass_swathes": None, "fingermoss": "fingermoss_thick", "frillbloom": "frillbloom_thick"}},
    # pass 135: Iri's hasper pools (canon: haspers are two-shelled creatures eaten steamed, TWoK; Iri as a warm, wet
    # land is our reading): rain pools in most chunks ringed with hasper clusters, no goldgrass swathes or frillbloom
    "iri_hasper_pools": {"parent": "iri_plains", "weight": 16, "tint": (-10, 4, 6),
                         "swap": {"iri_ponds": "iri_ponds_often", "hasper_clusters": "hasper_clusters_thick",
                                  "goldgrass_swathes": None, "frillbloom": None}},
    "iri_dripgrass_fens": {"parent": "iri_plains", "weight": 20, "tint": (-16, 0, 8), "swap": {"iri_ponds": "iri_fens"}},
    # Marat's grain sea (the grain and the steppe are both our guesses: canon says little of Marat): grain field after grain field
    "marat_grain_sea": {"parent": "marat_steppe", "weight": 30, "tint": (14, 10, -6), "swap": {"grain_fields": "grain_sea"}},
    # Marat's tor fields (our guess): bare tuff tors on short brushgrass, no grain
    # pass 103: Marat's brush flats (ours; canon says little of Marat): open brushgrass country, no tors, only a few
    # patches of grain for the discs, trampled earth between
    "marat_brush_flats": {"parent": "marat_steppe", "weight": 20, "tint": (6, 12, -8),
                          "swap": {"brushgrass_swathes": "brushgrass_sea", "marat_tors": None, "grain_fields": "grain_fields_sparse"}},
    # pass 133: Marat's crem pans (ours; canon: highstorm rainwater carries crem, which settles and hardens where the
    # water stands): broad shallow hollows where the storm water dries off and leaves crem over clay; no grain or tors,
    # brushgrass only at the edges
    "marat_crem_pans": {"parent": "marat_steppe", "weight": 16, "tint": (10, 6, 4),
                        "swap": {"grain_fields": None, "marat_tors": None, "brushgrass_swathes": None}, "add": ["crem_drifts_marat", "cremworts"]},
    "marat_tor_fields": {"parent": "marat_steppe", "weight": 20, "ground": ("tuff", 0.3, 0.1, None), "tint": (-12, -10, -6),
                         "swap": {"marat_tors": "marat_tor_clusters", "grain_fields": None}, "add": ["tufthorns"]},
    # Thaylen mastwood forest (mastwood is ours, for the Thaylen shipwrights; Thaylenah's woods are our guess)
    "thaylen_mastwood_forest": {"parent": "thaylen_highlands", "weight": 30, "tint": (-14, -4, -10),
                                "swap": {"mastwood_groves": "mastwood_forest"}, "add": ["lanternworts"]},
    # Jah Keved's jella woods (canon: jella is native to Jah Keved and grows densely on basin slopes
    # sheltered from the storms): jella closed up
    "jah_keved_jella_woods": {"parent": "jah_keved", "weight": 30, "tint": (-12, 4, -12), "swap": {"jella_trees": "jella_woods"}, "add": ["shellcoils"]},
    # Azir's brittle flats (canon: brittles, flat stone-like plants with creeping stems, Edgedancer 11, seen in
    # Tashikk; their spread into Azir is our guess): brittles over the scrub, few truthberries
    "azir_brittle_flats": {"parent": "azir_scrubland", "weight": 25, "ground": (f"{NS}:azish_stone", 0.05, 0.2, None), "tint": (10, 6, 6),
                           "swap": {"truthberries": None}, "add": ["brittles"]},
    # --- pass 3 (2026-12-21): the west and the isles
    # Herdaz's boulder fields (our guess: canon says little of Herdaz's land): granite boulders thick on
    # bare rock, no farms
    "herdaz_boulder_fields": {"parent": "herdaz_crags", "weight": 25, "ground": ("granite", 0.15, 0.1, None), "tint": (-6, -8, -6),
                              "swap": {"granite_boulders": "herdaz_field_boulders", "lavis_farms": None, "lavis_clusters": None},
                              "add": ["crestworts"]},
    # Herdaz's lavis terraces (lavis is a common, hard-worked grain crop, canon; Herdazian farms are our guess): farm after farm
    # pass 101: Herdaz's broken fields (canon: Herdaz is farm country, overrun by the Alethi and later the Fused, RoW 1;
    # the look is ours): farms gone, steadings in ruins close together, feral lavis thick where the fields were
    "herdaz_broken_fields": {"parent": "herdaz_crags", "weight": 20, "tint": (8, -2, -6),
                             "swap": {"lavis_farms": None, "herdaz_ruins": "herdaz_ruins_thick", "lavis_clusters": "lavis_clusters_wild"},
                             "add": ["spearworts"]},
    # pass 136: Herdaz's moss crags (ours; canon: Herdaz is rocky, crag-cut country, and moss grows thick where the
    # storm water runs off the rock): bare granite tops furred with moss in every chunk, rockbuds in the cracks, no farms
    "herdaz_moss_crags": {"parent": "herdaz_crags", "weight": 16, "tint": (-10, 6, -8),
                          "swap": {"granite_moss": "granite_moss_thick", "lavis_farms": None, "lavis_clusters": None}},
    "herdaz_lavis_terraces": {"parent": "herdaz_crags", "weight": 20, "tint": (10, 8, -6), "swap": {"lavis_farms": "lavis_farms_dense"}},
    # Steen's breachtree woods (breachtree is canon, a cotton plant; in Steen it is our choice): the squat breachtrees close together
    "steen_breachtree_woods": {"parent": "steen_coast", "weight": 25, "tint": (-12, -2, -8), "swap": {"breachtree_scattered": "breachtree_woods"}},
    # Steen's winterwort downs (our guess): open, no trees, winterwort and fourleaf thick
    # pass 106: Steen's longroot flats (canon: longroot grows in rock cracks where stormwater pools, TWoK 37; a
    # stretch of chalk cut by many such cracks is ours): cracks every few blocks, no breachtrees, more fourleaf
    "steen_longroot_flats": {"parent": "steen_coast", "weight": 18, "tint": (-4, 6, 4),
                             "swap": {"stormwater_cracks": "stormwater_cracks_dense", "breachtree_scattered": None, "fourleaf": "fourleaf_thick"},
                             "add": ["rollpads"]},
    # pass 139: Steen's town country (ours; canon: Steen sits beside Shinovar on the far western coast, where the storms
    # are weakest, so it can afford open towns): towns several times as often, breachtrees thinned to none, fourleaf
    # kept for the fields
    "steen_town_country": {"parent": "steen_coast", "weight": 16, "tint": (6, 4, 0),
                           "swap": {"steen_towns": "steen_towns_often", "breachtree_scattered": None}, "add": ["foldbells"]},
    "steen_winterwort_downs": {"parent": "steen_coast", "weight": 20, "tint": (8, 10, -2),
                               "swap": {"breachtree_scattered": None, "winterwort": "winterwort_thick", "fourleaf": "fourleaf_thick"}},
    # pass 107: Horneater vent fields (canon: in Kaladin's storm vision Unkalaki villages cluster near vents giving off
    # steam or lava, TWoK 46; vents out on the foothills, away from the lakes, are ours): clusters of glowing vents in
    # scorched tuff, the snow melted round them
    "horneater_vent_fields": {"parent": "horneater_foothills", "weight": 18, "tint": (6, -2, -6), "add": ["foothill_vents"]},
    # the Horneater foothills' snowfields (canon: away from the warm crater lakes the slopes are freezing, with ice
    # fields): drifted snow over the slate, no boulders
    # pass 149: Horneater hamlet slopes (canon: Unkalaki villages cluster round vents and warm pools, TWoK 46; hamlets
    # down on the lower slopes are ours): small warm pools every few chunks, an Unkalaki hamlet round each, few boulders, slate underfoot
    "horneater_hamlet_slopes": {"parent": "horneater_foothills", "weight": 16, "tint": (4, 2, -4),
                                "swap": {"slate_boulders": None}, "add": ["hamlet_pools", "unkalaki_towns_foothills"]},
    "horneater_snowfields": {"parent": "horneater_foothills", "weight": 25, "tint": (8, 10, 14), "swap": {"slate_boulders": None},
                             "add": ["frost_snow_drifts"]},
    # Reshi tidecup flats (tidecups are ours): low greatshell backs covered in tidecups, few frondtrees
    # pass 98: the Reshi frond jungle (canon: the Reshi Isles are warm and tropical; the jungle is ours): squat frondtrees
    # close together, vines in tangles, mossy shell between them
    "reshi_frond_jungle": {"parent": "reshi_isles", "weight": 20, "tint": (-10, 12, -8),
                           "swap": {"frondtrees": "frondtrees_jungle", "vinebuds_sparse": "vinebuds_tangle"}},
    "reshi_tidecup_flats": {"parent": "reshi_isles", "weight": 25, "tint": (6, 8, -4), "swap": {"tidecups": "tidecups_thick", "frondtrees": None}},
    # Babatharnam's hinge thickets (canon: Babatharnam's trees lie down on hinges for a highstorm; "hingetree" and the
    # thickets are ours)
    # --- pass 50 (2026-12-22): second variants for parents that had one
    # the Unclaimed Hills' rockbud slopes (canon, TWoK 2: the hills are covered in rockbuds with their vines out,
    # pulling in at a touch): rockbuds thick, little scrub
    # pass 119: the Unclaimed Hills' granite ruins (canon: the hills were once part of Natanatan, the Granite Kingdom, and
    # are now nearly empty, TWoK 28 and the map of Roshar): Natanatan's toppled granite ruins left standing in the grass,
    # little scrub
    "unclaimed_granite_ruins": {"parent": "unclaimed_hills", "weight": 18, "tint": (2, -2, 4),
                                "swap": {"snarlbrush_scrub": None}, "add": ["natan_ruins_unclaimed"]},
    # pass 147: the Unclaimed Hills' boulder downs (canon: the hills are rocky, TWoK 2; downs strewn with grey boulders,
    # shalebark crusting their lee sides, are ours): three boulders a chunk, no scrub
    "unclaimed_boulder_downs": {"parent": "unclaimed_hills", "weight": 16, "tint": (-4, 2, 2),
                                "swap": {"boulders": "unclaimed_boulders", "snarlbrush_scrub": None,
                                         "shalebark_sparse": "shalebark_downs"}},
    "unclaimed_hills_rockbud_slopes": {"parent": "unclaimed_hills", "weight": 25, "tint": (4, 10, -2),
                                       "swap": {"rockbuds_sparse": "rockbuds_field", "snarlbrush_scrub": None}},
    # Babatharnam's vine tangles (canon: a hot, wet jungle land, TWoK 46; the tangles are ours): vinebuds everywhere
    # over mud, the hinge trees few
    "babatharnam_vine_tangles": {"parent": "babatharnam_jungle", "weight": 22, "tint": (-14, 8, -10),
                                 "swap": {"vinebuds": "vinebuds_tangle", "hinge_trees": "hinge_trees_few"}},
    # the Reshi isles' shell ridges (canon: the isles are the backs of living greatshells, WoR; the ridges of bare shell
    # are ours): carapace spines close set, no frondtrees
    # pass 150: Reshi village isles (canon: the Reshi live on the isles, some of which are living greatshells, WoR;
    # the isles crowded with villages are ours): a Reshi village about every ten chunks, the frond trees thinned round them
    "reshi_village_isles": {"parent": "reshi_isles", "weight": 16, "tint": (4, 4, -6),
                            "swap": {"reshi_villages": "reshi_villages_isles", "frondtrees": None}},
    "reshi_shell_ridges": {"parent": "reshi_isles", "weight": 22, "tint": (10, 6, 0),
                           "swap": {"carapace_spines": "carapace_spines_thick", "frondtrees": None}, "add": ["shellcaps"]},
    # --- pass 51 (2026-12-22): second variants for the last parents with one
    # gnarled banks on the Purelake's shores (gnarlroots at the water are ours, see purelake.md): gnarlroots close set
    "purelake_gnarl_banks": {"parent": "purelake_shores", "weight": 22, "tint": (-4, 2, -8),
                             "swap": {"gnarlroot_shore": "gnarlroot_banks", "stagm_shore": None}},
    # Kharbranth's shalebark terraces (canon: shalebark grows in shelves like stacked plates, TWoK 3): shalebark thick,
    # no bellblooms
    "kharbranth_shalebark_terraces": {"parent": "kharbranth_cliffs", "weight": 22, "tint": (-6, 6, 2),
                                      "swap": {"kharbranth_boulders": "kharbranth_boulders_thick", "shalebark_wilds": "shalebark_clusters",
                                               "bellblooms": "shalebark_terraces"}},
    # the Reshi coast's frond groves (frondtrees are ours, Reshi Sea storm trees): frondtrees in groves, few tidecups
    "reshi_coast_frond_groves": {"parent": "reshi_coast", "weight": 22, "tint": (-10, 8, -6),
                                 "swap": {"frondtrees_coast": "frondtrees_coast_groves", "tidecups": None}},
    # the Uncharted isles' spirebud thickets (spirebuds are ours): pale spirebuds close set, no ochre
    # pass 121: the Uncharted isles' rock pools (ours: canon says nothing of these isles): bare sea rock pocked with pools
    # the storms refill, barnaclebuds clamped all over it, no spirebuds
    "uncharted_rock_pools": {"parent": "uncharted_isles", "weight": 18, "tint": (-6, 4, 10),
                             "swap": {"spirebud_colonies": None, "spirebud_ochre": None, "barnaclebuds": "barnaclebuds_thick"},
                             "add": ["uncharted_tide_pools"]},
    # pass 160: the Uncharted isles' vine isles (ours: canon says nothing of these isles): low isles smothered in vinebuds
    # and rockbuds where the sea spray keeps them wet, no ochre spirebuds
    "uncharted_vine_isles": {"parent": "uncharted_isles", "weight": 16, "tint": (-10, 10, -2),
                             "swap": {"vinebuds": "vinebuds_tangle", "rockbuds_field": "rockbuds_glade", "spirebud_ochre": None}},
    "uncharted_spirebud_thickets": {"parent": "uncharted_isles", "weight": 22, "tint": (8, 8, 10),
                                    "swap": {"spirebud_colonies": "spirebud_thickets", "spirebud_ochre": None}},
    # Urithiru's snowy shoulders (canon: the tower stands high in cold mountains, WoR): deep snow, rockbuds sparse
    "urithiru_snow_shoulders": {"parent": "urithiru_foothills", "weight": 20, "tint": (10, 10, 14),
                                "swap": {"frost_snow": "deep_snow"}},
    # pass 126: Urithiru's glacier tongues (canon: Urithiru stands among ice-capped peaks where it is always cold, WoR;
    # the tongues are ours): tongues of packed ice spill down the foothills over bare rock, no scree, lichen or leetails
    # pass 159: Urithiru's rimeknot fells (rimeknot is ours, the peaks' storm plant, pass 82): wind-bared fells below
    # the snowline where rimeknots creep down from the peaks, no snow or lichen
    "urithiru_rimeknot_fells": {"parent": "urithiru_foothills", "weight": 16, "tint": (2, -2, 10),
                                "swap": {"frost_snow": None, "stormlichen": None}, "add": ["rimeknots"]},
    "urithiru_glacier_tongues": {"parent": "urithiru_foothills", "weight": 18, "tint": (12, 14, 20),
                                 "swap": {"scree_stones": None, "scree_gravel": None, "stormlichen": None, "leetails": None}},
    # pass 111: Babatharnam's snail bogs (canon: Babatharnam's snails are very tasty, TWoK 46; bogs where they breed are
    # ours): standing pools in the mud, snails in every chunk, few hinge trees
    "babatharnam_snail_bogs": {"parent": "babatharnam_jungle", "weight": 18, "tint": (-6, 2, -14),
                               "swap": {"babath_snails": "babath_snails_thick", "hinge_trees": "hinge_trees_few"}, "add": ["babath_bog_pools"]},
    # pass 146: Babatharnam's open glades (ours: clearings in the jungle where no hinge tree has taken root, the lush
    # stonegrass and rockbuds left to fill them)
    "babatharnam_open_glades": {"parent": "babatharnam_jungle", "weight": 16, "tint": (-2, 14, -8),
                                "swap": {"hinge_trees": None, "rockbuds_field": "rockbuds_glade"}},
    "babatharnam_hinge_thickets": {"parent": "babatharnam_jungle", "weight": 30, "tint": (-10, 4, -8), "swap": {"hinge_trees": "hinge_thickets"}},
    # Aimia's spire fields (the dark spires are our guess for scoured Aimia): spire after spire on the crem
    # pass 108: Aimia's frozen scour (canon: once the invaders broke the fabrials that kept Aimia alive, harsh storms and
    # cold came back, Coppermind: Scouring of Aimia; where it bites hardest is ours): wind-stripped dark rock, little crem,
    # ice in the hollows and rime on every face, no shells left
    "aimia_frozen_scour": {"parent": "aimia", "weight": 18, "tint": (10, 12, 18),
                           "swap": {"crem_drifts_thick": "crem_drifts", "greatshell_remains": None}, "add": ["aimia_rime", "rimebulbs"]},
    # pass 148: Aimia's fabrial wastes (canon: the Aimians' fabrials kept their land green and mild until the Scouring
    # broke them, Coppermind: Scouring of Aimia; a stretch thick with the broken devices is ours): a broken fabrial every
    # few chunks, each with its green ring, the crem thinner, no shells
    "aimia_fabrial_wastes": {"parent": "aimia", "weight": 16, "tint": (-4, 10, 6),
                             "swap": {"broken_fabrials": "broken_fabrials_often", "crem_drifts_thick": "crem_drifts",
                                      "greatshell_remains": None}},
    "aimia_spire_fields": {"parent": "aimia", "weight": 25, "tint": (-8, -8, -4), "swap": {"dark_spires": "dark_spire_fields"}},
    # --- pass 4 (2026-12-21): the rest of the mainland
    # central highlands' stumpweight groves (stumpweight is canon; groves here ours): stumpweights close, no scalespray
    "central_stumpweight_groves": {"parent": "central_highlands", "weight": 25, "tint": (-10, 2, -8),
                                   "swap": {"stumpweight_groves": "stumpweight_thick", "scalespray_trees": None, "stormlichen_sparse": None}},
    # pass 118: Tu Fallia's nomad steppe (canon: Tu Fallia's nomads, Oathbringer 106; open grazed upland where they camp
    # is ours): bare andesite steppe, no stumpweights, dendroliths or scalespray, a nomad camp every few dozen chunks
    "central_nomad_steppe": {"parent": "central_highlands", "weight": 18, "tint": (8, 6, 0),
                             "swap": {"stumpweight_groves": None, "dendroliths": None, "scalespray_trees": None},
                             "add": ["nomad_camps_tufallia"]},
    # pass 151: central highlands' scalespray stands (scalespray is canon in the highlands; stands of it are ours): squat
    # scalespray four a chunk, no stumpweights, the fruit easy to find
    "central_scalespray_stands": {"parent": "central_highlands", "weight": 16, "tint": (-2, 6, 4),
                                  "swap": {"scalespray_trees": "scalespray_stands", "stumpweight_groves": None}},
    # central highlands' dendrolith fields (dendrolith is canon; fields ours)
    "central_dendrolith_fields": {"parent": "central_highlands", "weight": 20, "tint": (6, 4, 8),
                                  "swap": {"dendroliths": "dendrolith_fields", "stumpweight_groves": None}},
    # northern highlands' ridgebark scrub (ridgebark is canon; scrub country ours)
    "northern_ridgebark_scrub": {"parent": "northern_highlands", "weight": 25, "tint": (-6, -4, -8),
                                 "swap": {"ridgebark_scrub": "ridgebark_thick", "blackbane": None}},
    # pass 120: the northern highlands' herb hollows (canon: knobweed sap cleans wounds and blackbane is a poison, both
    # known to surgeons, TWoK; a sheltered upland thick with both is ours): knobweed in every lee, blackbane common,
    # no ridgebark scrub
    "northern_herb_hollows": {"parent": "northern_highlands", "weight": 18, "tint": (-4, 10, 0),
                              "swap": {"knobweed_lee": "knobweed_lee_thick", "blackbane": "blackbane_thick", "ridgebark_scrub": None, "firemoss": None, "stormlichen": None}},
    # pass 152: the northern highlands' lichen moors (stormlichen is ours, pass 62): high open moor where stormlichen
    # crusts every rock, no scrub or boulders to break the wind
    "northern_lichen_moors": {"parent": "northern_highlands", "weight": 16, "tint": (6, 6, 10),
                              "swap": {"stormlichen": "stormlichen_moors", "ridgebark_scrub": None, "north_boulders": None}},
    # northern highlands' firemoss flats (firemoss is canon; flats ours): firemoss thick on bare rock, no boulders
    "northern_firemoss_flats": {"parent": "northern_highlands", "weight": 20, "tint": (14, 4, -6),
                                "swap": {"firemoss": "firemoss_thick", "north_boulders": None, "stormlichen": None}},
    # Emul's redrock badlands (our guess): boulders and drain cracks, no scrub
    "emul_redrock_badlands": {"parent": "emul_rocklands", "weight": 25, "tint": (12, 0, -6),
                              "swap": {"redrock_boulders": "redrock_boulders_thick", "azish_scrub": None}},
    # Makabak dropdead stands (drop-deads are canon in Tashikk, a Makabaki land (Edgedancer 1); they grow in small patches,
    # each plant apart: a small loose patch in every chunk, never a thicket; the stands are ours), little scrub
    # pass 112: Makabak rockbud farmland (canon: round Yeddaw the Tashikki farm rockbuds on the flat, Edgedancer; walled
    # rockbud fields out on the open plain are ours): low sandstone walls round rows of rockbuds, little scrub, no drop-deads
    "makabak_rockbud_farmland": {"parent": "makabak_plains", "weight": 18, "tint": (10, 4, -6),
                                 "swap": {"dropdeads": None, "azish_scrub": None}, "add": ["rockbud_farms_makabak"]},
    "makabak_dropdead_stands": {"parent": "makabak_plains", "weight": 25, "tint": (-8, -6, -4),
                                "swap": {"dropdeads": "dropdeads_thick", "brushgrass_swathes": None}},
    # the Storm Barrens' pillar fields (our guess: the land nearest the Origin, scoured to bare pillars)
    "storm_barrens_pillar_fields": {"parent": "storm_barrens", "weight": 25, "tint": (-6, -6, -2),
                                    "swap": {"storm_pillars": "storm_pillars_thick", "stonebiters": None}, "add": ["knuckleworts"]},
    # Purelake shores' stagm beds (stagm is canon, a brownish tuber that grows in puddles (TWOK 54); the Purelake placement
    # and the beds are ours; the lake is shallow, so it fits)
    # pass 115: Purelake wading flats (canon: the Purelake is a vast, warm sheet of water rarely deeper than a man's waist,
    # TWoK Interlude 2; shore flats where it seeps out in pools are ours): pale clay flats pocked with warm pools, stagm in
    # the wet, no gnarlroots
    "purelake_wading_flats": {"parent": "purelake_shores", "weight": 20, "tint": (6, 10, 12),
                              "swap": {"gnarlroot_shore": None, "stagm_shore": "stagm_beds"}, "add": ["purelake_shore_pools"]},
    # pass 157: the Purelake's rock shore (canon: rock breaks the surface more often near the shores, TWoK Interlude 1;
    # a shore strewn with boulders, haspers on them, is ours): lake boulders in most chunks, haspers thick, no stagm
    "purelake_rock_shore": {"parent": "purelake_shores", "weight": 16, "tint": (2, -2, 4),
                            "swap": {"lake_boulders": "lake_boulders_thick", "hasper_clusters": "hasper_clusters_thick",
                                     "stagm_shore": None}},
    "purelake_stagm_beds": {"parent": "purelake_shores", "weight": 25, "tint": (-6, 8, -6),
                            "swap": {"stagm_shore": "stagm_beds", "gnarlroot_shore": None}},
    # --- pass 5 (2026-12-21): biomes that had no variants yet, and second ones for Jah Keved
    # Rira's lily fens (canon names Rira's "sunken forests", OB 66; the fens are ours): the flooded hollows, lily pads
    # thick, no sinkwood on the dry ground (more hollows made a closed canopy: more tall trees, which we avoid)
    # pass 89: Rira's lavis fields (canon: Rira farms, fishes and mines; the fields' place and look are ours): the hollows
    # drained, no sinkwood on the dry ground, lavis fields walled in cobble as in Alethkar's farm country
    "rira_lavis_fields": {"parent": "rira_woods", "weight": 20, "tint": (8, 6, -6),
                          "swap": {"sinkwood_dry": None, "sunken_groves": None}, "add": ["lavis_farms_rira"]},
    # pass 113: Rira's ore hills (canon: Rira farms, fishes and mines, with mountains in the north-east, Fandom/Coppermind:
    # Rira; ore showing at the surface is ours): dry stony ground, the hollows gone, copper and iron seams in tuff breaking
    # the surface, rockbuds and vinebuds only
    "rira_ore_hills": {"parent": "rira_woods", "weight": 18, "tint": (6, -2, -8),
                       "swap": {"sunken_groves": None, "sinkwood_dry": None, "minecraft:patch_waterlily": None}, "add": ["rira_ore_seams", "rira_tuff_tors"]},
    # pass 140: Rira's mine country (canon: Rira farms, fishes and mines, Fandom/Coppermind: Rira; a belt of mine
    # heads close together is ours): mine heads in one chunk in six (not tied to the mining district), spoil-grey gravel, the hollows and lilies gone
    "rira_mine_country": {"parent": "rira_woods", "weight": 16, "tint": (0, -6, -4),
                          "swap": {"rira_mines": "rira_mines_often", "sunken_groves": None, "minecraft:patch_waterlily": None},
                          "add": ["gritworts"]},
    "rira_lily_fens": {"parent": "rira_woods", "weight": 25, "tint": (-8, 6, -4),
                       "swap": {"sinkwood_dry": None, "minecraft:patch_waterlily": "lilies_thick"}},
    # the Kharbranth coast's bellbloom ledges (bellblooms are ours, named for the City of Bells): bellblooms and garden
    # shalebark thick in the boulders' lee
    # pass 105: Kharbranth's laits (canon: laits are places sheltered from the storms by rock, thick with life, and
    # Kharbranth itself sits in one, TWoK 3; these smaller ones on its coast are ours): sheltered hollows in the
    # andesite, full of shalebark fans, bellblooms and stonegrass, a stone hut in some
    "kharbranth_laits": {"parent": "kharbranth_cliffs", "weight": 20, "tint": (-8, 8, -2), "add": ["kharbranth_lait_hollows"]},
    # pass 153: Kharbranth's hasper crags (canon: haspers are shellfish that cling to rock and open in the rain; crags
    # crusted with them on this wet coast are ours): broken andesite crags, haspers thick on every face, few bellblooms;
    # no ships
    "kharbranth_hasper_crags": {"parent": "kharbranth_cliffs", "weight": 16, "tint": (-2, -2, 8),
                                "swap": {"hasper_clusters": "hasper_clusters_thick", "kharbranth_boulders": "kharbranth_boulders_thick",
                                         "bellblooms": None}},
    "kharbranth_bellbloom_ledges": {"parent": "kharbranth_cliffs", "weight": 25, "tint": (4, 4, 10),
                                    "swap": {"bellblooms": "bellblooms_thick", "vinebuds_sparse": None}},
    # the Reshi coast's tidecup strand (tidecups ours): tidecups thick, no frondtrees
    # pass 117: the Reshi coast's carapace strand (canon: the Reshi Isles are the backs of living greatshells, WoR; their
    # shed carapace washing up on the mainland is ours): spines of old carapace along a sandy strand, no trees
    "reshi_coast_carapace_strand": {"parent": "reshi_coast", "weight": 18, "tint": (10, 6, 0),
                                    "swap": {"frondtrees_coast": None}, "add": ["carapace_spines_strand"]},
    # pass 142: the Reshi coast's fishing hamlets (canon: the Reshi are an island people of the Reshi Sea, WoR; their
    # hamlets on the facing mainland shore are ours): Reshi villages in about one chunk in six, frondtrees kept few,
    # tidecups and haspers by the water, sand worn bare around the houses
    "reshi_coast_fishing_hamlets": {"parent": "reshi_coast", "weight": 16, "tint": (4, 6, 2),
                                    "swap": {"frondtrees_coast": None}, "add": ["reshi_villages_coast"]},
    "reshi_coast_tidecup_strand": {"parent": "reshi_coast", "weight": 25, "tint": (8, 8, -2),
                                   "swap": {"tidecups": "tidecups_thick", "frondtrees_coast": None}},
    # the Misted foothills' open slopes (canon: the Misted Mountains wall Shinovar off; slopes ours): grass and soil
    # pockets, no trees, more mossy boulders
    # pass 90: the Misted foothills' mist dells (ours, from the range's name): damp hollows where the mist lies, mistcups
    # thick, rockbuds in fields, moss on the rock, no Shin trees
    "misted_mist_dells": {"parent": "misted_foothills", "weight": 20, "tint": (-6, 2, 8),
                          "swap": {"mistcups": "mistcups_dells", "rockbuds_sparse": "rockbuds_field", "misted_trees": None}},
    # pass 124: the Misted foothills' runoff rills (canon: the Misted Mountains break the highstorms, which drop their
    # rain on the eastern slopes, Fandom: Shinovar/Misted Mountains; the rills are ours): stony slopes cut by dry runoff
    # rills three to a chunk, mossy boulders kept, no trees
    "misted_runoff_rills": {"parent": "misted_foothills", "weight": 18, "tint": (-2, -4, 6),
                            "swap": {"misted_trees": None, "minecraft:patch_grass_plain": None}, "add": ["misted_rills"]},
    # pass 158: the Misted foothills' border watch (canon: Shin archers shoot at anyone who comes near the border, Wind
    # and Truth 19-20; watch posts along the whole border, not only its northern end, are ours): a timber watch post about
    # every sixteen chunks on the side facing Shinovar, the slopes kept clear of trees
    "misted_border_watch": {"parent": "misted_foothills", "weight": 16, "tint": (4, 2, -4),
                            "swap": {"shin_watch_posts": "shin_watch_posts_border", "misted_trees": None}},
    "misted_open_slopes": {"parent": "misted_foothills", "weight": 25, "tint": (6, 10, 0),
                           "swap": {"misted_trees": None, "soil_pockets": "soil_pockets_thick", "mossy_boulders": "mossy_boulders_thick"},
                           "add": ["dewspires"]},
    # the Uncharted isles' ochre reefs (canon: no one has sailed into the Origin and come back, TWoK 12; legends tell of
    # an inhabited island out there, the Uvara; the reefs are ours): ochre spirebuds thick,
    # few of the pale ones
    "uncharted_ochre_reefs": {"parent": "uncharted_isles", "weight": 30, "tint": (12, 4, -6),
                              "swap": {"spirebud_colonies": None, "spirebud_ochre": "spirebud_ochre_thick"}},
    # Urithiru's foothills scree (canon: the tower stands high in the mountains of Ur; the scree is ours): mostly bare
    # rock and rockbuds, snow only in patches
    "urithiru_scree": {"parent": "urithiru_foothills", "weight": 25, "tint": (4, 0, 6),
                       "swap": {"frost_snow": "frost_snow_patches", "rockbuds_sparse": "rockbuds_scree",
                                "scree_gravel": "scree_gravel_thick", "scree_stones": "scree_stones_thick"},
                       "add": ["crookstems"]},
    # pass 95: Jah Keved's vine highlands (canon: Veden highlands are often overgrown with vines; Coppermind: Jah Keved):
    # vinebuds in tangles over mossy rock, markels with their snarlbrush, no jella, fields or emberblooms
    "jah_keved_vine_highlands": {"parent": "jah_keved", "weight": 20, "tint": (-6, 10, -8),
                                 "swap": {"vinebuds": "vinebuds_tangle", "jella_trees": None, "lavis_farms": None, "emberblooms": None}},
    # Jah Keved's emberbloom meadows (emberblooms ours, see jahkeved.md): open, emberblooms and valaplumes thick
    # pass 132: Jah Keved's quarry hills (canon: the Davar estate's wealth came from its marble quarries, TWoK; that
    # quarries cluster in hills of good stone is ours): quarries in most chunks, quarried stone strewn about, no jella,
    # markels or farms
    "jah_keved_quarry_hills": {"parent": "jah_keved", "weight": 16, "tint": (6, 4, 6),
                               "swap": {"davar_quarries": "davar_quarries_often", "veden_quarry_stone": "veden_quarry_stone_thick",
                                        "jella_trees": None, "markel_trees_common": None, "snarlbrush_thickets": None,
                                        "lavis_farms": None}, "add": ["dustplumes"]},
    "jah_keved_emberbloom_meadows": {"parent": "jah_keved", "weight": 20, "tint": (12, 2, -6),
                                     "swap": {"emberblooms": "emberblooms_thick", "jella_trees": None, "markel_trees_common": None}},
    # --- pass 6 (2026-12-21): second variants for the biomes that had one
    # Aimia's shell graveyards (canon: Aimia was Scoured, likely in the fighting over its gemhearted lanceryn, now extinct;
    # their bones here are our guess): bleached remains and
    # shards close together, no spires
    "aimia_shell_graveyard": {"parent": "aimia", "weight": 20, "tint": (8, 6, 2),
                              "swap": {"greatshell_remains": "greatshell_graveyard", "shell_shards": "shell_shards_thick", "dark_spires": None},
                              "add": ["plateleaves"]},
    # Azir's truthberry scrub (truthberries canon, TWoK 42: legend says eating them makes one speak only truth, and their
    # burnt stalks give an intoxicating smoke; thick here is ours)
    # pass 92: Azir's wind pavement (ours; canon has the storms weaken westward, so this is the wind, not the storm):
    # pale rock swept bare, no scrub or truthberries, boulders thick with stonefists and lee vines in their lee
    "azir_wind_pavement": {"parent": "azir_scrubland", "weight": 20, "tint": (14, 10, 4),
                           "swap": {"azish_scrub": None, "truthberries": None, "azish_boulders": "azish_boulders_thick"},
                           "add": ["stonefists"]},
    # pass 134: Azir's walled farms (canon: lavis is Roshar's common grain, and Azir is a land of officials and records,
    # where the storms are weaker in the west; walled plots of lavis between the cities are ours): lavis farms in most
    # chunks behind walls of Azish stone, scrub thinned, no truthberries
    "azir_walled_farms": {"parent": "azir_scrubland", "weight": 16, "tint": (4, 10, -2),
                          "swap": {"truthberries": None, "azish_scrub": None}, "add": ["lavis_farms_azir"]},
    "azir_truthberry_scrub": {"parent": "azir_scrubland", "weight": 20, "tint": (-6, 6, -4),
                              "swap": {"truthberries": "truthberries_thick", "azish_scrub": "azish_scrub_thick"}},
    # Emul's runoff flats (after Sesemalex Dar's troughs and drainage cracks, canon TWoK 55; the flats are ours): drain
    # cracks close together, little scrub
    # pass 114: Emul's war marches (canon: Emul and Tukar have fought for years over Sesemalex Dar, Tukar's soldiers led
    # by the god-priest Tezim, TWoK 46 and 55; camps on the open plain and their colours are ours): Tukari army camps of
    # sand-coloured tents round an orange pavilion, scrub trampled away
    "emul_war_marches": {"parent": "emul_rocklands", "weight": 16, "tint": (8, 0, -8),
                         "swap": {"azish_scrub": None}, "add": ["tukari_war_camps", "pikeleaves"]},
    # pass 144: Emul's rustcup fields (rustcups are ours, Emul's red-rock storm plant, pass 2): wide fields of the cups
    # where the red rock holds a little soil, no scrub, boulders few
    "emul_rustcup_fields": {"parent": "emul_rocklands", "weight": 16, "tint": (14, 4, -4),
                            "swap": {"rustcups": "rustcups_thick", "azish_scrub": None, "redrock_boulders": None}},
    "emul_runoff_flats": {"parent": "emul_rocklands", "weight": 25, "tint": (-4, -2, 4),
                          "swap": {"drain_cracks": "drain_cracks_thick", "azish_scrub": None}, "add": ["funnelworts"]},
    # Makabak's brushgrass seas (brushgrass ours): grass thick, no drop-deads
    # pass 145: Makabak's ridge lanes (ours: the Tashikki sandstone ridges crowd together, long low walls of rock lined
    # up with the storm, lee vines thick in their shelter, the brushgrass scoured off between them)
    "makabak_ridge_lanes": {"parent": "makabak_plains", "weight": 16, "tint": (12, 6, -2),
                            "swap": {"tashikk_outcrops": "tashikk_outcrops_thick", "brushgrass_swathes": None,
                                     "lee_vines": "lee_vines_ridges"}, "add": ["fancombs"]},
    "makabak_brushgrass_sea": {"parent": "makabak_plains", "weight": 20, "tint": (6, 12, -4),
                               "swap": {"brushgrass_swathes": "brushgrass_sea", "dropdeads": None}},
    # Natanatan's hunting grounds (canon: greatshells were hunted in Natanatan; the open grounds are ours): more bones,
    # no closed stormbent forest (pass 79: and no lone trees either, the true portrait still read as wooded Natanatan:
    # open ground where a hunter can see a greatshell coming)
    # pass 96: Natanatan's desolate plains (canon: Natanatan has desolate plains as well as overgrown forests, TWoK 58;
    # the crem and the look are ours): no stormbent or undergrowth, no greatshells, crem drifted over bare tuff
    "natanatan_desolate_plains": {"parent": "natanatan", "weight": 20, "tint": (12, 4, 2),
                                  "swap": {"stormbent_forest": None, "stormbent_lone": None, "stormbent_undergrowth": None,
                                           "stormbent_creepers": None, "shalebark_sparse": None, "hunted_greatshells": None},
                                  "add": ["crem_drifts_natan"]},
    # pass 131: Natanatan's prickletac scrub (canon: prickletac is a spiny Rosharan shrub; Natanatan's mix of desolate
    # plains and overgrown forest, TWoK 58; the scrub between them is ours): squat spiny prickletac in every chunk on
    # bare tuff, no stormbent stands or undergrowth
    "natanatan_prickletac_scrub": {"parent": "natanatan", "weight": 18, "tint": (2, -2, -6),
                                   "swap": {"prickletac_tuff": "prickletac_scrub", "stormbent_forest": None,
                                            "stormbent_undergrowth": None, "stormbent_creepers": None}},
    "natanatan_hunting_grounds": {"parent": "natanatan", "weight": 20, "tint": (6, 2, -4),
                                  "swap": {"hunted_greatshells": "hunted_greatshells_thick", "stormbent_forest": None, "stormbent_lone": None}},
    # Hexi's grove hollows (ours): the squat Hexi trees close together between the ripples
    # pass 88: under the groves the shade and shelter favour vinebuds over the open rock's lichen (ours)
    "hexi_grove_hollows": {"parent": "hexi_highlands", "weight": 20, "tint": (-8, 4, -6),
                           "swap": {"hexi_trees": "hexi_groves", "hexi_ripples": None, "stormlichen": "stormlichen_sparse"},
                           "add": ["vinebuds_hollows"]},
    # the Horneater foothills' slate ridges (ours): broken slate boulders thick
    "horneater_slate_ridges": {"parent": "horneater_foothills", "weight": 20, "tint": (-4, -4, 0), "swap": {"slate_boulders": "slate_ridges"}, "add": ["flaresprigs"]},
    # the Storm Barrens' ridge fields (our guess for the land nearest the Origin): storm ridge after storm ridge, no pillars
    "storm_barrens_ridge_fields": {"parent": "storm_barrens", "weight": 25, "tint": (-2, -4, 0),
                                   "swap": {"storm_ridges": "storm_ridges_thick", "storm_pillars": None},
                                   "add": ["boneworts"]},
    # pass 155: the Storm Barrens' lee gardens (ours, like stonefists and stonebiters): where the ridges crowd close,
    # their lee sides shelter all the life the Barrens have; stonefists and stonebiters thick in every lee, no pillars
    "storm_barrens_lee_gardens": {"parent": "storm_barrens", "weight": 16, "tint": (-4, 0, -6),
                                  "swap": {"storm_ridges": "storm_ridges_thick", "storm_pillars": None,
                                           "stonefists": "stonefists_thick", "stonebiters": "stonebiters_thick"}},
    # pass 125: the Storm Barrens' fulgurite flats (our guess: highstorm lightning strikes hardest nearest the Origin;
    # fulgurites are ours): low flats with no ridges, pillars or stonebiters, glassy fulgurites four times as thick,
    # scorched basalt patches
    "storm_barrens_fulgurite_flats": {"parent": "storm_barrens", "weight": 18, "tint": (-8, -8, -4),
                                      "swap": {"storm_ridges": None, "storm_pillars": None, "stonebiters": None,
                                               "fulgurites": "fulgurites_thick"}, "add": ["boltcress"]},
    # the Thaylen moss downs (fingermoss and frillbloom canon rockbud kinds; the downs ours): no mastwood groves,
    # fingermoss and frillbloom thick
    # pass 97: the Thaylen rime heath (canon: Thaylenah is cold, frigid to outsiders; the heath is ours): no mastwood,
    # no frillbloom, marble boulders thick, rime on their faces, pale calcite ground
    "thaylen_rime_heath": {"parent": "thaylen_highlands", "weight": 20, "tint": (6, 10, 16),
                           "swap": {"mastwood_groves": None, "mastwood_lone": None, "frillbloom": None,
                                    "marble_boulders": "marble_boulders_thick"},
                           "add": ["rimefrost_heath"]},
    # pass 137: Thaylenah's vine ledges (ours; canon: Thaylenah is cold, steep, wet island country, and vinebuds are a
    # canon Rosharan plant): marble ledges hung with vinebuds in every chunk, no mastwood or frillbloom
    "thaylen_vine_ledges": {"parent": "thaylen_highlands", "weight": 16, "tint": (-8, 8, -2),
                            "swap": {"vinebuds_sparse": "vinebuds_ledges", "mastwood_groves": None, "mastwood_lone": None,
                                     "frillbloom": None}},
    "thaylen_moss_downs": {"parent": "thaylen_highlands", "weight": 20, "tint": (4, 10, 2),
                           "swap": {"mastwood_groves": None, "fingermoss": "fingermoss_thick", "frillbloom": "frillbloom_thick"}},
    # the Hexi ripples (our guess): open ripple country with no trees
    # pass 123: Hexi's scoured slopes (canon: the mountainsides near Hexi are bare and scoured, Oathbringer 114): bare rock
    # stripped by the storms, no ripples, grass, trees or lichen, gravel and loose boulders
    "hexi_scoured_slopes": {"parent": "hexi_highlands", "weight": 16, "tint": (-4, -6, 2),
                            "swap": {"hexi_ripples": None, "hexi_trees": None, "stormlichen": None, "leetails": None, "nomad_camps": None},
                            "add": ["hexi_scour_boulders", "clasproots"]},
    # pass 156: Hexi's nomad backwaters (canon: nomads live in Hexi's backwaters, Oathbringer 106; a stretch where their
    # camps lie close is ours): a camp about every twelve chunks, trees few, grazed ground
    "hexi_nomad_backwaters": {"parent": "hexi_highlands", "weight": 16, "tint": (6, 2, -6),
                              "swap": {"nomad_camps": "nomad_camps_hexi", "hexi_trees": None}},
    "hexi_open_ripples": {"parent": "hexi_highlands", "weight": 25, "tint": (10, 6, 0), "swap": {"hexi_trees": None, "hexi_ripples": "hexi_ripples_open"},
                          "add": ["beadworts"]},
}
VARIANT_PARENT = {v: d["parent"] for v, d in VARIANTS.items()}
PLAINS = ["shattered_plains", "shattered_plains_chasm", "shattered_plains_rockbud_fields",
          "shattered_plains_crem_crust", "shattered_plains_shalebark", "shattered_plains_stormseat"]
# the plains' palette (muted to match Nick van Kleef's painting, 2026-12-08). The plains are crem through and through, and
# crem lightens as it dries, like mud to dirt: fresh crem (darkest) in hollows, dried crem in patches, hardened crem
# (pale and nearly rock) everywhere else. Grey-lavender sky and haze, murky storm pools, crem strata in the chasm walls.
# loess: crem dust and sand the wind has carried and laid down again, tan and soft (ours; Roshar has the wind for it)
LOESS = f"{NS}:loess"
PLAINS_DRY_CREM = f"{NS}:dried_crem"       # the plains' "crem share" (the chasms keep fresh crem: storms rewet them)
PLAINS_PATCH = {"shattered_plains": (f"{NS}:crem", 0.12), "shattered_plains_rockbud_fields": (f"{NS}:crem", 0.1),
                "shattered_plains_crem_crust": (f"{NS}:crem", 0.2), "shattered_plains_shalebark": (f"{NS}:crem", 0.1)}
# Second ground for the grey biomes (pass 42, after the biome portraits showed most of Roshar as the same grey from
# above): a patch rock laid by the "patch" noise over a share of the floor, so each region reads by its colour at a
# distance, as the Overworld's do. Variants take their parent's unless they name their own. Canon behind the picks:
# Natanatan was the Granite Kingdom; Thaylenah's marble; Urithiru's pale stone; the rest are guesses kept apart in hue.
# A patch is one block and its share, or a list of them from the patch's middle outwards: rings that step a strong
# colour down into the ground round it, so a pale or dark patch has no hard edge (2026-12-24; tools/biome_colours.py
# holds the rules every mix is checked against).
GROUND_PATCH = {
    "alethkar": ("dripstone_block", 0.24),              # brown lavis-field earth between the stone
    "rira_woods": [("coarse_dirt", 0.14), ("dripstone_block", 0.16)],            # the wet woods' earth
    "babatharnam_jungle": (f"{NS}:rock_moss", 0.4),     # the damp jungle floor
    "misted_foothills": (f"{NS}:rock_moss", 0.28),      # the mist keeps the slopes green
    "central_highlands": ("dripstone_block", 0.3), # tan
    "hexi_highlands": (f"{NS}:hardened_crem", 0.35),    # old crem the wind has dried on the open heights
    "jah_keved": [("terracotta", 0.1), ("granite", 0.2)],     # rust under the red plants
    "northern_highlands": [("coarse_dirt", 0.1), ("dripstone_block", 0.14)],
    "horneater_foothills": (f"{NS}:horneater_slate", 0.3),
    "kharbranth_cliffs": [("calcite", 0.1), ("diorite", 0.12)],
    "unclaimed_hills": ("dripstone_block", 0.35),
    "natanatan": ("granite", 0.3),
    "thaylen_highlands": (f"{NS}:thaylen_marble", 0.3),
    "uncharted_isles": ("cyan_terracotta", 0.3),   # teal-grey, apart from the pale stone of its neighbours
    "urithiru_foothills": [("calcite", 0.12), ("diorite", 0.1), ("andesite", 0.08)],
    "marat_steppe": (LOESS, 0.3),                  # sun-dried grass country: wind-laid dust
}
# How the storms' crem lies in each land (its "crem share"; fresh crem where a land isn't named). It dries paler on pale
# rock, out of the wettest storms, and in the sandstone lands the wind works it into loess: the one mauve-brown crem
# lay on every colour of rock before, 30 to 45 lighter or darker than the ground. Sub-biomes follow their parent.
CREM_KIND = {
    "steen_coast": LOESS, "kharbranth_cliffs": "minecraft:clay", "thaylen_highlands": "minecraft:clay",     # rain-washed silt
    "frostlands": "minecraft:gravel",      # crem and shale the frost has broken up
    "purelake": LOESS, "purelake_shores": LOESS,
    "jah_keved_quarry_hills": f"{NS}:hardened_crem",
    "storm_barrens": "minecraft:tuff",         # the wind leaves little crem, and that ground to grit
    "iri_plains": LOESS, "makabak_plains": LOESS, "reshi_coast": LOESS, "marat_steppe": LOESS,
    "reshi_isles": "minecraft:tuff",           # crem gone grey-green with the shell's lichen
    "purelake_wading_flats": f"{NS}:hardened_crem", "uncharted_ochre_reefs": LOESS, "natanatan_hunting_grounds": LOESS,
    "kharbranth_shalebark_terraces": f"{NS}:crem", "kharbranth_hasper_crags": f"{NS}:crem", "thaylen_vine_ledges": f"{NS}:crem",
    "marat_crem_pans": f"{NS}:crem", "marat_grain_sea": f"{NS}:crem",
}
PLAINS_SKY, PLAINS_FOG = (164, 172, 188), (180, 174, 176)
PLAINS_WATER, PLAINS_WATER_FOG = (94, 132, 134), (20, 40, 42)
# the grass tint: what stonegrass (and vanilla plants) take. Sage on the plateaus, alive but muted beside the crem;
# deeper and greener in the chasms, where the storm water lies
PLAINS_GRASS, PLAINS_CHASM_GRASS = (150, 162, 108), (104, 140, 84)
# chasm wall strata, bottom to top, repeating: (block, thickness in blocks)
PLAINS_STRATA = [(f"{NS}:hardened_crem", 4), (f"{NS}:dried_crem", 2), (f"{NS}:hardened_crem", 3), ("light_gray_terracotta", 1),
                 (f"{NS}:hardened_crem", 3), (f"{NS}:dried_crem", 1), (f"{NS}:crem", 1), (f"{NS}:hardened_crem", 4),
                 ("tuff", 1), (f"{NS}:dried_crem", 2), (f"{NS}:hardened_crem", 2), ("light_gray_terracotta", 2)]
PLAINS_COLOURS = {"shattered_plains_chasm": (84, 108, 70), "shattered_plains_rockbud_fields": (128, 110, 86),
                  "shattered_plains_crem_crust": (150, 124, 92), "shattered_plains_shalebark": (116, 100, 96),
                  "shattered_plains_stormseat": (132, 126, 120)}
# hills: blocks of relief from the noise (the biome's "roughness" in the globe generator, scaled)
# each variant's own second ground (pass 43: in the biome portraits most variants looked like their parent from above),
# picked to fit what grows there and to stand apart from the parent's colour
VARIANT_PATCH = {
    "shattered_plains_rockbud_fields": ("dripstone_block", 0.15), "shattered_plains_crem_crust": (f"{NS}:crem", 0.35),
    "shattered_plains_shalebark": ("light_gray_terracotta", 0.35),
    "storm_barrens_pillar_fields": ("blackstone", 0.3), "storm_barrens_ridge_fields": ("tuff", 0.3),
    # pass 72: grey andesite on grey tuff and tan dripstone beside Hexi's pale peach never showed in the portraits:
    # the tors' weathered granite and the ripples' dark wind-scoured troughs stand apart (both ours)
    "marat_grain_sea": (f"{NS}:rock_moss", 0.43), "marat_tor_fields": ("granite", 0.3),
    "hexi_grove_hollows": (f"{NS}:rock_moss", 0.3), "hexi_open_ripples": ("dripstone_block", 0.3),
    "iri_dripgrass_fens": [("packed_mud", 0.18), (LOESS, 0.14)], "iri_goldgrass_prairie": (LOESS, 0.35),
    "makabak_brushgrass_sea": [("packed_mud", 0.26), (LOESS, 0.14)], "makabak_dropdead_stands": (f"{NS}:lakebed_stone", 0.25),
    "northern_firemoss_flats": [("terracotta", 0.1), ("granite", 0.2)], "northern_ridgebark_scrub": ("mud", 0.45),
    "natanatan_hunting_grounds": (LOESS, 0.25), "natanatan_stormbent_thickets": (f"{NS}:rock_moss", 0.3),
    "alethkar_farmland": ("dripstone_block", 0.4), "alethkar_vivim_vale": (f"{NS}:rock_moss", 0.25),
    "emul_redrock_badlands": (f"{NS}:azish_stone", 0.35), "rira_lavis_fields": [("coarse_dirt", 0.2), ("dripstone_block", 0.14)], "azir_wind_pavement": ("granite", 0.35),
    "frostlands_ice_pans": ("packed_ice", 0.4), "jah_keved_vine_highlands": (f"{NS}:rock_moss", 0.35),
    "natanatan_desolate_plains": ("gravel", 0.35),
    "thaylen_rime_heath": [("calcite", 0.18), ("diorite", 0.14)], "reshi_frond_jungle": ("mossy_cobblestone", 0.3),
    "herdaz_broken_fields": ("coarse_dirt", 0.35), "iri_frill_gardens": (f"{NS}:lakebed_stone", 0.35),
    "marat_brush_flats": ("dripstone_block", 0.3),
    "misted_mist_dells": (f"{NS}:rock_moss", 0.4), "emul_runoff_flats": (f"{NS}:hardened_crem", 0.3),
    "azir_brittle_flats": [(LOESS, 0.18), ("granite", 0.14)], "azir_truthberry_scrub": ("packed_mud", 0.35),
    "frostlands_crustspine_brakes": [("dripstone_block", 0.2), ("gravel", 0.14)],
    "purelake_gnarl_banks": [("coarse_dirt", 0.16), ("dripstone_block", 0.12), (LOESS, 0.08)], "kharbranth_shalebark_terraces": (f"{NS}:rock_moss", 0.2),
    "reshi_coast_frond_groves": [(f"{NS}:rock_moss", 0.18), ("tuff", 0.08), (LOESS, 0.1)], "uncharted_spirebud_thickets": ("granite", 0.25),
    "unclaimed_hills_rockbud_slopes": (f"{NS}:rock_moss", 0.15), "babatharnam_vine_tangles": [("coarse_dirt", 0.16), ("dripstone_block", 0.14)],
    "reshi_shell_ridges": [(f"{NS}:dead_carapace", 0.16), (LOESS, 0.12), ("tuff", 0.1)],
    # pass 80: packed mud matched Herdaz's red granite in the true portrait; the terraces' soil is dark, wet, worked
    # crem-mud between the lavis rows (ours)
    "herdaz_boulder_fields": ("cobblestone", 0.25), "herdaz_lavis_terraces": ("coarse_dirt", 0.35),
    # pass 78: the brushland read as plain Unclaimed Hills in its true portrait: dust and dead stems gather among the
    # brush into a dun floor (coarse dirt; ours)
    "unclaimed_hills_brushland": [("coarse_dirt", 0.17), ("dripstone_block", 0.2)],
    # pass 70: Aimia's two variants still read as their parent (dark crem tiles and spires) in the re-shot portraits:
    # bleached shell grit round the graveyard's carcasses, and bare dark basalt among the spires (both ours)
    "aimia_shell_graveyard": [(f"{NS}:dead_carapace", 0.18), ("gravel", 0.14)], "aimia_spire_fields": ("smooth_basalt", 0.3),
    # pass 71: Steen's breachtree woods looked like the open coast round them: the woods' floor is dark with their
    # shed husks and rotted cotton (ours), and the coast's own groves are thinned (below) so it reads open
    "steen_breachtree_woods": [("rooted_dirt", 0.2), (LOESS, 0.14)],
    "steen_longroot_flats": [("packed_mud", 0.12), (LOESS, 0.12)],
    "horneater_vent_fields": ("granite", 0.4),
    "aimia_frozen_scour": ("packed_ice", 0.25),
    "babatharnam_snail_bogs": [("mud", 0.2), ("deepslate", 0.16)],
    "makabak_rockbud_farmland": [("dripstone_block", 0.2), (LOESS, 0.14)],
    "rira_ore_hills": ("tuff", 0.25),
    "emul_war_marches": ("coarse_dirt", 0.25),
    "purelake_wading_flats": ("clay", 0.35),
    "reshi_coast_carapace_strand": (f"{NS}:dead_carapace", 0.25),
    "central_nomad_steppe": [("coarse_dirt", 0.16), ("dripstone_block", 0.16)],
    "unclaimed_granite_ruins": ("granite", 0.25),
    "northern_herb_hollows": (f"{NS}:rock_moss", 0.3),
    "uncharted_rock_pools": ("smooth_basalt", 0.25),
    "hexi_scoured_slopes": ("deepslate", 0.25),
    "misted_runoff_rills": ("tuff", 0.25),
    "storm_barrens_fulgurite_flats": ("deepslate", 0.3),
    "urithiru_glacier_tongues": ("packed_ice", 0.45),
    "frostlands_frostleaf_drifts": [("dripstone_block", 0.14), ("gravel", 0.12)],
    "natanatan_prickletac_scrub": [("coarse_dirt", 0.14), ("dripstone_block", 0.18)],
    "jah_keved_quarry_hills": [("calcite", 0.1), ("diorite", 0.12)],
    "marat_crem_pans": (f"{NS}:hardened_crem", 0.35),
    "azir_walled_farms": ("coarse_dirt", 0.2),
    "iri_hasper_pools": [("dripstone_block", 0.16), (LOESS, 0.14)],
    "herdaz_moss_crags": ("tuff", 0.35),
    "thaylen_vine_ledges": ("mossy_cobblestone", 0.2),
    "steen_town_country": (LOESS, 0.15),
    "rira_mine_country": ("deepslate", 0.25),
    "reshi_coast_fishing_hamlets": [("packed_mud", 0.14), (LOESS, 0.14)],
    "emul_rustcup_fields": ("granite", 0.25),
    "makabak_ridge_lanes": [("dripstone_block", 0.14), (LOESS, 0.14)],
    "babatharnam_open_glades": ("dripstone_block", 0.2),
    "unclaimed_boulder_downs": (f"{NS}:rock_moss", 0.2),
    "aimia_fabrial_wastes": ("tuff", 0.2),
    "horneater_hamlet_slopes": (f"{NS}:horneater_slate", 0.4),
    "reshi_village_isles": ("dripstone_block", 0.2),
    "central_scalespray_stands": [("mud", 0.12), ("deepslate", 0.12)],
    "northern_lichen_moors": ("gravel", 0.2),
    "kharbranth_hasper_crags": ("tuff", 0.25),
    "storm_barrens_lee_gardens": ("dripstone_block", 0.15),
    "hexi_nomad_backwaters": ("dripstone_block", 0.25),
    "purelake_rock_shore": ("diorite", 0.2),
    "misted_border_watch": [("coarse_dirt", 0.1), ("dripstone_block", 0.12)],
    "alethkar_stormward_wilds": ("tuff", 0.25),
    "unclaimed_hills_windswept_tops": ("smooth_basalt", 0.15),
    "jah_keved_estate_country": (f"{NS}:hardened_crem", 0.15),
    "frostlands_lait_country": [(f"{NS}:rock_moss", 0.14), ("gravel", 0.12)],
    "natanatan_ruin_country": ("cobblestone", 0.2),
    "central_vinebud_downs": (f"{NS}:rock_moss", 0.2),
    "northern_boulder_fells": ("andesite", 0.2),
    "iri_sandstone_tors": (LOESS, 0.2),
    "azir_sand_flats": [("sand", 0.18), (LOESS, 0.12), ("granite", 0.1)],
    "urithiru_rimeknot_fells": ("tuff", 0.25),
    "uncharted_vine_isles": (f"{NS}:rock_moss", 0.3),
    # 2026-12-24: these three only shared their parent's floor
    "kharbranth_bellbloom_ledges": [("calcite", 0.42), ("diorite", 0.2)],
    "uncharted_ochre_reefs": (LOESS, 0.25), "urithiru_scree": ("deepslate", 0.25),
}
GROUND.update({v: d.get("ground", GROUND[d["parent"]]) for v, d in VARIANTS.items()})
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
           "horneater_peaks": (0.35, 0.8),     # warm enough that its lakes never freeze (canon: warm peaks)
           "thaylen_peaks": (0.0, 0.5), "kharbranth_cliffs": (0.15, 0.5), "thaylen_highlands": (0.2, 0.6), "shinovar": (0.7, 0.7),
           "babatharnam_jungle": (0.95, 0.9), "reshi_isles": (0.95, 0.9), "reshi_coast": (0.9, 0.8),
           "azir_scrubland": (1.2, 0.2), "emul_rocklands": (1.3, 0.1), "makabak_plains": (1.0, 0.3),
           "purelake": (0.9, 0.6), "purelake_shores": (0.9, 0.6)}

def surface_rules(stone_ns, ground, crem_block, stonegrass, beads=None):
    """Per-biome surface rules: floor block chosen by two noises (stonegrass share, crem share), rock beneath."""
    rules = []
    norm = NormalDist(0, 0.33)            # the surface noises are roughly normal round 0
    for biome, (rock, g, c, special) in ground.items():
        crem_here = (PLAINS_DRY_CREM if biome in PLAINS and special != "chasm"
                     else CREM_KIND.get(biome) or CREM_KIND.get(VARIANTS.get(biome, {}).get("parent")) or crem_block)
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
        elif special == "chasm":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface", "min_threshold": round(norm.inv_cdf(0.62), 3), "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": f"{NS}:rock_moss"}}},
                         {"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface_secondary", "min_threshold": round(norm.inv_cdf(0.5), 3), "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": crem_block}}},
                         {"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:patch", "min_threshold": round(norm.inv_cdf(0.8), 3), "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": crem_block}}},
                         {"type": "minecraft:block", "result_state": {"Name": "minecraft:mud"}}]
            under = {"type": "minecraft:block", "result_state": {"Name": crem_block}}
        elif special == "lakebed":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:patch", "min_threshold": round(norm.inv_cdf(0.82), 3), "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:gravel"}}},
                         {"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface_secondary", "min_threshold": round(norm.inv_cdf(1 - c), 3), "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": crem_here}}},
                         {"type": "minecraft:block", "result_state": rock_state}]
        elif special == "sea":
            floor_seq = [{"type": "minecraft:condition", "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface", "min_threshold": 0.0, "max_threshold": 1e9},
                          "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:gravel"}}},
                         {"type": "minecraft:block", "result_state": {"Name": "minecraft:sand"}}]
            under = {"type": "minecraft:block", "result_state": {"Name": "minecraft:sandstone"}}
        if special not in ("soil", "ice", "sea", "chasm", "lakebed"):
            patch = VARIANT_PATCH.get(biome) or PLAINS_PATCH.get(biome) or GROUND_PATCH.get(biome) or GROUND_PATCH.get(VARIANTS.get(biome, {}).get("parent"))
            if biome in VARIANTS and "patch" in VARIANTS[biome]:
                patch = VARIANTS[biome]["patch"]
            if patch:
                over = 0
                for patch_rock, share in patch if isinstance(patch, list) else [patch]:     # rings, middle first
                    over += share
                    floor_seq.append({"type": "minecraft:condition",
                                      "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:patch",
                                                  "min_threshold": round(norm.inv_cdf(1 - over), 3), "max_threshold": 1e9},
                                      "then_run": {"type": "minecraft:block", "result_state": {"Name": patch_rock if ":" in patch_rock else f"minecraft:{patch_rock}"}}})
            if c > 0:
                floor_seq.append({"type": "minecraft:condition",
                                  "if_true": {"type": "minecraft:noise_threshold", "noise": "minecraft:surface_secondary",
                                              "min_threshold": round(norm.inv_cdf(1 - c), 3), "max_threshold": 1e9},
                                  "then_run": {"type": "minecraft:block", "result_state": {"Name": crem_here}}})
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

def plains_strata(bottom, top):
    """The plains' rock below the surface: flat strata (PLAINS_STRATA, repeating) from bottom to top, as y conditions."""
    bands, y, i = [], bottom, 0
    while y < top:
        block, thick = PLAINS_STRATA[i % len(PLAINS_STRATA)]
        bands.append((y, block if ":" in block else f"minecraft:{block}"))
        y += thick; i += 1
    def tree(lo, hi):          # a binary search on y, so each block checks ~8 conditions, not ~200
        if hi - lo == 1:
            return {"type": "minecraft:block", "result_state": {"Name": bands[lo][1]}}
        mid = (lo + hi) // 2
        return {"type": "minecraft:sequence", "sequence": [
            {"type": "minecraft:condition",
             "if_true": {"type": "minecraft:y_above", "anchor": {"absolute": bands[mid][0]}, "surface_depth_multiplier": 0, "add_stone_depth": False},
             "then_run": tree(mid, hi)}, tree(lo, mid)]}
    return tree(0, len(bands))

def bedrock(min_y):
    return {"type": "minecraft:condition",
            "if_true": {"type": "minecraft:vertical_gradient", "random_name": "minecraft:bedrock_floor",
                        "true_at_and_below": {"above_bottom": 0}, "false_at_and_above": {"above_bottom": 5}},
            "then_run": {"type": "minecraft:block", "result_state": {"Name": "minecraft:bedrock"}}}

def router(realm, min_y, top, density=None):
    terrain = {"type": "minecraft:flat_cache", "argument": {"type": f"{NS}:map_terrain", "realm": realm}}
    # density = (surface - y) / 8: positive is solid. Linear in y, so every column crosses zero once: no floating rock.
    final = {"type": "minecraft:interpolated", "argument": {"type": "minecraft:mul", "argument1": 0.125, "argument2": {
        "type": "minecraft:add", "argument1": terrain,
        "argument2": {"type": "minecraft:y_clamped_gradient", "from_y": min_y, "to_y": top,
                      "from_value": -min_y, "to_value": -top}}}}
    zero = 0.0
    # the 2D estimate stays for the preliminary surface; the final rock can be a full 3D function
    # (on Roshar, plains_support then takes away any rock the Shattered Plains' chasms leave hanging loose)
    full = final if density is None else {"type": "minecraft:min",
                                          "argument1": {"type": "minecraft:interpolated", "argument": {"type": density}},
                                          "argument2": {"type": f"{NS}:plains_support"}}
    return {"barrier": zero, "fluid_level_floodedness": zero, "fluid_level_spread": zero, "lava": zero,
            "temperature": zero, "vegetation": zero, "continents": zero, "erosion": zero, "depth": zero,
            "ridges": zero, "initial_density_without_jaggedness": final, "final_density": full,
            "vein_toggle": zero, "vein_ridged": zero, "vein_gap": zero}

# creatures that spawn by biome: (entity, weight, min, max); chulls graze the eastern rocklands
CHULL = (f"{NS}:chull", 6, 1, 3)
CREATURES = {b: [CHULL] for b in ("alethkar", "unclaimed_hills", "jah_keved", "central_highlands", "natanatan",
                                  "marat_steppe", "iri_plains", "shattered_plains", "shattered_plains_rockbud_fields",
                                  "shattered_plains_crem_crust", "shattered_plains_shalebark")}

# Yeddaw's middle in world blocks: its map label (1747.4, 1690.5 px) from the origin, 64 blocks a pixel
YEDDAW = (round((1747.4 - 2519.2) * 64), round((1690.5 - 1447.0) * 64))
# Sesemalex Dar's middle, from its map label (1734.3, 1742.7 px), on the Azir-Emul border
# Vedenar's middle, from its map label (2286.8, 1696.8 px), on Jah Keved's south coast
VEDENAR = (round((2286.8 - 2519.2) * 64), round((1696.8 - 1447.0) * 64))
# Akinah: the map has no small northern Aimian isle, so it sits near the northern shore of the main island
# Kholinar sits at world 0, 0 (the map's origin); its windblades' bands also line its scooped districts
KHOLINAR = {"x": 0, "z": 0, "radius": 200, "wall_thickness": 3, "wall_height": 20, "gate": 8, "fins": 9, "fin_height": 36,
            "fin_length": 150, "bowls": 4, "bowl_depth": 5}
# Thaylen City: on the coast north of its map label (2314.0, 1882.9 px; the map puts the label inland), on the east
# shore of the bay round (2318, 1844 px): the docks reach into the bay at the north-west, the Royal Ward's north edge
# looks over the sea, and the city backs onto the rising ground south and east
THAYLEN_CITY = (round((2324 - 2519.2) * 64), round((1850.7 - 1447.0) * 64))
# Azimir's middle, from its map label (1786.4, 1685.0 px), in the Azir scrubland
AZIMIR = (round((1786.4 - 2519.2) * 64), round((1685.0 - 1447.0) * 64))
# Kasitor: on the shore of the bay north-west of its map label (1674.3, 1269.8 px; the label sits inland)
KASITOR = (round((1660 - 2519.2) * 64), round((1265 - 1447) * 64))
# The ten Monasteries of Truth (Shinovar), one per Herald. Canon places (Coppermind, via search; canon-checked
# 2026-12-16): the Windrunners' in the north on the mountains' leeward slopes south of Ayabiza; the Bondsmiths' a natural
# rock formation in the northern highlands, half a day east of Ayabiza; the Lightweavers' in the west (by the western
# mountains, not on our map yet); the Dustbringers' and Skybreakers' in the east at the Misted Mountains' foot; the
# Willshapers' in the south by the coast near Koring, a fortress and watchtower against raiders; the Stonewards' on a
# cliff in the south, nearest Clearmount; the Elsecallers' in Mokdown (south is our inference). Truthwatchers' and
# Edgedancers' are guesses. (order, kind, px, pz, gem colour of the order for the floor mural)
SHIN_MONASTERIES = [
    ("windrunner", "hall", 1589, 1319, "light_blue"), ("bondsmith", "rock", 1596, 1320, "yellow"),
    ("lightweaver", "ravine", 1500, 1455, "magenta"), ("truthwatcher", "hall", 1589, 1373, "green"),
    ("dustbringer", "pond", 1616, 1397, "red"), ("skybreaker", "broken", 1611, 1438, "gray"),
    ("edgedancer", "hall", 1597, 1477, "light_gray"), ("stoneward", "hall", 1582, 1514, "orange"),
    ("willshaper", "watch", 1460, 1600, "purple"), ("elsecaller", "city", 1529, 1620, "cyan"),
]
# Urithiru, at the map's label (1969.5, 1678.2 px)
URITHIRU = (int((1969.5 - 2519.2) * 64), int((1678.2 - 1447) * 64))
# The Skybreakers' stronghold on the Purelake's northern edge, in Marabethia (pixel 1944, 1492, its gate near the water)
SKYBREAKER_COMPOUND = (int((1944 - 2519.2) * 64), int((1492 - 1447) * 64))
# where the remains of the Purelake's legendary obsidian fortress lie scattered (our guess: near the lake's middle)
PURELAKE_FORTRESS = (int((1929.3 - 2519.2) * 64), int((1526.1 - 1447) * 64))
# Rossen Dar, Marat's port on the Southern Depths near the Tukari border (no map label: our place, on Marat's south
# coast towards its western end, pixel 1866, 1843)
ROSSEN_DAR = (int((1866 - 2519.2) * 64), int((1843 - 1447) * 64))
# Marat's other tribal cities on the Southern Depths (canon: loosely joined, tribally run cities, Oathbringer 106; Rossen
# Dar lies west of Jabom). Neither has a map label: ours stand east along the same coast, each tribe in its own colours.
JABOM = (-36000, 25560)
PANATHAM = (round((1789.2 - 2519.2) * 64), round((1494.1 - 1447) * 64))   # Babatharnam's city, at its map label
NEW_NATANAN = (round((2814.5 - 2519.2) * 64), round((1569.6 - 1447) * 64))   # at its map label (inland on our globe)
DAVAR = (-20304, 8000)      # House Davar's estate: the corner of the chunk it stands in, in Jah Keved (ours)
JA_DRAN = (-33000, 25440)
KHARBRANTH = (round((2224.3 - 2519.2) * 64), round((1796.8 - 1447.0) * 64))   # its map label; the city faces the nearest shore
AKINAH = (-75885, -96)
SESEMALEX = (round((1734.3 - 2519.2) * 64), round((1742.7 - 1447.0) * 64))
# cremlings (canon: small crustacean scavengers, everywhere crem falls, thickest by fresh water): ambient, so they
# fill their own small cap and never crowd out chulls. Not in Shinovar (no crem there), the ice or the open sea.
CREMLING_WEIGHTS = {"purelake": 14, "purelake_shores": 14, "shattered_plains_chasm": 16, "shattered_plains_crem_crust": 12,
                    "natanatan": 10, "babatharnam_jungle": 10, "reshi_isles": 8, "reshi_coast": 8}
CREMLING_NONE = ("shinovar", "pack_ice", "polar_ice_sheet", "ocean", "shallow_sea")
def cremlings(b):
    b = VARIANT_PARENT.get(b, b)
    return None if b in CREMLING_NONE else [(f"{NS}:cremling", CREMLING_WEIGHTS.get(b, 6), 2, 5)]

def biome_json(temp, down, colour, sky, fog, water=(63, 118, 228), water_fog=(5, 5, 51), precip=True, grass=None,
               features=None, creatures=None, water_creatures=None, ambient=None, water_big=None):
    to_int = lambda c: (c[0] << 16) | (c[1] << 8) | c[2]
    eff = {"fog_color": to_int(fog), "sky_color": to_int(sky), "water_color": to_int(water),
           "water_fog_color": to_int(water_fog),
           "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}}
    if grass:
        eff["grass_color"] = to_int(grass); eff["foliage_color"] = to_int(grass)
    return {"has_precipitation": precip, "temperature": temp, "downfall": down, "effects": eff,
            "spawners": {**({"creature": [{"type": t, "weight": w, "minCount": a, "maxCount": b}
                                         for t, w, a, b in creatures]} if creatures else {}),
                         **({"ambient": [{"type": t, "weight": w, "minCount": a, "maxCount": b}
                                         for t, w, a, b in ambient]} if ambient else {}),
                         **({"water_ambient": [{"type": t, "weight": w, "minCount": a, "maxCount": b}
                                               for t, w, a, b in water_creatures]} if water_creatures else {}),
                         **({"water_creature": [{"type": t, "weight": w, "minCount": a, "maxCount": b}
                                                for t, w, a, b in water_big]} if water_big else {})}, "spawn_costs": {}, "carvers": {}, "features": features or []}

# ------------------------------------------------------------------ the map files
mapdir = os.path.join(DATA, "map")
os.makedirs(mapdir, exist_ok=True)
shutil.copy(os.path.join(GD, "roshar_biomes.png"), os.path.join(mapdir, "roshar_biomes.png"))
shutil.copy(os.path.join(GD, "roshar_height.png"), os.path.join(mapdir, "roshar_height.png"))
shutil.copy(os.path.join(SD, "shadesmar_biomes_warped.png"), os.path.join(mapdir, "shadesmar_biomes.png"))
shutil.copy(os.path.join(SD, "shadesmar_warp.bin"), os.path.join(mapdir, "shadesmar_warp.bin"))
kholinar = next(w for w in meta["waypoints"] if w["id"] == "kholinar")
narak = next(w for w in meta["waypoints"] if w["id"] == "narak")
# the plains' radius: how far the painted biome reaches from Narak (95th percentile), in blocks
_bio = np.asarray(Image.open(os.path.join(GD, "roshar_biomes.png")).convert("RGB")).astype(np.int32)
_sp_hex = next(c for c, b in meta["biomes"].items() if b == "shattered_plains")
_spc = tuple(int(_sp_hex[i:i + 2], 16) for i in (1, 3, 5))
_ys, _xs = np.nonzero((_bio[..., 0] == _spc[0]) & (_bio[..., 1] == _spc[1]) & (_bio[..., 2] == _spc[2]))
plains_radius = float(np.percentile(np.hypot(_xs + 0.5 - narak["x"], _ys + 0.5 - narak["z"]), 95)) * BLOCKS_PER_PIXEL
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
               "height_offset": -64, "legend": legend,
               "variants": {"cell": VARIANT_CELL, "warp": VARIANT_WARP, "parents": {
                   f"{NS}:{p}": [{"biome": f"{NS}:{p}", "weight": VARIANT_PARENT_WEIGHT}]
                                + [{"biome": f"{NS}:{v}", "weight": d["weight"]} for v, d in VARIANTS.items() if d["parent"] == p]
                   for p in dict.fromkeys(VARIANT_PARENT.values())}}},
    "shattered_plains": {
        "_comment": "world/ShatteredPlains.java: chasms from the world seed. Blocks unless noted; cell in radians.",
        "center": [round(narak["x"], 2), round(narak["z"], 2)], "radius_blocks": round(plains_radius),
        "core_radius": 0.05, "rim_fade": [0.97, 1.05], "core_lift": 12, "wall_noise": 2.5,
        "spokes": {"sectors": [5, 8], "half_width": [10, 15], "depth": 32},
        "major": {"cell": 0.42, "jitter": [0.55, 1.0], "half_width": [9, 16], "depth": 32},
        "minor": {"cell_blocks": 115, "half_width": [4, 9], "depth": 32, "great_plateau_share": 0.18},
        "tiers": {"step": 3, "count": 5},
        "shape": {"_comment": "Chasm walls: half-width x lip at the top, x undercut at the waist, x foot at the floor; each strata band (blocks) moves the wall up to strata_amp in or out; slot canyons sway by sway x half-width every sway_length blocks; rock bridges span slot canyons every bridges.spacing blocks along a crack (a share of them), width and thickness in blocks, their tops depth below the plain.",
                  "lip": 0.8, "undercut": 1.3, "foot": 0.95, "strata_band": 6, "strata_amp": 2.0,
                  "sway": 0.35, "sway_length": 9, "bridges": {"spacing": 70, "share": 0.45, "width": [3, 7], "depth": [4, 14], "thickness": [3, 5]},
                  "tilt_share": 0.14, "tilt_slope": [0.18, 0.4], "tilt_max": 9, "tilt_step": 3,
                  "spire_share": 0.05, "spire_height": [35, 85], "spire_radius": [6, 12]},
        "map_overlay_cell": 8, "map_overlay_margin": 1.12, "chasm_biome": f"{NS}:shattered_plains_chasm", "core_biome": f"{NS}:shattered_plains_stormseat",
        "kinds": [{"biome": f"{NS}:shattered_plains", "weight": 40},
                  {"biome": f"{NS}:shattered_plains_rockbud_fields", "weight": 25},
                  {"biome": f"{NS}:shattered_plains_crem_crust", "weight": 20},
                  {"biome": f"{NS}:shattered_plains_shalebark", "weight": 15}]},
    "shadesmar": {"biomes": "shadesmar_biomes.png", "warp": "shadesmar_warp.bin", "obsidian_height": 3,
                  "obsidian_variation": 2, "bead_min_depth": 3, "legend": sm_legend},
})

# ------------------------------------------------------------------ biomes
lang = {"itemGroup.stormlight_archive": "Stormlight Archive",
        "generator.stormlight_archive.roshar": "Roshar",
        "stormlight_archive.configuration.title": "Stormlight Archive",
        "stormlight_archive.configuration.world": "World",
        "stormlight_archive.configuration.rendering": "Rendering",
        "stormlight_archive.configuration.stonegrass_motion": "Stonegrass pulls in near movement",
        "stormlight_archive.configuration.wrap_world": "Roshar and Shadesmar loop",
        "stormlight_archive.configuration.realm_command_level": "Permission level for /stormlight realm",
        "stormlight_archive.configuration.weather": "Weather",
        "stormlight_archive.configuration.weather_simulated": "Simulated weather and highstorms",
        "commands.stormlight_archive.realm.failed": "Could not cross: the other realm isn't loaded in this world",
        "block.stormlight_archive.stonegrass": "Stonegrass", "block.stormlight_archive.crem": "Crem",
        "block.stormlight_archive.crem_layer": "Crem Layer",
        "block.stormlight_archive.dried_crem": "Dried Crem", f"block.{LOESS.replace(':', '.')}": "Loess",
        "block.stormlight_archive.vinebud": "Vinebud", "block.stormlight_archive.prickletac_stem": "Prickletac Stem",
        "block.stormlight_archive.prickletac_spines": "Prickletac Spines",
        **{f"block.{NS}.shalebark_crust_{c}": f"{c.title()} Shalebark" for c in ("bleached", "ochre", "rose", "ember", "teal")}, "block.stormlight_archive.hardened_crem": "Hardened Crem", "block.stormlight_archive.rockbud": "Rockbud",
        "block.stormlight_archive.beads": "Shadesmar Beads", "block.stormlight_archive.hexi_ripple": "Storm Ripple"}
SKY_R, FOG_R = (122, 168, 214), (196, 206, 214)

# ------------------------------------------------------------------ features (the Shattered Plains first)
def feature(name, configured, placement):
    write(os.path.join(DATA, "worldgen", "configured_feature", f"{name}.json"), configured)
    write(os.path.join(DATA, "worldgen", "placed_feature", f"{name}.json"),
          {"feature": f"{NS}:{name}", "placement": placement})
    return f"{NS}:{name}"

def state(name, props=None):
    d = {"Name": name}
    if props:
        d["Properties"] = props
    return d

def patch(block_provider, tries, spread, survive_state=None, sturdy_below=False):
    preds = [{"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}]
    if survive_state:
        preds.append({"type": "minecraft:would_survive", "state": survive_state})
    if sturdy_below:     # carpets survive on anything that isn't air (water, vines): ask for real ground
        preds.append({"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"})
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": spread, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": block_provider}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": preds}}]}}}

simple = lambda st: {"type": "minecraft:simple_state_provider", "state": st}
weighted = lambda entries: {"type": "minecraft:weighted_state_provider", "entries": [{"weight": w, "data": d} for d, w in entries]}
on_surface = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]
rare_surface = lambda chance: [{"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
                               {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]
in_depth = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                       "min_inclusive": {"absolute": 0}, "max_inclusive": {"absolute": 110}}}, {"type": "minecraft:biome"}]
# down from the surface, into the walls under it (plateau sides, chasm walls), for features that look for walls
on_walls = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
                      {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform",
                       "min_inclusive": -16, "max_inclusive": 2}},     # an offset can't pass 16, so two of them: to -32
                      {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform",
                       "min_inclusive": -16, "max_inclusive": 0}}, {"type": "minecraft:biome"}]
ROCKBUD = state(f"{NS}:rockbud")
STONEGRASS = state(f"{NS}:stonegrass")
VINEBUD = state(f"{NS}:vinebud", {"half": "lower"})
SOLID_BELOW = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
    {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
    {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}
def prickletac(ground):
    """A prickletac: a short forked stem of old shells with spiny live tips; the block under it settles to ground."""
    return {"type": "minecraft:tree", "config": {
        "trunk_provider": simple(state(f"{NS}:prickletac_stem")),
        "trunk_placer": {"type": "minecraft:forking_trunk_placer", "base_height": 2, "height_rand_a": 1, "height_rand_b": 1},
        "foliage_provider": simple(state(f"{NS}:prickletac_spines")),
        "foliage_placer": {"type": "minecraft:blob_foliage_placer", "radius": 1, "offset": 0, "height": 1},
        "dirt_provider": simple(state(ground)),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
        "decorators": [], "ignore_vines": True, "force_dirt": False}}
# stonegrass thickness, from a biome's stonegrass share: (largest share, name, patches per chunk)
STONEGRASS_TIERS = [(0.03, "stonegrass_trace", 1), (0.12, "stonegrass_sparse", 3), (0.28, "stonegrass_common", 8),
                    (1.0, "stonegrass_lush", 16)]
def stonegrass_tier(share):
    return None if share <= 0 else next(n for top, n, _ in STONEGRASS_TIERS if share <= top)
# shalebark colours: (crust colour, its fan or None, share of clusters)
SHALEBARK_KINDS = [("bleached", None, 0.3), ("ochre", "gold", 0.25), ("rose", "rose", 0.2), ("ember", "ember", 0.15),
                   ("teal", "blue", 0.1)]
def shalebark_clusters():
    """One patch of shalebark in one colour, the colour picked by share: shelves hung on any rock side in reach,
    now and then a low clump on top (the stormlight_archive:shalebark feature, world/ShalebarkFeature)."""
    def one(c, fan):
        return {"feature": {"type": f"{NS}:shalebark", "config": {"state": state(f"{NS}:shalebark_crust_{c}",
                                                                                 {"facing": "up", "shelves": "1", "left": "0", "right": "0",
                                                                                  "reach": "1"})}},
                "placement": []}
    left, entries = 1.0, []
    for c, fan, share in SHALEBARK_KINDS[:-1]:
        entries.append({"feature": one(c, fan), "chance": round(share / left, 3)})
        left -= share
    return {"type": "minecraft:random_selector", "config": {"features": entries, "default": one(*SHALEBARK_KINDS[-1][:2])}}
# hang from a ceiling: scan up through air to rock, then start one below it
under_ceiling = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                           {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform",
                            "min_inclusive": {"absolute": 0}, "max_inclusive": {"absolute": 110}}},
                           {"type": "minecraft:environment_scan", "direction_of_search": "up", "max_steps": 16,
                            "target_condition": {"type": "minecraft:solid"},
                            "allowed_search_condition": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}},
                           {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]
CREM_LAYERS = weighted([(state(f"{NS}:crem_layer", {"layers": str(n)}), w) for n, w in ((1, 6), (2, 4), (3, 3), (4, 2), (6, 1))])
KHOLINAR_STRATA = [state(f"minecraft:{c}") for c in ("terracotta", "white_terracotta", "red_terracotta", "light_gray_terracotta",
                                                    "yellow_terracotta", "terracotta", "white_terracotta", "orange_terracotta")]

F = {
    "rockbuds_sparse": feature("rockbuds_sparse", patch(simple(ROCKBUD), 6, 6, ROCKBUD), on_surface(1)),
    **{n: feature(n, patch(simple(STONEGRASS), 32, 4, STONEGRASS), on_surface(k)) for _, n, k in STONEGRASS_TIERS},
    "rockbuds_plains": feature("rockbuds_plains", patch(simple(ROCKBUD), 16, 6, ROCKBUD), on_surface(2)),
    "vinebuds": feature("vinebuds", patch(simple(VINEBUD), 10, 4, VINEBUD), on_surface(1)),
    "vinebuds_sparse": feature("vinebuds_sparse", patch(simple(VINEBUD), 6, 4, VINEBUD), rare_surface(3)),
    "prickletac_crem": feature("prickletac_crem", prickletac(f"{NS}:hardened_crem"), rare_surface(6)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "prickletac_stone": feature("prickletac_stone", prickletac("minecraft:stone"), rare_surface(8)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "prickletac_tuff": feature("prickletac_tuff", prickletac("minecraft:tuff"), rare_surface(8)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "rockbuds_field": feature("rockbuds_field", patch(simple(ROCKBUD), 40, 7, ROCKBUD), on_surface(4)),
    "crem_drifts": feature("crem_drifts", patch(CREM_LAYERS, 40, 6, state(f"{NS}:crem_layer", {"layers": "1"})), on_surface(3)),
    "crem_drifts_thick": feature("crem_drifts_thick", patch(CREM_LAYERS, 64, 7, state(f"{NS}:crem_layer", {"layers": "1"})), on_surface(8)),
    "boulders": feature("boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:tuff")}}, rare_surface(5)),
    # shalebark (reworked 2026-12-09, Aaron: like sea pickles, mostly on the sides): shelves on chasm and plateau walls;
    # each cluster one muted colour, so a plateau reads as patches of growth, not confetti
    "shalebark_clusters": feature("shalebark_clusters", shalebark_clusters(), on_walls(10)),
    "shalebark_sparse": feature("shalebark_sparse", shalebark_clusters(), on_walls(2)),
    "azish_scrub": feature("azish_scrub", patch(weighted([(state(f"{NS}:azish_scrub"), 5), (state(f"{NS}:dead_prickletac"), 1)]),
                                                24, 6, state(f"{NS}:azish_scrub")), on_surface(2)),
    "azish_boulders": feature("azish_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(f"{NS}:azish_stone")}}, rare_surface(8)),
    "redrock_boulders": feature("redrock_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(f"{NS}:redrock")}}, rare_surface(4)),
    "shale_boulders": feature("shale_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(f"{NS}:frostland_shale")}}, rare_surface(6)),
    "chasmvine": feature("chasmvine", {"type": "minecraft:block_column", "config": {
        "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 8},
                    "provider": simple(state(f"{NS}:chasmvine"))}],
        "direction": "down", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
        "prioritize_tip": False}}, under_ceiling(48)),
    "chasm_moss": feature("chasm_moss", patch(weighted([(state(f"{NS}:rock_moss_carpet"), 6), (state("minecraft:fern"), 1),
                                                        (state("minecraft:short_grass"), 1)]), 64, 7, state(f"{NS}:rock_moss_carpet"), sturdy_below=True), on_surface(6)),
    "chasm_vines": feature("chasm_vines", {"type": "minecraft:vines", "config": {}}, in_depth(140)),
    "chasm_lichen": feature("chasm_lichen", {"type": "minecraft:multiface_growth", "config": {
        "block": "minecraft:glow_lichen", "search_range": 20, "can_place_on_floor": False, "can_place_on_ceiling": True,
        "can_place_on_wall": True, "chance_of_spreading": 0.5,
        "can_be_placed_on": ["minecraft:tuff", "minecraft:stone", "minecraft:terracotta", "minecraft:orange_terracotta",
                             "minecraft:yellow_terracotta", "minecraft:brown_terracotta", "minecraft:red_terracotta",
                             "minecraft:white_terracotta", "minecraft:light_gray_terracotta", "minecraft:dripstone_block",
                             "minecraft:packed_mud", f"{NS}:crem", f"{NS}:dried_crem", f"{NS}:hardened_crem"]}}, in_depth(40)),
    # small clay-bottomed pools, vanilla's lush-cave pool feature: it stays near its chunk (minecraft:lake reaches two
    # chunks out and crashed feature generation, "Requested chunk unavailable")
    "chasm_pools": feature("chasm_pools", {"type": "minecraft:waterlogged_vegetation_patch", "config": {
        "replaceable": "#minecraft:moss_replaceable", "ground_state": simple(state("minecraft:clay")),
        "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {
            "to_place": simple(state("minecraft:seagrass"))}}, "placement": []},
        "surface": "floor", "depth": 2, "vertical_range": 5, "extra_bottom_block_chance": 0.5,
        "vegetation_chance": 0.15, "xz_radius": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 4},
        "extra_edge_column_chance": 0.4}}, rare_surface(4)),
    "stormseat_rubble": feature("stormseat_rubble", {"type": "minecraft:block_column", "config": {
        "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 5},
                    "provider": weighted([(state("minecraft:cracked_stone_bricks"), 3), (state("minecraft:stone_bricks"), 2),
                                          (state("minecraft:mossy_stone_bricks"), 1), (state(f"{NS}:crem"), 2)])}],
        "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
        "prioritize_tip": False}}, on_surface(6)),
}
# ------------------------------------------------------------------ the Purelake (docs/plans/roshar-regions/purelake.md)
# Mid-calf deep, glass-clear and warm; a rocky bed with holes and furrows it drains into in storms; rock outcrops near the
# shores; gnarled trees standing in the shallows with their roots in the holes; stagm tubers in the shallows.
LAKEBED = f"{NS}:lakebed_stone"
WATER_HERE = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_fluids", "fluids": "minecraft:water"}}
on_floor = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                      {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]
rare_floor = lambda chance: [{"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
                             {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]
def water_patch(block_provider, tries, spread, survive_state):
    """Like patch(), but into water on a solid bed (the block is waterlogged or lives in water)."""
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": spread, "y_spread": 1, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": block_provider}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:water"},
            {"type": "minecraft:would_survive", "state": survive_state},
            {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}]}}}
def gnarlroot(trunk_extra, root_len):
    """A gnarlroot: a short crooked trunk that branches, on a skirt of roots reaching down through the water into
    the bed (vanilla's mangrove placers, with our blocks; the roots are the log itself)."""
    log = state(f"{NS}:gnarlroot_log", {"axis": "y"})
    return {"type": "minecraft:tree", "config": {
        "trunk_provider": simple(log),
        "trunk_placer": {"type": "minecraft:upwards_branching_trunk_placer", "base_height": 2, "height_rand_a": 1,
                         "height_rand_b": trunk_extra, "extra_branch_steps": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 3},
                         "place_branch_per_log_probability": 0.45,
                         "extra_branch_length": {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 1},
                         "can_grow_through": [f"{NS}:gnarlroot_log", f"{NS}:gnarlroot_fronds", "minecraft:water"]},
        "foliage_provider": simple(state(f"{NS}:gnarlroot_fronds", {"persistent": "false", "distance": "1", "waterlogged": "false"})),
        "foliage_placer": {"type": "minecraft:random_spread_foliage_placer", "radius": 2, "offset": 0, "foliage_height": 2,
                           "leaf_placement_attempts": 40},
        "root_placer": {"type": "minecraft:mangrove_root_placer",
                        "trunk_offset_y": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 2},
                        "root_provider": simple(log),
                        "mangrove_root_placement": {"can_grow_through": [f"{NS}:gnarlroot_log", "minecraft:water", f"{NS}:ribbonfrond"],
                                                    "muddy_roots_in": [], "muddy_roots_provider": simple(log),
                                                    "max_root_width": 6, "max_root_length": root_len, "random_skew_chance": 0.3}},
        "dirt_provider": simple(state(LAKEBED)),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
        "decorators": [], "ignore_vines": True, "force_dirt": False}}
STAGM = state(f"{NS}:stagm", {"waterlogged": "true"})
F.update({
    # drain holes: little shafts down into the bed, a few blocks deep, full of water
    "drainholes": feature("drainholes", {"type": "minecraft:random_patch", "config": {"tries": 5, "xz_spread": 1, "y_spread": 0, "feature": {
        "feature": {"type": "minecraft:block_column", "config": {
            "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 7},
                        "provider": simple(state("minecraft:water", {"level": "0"}))}],
            "direction": "down", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": [LAKEBED, "minecraft:gravel", f"{NS}:crem", LOESS]},
            "prioritize_tip": False}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_fluids", "offset": [0, 1, 0], "fluids": "minecraft:water"}}]}}},
        rare_floor(2) + [WATER_HERE, {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}]),
    # furrows in the bed (canon: the bed is holed and furrowed, OB 92): winding grooves under the water, east-west (ours)
    "lakebed_furrows": feature("lakebed_furrows", {"type": f"{NS}:lakebed_furrow", "config": {
        "floor": state("minecraft:gravel"), "floor_chance": 0.3, "min_furrows": 1, "max_furrows": 3,
        "min_length": 8, "max_length": 22, "max_depth": 2}},
        [{"type": "minecraft:rarity_filter", "chance": 2}, {"type": "minecraft:biome"}]),
    # rock outcrops breaking the surface (more by the shores in the books; here spread thin over the whole lake)
    "lake_outcrops": feature("lake_outcrops", {"type": "minecraft:forest_rock", "config": {"state": state(LAKEBED)}}, rare_floor(7) + [WATER_HERE]),
    "gnarlroot_shallows": feature("gnarlroot_shallows", gnarlroot(3, 9), rare_floor(5) + [WATER_HERE]),
    "gnarlroot_shore": feature("gnarlroot_shore", gnarlroot(2, 5), rare_surface(9)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "stagm_shallows": feature("stagm_shallows", water_patch(simple(STAGM), 12, 3, STAGM), on_floor(1)),
    "stagm_shore": feature("stagm_shore", patch(simple(state(f"{NS}:stagm", {"waterlogged": "false"})), 6, 3, state(f"{NS}:stagm")), rare_surface(4)),
    # thin beds of it here and there, not a meadow (the open lake is placid and empty)
    "ribbonfrond": feature("ribbonfrond", water_patch(simple(state(f"{NS}:ribbonfrond")), 10, 3, state(f"{NS}:ribbonfrond")), rare_floor(2)),
    "lakebed_pebbles": feature("lakebed_pebbles", water_patch(simple(state(f"{NS}:lakebed_pebbles", {"waterlogged": "true"})), 8, 4,
                                                              state(f"{NS}:lakebed_pebbles", {"waterlogged": "true"})), on_floor(2)),
    "lake_boulders": feature("lake_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(LAKEBED)}}, rare_surface(10)),
})
# ------------------------------------------------------------------ Shinovar (docs/plans/roshar-regions/shinovar.md)
# Soil and grass that never pulls in, straight-trunked leafy trees dotted over the plains, Earth's animals; strawberries
# are its rare treat. Walking on stone is profane to the Shin, and a family keeps its own boulder (Wind and Truth): lone
# boulders sit in the grass, left alone.
SHIN_TREES = {"type": "minecraft:random_selector", "config": {"features": [
    {"feature": "minecraft:birch_checked", "chance": 0.3}, {"feature": "minecraft:fancy_oak_checked", "chance": 0.12}],
    "default": "minecraft:oak_checked"}}
SHIN_FOREST = {"type": "minecraft:random_selector", "config": {"features": [
    {"feature": "minecraft:pine_checked", "chance": 0.3}, {"feature": "minecraft:dark_oak_checked", "chance": 0.12},
    {"feature": "minecraft:oak_checked", "chance": 0.1}], "default": "minecraft:spruce_checked"}}
F.update({
    "shin_trees": feature("shin_trees", SHIN_TREES, [{"type": "minecraft:count", "count": {"type": "minecraft:weighted_list", "distribution": [
        {"data": 0, "weight": 6}, {"data": 1, "weight": 3}, {"data": 3, "weight": 1}]}}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]),
    "wild_strawberries": feature("wild_strawberries", patch(simple(state(f"{NS}:strawberry_plant", {"age": "3"})), 24, 4,
                                                            state(f"{NS}:strawberry_plant", {"age": "0"})), rare_surface(10)),
    "shin_boulders": feature("shin_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:stone")}}, rare_surface(24)),
    # the forest belt at the Misted Mountains' foot (canon, Wind and Truth: forest by the mountains, rolling grassy hills
    # further out; its trees are our guess: Earth's mountain conifers with some dark oak), thinning out westward over
    # about ten map pixels from the foothills, ferns under it
    "shin_forest": feature("shin_forest", SHIN_FOREST, [{"type": "minecraft:count", "count": 7}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"},
        {"type": f"{NS}:biome_to_west", "biome": f"{NS}:misted_foothills", "distance": 640, "step": 32, "east": True}]),
    "shin_forest_ferns": feature("shin_forest_ferns", patch(simple(state("minecraft:fern")), 32, 6, state("minecraft:fern")),
        [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}, {"type": f"{NS}:biome_to_west", "biome": f"{NS}:misted_foothills", "distance": 640, "step": 32, "east": True}]),
})
# grazing country (Szeth's father trained shepherds): flocks of sheep most of all
SHIN_ANIMALS = [("minecraft:horse", 5, 2, 6), ("minecraft:chicken", 8, 2, 4), ("minecraft:pig", 6, 2, 4),
                ("minecraft:sheep", 16, 3, 6), ("minecraft:cow", 5, 2, 4)]
CREATURES["shinovar"] = SHIN_ANIMALS
# Marat's disc creatures (canon, Coppermind: Marat) graze the grain: entity/MaratDisc, block/MaratPolypBlock
CREATURES["marat_steppe"] = CREATURES["marat_steppe"] + [(f"{NS}:marat_disc", 10, 2, 4)]
# kurls (canon, WoR 41: crab-tortoise crustaceans the size of a small axehound, none round the Shattered Plains; where
# else they live is our guess): rocky hill country west of the Plains, singly or in pairs
KURL_SPAWN = (f"{NS}:kurl", 5, 1, 2)
# minks (canon: one of the few mammals that took hold on Roshar; where they live is our guess): rocky, rainy country
# with prey (cremlings, lurgs, haspers)
MINK_SPAWN = (f"{NS}:mink", 3, 1, 2)
# whitespines (canon: a den near Hearthstone in Alethkar attacked travellers, TWoK 31; elsewhere our guess): wild hill
# and forest country, a den of one to three
WHITESPINE_SPAWN = (f"{NS}:whitespine", 1, 1, 3)
for _b in ("alethkar", "unclaimed_hills", "natanatan", "northern_highlands", "jah_keved"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [WHITESPINE_SPAWN]
for _b in ("alethkar", "unclaimed_hills", "jah_keved", "herdaz_crags", "natanatan", "steen_coast", "thaylen_highlands",
           "kharbranth_cliffs", "purelake_shores"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [MINK_SPAWN]
for _b in ("unclaimed_hills", "jah_keved", "northern_highlands", "herdaz_crags", "frostlands"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [KURL_SPAWN]
# prickleshells (canon, Coppermind: a six-legged, turtle-shaped animal with a spiked shell, from a picture of a Veden
# garden): Jah Keved's gardens and hills, one to three
CREATURES["jah_keved"] = CREATURES["jah_keved"] + [(f"{NS}:prickleshell", 4, 1, 3)]
# larkins (canon: very rare, thought gone with Aimia's scouring; their ancestral home is Akinah, on Aimia): seldom, one
# at a time, in Aimia only
CREATURES["aimia"] = (CREATURES.get("aimia") or []) + [(f"{NS}:larkin", 1, 1, 1)]
# livestock in farm country: gumfrem (canon, OB 10: a chull-like pasture animal kept for its small gemheart; our herds) and
# pigs (canon: Roshar has pigs, hogshide is common leather) on the farmland variants, a few gumfrem wild in Jah Keved
GUMFREM_SPAWN = (f"{NS}:gumfrem", 6, 2, 4)
for _v in ("alethkar_farmland", "herdaz_lavis_terraces", "rira_lavis_fields"):
    VARIANTS[_v]["creatures"] = (VARIANTS[_v].get("creatures") or CREATURES.get(VARIANTS[_v]["parent"]) or []) + [
        GUMFREM_SPAWN, ("minecraft:pig", 5, 2, 4)]
CREATURES["jah_keved"] = CREATURES["jah_keved"] + [(f"{NS}:gumfrem", 2, 2, 3)]
# rats (canon: among the Earth-like animals that came with people): about the farms, a few in settled country and the
# warcamps' plains (where is our guess)
RAT_SPAWN = (f"{NS}:rat", 4, 2, 4)
for _v in ("alethkar_farmland", "herdaz_lavis_terraces", "rira_lavis_fields"):
    VARIANTS[_v]["creatures"] = VARIANTS[_v]["creatures"] + [RAT_SPAWN]
for _b in ("alethkar", "jah_keved", "kharbranth_cliffs", "shattered_plains", "thaylen_highlands", "azir_scrubland"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [(f"{NS}:rat", 2, 1, 3)]
# pass 83: thirteen land biomes (and their sub-biomes) had nothing but cremlings. Each gets animals from the roster that
# fit (all placements ours): kurls on Hexi's open highland, Horneater's warm foothills and the Reshi shore (they are
# amphibious); minks in the Misted foothills and Horneater's foothills, where there is rain and prey; rats about Emul's
# war-torn towns and Makabak's trade roads; chulls, Roshar's draught beasts, on the Makabak plains
for _b in ("hexi_highlands", "horneater_foothills", "reshi_coast"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [KURL_SPAWN]
for _b in ("misted_foothills", "horneater_foothills"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [MINK_SPAWN]
for _b in ("emul_rocklands", "makabak_plains"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [(f"{NS}:rat", 2, 1, 3)]
CREATURES["makabak_plains"] = CREATURES["makabak_plains"] + [CHULL]
# pass 104: the warm wet isles and Babatharnam's jungle had no creatures at all (placements ours): kurls, amphibious
# crab-tortoises, on the Reshi isles, the Uncharted isles' shores and in the jungle; minks after the jungle's small prey
for _b in ("reshi_isles", "babatharnam_jungle", "uncharted_isles"):
    CREATURES[_b] = (CREATURES.get(_b) or []) + [KURL_SPAWN]
CREATURES["babatharnam_jungle"] = CREATURES["babatharnam_jungle"] + [MINK_SPAWN]
# Aaron 2026-12-21: "Optionally add the LOTR boars if lotr is installed." Wild boars (lotr_port:wild_boar) join the pigs
# in the farm country, through a biome modifier that loads only when the LOTR port is present (stormlight never depends
# on lotr). Numbers: (weight, min, max)
LOTR_BOARS = {"biomes": ["alethkar_farmland", "herdaz_lavis_terraces", "jah_keved"], "weight": 3, "min": 1, "max": 3}
write(os.path.join(DATA, "neoforge", "biome_modifier", "lotr_boars.json"), {
    "neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "lotr_port"}],
    "type": "neoforge:add_spawns",
    "biomes": [f"{NS}:{b}" for b in LOTR_BOARS["biomes"]],
    "spawners": {"type": "lotr_port:wild_boar", "weight": LOTR_BOARS["weight"],
                 "minCount": LOTR_BOARS["min"], "maxCount": LOTR_BOARS["max"]}})

# ------------------------------------------------------------------ the Reshi Isles (docs/plans/roshar-regions/reshi.md)
# Many "islands" are living greatshells: their ground is carapace, green with lichen and crusted with small rockbuds,
# rising in sharp spines (Relu-na: mountainous, very green, peaks and ledges between the plates). Frondtrees (tall, straight, a crown of fronds) and tidecup rosettes; the warm Reshi Sea round them.
CARAPACE = f"{NS}:greatshell_carapace"
# Rosharan trees (Aaron 2026-12-21: wood comes from very sturdy, stone-like plants that are short and stubby): the
# storm_tree feature (world/StormTreeFeature) grows a squat trunk patched with stone crust, roots that flare out and
# grip the rock, thick limbs reaching out to the lee and flat pads of leaves shorn off on the windward side
def storm_tree(trunk, leaves, height, limbs, limb_len, pad, girth=1, crust=None, crust_chance=0.0, lean=0.1,
               roots=(2, 4), root_len=(1, 3), rise=0.3, lee_bias=0.6, start=0.5, lee_shift=1, cut=1, domed=True):
    rng = lambda lo, hi: lo if lo == hi else {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}
    cfg = {"trunk": state(trunk, {"axis": "y"}), "leaves": leaves, "height": rng(*height), "girth": girth, "lean": lean,
           "roots": {"count": rng(*roots), "length": rng(*root_len)},
           "limbs": {"count": rng(*limbs), "length": rng(*limb_len), "rise": rise, "lee_bias": lee_bias, "start": start},
           "pads": {"radius": rng(*pad), "lee_shift": lee_shift, "windward_cut": cut, "domed": domed}}
    if crust:
        cfg["crust"] = state(crust); cfg["crust_chance"] = crust_chance
    return {"type": f"{NS}:storm_tree", "config": cfg}
def frondtree(ground):
    """Reshi frondtrees, squat (storm_tree): long low limbs out from a carapace-crusted bole, a fan of fronds at each
    end; the isles' storms are gentler, so the limbs reach out on every side."""
    return storm_tree(f"{NS}:frondtree_log", simple(state(f"{NS}:frondtree_fronds", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
        height=(3, 5), limbs=(3, 5), limb_len=(2, 3), pad=(1, 2), crust=ground, crust_chance=0.15, roots=(2, 4),
        root_len=(1, 3), rise=0.35, lee_bias=0.4, cut=2, domed=False)
F.update({
    "carapace_spines": feature("carapace_spines", {"type": "minecraft:block_column", "config": {
        "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 8}, "provider": simple(state(CARAPACE))}],
        "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", f"{NS}:stonegrass"]},
        "prioritize_tip": False}}, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "frondtrees": feature("frondtrees", frondtree(CARAPACE),
        [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
         {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, SOLID_BELOW, {"type": "minecraft:biome"}]),
    "frondtrees_coast": feature("frondtrees_coast", frondtree("minecraft:sandstone"), rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "tidecups": feature("tidecups", patch(simple(state(f"{NS}:tidecup")), 20, 5, state(f"{NS}:tidecup")), on_surface(2)),
})
REGION_WARM_SEA = {"water": (64, 196, 206), "water_fog": (20, 92, 110)}

# ------------------------------------------------------------------ the Frostlands (docs/plans/roshar-regions/frostlands.md)
# Cold and sparse, more growing than on the Plains but little; laits (hollows sheltered by rock outcrops) burst with
# colourful growth. Both lait features follow the same broad noise, so their rocks and their plants come together.
LAIT_PLACE = lambda n, step: [{"type": "minecraft:noise_threshold_count", "noise_level": 0.55, "below_noise": 0, "above_noise": n},
                              {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
                              {"type": "minecraft:biome"}]
LAIT_PLANTS = weighted([(state(f"{NS}:shalebark_fan_rose"), 3), (state(f"{NS}:shalebark_fan_gold"), 3), (state(f"{NS}:shalebark_fan_blue"), 2),
                        (state(f"{NS}:shalebark_fan_ember"), 2), (ROCKBUD, 4), (VINEBUD, 3)])
F.update({
    "lait_outcrops": feature("lait_outcrops", {"type": "minecraft:forest_rock", "config": {"state": state(f"{NS}:frostland_shale")}}, LAIT_PLACE(3, 0)),
    "lait_growth": feature("lait_growth", patch(LAIT_PLANTS, 48, 6, ROCKBUD), LAIT_PLACE(6, 0)),
    # stonegrass gathered in the lee of rocks (canon, WoR 17: in the Frostlands it grows thick only where a rock breaks
    # the storm): tufts only within three blocks west of shale, elsewhere the cold rock stays nearly bare
    "frost_lee_stonegrass": feature("frost_lee_stonegrass", {"type": "minecraft:random_patch", "config": {"tries": 160, "xz_spread": 7, "y_spread": 3,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(STONEGRASS)}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
                        {"type": "minecraft:any_of", "predicates": [
                            {"type": "minecraft:matching_blocks", "offset": [d, dy, 0], "blocks": f"{NS}:frostland_shale"}
                            for d in (1, 2, 3) for dy in (0, 1)]}]}}]}}},
        [{"type": "minecraft:count", "count": 6}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]),
    "rimefrost": feature("rimefrost", {"type": "minecraft:multiface_growth", "config": {
        "block": f"{NS}:rimefrost", "search_range": 12, "can_place_on_floor": False, "can_place_on_ceiling": False,
        "can_place_on_wall": True, "chance_of_spreading": 0.6,
        "can_be_placed_on": [f"{NS}:frostland_shale", "minecraft:stone", "minecraft:tuff"]}},
        [{"type": "minecraft:count", "count": 20}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform", "min_inclusive": -3, "max_inclusive": 3}},
         {"type": "minecraft:biome"}]),
    # frostleaf (canon, WoR 17: the Frostlands' hardy plants shed leaves easily that root as new shoots; name and look
    # are ours): small scattered stands of bushes with a few fallen leaves about them, on the shale
    "frostleaf_stands": feature("frostleaf_stands", patch(simple(state(f"{NS}:frostleaf")), 18, 4, state(f"{NS}:frostleaf")), rare_surface(5)),
    "frostleaf_litter": feature("frostleaf_litter", patch(simple(state(f"{NS}:frostleaf_fallen")), 10, 5, state(f"{NS}:frostleaf_fallen")), rare_surface(5)),
    # crustspine (canon, WoR: common in the southern Frostlands, tall as a wagon seat): stalks 2-4 high in loose thickets,
    # densest in the south (a near_point on the Frostlands' southern third, fading north)
    "crustspine": feature("crustspine", {"type": "minecraft:random_patch", "config": {"tries": 20, "xz_spread": 5, "y_spread": 1, "feature": {
        "feature": {"type": "minecraft:block_column", "config": {
            "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 4}, "provider": simple(state(f"{NS}:crustspine"))}],
            "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", "minecraft:snow"]},
            "prioritize_tip": False}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
            {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}]}}},
        rare_surface(6)[:-1] + [{"type": f"{NS}:near_point", "x": 3060, "z": 18240, "radius": 3200, "fade": 4000}, {"type": "minecraft:biome"}]),
    "frost_snow": feature("frost_snow", patch(simple(state("minecraft:snow", {"layers": "1"})), 24, 5, state("minecraft:snow", {"layers": "1"})), rare_surface(2)),
})
# ------------------------------------------------------------------ Alethkar (docs/plans/roshar-regions/alethkar.md)
# Markel trees: bark coated with stone, branches thick as a man's leg, broad clam-shaped leaves that open and close,
# up to about 16 feet (so about five blocks); snarlbrush in dense thickets round their bases. The thicket is its own feature after the trees: snarlbrush only where a markel trunk stands within two.
MARKEL = storm_tree(f"{NS}:markel_log", simple(state(f"{NS}:markel_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
    height=(3, 4), limbs=(2, 4), limb_len=(1, 3), pad=(1, 2), girth=2, crust="minecraft:tuff", crust_chance=0.2,
    roots=(3, 5), root_len=(2, 3), rise=0.25, lee_bias=0.6, lean=0.0)
# (canon: stone-coated bark, branches as thick as a man's leg, broad clam-shaped leaves: thick low limbs, stony crust)
NEAR_MARKEL = {"type": "minecraft:any_of", "predicates": [
    {"type": "minecraft:matching_blocks", "offset": [dx, 0, dz], "blocks": f"{NS}:markel_log"}
    for dx in range(-2, 3) for dz in range(-2, 3) if (dx, dz) != (0, 0) and abs(dx) + abs(dz) <= 3]}
SNARL = state(f"{NS}:snarlbrush")
HASPER = state(f"{NS}:hasper_cluster", {"down": "true", "up": "false", "north": "false", "south": "false", "east": "false",
                                       "west": "false", "waterlogged": "false"})
SONGLING_BIOMES = ("alethkar", "unclaimed_hills", "jah_keved", "kharbranth_cliffs", "herdaz_crags", "central_highlands",
                   "northern_highlands")
# graspers (canon, TWoK 57: in holes, eating cremlings): where cremlings are many and the rock bare (our choice)
GRASPER_BIOMES = ("shattered_plains_chasm", "unclaimed_hills", "alethkar", "natanatan", "central_highlands")
HASPER_BIOMES = ("alethkar", "jah_keved", "purelake_shores", "steen_coast", "thaylen_highlands", "kharbranth_cliffs",
                 "reshi_coast", "herdaz_crags", "rira_woods", "iri_plains")
F.update({
    # hasper clusters on the ground's rock (block/HasperBlock spreads them in the rain)
    # songlings on the lee faces of boulders and outcrops (canon: held to rock walls)
    "songlings": feature("songlings", {"type": f"{NS}:faced_crust", "config": {
        "block": state(f"{NS}:songling", {"down": "false", "up": "false", "north": "false", "south": "false", "east": "false",
                                          "west": "false", "waterlogged": "false"}), "side": "west", "spread": 4, "tries": 8}},
        rare_surface(4)),
    "graspers": feature("graspers", {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:grasper", {"extended": "false"}))}},
        rare_surface(2) + [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
            {"type": "minecraft:would_survive", "state": state(f"{NS}:grasper", {"extended": "false"})}]}}]),
    "hasper_clusters": feature("hasper_clusters", {"type": f"{NS}:faced_crust", "config": {
        "block": HASPER, "side": "up", "spread": 3, "tries": 10}}, rare_surface(3)),
    "markel_trees": feature("markel_trees", MARKEL, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "snarlbrush_thickets": feature("snarlbrush_thickets", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 3, "y_spread": 1, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(SNARL)}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, {"type": "minecraft:would_survive", "state": SNARL}, NEAR_MARKEL]}}]}}},
        on_surface(14)),
    "snarlbrush_scrub": feature("snarlbrush_scrub", patch(simple(SNARL), 10, 4, SNARL), on_surface(1)),
    # vivim (canon: trees that wind their branches together into an almost impenetrable wall, OB 10; Coppermind: a
    # vivim forest in a valley Kaladin flies over leaving Hearthstone, in Alethkar). Canon calls them trees; ours are
    # kept to low tangled hedges across the storms' path by the no-tall-trees-outside-Shinovar rule (world/
    # VivimThicketFeature; the hedge shape, the lee leaves and the colours are ours)
    # Bavland's mines (canon, TWoK Interlude 3: a small land bordering Jah Keved south-west of the Horneater Peaks, with
    # many small mines and villages; the shaft heads are ours: world/MineHeadFeature). Round its middle (found with
    # RosharMap: Jah Keved ground 4-6 km south-west of the Peaks' centre)
    # Bavland's dusty, ore-rich ground (jahkeved.md; canon: a small land of many mines, TWoK Interlude 3; the dust and the
    # ore at the surface are ours): patches of coarse dirt, gravel and tuff round the mines, some with iron and copper showing
    # the Misted Mountains' windward side (canon: the storms are harsher on the range's eastern side, which faces
    # them; how that looks is ours): east of the peaks the foothills' moss and soil are scoured to bare stone and gravel
    "misted_scour": feature("misted_scour", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": {"type": "minecraft:weighted_state_provider", "entries": [
            {"weight": 8, "data": state("minecraft:stone")}, {"weight": 5, "data": state("minecraft:gravel")},
            {"weight": 4, "data": state("minecraft:andesite")}, {"weight": 2, "data": state("minecraft:cobblestone")},
            {"weight": 2, "data": state("minecraft:tuff")}]}, "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:grass_block", "minecraft:moss_block", f"{NS}:rock_moss", "minecraft:dirt",
                                                                    "minecraft:podzol", f"{NS}:stonegrass", "minecraft:andesite"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 7}, "half_height": 1}},
        [{"type": "minecraft:count", "count": 5}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"},
         {"type": f"{NS}:biome_to_west", "biome": f"{NS}:misted_mountains", "distance": 1280, "step": 64}]),
    "bavland_dust": feature("bavland_dust", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": {"type": "minecraft:weighted_state_provider", "entries": [
            {"weight": 10, "data": state("minecraft:coarse_dirt")}, {"weight": 6, "data": state("minecraft:gravel")},
            {"weight": 4, "data": state("minecraft:tuff")}, {"weight": 3, "data": state("minecraft:packed_mud")},
            {"weight": 1, "data": state("minecraft:iron_ore")}, {"weight": 1, "data": state("minecraft:copper_ore")}]}, "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:andesite", "minecraft:stone", "minecraft:terracotta", f"{NS}:stonegrass", f"{NS}:crem", f"{NS}:hardened_crem"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 7}, "half_height": 1}},
        [{"type": "minecraft:count", "count": 3}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1},
         {"type": f"{NS}:near_point", "x": -15300, "z": 9400, "radius": 2200, "fade": 1500}, {"type": "minecraft:biome"}]),
    "bavland_mines": feature("bavland_mines", {"type": f"{NS}:mine_head", "config": {
        "post": state("minecraft:spruce_log", {"axis": "y"}), "lining": state("minecraft:spruce_planks"),
        "fence": state("minecraft:spruce_fence", {"east": "false", "north": "false", "south": "false", "west": "false", "waterlogged": "false"}),
        "ladder": state("minecraft:ladder", {"facing": "south", "waterlogged": "false"}),
        "spoil": [state("minecraft:gravel"), state("minecraft:tuff"), state("minecraft:coarse_dirt"), state("minecraft:cobblestone")],
        "ore": [state("minecraft:iron_ore"), state("minecraft:copper_ore"), state("minecraft:coal_ore")],
        "min_depth": 8, "max_depth": 14, "ore_chance": 0.12}},
        rare_surface(4)[:-1] + [{"type": f"{NS}:near_point", "x": -15300, "z": 9400, "radius": 2200, "fade": 1500}, {"type": "minecraft:biome"}]),
    # Rira's mines (canon, Fandom/Coppermind: Rira farms, fishes and mines, with mountains in the north-east): Bavland's
    # mine heads in dark wood among the north-eastern woods, spoil of dark stone, copper and gold in it (ours)
    "rira_mines": feature("rira_mines", {"type": f"{NS}:mine_head", "config": {
        "post": state("minecraft:dark_oak_log", {"axis": "y"}), "lining": state("minecraft:dark_oak_planks"),
        "fence": state("minecraft:dark_oak_fence", {"east": "false", "north": "false", "south": "false", "west": "false", "waterlogged": "false"}),
        "ladder": state("minecraft:ladder", {"facing": "south", "waterlogged": "false"}),
        "spoil": [state("minecraft:cobbled_deepslate"), state("minecraft:gravel"), state("minecraft:tuff"), state("minecraft:mud")],
        "ore": [state("minecraft:copper_ore"), state("minecraft:gold_ore"), state("minecraft:iron_ore")],
        "min_depth": 8, "max_depth": 14, "ore_chance": 0.12}},
        rare_surface(14)[:-1] + [{"type": f"{NS}:near_point", "x": -41800, "z": -10400, "radius": 2400, "fade": 1400}, {"type": "minecraft:biome"}]),
    "vivim_thickets": feature("vivim_thickets", {"type": f"{NS}:vivim_thicket", "config": {
        "branch": state(f"{NS}:vivim"), "leaves": state(f"{NS}:vivim_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
        "min_length": 6, "max_length": 14, "min_height": 2, "max_height": 3, "max_thickness": 3, "fill": 0.6, "leaf_chance": 0.25}},
        rare_surface(9)),
})

# ------------------------------------------------------------------ the Horneater Peaks (docs/plans/roshar-regions/horneater.md)
# Dark grey slate, clean of crem (the peaks rise above where crem builds up); warm for their height round big warm
# emerald lakes (each peak's crater in canon), with steam vents and moss, grass beside them; beyond, ice fields and
# powder snow left by the storms.
SLATE = f"{NS}:horneater_slate"
# near a warm pool: water within about eight blocks, a block or two down (the pools are sunk into the slate)
NEAR_POOL = {"type": "minecraft:any_of", "predicates": [
    {"type": "minecraft:matching_fluids", "offset": [dx, dy, dz], "fluids": ["minecraft:water"]}
    for dx in range(-8, 9, 2) for dz in range(-8, 9, 2) for dy in (-1, -2) if 2 <= max(abs(dx), abs(dz))]}
LAKEFRUIT = {"type": "minecraft:tree", "config": {
    "trunk_provider": simple(state(f"{NS}:lakefruit_log", {"axis": "y"})),
    "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 2, "height_rand_a": 1, "height_rand_b": 0},
    "foliage_provider": simple(state(f"{NS}:lakefruit_leaves", {"persistent": "false", "distance": "1", "waterlogged": "false"})),
    "foliage_placer": {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 2},
    "dirt_provider": simple(state(SLATE)),
    "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
    "decorators": [{"type": "minecraft:attached_to_leaves", "probability": 0.15, "exclusion_radius_xz": 1, "exclusion_radius_y": 0,
                    "required_empty_blocks": 1, "block_provider": simple(state(f"{NS}:lakefruit")), "directions": ["down"]}],
    "ignore_vines": True, "force_dirt": False}}
F.update({
    "emerald_pools": feature("emerald_pools", {"type": "minecraft:waterlogged_vegetation_patch", "config": {
        "replaceable": f"#{NS}:pool_replaceable", "ground_state": simple(state(SLATE)),
        "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state("minecraft:seagrass"))}}, "placement": []},
        "surface": "floor", "depth": 3, "vertical_range": 5, "extra_bottom_block_chance": 0.3, "vegetation_chance": 0.0,
        "xz_radius": {"type": "minecraft:uniform", "min_inclusive": 7, "max_inclusive": 12}, "extra_edge_column_chance": 0.5}},
        rare_surface(16)),
    # the warm ring (canon, WoR 46: the lakes' warmth keeps a pocket of grass and fruit trees that wouldn't grow so high):
    # thick stonegrass and lakefruit trees (our own fruit tree: canon names none) only within about eight blocks of a pool
    "lakefruit_trees": feature("lakefruit_trees", LAKEFRUIT, [{"type": "minecraft:count", "count": 8}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:block_predicate_filter", "predicate": NEAR_POOL},
        SOLID_BELOW, {"type": "minecraft:biome"}]),
    "warm_ring_grass": feature("warm_ring_grass", {"type": "minecraft:random_patch", "config": {"tries": 96, "xz_spread": 7, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(STONEGRASS)}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}, NEAR_POOL]}}]}}},
        [{"type": "minecraft:count", "count": 6}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "pool_moss": feature("pool_moss", {"type": "minecraft:random_patch", "config": {"tries": 40, "xz_spread": 7, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:rock_moss_carpet"))}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
            {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
            {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:matching_fluids", "offset": o, "fluids": "minecraft:water"}
                                                         for o in ([1, -1, 0], [-1, -1, 0], [0, -1, 1], [0, -1, -1], [2, -1, 0], [-2, -1, 0], [0, -1, 2], [0, -1, -2])]}]}}]}}},
        on_surface(6)),
    "steam_vents": feature("steam_vents", {"type": "minecraft:random_patch", "config": {"tries": 16, "xz_spread": 6, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state("minecraft:magma_block"))}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": [SLATE, "minecraft:snow_block", "minecraft:tuff"]},
            {"type": "minecraft:matching_blocks", "offset": [0, 1, 0], "blocks": ["minecraft:air", "minecraft:moss_carpet", f"{NS}:rock_moss_carpet"]},
            {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:matching_fluids", "offset": o, "fluids": "minecraft:water"}
                                                         for o in ([2, 0, 0], [-2, 0, 0], [0, 0, 2], [0, 0, -2], [3, 0, 0], [-3, 0, 0], [0, 0, 3], [0, 0, -3])]}]}}]}}},
        [{"type": "minecraft:count", "count": 4}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    "ice_fields": feature("ice_fields", {"type": "minecraft:random_patch", "config": {"tries": 64, "xz_spread": 7, "y_spread": 1, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": weighted([(state("minecraft:packed_ice"), 4), (state("minecraft:blue_ice"), 1)])}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": ["minecraft:snow_block", SLATE]},
            {"type": "minecraft:matching_blocks", "offset": [0, 1, 0], "blocks": ["minecraft:air", "minecraft:powder_snow"]}]}}]}}},
        rare_surface(4)[:-1] + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    "slate_boulders": feature("slate_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(SLATE)}}, rare_surface(4)),
    # Unkalaki hamlets (canon: villages cluster by the vents and round the warm crater lakes; the huts are our guess):
    # domed huts of piled slate round a pool, doors toward the water, a cook pot and a lantern by each door
    "unkalaki_towns": feature("unkalaki_towns", {"type": f"{NS}:unkalaki_town", "config": {
        "wall": state(SLATE), "cap": state("minecraft:polished_deepslate"),
        "pot": state("minecraft:water_cauldron", {"level": "3"}),
        "lamp": state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}), "min_huts": 3, "max_huts": 5}},
        [{"type": "minecraft:rarity_filter", "chance": 3}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    "powder_drifts": feature("powder_drifts", patch(simple(state("minecraft:powder_snow")), 12, 3, state("minecraft:powder_snow")), rare_surface(6)),
})
write(os.path.join(DATA, "tags", "block", "pool_replaceable.json"), {"values": ["#minecraft:base_stone_overworld",
      "minecraft:snow_block", "minecraft:snow", "minecraft:powder_snow", f"{NS}:stonegrass", f"{NS}:crem", f"{NS}:dried_crem", f"{NS}:hardened_crem", LOESS]})
HORNEATER_LOOK = {"water": (40, 186, 120), "water_fog": (12, 70, 50)}

# ------------------------------------------------------------------ Thaylenah (docs/plans/roshar-regions/thaylenah.md)
# A cool southern island where the highstorms come mild: white marble (Thaylen City's fame) in boulders on the grey
# andesite highlands and as the peaks' own rock; tall straight mastwood (guess: the timber of a wooden city and a
# shipbuilding people), and the soft growth a gentle storm allows: fingermoss waving on the rock, frillbloom fans.
MARBLE = f"{NS}:thaylen_marble"
MASTWOOD = storm_tree(f"{NS}:mastwood_log", simple(state(f"{NS}:mastwood_needles", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
    height=(4, 6), limbs=(3, 5), limb_len=(1, 3), pad=(1, 2), girth=2, crust="minecraft:andesite", crust_chance=0.12,
    roots=(3, 5), root_len=(2, 3), rise=0.2, lee_bias=0.85, start=0.4, lean=0.05, cut=1)
# (ours: a thick, squat bole for the shipwrights' timber, its limbs and pads combed out to the lee like a banner)
FINGERMOSS, FRILLBLOOM = state(f"{NS}:fingermoss"), state(f"{NS}:frillbloom")
GROVE = [{"type": "minecraft:noise_threshold_count", "noise_level": 0.5, "below_noise": 0, "above_noise": 2}]
F.update({
    "marble_boulders": feature("marble_boulders", {"type": "minecraft:forest_rock", "config": {"state": state(MARBLE)}}, rare_surface(3)),
    "mastwood_groves": feature("mastwood_groves", MASTWOOD, GROVE + on_surface(1)[1:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "mastwood_lone": feature("mastwood_lone", MASTWOOD, rare_surface(12)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "fingermoss": feature("fingermoss", patch(simple(FINGERMOSS), 12, 4, FINGERMOSS), rare_surface(2)),
    "frillbloom": feature("frillbloom", patch(simple(FRILLBLOOM), 12, 3, FRILLBLOOM), rare_surface(2)),
})
# ------------------------------------------------------------------ Jah Keved (docs/plans/roshar-regions/jahkeved.md)
# Temperate eastern backcountry: jella trees (crem-crusted trunks, bursts of long needle leaves in yellow, orange, red and
# pink), markels (canon: they grow in Jah Keved too), and rose-cream veden marble breaking the ground where the
# princedoms quarry it (House Davar's wealth came from marble deposits).
VEDEN_MARBLE = f"{NS}:veden_marble"
JELLA = storm_tree(f"{NS}:jella_log", weighted([(state(f"{NS}:jella_leaves_gold", {"persistent": "true", "distance": "7", "waterlogged": "false"}), 3),
                                    (state(f"{NS}:jella_leaves_rose", {"persistent": "true", "distance": "7", "waterlogged": "false"}), 2)]),
    height=(3, 4), limbs=(4, 6), limb_len=(1, 2), pad=(1, 2), girth=1, crust=f"{NS}:dried_crem", crust_chance=0.3,
    roots=(2, 3), root_len=(1, 2), rise=0.6, lee_bias=0.7, lee_shift=1, cut=1, domed=False)
# (canon: crem-crusted trunks and bursts of long needle leaves: many short limbs, each with a small burst)
# valaplumes (Coppermind: a Jah Keved tree with thin red leaves) and Eyes of Ishi (a spiky bush with large yellow
# flowers); both known only from a Vedeny garden picture, so where they grow is our guess: valaplumes as narrow
# plumes of red needles scattered through the country, Eyes of Ishi in loose clumps on open rock
VALAPLUME = storm_tree(f"{NS}:valaplume_log", simple(state(f"{NS}:valaplume_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
    height=(3, 4), limbs=(3, 4), limb_len=(1, 2), pad=(1, 2), girth=1, crust=None, roots=(2, 3), root_len=(1, 2),
    rise=0.7, lee_bias=0.7, start=0.4, cut=1)
# (Coppermind: thin red leaves; a plume of them on short climbing limbs, swept to the lee)
F.update({
    "valaplumes": feature("valaplumes", VALAPLUME, [{"type": "minecraft:rarity_filter", "chance": 2}, {"type": "minecraft:in_square"},
                          {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, SOLID_BELOW, {"type": "minecraft:biome"}]),
    "eyes_of_ishi": feature("eyes_of_ishi", patch(simple(state(f"{NS}:eyes_of_ishi")), 12, 4, state(f"{NS}:eyes_of_ishi")), rare_surface(3)),
    # lush (canon: woods that need a machete): jella groves where a broad noise is high, a jella or two everywhere else
    "jella_trees": feature("jella_trees", JELLA, [{"type": "minecraft:noise_threshold_count", "noise_level": 0.2, "below_noise": 1, "above_noise": 6},
                                                  {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
                                                  SOLID_BELOW, {"type": "minecraft:biome"}]),
    "markel_trees_common": feature("markel_trees_common", MARKEL, on_surface(1)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "emberblooms": feature("emberblooms", patch(simple(state(f"{NS}:emberbloom")), 16, 4, state(f"{NS}:emberbloom")), rare_surface(2)),
    "veden_quarry_stone": feature("veden_quarry_stone", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": simple(state(VEDEN_MARBLE)), "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:andesite", "minecraft:stone", f"{NS}:stonegrass", f"{NS}:crem", f"{NS}:hardened_crem"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 6}, "half_height": 2}},
        rare_surface(32)[:-1] + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
})

# ------------------------------------------------------------------ the Misted Mountains (docs/plans/roshar-regions/misted.md)
# The windbreak that shelters Shinovar (canon): mist-grey peaks; on the foothills, where the storms are already broken,
# Roshar's rock life meets Shinovar's: on the side facing Shinovar only (canon: Shin life can't live under the storms),
# pockets of real soil with grass and Shinovar's straight-trunked leafy trees creeping out of the west among the
# stonegrass and rockbuds (a guess), and mossy boulders in the damp.
SHIN_SIDE = {"type": f"{NS}:biome_to_west", "biome": f"{NS}:shinovar", "distance": 1600, "step": 64}
# Shinovar's guarded northern border (canon, Wind and Truth 19-20: Shin archers shoot at anyone who comes near; the
# Shin hold stone sacred): wooden watch posts on the foothills facing Shinovar, near its northern end
F["shin_watch_posts"] = feature("shin_watch_posts", {"type": f"{NS}:watch_post", "config": {
    "post": state("minecraft:stripped_spruce_log", {"axis": "y"}), "floor": state("minecraft:spruce_planks"),
    "rail": state("minecraft:spruce_fence", {"east": "false", "north": "false", "south": "false", "west": "false", "waterlogged": "false"}),
    "roof": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
    "ladder": state("minecraft:ladder", {"facing": "north", "waterlogged": "false"}),
    "fire": state("minecraft:campfire", {"facing": "north", "lit": "true", "signal_fire": "false", "waterlogged": "false"}),
    "min_height": 6, "max_height": 9}},
    rare_surface(5)[:-1] + [{"type": "minecraft:biome"}, SHIN_SIDE,
                            {"type": f"{NS}:near_point", "x": int((1580 - 2519.2) * 64), "z": int((1300 - 1447) * 64),
                             "radius": 5000, "fade": 2500}])
F.update({
    "soil_pockets": feature("soil_pockets", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": simple(state("minecraft:grass_block", {"snowy": "false"})), "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:andesite", "minecraft:stone", f"{NS}:crem", f"{NS}:hardened_crem"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 5}, "half_height": 1}},
        on_surface(2)[:-1] + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, SHIN_SIDE, {"type": "minecraft:biome"}]),
    "misted_trees": feature("misted_trees", SHIN_TREES, [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0}, {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"},
        SHIN_SIDE, {"type": "minecraft:biome"}]),
    "mossy_boulders": feature("mossy_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:mossy_cobblestone")}}, rare_surface(3)),
})
MISTED_LOOK = {"sky": (150, 166, 186), "fog": (214, 218, 222), "grass": (104, 140, 96)}

# ------------------------------------------------------------------ Greater Hexi and Marat (docs/plans/roshar-regions/hexi.md)
# Hexi (canon, Oathbringer 114): windswept flatlands like Alethkar's but without a single rockbud; the ground wrinkled
# in ripples a few inches deep, lichen-crusted on the stormward side, grass laid flat on the lee; sparse scrawny trees,
# hunched, thistle-leaved, their branches bent so far west they nearly touch the ground. Our ripple_field feature lays
# rows of the hexi_ripple crust across the storms' path; hunched_tree makes the trees.
# Marat (canon: tribal cities between the Vorin east and the Makabaki west; its land is not described): a guess, a
# grass steppe like the brown grass of northern Tashikk next door, a foot or two high (Edgedancer), here brushgrass in
# long swathes, with low tuff tors. Canon (Oathbringer 106, per Coppermind): a wheat-like grain grows from burrows in
# Marat, eaten by disc-shaped clawed creatures whose seed-filled droppings, left to the east, sprout polyps that carry
# the grain back west. Here: fields of marat_grain, disc creatures (entity/MaratDisc) and polyps (block/MaratPolypBlock).
F.update({
    "hexi_ripples": feature("hexi_ripples", {"type": f"{NS}:ripple_field", "config": {
        "block": state(f"{NS}:hexi_ripple"), "biome": f"{NS}:hexi_highlands", "spacing": 3, "gap_chance": 0.35}},
        [{"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}]),
    # pass 75: the open ripples are where the wrinkling is unbroken, close rows nearly without gaps; among the trees of
    # the rest of Hexi the rows lie wider and broken (the spacing per sub-biome is ours)
    "hexi_ripples_open": feature("hexi_ripples_open", {"type": f"{NS}:ripple_field", "config": {
        "block": state(f"{NS}:hexi_ripple"), "biome": f"{NS}:hexi_open_ripples", "spacing": 2, "gap_chance": 0.05}},
        [{"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}]),
    "hexi_trees": feature("hexi_trees", {"type": f"{NS}:hunched_tree", "config": {
        "trunk": state(f"{NS}:hunchwood_log", {"axis": "y"}),
        "leaves": state(f"{NS}:thistle_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
        "min_height": 3, "max_height": 5, "min_reach": 3, "max_reach": 6}}, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "grain_fields": feature("grain_fields", patch(weighted([(state(f"{NS}:marat_grain"), 4), (state(f"{NS}:brushgrass"), 1)]), 128, 7,
                                                  state(f"{NS}:marat_grain")), rare_surface(3)),
    "brushgrass_swathes": feature("brushgrass_swathes", patch(simple(state(f"{NS}:brushgrass")), 96, 8, state(f"{NS}:brushgrass")), on_surface(3)),
    "marat_tors": feature("marat_tors", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:tuff")}}, rare_surface(5)),
})
HEXI_LOOK = {"sky": (166, 176, 190), "fog": (204, 200, 190), "grass": (128, 136, 92)}
MARAT_LOOK = {"sky": (158, 180, 204), "fog": (214, 204, 182), "grass": (156, 142, 88)}

# ------------------------------------------------------------------ the central and northern highlands (docs/plans/roshar-regions/highlands.md)
# Roshar's canon plants that no region had yet. Central highlands (the Triax and Tu Fallia uplands east of the Purelake,
# where storms have weakened): woods of stumpweight (canon: knobby, man-high, big leaves down the lee side only; our
# lee_tree feature), scalespray (canon: tall, scale-barked, a crown of fronds that pulls in, big fruit clusters left out)
# and dendrolith (canon: stone-like bark, fronds like a dalewillow's). Northern highlands (the rocky borderland between
# Jah Keved and Herdaz): boulder fields with knobweed in the lee of every rock (canon: it grows thickest on the west side
# of rock formations), blackbane (canon: narrow dark trefoil-tipped leaves, deadly), red-brown firemoss and ridgebark
# (canon: a stimulant chewed to stay awake; here a scrubby shrub, a guess). Where each grows is our guess.
def leaf(n):
    return state(f"{NS}:{n}", {"persistent": "false", "distance": "1", "waterlogged": "false"})
STUMPWEIGHT = {"type": f"{NS}:lee_tree", "config": {"trunk": state(f"{NS}:stumpweight_log", {"axis": "y"}),
               "leaves": state(f"{NS}:stumpweight_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
               "min_height": 2, "max_height": 3, "knob_chance": 0.35}}
SCALESPRAY = {"type": "minecraft:tree", "config": {
    "trunk_provider": simple(state(f"{NS}:scalespray_log", {"axis": "y"})),
    "trunk_placer": {"type": "minecraft:straight_trunk_placer", "base_height": 3, "height_rand_a": 1, "height_rand_b": 0},
    "foliage_provider": simple(leaf("scalespray_fronds")),
    "foliage_placer": {"type": "minecraft:acacia_foliage_placer", "radius": 2, "offset": 0},
    "dirt_provider": simple(state("minecraft:andesite")),
    "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
    "decorators": [{"type": "minecraft:attached_to_leaves", "probability": 0.12, "exclusion_radius_xz": 1, "exclusion_radius_y": 0,
                    "required_empty_blocks": 1, "block_provider": simple(state(f"{NS}:scalespray_fruit")), "directions": ["down"]}],
    "ignore_vines": True, "force_dirt": False}}
DENDROLITH = {"type": "minecraft:tree", "config": {
    "trunk_provider": simple(state(f"{NS}:dendrolith_log", {"axis": "y"})),
    "trunk_placer": {"type": "minecraft:forking_trunk_placer", "base_height": 2, "height_rand_a": 1, "height_rand_b": 1},
    "foliage_provider": simple(leaf("dendrolith_fronds")),
    "foliage_placer": {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 2},
    "dirt_provider": simple(state("minecraft:andesite")),
    "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
    "decorators": [], "ignore_vines": True, "force_dirt": False}}
LEE_OF_ROCK = {"type": "minecraft:all_of", "predicates": [
    {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
    {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
    {"type": "minecraft:matching_blocks", "offset": [1, 0, 0], "blocks": ["minecraft:tuff", "minecraft:cobbled_deepslate", "minecraft:andesite"]}]}
TREE_PLACE = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, SOLID_BELOW, {"type": "minecraft:biome"}]
F.update({
    "stumpweight_groves": feature("stumpweight_groves", STUMPWEIGHT, [{"type": "minecraft:noise_threshold_count", "noise_level": 0.1,
                                  "below_noise": 1, "above_noise": 7}, {"type": "minecraft:in_square"},
                                  {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, SOLID_BELOW, {"type": "minecraft:biome"}]),
    "scalespray_trees": feature("scalespray_trees", SCALESPRAY, TREE_PLACE(1)),
    "dendroliths": feature("dendroliths", DENDROLITH, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "north_boulders": feature("north_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:tuff")}}, on_surface(2)),
    "knobweed_lee": feature("knobweed_lee", {"type": "minecraft:random_patch", "config": {"tries": 96, "xz_spread": 7, "y_spread": 3,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:knobweed"))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": LEE_OF_ROCK}]}}}, on_surface(4)),
    "blackbane": feature("blackbane", patch(simple(state(f"{NS}:blackbane")), 10, 4, state(f"{NS}:blackbane")), rare_surface(3)),
    "firemoss": feature("firemoss", patch(simple(state(f"{NS}:firemoss")), 16, 3, state(f"{NS}:firemoss")), rare_surface(2)),
    "ridgebark_scrub": feature("ridgebark_scrub", patch(simple(state(f"{NS}:ridgebark")), 20, 5, state(f"{NS}:ridgebark")), on_surface(1)),
})
CENTRAL_LOOK = {"sky": (150, 176, 204), "fog": (206, 210, 204), "grass": (118, 148, 96)}
NORTHERN_LOOK = {"sky": (146, 168, 194), "fog": (200, 206, 210), "grass": (120, 138, 104)}

# ------------------------------------------------------------------ Steen (docs/plans/roshar-regions/steen.md)
# Canon: a small kingdom at the tip of a peninsula in the far south-west, sea on three sides, Liafor its one neighbour.
# Its land isn't described. Guess: the far west, in the lee of the whole continent, gets Roshar's mildest storms outside
# Shinovar, so a pale chalky coast (diorite) cut by stormwater cracks where longroot grows (canon: a tuber with sticky
# sap that grows in rock cracks where stormwater collects), groves of breachtrees (canon: their cotton is spun into
# cloth), and the herbs of a gentle land: fourleaf (canon: antiseptic sap, scares rotspren) and winterwort (canon: a
# surgeon's sedative).
F.update({
    "stormwater_cracks": feature("stormwater_cracks", {"type": "minecraft:waterlogged_vegetation_patch", "config": {
        "replaceable": f"#{NS}:pool_replaceable", "ground_state": simple(state("minecraft:diorite")),
        "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:longroot"))}}, "placement": []},
        "surface": "floor", "depth": 1, "vertical_range": 4, "extra_bottom_block_chance": 0.0, "vegetation_chance": 0.45,
        "xz_radius": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 1}, "extra_edge_column_chance": 0.6}},
        on_surface(1)),
    "breachtree_groves": feature("breachtree_groves", storm_tree(f"{NS}:breachtree_log",
        simple(state(f"{NS}:breachtree_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
        height=(3, 4), limbs=(2, 3), limb_len=(1, 2), pad=(2, 2), girth=1, crust="minecraft:diorite", crust_chance=0.15,
        roots=(3, 4), root_len=(1, 3), rise=0.3, lee_bias=0.6),
        [{"type": "minecraft:noise_threshold_count", "noise_level": 0.4, "below_noise": 0, "above_noise": 2}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, SOLID_BELOW, {"type": "minecraft:biome"}]),
    "fourleaf": feature("fourleaf", patch(simple(state(f"{NS}:fourleaf")), 12, 4, state(f"{NS}:fourleaf")), rare_surface(2)),
    "winterwort": feature("winterwort", patch(simple(state(f"{NS}:winterwort")), 10, 4, state(f"{NS}:winterwort")), rare_surface(3)),
})
STEEN_LOOK = {"sky": (156, 186, 214), "fog": (210, 216, 214), "grass": (124, 158, 110), "water": (70, 140, 170), "water_fog": (30, 66, 90)}

# ------------------------------------------------------------------ the uncharted isles (docs/plans/roshar-regions/isles.md)
# The mod's own archipelagos across the far oceans (roshar_globe_gen.py), so a voyage round the world has landfalls.
# Canon: no one has sailed the Ocean of Origins and come back; legends tell of an inhabited island out there (the
# Uvara; Brandon: the far side of the world is mostly empty ocean, so these stay small). Guess: lands no person has
# touched, where shell-life grows unchecked under the full force of fresh storms: squat, thick-footed spirebud colonies
# (shell columns grown like coral, each generation on the last one's dead shells like prickletac; our spire_colony
# feature) in two colours, thick rockbud fields and vinebuds.
def spires(body, lo, hi):
    return {"type": f"{NS}:spire_colony", "config": {"body": state(f"{NS}:{body}"), "tip": state(f"{NS}:spirebud_tip"),
            "max_columns": 4, "min_height": lo, "max_height": hi}}
F.update({
    "spirebud_colonies": feature("spirebud_colonies", spires("spirebud", 3, 7), on_surface(1)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "spirebud_ochre": feature("spirebud_ochre", spires("spirebud_ochre", 2, 5), rare_surface(2)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
})
ISLES_LOOK = {"sky": (140, 176, 210), "fog": (200, 214, 220), "grass": (110, 150, 104), "water": (52, 120, 170), "water_fog": (20, 52, 84)}

# ------------------------------------------------------------------ Makabak: Azir, Tashikk and Emul (docs/plans/roshar-regions/makabak.md)
# Canon: Azir is dry and warm with broad plains and few rivers (Coppermind); truthberries are its fruit (Fandom). Our
# makabak_plains (an invented name) stands for Tashikk, Yezier and Desh, the lowlands west and south-west of Azir.
# Tashikk is overgrown with brown grass a foot or two high (Edgedancer 1, our brushgrass) and drop-deads: tall twisty trees, apart from one another, their trunks woven like vines and their
# branches pointing up (our woven_tree feature). Emul's Sesemalex Dar sits on a stone plain and sheds stormwater
# through a drainage system of cracks (The Way of Kings 55): here the wild rock round it is cut by drain cracks.
F.update({
    # small loose clusters, each tree apart from the next (canon)
    "dropdeads": feature("dropdeads", {"type": "minecraft:random_patch", "config": {"tries": 4, "xz_spread": 7, "y_spread": 2,
        "feature": {"feature": {"type": f"{NS}:woven_tree", "config": {
            "trunk": state(f"{NS}:dropdead_log", {"axis": "y"}),
            "leaves": state(f"{NS}:dropdead_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
            "min_height": 7, "max_height": 12, "max_strands": 4}}, "placement": [SOLID_BELOW]}}}, rare_surface(4)),
    "truthberries": feature("truthberries", patch(simple(state(f"{NS}:truthberry_bush")), 10, 4, state(f"{NS}:truthberry_bush")), rare_surface(3)),
    # vines on the lee (west) face of rock, brittles on the storm (east) face (canon, Yeddaw in Tashikk; brittles are
    # named only there, so only Tashikk's plains get them)
    # lurg cocoons (canon, TWoK 16: fist-sized six-legged amphibians that live in silk cocoons spun into crevices between
    # rocks; rain dissolves the silk): on the lee faces of Alethkar's boulders, where the storm rain hits least (a guess)
    "lurg_cocoons": feature("lurg_cocoons", {"type": f"{NS}:faced_crust", "config": {
        "block": state(f"{NS}:lurg_cocoon"), "side": "west", "spread": 5, "tries": 10}}, on_surface(1)),
    "lee_vines": feature("lee_vines", {"type": f"{NS}:faced_crust", "config": {
        "block": state(f"{NS}:lee_vines"), "side": "west", "spread": 6, "tries": 96}}, on_surface(2)),
    "brittles": feature("brittles", {"type": "minecraft:random_patch", "config": {"tries": 64, "xz_spread": 6, "y_spread": 3,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:brittles", {"waterlogged": "false"}))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
                        {"type": "minecraft:has_sturdy_face", "offset": [-1, 0, 0], "direction": "east"}]}}]}}}, on_surface(2)),
    # low wind-worn outcrops (forest_rock won't sit on sandstone): faces for the vines and brittles
    "tashikk_outcrops": feature("tashikk_outcrops", {"type": f"{NS}:storm_ridge", "config": {
        "block": state("minecraft:sandstone"), "min_length": 4, "max_length": 9, "min_height": 2, "max_height": 3,
        "max_half_width": 1}}, on_surface(1)),
    # Kholinar's windblades (canon: huge curving fins of rock through the city, sides lined with red, white, yellow and
    # orange strata, rising and falling like leaping fish; WoR interlude 12). Vanilla terracottas carry the strata.
    "windblades": feature("windblades", {"type": f"{NS}:windblade", "config": {
        "strata": KHOLINAR_STRATA,
        "min_length": 26, "max_length": 40, "min_height": 12, "max_height": 24}},
        [{"type": "minecraft:rarity_filter", "chance": 6},
         {"type": f"{NS}:near_point", "x": 0, "z": 0, "radius": 550, "fade": 400, "exclude": KHOLINAR["radius"] + 15},
         {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    # lavis farms (canon: lavis is a labour-heavy grain crop grown in polyp fields that feed towns like Hearthstone and
    # their princes' armies; seeds set in crem paste): rows on beds of dried crem, a breakwall on the stormward side
    "lavis_farms": feature("lavis_farms", {"type": f"{NS}:lavis_farm", "config": {
        "polyp": state(f"{NS}:lavis_polyp", {"waterlogged": "false"}), "bed": state(f"{NS}:dried_crem"),
        "wall": state("minecraft:cobblestone"), "min_width": 11, "max_width": 17, "min_length": 16, "max_length": 26,
        "row_spacing": 2, "harvested": 0.15}},
        [{"type": "minecraft:rarity_filter", "chance": 28}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Hexi's nomad camps (canon: nomads live in Hexi's backwaters, Oathbringer 106; the camp is our guess): a stone
    # windbreak opening west, low hide tents round a cold fire pit
    "nomad_camps": feature("nomad_camps", {"type": f"{NS}:nomad_camp", "config": {
        "hide": state("minecraft:brown_wool"), "wall": state("minecraft:cobblestone"),
        "fire": state("minecraft:campfire", {"lit": "false", "facing": "north", "signal_fire": "false", "waterlogged": "false"}),
        "rug": state("minecraft:light_gray_carpet"), "radius": 8}},
        [{"type": "minecraft:rarity_filter", "chance": 60}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Purelaker villages (canon, TWoK Interlude 1: cottage floors low enough that the lake covers them; rafts pushed
    # into crevices in storms; the rest is our guess): low cottages of lakebed stone on gnarlroot posts, flat roofed,
    # doors west, stood in the water; a table raised on a post inside; fish traps of stakes; rafts moored by the doors
    "purelake_villages": feature("purelake_villages", {"type": f"{NS}:purelake_village", "config": {
        "wall": state(f"{NS}:lakebed_stone"), "post": state(f"{NS}:gnarlroot_log", {"axis": "y"}),
        "roof": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "table_leg": state("minecraft:mangrove_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "true"}),
        "table_top": state("minecraft:mangrove_slab", {"type": "bottom", "waterlogged": "false"}),
        "stake": state("minecraft:mangrove_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "true"}),
        "raft": state("minecraft:oak_slab", {"type": "bottom", "waterlogged": "false"}),
        "min_houses": 3, "max_houses": 5, "radius": 14, "traps": 3, "rafts": 2}},
        [{"type": "minecraft:rarity_filter", "chance": 70}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Shin farmsteads (canon: the Shin revere farmers, keep horses, chickens, pigs and sheep, and never walk on stone;
    # the layout is our guess): a timber-framed farmhouse on an earth footing, a sheep pasture, wheat, hay, an earth path
    "shin_farmsteads": feature("shin_farmsteads", {"type": f"{NS}:shin_farmstead", "config": {
        "frame": state("minecraft:dark_oak_log", {"axis": "y"}), "wall": state("minecraft:spruce_planks"),
        "roof": state("minecraft:dark_oak_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "fence": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "path": state("minecraft:dirt_path"), "crop": state("minecraft:wheat", {"age": "5"}),
        "hay": state("minecraft:hay_block", {"axis": "y"}), "footing": state("minecraft:dirt"), "sheep": 3}},
        [{"type": "minecraft:rarity_filter", "chance": 40}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Shin pastures (canon: the Shin keep horses and sheep, and heavier horse-like beasts pull their wagons, TWoK I-4,
    # RoW I-7; no stone): a big timber-fenced paddock, trough and hay, grazing animals, sometimes a wagon by the gate (ours)
    "shin_pastures": feature("shin_pastures", {"type": f"{NS}:shin_pasture", "config": {
        "fence": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "gate": state("minecraft:spruce_fence_gate", {"facing": "east", "in_wall": "false", "open": "false", "powered": "false"}),
        "trough": state("minecraft:stripped_spruce_log", {"axis": "y"}), "hay": state("minecraft:hay_block", {"axis": "y"}),
        "bed": state("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}),
        "wheel": state("minecraft:stripped_dark_oak_log", {"axis": "x"}),
        "cargo": state("minecraft:barrel", {"facing": "up", "open": "false"}),
        "min_radius": 8, "max_radius": 12, "animals": ["minecraft:horse", "minecraft:sheep", "minecraft:sheep", "minecraft:cow"],
        "min_animals": 3, "max_animals": 6, "wagon_chance": 0.5}},
        [{"type": "minecraft:rarity_filter", "chance": 30}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Yeddaw, Tashikk's trench city (canon, Edgedancer: trenches cut by Shardblades, a maze in a rough spiral to the
    # mound of the Grand Indicium, sloping down from it to drain; homes bored into the walls, painted in colour columns,
    # doors up steps; farms between the trenches; vines on lee walls). At the map's label (1747.4, 1690.5 px).
    "yeddaw": feature("yeddaw", {"type": f"{NS}:yeddaw", "config": {
        "x": YEDDAW[0], "z": YEDDAW[1], "radius": 150, "depth": 7, "spacing": 22, "spokes": 7,
        "floor": state("minecraft:smooth_sandstone"), "indicium": state(f"{NS}:azish_stone"),
        "step": state("minecraft:sandstone_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "vine": state(f"{NS}:lee_vines"), "crop": state(f"{NS}:rockbud"), "brittle": state(f"{NS}:brittles", {"waterlogged": "false"}),
        "paints": [state(f"minecraft:{c}_terracotta") for c in ("orange", "yellow", "light_blue", "lime", "red", "magenta", "white", "cyan")],
        # wall-top gardens in bowls, a few bridges between them (canon, Edgedancer 8); the plants are our guess
        "bridge": state("minecraft:spruce_planks"),
        "garden": [state(f"{NS}:truthberry_bush"), state(f"{NS}:rockbud"), state(f"{NS}:rockbud"), state(f"{NS}:azish_scrub"), state(f"{NS}:eyes_of_ishi")]}},
        [{"type": f"{NS}:near_point", "x": YEDDAW[0], "z": YEDDAW[1], "radius": 172}]),
    # storm ridges and holy grottos (canon, TWoK Interlude 1: rafts pushed into crevices between stone ridges in a
    # storm; Nu Ralik worshipped only inside a holy grotto; the grotto's inside is our guess)
    "purelake_grottos": feature("purelake_grottos", {"type": f"{NS}:purelake_grotto", "config": {
        "rock": state(LAKEBED), "ledge": state(f"{NS}:lakebed_stone"),
        "candle": state("minecraft:white_candle", {"candles": "3", "lit": "true", "waterlogged": "false"}),
        "glow": state("minecraft:sea_pickle", {"pickles": "3", "waterlogged": "true"}),
        "raft": state("minecraft:oak_slab", {"type": "bottom", "waterlogged": "false"}), "length": 13}},
        [{"type": "minecraft:rarity_filter", "chance": 45}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Reshi villages (canon, WoR Interlude 3: villages of huts on the living islands; food lowered on ropes to the
    # creature's mouth; the huts' make is our guess): open-sided huts thatched with dried fronds on posts, a feeding rope at the shore
    "reshi_villages": feature("reshi_villages", {"type": f"{NS}:reshi_village", "config": {
        "post": state(f"{NS}:frondtree_log", {"axis": "y"}), "floor": state("minecraft:jungle_planks"),
        "thatch": state("minecraft:dried_kelp_block"),     # dried fronds: reads apart from the living crowns
        "rope": state("minecraft:chain", {"axis": "y", "waterlogged": "false"}), "min_huts": 3, "max_huts": 5, "radius": 12}},
        [{"type": "minecraft:rarity_filter", "chance": 20}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Veden estates (canon: marble-quarry wealth, House Davar TWoK 7; Vedeny gardens with valaplumes and Eyes of Ishi;
    # bright garden shalebark; the layout is our guess): a marble-walled garden, a flat-roofed manor, beds and a pool
    "veden_estates": feature("veden_estates", {"type": f"{NS}:veden_estate", "config": {
        "wall": state(VEDEN_MARBLE), "cap": state("minecraft:smooth_stone_slab", {"type": "bottom", "waterlogged": "false"}),
        "path": state("minecraft:polished_andesite"),
        "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "plants": [state(f"{NS}:shalebark_fan_{c}") for c in ("rose", "ember", "gold", "blue")]
                  + [state(f"{NS}:eyes_of_ishi"), state(f"{NS}:eyes_of_ishi"), state(f"{NS}:rockbud")]}},
        [{"type": "minecraft:rarity_filter", "chance": 120}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # House Davar's lands (canon: a minor house grown rich on marble quarries, the new ones secretly Soulcast, TWoK 7;
    # where in Jah Keved is our guess): its walled estate at DAVAR, and stepped marble quarries round it, some worked out
    "davar_estate": feature("davar_estate", {"type": f"{NS}:veden_estate", "config": {
        "wall": state(VEDEN_MARBLE), "cap": state("minecraft:smooth_stone_slab", {"type": "bottom", "waterlogged": "false"}),
        "path": state("minecraft:polished_andesite"),
        "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "plants": [state(f"{NS}:shalebark_fan_{c}") for c in ("rose", "ember", "gold", "blue")]
                  + [state(f"{NS}:eyes_of_ishi"), state(f"{NS}:eyes_of_ishi"), state(f"{NS}:rockbud")]}},
        [{"type": f"{NS}:near_point", "x": DAVAR[0], "z": DAVAR[1], "radius": 4}, {"type": "minecraft:biome"}]),
    "davar_quarries": feature("davar_quarries", {"type": f"{NS}:marble_quarry", "config": {
        "stone": state(VEDEN_MARBLE), "cut": state(VEDEN_MARBLE), "rubble": state("minecraft:cobblestone"),
        "moss": state(f"{NS}:rock_moss_carpet"), "min_radius": 5, "max_radius": 9, "steps": 3, "step_depth": 2,
        "worked_out_chance": 0.5}},
        [{"type": "minecraft:rarity_filter", "chance": 20},
         {"type": f"{NS}:near_point", "x": DAVAR[0], "z": DAVAR[1], "radius": 200, "exclude": 40}, {"type": "minecraft:biome"}]),
    # abandoned Herdazian farmsteads (canon: fought over, the Fused set to crush it, RoW 1; farming country is a guess; the ruins are our guess,
    # with the region's feral lavis): roofless granite houses broken to stumps, rubble, moss and lavis inside, a field wall
    "herdaz_ruins": feature("herdaz_ruins", {"type": f"{NS}:herdaz_ruin", "config": {
        "wall": state("minecraft:polished_granite"), "rubble": state("minecraft:cobblestone"),
        "overgrowth": [state(f"{NS}:rock_moss_carpet"), state(f"{NS}:rock_moss_carpet"), state(f"{NS}:lavis_polyp", {"waterlogged": "false"}),
                       state(f"{NS}:rockbud")]}},
        [{"type": "minecraft:rarity_filter", "chance": 30}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # ruins of old Natanatan (canon: the fallen kingdom's land lies empty and overgrown; its ruins are listed as not yet
    # seen, so their look is our guess): the same broken-house layout as Herdaz's, in mossy old stone, moss and the jungle's undergrowth
    "natan_ruins": feature("natan_ruins", {"type": f"{NS}:herdaz_ruin", "config": {
        "wall": state("minecraft:granite"), "rubble": state("minecraft:mossy_cobblestone"),
        "overgrowth": [state(f"{NS}:rock_moss_carpet"), state(f"{NS}:rock_moss_carpet"), state(f"{NS}:knobweed"), state(f"{NS}:snarlbrush")]}},
        [{"type": "minecraft:rarity_filter", "chance": 45}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Steen's merchant harbours (canon: a small coastal country by the Aimian Sea; the harbour is our guess): a railed pier
    # on posts with cargo and a lantern, and pale stone warehouses at its foot
    "steen_harbours": feature("steen_harbours", {"type": f"{NS}:steen_harbour", "config": {
        "deck": state("minecraft:spruce_planks"), "post": state(f"{NS}:breachtree_log", {"axis": "y"}),
        "rail": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "wall": state("minecraft:polished_diorite"), "roof": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "cargo": state("minecraft:barrel", {"facing": "up", "open": "false"}),
        "lamp": state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}), "pier_length": 12}},
        [{"type": "minecraft:rarity_filter", "chance": 25}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # broken Aimian fabrials (canon, Coppermind: fabrials kept Aimia's ecosystem alive until the invaders of the
    # Scouring broke them): a ring of posts round a plinth, the cage toppled, gems shattered, and a last patch of green (ours)
    "broken_fabrials": feature("broken_fabrials", {"type": f"{NS}:broken_fabrial", "config": {
        "post": state("minecraft:polished_deepslate"), "plinth": state("minecraft:chiseled_deepslate"),
        "cage": state("minecraft:oxidized_copper_grate", {"waterlogged": "false"}),
        "shard": state("minecraft:small_amethyst_bud", {"facing": "up", "waterlogged": "false"}),
        "ground": state("minecraft:moss_block"),
        "growth": [state(f"{NS}:rockbud"), state("minecraft:short_grass"), state(f"{NS}:frillbloom"), state(f"{NS}:rock_moss_carpet")],
        "radius": 6, "green_radius": 10}},
        [{"type": "minecraft:rarity_filter", "chance": 60}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Steen's merchant towns (canon: probably ruled by merchant lords, Coppermind; storms mild this far west, a guess): the
    # Alethi town plan, softened: pale diorite houses with breachtree corners and spruce roofs, a low wall, few empty (ours)
    "steen_towns": feature("steen_towns", {"type": f"{NS}:alethi_town", "config": {
        "wall": state("minecraft:polished_diorite"), "corner": state(f"{NS}:breachtree_log", {"axis": "y"}),
        "roof": state("minecraft:spruce_stairs", {"facing": "west", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "roof_fill": state("minecraft:spruce_planks"),
        "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "door": state("minecraft:spruce_door", {"facing": "east", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
        "breakwall": state("minecraft:diorite"), "wall_radius": 21, "storm_wall": 2, "lee_wall": 1, "commonwater": 2,
        "empty": 0.05, "ruined": 0.02}},
        [{"type": "minecraft:rarity_filter", "chance": 70}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Sesemalex Dar, Emul's trough city (canon, The Way of Kings 46, 54, 55: giant troughs in a sacred storm-proof
    # pattern, a lip at each trough's edge, drainage cracks; Emul's capital; the heart of the Emul-Tukar war). The
    # grid, diagonals, dais, houses and barricades are our guesses. At the map's label.
    "sesemalex_dar": feature("sesemalex_dar", {"type": f"{NS}:sesemalex_dar", "config": {
        "x": SESEMALEX[0], "z": SESEMALEX[1], "half": 144, "spacing": 48, "width": 6, "depth": 10,
        "floor": state("minecraft:polished_granite"), "house": state(f"{NS}:cut_redrock"),
        "roof": state("minecraft:cut_red_sandstone"), "lip": state(f"{NS}:cut_redrock"),
        "dais": state(f"{NS}:glyph_redrock"), "lamp": state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}),
        "barricade": state("minecraft:spruce_log", {"axis": "x"})}},
        [{"type": f"{NS}:near_point", "x": SESEMALEX[0], "z": SESEMALEX[1], "radius": 210}]),
    # Vedenar, Jah Keved's capital, burned in the war of succession (canon, WoR Interlude 14: terraced formations like
    # plates or shelves of shalebark, now black, a heap of rubble and ash). Plates, houses and palace plate: our guesses.
    "vedenar": feature("vedenar", {"type": f"{NS}:vedenar", "config": {
        "x": VEDENAR[0], "z": VEDENAR[1], "radius": 140, "plates": 26, "step": 2,
        "plate": state(f"{NS}:veden_marble"), "sooted": state("minecraft:blackstone"),
        "wall": state("minecraft:cracked_polished_blackstone_bricks"), "rubble": state("minecraft:cobbled_deepslate"),
        "ash": state("minecraft:gray_carpet"), "beam": state("minecraft:stripped_dark_oak_log", {"axis": "x"})}},
        [{"type": f"{NS}:near_point", "x": VEDENAR[0], "z": VEDENAR[1], "radius": 170}]),
    # little storm ports on the crumbling east coast (canon, Oathbringer Interlude 1: Puuli's squat two-storey lighthouse
    # Defiance, stonework under crem, mirrors shining through a hole; his stone hut; the storm's wrack gathered up).
    "storm_ports": feature("storm_ports", {"type": f"{NS}:storm_port", "config": {
        "tower": state("minecraft:tuff_bricks"), "coat": state(f"{NS}:hardened_crem"), "hut": state("minecraft:polished_tuff"),
        "roof": state("minecraft:tuff_brick_slab", {"type": "bottom", "waterlogged": "false"}),
        "lamp": state(f"{NS}:sphere_lamp"), "wood": state("minecraft:stripped_spruce_log", {"axis": "x"}),
        "sail": state("minecraft:white_carpet"), "wrack": state("minecraft:dead_bush")}},
        [{"type": "minecraft:rarity_filter", "chance": 40}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # the Thaylen coast (canon: mild storms let Thaylens build in wood, docks and lofts especially, OB 58; Klna builds
    # ships; lighthouses along Longbrow's Straits, OB Interlude 1): timber villages with a ship on the slip, or a tall
    # slender marble lighthouse. The look: our guess.
    "thaylen_harbours": feature("thaylen_harbours", {"type": f"{NS}:thaylen_harbour", "config": {
        "frame": state(f"{NS}:mastwood_log", {"axis": "x"}), "wall": state("minecraft:birch_planks"),
        "roof": state("minecraft:dark_oak_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "deck": state("minecraft:spruce_planks"), "hull": state("minecraft:dark_oak_planks"),
        "rib": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "tower": state(f"{NS}:thaylen_marble"), "lamp": state(f"{NS}:sphere_lamp"), "lighthouse_one_in": 3}},
        [{"type": "minecraft:rarity_filter", "chance": 30}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # real laits (canon, TWoK 3, WoR 17, 30: places sheltered from the storms by rock outcrops, abundant with life):
    # a shale crescent cupped round the east, a sunken hollow of growth and a pool in its lee, sometimes a hamlet
    "lait_hollows": feature("lait_hollows", {"type": f"{NS}:lait_hollow", "config": {
        "rock": state(f"{NS}:frostland_shale"),
        "rime": state(f"{NS}:rimefrost", {d: "false" for d in ("north", "south", "east", "west", "up", "down")} | {"waterlogged": "false"}),
        "plants": [state(f"{NS}:shalebark_fan_{c}") for c in ("rose", "gold", "blue", "ember")] + [ROCKBUD, ROCKBUD, STONEGRASS, STONEGRASS, STONEGRASS],
        "hut": state(f"{NS}:frostland_shale_bricks"), "roof": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "hamlet_one_in": 3}},
        [{"type": "minecraft:rarity_filter", "chance": 14}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Akinah, the Rock of Secrets (canon, TWoK 33 and Dawnshard: a city among natural stone formations in tenfold
    # symmetry, ruined under crem, surrounded by massive spikes of Soulcast air). Dark walls, ripple rings: our guess.
    "akinah": feature("akinah", {"type": f"{NS}:akinah", "config": {
        "x": AKINAH[0], "z": AKINAH[1], "radius": 72, "ring_step": 16, "spike_radius": 96, "spikes": 40, "spike_height": 13,
        "rock": state("minecraft:deepslate"), "ruin": state("minecraft:cracked_deepslate_bricks"),
        "crem": state(f"{NS}:crem"), "crem_layer": state(f"{NS}:crem_layer", {"layers": "2"}),
        "spike": state("minecraft:polished_basalt", {"axis": "y"}), "dais": state("minecraft:polished_deepslate")}},
        [{"type": f"{NS}:near_point", "x": AKINAH[0], "z": AKINAH[1], "radius": 110}]),
    # fake gemhearts strewn on Akinah's rocky beach among the dead greatshells (canon, Dawnshard): outside the spike ring
    "fake_gemhearts": feature("fake_gemhearts", {"type": "minecraft:random_patch", "config": {"tries": 8, "xz_spread": 6, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:fake_gemheart"))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}]}}},
        [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": f"{NS}:near_point", "x": AKINAH[0], "z": AKINAH[1], "radius": 170, "exclude": 100}]),
    # Alethi towns (canon, TWoK 16 and 37: rows of wedge houses, low side to the storm, thick tarred wooden roofs, west
    # fronts nearly all window; a breakwall round the town; the commonwater, a hole cut in the rock for rain, in the
    # centre; the citylord's manor; OB 5: roofless and missing houses after the Everstorm). Size and stone: our guess.
    "alethi_towns": feature("alethi_towns", {"type": f"{NS}:alethi_town", "config": {
        "wall": state("minecraft:stone_bricks"), "corner": state(f"{NS}:hardened_crem"),
        "roof": state("minecraft:dark_oak_stairs", {"facing": "west", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "roof_fill": state("minecraft:dark_oak_planks"),
        "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "door": state("minecraft:dark_oak_door", {"facing": "east", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
        "breakwall": state("minecraft:cobblestone"), "wall_radius": 21, "storm_wall": 5, "lee_wall": 2, "commonwater": 3,
        "empty": 0.12, "ruined": 0.15}},
        [{"type": "minecraft:rarity_filter", "chance": 160}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Kholinar (canon, TWoK 46/60, WoR Interlude 12, OB 1/61/62/78/83: enormous walls trusted against the storms; windblades,
    # huge banded spines of rock leaping like fish through the city; ground scooped as by a finger, its cuts showing red,
    # white, yellow and orange strata; wedge roofs pointing at the Origin with carved ornamental shalebark round their
    # feet (OB 78: on the monastery dais); the palace in the north, its eastern wing once burned; the Oathgate platform
    # east of it by the Sunwalk). Layout, blocks and a separate ring wall (canon's joins the windblades): our guess.
    "kholinar": feature("kholinar", {"type": f"{NS}:kholinar", "config": {
        "layout": KHOLINAR,
        "palette": {
            "wall": state("minecraft:polished_andesite"), "house": state("minecraft:stone_bricks"), "corner": state(f"{NS}:hardened_crem"),
            "roof": state("minecraft:dark_oak_stairs", {"facing": "west", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
            "roof_fill": state("minecraft:dark_oak_planks"),
            "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
            "door": state("minecraft:dark_oak_door", {"facing": "east", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
            "street": state("minecraft:polished_andesite"), "plinth": state("minecraft:smooth_stone"),
            "palace": state("minecraft:mud_bricks"), "oathgate": state("minecraft:stone_bricks"),
            "inlay": state("minecraft:chiseled_stone_bricks"), "strata": KHOLINAR_STRATA,
            "shalebark": [state(f"{NS}:shalebark_fan_{c}") for c in ("rose", "gold", "blue", "ember")]}}},
        [{"type": f"{NS}:near_point", "x": KHOLINAR["x"], "z": KHOLINAR["z"], "radius": KHOLINAR["radius"] + 12}]),
    # Thaylen City (canon, OB 58/59/120, TWoK 33: a port with its back to a mountain; a wide squat wall west, the Low
    # Ward at its foot and wooden docks beyond, swept away by the Everstorm; the raised Ancient Ward; step-like Loft
    # Wards up to the Royal Ward with mansions and the ten domed temples; the Oathgate on the Royal Ward's north edge;
    # a four-pointed star cymatic plan; fine marble; hundreds of buildings fallen in, the Low Ward spared; the Oathgate a
    # sculpture garden). Terraces, the star-shaped Ancient Ward and layout: our guess.
    "thaylen_city": feature("thaylen_city", {"type": f"{NS}:thaylen_city", "config": {
        "layout": {"x": THAYLEN_CITY[0], "z": THAYLEN_CITY[1], "radius": 150, "wall_x": 110, "tier_run": 18, "step": 3,
                   "levels": 6},
        "palette": {
            "marble": state(MARBLE), "trim": state("minecraft:calcite"), "timber": state("minecraft:birch_planks"),
            "post": state(f"{NS}:mastwood_log", {"axis": "y"}),
            "roof": state("minecraft:dark_oak_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
            "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
            "door": state("minecraft:birch_door", {"facing": "east", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
            "street": state("minecraft:polished_diorite"), "deck": state("minecraft:spruce_planks"),
            "pier": state(f"{NS}:mastwood_log", {"axis": "y"}), "rubble": state("minecraft:cobbled_deepslate"),
            "brazier": state("minecraft:campfire", {"lit": "true", "facing": "north", "signal_fire": "false", "waterlogged": "false"}),
            "inlay": state("minecraft:chiseled_quartz_block")},
        "ruined": 0.3}},
        [{"type": f"{NS}:near_point", "x": THAYLEN_CITY[0], "z": THAYLEN_CITY[1], "radius": 162}]),
    # Azimir (canon, WoR Interlude 9, OB; Coppermind: Azimir, Grand Market: a city bigger than Kholinar; the Bronze
    # Palace, all bronze by Soulcasting down to its garden's trees, rounded bulbous buildings with spires, ringed by a
    # wall; the Oathgate under a great bronze dome, the Grand Market, its control building a religious monument; patterns
    # loved). Copper for bronze, the oculus, the control building's spire, layout and sizes: our guess.
    "azimir": feature("azimir", {"type": f"{NS}:azimir", "config": {
        "layout": {"x": AZIMIR[0], "z": AZIMIR[1], "radius": 180, "dome": 30, "palace": 40},
        "palette": {
            "bronze": state("minecraft:waxed_copper_block"), "bronze_cut": state("minecraft:waxed_cut_copper"),
            "foliage": state("minecraft:waxed_copper_grate", {"waterlogged": "false"}),
            "spire": state("minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"}),
            "stone": state("minecraft:smooth_sandstone"), "street": state("minecraft:cut_sandstone"),
            "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
            "door": state("minecraft:acacia_door", {"facing": "east", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
            "tiles": [state(f"minecraft:{c}_glazed_terracotta", {"facing": "north"}) for c in ("orange", "yellow", "light_blue", "lime", "magenta", "cyan")],
            "canopies": [state(f"minecraft:{c}_wool") for c in ("red", "orange", "yellow", "lime", "cyan", "purple", "magenta", "light_blue")],
            "post": state("minecraft:acacia_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
            "inlay": state("minecraft:chiseled_sandstone")}}},
        [{"type": f"{NS}:near_point", "x": AZIMIR[0], "z": AZIMIR[1], "radius": 192}]),
    # Kasitor (canon, TWoK Interlude 5: Iri's second city, a brick port on a bay where the great spren Cusicesh rises
    # each morning; the Iriali paint colours and patterns on their skin). Painted bands, quay, moles, steps: our guess.
    "kasitor": feature("kasitor", {"type": f"{NS}:kasitor", "config": {
        "x": KASITOR[0], "z": KASITOR[1], "radius": 120,
        "brick": state("minecraft:bricks"), "corner": state("minecraft:mud_bricks"),
        "roof": state("minecraft:acacia_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
        "street": state("minecraft:packed_mud"),
        "window": state("minecraft:glass_pane", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "door": state("minecraft:acacia_door", {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
        "paint": [state(f"minecraft:{c}_terracotta") for c in ("yellow", "orange", "lime", "light_blue", "white", "magenta")],
        "cap": state("minecraft:acacia_planks")}},
        [{"type": f"{NS}:near_point", "x": KASITOR[0], "z": KASITOR[1], "radius": 165}]),
    # The Monasteries of Truth (canon: tall stone halls built to be defended, a floor mural of the Herald in each great
    # hall, most with a town; Dustbringers' by a pond, slit windows and gem lights in the walls; Skybreakers' roof broken
    # and chimney fallen (unconfirmed by the canon check); Lightweavers' cut into a ravine and lit from above, no town;
    # Bondsmiths' a rock formation; Willshapers' a watchtower). In the local step, before the trees, so none grow on roofs. Stone is the holy place's own;
    # the way to the door and the towns are earth and timber (the Shin will not walk on stone). Tuff is our guess.
    "shin_monasteries": feature("shin_monasteries", {"type": f"{NS}:shin_monastery", "config": {
        "sites": [{"order": o, "kind": k, "x": int((px - 2519.2) * 64), "z": int((pz - 1447) * 64),
                   "mural": [state(f"minecraft:{g}_concrete"), state(f"minecraft:{g}_concrete"), state("minecraft:calcite")]}
                  for o, k, px, pz, g in SHIN_MONASTERIES],
        "wall": state("minecraft:tuff_bricks"), "floor": state("minecraft:polished_tuff"), "trim": state("minecraft:chiseled_tuff_bricks"),
        "roof": state("minecraft:polished_tuff"), "glass": state("minecraft:glass"), "lamp": state(f"{NS}:sphere_lamp"),
        "path": state("minecraft:dirt_path"), "rubble": state("minecraft:cobbled_deepslate"), "water": state("minecraft:water", {"level": "0"}), "rock": state("minecraft:tuff"),
        "house": {"frame": state("minecraft:dark_oak_log", {"axis": "y"}), "wall": state("minecraft:spruce_planks"),
                  "roof": state("minecraft:dark_oak_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
                  "fence": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
                  "path": state("minecraft:dirt_path"), "crop": state("minecraft:wheat", {"age": "5"}),
                  "hay": state("minecraft:hay_block", {"axis": "y"}), "footing": state("minecraft:dirt"), "sheep": 0}}},
        []),
    # occupiers' camps in Herdaz (canon, Rhythm of War: Herdaz fought Odium's armies for over a year after the Everstorm
    # and fell; singer soldiers and Fused hold the land; the camp itself is our guess): a square army camp, ditch and
    # stakes open to the west, rows of tall canvas tents, cookfires, a red officers' pavilion with banners, a chull pen,
    # supplies, a lookout
    "occupation_camps": feature("occupation_camps", {"type": f"{NS}:occupation_camp", "config": {
        "canvas": state("minecraft:light_gray_wool"), "pavilion": state("minecraft:red_wool"),
        "stake": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "pen": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "fire": state("minecraft:campfire", {"facing": "north", "lit": "true", "signal_fire": "false", "waterlogged": "false"}),
        "banner": state("minecraft:red_banner", {"rotation": "4"}), "pole": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "platform": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "supplies": [state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:hay_block", {"axis": "y"}),
                     state("minecraft:spruce_planks")], "chulls": 2}},
        [{"type": "minecraft:rarity_filter", "chance": 90}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Urithiru (canon, Oathbringer and the Coppermind via search: ten tiers, each smaller, half circles flat on the
    # stormward east; fields on the lower roofs; the bottom tier jutting out in plateau-sized sections with old furrows;
    # smooth carved strata in five colours; a central shaft with balcony lifts; windows and balconies; ten Oathgate
    # platforms in a ring on the plateau before it, ten feet high with ramps). Scaled to the world's height: our guess.
    "urithiru": feature("urithiru", {"type": f"{NS}:urithiru", "config": {
        "x": URITHIRU[0], "z": URITHIRU[1], "radius": 112, "tiers": 10, "tier_height": 24, "storey": 4,
        "band": 6, "strata": [state(f"{NS}:strata_{c}") for c in ("brown", "yellow", "brown", "orange", "brown", "yellow", "red", "brown", "emerald")],
        "floor": state("minecraft:smooth_stone"), "glass": state("minecraft:light_blue_stained_glass"),
        "lamp": state(f"{NS}:sphere_lamp"), "furrow": state("minecraft:coarse_dirt"), "plaza": state("minecraft:smooth_stone"),
        "platform": state("minecraft:polished_andesite"), "mosaic": state("minecraft:light_blue_glazed_terracotta", {"facing": "north"})}},
        [{"type": f"{NS}:near_point", "x": URITHIRU[0], "z": URITHIRU[1], "radius": 300}]),
    # the Skybreakers' stronghold (canon: on the Purelake's northern edge in Marabethia, where they train squires, using
    # the lake, as by sinking things for them to fetch; called on for Marabethian law). Its look is our guess: a dark
    # basalt compound, barracks, cells, a yard, a spire with ledges for flying drills, a pier with sunk barrels; the poles
    # topped with pouches of coloured powder are canon (Oathbringer 98: the squires' test on the lake)
    "skybreaker_compound": feature("skybreaker_compound", {"type": f"{NS}:skybreaker_compound", "config": {
        "x": SKYBREAKER_COMPOUND[0], "z": SKYBREAKER_COMPOUND[1],
        "wall": state("minecraft:smooth_basalt"), "pillar": state("minecraft:polished_basalt", {"axis": "y"}),
        "roof": state("minecraft:polished_deepslate"), "yard": state("minecraft:packed_mud"),
        "deck": state("minecraft:dark_oak_planks"),
        "post": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "bars": state("minecraft:iron_bars", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "lantern": state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}),
        "sunk": state("minecraft:barrel", {"facing": "up", "open": "false"}),
        "ledge": state("minecraft:polished_deepslate_slab", {"type": "top", "waterlogged": "false"}),
        "pouches": [state(f"minecraft:{c}_carpet") for c in ("red", "blue", "yellow", "white", "green")]}},
        [{"type": f"{NS}:near_point", "x": SKYBREAKER_COMPOUND[0], "z": SKYBREAKER_COMPOUND[1], "radius": 140}]),
    # the obsidian fortress of Purelake legend (canon: a great obsidian fortress stood on the lake before the Recreance and
    # is thought destroyed; locals still talk of big structures, outsiders call it myth): broken obsidian walls standing
    # in the shallows, all round one place in the lake, the pieces of the one fortress; its place and layout are our guess
    # (the Herdaz ruin's broken houses, in obsidian)
    "obsidian_ruins": feature("obsidian_ruins", {"type": f"{NS}:herdaz_ruin", "config": {
        "wall": state("minecraft:obsidian"), "rubble": state("minecraft:obsidian"),
        "overgrowth": [state("minecraft:obsidian")]}},
        [{"type": f"{NS}:near_point", "x": PURELAKE_FORTRESS[0], "z": PURELAKE_FORTRESS[1], "radius": 360, "fade": 200},
         {"type": "minecraft:rarity_filter", "chance": 5}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    # Rossen Dar (canon: Marat's port and trade centre on the Southern Depths near Tukar, a bazaar crowded with foreign
    # merchants buying fine housewares, luxury villas built entirely of crem in its northern reaches). The rest is our
    # guess: courtyard houses of dried crem, a canopied open-air bazaar by the harbour, crem piers, walled crem villas
    "rossen_dar": feature("rossen_dar", {"type": f"{NS}:rossen_dar", "config": {
        "x": ROSSEN_DAR[0], "z": ROSSEN_DAR[1], "radius": 110,
        "dried": state(f"{NS}:dried_crem"), "hard": state(f"{NS}:hardened_crem"), "fresh": state(f"{NS}:crem"),
        "street": state("minecraft:packed_mud"), "garden": state(f"{NS}:marat_grain"),
        "canopies": [state(f"minecraft:{c}_wool") for c in ("orange", "yellow", "red", "cyan", "white", "lime")],
        "wares": [state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                  state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:flower_pot"),
                  state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"}),
                  state("minecraft:white_carpet"), state("minecraft:cyan_carpet")], "stagger": 4}},
        [{"type": f"{NS}:near_point", "x": ROSSEN_DAR[0], "z": ROSSEN_DAR[1], "radius": 155}]),
    # Jabom and Ja Dran: Rossen Dar's plan at a smaller size, each tribe with its own colours and wares (ours)
    "jabom": feature("jabom", {"type": f"{NS}:rossen_dar", "config": {
        "x": JABOM[0], "z": JABOM[1], "radius": 85,
        "dried": state(f"{NS}:dried_crem"), "hard": state(f"{NS}:hardened_crem"), "fresh": state(f"{NS}:crem"),
        "street": state("minecraft:packed_mud"), "garden": state(f"{NS}:marat_grain"),
        "canopies": [state(f"minecraft:{c}_wool") for c in ("red", "magenta", "purple", "pink", "white")],
        "wares": [state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                  state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:red_carpet"), state("minecraft:magenta_carpet"), state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"})], "style": "towered", "stagger": 6}},
        [{"type": f"{NS}:near_point", "x": JABOM[0], "z": JABOM[1], "radius": 118}]),
    # New Natanan (canon: a city on Roshar's eastern edge, likely named for the fallen Natanatan, WoR 87; nothing more
    # is told): Rossen Dar's plan in the Granite Kingdom's stone, towered, with blue canopies for the pale-blue Natan (ours)
    "new_natanan": feature("new_natanan", {"type": f"{NS}:rossen_dar", "config": {
        "x": NEW_NATANAN[0], "z": NEW_NATANAN[1], "radius": 90,
        "dried": state("minecraft:polished_granite"), "hard": state("minecraft:granite"), "fresh": state("minecraft:polished_diorite"),
        "street": state("minecraft:gravel"), "garden": state(f"{NS}:rockbud"),
        "canopies": [state(f"minecraft:{c}_wool") for c in ("light_blue", "cyan", "blue", "white")],
        "wares": [state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                  state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:light_blue_carpet"),
                  state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"})], "style": "towered", "stagger": 5}},
        [{"type": f"{NS}:near_point", "x": NEW_NATANAN[0], "z": NEW_NATANAN[1], "radius": 125}]),
    # Panatham (canon: a city of Babatharnam, whose hinged trees lie down for storms and whose old rule, TWoK 46; its look
    # isn't told): Rossen Dar's plan as a jungle town of houses on stilts, jungle-wood walls, dark hipped roofs (ours)
    "panatham": feature("panatham", {"type": f"{NS}:rossen_dar", "config": {
        "x": PANATHAM[0], "z": PANATHAM[1], "radius": 90,
        "dried": state("minecraft:jungle_planks"), "hard": state("minecraft:dark_oak_planks"), "fresh": state("minecraft:stripped_jungle_wood", {"axis": "y"}),
        "street": state("minecraft:packed_mud"), "garden": state(f"{NS}:rockbud"),
        "canopies": [state(f"minecraft:{c}_wool") for c in ("orange", "yellow", "lime", "green")],
        "wares": [state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                  state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:orange_carpet"),
                  state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"})], "style": "stilted", "stagger": 7}},
        [{"type": f"{NS}:near_point", "x": PANATHAM[0], "z": PANATHAM[1], "radius": 125}]),
    "ja_dran": feature("ja_dran", {"type": f"{NS}:rossen_dar", "config": {
        "x": JA_DRAN[0], "z": JA_DRAN[1], "radius": 65,
        "dried": state(f"{NS}:dried_crem"), "hard": state(f"{NS}:hardened_crem"), "fresh": state(f"{NS}:crem"),
        "street": state("minecraft:coarse_dirt"), "garden": state(f"{NS}:marat_grain"),
        "canopies": [state(f"minecraft:{c}_wool") for c in ("blue", "light_blue", "white", "cyan")],
        "wares": [state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                  state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:blue_carpet"), state("minecraft:white_carpet"), state("minecraft:flower_pot")], "style": "domed", "stagger": 8}},
        [{"type": f"{NS}:near_point", "x": JA_DRAN[0], "z": JA_DRAN[1], "radius": 91}]),
    # Kharbranth, the City of Bells (canon TWoK 3; docs/plans/roshar-regions/kharbranth.md): a crack in a sheltering
    # mountain, open to the harbour, daub houses up its terraces, bells, the Conclave in the rock and the Palanaeum under it
    "kharbranth": feature("kharbranth", {"type": f"{NS}:kharbranth", "config": {
        "layout": {"x": KHARBRANTH[0], "z": KHARBRANTH[1], "crack_width": 70, "crack_length": 150, "tier_run": 11, "step": 4, "peak": 95,
                   "shelf_min": 12, "shelf_max": 30, "shelf_rise": 2, "rough": 2,
                   "alley_min": 18, "alley_max": 26, "road_lamp": 12,
                   "harbour": {"wharf": [10, 16], "store_deep": [6, 8], "store_long": [8, 14], "crane": [25, 35], "steps": [20, 30],
                               "pier_width": [3, 5], "pier_len": [12, 30], "pier_gap": [10, 20], "breakwater_width": [4, 6],
                               "breakwater_turn": [60, 90], "light": [8, 10], "bollard": 4, "cargo": 0.067}},
        "terrace": {"face": state("minecraft:deepslate_bricks"), "accent": state("minecraft:tuff_bricks"), "accent_share": 0.3,
                    "cap": state("minecraft:polished_andesite"),
                    "buttress_top": state("minecraft:deepslate_brick_stairs", {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
                    "buttress_min": 5, "buttress_max": 7},
        # the mountain by height: andesite (the palette's rock) ~55%, stone ~25%, tuff and deepslate low, calcite and
        # diorite streaks high; gravel scree round the foot; snow only on gentle tops over base + 60
        "rock": {"second": [state("minecraft:stone")], "second_share": 0.3,
                 "low": [state("minecraft:tuff"), state("minecraft:deepslate", {"axis": "y"})], "low_top": 30, "low_share": 0.15,
                 "high": [state("minecraft:calcite"), state("minecraft:diorite")], "high_from": 55, "high_share": 0.12,
                 "scree": state("minecraft:gravel"), "snow_line": 60, "snow_slope": 2},
        # pass 74: rockslides down the mountain's east (lee) slopes, where loose rock the storms break off settles:
        # fans of gravel and broken stone in some 12-block bands, a loose block lying here and there (ours)
        "slide": {"rubble": [state("minecraft:gravel"), state("minecraft:gravel"), state("minecraft:cobblestone"), state("minecraft:diorite")],
                  "band": 12, "share": 0.45, "boulder": 0.12, "min_height": 1, "max_height": 70},
        "palette": {"rock": state("minecraft:andesite"), "band": state("minecraft:tuff"), "snow": state("minecraft:snow_block"),
                    "trim": state("minecraft:stone_bricks"), "floor": state("minecraft:polished_andesite"),
                    "street": state("minecraft:smooth_stone"),
                    "window": state("minecraft:glass_pane", {"north": "false", "south": "false", "east": "false", "west": "false", "waterlogged": "false"}),
                    "door": state("minecraft:spruce_door", {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
                    "shelf": state("minecraft:bookshelf"), "lamp": state(f"{NS}:sphere_lamp"),
                    "rail": state("minecraft:andesite_wall"), "deck": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
                    "pier": state("minecraft:spruce_log", {"axis": "y"}), "hospital": state("minecraft:white_terracotta"),
                    "garden": [state(f"{NS}:{n}") for n in ("shalebark_fan_rose", "shalebark_fan_ember", "shalebark_fan_gold", "shalebark_fan_blue")]},
        "detail": {"beam": state("minecraft:stripped_spruce_log", {"axis": "y"}),
                   "shutter": state("minecraft:spruce_trapdoor", {"facing": "north", "half": "bottom", "open": "true", "powered": "false", "waterlogged": "false"}),
                   "deck": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
                   "clutter": [state("minecraft:flower_pot"), state("minecraft:barrel", {"facing": "up", "open": "false"}),
                               state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"}),
                               state("minecraft:white_carpet"), state("minecraft:lantern", {"hanging": "false", "waterlogged": "false"})],
                   "cargo": [state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:hay_block", {"axis": "y"}),
                             state("minecraft:white_wool"), state("minecraft:brown_wool"),
                             state("minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})],
                   "cornice": state("minecraft:stone_brick_stairs", {"facing": "north", "half": "top", "shape": "straight", "waterlogged": "false"}),
                   "cornice_corner": state("minecraft:stone_brick_slab", {"type": "top", "waterlogged": "false"}),
                   "sill": state("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}),
                   "awning": [state(f"minecraft:{c}_wool") for c in ("white", "light_gray", "red", "yellow")],
                   # canon (TWoK 3): red and orange most, now and then blue or yellow; two or three shades of each
                   "shades": [[state("minecraft:red_terracotta"), state("minecraft:pink_terracotta"), state("minecraft:brown_terracotta")],
                              [state("minecraft:orange_terracotta"), state("minecraft:terracotta")],
                              [state("minecraft:light_blue_terracotta"), state("minecraft:cyan_terracotta")],
                              [state("minecraft:yellow_terracotta"), state("minecraft:white_terracotta")]],
                   "shade_weights": [40, 35, 12, 13],
                   "chain": state("minecraft:chain", {"axis": "y", "waterlogged": "false"}),
                   "steel_door": state("minecraft:iron_door", {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"}),
                   # canon: the Conclave's entrance painted white, squat metal-coloured domes on the ledges above
                   "facade": state("minecraft:calcite"), "dome": state("minecraft:waxed_cut_copper")}}},
        [{"type": f"{NS}:near_point", "x": KHARBRANTH[0], "z": KHARBRANTH[1], "radius": 760}]),
    "drain_cracks": feature("drain_cracks", {"type": f"{NS}:drain_crack", "config": {"min_length": 6, "max_length": 16, "max_depth": 2}},
                            on_surface(1)),
})

# ------------------------------------------------------------------ the seas and the polar ice (docs/plans/roshar-regions/seas.md)
# Canon says little of Roshar's seas: santhids, great shelled beasts crusted with seaweed and small crystals, follow ships
# (Words of Radiance 1); being caught at sea in a highstorm means death. Roshar lies mostly in the southern hemisphere,
# and the Frostlands are its cold south. Guesses: the shallow floors carry shell beds (the broken carapace of sea
# creatures, our dead_carapace) and sea fronds, the dark weed of the santhid's shell; the deep floor only the odd shell
# bed. Pack ice drifts in packed and blue icebergs over a freezing sea; the polar ice sheet is combed by the storms into
# ice ridges, blunt to the east, with deep snow (our storm_ridge feature in packed ice).
SEA_FLOOR = lambda chance: [{"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
                            {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"}, {"type": "minecraft:biome"}]
F.update({
    "shell_beds": feature("shell_beds", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": simple(state(f"{NS}:dead_carapace")), "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:sand", "minecraft:gravel", "minecraft:stone"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 4}, "half_height": 1}},
        SEA_FLOOR(1)[:-1] + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    "shell_beds_deep": feature("shell_beds_deep", {"type": "minecraft:disk", "config": {
        "state_provider": {"fallback": simple(state(f"{NS}:dead_carapace")), "rules": []},
        "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:sand", "minecraft:gravel", "minecraft:stone"]},
        "radius": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 3}, "half_height": 1}},
        SEA_FLOOR(8)[:-1] + [{"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    # crystal flecks on the shell beds (canon: small crystals crust santhid shells, WoR 1; on the beds of broken shell: ours)
    "shell_crystals": feature("shell_crystals", {"type": "minecraft:random_patch", "config": {"tries": 24, "xz_spread": 4, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:shell_crystals", {"facing": "up", "waterlogged": "true"}))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:water"},
                        {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": f"{NS}:dead_carapace"}]}}]}}},
        SEA_FLOOR(2)),
    "shell_crystals_deep": feature("shell_crystals_deep", {"type": "minecraft:random_patch", "config": {"tries": 16, "xz_spread": 3, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:shell_crystals", {"facing": "up", "waterlogged": "true"}))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:water"},
                        {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": f"{NS}:dead_carapace"}]}}]}}},
        SEA_FLOOR(6)),
    # shellfood beds (canon: Herdazian food is mostly shellfood, Coppermind; where they grow is ours): knots of small
    # shellfish on any rock floor under shallow water
    "shellfood_beds": feature("shellfood_beds", {"type": "minecraft:random_patch", "config": {"tries": 20, "xz_spread": 5, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:shellfood_bed", {"facing": "up", "waterlogged": "true"}))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:water"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}]}}},
        SEA_FLOOR(3)),
    "sea_fronds": feature("sea_fronds", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 6, "y_spread": 2,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:sea_frond"))}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:water"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"}]}}]}}},
        [{"type": "minecraft:count", "count": 2}] + SEA_FLOOR(1)[1:]),
    "ice_ridges": feature("ice_ridges", {"type": f"{NS}:storm_ridge", "config": {
        "block": state("minecraft:packed_ice"), "min_length": 10, "max_length": 26, "min_height": 2, "max_height": 5,
        "max_half_width": 3}}, rare_surface(3)),
})
SEA_LOOK = {"water": (52, 112, 170), "water_fog": (18, 44, 80)}

# ------------------------------------------------------------------ Shadesmar's land (docs/plans/roshar-regions/shadesmar.md)
# Canon (Fandom: Shadesmar; Coppermind via search): the land is black obsidian ridges under a black sky; its plants and
# trees are obsidian, glass or crystal in many colours, some brittle; mushroom-shaped obsidian growths reach the height
# of a tree and live very slowly (Oathbringer 97). Along the northern shores of the Sea of Lost Lights grow fern-like
# plants and mushroom trees; further south a jungle of black trees with many-coloured leaves; at the southern edge,
# leafless crystal trees with spiky limbs; true forests near the Thaylenah Oathgate and Lasting Integrity. Plants grow
# where people think of a place (Brandon), so the great land regions mirroring open ocean (the Nexuses) stay nearly
# bare, and the glass-leaved black trees grow on the isles. Which of our Shadesmar biomes gets which is our guess.
def glass_tree(trunk, leaves, placer, trunk_placer):
    return {"type": "minecraft:tree", "config": {
        "trunk_provider": simple(state(trunk)), "trunk_placer": trunk_placer,
        "foliage_provider": leaves, "foliage_placer": placer,
        "dirt_provider": simple(state("minecraft:obsidian")),
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
        "decorators": [], "ignore_vines": True, "force_dirt": False}}
SM_PLACE = lambda chance: rare_surface(chance)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]
F.update({
    "stone_mushrooms": feature("stone_mushrooms", {"type": f"{NS}:stone_mushroom", "config": {
        "stem": state("minecraft:obsidian"), "cap": state("minecraft:obsidian"), "underside": state("minecraft:crying_obsidian"),
        "min_height": 4, "max_height": 9, "max_radius": 3}}, SM_PLACE(3)),
    # many ferns are black, some bright like stained glass (canon)
    "glassferns": feature("glassferns", patch(weighted([(state(f"{NS}:glassfern_black"), 5), (state(f"{NS}:glassfern"), 3),
                                                        (state(f"{NS}:glassfern_rose"), 1), (state(f"{NS}:glassfern_amber"), 1)]),
                                              24, 5, state(f"{NS}:glassfern")), rare_surface(1)),
    # Brandon: plants grow where people think of a place, and few think of the open ocean these lands mirror
    "glassferns_sparse": feature("glassferns_sparse", patch(simple(state(f"{NS}:glassfern")), 8, 4, state(f"{NS}:glassfern")), rare_surface(6)),
    "glass_jungle": feature("glass_jungle", glass_tree("minecraft:tinted_glass",
        weighted([(state(f"minecraft:{c}_stained_glass"), w) for c, w in (("cyan", 3), ("magenta", 2), ("light_blue", 3), ("purple", 2), ("lime", 1), ("orange", 1))]),
        {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 3},
        {"type": "minecraft:straight_trunk_placer", "base_height": 5, "height_rand_a": 3, "height_rand_b": 0}),
        [{"type": "minecraft:count", "count": 3}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         SOLID_BELOW, {"type": "minecraft:biome"}]),
    "crystal_trees": feature("crystal_trees", glass_tree("minecraft:light_blue_stained_glass",
        simple(state("minecraft:white_stained_glass")),
        {"type": "minecraft:blob_foliage_placer", "radius": 0, "offset": 0, "height": 1},
        {"type": "minecraft:forking_trunk_placer", "base_height": 4, "height_rand_a": 3, "height_rand_b": 2}), SM_PLACE(2)),
    # red trees whose limbs end in minerals (canon: on the isle with the black, many-coloured-leaved jungle; Oathbringer):
    # red glass forking trunks tipped with knots of amethyst, calcite and raw copper, crystal clusters standing on them
    "mineral_trees": feature("mineral_trees", {**(lambda t: {**t, "config": {**t["config"], "decorators": [
        {"type": "minecraft:attached_to_leaves", "probability": 0.5, "exclusion_radius_xz": 0, "exclusion_radius_y": 0,
         "required_empty_blocks": 1, "directions": ["up"],
         "block_provider": simple(state("minecraft:amethyst_cluster", {"facing": "up", "waterlogged": "false"}))}]}})(
        glass_tree("minecraft:red_stained_glass",
                   weighted([(state("minecraft:amethyst_block"), 3), (state("minecraft:calcite"), 2), (state("minecraft:raw_copper_block"), 1)]),
                   {"type": "minecraft:blob_foliage_placer", "radius": 1, "offset": 1, "height": 2},
                   {"type": "minecraft:forking_trunk_placer", "base_height": 5, "height_rand_a": 3, "height_rand_b": 2}))},
        [{"type": "minecraft:count", "count": 1}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         SOLID_BELOW, {"type": "minecraft:biome"}]),
})

# ------------------------------------------------------------------ Urithiru (docs/plans/roshar-regions/urithiru.md)
# The mountains of Ur round the tower, above the storms: cold thin air, barren peaks under deep pristine snow (canon),
# life only in pockets. The strata, the bands of brown, yellow, red, orange and emerald in Urithiru's stone (canon), are
# the tower's carved walls, not the mountains' rock: the strata blocks exist for building the tower and are not placed in
# the wild.
STRATA = ["brown", "yellow", "red", "orange", "emerald"]
F.update({
    "deep_snow": feature("deep_snow", patch(weighted([(state("minecraft:snow", {"layers": str(n)}), w) for n, w in ((2, 3), (3, 3), (4, 2), (5, 1), (6, 1))]),
                                            48, 6, state("minecraft:snow", {"layers": "1"})), on_surface(3)),
})
URITHIRU_LOOK = {"sky": (120, 156, 214), "fog": (214, 222, 236)}

# ------------------------------------------------------------------ the Storm Barrens (docs/plans/roshar-regions/stormbarrens.md)
# The easternmost coast of old Natanatan facing the Origin, where the storms are fiercest (canon): soil stripped to bare
# dark rock (basalt, a guess kept muted; Natanatan's granite boulders carry the Granite Kingdom), wind-carved ridges with blunt heads east and tails west (our storm_ridge feature), spindly pillars, and only
# scattered clusters of stonebiters (our name for the deep crimson rockbuds that eat stone, TWoK 46).
STONEBITER = state(f"{NS}:stonebiter")
F.update({
    "storm_ridges": feature("storm_ridges", {"type": f"{NS}:storm_ridge", "config": {
        "block": state("minecraft:smooth_basalt"), "min_length": 12, "max_length": 30, "min_height": 3, "max_height": 7,
        "max_half_width": 3}}, rare_surface(2)),
    "stonebiters": feature("stonebiters", patch(simple(STONEBITER), 8, 2, STONEBITER), rare_surface(3)),
    # spindly stone pillars (canon: the storms wear the far east into small plateaus and spindly pillars)
    "storm_pillars": feature("storm_pillars", {"type": "minecraft:block_column", "config": {
        "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 4, "max_inclusive": 10}, "provider": simple(state("minecraft:smooth_basalt"))},
                   {"height": {"type": "minecraft:uniform", "min_inclusive": 0, "max_inclusive": 2}, "provider": simple(state("minecraft:polished_blackstone_wall"))}],
        "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", f"{NS}:crem_layer"]},
        "prioritize_tip": True}}, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
})
BARRENS_LOOK = {"grass": (120, 120, 104), "fog": (150, 156, 168), "sky": (110, 128, 156), "water": (40, 64, 96), "water_fog": (16, 30, 46)}

# ------------------------------------------------------------------ Natanatan (docs/plans/roshar-regions/natanatan.md)
# The fallen kingdom nearest the Origin, where the storms hit first: desolate plains and overgrown forests (canon), no
# people. Stormbent trees (a guess, our leaning_tree feature) grow thick in old overgrown stands, low trunks stepping
# west with the wind and crowns combed out to the lee; elsewhere open tuff with granite boulders (the Granite Kingdom),
# prickletac, and the odd greatshell's bones (a guess; canon has greatshells hunted there).
def stormbent(lean):
    return {"type": f"{NS}:leaning_tree", "config": {
        "trunk": state(f"{NS}:stormbent_log", {"axis": "y"}),
        "crown": state(f"{NS}:stormbent_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
        "min_height": 3, "max_height": 6, "lean_chance": lean}}
F.update({
    "stormbent_forest": feature("stormbent_forest", stormbent(0.55), [
        {"type": "minecraft:noise_threshold_count", "noise_level": 0.15, "below_noise": 0, "above_noise": 10},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "stormbent_lone": feature("stormbent_lone", stormbent(0.7), rare_surface(6)),
    # jungle undergrowth in the overgrown stands (canon: Natanatan is overgrown forest and jungle; what grows under it
    # is our guess): thick snarlbrush, knobweed and fingermoss on the floor, lee vines up the trunks' west sides
    "stormbent_undergrowth": feature("stormbent_undergrowth", patch(weighted([(state(f"{NS}:snarlbrush"), 4), (state(f"{NS}:knobweed"), 2),
        (state(f"{NS}:fingermoss"), 1)]), 48, 6, state(f"{NS}:snarlbrush")), [
        {"type": "minecraft:noise_threshold_count", "noise_level": 0.15, "below_noise": 0, "above_noise": 5},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "stormbent_creepers": feature("stormbent_creepers", {"type": f"{NS}:faced_crust", "config": {
        "block": state(f"{NS}:lee_vines"), "side": "west", "spread": 7, "tries": 128}}, [
        {"type": "minecraft:noise_threshold_count", "noise_level": 0.15, "below_noise": 0, "above_noise": 3},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    # the crumbling east coast (canon, Fandom: Highstorm: the storms are fiercest in the east and leave crumbling cliffs
    # and jagged rock): tuff stacks banded with granite in the shallows, a broken shelf of fallen slabs, rubble ashore
    "crumbling_coast": feature("crumbling_coast", {"type": f"{NS}:crumbling_coast", "config": {
        "stack": state("minecraft:tuff"), "band": state("minecraft:granite"), "rubble": state("minecraft:cobbled_deepslate"),
        "storm_side": "east", "shore_reach": 12, "min_stacks": 1, "max_stacks": 4, "min_height": 4, "max_height": 11,
        "spread": 7, "notch_chance": 0.45, "rubble_tries": 14}}, rare_surface(1)),
    # the Storm Barrens' crumbling sea cliffs (stormbarrens.md; canon: the storms leave the east crumbling cliffs and jagged
    # rock): basalt stacks banded with blackstone wherever this strip meets the sea, taller and closer set than Natanatan's
    "crumbling_cliffs_barrens": feature("crumbling_cliffs_barrens", {"type": f"{NS}:crumbling_coast", "config": {
        "stack": state("minecraft:basalt", {"axis": "y"}), "band": state("minecraft:blackstone"), "rubble": state("minecraft:smooth_basalt"),
        "storm_side": "east", "any_side": True, "shore_reach": 12, "min_stacks": 2, "max_stacks": 5, "min_height": 6, "max_height": 15,
        "spread": 8, "notch_chance": 0.55, "rubble_tries": 18}}, rare_surface(1)),
    "natan_boulders": feature("natan_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:granite")}}, rare_surface(3)),
    "hunted_greatshells": feature("hunted_greatshells", {"type": f"{NS}:greatshell_remains", "config": {
        "block": state(f"{NS}:dead_carapace"), "min_length": 9, "max_length": 18, "broken_chance": 0.6}}, rare_surface(30)),
})
NATAN_LOOK = {"grass": (128, 138, 96), "fog": (196, 196, 184), "sky": (138, 162, 194)}

# ------------------------------------------------------------------ Aimia (docs/plans/roshar-regions/aimia.md)
# Islands Scoured of their people over the lanceryn, the fabrials that kept them alive broken, cold and storms returned:
# dark deepslate under thick crem, almost nothing growing; rare bleached greatshell remains (canon: dead greatshells on
# Akinah's beach) and rare dark rock spires (canon: Akinah's formations), spread thin as stand-ins until Akinah itself
# is built.
DEAD_SHELL = f"{NS}:dead_carapace"
F.update({
    "greatshell_remains": feature("greatshell_remains", {"type": f"{NS}:greatshell_remains", "config": {
        "block": state(DEAD_SHELL), "min_length": 7, "max_length": 15, "broken_chance": 0.4}}, rare_surface(24)),
    "dark_spires": feature("dark_spires", {"type": "minecraft:block_column", "config": {
        "layers": [{"height": {"type": "minecraft:uniform", "min_inclusive": 6, "max_inclusive": 14}, "provider": simple(state("minecraft:polished_deepslate"))},
                   {"height": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 3}, "provider": simple(state("minecraft:deepslate_tile_wall"))}],
        "direction": "up", "allowed_placement": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:air", f"{NS}:stonegrass", f"{NS}:crem_layer"]},
        "prioritize_tip": True}}, rare_surface(16)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "shell_shards": feature("shell_shards", {"type": "minecraft:forest_rock", "config": {"state": state(DEAD_SHELL)}}, rare_surface(20)),
})
AIMIA_LOOK = {"grass": (118, 128, 110), "fog": (170, 178, 190), "sky": (132, 150, 178), "water": (40, 84, 120), "water_fog": (18, 40, 60)}

# ------------------------------------------------------------------ Iri (docs/plans/roshar-regions/iri.md)
# Warm, lush north-western plains (canon: Iri's warm climate and its plains). Goldgrass (a guess, golden like the
# Iriali's hair) grows in tall waving swathes over pale sandstone, with frillbloom fans and fingermoss on the rock.
GOLDGRASS = state(f"{NS}:goldgrass")
# leetail: only where rock stands 1-3 blocks to the east, so it trails west of every boulder and step (the lee side of
# storms out of the east)
LEETAIL = state(f"{NS}:leetail")
F["leetails"] = feature("leetails", {"type": "minecraft:random_patch", "config": {"tries": 40, "xz_spread": 7, "y_spread": 2, "feature": {
    "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(LEETAIL)}},
    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, {"type": "minecraft:would_survive", "state": LEETAIL},
        {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:solid", "offset": [d, dy, 0]} for d in (1, 2, 3) for dy in (0, 1)]}]}}]}}},
    on_surface(2))
MISTCUP = state(f"{NS}:mistcup")
F["mistcups"] = feature("mistcups", patch(simple(MISTCUP), 28, 5, MISTCUP), on_surface(2))
# pass 82: rimeknot (ours) on the high peaks' bare rock between the snow (Urithiru, Thaylen and Misted peaks)
RIMEKNOT = state(f"{NS}:rimeknot")
_rk = patch(simple(RIMEKNOT), 32, 6, RIMEKNOT)
_rk["config"]["feature"]["placement"][0]["predicate"]["predicates"].append(       # bare rock only, never on the snow
    {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0],
                                            "blocks": ["minecraft:snow_block", "minecraft:powder_snow", "minecraft:packed_ice"]}})
F["rimeknots"] = feature("rimeknots", _rk, on_surface(3))
# pass 94: the Frostlands' ice pans grew rockbuds on the ice; there they keep to the rock
_rb = patch(simple(ROCKBUD), 6, 6, ROCKBUD)
_rb["config"]["feature"]["placement"][0]["predicate"]["predicates"].append(
    {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0],
                                            "blocks": ["minecraft:packed_ice", "minecraft:ice", "minecraft:blue_ice"]}})
F["rockbuds_off_ice"] = feature("rockbuds_off_ice", _rb, on_surface(1))
# pass 84: rustcup (ours) in Emul's dry red rock country: a squat cup of leathery rust-red leaves that catches storm water
# and shuts into a hard knot while the storm passes
RUSTCUP = state(f"{NS}:rustcup")
F["rustcups"] = feature("rustcups", patch(simple(RUSTCUP), 40, 6, RUSTCUP), on_surface(3))
# pass 86: stonefist (ours) in the Storm Barrens, where the storms are worst: a shut bulb of shell plates that grows only
# hard in the lee of rock (solid 1-2 blocks to the east, the side the storms come from)
STONEFIST = state(f"{NS}:stonefist")
# pass 109: barnaclebud (ours) on the Uncharted isles' bare sea rock: ribbed cones that clamp shut before a storm
BARNACLEBUD = state(f"{NS}:barnaclebud")
# pass 116: floodwrack (ours) on the Plains' chasm floors: strap leaves hooked into the rock that lie flat in the floods
FLOODWRACK = state(f"{NS}:floodwrack")
F["floodwrack"] = feature("floodwrack", patch(simple(FLOODWRACK), 48, 6, FLOODWRACK), on_surface(4))
# pass 183: bonewort (ours) in the Storm Barrens ridge fields: a spined rib whose spines fold flat before a storm
BONEWORT = state(f"{NS}:bonewort")
F["boneworts"] = feature("boneworts", patch(simple(BONEWORT), 40, 6, BONEWORT), on_surface(2))
# pass 182: crookstem (ours) on the Urithiru scree: a crooked stalk that curls into a coil before a storm
CROOKSTEM = state(f"{NS}:crookstem")
F["crookstems"] = feature("crookstems", patch(simple(CROOKSTEM), 40, 6, CROOKSTEM), on_surface(1))
# pass 181: flaresprig (ours) on the Horneater slate ridges: forked sprigs that fold into one prong before a storm
FLARESPRIG = state(f"{NS}:flaresprig")
F["flaresprigs"] = feature("flaresprigs", patch(simple(FLARESPRIG), 40, 6, FLARESPRIG), on_surface(2))
# pass 180: dewspire (ours) on the Misted open slopes: mist-drinking cups that telescope down before a storm
DEWSPIRE = state(f"{NS}:dewspire")
F["dewspires"] = feature("dewspires", patch(simple(DEWSPIRE), 40, 6, DEWSPIRE), on_surface(2))
# pass 179: spearwort (ours) in Herdaz's broken fields: pale bracts that clamp to a point before a storm
SPEARWORT = state(f"{NS}:spearwort")
F["spearworts"] = feature("spearworts", patch(simple(SPEARWORT), 40, 6, SPEARWORT), on_surface(2))
# pass 178: rollpad (ours) on Steen's longroot flats: broad pads that roll into tubes before a storm
ROLLPAD = state(f"{NS}:rollpad")
F["rollpads"] = feature("rollpads", patch(simple(ROLLPAD), 40, 6, ROLLPAD), on_surface(2))
# pass 177: plateleaf (ours) in Aimia's shell graveyard: leaf plates that stack into a column before a storm
PLATELEAF = state(f"{NS}:plateleaf")
F["plateleaves"] = feature("plateleaves", patch(simple(PLATELEAF), 40, 6, PLATELEAF), on_surface(2))
# pass 176: beadwort (ours) on the Hexi open ripples: bead-pods that press into one knot before a storm
BEADWORT = state(f"{NS}:beadwort")
F["beadworts"] = feature("beadworts", patch(simple(BEADWORT), 40, 6, BEADWORT), on_surface(2))
# pass 175: funnelwort (ours) on Emul's runoff flats: a grooved rosette that folds into a cone before a storm
FUNNELWORT = state(f"{NS}:funnelwort")
F["funnelworts"] = feature("funnelworts", patch(simple(FUNNELWORT), 40, 6, FUNNELWORT), on_surface(2))
# pass 174: tufthorn (ours) on Marat's tor fields: a knob whose bristles pull back inside before a storm
TUFTHORN = state(f"{NS}:tufthorn")
F["tufthorns"] = feature("tufthorns", patch(simple(TUFTHORN), 40, 6, TUFTHORN), on_surface(2))
# pass 173: clampleaf (ours) on Alethkar's farmland: paired leaves that snap shut into a clamshell before a storm
CLAMPLEAF = state(f"{NS}:clampleaf")
F["clampleaves"] = feature("clampleaves", patch(simple(CLAMPLEAF), 40, 6, CLAMPLEAF), on_surface(2))
# pass 172: spoolwort (ours) on Iri's goldgrass prairie: ribbon leaves that wind into a spool before a storm
SPOOLWORT = state(f"{NS}:spoolwort")
F["spoolworts"] = feature("spoolworts", patch(simple(SPOOLWORT), 40, 6, SPOOLWORT), on_surface(3))
# pass 171: lanternwort (ours) in the Thaylen mastwood forest: a ribbed cage that clamps into a pod before a storm
LANTERNWORT = state(f"{NS}:lanternwort")
F["lanternworts"] = feature("lanternworts", patch(simple(LANTERNWORT), 40, 6, LANTERNWORT), on_surface(3))
# pass 170: dustplume (ours) on Jah Keved's quarry hills: ochre plumes that fold under a chalky crust before a storm
DUSTPLUME = state(f"{NS}:dustplume")
F["dustplumes"] = feature("dustplumes", patch(simple(DUSTPLUME), 40, 6, DUSTPLUME), on_surface(3))
# pass 169: shellcoil (ours) in Jah Keved's jella woods: a frond that rolls into a hard spiral before a storm
SHELLCOIL = state(f"{NS}:shellcoil")
F["shellcoils"] = feature("shellcoils", patch(simple(SHELLCOIL), 40, 6, SHELLCOIL), on_surface(3))
# pass 168: rimebulb (ours) on Aimia's frozen scour: a glassy bulb whose whiskers draw in before a storm
RIMEBULB = state(f"{NS}:rimebulb")
F["rimebulbs"] = feature("rimebulbs", patch(simple(RIMEBULB), 40, 6, RIMEBULB), on_surface(2))
# pass 167: knucklewort (ours) in the Storm Barrens pillar fields: stubby fingers that curl into a fist before a storm
KNUCKLEWORT = state(f"{NS}:knucklewort")
F["knuckleworts"] = feature("knuckleworts", patch(simple(KNUCKLEWORT), 40, 6, KNUCKLEWORT), on_surface(2))
# pass 166: crestwort (ours) on Herdaz's boulder fields: a rust-red comb of scales that folds flat before a storm
CRESTWORT = state(f"{NS}:crestwort")
F["crestworts"] = feature("crestworts", patch(simple(CRESTWORT), 40, 6, CRESTWORT), on_surface(2))
# pass 165: fancomb (ours) on the Makabak ridge lanes: a stiff fan of blades that snaps shut flat before a storm
FANCOMB = state(f"{NS}:fancomb")
F["fancombs"] = feature("fancombs", patch(simple(FANCOMB), 40, 6, FANCOMB), on_surface(4))
# pass 164: foldbell (ours) on Steen's town country: a hanging bell of petals that folds into a hard husk for a storm
FOLDBELL = state(f"{NS}:foldbell")
F["foldbells"] = feature("foldbells", patch(simple(FOLDBELL), 40, 6, FOLDBELL), on_surface(4))
# pass 163: gritwort (ours) round Rira's mines: a cushion rooted in the gravel that pulls its leaves under the grit
GRITWORT = state(f"{NS}:gritwort")
F["gritworts"] = feature("gritworts", patch(simple(GRITWORT), 40, 6, GRITWORT), on_surface(4))
# pass 162: pikeleaf (ours) on Emul's war marches: a sheaf of stiff blades turned edge-on to the storms
PIKELEAF = state(f"{NS}:pikeleaf")
F["pikeleaves"] = feature("pikeleaves", patch(simple(PIKELEAF), 40, 6, PIKELEAF), on_surface(4))
# pass 161: cremwort (ours) on the Marat crem pans: a squat knob that lets the crem set over it into a shell
CREMWORT = state(f"{NS}:cremwort")
F["cremworts"] = feature("cremworts", patch(simple(CREMWORT), 40, 6, CREMWORT), on_surface(5))
# pass 141: boltcress (ours) on the Storm Barrens' fulgurite flats: blue-grey strap leaves pressed flat, combed downwind
BOLTCRESS = state(f"{NS}:boltcress")
F["boltcress"] = feature("boltcress", patch(simple(BOLTCRESS), 40, 6, BOLTCRESS), on_surface(5))
# pass 138: clasproot (ours) on the Hexi scoured slopes: a flat leathery disc rooted all round its rim, no edge to lift
CLASPROOT = state(f"{NS}:clasproot")
F["clasproots"] = feature("clasproots", patch(simple(CLASPROOT), 40, 6, CLASPROOT), on_surface(6))
# pass 128: shellcap (ours) on the Reshi isles' shell ridges: flat scale-leaf rosettes that close down flat before a storm
SHELLCAP = state(f"{NS}:shellcap")
F["shellcaps"] = feature("shellcaps", patch(simple(SHELLCAP), 40, 6, SHELLCAP), on_surface(5))
F["barnaclebuds"] = feature("barnaclebuds", patch(simple(BARNACLEBUD), 36, 5, BARNACLEBUD), on_surface(4))
F["stonefists"] = feature("stonefists", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 8, "y_spread": 2, "feature": {
    "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(STONEFIST)}},
    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, {"type": "minecraft:would_survive", "state": STONEFIST},
        {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:solid", "offset": [d, 0, 0]} for d in (1, 2)]}]}}]}}},
    on_surface(4))
NOOKWORT = state(f"{NS}:nookwort")
_NOOKS = [((1, 0, 0), (0, 0, 1)), ((1, 0, 0), (0, 0, -1)), ((-1, 0, 0), (0, 0, 1)), ((-1, 0, 0), (0, 0, -1))]
F["nookworts"] = feature("nookworts", {"type": "minecraft:random_patch", "config": {"tries": 96, "xz_spread": 7, "y_spread": 2, "feature": {
    "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(NOOKWORT)}},
    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"}, {"type": "minecraft:would_survive", "state": NOOKWORT},
        {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:solid", "offset": list(a)}, {"type": "minecraft:solid", "offset": list(b)}]} for a, b in _NOOKS]}]}}]}}},
    on_surface(6))
STORMLICHEN = state(f"{NS}:stormlichen")
F["stormlichen"] = feature("stormlichen", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 5, "y_spread": 1, "feature": {
    "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(STORMLICHEN)}},
    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
        {"type": "minecraft:solid", "offset": [0, -1, 0]}]}}]}}},
    [{"type": "minecraft:count", "count": 3}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
     {"type": "minecraft:biome"}])
FULGURITE = state(f"{NS}:fulgurite")
F["fulgurites"] = feature("fulgurites", patch(simple(FULGURITE), 10, 3, FULGURITE),
                          [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
                           {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}])
# Urithiru's scree (canon: the tower stands among high, cold, bare peaks, Oathbringer; the scree is ours): fans of
# frost-split rubble below every rise, gravel and broken stone, and loose slabs of rock lying about
_SLAB = lambda n: state(f"minecraft:{n}_slab", {"type": "bottom", "waterlogged": "false"})
F["scree_gravel"] = feature("scree_gravel", {"type": "minecraft:disk", "config": {
    "state_provider": {"fallback": {"type": "minecraft:weighted_state_provider", "entries": [
        {"weight": 6, "data": state("minecraft:gravel")}, {"weight": 4, "data": state("minecraft:cobblestone")},
        {"weight": 3, "data": state("minecraft:andesite")}, {"weight": 2, "data": state("minecraft:tuff")}]}, "rules": []},
    "target": {"type": "minecraft:matching_blocks", "blocks": ["minecraft:stone", "minecraft:andesite", "minecraft:calcite", f"{NS}:stonegrass",
                                                                "minecraft:snow_block", "minecraft:dirt"]},
    "radius": {"type": "minecraft:uniform", "min_inclusive": 2, "max_inclusive": 6}, "half_height": 1}},
    [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
     {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}])
F["scree_stones"] = feature("scree_stones", patch(weighted([(_SLAB("cobblestone"), 4), (_SLAB("stone"), 3), (_SLAB("andesite"), 3),
                                                             (state("minecraft:cobblestone"), 1)]), 24, 5, None, sturdy_below=True), on_surface(2))
STORMLICHEN_BIOMES = ("central_highlands", "unclaimed_hills", "northern_highlands", "urithiru_foothills", "hexi_highlands")
NOOKWORT_BIOMES = ("northern_highlands", "horneater_foothills", "herdaz_crags", "kharbranth_cliffs")
MISTCUP_BIOMES = ("misted_foothills", "misted_mountains")
RIMEKNOT_BIOMES = ("urithiru_peaks", "thaylen_peaks", "misted_mountains")
RUSTCUP_BIOMES = ("emul_rocklands",)
STONEFIST_BIOMES = ("storm_barrens",)
BARNACLEBUD_BIOMES = ("uncharted_isles",)
FLOODWRACK_BIOMES = ("shattered_plains_chasm",)
LEETAIL_BIOMES = ("hexi_highlands", "horneater_foothills", "northern_highlands", "unclaimed_hills", "central_highlands", "urithiru_foothills")
F.update({
    "goldgrass_swathes": feature("goldgrass_swathes", patch(simple(GOLDGRASS), 64, 7, GOLDGRASS),
                                 [{"type": "minecraft:noise_threshold_count", "noise_level": 0.0, "below_noise": 1, "above_noise": 5},
                                  {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
                                  {"type": "minecraft:biome"}]),
    # ponds with dripgrass (canon: Lake Iri is harvested for it); small and scattered here, the lake itself is map work
    "iri_ponds": feature("iri_ponds", {"type": "minecraft:waterlogged_vegetation_patch", "config": {
        "replaceable": f"#{NS}:pool_replaceable", "ground_state": simple(state("minecraft:mud")),
        "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:dripgrass"))}}, "placement": []},
        "surface": "floor", "depth": 2, "vertical_range": 5, "extra_bottom_block_chance": 0.3, "vegetation_chance": 0.5,
        "xz_radius": {"type": "minecraft:uniform", "min_inclusive": 3, "max_inclusive": 6}, "extra_edge_column_chance": 0.5}},
        rare_surface(6)),
    "iri_boulders": feature("iri_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:smooth_sandstone")}}, rare_surface(5)),
    # pass 81: Iri's shores (canon: a warm, golden land; its coast is not described): the golden ground breaks down into
    # strands of sand and shingle where it meets the water, sea or pond (ours)
    "iri_strands": feature("iri_strands", {"type": "minecraft:random_patch", "config": {"tries": 96, "xz_spread": 7, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": weighted([(state("minecraft:sand"), 3), (state("minecraft:gravel"), 4),
                                                                                      (state("minecraft:sandstone"), 1)])}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": ["minecraft:smooth_sandstone", f"{NS}:stonegrass", LOESS,
                                                             LAKEBED, "minecraft:dripstone_block", "minecraft:packed_mud", "minecraft:gravel", "minecraft:mud"]},
            {"type": "minecraft:matching_blocks", "offset": [0, 1, 0], "blocks": ["minecraft:air", "minecraft:short_grass", f"{NS}:goldgrass"]},
            {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:matching_fluids", "offset": o, "fluids": "minecraft:water"}
                                                         for o in ([1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1], [2, 0, 0], [-2, 0, 0], [0, 0, 2], [0, 0, -2],
                                                                   [3, 0, 0], [-3, 0, 0], [0, 0, 3], [0, 0, -3])]}]}}]}}},
        [{"type": "minecraft:count", "count": 5}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
})
IRI_LOOK = {"grass": (150, 162, 82), "fog": (204, 212, 194), "sky": (140, 176, 208), "water": (64, 150, 160), "water_fog": (28, 74, 80)}

# ------------------------------------------------------------------ Babatharnam (docs/plans/roshar-regions/babatharnam.md)
# Warm and humid between the Purelake and the western mountains. Canon: trees that lie down flat, trunk and all, as if
# hinged, when a highstorm comes (TWoK 46), and very tasty snails (TWoK 46). Hinge trees (our own feature type) stand
# in thick stands, a share found still lying after the last storm; snail shells on the rock.
def hinge_tree(lying):
    return {"type": f"{NS}:hinge_tree", "config": {
        "trunk": state(f"{NS}:hingetree_log", {"axis": "y"}),
        "crown": state(f"{NS}:hingetree_fronds", {"persistent": "true", "distance": "7", "waterlogged": "false"}),
        "min_length": 3, "max_length": 5, "lying_chance": lying,     # squat (Aaron: short, stubby wood plants)
        "foot": state(f"{NS}:hingetree_foot", {"lying": "false", "facing": "west"})}}
SNAIL = state(f"{NS}:babath_snail", {"waterlogged": "false"})
F.update({
    "hinge_trees": feature("hinge_trees", hinge_tree(0.12), [{"type": "minecraft:count", "count": 6}, {"type": "minecraft:in_square"},
                                                            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "babath_snails": feature("babath_snails", patch(simple(SNAIL), 10, 4, SNAIL), rare_surface(2)),
    # Kharbranth: snails on the shalebark (canon, Shallan's sketches: snails and cremlings crawl over shalebark); a shell
    # only where a shalebark crust is right beside it
    "shalebark_snails": feature("shalebark_snails", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 6, "y_spread": 4,
        "feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(SNAIL)}},
                    "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                        {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
                        {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
                        {"type": "minecraft:any_of", "predicates": [
                            {"type": "minecraft:matching_blocks", "offset": o, "blocks": [f"{NS}:shalebark_crust_{c}" for c, _, _ in SHALEBARK_KINDS]}
                            for o in ([1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1], [1, -1, 0], [-1, -1, 0], [0, -1, 1], [0, -1, -1])]}]}}]}}},
        on_surface(3)),
})
BABATH_LOOK = {"grass": (84, 156, 70), "fog": (196, 212, 190), "water": (54, 138, 120), "water_fog": (24, 70, 58)}

# ------------------------------------------------------------------ Rira (docs/plans/roshar-regions/rira.md)
# Warm, lush north-west; canon names its "sunken forests". Here: broad shallow flooded hollows with sinkwood (a guess)
# standing in them, lily pads between; a few sinkwoods on dry ground too. Sinkwood is squat like every tree outside
# Shinovar (Aaron 2026-12-21: no tall trees, sturdy short wood; our storm_tree): a thick pale water-stained bole two or
# three high on a splay of prop roots, like a mangrove's, braced against the storm surge, and low wide limbs ending in
# flat dark crowns that lean to the lee.
SINKWOOD = storm_tree(f"{NS}:sinkwood_log", simple(state(f"{NS}:sinkwood_leaves", {"persistent": "true", "distance": "7", "waterlogged": "false"})),
    height=(2, 3), limbs=(3, 4), limb_len=(2, 3), pad=(1, 2), girth=2, roots=(4, 6), root_len=(2, 3), rise=0.15,
    lee_bias=0.5, start=0.6, lee_shift=1, cut=1, domed=False)
F.update({
    "sunken_groves": feature("sunken_groves", {"type": "minecraft:waterlogged_vegetation_patch", "config": {
        "replaceable": f"#{NS}:pool_replaceable", "ground_state": simple(state("minecraft:mud")),
        "vegetation_feature": {"feature": SINKWOOD, "placement": []},
        "surface": "floor", "depth": 2, "vertical_range": 5, "extra_bottom_block_chance": 0.2, "vegetation_chance": 0.012,
        # radius 4-7: a squat sinkwood reaches 6 out from its trunk, and the whole must stay within 23 of the chunk's centre
        "xz_radius": {"type": "minecraft:uniform", "min_inclusive": 4, "max_inclusive": 7}, "extra_edge_column_chance": 0.6}},
        on_surface(1)),
    "sinkwood_dry": feature("sinkwood_dry", SINKWOOD, rare_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
})
RIRA_LOOK = {"grass": (90, 152, 86), "water": (60, 128, 110), "water_fog": (26, 64, 54), "fog": (190, 210, 196)}

# ------------------------------------------------------------------ Kharbranth (docs/plans/roshar-regions/kharbranth.md)
# The cold Frostlands coast round the City of Bells: stunted growth in the open; in the lee of the many boulders, pockets
# of shalebark of the garden colours (canon: the palace gardens grow its varieties), and rare clumps of bellblooms (a
# guess, named for the City of Bells).
BELLBLOOM = state(f"{NS}:bellbloom")
F.update({
    "kharbranth_boulders": feature("kharbranth_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:andesite")}}, on_surface(1)),
    "shalebark_wilds": feature("shalebark_wilds", shalebark_clusters(), on_walls(5)),
    "bellblooms": feature("bellblooms", patch(simple(BELLBLOOM), 12, 3, BELLBLOOM), rare_surface(4)),
})
KHARBRANTH_LOOK = {"grass": (118, 150, 104), "fog": (200, 210, 214), "water": (56, 104, 140), "water_fog": (26, 52, 74)}

# ------------------------------------------------------------------ Herdaz (docs/plans/roshar-regions/herdaz.md)
# yu-nerig (canon, Coppermind: sea greatshells that come ashore at Herdaz's peninsula tips to pupate): long ringed
# shells lying near the sea, pointing at it, crem on their backs; some split open and hollow (world/YuNerigPupaFeature)
F["yu_nerig_pupae"] = feature("yu_nerig_pupae", {"type": f"{NS}:yu_nerig_pupa", "config": {
    "shell": state(CARAPACE), "ring": state(f"{NS}:dead_carapace"), "crem": state(f"{NS}:hardened_crem"),
    "min_length": 7, "max_length": 12, "shore_reach": 10, "hatched_chance": 0.35, "crem_chance": 0.3}}, rare_surface(2))
# Humid and temperate, greener than its neighbours, an agrarian land: thick stonegrass on granite, moss in the damp, wild
# lavis polyps (the grainbud Roshar's farms grow) in clusters, rockbuds and vinebuds.
LAVIS = state(f"{NS}:lavis_polyp", {"waterlogged": "false"})
F.update({
    # feral lavis: fields gone wild since the farms were abandoned (guess: Herdaz fell to the Fused), in broad patches
    "lavis_clusters": feature("lavis_clusters", patch(simple(LAVIS), 64, 6, LAVIS), rare_surface(4)),
    "granite_moss": feature("granite_moss", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 5, "y_spread": 1, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state(f"{NS}:rock_moss_carpet"))}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": "minecraft:air"},
            {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": ["minecraft:granite", "minecraft:stone"]}]}}]}}},
        rare_surface(2)),
    "granite_boulders": feature("granite_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:granite")}}, rare_surface(4)),
})
HERDAZ_LOOK = {"grass": (92, 150, 78), "fog": (184, 204, 196), "water": (52, 120, 140), "water_fog": (24, 60, 70)}

THAYLEN_LOOK = {"grass": (112, 146, 112), "sky": (156, 182, 204), "fog": (196, 208, 210), "water": (60, 110, 150),
                "water_fog": (30, 56, 80)}

FROSTLANDS_LOOK = {"grass": (128, 146, 120), "sky": (150, 178, 210), "fog": (206, 214, 224)}

# the Purelake's waters: glassy and perfectly clear (its name), so a faint tint and a light fog; warm (tropical fish stand in for its tiny fish until its own are made)
PURELAKE_LOOK = {"water": (150, 222, 218), "water_fog": (120, 196, 200)}
REGION_LOOK = {"purelake": PURELAKE_LOOK, "purelake_shores": PURELAKE_LOOK,
               "reshi_isles": REGION_WARM_SEA, "reshi_coast": REGION_WARM_SEA, "frostlands": FROSTLANDS_LOOK,
               "horneater_peaks": HORNEATER_LOOK, "horneater_foothills": HORNEATER_LOOK,
               "thaylen_highlands": THAYLEN_LOOK, "thaylen_peaks": THAYLEN_LOOK,
               "herdaz_crags": HERDAZ_LOOK, "kharbranth_cliffs": KHARBRANTH_LOOK, "rira_woods": RIRA_LOOK,
               "babatharnam_jungle": BABATH_LOOK, "iri_plains": IRI_LOOK, "aimia": AIMIA_LOOK, "natanatan": NATAN_LOOK, "storm_barrens": BARRENS_LOOK,
               "urithiru_peaks": URITHIRU_LOOK, "urithiru_foothills": URITHIRU_LOOK,
               "misted_mountains": MISTED_LOOK, "misted_foothills": MISTED_LOOK, "hexi_highlands": HEXI_LOOK, "marat_steppe": MARAT_LOOK,
               "central_highlands": CENTRAL_LOOK, "northern_highlands": NORTHERN_LOOK, "steen_coast": STEEN_LOOK, "uncharted_isles": ISLES_LOOK, "shallow_sea": SEA_LOOK, "ocean": SEA_LOOK}
# the Purelake's tiny fish (canon: the lake teems with them, TWoK Interlude 1; schools scatter at footsteps, OB 92), in schools
# of one colour (entity/PurelakeFish); they replace vanilla's tropical fish
WATER_CREATURES = {"purelake": [(f"{NS}:purelake_fish", 25, 6, 10)], "purelake_shores": [(f"{NS}:purelake_fish", 15, 4, 8)]}
# small sarpenthyn (canon, WoR 55: commoner in the west where storms are weaker, small ones in Jah Keved): in the rivers
# and pools of the western lands (where exactly is our guess); entity/Sarpenthyn
# (not Shinovar: its life is Earth's; rarer east in Herdaz and Kharbranth, where storms are stronger)
WATER_BIG = {b: [(f"{NS}:sarpenthyn", 4, 1, 2)] for b in ("jah_keved", "rira_woods", "babatharnam_jungle", "iri_plains")}
# santhids (canon: rare in the seas round Roshar, a sign of luck to sailors): one at a time, rarely, in open water
for _b in ("ocean", "shallow_sea"):
    WATER_BIG[_b] = [(f"{NS}:santhid", 1, 1, 1)]
WATER_BIG.update({b: [(f"{NS}:sarpenthyn", 1, 1, 1)] for b in ("herdaz_crags", "kharbranth_cliffs")})

def steps(lakes=(), local=(), veg=()):
    out = [[] for _ in range(11)]
    out[1] = list(lakes); out[3] = list(local); out[9] = list(veg)
    return out
SM_FEATURES = {
    "obsidian_shore": steps(veg=[F["stone_mushrooms"], F["glassferns"]]),
    "obsidian_isle": steps(veg=[F["glass_jungle"], F["mineral_trees"], F["glassferns"]]),
    "obsidian_causeway": steps(veg=[F["glassferns"]]),
    "obsidian_wastes": steps(veg=[F["stone_mushrooms"]]),
    "nexus_of_imagination": steps(veg=[F["glassferns_sparse"]]),
    "nexus_of_truth": steps(veg=[F["glassferns_sparse"]]),
    "nexus_of_transition": steps(veg=[F["glassferns_sparse"]]),
    "frosted_obsidian": steps(veg=[F["crystal_trees"]]),
}
# the variants' own plants: denser placings of features the regions already have (a placed feature on an existing
# configured one)
def placed(name, configured, placement):
    write(os.path.join(DATA, "worldgen", "placed_feature", f"{name}.json"), {"feature": f"{NS}:{configured}", "placement": placement})
    return f"{NS}:{name}"
dense = lambda n: [{"type": "minecraft:count", "count": n}, {"type": "minecraft:in_square"},
                   {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]
def retuned(name, base, **change):
    """A placed copy of `base` with its first placement step's numbers changed (count, chance, above_noise...)."""
    with open(os.path.join(DATA, "worldgen", "placed_feature", f"{base}.json")) as fh:
        pl = json.load(fh)["placement"]
    pl[0] = change if "type" in change else {**pl[0], **change}     # a new type replaces the step whole
    assert not (pl[0]["type"] == "minecraft:rarity_filter" and "count" in pl[0]), f"{name}: a rarity filter has no count; pass type=\"minecraft:count\""
    return placed(name, base, pl)
F.update({
    "stumpweight_thick": retuned("stumpweight_thick", "stumpweight_groves", noise_level=-0.3, below_noise=3, above_noise=9),
    "gnarlroot_banks": retuned("gnarlroot_banks", "gnarlroot_shore", type="minecraft:count", count=3),
    "kharbranth_boulders_thick": retuned("kharbranth_boulders_thick", "kharbranth_boulders", count=4),
    "shalebark_terraces": retuned("shalebark_terraces", "shalebark_wilds", count=20),
    "scree_gravel_thick": retuned("scree_gravel_thick", "scree_gravel", count=6),
    "scree_stones_thick": retuned("scree_stones_thick", "scree_stones", type="minecraft:count", count=5),
    # pass 69: the lichen's orange had spread over every grey highland alike; it stays a carpet only where the land
    # is highest and coldest (north, Urithiru, Hexi) and is a stray patch now and then on the central and Unclaimed hills
    "stormlichen_sparse": retuned("stormlichen_sparse", "stormlichen", type="minecraft:rarity_filter", chance=3),
    "frondtrees_coast_groves": retuned("frondtrees_coast_groves", "frondtrees_coast", type="minecraft:count", count=3),
    "spirebud_thickets": retuned("spirebud_thickets", "spirebud_colonies", count=4),
    "vinebuds_tangle": retuned("vinebuds_tangle", "vinebuds", type="minecraft:count", count=4),
    "carapace_spines_thick": retuned("carapace_spines_thick", "carapace_spines", type="minecraft:count", count=2),
    "dendrolith_fields": retuned("dendrolith_fields", "dendroliths", type="minecraft:count", count=2),
    "ridgebark_thick": retuned("ridgebark_thick", "ridgebark_scrub", count=4),
    "firemoss_thick": retuned("firemoss_thick", "firemoss", type="minecraft:count", count=3),
    "redrock_boulders_thick": retuned("redrock_boulders_thick", "redrock_boulders", chance=1),
    "dropdeads_thick": retuned("dropdeads_thick", "dropdeads", chance=1),
    "storm_pillars_thick": retuned("storm_pillars_thick", "storm_pillars", chance=1),
    "stagm_beds": retuned("stagm_beds", "stagm_shore", chance=1),
    "vivim_vale": retuned("vivim_vale", "vivim_thickets", type="minecraft:count", count=2),
    "frost_snow_patches": retuned("frost_snow_patches", "frost_snow", chance=6),
    "lilies_thick": (write(os.path.join(DATA, "worldgen", "placed_feature", "lilies_thick.json"),
                           {"feature": "minecraft:patch_waterlily", "placement": on_surface(6)}), f"{NS}:lilies_thick")[1],
    "bellblooms_thick": retuned("bellblooms_thick", "bellblooms", chance=1),
    "soil_pockets_thick": retuned("soil_pockets_thick", "soil_pockets", count=4),
    "mossy_boulders_thick": retuned("mossy_boulders_thick", "mossy_boulders", type="minecraft:count", count=1),
    "spirebud_ochre_thick": retuned("spirebud_ochre_thick", "spirebud_ochre", type="minecraft:count", count=2),
    "rockbuds_scree": retuned("rockbuds_scree", "rockbuds_sparse", type="minecraft:count", count=2),
    "emberblooms_thick": retuned("emberblooms_thick", "emberblooms", type="minecraft:count", count=1),
    "greatshell_graveyard": retuned("greatshell_graveyard", "greatshell_remains", chance=6),
    "shell_shards_thick": retuned("shell_shards_thick", "shell_shards", chance=4),
    "truthberries_thick": retuned("truthberries_thick", "truthberries", type="minecraft:count", count=1),
    "azish_scrub_thick": retuned("azish_scrub_thick", "azish_scrub", count=4),
    "drain_cracks_thick": retuned("drain_cracks_thick", "drain_cracks", count=3),
    "brushgrass_sea": retuned("brushgrass_sea", "brushgrass_swathes", count=7),
    "hunted_greatshells_thick": retuned("hunted_greatshells_thick", "hunted_greatshells", chance=8),
    "hexi_groves": retuned("hexi_groves", "hexi_trees", type="minecraft:count", count=2),
    "vinebuds_hollows": retuned("vinebuds_hollows", "vinebuds_sparse"),     # its own id: added after the leetails
    "slate_ridges": retuned("slate_ridges", "slate_boulders", type="minecraft:count", count=2),
    "storm_ridges_thick": retuned("storm_ridges_thick", "storm_ridges", type="minecraft:count", count=1),
    "fingermoss_thick": retuned("fingermoss_thick", "fingermoss", type="minecraft:count", count=2),
    "frillbloom_thick": retuned("frillbloom_thick", "frillbloom", type="minecraft:count", count=2),
    "granite_boulders_thick": retuned("granite_boulders_thick", "granite_boulders", chance=1),
    # pass 77: granite boulders on granite ground never showed in the true portraits; the boulder fields' stones are
    # grey storm-carried andesite, two to a chunk (ours: canon says little of Herdaz's land)
    "herdaz_field_boulders": feature("herdaz_field_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:andesite")}},
                                     [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"},
                                      {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]),
    "breachtree_woods": retuned("breachtree_woods", "breachtree_groves", noise_level=-0.3, below_noise=2, above_noise=5),
    "breachtree_scattered": retuned("breachtree_scattered", "breachtree_groves", noise_level=0.55, below_noise=0, above_noise=1),
    "winterwort_thick": retuned("winterwort_thick", "winterwort", chance=1),
    "fourleaf_thick": retuned("fourleaf_thick", "fourleaf", chance=1),
    "tidecups_thick": retuned("tidecups_thick", "tidecups", count=7),
    "hinge_thickets": retuned("hinge_thickets", "hinge_trees", count=12),
    "hinge_trees_few": retuned("hinge_trees_few", "hinge_trees", count=2),
    "dark_spire_fields": retuned("dark_spire_fields", "dark_spires", chance=4),
    "misted_rills": retuned("misted_rills", "drain_cracks", count=3),
    "fulgurites_thick": retuned("fulgurites_thick", "fulgurites", count=8),
    # Iri's tors: short squat sandstone knobs (forest_rock won't sit on Iri's sandstone ground)
    "iri_boulders_tors": feature("iri_boulders_tors", {"type": f"{NS}:storm_ridge", "config": {
        "block": state("minecraft:smooth_sandstone"), "min_length": 4, "max_length": 5, "min_height": 2, "max_height": 4,
        "max_half_width": 1}}, on_surface(2)),
    "north_boulders_fells": retuned("north_boulders_fells", "north_boulders", count=6),
    "vinebuds_downs": retuned("vinebuds_downs", "vinebuds_sparse", type="minecraft:count", count=3),
    "natan_ruins_often": retuned("natan_ruins_often", "natan_ruins", chance=9),
    "lait_hollows_often": retuned("lait_hollows_often", "lait_hollows", chance=4),
    "veden_estates_often": retuned("veden_estates_often", "veden_estates", chance=24),
    "shin_watch_posts_border": placed("shin_watch_posts_border", "shin_watch_posts", rare_surface(16)[:-1] + [{"type": "minecraft:biome"}, SHIN_SIDE]),
    "lake_boulders_thick": retuned("lake_boulders_thick", "lake_boulders", type="minecraft:count", count=2),
    "nomad_camps_hexi": retuned("nomad_camps_hexi", "nomad_camps", chance=12),
    "stonefists_thick": retuned("stonefists_thick", "stonefists", count=10),
    "stonebiters_thick": retuned("stonebiters_thick", "stonebiters", type="minecraft:count", count=2),
    "lake_outcrops_often": retuned("lake_outcrops_often", "lake_outcrops", chance=2),
    "purelake_grottos_often": retuned("purelake_grottos_often", "purelake_grottos", chance=12),
    "stormlichen_moors": retuned("stormlichen_moors", "stormlichen", count=9),
    "scalespray_stands": retuned("scalespray_stands", "scalespray_trees", count=4),
    "reshi_villages_isles": retuned("reshi_villages_isles", "reshi_villages", chance=10),
    "hamlet_pools": retuned("hamlet_pools", "emerald_pools", chance=10),
    "unkalaki_towns_foothills": retuned("unkalaki_towns_foothills", "unkalaki_towns", chance=3),
    "broken_fabrials_often": retuned("broken_fabrials_often", "broken_fabrials", chance=6),
    "shalebark_downs": retuned("shalebark_downs", "shalebark_clusters", count=12),
    "unclaimed_boulders": feature("unclaimed_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:andesite")}}, on_surface(3)),
    "rockbuds_glade": retuned("rockbuds_glade", "rockbuds_field", count=9),
    "tashikk_outcrops_thick": retuned("tashikk_outcrops_thick", "tashikk_outcrops", count=4),
    "lee_vines_ridges": retuned("lee_vines_ridges", "lee_vines", count=6),
    "rustcups_thick": retuned("rustcups_thick", "rustcups", count=12),
    "shin_farmsteads_often": retuned("shin_farmsteads_often", "shin_farmsteads", chance=8),
    "reshi_villages_coast": retuned("reshi_villages_coast", "reshi_villages", chance=6),
    # the base mines only near Rira's mining district; mine country carries its own mines wherever it lies
    "rira_mines_often": placed("rira_mines_often", "rira_mines", [{"type": "minecraft:rarity_filter", "chance": 6},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]),
    "steen_towns_often": retuned("steen_towns_often", "steen_towns", chance=14),
    "vinebuds_ledges": retuned("vinebuds_ledges", "vinebuds_sparse", type="minecraft:count", count=5),
    "granite_moss_thick": retuned("granite_moss_thick", "granite_moss", type="minecraft:count", count=3),
    "iri_ponds_often": retuned("iri_ponds_often", "iri_ponds", chance=2),
    "hasper_clusters_thick": retuned("hasper_clusters_thick", "hasper_clusters", type="minecraft:count", count=3),
    "crem_drifts_marat": retuned("crem_drifts_marat", "crem_drifts_thick", count=10),
    "davar_quarries_often": retuned("davar_quarries_often", "davar_quarries", chance=4),
    "veden_quarry_stone_thick": retuned("veden_quarry_stone_thick", "veden_quarry_stone", type="minecraft:count", count=1),
    "prickletac_scrub": retuned("prickletac_scrub", "prickletac_tuff", type="minecraft:count", count=3),
    "frostleaf_drift_beds": feature("frostleaf_drift_beds", patch(simple(state(f"{NS}:frostleaf")), 64, 7, state(f"{NS}:frostleaf")), on_surface(3)),
    "frostleaf_litter_thick": retuned("frostleaf_litter_thick", "frostleaf_litter", type="minecraft:count", count=1),
    "ribbonfrond_meadow": retuned("ribbonfrond_meadow", "ribbonfrond", type="minecraft:count", count=2),
    "lakebed_pebbles_thick": retuned("lakebed_pebbles_thick", "lakebed_pebbles", count=5),
    "purelake_villages_often": retuned("purelake_villages_often", "purelake_villages", chance=30),
    "hexi_scour_boulders": feature("hexi_scour_boulders", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:andesite")}},
        [{"type": "minecraft:count", "count": 1}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:biome"}]),
    "barnaclebuds_thick": retuned("barnaclebuds_thick", "barnaclebuds", count=12),
    "uncharted_tide_pools": retuned("uncharted_tide_pools", "iri_ponds", chance=1),
    "knobweed_lee_thick": retuned("knobweed_lee_thick", "knobweed_lee", count=12),
    "blackbane_thick": retuned("blackbane_thick", "blackbane", chance=1),
    "natan_ruins_unclaimed": retuned("natan_ruins_unclaimed", "natan_ruins", chance=8),
    "nomad_camps_tufallia": retuned("nomad_camps_tufallia", "nomad_camps", chance=24),
    "carapace_spines_strand": retuned("carapace_spines_strand", "carapace_spines", chance=2),
    "purelake_shore_pools": retuned("purelake_shore_pools", "iri_ponds", chance=1),
    "tukari_war_camps": feature("tukari_war_camps", {"type": f"{NS}:occupation_camp", "config": {
        "canvas": state("minecraft:white_wool"), "pavilion": state("minecraft:orange_wool"),
        "stake": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "pen": state("minecraft:spruce_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "fire": state("minecraft:campfire", {"facing": "north", "lit": "true", "signal_fire": "false", "waterlogged": "false"}),
        "banner": state("minecraft:orange_banner", {"rotation": "4"}), "pole": state("minecraft:dark_oak_fence", {"east": "false", "west": "false", "north": "false", "south": "false", "waterlogged": "false"}),
        "platform": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "supplies": [state("minecraft:barrel", {"facing": "up", "open": "false"}), state("minecraft:hay_block", {"axis": "y"}),
                     state("minecraft:spruce_planks")], "chulls": 2}},
        [{"type": "minecraft:rarity_filter", "chance": 14}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    "rira_tuff_tors": feature("rira_tuff_tors", {"type": "minecraft:forest_rock", "config": {"state": state("minecraft:tuff")}},
        [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:biome"}]),
    "rira_ore_seams": feature("rira_ore_seams", {"type": "minecraft:random_patch", "config": {"tries": 48, "xz_spread": 4, "y_spread": 0, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": weighted([(state("minecraft:tuff"), 5), (state("minecraft:copper_ore"), 3),
                                                                                      (state("minecraft:iron_ore"), 1)])}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": ["minecraft:stone", "minecraft:deepslate", "minecraft:grass_block", "minecraft:mud",
                                                             "minecraft:coarse_dirt", "minecraft:dirt", "minecraft:andesite", "minecraft:gravel", "minecraft:cobblestone"]}
            ]}}]}}},
        [{"type": "minecraft:count", "count": 4}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    "rockbud_farms_makabak": feature("rockbud_farms_makabak", {"type": f"{NS}:lavis_farm", "config": {
        "polyp": state(f"{NS}:rockbud"), "bed": state(f"{NS}:dried_crem"),
        "wall": state("minecraft:sandstone"), "min_width": 11, "max_width": 17, "min_length": 16, "max_length": 26,
        "row_spacing": 2, "harvested": 0.25}},
        [{"type": "minecraft:rarity_filter", "chance": 4}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    "lavis_farms_azir": feature("lavis_farms_azir", {"type": f"{NS}:lavis_farm", "config": {
        "polyp": state(f"{NS}:lavis_polyp", {"waterlogged": "false"}), "bed": state(f"{NS}:dried_crem"),
        "wall": state(f"{NS}:azish_stone"), "min_width": 11, "max_width": 17, "min_length": 16, "max_length": 26,
        "row_spacing": 2, "harvested": 0.2}},
        [{"type": "minecraft:rarity_filter", "chance": 3}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    "babath_snails_thick": retuned("babath_snails_thick", "babath_snails", chance=1),
    "babath_bog_pools": retuned("babath_bog_pools", "iri_ponds", chance=1),
    "wild_strawberries_thick": retuned("wild_strawberries_thick", "wild_strawberries", chance=3),
    "shin_pastures_downs": retuned("shin_pastures_downs", "shin_pastures", chance=8),
    "aimia_rime": feature("aimia_rime", {"type": "minecraft:multiface_growth", "config": {   # rime on Aimia's dark rock
        "block": f"{NS}:rimefrost", "search_range": 12, "can_place_on_floor": False, "can_place_on_ceiling": False,
        "can_place_on_wall": True, "chance_of_spreading": 0.6, "can_be_placed_on": ["minecraft:deepslate", "minecraft:cobbled_deepslate", "minecraft:smooth_basalt"]}},
        [{"type": "minecraft:count", "count": 16}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform", "min_inclusive": -3, "max_inclusive": 3}},
         {"type": "minecraft:biome"}]),
    "foothill_vents": feature("foothill_vents", {"type": "minecraft:random_patch", "config": {"tries": 14, "xz_spread": 3, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:simple_block", "config": {"to_place": simple(state("minecraft:magma_block"))}},
        "placement": [{"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
            {"type": "minecraft:matching_blocks", "blocks": [SLATE, "minecraft:tuff", "minecraft:snow_block"]},
            {"type": "minecraft:matching_blocks", "offset": [0, 1, 0], "blocks": ["minecraft:air", "minecraft:snow"]}]}}]}}},
        [{"type": "minecraft:count", "count": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": -1}, {"type": "minecraft:biome"}]),
    "stormwater_cracks_dense": retuned("stormwater_cracks_dense", "stormwater_cracks", count=3),
    "kharbranth_lait_hollows": feature("kharbranth_lait_hollows", {"type": f"{NS}:lait_hollow", "config": {
        "rock": state("minecraft:andesite"), "rime": state("minecraft:air"),
        "plants": [state(f"{NS}:shalebark_fan_{c}") for c in ("rose", "gold", "blue", "ember")] + [BELLBLOOM, BELLBLOOM, ROCKBUD, STONEGRASS, STONEGRASS],
        "hut": state("minecraft:stone_bricks"), "roof": state("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"}),
        "hamlet_one_in": 2}},
        [{"type": "minecraft:rarity_filter", "chance": 5}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
         {"type": "minecraft:biome"}]),
    "grain_fields_sparse": retuned("grain_fields_sparse", "grain_fields", chance=9),
    "herdaz_ruins_thick": retuned("herdaz_ruins_thick", "herdaz_ruins", chance=8),
    "lavis_clusters_wild": retuned("lavis_clusters_wild", "lavis_clusters", chance=1),
    "frondtrees_jungle": retuned("frondtrees_jungle", "frondtrees", count=6),
    "marble_boulders_thick": retuned("marble_boulders_thick", "marble_boulders", chance=1),
    "rimefrost_heath": feature("rimefrost_heath", {"type": "minecraft:multiface_growth", "config": {   # rime on marble and andesite
        "block": f"{NS}:rimefrost", "search_range": 12, "can_place_on_floor": False, "can_place_on_ceiling": False,
        "can_place_on_wall": True, "chance_of_spreading": 0.6, "can_be_placed_on": [MARBLE, "minecraft:andesite", "minecraft:calcite"]}},
        [{"type": "minecraft:count", "count": 20}, {"type": "minecraft:in_square"},
         {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform", "min_inclusive": -3, "max_inclusive": 3}},
         {"type": "minecraft:biome"}]),
    "crem_drifts_natan": retuned("crem_drifts_natan", "crem_drifts", count=2),   # its own id: added last
    "azish_boulders_thick": retuned("azish_boulders_thick", "azish_boulders", chance=2),
    "mistcups_dells": retuned("mistcups_dells", "mistcups", count=7),
    "lavis_farms_rira": retuned("lavis_farms_rira", "lavis_farms", chance=5),   # its own id: added after the haspers
    "lavis_farms_dense": placed("lavis_farms_dense", "lavis_farms", [{"type": "minecraft:rarity_filter", "chance": 5},
        {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "markel_trees_scattered": placed("markel_trees_scattered", "markel_trees", rare_surface(9)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "markel_groves": placed("markel_groves", "markel_trees", on_surface(3)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "snarlbrush_brush": placed("snarlbrush_brush", "snarlbrush_scrub", on_surface(6)),
    "prickletac_tuff_thick": placed("prickletac_tuff_thick", "prickletac_tuff", on_surface(1)[:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "frost_snow_drifts": placed("frost_snow_drifts", "frost_snow", on_surface(1)),
    "rimefrost_thick": placed("rimefrost_thick", "rimefrost",
        [{"type": "minecraft:count", "count": 48}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"},
         {"type": "minecraft:random_offset", "xz_spread": 0, "y_spread": {"type": "minecraft:uniform", "min_inclusive": -3, "max_inclusive": 3}},
         {"type": "minecraft:biome"}]),
    "crustspine_brakes": placed("crustspine_brakes", "crustspine", on_surface(3)),
    "stormbent_thicket": placed("stormbent_thicket", "stormbent_forest", [
        {"type": "minecraft:noise_threshold_count", "noise_level": -0.2, "below_noise": 4, "above_noise": 14},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}]),
    "stormbent_undergrowth_thick": placed("stormbent_undergrowth_thick", "stormbent_undergrowth", dense(7)),
    "shin_woods": placed("shin_woods", "shin_trees", [{"type": "minecraft:count", "count": 4}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]),
    "gnarlroot_stands": placed("gnarlroot_stands", "gnarlroot_shallows", on_floor(1) + [WATER_HERE]),
    "goldgrass_prairie": placed("goldgrass_prairie", "goldgrass_swathes", on_surface(6)[:2] + [{"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING"}, {"type": "minecraft:biome"}]),
    "iri_fens": placed("iri_fens", "iri_ponds", on_surface(2)),
    "grain_sea": placed("grain_sea", "grain_fields", on_surface(2)),
    "marat_tor_clusters": placed("marat_tor_clusters", "marat_tors", on_surface(3)),
    "mastwood_forest": placed("mastwood_forest", "mastwood_groves", [{"type": "minecraft:noise_threshold_count", "noise_level": -0.2, "below_noise": 1, "above_noise": 4}]
                              + on_surface(1)[1:-1] + [SOLID_BELOW, {"type": "minecraft:biome"}]),
    "jella_woods": placed("jella_woods", "jella_trees", [{"type": "minecraft:noise_threshold_count", "noise_level": -0.3, "below_noise": 4, "above_noise": 9},
        {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, SOLID_BELOW, {"type": "minecraft:biome"}]),
})
PLAINS_FEATURES = {
    "shattered_plains": steps(local=[F["boulders"]], veg=[F["rockbuds_plains"], F["crem_drifts"], F["shalebark_sparse"],
                                                          F["vinebuds_sparse"], F["prickletac_crem"]]),
    "shattered_plains_rockbud_fields": steps(veg=[F["rockbuds_field"], F["crem_drifts"], F["vinebuds"]]),
    "shattered_plains_crem_crust": steps(veg=[F["crem_drifts_thick"], F["rockbuds_sparse"]]),
    "shattered_plains_shalebark": steps(local=[F["boulders"]], veg=[F["rockbuds_plains"], F["shalebark_clusters"]]),  # pass 87: the Plains rockbuds
    "shattered_plains_stormseat": steps(local=[F["stormseat_rubble"]], veg=[F["rockbuds_plains"], F["crem_drifts"]]),  # pass 87: rockbuds (Aaron: the Plains have lots)
    "shattered_plains_chasm": steps(lakes=[F["chasm_pools"]], veg=[F["chasm_moss"], F["chasm_vines"], F["chasm_lichen"], F["chasmvine"]]),
    # the rest of Roshar, region by region (keep each step's features in one order everywhere: Minecraft refuses a cycle)
    "alethkar": steps(local=[F["boulders"]], veg=[F["lurg_cocoons"], F["rockbuds_sparse"], F["shalebark_sparse"], F["vinebuds_sparse"], F["prickletac_stone"],
                           F["markel_trees"], F["snarlbrush_thickets"], F["vivim_thickets"], F["windblades"], F["lavis_farms"], F["alethi_towns"], F["kholinar"]]),
    "unclaimed_hills": steps(local=[F["boulders"]], veg=[F["rockbuds_sparse"], F["shalebark_sparse"], F["prickletac_tuff"],
                                                         F["snarlbrush_scrub"]]),
    "misted_foothills": steps(local=[F["soil_pockets"], F["misted_scour"], F["mossy_boulders"], F["shin_monasteries"]],
                              veg=[F["rockbuds_sparse"], F["misted_trees"], "minecraft:patch_grass_plain", F["shin_watch_posts"]]),
    "misted_mountains": steps(local=[F["mossy_boulders"], F["shin_monasteries"]], veg=[F["deep_snow"]]),
    "hexi_highlands": steps(local=[F["hexi_ripples"]], veg=[F["hexi_trees"], F["nomad_camps"]]),
    "marat_steppe": steps(local=[F["marat_tors"]], veg=[F["grain_fields"], F["brushgrass_swathes"], F["rockbuds_sparse"], F["rossen_dar"], F["jabom"], F["ja_dran"]]),
    "central_highlands": steps(veg=[F["rockbuds_sparse"], F["stumpweight_groves"], F["scalespray_trees"], F["dendroliths"], F["vinebuds_sparse"], F["urithiru"]]),
    "northern_highlands": steps(local=[F["north_boulders"]], veg=[F["rockbuds_sparse"], F["knobweed_lee"], F["blackbane"], F["firemoss"], F["ridgebark_scrub"]]),
    "steen_coast": steps(lakes=[F["stormwater_cracks"]], veg=[F["rockbuds_sparse"], F["breachtree_scattered"], F["fourleaf"], F["winterwort"], F["vinebuds_sparse"],
                                                                           F["steen_harbours"], F["steen_towns"]]),
    "uncharted_isles": steps(local=[F["spirebud_colonies"], F["spirebud_ochre"]], veg=[F["rockbuds_field"], F["vinebuds"]]),
    "shallow_sea": steps(local=[F["shell_beds"]], veg=[F["sea_fronds"], F["shell_crystals"], F["shellfood_beds"], F["thaylen_city"], F["kasitor"], F["rossen_dar"], F["jabom"], F["ja_dran"], F["kharbranth"]]),
    "ocean": steps(local=[F["shell_beds_deep"]], veg=[F["shell_crystals_deep"]]),
    "urithiru_peaks": steps(veg=[F["deep_snow"], F["urithiru"]]),
    "urithiru_foothills": steps(local=[F["scree_gravel"]], veg=[F["rockbuds_sparse"], F["scree_stones"], F["frost_snow"], F["urithiru"]]),
    "storm_barrens": steps(local=[F["storm_ridges"], F["storm_pillars"], F["crumbling_cliffs_barrens"]], veg=[F["stonebiters"], F["fulgurites"], F["storm_ports"]]),
    "natanatan": steps(local=[F["natan_boulders"], F["crumbling_coast"], F["hunted_greatshells"]],
                       veg=[F["rockbuds_sparse"], F["shalebark_sparse"], F["prickletac_tuff"], F["stormbent_forest"], F["stormbent_lone"],
                            F["stormbent_undergrowth"], F["stormbent_creepers"], F["natan_ruins"], F["new_natanan"]]),
    "azir_scrubland": steps(local=[F["azish_boulders"]], veg=[F["azish_scrub"], F["truthberries"], F["lee_vines"], F["yeddaw"], F["sesemalex_dar"], F["azimir"]]),
    "makabak_plains": steps(local=[F["tashikk_outcrops"]], veg=[F["brushgrass_swathes"], F["azish_scrub"], F["dropdeads"], F["lee_vines"], F["brittles"]]),
    "emul_rocklands": steps(local=[F["drain_cracks"], F["redrock_boulders"]], veg=[F["azish_scrub"], F["lee_vines"], F["sesemalex_dar"]]),
    "frostlands": steps(local=[F["shale_boulders"], F["lait_outcrops"]],
                        veg=[F["rockbuds_sparse"], F["lait_growth"], F["frost_lee_stonegrass"], F["rimefrost"], F["frostleaf_stands"], F["frostleaf_litter"], F["crustspine"], F["frost_snow"], F["lait_hollows"]]),
    # the Purelake (keep these in this order wherever they appear)
    "purelake": steps(local=[F["drainholes"], F["lakebed_furrows"], F["lake_outcrops"], F["skybreaker_compound"]],
                      veg=[F["gnarlroot_shallows"], F["stagm_shallows"], F["ribbonfrond"], F["lakebed_pebbles"],
                           F["purelake_villages"], F["purelake_grottos"], F["obsidian_ruins"]]),
    "shinovar": steps(local=[F["shin_boulders"], F["shin_monasteries"]],
                      veg=[F["shin_trees"], F["shin_forest"], F["shin_forest_ferns"], "minecraft:patch_grass_plain", "minecraft:patch_tall_grass_2", "minecraft:flower_plains",
                           F["wild_strawberries"], F["shin_farmsteads"], F["shin_pastures"]]),
    "horneater_peaks": steps(lakes=[F["emerald_pools"]], local=[F["slate_boulders"], F["steam_vents"], F["ice_fields"]],
                             veg=[F["pool_moss"], F["lakefruit_trees"], F["warm_ring_grass"], F["powder_drifts"],
                                  F["unkalaki_towns"]]),
    "horneater_foothills": steps(local=[F["slate_boulders"]], veg=[F["rockbuds_sparse"], F["pool_moss"]]),
    "reshi_isles": steps(local=[F["carapace_spines"]], veg=[F["rockbuds_field"], F["frondtrees"], F["tidecups"], F["vinebuds_sparse"],
                                                         F["reshi_villages"]]),
    "reshi_coast": steps(local=[F["skybreaker_compound"]], veg=[F["frondtrees_coast"], F["tidecups"], F["rockbuds_sparse"]]),
    "jah_keved": steps(local=[F["veden_quarry_stone"], F["bavland_dust"]],
                       veg=[F["rockbuds_field"], F["shalebark_sparse"], F["vinebuds"], F["jella_trees"], F["markel_trees_common"],
                            F["snarlbrush_thickets"], F["emberblooms"], F["valaplumes"], F["eyes_of_ishi"], F["lavis_farms"],
                            F["veden_estates"], F["davar_quarries"], F["davar_estate"], F["vedenar"], F["bavland_mines"]]),
    "aimia": steps(local=[F["greatshell_remains"], F["dark_spires"], F["shell_shards"]], veg=[F["crem_drifts_thick"], F["akinah"], F["fake_gemhearts"], F["broken_fabrials"]]),
    "iri_plains": steps(lakes=[F["iri_ponds"]], local=[F["iri_boulders"], F["iri_strands"]], veg=[F["goldgrass_swathes"], F["fingermoss"], F["frillbloom"], F["rockbuds_sparse"], F["kasitor"]]),
    "babatharnam_jungle": steps(veg=[F["hinge_trees"], F["rockbuds_field"], F["vinebuds"], F["babath_snails"], F["panatham"]]),
    "rira_woods": steps(lakes=[F["sunken_groves"]], veg=[F["sinkwood_dry"], "minecraft:patch_waterlily", F["rockbuds_sparse"],
                                                           F["vinebuds"], F["rira_mines"]]),
    "kharbranth_cliffs": steps(local=[F["kharbranth_boulders"]], veg=[F["shalebark_wilds"], F["rockbuds_sparse"], F["vinebuds_sparse"],
                                                                     F["bellblooms"], F["shalebark_snails"], F["kharbranth"]]),
    "herdaz_crags": steps(local=[F["granite_boulders"]], veg=[F["rockbuds_field"], F["vinebuds"], F["lavis_clusters"], F["granite_moss"], F["lavis_farms"],
                                                               F["herdaz_ruins"], F["occupation_camps"], F["yu_nerig_pupae"], F["shellfood_beds"]]),
    "thaylen_highlands": steps(local=[F["marble_boulders"]], veg=[F["mastwood_groves"], F["mastwood_lone"], F["fingermoss"],
                                                                  F["frillbloom"], F["rockbuds_sparse"], F["vinebuds_sparse"], F["thaylen_harbours"],
                                                                  F["thaylen_city"]]),
    "thaylen_peaks": steps(veg=[F["mastwood_lone"], F["frost_snow"]]),
    "purelake_shores": steps(local=[F["lake_boulders"]], veg=[F["rockbuds_sparse"], F["gnarlroot_shore"], F["stagm_shore"],
                                                              F["vinebuds_sparse"]]),
}
# the cold seas freeze over and carry icebergs; the ice sheet gets storm-combed ridges (the vanilla features by id)
COLD = {"pack_ice": steps(local=["minecraft:iceberg_packed", "minecraft:iceberg_blue"]),
        "polar_ice_sheet": steps(local=[F["ice_ridges"]], veg=[F["deep_snow"]])}
for _b, _st in COLD.items():
    _st[10] = ["minecraft:freeze_top_layer"]
PLAINS_FEATURES.update(COLD)
# haspers (canon: clusters on stone that swell in the rains) where the rain is reliable and the rock bare: last in each
# list, so the order holds
for _b in HASPER_BIOMES:
    PLAINS_FEATURES[_b][9].append(F["hasper_clusters"])
for _b in SONGLING_BIOMES:       # after the haspers wherever both are
    PLAINS_FEATURES[_b][9].append(F["songlings"])
for _b in GRASPER_BIOMES:        # last of all
    PLAINS_FEATURES[_b][9].append(F["graspers"])
for _b in LEETAIL_BIOMES:        # after the graspers
    PLAINS_FEATURES[_b][9].append(F["leetails"])
for _b in MISTCUP_BIOMES:        # last
    PLAINS_FEATURES[_b][9].append(F["mistcups"])
for _b in RIMEKNOT_BIOMES:       # last
    PLAINS_FEATURES[_b][9].append(F["rimeknots"])
for _b in RUSTCUP_BIOMES:        # last
    PLAINS_FEATURES[_b][9].append(F["rustcups"])
for _b in STONEFIST_BIOMES:      # last
    PLAINS_FEATURES[_b][9].append(F["stonefists"])
for _b in BARNACLEBUD_BIOMES:    # last
    PLAINS_FEATURES[_b][9].append(F["barnaclebuds"])
for _b in FLOODWRACK_BIOMES:     # last
    PLAINS_FEATURES[_b][9].append(F["floodwrack"])
for _b in NOOKWORT_BIOMES:       # last
    PLAINS_FEATURES[_b][9].append(F["nookworts"])
for _b in STORMLICHEN_BIOMES:    # last
    PLAINS_FEATURES[_b][9].append(F["stormlichen_sparse" if _b in ("central_highlands", "unclaimed_hills") else "stormlichen"])
def variant_features(d):
    """A variant's features: its parent's, with features swapped in place (so the order across biomes holds) or dropped,
    and any additions put before the parent's settlements."""
    key = lambda k: k if ":" in k else F[k]
    swap = {key(k): (key(v) if v else None) for k, v in d.get("swap", {}).items()}
    out = [[swap.get(f, f) for f in st if swap.get(f, f)] for st in (PLAINS_FEATURES.get(d["parent"]) or steps())]
    out[9] += [key(k) for k in d.get("add", [])]
    return out
for _v, _d in VARIANTS.items():
    for _k in _d.get("swap", {}):
        assert (_k if ":" in _k else F[_k]) in sum(PLAINS_FEATURES[_d["parent"]], []), f"{_v}: {_k} isn't one of {_d['parent']}'s features"
    PLAINS_FEATURES[_v] = variant_features(_d)
def with_stonegrass(b):
    """A biome's features with its stonegrass tufts first (one place in every list, so no ordering cycle)."""
    out = [list(x) for x in (PLAINS_FEATURES.get(b) or steps())]
    tier = stonegrass_tier(GROUND.get(b, (None, 0))[1])
    if tier:
        out[9].insert(0, F[tier])
    return out if any(out) else None
def check_feature_order():
    """Minecraft refuses a world whose biomes list two features of one step in opposite orders (it only finds out when
    the world loads, which GameTests don't do): fail the export instead, naming the pair."""
    from itertools import combinations
    biomes = set(PLAINS_FEATURES) | set(GROUND)
    for st in range(11):
        before = {}
        for b in sorted(biomes):
            fs = (with_stonegrass(b) or [[] for _ in range(11)])[st]
            for x, y in combinations(fs, 2):
                if before.get((y, x)):
                    raise SystemExit(f"feature order cycle in step {st}: {x} before {y} in {b}, the other way in {before[(y, x)]}")
                before.setdefault((x, y), b)
        # longer cycles (a before b in one biome, b before c in another, c before a in a third) only show as a graph cycle
        edges = {}
        for (x, y), b in before.items():
            edges.setdefault(x, []).append((y, b))
        state = {}
        def visit(n, path):
            state[n] = 1
            for m, b in edges.get(n, ()):
                if state.get(m) == 1:
                    loop = path[path.index(m):] + [m] if m in path else [n, m]
                    raise SystemExit(f"feature order cycle in step {st}: {' -> '.join(loop)} (last edge from {b})")
                if not state.get(m):
                    visit(m, path + [m])
            state[n] = 2
        for n in list(edges):
            if not state.get(n):
                visit(n, [n])
check_feature_order()
for b, c in PLAINS_COLOURS.items():
    t, dwn = (0.7, 0.8) if b.endswith("chasm") else (0.6, 0.3)
    grass = PLAINS_CHASM_GRASS if b.endswith("chasm") else PLAINS_GRASS
    write(os.path.join(DATA, "worldgen", "biome", f"{b}.json"),
          biome_json(t, dwn, c, PLAINS_SKY, PLAINS_FOG, water=PLAINS_WATER, water_fog=PLAINS_WATER_FOG, grass=grass, features=with_stonegrass(b), creatures=CREATURES.get(b),
                     ambient=cremlings(b)))
    lang[f"biome.{NS}.{b}"] = {"shattered_plains_stormseat": "Stormseat"}.get(b, title(b))
PARENT_COLOUR = {b: c for c, b in meta["biomes"].items()}
for c, b in list(meta["biomes"].items()) + [(None, v) for v in VARIANTS]:
    p = VARIANT_PARENT.get(b, b)
    rgb = tuple(int(PARENT_COLOUR[p][i:i + 2], 16) for i in (1, 3, 5))
    if b in VARIANTS:
        rgb = tuple(max(0, min(255, v + d)) for v, d in zip(rgb, VARIANTS[b].get("tint", (0, 0, 0))))
    t, dwn = CLIMATE.get(p, (0.6, 0.4))
    grass = None if p == "shinovar" else tuple(int(v * 0.6 + g * 0.4) for v, g in zip(rgb, (96, 140, 70)))
    plains = b in PLAINS        # the painted plains biome takes the plains' palette, like the kinds placed on it
    look = REGION_LOOK.get(p, {})
    write(os.path.join(DATA, "worldgen", "biome", f"{b}.json"),
          biome_json(t, dwn, rgb, look.get("sky", PLAINS_SKY if plains else SKY_R), look.get("fog", PLAINS_FOG if plains else FOG_R),
                     water=look.get("water", PLAINS_WATER if plains else (63, 118, 228)),
                     water_fog=look.get("water_fog", PLAINS_WATER_FOG if plains else (5, 5, 51)),
                     precip=t < 1.1, grass=look.get("grass", PLAINS_GRASS if plains else grass), features=with_stonegrass(b),
                     creatures=VARIANTS.get(b, {}).get("creatures", CREATURES.get(p)), water_creatures=WATER_CREATURES.get(p), ambient=cremlings(b),
                     water_big=WATER_BIG.get(p)))
    lang[f"biome.{NS}.{b}"] = title(b)
for c, b in meta["shadesmar_biomes"].items():
    rgb = tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))
    write(os.path.join(DATA, "worldgen", "biome", "shadesmar", f"{b}.json"),
          biome_json(0.5, 0.0, rgb, (4, 3, 10), (34, 26, 60), water=rgb, water_fog=(20, 16, 40), precip=False,
                     features=SM_FEATURES.get(b)))
    lang[f"biome.{NS}.shadesmar.{b}"] = title(b)

# ------------------------------------------------------------------ noise settings, dimensions, world type
ground_r = {b: v for b, v in GROUND.items()}
write(os.path.join(DATA, "worldgen", "noise_settings", "roshar.json"), {
    "sea_level": SEA, "disable_mob_generation": False, "aquifers_enabled": False, "ore_veins_enabled": False,
    "legacy_random_source": False, "default_block": {"Name": "minecraft:stone"},
    "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
    # 4-block cells both ways, so the plains' ledges and overhangs survive the interpolation
    "noise": {"min_y": -64, "height": 512, "size_horizontal": 1, "size_vertical": 1},
    "noise_router": router("roshar", -64, 448, f"{NS}:roshar_density"), "spawn_target": [],
    "surface_rule": {"type": "minecraft:sequence", "sequence": [bedrock(-64), {
        "type": "minecraft:condition", "if_true": {"type": "minecraft:above_preliminary_surface"},
        "then_run": {"type": "minecraft:sequence", "sequence": surface_rules(f"{NS}:", ground_r, f"{NS}:crem", f"{NS}:stonegrass")}},
        # the plains' chasm walls: banded rock and crem, like the slot canyons Sanderson drew on
        {"type": "minecraft:condition", "if_true": {"type": "minecraft:biome", "biome_is": [f"{NS}:{b}" for b in PLAINS]},
         "then_run": {"type": "minecraft:condition",
                      "if_true": {"type": "minecraft:y_above", "anchor": {"absolute": 0}, "surface_depth_multiplier": 0, "add_stone_depth": False},
                      "then_run": plains_strata(0, 448)}}]}})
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
    "infiniburn": "#minecraft:infiniburn_overworld", "effects": "stormlight_archive:roshar"})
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
# No world preset: Roshar is always its own dimension and the Overworld stays vanilla (2026-12-08,
# docs/plans/world-structure.md).
write(os.path.join(RES, "data", "minecraft", "tags", "block", "climbable.json"), {"replace": False, "values": [f"{NS}:beads"]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"replace": False, "values": [f"{NS}:rockbud"]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "shovel.json"),
      {"replace": False, "values": [f"{NS}:crem", f"{NS}:crem_layer", f"{NS}:dried_crem", LOESS, f"{NS}:beads"]})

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
# (the old pinhole stonegrass textures are no longer saved; drawing them still keeps the shared random stream, and
# so every texture after them, the same)
side = stone_base(2)
for x in range(16):                                                   # a fringe of blades over the top edge
    h = rng.integers(0, 4)
    for y in range(h):
        side[y, x] = greens[y, x]
# crem in three stages, lighter as it dries (the Shattered Plains' dusty mauve-tan): fresh, dried, hardened
def crem_tex(bands, grain, pits=0.0, r=None):
    r = r or rng                     # the later stages draw from their own stream, so the textures after them don't shift
    t = np.zeros((16, 16, 3))
    for y in range(16):
        t[y] = bands[(y // 3) % 3]
    t += r.normal(0, grain, (16, 16, 1))
    if pits:
        t[r.random((16, 16)) < pits] -= 22                            # the pocked, stony face of old crem
    return t
save("crem", crem_tex([(126, 101, 94), (116, 92, 86), (135, 109, 101)], 6))
# tops and bottoms: no strata (crem settles in layers, so the bands show only on the sides)
def crem_top(colour, grain, seed, pits=0.0):
    """A crem top: mottled like drying mud (soft light and dark blotches, grit, a few pits and flecks), no strata."""
    r = np.random.default_rng(seed)
    def blotches(cells, amp):          # smooth noise that tiles: a coarse grid, wrapped and blurred up to 16 px
        g = r.normal(0, amp, (cells, cells))
        big = np.kron(g, np.ones((16 // cells, 16 // cells)))
        for _ in range(2):
            big = (big + np.roll(big, 1, 0) + np.roll(big, -1, 0) + np.roll(big, 1, 1) + np.roll(big, -1, 1)) / 5
        return big[..., None]
    t = np.full((16, 16, 3), colour, float) + blotches(4, grain * 1.1) + blotches(8, grain * 1.7) \
        + r.normal(0, grain * 0.7, (16, 16, 1))
    t[r.random((16, 16)) < pits + 0.04] -= 20                        # pits and shadowed grit
    t[r.random((16, 16)) < 0.04] += 16                               # pale flecks
    return t
save("crem_top", crem_top((125, 100, 93), 5, 1176))
save("dried_crem_top", crem_top((159, 131, 122), 6, 1177))
save("hardened_crem_top", crem_top((177, 151, 141), 7, 1178, 0.08))
save("dried_crem", crem_tex([(160, 132, 123), (149, 122, 114), (170, 142, 132)], 7, r=np.random.default_rng(1174)))
save("hardened_crem", crem_tex([(178, 152, 142), (168, 143, 134), (186, 160, 150)], 9, 0.08, r=np.random.default_rng(1175)))
# two more of each, top and side, so neighbouring blocks differ (with random turns in the blockstates the grid goes)
CREM_STAGES = {"crem": ([(126, 101, 94), (116, 92, 86), (135, 109, 101)], 6, 0.0, (125, 100, 93), 5),
               "dried_crem": ([(160, 132, 123), (149, 122, 114), (170, 142, 132)], 7, 0.0, (159, 131, 122), 6),
               "hardened_crem": ([(178, 152, 142), (168, 143, 134), (186, 160, 150)], 9, 0.08, (177, 151, 141), 7),
               "loess": ([(173, 157, 128), (165, 149, 121), (181, 165, 136)], 6, 0.0, (172, 156, 127), 5)}
save("loess", crem_tex(*CREM_STAGES["loess"][:3], r=np.random.default_rng(1179)))
save("loess_top", crem_top(CREM_STAGES["loess"][3], CREM_STAGES["loess"][4], 1180))
for _i, (_n, (_bands, _grain, _pits, _top, _tgrain)) in enumerate(CREM_STAGES.items()):
    for _v in (1, 2):
        save(f"{_n}_{_v}", crem_tex(_bands, _grain, _pits, r=np.random.default_rng(2200 + 10 * _i + _v)))
        save(f"{_n}_top_{_v}", crem_top(_top, _tgrain, 2300 + 10 * _i + _v, _pits))
# ------------------------------------------------------------------ Rosharan plants, drawn as pixel sprites
# Each sprite is 16 rows of 16 characters; a palette maps characters to colours ("." is clear). The colours stay
# muted to sit with the crem: living greens lean sage and olive, shells and stems are greige like the rock.
def sprite(rows, pal, jitter=0, seed=0):
    r = np.random.default_rng(seed)
    out = np.zeros((16, 16, 4))
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                c = np.array(pal[ch], float) + (r.normal(0, jitter) if jitter else 0)
                out[y, x] = [*np.clip(c, 0, 255), 255]
    return out

def save_rgba(name, arr):
    Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(tex, name + ".png"))

# stonegrass: grey tufts the biome tints (like vanilla grass), so one block suits every biome and grows on rock or crem
save_rgba("stonegrass", sprite([
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "....4.......4...",
    "....3..4....3...",
    "...43..3...34...",
    "...3...3.4.3..4.",
    "..33.4.343.3.34.",
    "..3..3.33..3.3..",
    ".23.32.3..23.3..",
    ".2.23..32.2.23..",
    ".2.2..232.2.2...",
    "22.2..2.2.22.2..",
], {"2": (150, 150, 150), "3": (190, 190, 190), "4": (228, 228, 228)}, jitter=6, seed=11))

# rockbud: a heavy shell of greige plates with dark seams, sage tendrils curling from its crown
ROCKBUD_PAL = {"s": (104, 96, 88), "p": (150, 140, 126), "l": (176, 166, 150), "h": (192, 182, 166),
               "g": (112, 136, 88), "G": (146, 166, 112)}
save_rgba("rockbud", sprite([
    "plpslpplpslplpsp",
    "lpslphpslplpslhp",
    "psppplspppslpppl",
    "lpsplgGgGgplspls",
    "plpsGgsgsgGpslpp",
    "pplsgsGsGsgsplpl",
    "slpsGsgsgsGplpsp",
    "plpsgGsGsGgplspl",
    "pslpsgGgGgsplpsp",
    "lplpspppplpslpls",
    "hlpsplhlpslphlps",
    "plpslpplpslplpsp",
    "pslplpsplpslpslp",
    "spplpslpplspplps",
    "psssppsspssppsps",
    "ssssssssssssssss",
], ROCKBUD_PAL, jitter=4, seed=12))

# vinebud (two blocks tall): a ringed stalk on a flare of roots, a cup of dark leaves, and pale tendrils that wave
VINE_PAL = {"t": (124, 110, 96), "T": (150, 136, 120), "r": (98, 86, 76), "k": (88, 104, 66), "K": (110, 128, 80),
            "v": (166, 180, 138), "V": (198, 206, 170)}
save_rgba("vinebud_bottom", sprite([
    "...kK......Kk...",
    "...kKk....kKk...",
    "....kKk..kKk....",
    ".....kKKKKk.....",
    "......kKKk......",
    "......tTTt......",
    "......rrrr......",
    "......tTTt......",
    "......tTTt......",
    "......rrrr......",
    "......tTTt......",
    "......tTTt......",
    ".....rtTTtr.....",
    "....rrtTTtrr....",
    "...rr.rttr.rr...",
    "..rr..r..r..rr..",
], VINE_PAL, jitter=3, seed=13))
save_rgba("vinebud_top", sprite([
    "...V.......V....",
    "...v...V...v..V.",
    "..V....v..V...v.",
    "..v...V...v..V..",
    "...v..v..V...v..",
    "...v.V...v..V...",
    "..V..v...v..v...",
    "..v...v.V...v...",
    "...v..v.v..V....",
    "...v.V..v..v....",
    "...Kv.v.v.vK....",
    "..kK.vvvvv.Kk...",
    "..kKK.vvv.KKk...",
    "...kKK.v.KKk....",
    "...kKKk.kKKk....",
    "...kKk....kKk...",
], VINE_PAL, jitter=3, seed=14))

# prickletac: a twisted stem of old shells (each bud builds on the last one's), live spiny tips at the ends
STEM_PAL = {"a": (112, 100, 88), "b": (146, 132, 116), "c": (170, 156, 138), "d": (190, 176, 158)}
save_rgba("prickletac_stem", sprite([
    "bcdcbabcdcbabcdc",
    "cdcbaacdcbaacdcb",
    "bcbaabbcbaabbcba",
    "aaabcdcbaaabcdcb",
    "abcdcbaabcdcbaab",
    "bcdcbaabcdcbaabc",
    "cbcbaacbcbaacbcb",
    "baaabcdcbaaabcdc",
    "abcdcbaabcdcbaab",
    "bcdcbaabcdcbaabc",
    "cdcbaacdcbaacdcb",
    "bcbaabbcbaabbcba",
    "aaabcdcbaaabcdcb",
    "abcdcbaabcdcbaab",
    "bcdcbaabcdcbaabc",
    "cbcbaacbcbaacbcb",
], STEM_PAL, jitter=4, seed=15))
SPINE_PAL = {"o": (78, 90, 62), "O": (104, 118, 80), "y": (160, 164, 124), "c": (146, 132, 116)}
save_rgba("prickletac_spines", sprite([
    "y...y...O...y..y",
    ".O..O..O...O..O.",
    "..O.O.O...O..O..",
    "y..OoOO..O..O..y",
    ".O..Oo.OO.OO..O.",
    "..OO.oO.oO..OO..",
    "y...OoocoOOO...y",
    "..OOOoccco.OOO..",
    "yOO..ocCcoOo...y",
    "...OOoccco..OO..",
    "..O..OocoOO...O.",
    ".O.OO.oOo..OO..y",
    "y.O..O.O.O...O..",
    "..O.O..O..O...O.",
    ".O..O..O...O...O",
    "y...y..y...y...y",
], {**SPINE_PAL, "C": (124, 112, 98)}, jitter=4, seed=16))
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

# ------------------------------------------------------------------ third-party textures, recoloured for Roshar
# Free texture packs (tools/third_party/README.md): each block's texture is a source file run through a recolour.
# Share-alike: the shipped textures keep their source's licence; credits.md lists each with its author.
TP = os.path.join(os.path.dirname(os.path.abspath(__file__)), "third_party")

def _hsv_adjust(rgb, hue=0.0, sat=1.0, val=1.0, tint=None, tint_amount=0.0):
    """Hue shift (turns), saturation and value scale, then a blend toward a tint colour (keeping the shading)."""
    a = rgb.astype(float) / 255
    mx, mn = a.max(-1), a.min(-1)
    v = mx
    s = np.where(mx > 0, (mx - mn) / np.maximum(mx, 1e-9), 0)
    d = np.maximum(mx - mn, 1e-9)
    r, g, bl = a[..., 0], a[..., 1], a[..., 2]
    h = np.where(mx == r, ((g - bl) / d) % 6, np.where(mx == g, (bl - r) / d + 2, (r - g) / d + 4)) / 6
    h = np.where(mx == mn, 0, h)
    h = (h + hue) % 1
    s = np.clip(s * sat, 0, 1)
    v = np.clip(v * val, 0, 1)
    i = np.floor(h * 6).astype(int) % 6
    f = h * 6 - np.floor(h * 6)
    p, q, t = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
    out = np.stack([np.choose(i, [v, q, p, p, t, v]), np.choose(i, [t, v, v, q, p, p]),
                    np.choose(i, [p, p, t, v, v, q])], -1)
    if tint is not None:
        lum = out.mean(-1, keepdims=True)
        out = out * (1 - tint_amount) + lum / max(np.mean(tint) / 255, 1e-3) * (np.array(tint) / 255) * tint_amount
    return np.clip(out * 255, 0, 255)

MT, PPCE, ACG = "minetest_game", "pixel_perfection_ce", "ambientcg"
# block name: (source folder, file, recolour, model kind)
# Colour ramps (shadow, middle, light): a set of blocks that go together shares one, so stone and its bricks, and each
# shalebark block and its fan, are the same colours; the source's shading (contrast-stretched) picks along the ramp.
RAMPS = {
    "azish": [(78, 42, 36), (136, 78, 64), (180, 116, 94)],          # Azir's deep red stone
    "cremling": [(62, 30, 34), (132, 62, 58), (196, 128, 112)],      # cremlings' reddish, half-clear shells
    "lurg": [(44, 40, 24), (88, 92, 50), (134, 150, 84)],            # lurgs' slick brown-green skin
    "marat_disc": [(70, 50, 30), (140, 108, 64), (210, 184, 128)],    # Marat discs' dusty ochre shell (a guess)
    "whitespine": [(40, 38, 34), (98, 92, 80), (158, 150, 130)],      # whitespines' grey-brown hide (a guess)
    "mink": [(38, 26, 20), (92, 62, 44), (150, 116, 86)],            # minks' dark brown fur (a guess)
    # Purelake fish, four school colours (a guess: the lake's life is bright, its cremlings colourful)
    "purelake_fish_0": [(120, 60, 16), (214, 144, 40), (250, 214, 120)],   # amber
    "purelake_fish_1": [(14, 70, 80), (40, 150, 160), (150, 226, 220)],    # teal
    "purelake_fish_2": [(110, 30, 50), (204, 80, 96), (250, 170, 170)],    # rose
    "purelake_fish_3": [(50, 60, 90), (130, 150, 190), (226, 232, 244)],   # silver-blue
    "purelake_fish_4": [(40, 70, 20), (130, 160, 40), (236, 222, 110)],    # kolgril: green-gold (lucky; colours ours)
    "purelake_fish_5": [(46, 34, 24), (104, 82, 58), (176, 156, 120)],     # stumpy cort: drab brown (elusive; ours)
    "rat": [(34, 30, 30), (84, 76, 72), (150, 138, 128)],             # rats' grey-brown fur
    "gumfrem": [(54, 50, 36), (120, 112, 80), (190, 178, 136)],      # gumfrem: dull olive-tan plates (a guess)
    "larkin": [(30, 28, 36), (78, 72, 88), (150, 140, 160)],          # larkins' dark violet-grey shell (a guess)
    "santhid": [(40, 48, 60), (98, 112, 128), (170, 184, 196)],       # santhids' knotted grey-blue body (canon)
    "santhid_shell": [(62, 58, 52), (118, 112, 100), (176, 170, 154)],  # their gnarled shell, weathered grey (a guess)
    "santhid_tendril": [(18, 40, 90), (50, 100, 180), (130, 180, 236)],  # their drooping blue tendrils (canon)
    "sarpenthyn": [(46, 30, 40), (116, 82, 96), (196, 164, 156)],    # sarpenthyn's mottled purple-grey flesh (a guess)
    "grasper_tentacle": [(70, 30, 40), (150, 80, 86), (214, 160, 150)],  # graspers' tentacles, raw pink-brown (a guess)
    "songling": [(60, 50, 30), (140, 116, 66), (214, 190, 128)],     # songlings' ochre peaked shells (a guess)
    "hasper": [(52, 34, 40), (112, 78, 82), (178, 150, 140)],        # haspers' dusky two-part shells (a guess)
    "kurl": [(46, 42, 38), (104, 96, 82), (168, 150, 112)],          # kurls' weathered slate-and-ochre shell (a guess)
    "kurl_egg": [(118, 108, 96), (176, 166, 146), (222, 214, 196)],   # kurl eggs: pale ridged shell (a guess)
    "marat_polyp": [(150, 90, 80), (214, 150, 130), (244, 210, 190)],  # the polyps: pale and fleshy, unlike the grain (a guess)
    "crustspine": [(112, 84, 58), (172, 140, 100), (222, 202, 164)],   # crustspine: sandstone-like branches (canon)
    "frostleaf": [(58, 80, 76), (118, 148, 134), (204, 224, 212)],   # frostleaf: a frosted grey-green, pale-tipped (a guess)
    "azish_sand": [(128, 84, 46), (190, 140, 84), (232, 194, 136)],  # its sandstone, and the scrub on it
    "redrock": [(142, 82, 64), (190, 126, 100), (224, 168, 138)],     # Emul's salmon redrock
    "shale": [(122, 130, 146), (182, 190, 202), (228, 232, 238)],    # the Frostlands' cold pale shale
    "alethi": [(58, 64, 80), (104, 112, 128), (156, 162, 174)],      # Alethi masonry, blue-grey
    "sb_ochre": [(100, 86, 66), (156, 134, 104), (204, 186, 152)],   # shalebark: one value range, five muted hues
    "sb_ember": [(104, 72, 60), (156, 110, 92), (200, 156, 136)],    # (muted 2026-12-09: they sit on crem)
    "sb_rose": [(98, 74, 80), (150, 114, 120), (198, 164, 168)],
    "sb_teal": [(70, 86, 84), (112, 130, 124), (162, 178, 168)],
    "sb_bleached": [(150, 138, 126), (198, 188, 174), (234, 226, 212)],
    # the Purelake: pale warm lakebed rock, grey stony bark, muted sea-green fronds, rust-amber ribbons in the water
    "lakebed": [(126, 126, 112), (176, 174, 156), (216, 212, 192)],
    "gnarlroot": [(66, 64, 56), (106, 102, 88), (146, 140, 120)],
    "gnarl_fronds": [(46, 80, 70), (80, 122, 100), (128, 164, 124)],
    "ribbonfrond": [(118, 58, 50), (176, 102, 80), (224, 158, 118)],
    "stagm": [(64, 46, 34), (120, 90, 64), (172, 140, 100)],
    "lake_pebble": [(88, 84, 74), (134, 128, 112), (180, 174, 156)],
    "dripgrass": [(30, 80, 60), (60, 140, 96), (130, 196, 140)],
    "goldgrass": [(116, 98, 52), (186, 162, 92), (226, 206, 140)],
    "leetail": [(84, 96, 80), (148, 160, 126), (214, 220, 186)],
    "mistcup": [(70, 84, 88), (122, 140, 138), (184, 200, 194)],
    "rimeknot": [(62, 52, 72), (112, 100, 126), (184, 178, 196)],
    "rustcup": [(74, 34, 22), (146, 70, 38), (206, 132, 78)],
    "stonefist": [(46, 44, 50), (98, 94, 96), (172, 156, 120)],
    "barnaclebud": [(40, 52, 56), (150, 146, 132), (226, 220, 200)],
    "shellcap": [(52, 30, 20), (160, 92, 48), (232, 176, 112)],
    "clasproot": [(28, 38, 30), (88, 112, 80), (176, 196, 140)],
    "boltcress": [(26, 34, 52), (96, 120, 150), (196, 214, 232)],
    "cremwort": [(70, 84, 48), (176, 160, 128), (226, 214, 188)],
    "pikeleaf": [(52, 22, 18), (140, 62, 40), (212, 150, 104)],
    "gritwort": [(38, 44, 36), (104, 116, 96), (178, 186, 164)],
    "foldbell": [(46, 60, 34), (176, 104, 124), (240, 206, 214)],
    "fancomb": [(40, 52, 40), (108, 130, 100), (176, 192, 158)],
    "crestwort": [(58, 26, 18), (150, 66, 38), (222, 138, 88)],
    "knucklewort": [(36, 28, 44), (118, 98, 136), (196, 182, 210)],
    "rimebulb": [(22, 52, 58), (70, 150, 146), (200, 240, 232)],
    "shellcoil": [(40, 46, 18), (112, 124, 52), (196, 200, 118)],
    "dustplume": [(70, 46, 20), (170, 120, 56), (236, 206, 150)],
    "lanternwort": [(64, 34, 24), (172, 94, 58), (228, 170, 108)],
    "spoolwort": [(54, 16, 20), (152, 48, 44), (226, 128, 104)],
    "clampleaf": [(28, 40, 56), (84, 116, 144), (176, 204, 222)],
    "tufthorn": [(44, 34, 26), (150, 128, 96), (240, 228, 196)],
    "funnelwort": [(50, 48, 28), (132, 128, 68), (204, 198, 130)],
    "beadwort": [(52, 30, 30), (196, 104, 92), (252, 196, 180)],
    "plateleaf": [(40, 12, 22), (120, 32, 52), (208, 110, 124)],
    "rollpad": [(26, 40, 20), (86, 112, 50), (186, 178, 96)],
    "spearwort": [(30, 48, 22), (110, 140, 60), (238, 232, 168)],
    "dewspire": [(34, 46, 44), (120, 146, 140), (224, 236, 232)],
    "flaresprig": [(50, 30, 46), (146, 78, 122), (218, 158, 196)],
    "crookstem": [(44, 52, 28), (124, 144, 72), (200, 214, 146)],
    "bonewort": [(54, 46, 38), (176, 164, 140), (246, 240, 224)],
    "floodwrack": [(52, 60, 38), (128, 138, 88), (196, 198, 142)],
    "nookwort": [(70, 30, 30), (132, 62, 52), (200, 120, 96)],
    "stormlichen": [(88, 72, 46), (150, 124, 78), (196, 176, 128)],
    "fulgurite": [(70, 76, 96), (150, 168, 196), (226, 236, 250)],
    "hingetree": [(66, 54, 40), (118, 98, 70), (170, 148, 108)],
    "hinge_frond": [(28, 72, 34), (54, 118, 50), (110, 168, 76)],
    "snail": [(70, 52, 40), (150, 110, 70), (214, 180, 120)],
    "sinkwood": [(92, 100, 88), (150, 158, 140), (196, 200, 182)],
    "sinkwood_leaf": [(30, 66, 56), (56, 104, 82), (104, 150, 110)],
    "bellbloom": [(120, 118, 128), (200, 198, 214), (240, 238, 248)],
    "lavis": [(96, 82, 52), (160, 140, 88), (212, 196, 130)],
    # the Reshi Isles: a living island's shell, green with lichen (Relu-na, WoR I-3); warm-brown frondtree bark, deep green
    # fronds, coral-orange tidecups
    "carapace": [(46, 56, 46), (85, 99, 75), (133, 143, 109)],
    "strata_brown": [(78, 58, 42), (120, 92, 66), (158, 128, 96)],
    "strata_yellow": [(130, 104, 44), (190, 160, 76), (226, 204, 124)],
    "strata_red": [(96, 38, 30), (146, 64, 50), (186, 104, 84)],
    "strata_orange": [(132, 70, 30), (190, 112, 54), (228, 160, 98)],
    "strata_emerald": [(24, 78, 56), (40, 128, 90), (96, 180, 136)],
    "stonebiter": [(56, 18, 22), (106, 36, 42), (150, 72, 74)],
    "stormbent": [(58, 52, 46), (102, 92, 80), (148, 136, 118)],
    "hexi_lichen": [(78, 80, 66), (114, 118, 96), (150, 150, 126)],
    "hexi_flatgrass": [(70, 74, 54), (112, 114, 80), (156, 152, 112)],
    "hunchwood": [(62, 52, 46), (104, 90, 78), (146, 132, 114)],
    "thistle": [(70, 64, 82), (116, 108, 128), (164, 156, 170)],
    "stumpweight": [(64, 50, 40), (110, 88, 66), (156, 130, 100)],
    "stumpweight_leaf": [(46, 70, 40), (84, 116, 64), (132, 160, 96)],
    "scalespray": [(92, 70, 50), (148, 118, 84), (196, 168, 124)],
    "scalespray_frond": [(38, 80, 76), (70, 126, 112), (120, 170, 150)],
    "scalespray_fruit": [(130, 66, 30), (200, 122, 48), (240, 186, 96)],
    "dendrolith": [(84, 86, 88), (128, 130, 130), (172, 172, 168)],
    "dendrolith_frond": [(70, 90, 56), (118, 142, 92), (170, 188, 136)],
    "knobweed": [(58, 84, 46), (104, 136, 76), (176, 196, 132)],
    "blackbane": [(14, 34, 22), (30, 64, 40), (60, 98, 64)],
    "firemoss": [(66, 34, 28), (106, 58, 44), (146, 92, 70)],
    "ridgebark": [(76, 48, 40), (120, 82, 64), (164, 124, 96)],
    "breachtree": [(96, 92, 84), (150, 146, 134), (200, 196, 184)],
    "breachtree_leaf": [(84, 108, 80), (138, 158, 124), (224, 226, 212)],
    "longroot": [(52, 84, 54), (96, 132, 80), (150, 176, 112)],
    "fourleaf": [(40, 82, 46), (76, 128, 70), (130, 176, 108)],
    "winterwort": [(92, 110, 128), (156, 176, 196), (222, 232, 240)],
    "spirebud": [(84, 66, 80), (138, 112, 128), (194, 170, 180)],
    "spirebud_ochre": [(96, 80, 54), (150, 128, 90), (204, 184, 140)],
    "spirebud_tip": [(130, 84, 110), (196, 140, 168), (238, 200, 216)],
    "dropdead": [(70, 58, 46), (114, 96, 76), (160, 140, 112)],
    "dropdead_leaf": [(70, 80, 40), (118, 124, 66), (168, 166, 104)],
    "vivim": [(56, 44, 36), (98, 80, 62), (140, 120, 96)],            # vivim: dark grey-brown spindly bark (a guess)
    "vivim_leaf": [(52, 72, 40), (90, 112, 60), (134, 150, 92)],      # small dull green leaves (a guess)
    "truthberry": [(60, 40, 70), (110, 76, 120), (176, 140, 186)],
    "sea_frond": [(40, 34, 30), (78, 66, 52), (126, 108, 80)],
    "glassfern_black": [(10, 8, 16), (34, 30, 48), (84, 76, 110)],
    "glassfern_rose": [(110, 30, 80), (196, 80, 150), (250, 170, 220)],
    "glassfern_amber": [(120, 60, 10), (210, 130, 40), (255, 210, 120)],
    "glassfern": [(60, 110, 140), (130, 196, 220), (220, 246, 255)],
    "lee_vines": [(40, 66, 34), (78, 112, 58), (130, 160, 96)],
    "brittles": [(120, 112, 100), (176, 166, 150), (222, 214, 200)],
    "lurg_silk": [(150, 140, 118), (196, 186, 160), (232, 224, 200)],
    "snarlbrush_wet": [(52, 82, 40), (92, 132, 62), (150, 180, 104)],
    "valaplume_bark": [(70, 58, 52), (124, 106, 94), (176, 160, 146)],
    "valaplume_leaf": [(62, 22, 24), (118, 46, 42), (166, 88, 72)],
    "lakefruit_bark": [(56, 50, 46), (96, 86, 76), (140, 128, 112)],
    "lakefruit_leaf": [(24, 58, 40), (48, 100, 64), (96, 150, 98)],
    "lakefruit": [(60, 30, 70), (122, 62, 118), (184, 124, 168)],
    "breachtree_cotton": [(150, 142, 126), (204, 198, 182), (240, 236, 224)],
    "marat_grain": [(110, 92, 50), (176, 152, 84), (226, 206, 136)],
    "brushgrass": [(96, 72, 44), (150, 118, 72), (200, 170, 116)],
    "stormbent_leaf": [(56, 58, 30), (100, 104, 52), (150, 150, 84)],
    "dead_carapace": [(126, 120, 108), (186, 180, 164), (228, 224, 210)],
    "rock_moss": [(56, 60, 50), (100, 103, 82), (142, 140, 110)],      # pass 73: storm-hardened moss, olive and grey
    "live_moss": [(52, 66, 44), (88, 108, 68), (130, 148, 98)],       # the same moss where water keeps it green
    "frondtree": [(84, 60, 44), (130, 96, 68), (176, 138, 98)],
    "frond_green": [(30, 76, 52), (54, 116, 70), (104, 160, 88)],
    "tidecup": [(118, 62, 48), (186, 112, 80), (230, 178, 130)],
    # the Frostlands: rime, white with a cold blue shadow
    "rime": [(168, 190, 206), (214, 228, 238), (246, 250, 252)],
    # Alethkar: markel bark coated in stone, its dark olive leaves, tan dry snarlbrush
    "markel": [(84, 84, 82), (126, 124, 118), (168, 164, 154)],
    "markel_leaf": [(42, 58, 40), (72, 92, 58), (112, 128, 80)],
    "snarlbrush": [(110, 88, 58), (164, 138, 96), (206, 184, 140)],
    # the Horneater Peaks: untainted dark grey slate
    "slate": [(40, 42, 46), (70, 72, 78), (108, 110, 116)],
    # Thaylenah: white marble with grey veins, grey-barked mastwood and its blue-green needles, pink-violet fingermoss,
    # orange frillbloom
    "marble": [(146, 146, 148), (198, 196, 192), (230, 228, 222)],
    "mastwood": [(62, 60, 58), (104, 100, 94), (146, 140, 130)],
    "mastwood_needle": [(30, 52, 50), (52, 82, 76), (88, 120, 108)],
    "fingermoss": [(78, 50, 76), (138, 88, 124), (186, 140, 172)],
    "frillbloom": [(112, 62, 38), (184, 112, 68), (224, 168, 112)],
    # Jah Keved: rose-cream marble, crem-crusted jella bark, its fiery leaves in two mixes
    "veden_marble": [(150, 122, 116), (210, 184, 172), (240, 224, 212)],
    "jella_bark": [(86, 70, 66), (132, 112, 102), (176, 156, 142)],
    "jella_gold": [(136, 82, 40), (200, 144, 72), (234, 202, 122)],
    "jella_rose": [(116, 48, 48), (178, 88, 82), (222, 148, 140)],
    "emberbloom": [(104, 42, 30), (176, 84, 56), (224, 148, 96)],
}
MT, PPCE, ACG = "minetest_game", "pixel_perfection_ce", "ambientcg"
# block name: (source folder, file, recolour (a ramp, or an HSV adjustment), model kind)
THIRD_PARTY = {
    "azish_stone": (MT, "default_desert_stone", dict(ramp="azish", contrast=1.0), "cube"),
    "azish_stone_bricks": (MT, "default_desert_stone_brick", dict(ramp="azish", contrast=1.15), "cube"),
    "azish_sandstone_bricks": (MT, "default_desert_sandstone_brick", dict(ramp="azish_sand", contrast=1.1), "cube"),
    "redrock": (PPCE, "red_sandstone", dict(ramp="redrock"), "cube"),
    "cut_redrock": (PPCE, "cut_red_sandstone", dict(ramp="redrock", contrast=1.1), "cube"),
    "glyph_redrock": (PPCE, "chiseled_red_sandstone", dict(ramp="redrock", contrast=1.15), "cube"),
    "frostland_shale": (MT, "default_silver_sandstone", dict(ramp="shale", contrast=0.55), "cube"),
    "frostland_shale_bricks": (MT, "default_silver_sandstone_brick", dict(ramp="shale", contrast=1.3), "cube"),
    "alethi_stone_bricks": (MT, "default_stone_block", dict(ramp="alethi", contrast=1.1), "cube"),
    "shalebark_ochre": (MT, "default_coral_brown", dict(ramp="sb_ochre", contrast=0.8), "cube"),
    "shalebark_ember": (MT, "default_coral_orange", dict(ramp="sb_ember", contrast=0.85), "cube"),
    "shalebark_rose": (MT, "default_coral_pink", dict(ramp="sb_rose"), "cube"),
    "shalebark_teal": (MT, "default_coral_cyan", dict(ramp="sb_teal"), "cube"),
    "shalebark_bleached": (MT, "default_coral_skeleton", dict(ramp="sb_bleached", contrast=1.6), "cube"),
    "shalebark_fan_rose": (PPCE, "brain_coral_fan", dict(ramp="sb_rose"), "cross"),
    "shalebark_fan_ember": (PPCE, "fire_coral_fan", dict(ramp="sb_ember"), "cross"),
    "shalebark_fan_gold": (PPCE, "horn_coral_fan", dict(ramp="sb_ochre"), "cross"),
    "shalebark_fan_blue": (PPCE, "tube_coral_fan", dict(ramp="sb_teal"), "cross"),
    "azish_scrub": (MT, "default_dry_grass_3", dict(ramp="azish_sand"), "cross"),
    "dead_prickletac": (MT, "default_dry_shrub", dict(sat=0.8, val=1.1), "cross"),
    "chasmvine": (PPCE, "weeping_vines_plant", dict(hue=0.30, sat=0.7, val=0.9), "cross"),
    "sphere_lamp": (PPCE, "sea_lantern", dict(hue=0.06, sat=1.6, val=1.0), "cube"),
    "shadesmar_glass": (MT, "default_obsidian_glass", dict(), "glass"),
    # the Purelake (kinds: log = side, with <name>_top as its ends; texture = a texture only; leaves; water_cross)
    "lakebed_stone": (PPCE, "diorite", dict(ramp="lakebed", contrast=0.8), "cube"),
    "gnarlroot_log": (PPCE, "jungle_log", dict(ramp="gnarlroot", contrast=1.1), "log"),
    "gnarlroot_log_top": (PPCE, "jungle_log_top", dict(ramp="gnarlroot"), "texture"),
    "gnarlroot_fronds": (PPCE, "jungle_leaves", dict(ramp="gnarl_fronds", contrast=1.1), "leaves"),
    "ribbonfrond": (PPCE, "kelp_plant", dict(ramp="ribbonfrond"), "water_cross"),
    # Shinovar: wild strawberries (low plants on soil; deeper leaves and brighter fruit than the berry bush they come from)
    **{f"strawberry_plant_stage{i}": (PPCE, f"sweet_berry_bush_stage{i}", dict(hue=0.01, sat=1.15, val=0.95), "texture") for i in range(4)},
    "strawberries": (PPCE, "sweet_berries", dict(hue=0.015, sat=1.2, val=1.05), "texture"),
    # the Reshi Isles
    "greatshell_carapace": (PPCE, "basalt_top", dict(ramp="carapace", contrast=1.2), "cube"),
    "frondtree_log": (PPCE, "acacia_log", dict(ramp="frondtree"), "log"),
    "frondtree_log_top": (PPCE, "acacia_log_top", dict(ramp="frondtree"), "texture"),
    "frondtree_fronds": (PPCE, "acacia_leaves", dict(ramp="frond_green", contrast=1.1), "leaves"),
    # the Frostlands: rime crystals (the brightest specks of frosted ice, the rest cut away)
    "rimefrost": (PPCE, "frosted_ice_0", dict(ramp="rime", contrast=1.3, key=0.5), "multiface"),
    # Alethkar and the Unclaimed Hills
    "markel_log": (PPCE, "dark_oak_log", dict(ramp="markel", contrast=1.15), "log"),
    "markel_log_top": (PPCE, "dark_oak_log_top", dict(ramp="markel"), "texture"),
    "markel_leaves": (PPCE, "oak_leaves", dict(ramp="markel_leaf", contrast=1.1), "leaves"),
    "snarlbrush": (PPCE, "dead_bush", dict(ramp="snarlbrush", contrast=1.1), "cross"),
    # the Horneater Peaks
    "horneater_slate": (MT, "default_stone", dict(ramp="slate"), "cube"),
    # Thaylenah
    "thaylen_marble": (ACG, "marble006", dict(ramp="marble", contrast=0.9), "cube"),
    "mastwood_log": (PPCE, "spruce_log", dict(ramp="mastwood", contrast=1.1), "log"),
    "mastwood_log_top": (PPCE, "spruce_log_top", dict(ramp="mastwood"), "texture"),
    "mastwood_needles": (PPCE, "spruce_leaves", dict(ramp="mastwood_needle", contrast=1.1), "leaves"),
    "fingermoss": (PPCE, "bubble_coral", dict(ramp="fingermoss", contrast=1.1), "cross"),
    "frillbloom": (PPCE, "fern", dict(ramp="frillbloom", contrast=1.1), "cross"),
    "dripgrass": (PPCE, "seagrass", dict(ramp="dripgrass", contrast=1.1), "water_cross"),
    **{f"strata_{c}": (PPCE, "smooth_stone", dict(ramp=f"strata_{c}", contrast=0.9), "cube") for c in STRATA},
    "stonebiter": (PPCE, "crimson_roots", dict(ramp="stonebiter", contrast=1.1), "cross"),
    "stormbent_log": (PPCE, "dark_oak_log1", dict(ramp="stormbent", contrast=1.2), "log"),
    "stormbent_log_top": (PPCE, "dark_oak_log_top", dict(ramp="stormbent"), "texture"),
    "hexi_lichen": (ACG, "moss002", dict(ramp="hexi_lichen", contrast=1.0), "texture"),
    "rock_moss": (ACG, "moss002", dict(ramp="rock_moss", contrast=1.1), "cube"),
    "rock_moss_carpet": (ACG, "moss002", dict(ramp="live_moss", contrast=1.1), "texture"),
    "hexi_flatgrass": (PPCE, "grass", dict(ramp="hexi_flatgrass", contrast=1.1, fill=True), "texture"),
    "hunchwood_log": (PPCE, "acacia_log", dict(ramp="hunchwood", contrast=1.2), "log"),
    "hunchwood_log_top": (PPCE, "acacia_log_top", dict(ramp="hunchwood", contrast=1.1), "texture"),
    "thistle_leaves": (PPCE, "spruce_leaves", dict(ramp="thistle", contrast=1.2), "leaves"),
    "stumpweight_log": (PPCE, "jungle_log1", dict(ramp="stumpweight", contrast=1.2), "log"),
    "stumpweight_log_top": (PPCE, "jungle_log_top", dict(ramp="stumpweight", contrast=1.1), "texture"),
    "stumpweight_leaves": (PPCE, "jungle_leaves1", dict(ramp="stumpweight_leaf", contrast=1.2), "leaves"),
    "scalespray_log": (PPCE, "crimson_stem", dict(ramp="scalespray", contrast=1.2), "log"),
    "scalespray_log_top": (PPCE, "crimson_stem_top", dict(ramp="scalespray", contrast=1.1), "texture"),
    "scalespray_fronds": (PPCE, "birch_leaves1", dict(ramp="scalespray_frond", contrast=1.2), "leaves"),
    "scalespray_fruit": (PPCE, "sweet_berries", dict(ramp="scalespray_fruit", contrast=1.2), "cross"),
    "dendrolith_log": (PPCE, "stripped_warped_stem", dict(ramp="dendrolith", contrast=1.3), "log"),
    "dendrolith_log_top": (PPCE, "stripped_warped_stem_top", dict(ramp="dendrolith", contrast=1.1), "texture"),
    "dendrolith_fronds": (PPCE, "dark_oak_leaves1", dict(ramp="dendrolith_frond", contrast=1.2), "leaves"),
    "knobweed": (PPCE, "lily_of_the_valley", dict(ramp="knobweed", contrast=1.2), "cross"),
    "blackbane": (PPCE, "fern1", dict(ramp="blackbane", contrast=1.2), "cross"),
    "firemoss": (PPCE, "nether_sprouts", dict(ramp="firemoss", contrast=1.2), "cross"),
    "ridgebark": (MT, "default_dry_shrub", dict(ramp="ridgebark", contrast=1.2), "cross"),
    "breachtree_log": (PPCE, "oak_log1", dict(ramp="breachtree", contrast=1.1), "log"),
    "breachtree_log_top": (PPCE, "oak_log_top", dict(ramp="breachtree", contrast=1.0), "texture"),
    "breachtree_leaves": (PPCE, "oak_leaves1", dict(ramp="breachtree_leaf", contrast=1.4), "leaves"),
    "longroot": (PPCE, "beetroots_stage3", dict(ramp="longroot", contrast=1.1), "water_cross"),
    "fourleaf": (PPCE, "potatoes_stage2", dict(ramp="fourleaf", contrast=1.1), "cross"),
    "winterwort": (PPCE, "oxeye_daisy", dict(ramp="winterwort", contrast=1.1), "cross"),
    "spirebud": (PPCE, "horn_coral_block", dict(ramp="spirebud", contrast=1.1), "cube"),
    "spirebud_ochre": (PPCE, "tube_coral_block", dict(ramp="spirebud_ochre", contrast=1.1), "cube"),
    "spirebud_tip": (PPCE, "horn_coral", dict(ramp="spirebud_tip", contrast=1.1), "cross"),
    "dropdead_log": (PPCE, "warped_stem", dict(ramp="dropdead", contrast=1.3), "log"),
    "dropdead_log_top": (PPCE, "warped_stem_top", dict(ramp="dropdead", contrast=1.1), "texture"),
    "dropdead_leaves": (PPCE, "acacia_leaves2", dict(ramp="dropdead_leaf", contrast=1.2), "leaves"),
    "vivim": (PPCE, "dark_oak_log", dict(ramp="vivim", contrast=1.3), "texture"),
    "vivim_leaves": (PPCE, "birch_leaves1", dict(ramp="vivim_leaf", contrast=1.2), "leaves"),
    "truthberry_bush": (PPCE, "sweet_berry_bush_stage3", dict(ramp="truthberry", contrast=1.2), "cross"),
    "sea_frond": (PPCE, "tall_seagrass_top", dict(ramp="sea_frond", contrast=1.2), "water_cross"),
    "glassfern": (PPCE, "large_fern_top", dict(ramp="glassfern", contrast=1.3), "cross"),
    "glassfern_black": (PPCE, "large_fern_top", dict(ramp="glassfern_black", contrast=1.3), "cross"),
    "glassfern_rose": (PPCE, "large_fern_top", dict(ramp="glassfern_rose", contrast=1.3), "cross"),
    "glassfern_amber": (PPCE, "large_fern_top", dict(ramp="glassfern_amber", contrast=1.3), "cross"),
    "lee_vines": (PPCE, "vine", dict(ramp="lee_vines", contrast=1.2), "multiface"),
    "lurg_cocoon": (PPCE, "white_wool", dict(ramp="lurg_silk", contrast=1.1), "multiface"),
    "kurl_eggs": (PPCE, "tube_coral_block", dict(ramp="kurl_egg", contrast=1.2), "texture"),
    "grasper_tentacle": (PPCE, "slime_block", dict(ramp="grasper_tentacle", contrast=1.0), "texture"),
    "hasper_cluster": (PPCE, "horn_coral_block", dict(ramp="hasper", contrast=1.25), "multiface"),
    "songling": (PPCE, "horn_coral_block", dict(ramp="songling", contrast=1.3), "multiface"),
    "snarlbrush_wet": (PPCE, "dead_bush", dict(ramp="snarlbrush_wet", contrast=1.1), "texture"),
    "eyes_of_ishi": (PPCE, "sweet_berry_bush_stage3", dict(hue=0.13, sat=0.85, val=1.05), "cross"),
    "valaplume_log": (PPCE, "birch_log", dict(ramp="valaplume_bark", contrast=1.2), "log"),
    "valaplume_log_top": (PPCE, "birch_log_top", dict(ramp="valaplume_bark"), "texture"),
    "valaplume_leaves": (PPCE, "spruce_leaves", dict(ramp="valaplume_leaf", contrast=1.2), "leaves"),
    "lakefruit_log": (PPCE, "jungle_log", dict(ramp="lakefruit_bark", contrast=1.2), "log"),
    "lakefruit_log_top": (PPCE, "jungle_log_top", dict(ramp="lakefruit_bark"), "texture"),
    "lakefruit_leaves": (PPCE, "oak_leaves1", dict(ramp="lakefruit_leaf", contrast=1.2), "leaves"),
    "lakefruit": (PPCE, "sweet_berries", dict(ramp="lakefruit", contrast=1.2), "cross"),
    "knobweed_sap": (PPCE, "honey_bottle", dict(hue=0.12, sat=0.6, val=0.9), "texture"),
    "blackbane_leaf": (PPCE, "kelp_item", dict(ramp="blackbane", contrast=1.2), "texture"),
    "firemoss_pinch": (PPCE, "nether_sprouts", dict(ramp="firemoss", contrast=1.2), "texture"),
    "ridgebark_strip": (PPCE, "dead_bush", dict(ramp="ridgebark", contrast=1.2), "texture"),
    "breachtree_cotton": (PPCE, "string_item", dict(ramp="breachtree_cotton", contrast=1.1), "texture"),
    "fourleaf_sap": (PPCE, "honey_bottle", dict(hue=0.22, sat=0.55, val=0.85), "texture"),
    "winterwort_oil": (PPCE, "honey_bottle", dict(hue=0.5, sat=0.25, val=1.0), "texture"),
    "truthberries": (PPCE, "sweet_berries", dict(ramp="truthberry", contrast=1.2), "texture"),
    "truthberry_sprig": (PPCE, "dead_bush", dict(ramp="truthberry", contrast=1.1), "texture"),
    "marat_grain": (PPCE, "wheat_stage7", dict(ramp="marat_grain", contrast=1.1), "cross"),
    "marat_polyp": (PPCE, "bubble_coral", dict(ramp="marat_polyp", contrast=1.1), "cross"),
    "crustspine": (PPCE, "dead_bush", dict(ramp="crustspine", contrast=1.25), "cross"),
    "frostleaf": (PPCE, "sweet_berry_bush_stage2", dict(ramp="frostleaf", contrast=1.15), "cross"),
    "frostleaf_fallen": (PPCE, "sweet_berry_bush_stage0", dict(ramp="frostleaf", contrast=1.1), "cross"),
    "brushgrass": (MT, "default_dry_grass_3", dict(ramp="brushgrass", contrast=1.1), "cross"),
    "stormbent_leaves": (PPCE, "acacia_leaves1", dict(ramp="stormbent_leaf", contrast=1.2), "leaves"),
    "dead_carapace": (PPCE, "basalt_top", dict(ramp="dead_carapace", contrast=1.1), "cube"),
    "goldgrass": (PPCE, "grass", dict(ramp="goldgrass", contrast=1.1), "cross"),
    "leetail": (PPCE, "grass", dict(ramp="leetail", contrast=1.1), "cross"),
    "mistcup": (PPCE, "grass", dict(ramp="mistcup", contrast=1.1), "cross"),
    "rimeknot": (PPCE, "grass", dict(ramp="rimeknot", contrast=1.1), "cross"),
    "rustcup": (PPCE, "grass", dict(ramp="rustcup", contrast=1.1), "cross"),
    "stonefist": (PPCE, "grass", dict(ramp="stonefist", contrast=1.1), "cross"),
    "barnaclebud": (PPCE, "grass", dict(ramp="barnaclebud", contrast=1.1), "cross"),
    "shellcap": (PPCE, "grass", dict(ramp="shellcap", contrast=1.1), "cross"),
    "clasproot": (PPCE, "grass", dict(ramp="clasproot", contrast=1.1), "cross"),
    "boltcress": (PPCE, "grass", dict(ramp="boltcress", contrast=1.1), "cross"),
    "cremwort": (PPCE, "grass", dict(ramp="cremwort", contrast=1.1), "cross"),
    "pikeleaf": (PPCE, "grass", dict(ramp="pikeleaf", contrast=1.1), "cross"),
    "gritwort": (PPCE, "grass", dict(ramp="gritwort", contrast=1.1), "cross"),
    "foldbell": (PPCE, "grass", dict(ramp="foldbell", contrast=1.1), "cross"),
    "fancomb": (PPCE, "grass", dict(ramp="fancomb", contrast=1.1), "cross"),
    "crestwort": (PPCE, "grass", dict(ramp="crestwort", contrast=1.1), "cross"),
    "knucklewort": (PPCE, "grass", dict(ramp="knucklewort", contrast=1.1), "cross"),
    "rimebulb": (PPCE, "grass", dict(ramp="rimebulb", contrast=1.1), "cross"),
    "shellcoil": (PPCE, "grass", dict(ramp="shellcoil", contrast=1.1), "cross"),
    "dustplume": (PPCE, "grass", dict(ramp="dustplume", contrast=1.1), "cross"),
    "lanternwort": (PPCE, "grass", dict(ramp="lanternwort", contrast=1.1), "cross"),
    "spoolwort": (PPCE, "grass", dict(ramp="spoolwort", contrast=1.1), "cross"),
    "clampleaf": (PPCE, "grass", dict(ramp="clampleaf", contrast=1.1), "cross"),
    "tufthorn": (PPCE, "grass", dict(ramp="tufthorn", contrast=1.1), "cross"),
    "funnelwort": (PPCE, "grass", dict(ramp="funnelwort", contrast=1.1), "cross"),
    "beadwort": (PPCE, "grass", dict(ramp="beadwort", contrast=1.1), "cross"),
    "plateleaf": (PPCE, "grass", dict(ramp="plateleaf", contrast=1.1), "cross"),
    "rollpad": (PPCE, "grass", dict(ramp="rollpad", contrast=1.1), "cross"),
    "spearwort": (PPCE, "grass", dict(ramp="spearwort", contrast=1.1), "cross"),
    "dewspire": (PPCE, "grass", dict(ramp="dewspire", contrast=1.1), "cross"),
    "flaresprig": (PPCE, "grass", dict(ramp="flaresprig", contrast=1.1), "cross"),
    "crookstem": (PPCE, "grass", dict(ramp="crookstem", contrast=1.1), "cross"),
    "bonewort": (PPCE, "grass", dict(ramp="bonewort", contrast=1.1), "cross"),
    "floodwrack": (PPCE, "grass", dict(ramp="floodwrack", contrast=1.1), "cross"),
    "nookwort": (PPCE, "grass", dict(ramp="nookwort", contrast=1.1), "cross"),
    "stormlichen": (PPCE, "grass", dict(ramp="stormlichen", contrast=1.1), "texture"),
    "fulgurite": (PPCE, "grass", dict(ramp="fulgurite", contrast=1.1), "cross"),
    "hingetree_log": (PPCE, "stripped_jungle_log", dict(ramp="hingetree", contrast=1.2), "log"),
    "hingetree_log_top": (PPCE, "stripped_jungle_log_top", dict(ramp="hingetree"), "texture"),
    "hingetree_fronds": (PPCE, "jungle_leaves", dict(ramp="hinge_frond", contrast=1.2), "leaves"),
    "sinkwood_log": (PPCE, "birch_log", dict(ramp="sinkwood", contrast=0.55), "log"),
    "sinkwood_log_top": (PPCE, "birch_log_top", dict(ramp="sinkwood"), "texture"),
    "sinkwood_leaves": (PPCE, "dark_oak_leaves", dict(ramp="sinkwood_leaf", contrast=1.1), "leaves"),
    "bellbloom": (PPCE, "lily_of_the_valley", dict(ramp="bellbloom", contrast=1.1), "cross"),
    # Jah Keved
    "veden_marble": (ACG, "marble006", dict(ramp="veden_marble", contrast=0.9), "cube"),
    "jella_log": (PPCE, "oak_log", dict(ramp="jella_bark", contrast=1.2), "log"),
    "jella_log_top": (PPCE, "oak_log_top", dict(ramp="jella_bark"), "texture"),
    "jella_leaves_gold": (PPCE, "birch_leaves", dict(ramp="jella_gold", contrast=1.2), "leaves"),
    "jella_leaves_rose": (PPCE, "birch_leaves", dict(ramp="jella_rose", contrast=1.2), "leaves"),
    "emberbloom": (PPCE, "fire_coral", dict(ramp="emberbloom", contrast=1.1), "cross"),
}
# blocks whose look is a free 3D model adapted by mesh_to_block.py: name: (model file under third_party/models/, its
# texture, conversion settings, source, author and licence)
MESH_BLOCKS = {
    "stagm": ("potato_paulo_moises/potato.obj", "potato_paulo_moises/potato_texture.png",
              dict(box=(2, 0, 2, 14, 6, 14), voxel=1, colours=5, ramp="stagm", rot_x=90),
              "Potato, https://opengameart.org/content/potato", "Paulo Moisés (CC0)"),
    "lakebed_pebbles": ("assetquest_pond_kit/Pebble_2a.obj", "assetquest_pond_kit/Pond_Props_BaseColor.png",
                        dict(box=(1, 0, 1, 15, 4, 15), voxel=1, colours=4, ramp="lake_pebble"),
                        "Free Lowpoly Pond Kit, https://opengameart.org/content/free-lowpoly-pond-kit",
                        "Asset Quest, www.assetquest.dev (CC0)"),
    "babath_snail": ("snail_tinyworlds/snail.obj", "snail_tinyworlds/snail_color.png",
                     dict(box=(4, 0, 4, 12, 6, 12), voxel=1, colours=4, ramp="snail"),
                     "Snail 3D model, https://opengameart.org/content/snail-3d-model", "tinyworlds (CC0)"),
    "brittles": ("assetquest_pond_kit/Pebble_2a.obj", "assetquest_pond_kit/Pond_Props_BaseColor.png",
                 dict(box=(1, 0, 1, 15, 4, 15), voxel=1, colours=4, ramp="brittles"),
                 "Free Lowpoly Pond Kit, https://opengameart.org/content/free-lowpoly-pond-kit",
                 "Asset Quest, www.assetquest.dev (CC0)"),
    "lavis_polyp": ("assetquest_pond_kit/Pebble_3b_Moss.obj", "assetquest_pond_kit/Pond_Props_BaseColor.png",
                    dict(box=(2, 0, 2, 14, 7, 14), voxel=1, colours=4, ramp="lavis"),
                    "Free Lowpoly Pond Kit, https://opengameart.org/content/free-lowpoly-pond-kit",
                    "Asset Quest, www.assetquest.dev (CC0)"),
    "tidecup": ("assetquest_pond_kit/Water_Lettuce_1.obj", "assetquest_pond_kit/Pond_Plants_Atlas.png",
                dict(box=(1, 0, 1, 15, 6, 15), voxel=1, colours=4, ramp="tidecup"),
                "Free Lowpoly Pond Kit, https://opengameart.org/content/free-lowpoly-pond-kit",
                "Asset Quest, www.assetquest.dev (CC0)"),
}

def _ramp(rgb, alpha, ramp, contrast=1.0):
    """Gradient-map a texture onto a ramp: luminance, stretched to its own 3rd-97th percentile (of opaque pixels)
    and scaled by contrast about the middle, picks a colour along shadow-middle-light."""
    lum = rgb @ np.array([0.299, 0.587, 0.114])
    vis = lum[alpha > 0] if (alpha > 0).any() else lum.ravel()
    lo, hi = np.percentile(vis, 3), np.percentile(vis, 97)
    t = np.clip((lum - lo) / max(hi - lo, 1e-6), 0, 1)
    t = np.clip(0.5 + (t - 0.5) * contrast, 0, 1)
    c = np.array(RAMPS[ramp], float)
    lowhalf = t[..., None] < 0.5
    a = c[0] + (c[1] - c[0]) * (t[..., None] * 2)
    b = c[1] + (c[2] - c[1]) * (t[..., None] * 2 - 1)
    return np.where(lowhalf, a, b)

def _mt_authors():
    """Author of each Minetest Game texture, from its credits file (sections "Name (licence):" then "- `file`")."""
    who, out = None, {}
    for line in open(os.path.join(TP, MT, "CREDITS.md"), encoding="utf-8"):
        m = re.match(r"^([^-\s`].*?) \((CC[^)]*)\):\s*$", line.strip())
        if m:
            who = f"{m.group(1)} ({m.group(2)})"
            continue
        m = re.match(r"^- `([^`]+)`(.*)$", line.strip())
        if m and who:
            out[m.group(1)] = who + (m.group(2).replace(" -- ", "; ") if m.group(2) else "")
    return out

MT_AUTHORS = _mt_authors()
credits = ["# Texture credits", "",
           "Textures recoloured for Roshar from free texture packs, under their original licences (share-alike: these "
           "recoloured versions are under the same licence).", "",
           "| Block | Source | Author and licence |", "|---|---|---|"]
for name, (src, file, recolour, kind) in THIRD_PARTY.items():
    img = Image.open(os.path.join(TP, src, file + ".png")).convert("RGBA")
    img = img.crop((0, 0, img.width, img.width))                  # first frame of an animation strip
    arr = np.array(img)
    alpha = arr[..., 3:].astype(float)
    if "key" in recolour:      # cut away the darker share of the pixels: keeps only the bright specks
        lum = arr[..., :3].astype(float) @ np.array([0.299, 0.587, 0.114])
        alpha = np.where(lum[..., None] >= np.percentile(lum, recolour["key"] * 100), 255.0, 0.0)
        arr = arr.copy(); arr[..., 3] = alpha[..., 0]
    if "ramp" in recolour:
        rgb = _ramp(arr[..., :3].astype(float), alpha[..., 0], recolour["ramp"], recolour.get("contrast", 1.0))
    else:
        rgb = _hsv_adjust(arr[..., :3], **recolour)
    if (kind == "cube" or recolour.get("fill")) and alpha.min() < 255:
        # a full block needs every pixel: the gaps between the branches are filled between the ramp's shadow and
        # middle, so these read as the same family as the solid ones
        if "ramp" in recolour:
            under = np.array(RAMPS[recolour["ramp"]][0], float) * 0.55 + np.array(RAMPS[recolour["ramp"]][1], float) * 0.45
        else:
            under = rgb[alpha[..., 0] > 0].mean(0) * 0.5
        rgb = rgb * (alpha / 255) + under * (1 - alpha / 255)
        alpha = np.full_like(alpha, 255)
    out = np.concatenate([rgb, alpha], -1)
    Image.fromarray(out.astype(np.uint8), "RGBA").save(os.path.join(tex, name + ".png"))
    if src == MT:
        who = MT_AUTHORS.get(file + ".png") or next((w for pat, w in MT_AUTHORS.items() if "*" in pat
                                                     and fnmatch.fnmatch(file + ".png", pat)),
                                                    "Minetest Game contributors (CC BY-SA 3.0)")
        where = f"Minetest Game `{file}.png`"
    elif src == ACG:
        who = "ambientCG (CC0), downscaled to 16 px and recoloured" + (" (inverted)" if file.startswith("marble") else "")
        where = f"ambientCG `{file.capitalize()}` (https://ambientcg.com/view?id={file.capitalize()})"
    else:
        who = "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0)"
        where = f"Pixel Perfection CE `{file}.png`"
    credits.append(f"| `{NS}:{name}` | {where} | {who} |")
# crustspine (canon): its branch tips carry tiny green leaves, which pull in. The bare texture is the recoloured dead
# bush; the leafed one adds a green pixel or two at each tip (an opaque pixel with clear sky above it)
_cs = np.array(Image.open(os.path.join(tex, "crustspine.png")).convert("RGBA"))
Image.fromarray(_cs, "RGBA").save(os.path.join(tex, "crustspine_bare.png"))
_op = _cs[..., 3] > 0
_up = np.vstack([np.zeros((1, _op.shape[1]), bool), _op[:-1]])            # opaque straight above
_above3 = _up | np.roll(_up, 1, 1) | np.roll(_up, -1, 1)                    # ... or diagonally above
_tip = _op & ~_above3                                                       # branch ends only
_tip[11:] = False                                  # only the upper branches leaf
_leaf = _cs.copy()
for (y, x) in zip(*np.where(_tip)):
    _leaf[y, x, :3] = (96, 142, 70) if (x + y) % 2 else (128, 170, 88)
    if y > 0:
        _leaf[y - 1, x] = (80, 124, 60, 255)
Image.fromarray(_leaf, "RGBA").save(os.path.join(tex, "crustspine.png"))
credits.append(f"| `{NS}:crustspine` (bare and leafed) | Pixel Perfection CE `dead_bush.png`, green tips added | XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# cremlings: vanilla's endermite box layout (the renderer uses its model), Pixel Perfection CE's endermite skin
# gradient-mapped onto the cremling ramp
_cr = np.array(Image.open(os.path.join(TP, PPCE, "entity", "endermite.png")).convert("RGBA"))
_cr_rgb = _ramp(_cr[..., :3].astype(float), _cr[..., 3].astype(float), "cremling", 1.1)
os.makedirs(os.path.join(ASSETS, "textures", "entity"), exist_ok=True)
Image.fromarray(np.concatenate([_cr_rgb, _cr[..., 3:].astype(float)], -1).astype(np.uint8), "RGBA").save(
    os.path.join(ASSETS, "textures", "entity", "cremling.png"))
credits.append(f"| `{NS}:cremling` (entity) | Pixel Perfection CE `entity/endermite.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# lurgs (client/LurgModel, 32x32): Pixel Perfection CE's slime block tiled, its pixels shuffled, gradient-mapped to slick brown-green,
# the back (body top, u 6-11 v 0-6) greener, the belly paler, the eye bumps (u 0-4, v 16-18) near-black with a glint
_lg = np.array(Image.open(os.path.join(TP, PPCE, "slime_block.png")).convert("RGBA"))
_lg = np.tile(_lg, (2, 2, 1))
_lg = np.random.default_rng(7).permutation(_lg.reshape(-1, 4)).reshape(_lg.shape)   # its swirl would read as a pattern
_lg_rgb = _ramp(_lg[..., :3].astype(float), np.full(_lg.shape[:2], 255.0), "lurg", 1.2)
_lg_rgb[0:6, 6:11] = _lg_rgb[0:6, 6:11] * np.array([0.85, 1.08, 0.8])
_lg_rgb[0:6, 11:16] = _lg_rgb[0:6, 11:16] * 0.6 + np.array([150, 140, 100]) * 0.4
_lg_rgb[16:18, 0:4] = (22, 20, 16)
_lg_rgb[16, 1] = (180, 176, 140)
Image.fromarray(np.concatenate([np.clip(_lg_rgb, 0, 255), np.full(_lg.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "lurg.png"))
credits.append(f"| `{NS}:lurg` (entity) | Pixel Perfection CE `slime_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# Marat discs (client/MaratDiscModel, 32x32): Pixel Perfection CE's horn coral block, pixels shuffled, ramped to a dusty
# ochre shell; the top plates (v 0-24 tops) a little lighter in rings, the claws and legs darker
_md = np.array(Image.open(os.path.join(TP, PPCE, "horn_coral_block.png")).convert("RGBA"))
_md = np.tile(_md, (2, 2, 1))[:32, :32]
_md = np.random.default_rng(11).permutation(_md.reshape(-1, 4)).reshape(_md.shape)
_md_rgb = _ramp(_md[..., :3].astype(float), np.full(_md.shape[:2], 255.0), "marat_disc", 1.2)
_md_rgb[18:24, 0:20] = _md_rgb[18:24, 0:20] * 1.12          # the dome, sun-bleached
_md_rgb[24:28, 20:32] = _md_rgb[24:28, 20:32] * 0.55        # claws and legs
Image.fromarray(np.concatenate([np.clip(_md_rgb, 0, 255), np.full(_md.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "marat_disc.png"))
credits.append(f"| `{NS}:marat_disc` (entity) | Pixel Perfection CE `horn_coral_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# whitespines (client/WhitespineModel, 128x64): Pixel Perfection CE's basalt top, pixels shuffled, ramped to a grey-brown
# hide; the carapace (v 25-43) darker and plated, the spines, tusks and mandibles (u 86-96 v 0-5, u 56-78 v 13-20) stark white
_ws = np.array(Image.open(os.path.join(TP, PPCE, "basalt_top.png")).convert("RGBA"))
_ws = np.tile(_ws, (4, 8, 1))[:64, :128]
_ws = np.random.default_rng(19).permutation(_ws.reshape(-1, 4)).reshape(_ws.shape)
_ws_rgb = _ramp(_ws[..., :3].astype(float), np.full(_ws.shape[:2], 255.0), "whitespine", 1.1)
_ws_rgb[25:43, 0:56] = _ws_rgb[25:43, 0:56] * 0.7
for _v in range(25, 43):
    for _u in range(0, 56):
        if _u % 6 == 0 or (_v - 25) % 5 == 0:
            _ws_rgb[_v, _u] = _ws_rgb[_v, _u] * 0.6
_ws_rgb[0:5, 86:96] = _ws_rgb[0:5, 86:96] * 0.15 + np.array([236, 232, 220]) * 0.85
_ws_rgb[13:20, 56:78] = _ws_rgb[13:20, 56:78] * 0.4 + np.array([220, 214, 196]) * 0.6
_ws_rgb[7:9, 58:60] = _ws_rgb[7:9, 64:66] = (12, 10, 8)                                    # tiny recessed eyes
Image.fromarray(np.concatenate([np.clip(_ws_rgb, 0, 255), np.full(_ws.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "whitespine.png"))
credits.append(f"| `{NS}:whitespine` (entity) | Pixel Perfection CE `basalt_top.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# Purelake fish (client/PurelakeFishModel, 32x16): Pixel Perfection CE's horn coral block, pixels shuffled, one ramp a
# colour; a paler belly band, darker fins and tail, black eyes
_pf = np.array(Image.open(os.path.join(TP, PPCE, "horn_coral_block.png")).convert("RGBA"))
_pf = np.tile(_pf, (2, 2, 1))[:16, :32]
_pf = np.random.default_rng(23).permutation(_pf.reshape(-1, 4)).reshape(_pf.shape)
for _v in range(6):
    _pf_rgb = _ramp(_pf[..., :3].astype(float), np.full(_pf.shape[:2], 255.0), f"purelake_fish_{_v}", 1.1)
    _pf_rgb[6:9, 0:16] = _pf_rgb[6:9, 0:16] * 0.6 + np.array([236, 230, 214]) * 0.4    # belly
    _pf_rgb[0:16, 16:32] = _pf_rgb[0:16, 16:32] * 0.75                                  # fins
    _pf_rgb[9:16, 0:8] = _pf_rgb[9:16, 0:8] * 0.75                                      # tail
    _pf_rgb[7, 6] = _pf_rgb[7, 14] = (8, 8, 10)                                        # eyes (sides of the head)
    Image.fromarray(np.concatenate([np.clip(_pf_rgb, 0, 255), np.full(_pf.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                    "RGBA").save(os.path.join(ASSETS, "textures", "entity", f"purelake_fish_{_v}.png"))
credits.append(f"| `{NS}:purelake_fish` (entity, 4 colours, kolgril, stumpy cort) | Pixel Perfection CE `horn_coral_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# sarpenthyn (client/SarpenthynModel, 64x32): Pixel Perfection CE's slime block, pixels shuffled, ramped to mottled
# purple-grey flesh; bulging pale eyes with dark pupils, tentacles paler underneath in bands
_sp = np.array(Image.open(os.path.join(TP, PPCE, "slime_block.png")).convert("RGBA"))
_sp = np.tile(_sp, (4, 2, 1))[:32, :64]
_sp = np.random.default_rng(29).permutation(_sp.reshape(-1, 4)).reshape(_sp.shape)
_sp_rgb = _ramp(_sp[..., :3].astype(float), np.full(_sp.shape[:2], 255.0), "sarpenthyn", 1.2)
_sp_rgb[0:4, 28:36] = np.array([226, 214, 180])                                         # eye domes
_sp_rgb[2:4, 30:32] = _sp_rgb[2:4, 33:35] = (14, 10, 12)                                # pupils
_sp_rgb[14:30, 0:16][::2] = _sp_rgb[14:30, 0:16][::2] * 0.7 + np.array([200, 170, 160]) * 0.3   # tentacle bands
Image.fromarray(np.concatenate([np.clip(_sp_rgb, 0, 255), np.full(_sp.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "sarpenthyn.png"))
credits.append(f"| `{NS}:sarpenthyn` (entity) | Pixel Perfection CE `slime_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# rats (client/RatModel, 32x32): Pixel Perfection CE's dark oak log, shuffled, softened, ramped to grey-brown fur; the
# tail (v 15-23) bare and pinkish, ears pink inside, black eyes
_rt = np.array(Image.open(os.path.join(TP, PPCE, "dark_oak_log.png")).convert("RGBA"))
_rt = np.tile(_rt, (2, 2, 1))[:32, :32]
_rt = np.random.default_rng(47).permutation(_rt.reshape(-1, 4)).reshape(_rt.shape)
_rt_l = np.array(Image.fromarray(_rt[..., :3]).filter(ImageFilter.BoxBlur(1))).astype(float)
_rt_rgb = _ramp(_rt_l, np.full(_rt.shape[:2], 255.0), "rat", 1.0)
_rt_rgb[15:24, 0:16] = _rt_rgb[15:24, 0:16] * 0.3 + np.array([186, 140, 136]) * 0.7      # tail
_rt_rgb[9:11, 14:18] = (196, 150, 150)                                                  # ears
_rt_rgb[10, 1] = _rt_rgb[10, 4] = (8, 8, 8)                                             # eyes
Image.fromarray(np.concatenate([np.clip(_rt_rgb, 0, 255), np.full(_rt.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "rat.png"))
credits.append(f"| `{NS}:rat` (entity) | Pixel Perfection CE `dark_oak_log.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# gumfrem (client/GumfremModel, 64x64): Pixel Perfection CE's horn coral block, softened, ramped to olive-tan plates;
# the plates (v 20-36) with darker seams, the head and legs darker, small black eyes
_gf = np.array(Image.open(os.path.join(TP, PPCE, "horn_coral_block.png")).convert("RGBA"))
_gf = np.tile(_gf, (4, 4, 1))[:64, :64]
_gf = np.random.default_rng(43).permutation(_gf.reshape(-1, 4)).reshape(_gf.shape)
_gf_l = np.array(Image.fromarray(_gf[..., :3]).filter(ImageFilter.BoxBlur(1))).astype(float)
_gf_rgb = _ramp(_gf_l, np.full(_gf.shape[:2], 255.0), "gumfrem", 0.9)
_gf_rgb[20:36, :][::4] = _gf_rgb[20:36, :][::4] * 0.6                                   # plate seams
_gf_rgb[28:42, 32:54] = _gf_rgb[28:42, 32:54] * 0.8                                     # head
_gf_rgb[36:42, 0:20] = _gf_rgb[36:42, 0:20] * 0.65                                      # feelers, legs
_gf_rgb[33, 35] = _gf_rgb[33, 42] = (10, 10, 8)                                         # eyes
Image.fromarray(np.concatenate([np.clip(_gf_rgb, 0, 255), np.full(_gf.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "gumfrem.png"))
credits.append(f"| `{NS}:gumfrem` (entity) | Pixel Perfection CE `horn_coral_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# larkins (client/LarkinModel, 32x32): Pixel Perfection CE's tube coral block, pixels shuffled, softened, ramped to a
# dark violet-grey shell; wings (v 12-22) pale and half-clear, eyes solid silver (canon)
_lk = np.array(Image.open(os.path.join(TP, PPCE, "tube_coral_block.png")).convert("RGBA"))
_lk = np.tile(_lk, (2, 2, 1))[:32, :32]
_lk = np.random.default_rng(41).permutation(_lk.reshape(-1, 4)).reshape(_lk.shape)
_lk_l = np.array(Image.fromarray(_lk[..., :3]).filter(ImageFilter.BoxBlur(1))).astype(float)
_lk_rgb = _ramp(_lk_l, np.full(_lk.shape[:2], 255.0), "larkin", 0.9)
_lk_a = np.full(_lk.shape[:2] + (1,), 255.0)
_lk_rgb[12:22, 0:16] = _lk_rgb[12:22, 0:16] * 0.3 + np.array([210, 214, 226]) * 0.7      # wings
_lk_a[12:22, 0:16] = 150
_lk_rgb[4:6, 20:24] = (214, 220, 228)                                                    # silver eyes
_lk_rgb[4:6, 14:20] = _lk_rgb[4:6, 14:20] * 0.8                                          # snout
Image.fromarray(np.concatenate([np.clip(_lk_rgb, 0, 255), _lk_a], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "larkin.png"))
credits.append(f"| `{NS}:larkin` (entity) | Pixel Perfection CE `tube_coral_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# santhids (client/SanthidModel, 128x128): Pixel Perfection CE's basalt top, pixels shuffled, ramped to the knotted
# grey-blue body; the shell and crown (v 30-82) darker and gnarled with weed-green flecks and small pale crystals, the
# crystals bright, the eyes dark in paler folds, the tendrils (v 96 on) blue
_sa = np.array(Image.open(os.path.join(TP, PPCE, "basalt_top.png")).convert("RGBA"))
_sa = np.tile(_sa, (8, 8, 1))[:128, :128]
_sa = np.random.default_rng(31).permutation(_sa.reshape(-1, 4)).reshape(_sa.shape)
# softened (a 3x3 box blur) so the hide reads as folds, not speckle
_sa_l = np.array(Image.fromarray(_sa[..., :3]).filter(ImageFilter.BoxBlur(1))).astype(float)
_sa_rgb = _ramp(_sa_l, np.full(_sa.shape[:2], 255.0), "santhid", 0.8)
_sa_t = _ramp(_sa_l, np.full(_sa.shape[:2], 255.0), "santhid_tendril", 0.8)
_sa_s = _ramp(_sa_l, np.full(_sa.shape[:2], 255.0), "santhid_shell", 0.9)
_sa_rgb[96:128, 0:16] = _sa_t[96:128, 0:16]
_sa_rgb[30:82, 0:96] = _sa_s[30:82, 0:96]
_rng = np.random.default_rng(37)
_weed = np.array(Image.fromarray((_rng.random((52, 96)) < 0.18).astype(np.uint8) * 255).filter(ImageFilter.MaxFilter(3))) > 0
_weed &= _rng.random((52, 96)) < 0.5
_sa_rgb[30:82, 0:96][_weed] = _sa_rgb[30:82, 0:96][_weed] * 0.45 + np.array([84, 120, 64]) * 0.55
_xt = _rng.random((52, 96)) < 0.015
_sa_rgb[30:82, 0:96][_xt] = (200, 224, 236)
_sa_rgb[60:66, 70:80] = (190, 226, 240)                                                # crystals
_sa_rgb[82:88, 40:50] = (150, 150, 140)                                                # eye folds
_sa_rgb[85:87, 43:45] = _sa_rgb[85:87, 46:48] = (10, 12, 16)                           # eyes
Image.fromarray(np.concatenate([np.clip(_sa_rgb, 0, 255), np.full(_sa.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "santhid.png"))
credits.append(f"| `{NS}:santhid` (entity) | Pixel Perfection CE `basalt_top.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# minks (client/MinkModel, 32x32): Pixel Perfection CE's dark oak log, pixels shuffled, ramped to dark brown fur;
# the belly (body bottom, u 11-14 v 0-3 area) and chin paler, the tail darker, black eyes
_mk = np.array(Image.open(os.path.join(TP, PPCE, "dark_oak_log.png")).convert("RGBA"))
_mk = np.tile(_mk, (2, 2, 1))[:32, :32]
_mk = np.random.default_rng(17).permutation(_mk.reshape(-1, 4)).reshape(_mk.shape)
_mk_rgb = _ramp(_mk[..., :3].astype(float), np.full(_mk.shape[:2], 255.0), "mink", 1.1)
_mk_rgb[0:8, 11:14] = _mk_rgb[0:8, 11:14] * 0.6 + np.array([200, 176, 140]) * 0.4       # belly
_mk_rgb[17:25, 0:16] = _mk_rgb[17:25, 0:16] * 0.7                                         # tail
_mk_rgb[14, 3] = _mk_rgb[14, 5] = (10, 8, 6)                                              # eyes
Image.fromarray(np.concatenate([np.clip(_mk_rgb, 0, 255), np.full(_mk.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "mink.png"))
credits.append(f"| `{NS}:mink` (entity) | Pixel Perfection CE `dark_oak_log.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# prickleshells (client/PrickleshellModel, 64x64), drawn here: an olive-brown dome with dark seams between its
# scutes, a paler rim, bone-white spines darkening to the base, a grey-brown head and legs
_pk_rnd = np.random.default_rng(9400)
_pk = np.zeros((64, 64, 4), np.uint8)
def _pk_fill(u0, v0, u1, v1, col, seam=None):
    for v in range(v0, v1):
        for u in range(u0, u1):
            k = 0.88 + 0.24 * _pk_rnd.random()
            c = [min(255, int(x * k)) for x in col]
            if seam and ((u - u0) % seam[0] == 0 or (v - v0) % seam[1] == 0):
                c = [int(x * 0.6) for x in c]
            _pk[v, u] = (*c, 255)
_pk_fill(0, 0, 36, 13, (98, 90, 62), seam=(4, 3))      # the dome
_pk_fill(0, 13, 44, 26, (136, 124, 92))               # the rim
for _v in range(0, 4):                                # spines: pale tips (top rows) to a darker base
    for _u in range(40, 44):
        _t = 1 - _v / 4
        _pk[_v, _u] = (int(150 + 90 * _t), int(140 + 90 * _t), int(110 + 90 * _t), 255)
_pk_fill(0, 32, 28, 41, (90, 82, 58), seam=(3, 3))    # the crown
_pk_fill(44, 0, 56, 5, (110, 98, 84))                 # the head
_pk[2, 45] = _pk[2, 47] = (14, 12, 10, 255)           # eyes
_pk_fill(0, 26, 8, 28, (96, 86, 72))                  # legs
Image.fromarray(_pk, "RGBA").save(os.path.join(ASSETS, "textures", "entity", "prickleshell.png"))
credits.append(f"| `{NS}:prickleshell` (entity) | drawn by tools/export_mod_data.py | this project |")
# kurls (client/KurlModel, 64x64): Pixel Perfection CE's tube coral block, pixels shuffled, ramped to a weathered
# slate-and-ochre shell; the dome and crown get darker seams between plates (a tortoise's scutes), the rim is paler,
# head, pincers and legs a darker reddish brown
_ku = np.array(Image.open(os.path.join(TP, PPCE, "tube_coral_block.png")).convert("RGBA"))
_ku = np.tile(_ku, (4, 4, 1))[:64, :64]
_ku = np.random.default_rng(13).permutation(_ku.reshape(-1, 4)).reshape(_ku.shape)
_ku_rgb = _ramp(_ku[..., :3].astype(float), np.full(_ku.shape[:2], 255.0), "kurl", 1.15)
_ku_rgb[20:37, 0:60] = _ku_rgb[20:37, 0:60] * 0.85 + np.array([180, 160, 120]) * 0.15      # the rim
for _v0, _v1, _u0, _u1 in ((0, 19, 0, 52), (38, 49, 0, 36)):                                 # dome and crown
    for _v in range(_v0, _v1):
        for _u in range(_u0, _u1):
            if (_u - _u0) % 5 == 0 or (_v - _v0) % 4 == 0:
                _ku_rgb[_v, _u] = _ku_rgb[_v, _u] * 0.6
_ku_rgb[38:53, 36:64] = _ku_rgb[38:53, 36:64] * np.array([0.75, 0.6, 0.5])                 # head and pincers
_ku_rgb[50:52, 0:12] = _ku_rgb[50:52, 0:12] * np.array([0.7, 0.58, 0.5])                   # legs
_ku_rgb[39:41, 37:39] = (16, 14, 12)                                                         # eyes
_ku_rgb[39:41, 41:43] = (16, 14, 12)
Image.fromarray(np.concatenate([np.clip(_ku_rgb, 0, 255), np.full(_ku.shape[:2] + (1,), 255.0)], -1).astype(np.uint8),
                "RGBA").save(os.path.join(ASSETS, "textures", "entity", "kurl.png"))
credits.append(f"| `{NS}:kurl` (entity) | Pixel Perfection CE `tube_coral_block.png` | "
               "XSSheep and the Pixel Perfection CE contributors (CC BY-SA 4.0) |")
# leaves that fold in for a highstorm (block/StormFoldingLeavesBlock)
FOLDING = ("jella_leaves_gold", "jella_leaves_rose", "hingetree_fronds", "stumpweight_leaves", "scalespray_fronds", "markel_leaves")
# ------------------------------------------------------------------ Rosharan foliage (block/FoliageBlock)
# Aaron 2026-12-21: standard leaves aren't viable on Roshar and a recoloured leaf cube reads as a cheap copy of
# vanilla. So no tree here grows a cube of leaves: each grows one of three storm-proof forms, each with its own model
# and its own texture drawn here from the species' colour ramp (docs/plans/roshar-regions/foliage.md):
#   frond:   a few stiff, ribbed blades out of a stony knob (they snap shut round the knob when they fold)
#   pad:     flat plates in tiers with a shell rim and growth rings, like bracket fungus (they fold into a dome)
#   tendril: a tuft of thin banded stalks with bulbed tips, like tube worms (nothing bumps into them); jella's long
#            thin retracting leaves (canon, Coppermind) pull down into stubs
#   banner:  stumpweight's long leaves in ladder rows on one side only (canon, TWoK 37), hanging against the trunk
#            when folded
# Canon check 2026-12-21: markel's branch-end shells that open and close (sketchbook art) fit the pads.
FOLIAGE = {
    "gnarlroot_fronds": "frond", "frondtree_fronds": "frond", "scalespray_fronds": "frond", "dendrolith_fronds": "frond",
    "hingetree_fronds": "frond", "stormbent_leaves": "frond",
    "markel_leaves": "pad", "lakefruit_leaves": "pad", "sinkwood_leaves": "pad", "breachtree_leaves": "pad",
    "stumpweight_leaves": "banner", "jella_leaves_gold": "tendril", "jella_leaves_rose": "tendril",
    "mastwood_needles": "tendril", "thistle_leaves": "tendril", "valaplume_leaves": "tendril", "dropdead_leaves": "tendril",
    "vivim_leaves": "tendril",
}
assert set(FOLIAGE) == {n for n, v in THIRD_PARTY.items() if v[3] == "leaves"}, "every leaves block needs a foliage form"
_STALK = np.array((92, 90, 84), float)          # the stony knob and stalks: a grey with the species' shadow mixed in
def _fol_colour(ramp, t, stone=0.0):
    c = np.array(RAMPS[ramp], float)
    t = min(1.0, max(0.0, t))
    col = c[0] + (c[1] - c[0]) * t * 2 if t < 0.5 else c[1] + (c[2] - c[1]) * (t * 2 - 1)
    return col * (1 - stone) + (_STALK * 0.6 + c[0] * 0.4) * stone
def _fol_draw(form, ramp, seed):
    """One 16x16 texture. frond: a blade, tip up, stalk in the bottom rows. pad: rows 0-11 the plate's top (growth
    rings fanning out from the stalk at the bottom middle), rows 12-13 its rim, 14-15 its underside. tendril: eight
    two-pixel stalks side by side, ringed, each with a pale bulb on top."""
    rnd = np.random.default_rng(seed)
    im = np.zeros((16, 16, 4), np.uint8)
    put = lambda x, y, col, a=255: im.__setitem__((y, x), (*np.clip(col, 0, 255).astype(int), a))
    if form in ("frond", "banner"):
        for y in range(16):
            v = y / 15                                    # 0 at the tip, 1 at the base
            half = 0.4 + 3.9 * math.sin(math.pi * min(1.0, v / 0.82)) ** 0.7 if v < 0.82 else 1.0
            for x in range(16):
                dx = abs(x - 7.5)
                if dx > half:
                    continue
                seg = (y + int(dx * 0.7)) % 3             # leaflets: veins sweeping up from the rib
                if seg == 0 and dx > half - 1.2 and dx > 1.5:
                    continue                              # notches between leaflets
                if v >= 0.82:
                    put(x, y, _fol_colour(ramp, 0.35 + 0.2 * (dx < 0.6), stone=0.8))
                    continue
                t = 0.62 - 0.38 * dx / max(half, 1) + (0.28 if dx < 0.6 else 0) - (0.16 if seg == 0 else 0)
                t += 0.18 * (1 - v) * (dx < 2) + rnd.normal(0, 0.03)
                put(x, y, _fol_colour(ramp, t))
    elif form == "pad":
        for y in range(12):
            for x in range(16):
                r = ((x - 7.5) ** 2 + ((y - 13) * 1.15) ** 2) ** 0.5
                band = int(r) % 3
                t = 0.42 + 0.22 * (band == 0) - 0.1 * (band == 2) + 0.25 * (r > 11.5) + rnd.normal(0, 0.03)
                put(x, y, _fol_colour(ramp, t, stone=0.15 if r > 11.5 else 0.0))
        for x in range(16):
            put(x, 12, _fol_colour(ramp, 0.9 + rnd.normal(0, 0.03), stone=0.25))
            put(x, 13, _fol_colour(ramp, 0.55 + rnd.normal(0, 0.04), stone=0.35))
            put(x, 14, _fol_colour(ramp, 0.2, stone=0.5))
            put(x, 15, _fol_colour(ramp, 0.08 + 0.1 * (x % 3 == 0), stone=0.6))
    else:
        for k in range(8):
            top = int(rnd.integers(0, 4))
            for y in range(top, 16):
                for i in range(2):
                    x = 2 * k + i
                    if y < top + 3:                       # the bulb, palest on its lit side
                        put(x, y, _fol_colour(ramp, 0.9 + 0.1 * (i == 0) - 0.1 * (y == top + 2)))
                    else:
                        ring = (y - top) % 3 == 0
                        t = 0.5 - 0.22 * ring + 0.1 * (i == 0) - 0.2 * (y - top) / 16
                        put(x, y, _fol_colour(ramp, t, stone=0.45 * y / 15))
    return im
def _fol_folded(form, im):
    """The folded look: darker, the rim and knob greyer (drawn in against the bark)."""
    out = im.copy()
    out[..., :3] = (im[..., :3].astype(float) * 0.72 + _STALK * 0.12).astype(np.uint8)
    return out
for _i, (name, form) in enumerate(sorted(FOLIAGE.items())):
    _im = _fol_draw(form, THIRD_PARTY[name][2]["ramp"], 9100 + _i)
    Image.fromarray(_im, "RGBA").save(os.path.join(tex, name + ".png"))
    if name in FOLDING:
        Image.fromarray(_fol_folded(form, _im), "RGBA").save(os.path.join(tex, name + "_folded.png"))
# ------------------------------------------------------------------ small plants redrawn (pass 29)
# Same reason as the foliage: these grew from recoloured vanilla silhouettes (fern, lily of the valley, oxeye daisy,
# grass), which read as vanilla plants dyed. Each is redrawn here as its own shape, from canon where canon describes it:
#   knobweed:   thin rigid stalks, knobbed, topped with delicate fronds that pull into the stem (TWoK 23)
#   blackbane:  narrow dark leaves whose points split in three, a trefoil prong (TWoK 2, 11)
#   frillbloom: ruffled frills on short stalks (ours: the frills fold shut, block/RetractingPlantBlock)
#   winterwort: a low rosette of thick pale spoon leaves round a bead spike (ours)
#   goldgrass:  curved gold blades out of a dark burrow mouth, ready to pull in (Rosharan grass, ours for Iri)
#   bellbloom:  a grey stalk hung with pale shell-like bells (ours)
def _plant_canvas():
    return np.zeros((16, 16, 4), np.uint8)
def _pp(im, ramp, x, y, t):
    x, y = int(round(x)), int(round(y))
    if 0 <= x < 16 and 0 <= y < 16:
        im[y, x] = (*np.clip(_fol_colour(ramp, t), 0, 255).astype(int), 255)
def _line(im, ramp, x0, y0, x1, y1, t0, t1=None):
    n = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
    for i in range(n + 1):
        f = i / n
        _pp(im, ramp, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t0 if t1 is None else t0 + (t1 - t0) * f)
def _draw_knobweed(r):
    im = _plant_canvas()
    for x, top in ((4, 3), (7, 1), (10, 4), (12, 6)):
        _line(im, r, x, 15, x, top + 2, 0.3, 0.5)
        for ky in range(top + 5, 15, 4):                        # knobs along the stalk
            _pp(im, r, x - 1, ky, 0.25); _pp(im, r, x + 1, ky, 0.35)
        for dx, dy in ((-2, -2), (-1, -2), (0, -2), (1, -2), (2, -2), (-2, -1), (2, -1)):   # the frond fan
            _line(im, r, x, top + 2, x + dx, top + 2 + dy, 0.75, 0.95)
    return im
def _draw_blackbane(r):
    im = _plant_canvas()
    for bx, tx, ty in ((7, 3, 2), (8, 8, 0), (8, 12, 3), (7, 5, 6)):
        _line(im, r, bx, 15, tx, ty + 2, 0.25, 0.6)
        _line(im, r, bx + 1, 15, tx + 1, ty + 2, 0.15, 0.4)
        for dx in (-1, 0, 1):                                    # the trefoil prong
            _line(im, r, tx + 0.5, ty + 2, tx + 0.5 + dx * 1.5, ty + (0 if dx == 0 else 1), 0.7)
    return im
def _draw_frillbloom(r):
    im = _plant_canvas()
    for cx, cy, w in ((5, 6, 4), (11, 8, 3)):
        _line(im, r, cx, 15, cx, cy + 2, 0.2, 0.35)
        for dx in range(-w, w + 1):
            wave = (dx % 2)
            top = cy - 1 - int(1.5 * (1 - abs(dx) / (w + 1))) - wave
            for y in range(top, cy + 2):
                _pp(im, r, cx + dx, y, 0.95 - 0.5 * (y - top) / 3 - 0.25 * wave)
    return im
def _draw_winterwort(r):
    im = _plant_canvas()
    for x0, x1 in ((1, 6), (10, 15), (3, 7), (9, 13)):
        y = 14 if x0 in (1, 10) else 12
        for x in range(x0, x1 + 1):
            _pp(im, r, x, y, 0.5); _pp(im, r, x, y + 1, 0.3)
            if x in (x0, x1) or (x0 + x1) // 2 == x:
                _pp(im, r, x, y - 1, 0.85)
    _line(im, r, 8, 15, 8, 5, 0.4, 0.6)
    for y in range(5, 12, 2):
        _pp(im, r, 7, y, 0.95); _pp(im, r, 9, y + 1, 0.9)
    return im
def _draw_goldgrass(r):
    im = _plant_canvas()
    for x in range(5, 11):
        _pp(im, r, x, 15, 0.0)
    for bx, tx, ty in ((6, 1, 4), (7, 4, 1), (8, 9, 0), (9, 13, 3), (7, 2, 8), (9, 14, 7), (8, 7, 3)):
        mx = (bx + tx) / 2 + (1 if tx > bx else -1)
        _line(im, r, bx, 14, mx, (14 + ty) / 2, 0.35, 0.6)
        _line(im, r, mx, (14 + ty) / 2, tx, ty, 0.6, 0.95)
    return im
def _draw_leetail(r):
    """Leetail: plumed blades from a tight base, every one bowed the same way and streaming out to one side (the lee)."""
    im = _plant_canvas()
    for x in range(6, 10):
        _pp(im, r, x, 15, 0.0)
    for bx, h, lean in ((7, 9, 6), (8, 12, 7), (9, 7, 5), (7, 13, 6), (8, 10, 7)):
        tx, ty = max(0, bx - lean), 15 - h
        mx, my = bx - lean * 0.3, 15 - h * 0.7
        _line(im, r, bx, 14, mx, my, 0.3, 0.55)
        _line(im, r, mx, my, tx, ty, 0.55, 0.85)
        for k in range(3):                                   # the plume at the tip
            _pp(im, r, tx + k, ty + (k % 2), 0.95 - 0.1 * k)
    return im
def _draw_nookwort(r):
    """Nookwort: a low rosette of thick, blunt leaves fanned out flat from a dark heart."""
    im = _plant_canvas()
    for x0, x1, top in ((7, 2, 11), (8, 13, 11), (7, 4, 9), (8, 11, 9), (7, 7, 8), (8, 8, 8)):
        _line(im, r, x0, 15, x1, top, 0.25, 0.85)
        _line(im, r, x0, 14, x1, top + 1, 0.2, 0.6)
    for x in range(6, 10):
        _pp(im, r, x, 15, 0.05)
    return im
def _draw_fulgurite(r):
    """Fulgurite: a hollow glass tube rising crooked from the ground and forking, dark rims, pale glassy sides."""
    im = _plant_canvas()
    rng = np.random.default_rng(4242)
    def branch(x, y, dx, n, t0):
        for k in range(n):
            x += dx + rng.uniform(-0.6, 0.6)
            y -= 1
            if y < 1:
                return
            _pp(im, r, x - 1, y, 0.2)
            _pp(im, r, x, y, t0 + 0.5 * (k / n))
            _pp(im, r, x + 1, y, 0.35)
            if k == n // 2 and rng.random() < 0.8:
                branch(x, y, -dx * 1.5 or 0.6, n - k - 1, t0 + 0.2)
    branch(7.5, 16, 0.15, 13, 0.55)
    branch(10.5, 16, 0.4, 7, 0.5)
    for x in range(5, 12):
        _pp(im, r, x, 15, 0.1)
    return im
def _draw_stormlichen(r):
    """Stormlichen: round rosettes of crust, dark in the middle and bright at the rim, overlapping, with bare gaps."""
    im = _plant_canvas()
    rng = np.random.default_rng(1729)
    for _ in range(9):
        cx, cy, rad = rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(2.0, 4.2)
        for y in range(16):
            for x in range(16):
                dx = min(abs(x - cx), 16 - abs(x - cx)); dy = min(abs(y - cy), 16 - abs(y - cy))   # tiles seamlessly
                d = (dx * dx + dy * dy) ** 0.5 / rad
                if d <= 1.0 and rng.random() < 0.92:
                    _pp(im, r, x, y, 0.15 + 0.8 * d)
    return im
def _draw_mistcup(r):
    """Mistcup: three squat stalks of stony skin, each opening into a wide cup with water bright in its mouth."""
    im = _plant_canvas()
    for bx, top, w in ((4, 8, 2), (9, 5, 3), (12, 10, 2)):
        _line(im, r, bx, 15, bx, top + 2, 0.2, 0.35)
        _line(im, r, bx + 1, 15, bx + 1, top + 2, 0.15, 0.3)
        for dy in range(3):                                       # the cup flares out to its rim
            for dx in range(-w + (2 - dy) // 2, w + 2 - (2 - dy) // 2):
                _pp(im, r, bx + dx, top + dy, 0.75 if dy == 0 else 0.5)
        for dx in range(-w + 1, w + 1):                           # water in the mouth
            x = int(round(bx + dx))
            if 0 <= x < 16:
                im[top, x] = (150, 200, 230, 255)
    return im
def _draw_rimeknot(r):
    """Rimeknot: a low knot of thick overlapping leaves pulled in tight, frosted pale at the tips."""
    im = _plant_canvas()
    for cx, cy, rad in ((8, 12, 4.2), (5, 13, 2.6), (11, 13, 2.8)):
        for y in range(16):
            for x in range(16):
                d = ((x - cx) ** 2 + ((y - cy) * 1.5) ** 2) ** 0.5 / rad
                if d <= 1.0 and y <= 15:
                    _pp(im, r, x, y, 0.25 + 0.55 * (1 - d))
    for x, y in ((6, 9), (8, 8), (10, 9), (4, 11), (12, 11), (7, 10), (9, 10)):   # rime on the leaf tips
        im[y, x] = (226, 230, 240, 255)
    return im
def _draw_rustcup(r):
    """Rustcup: thick leaves splayed in a cup from one stubby base, dark at the heart, pale at the curled tips."""
    im = _plant_canvas()
    for y in range(12, 16):                                   # stubby base
        for x in range(7, 10):
            _pp(im, r, x, y, 0.25 + 0.1 * (x == 8))
    for tx, ty in ((1, 7), (4, 4), (8, 3), (12, 4), (15, 7)):  # leaf tips, fanned out from the base
        for i in range(11):
            t = i / 10
            x = 8 + (tx - 8) * t; y = 12 + (ty - 12) * t ** 0.8
            w = 1 if 0.2 < t < 0.85 else 0
            for d in range(-w, w + 1):
                _pp(im, r, int(round(x + d)), int(round(y)), 0.18 + 0.75 * t - 0.1 * (d < 0))
    return im
def _draw_barnaclebud(r):
    """Barnaclebud: a clump of small ribbed cones, pale shell with a dark slit at each lid, a fringe of fronds on one."""
    im = _plant_canvas()
    for cx, base, h, w in ((2, 15, 4, 1), (6, 15, 8, 2), (11, 15, 6, 2), (14, 15, 3, 1)):
        for y in range(base - h, base + 1):
            t = (base - y) / h                       # 0 at the foot, 1 at the lid
            half = max(1, round(w * (1 - 0.55 * t)))
            for x in range(cx - half, cx + half + 1):
                rib = (x - cx) % 2 == 0
                _pp(im, r, x, y, 0.45 + 0.4 * t - 0.15 * rib - 0.1 * (x < cx))
        _pp(im, r, cx, base - h, 0.02)               # the shut lid's dark slit
    for x, y in ((5, 6), (6, 5), (7, 6), (4, 6), (8, 6), (11, 8), (10, 8), (12, 8)):   # the tallest cone's fronds, half out
        _pp(im, r, x, y, 0.95)
    return im
def _draw_boltcress(r):
    """Boltcress: strap leaves fanned low from a dark crown at the left, all combed rightwards (downwind), lying almost
    flat; pale tips."""
    im = _plant_canvas()
    for i, (tip_x, tip_y) in enumerate(((15, 14), (14, 12), (13, 10), (15, 13), (12, 11))):
        bx, by = 2, 15
        n = tip_x - bx
        for t in range(n + 1):
            f = t / n
            x = bx + t; y = round(by + (tip_y - by) * f)
            _pp(im, r, x, y, 0.3 + 0.55 * f - 0.1 * (i % 2))
    for x in (1, 2, 3):
        _pp(im, r, x, 15, 0.05)
    return im
def _draw_cremwort(r):
    """Cremwort: a squat knob crusted over with pale crem, lumpy at the edges where the crust has built up, three dark
    green slits open on top where the leaves still breathe."""
    im = _plant_canvas()
    for y in range(8, 16):                                # the knob: round-shouldered, wider at the foot
        half = 6 - max(0, 11 - y)
        for x in range(8 - half, 8 + half):
            if 0 <= x < 16:
                _pp(im, r, x, y, 0.62 + 0.25 * (15 - y) / 7 + 0.1 * (((x * 7 + y * 3) % 5) == 0))
    for x in (2, 13, 4, 11):                              # crust lumps at the foot
        _pp(im, r, x, 15, 0.55)
    for x0 in (5, 8, 10):                                 # the green slits on top
        _pp(im, r, x0, 8, 0.05); _pp(im, r, x0, 9, 0.12)
    return im
def _draw_pikeleaf(r):
    """Pikeleaf: a tight upright sheaf of stiff straight blades from a dark base, each blade a narrow spike, the middle
    ones tallest, pale points."""
    im = _plant_canvas()
    for bx, top in ((5, 7), (6, 4), (7, 2), (8, 1), (9, 3), (10, 5), (11, 8)):
        for y in range(top, 16):
            f = (15 - y) / max(1, 15 - top)
            x = bx + (0 if y > 10 else (bx - 8) // 3)        # the outer blades lean out a little near the tip
            _pp(im, r, x, y, 0.25 + 0.6 * f)
    for x in (6, 7, 8, 9, 10):
        _pp(im, r, x, 15, 0.05)
    return im
def _draw_gritwort(r):
    """Gritwort: a low lumpy cushion of tiny tight leaves, grey-green, flecked with grit caught among them, its edge
    sunk into the gravel."""
    im = _plant_canvas()
    for y in range(10, 16):
        half = 7 - max(0, 12 - y) * 2
        for x in range(8 - half, 8 + half):
            if 0 <= x < 16:
                _pp(im, r, x, y, 0.4 + 0.35 * (15 - y) / 5 + 0.12 * (((x * 5 + y * 7) % 3) == 0))
    for x, y in ((4, 12), (9, 11), (11, 13), (6, 14), (12, 11)):   # caught grit
        _pp(im, r, x, y, 0.95)
    return im
def _draw_foldbell(r):
    """Foldbell: a short dark stem arching over at the top, one soft bell of pale petals hanging from its tip, flared
    at the mouth."""
    im = _plant_canvas()
    for y in range(6, 16):                                # the stem rising at x 5, bending over to the right
        _pp(im, r, 5, y, 0.08)
    for x, y in ((6, 5), (7, 5), (8, 6)):
        _pp(im, r, x, y, 0.1)
    for y in range(7, 13):                                # the bell under the tip, widening downward
        half = 1 + (y - 7) // 2
        for x in range(9 - half, 9 + half + 1):
            _pp(im, r, x, y, 0.55 + 0.35 * (y - 7) / 5 - 0.1 * (x == 9))
    for x in (6, 12):
        _pp(im, r, x, 12, 0.9)                           # the flared lip
    return im
def _draw_fancomb(r):
    """Fancomb: a squat dark base with seven stiff blades splayed out from it in an open half fan, the pleat edges
    lighter."""
    import math
    im = _plant_canvas()
    for x in range(6, 10):                                # the knob the fan springs from
        for y in (14, 15):
            _pp(im, r, x, y, 0.1)
    for k in range(7):                                    # blades from 160 to 20 degrees
        a = math.radians(160 - k * 140 / 6)
        for s in range(1, 10):
            x = round(7.5 + math.cos(a) * s * 0.9)
            y = round(13.5 - math.sin(a) * s)
            _pp(im, r, x, y, 0.35 + 0.05 * s + 0.15 * (k % 2))
    return im
def _draw_crestwort(r):
    """Crestwort: a low dark foot with a comb of overlapping rounded scales stood on edge, tallest in the middle, each
    scale's rim lighter."""
    im = _plant_canvas()
    for x in range(4, 12):                                # the foot
        _pp(im, r, x, 15, 0.08)
    heights = (3, 5, 7, 8, 7, 5, 3)
    for i, h in enumerate(heights):                       # scales, two columns wide, overlapping
        x0 = 3 + i * 1.5
        for dx in (0, 1):
            x = int(x0 + dx)
            for y in range(15 - h, 15):
                _pp(im, r, x, y, 0.3 + 0.4 * (15 - y) / h if y > 15 - h else 0.9)
    return im
def _draw_knucklewort(r):
    """Knucklewort: a squat dark knuckle low on the ground with five thick stubby fingers splayed up from it, their
    tips pale."""
    im = _plant_canvas()
    for x in range(5, 11):                                # the knuckle
        for y in range(12, 16):
            _pp(im, r, x, y, 0.08 + 0.04 * (y == 12))
    for fx, lean, h in ((4, -1, 4), (6, 0, 6), (8, 0, 7), (10, 0, 6), (12, 1, 4)):
        for s in range(h):                                # each finger two wide, leaning out at the top
            x = fx + (lean if s > h // 2 else 0)
            for dx in (0, 1):
                _pp(im, r, x + dx - 1, 11 - s, 0.35 + 0.5 * s / h if s < h - 1 else 0.92)
    return im
def _draw_rimebulb(r):
    """Rimebulb: a round glassy bulb sat on the ground, darker at the foot and bright at the shoulder, with a crown of
    fine whiskers splaying up from its top."""
    im = _plant_canvas()
    for y in range(10, 16):                               # the bulb, roundest near its foot
        half = (2, 3, 4, 4, 4, 3)[y - 10]
        for x in range(8 - half, 8 + half):
            _pp(im, r, x, y, 0.85 - 0.12 * (y - 10) - 0.05 * abs(x - 7.5))
    for x0, dx in ((6, -1), (7, 0), (8, 0), (9, 1)):      # whiskers
        for s in range(1, 6):
            _pp(im, r, x0 + (dx * s) // 2, 10 - s, 0.4 + 0.1 * s)
    return im
def _draw_shellcoil(r):
    """Shellcoil: a dark stalk rising and arching into one broad frond whose tip is still half curled into a spiral,
    leaflets down its outer edge."""
    import math
    im = _plant_canvas()
    for y in range(9, 16):                                # the stalk
        _pp(im, r, 5, y, 0.1)
    for k in range(26):                                   # the frond, a widening arc that winds in at the tip
        t = k / 25
        a = math.pi * (1.0 - 2.2 * t)
        rad = 5.5 * (1 - 0.75 * t)
        x = round(9 + math.cos(a) * rad - 0.5)
        y = round(8 - math.sin(a) * rad)
        _pp(im, r, x, y, 0.35 + 0.5 * t)
        if t < 0.6:                                       # leaflets on the outside of the arc
            _pp(im, r, round(9 + math.cos(a) * (rad + 1) - 0.5), round(8 - math.sin(a) * (rad + 1)), 0.6)
    return im
def _draw_dustplume(r):
    """Dustplume: three thin dark stems from one low tuft, each ending in a soft feathery plume, barbs pale at the
    tips."""
    im = _plant_canvas()
    for x in range(6, 10):                                # the tuft
        _pp(im, r, x, 15, 0.12)
    for sx, top, lean in ((5, 5, -1), (8, 3, 0), (11, 6, 1)):
        for y in range(top + 4, 15):                      # stem
            _pp(im, r, sx + (lean if y < 11 else 0), y, 0.15)
        cx = sx + lean
        for y in range(top, top + 5):                     # plume: barbs either side of the tip
            w = 1 if y in (top, top + 4) else 2
            for x in range(cx - w, cx + w + 1):
                _pp(im, r, x, y, 0.5 + 0.12 * abs(x - cx) + 0.08 * (top + 4 - y))
    return im
def _draw_lanternwort(r):
    """Lanternwort: a short dark stalk holding up an open oval cage of curved ribs, gaps between them, the ribs
    brightest at their widest."""
    im = _plant_canvas()
    for y in range(12, 16):                               # the stalk
        _pp(im, r, 8, y, 0.1)
    for y in range(4, 12):                                # the cage: ribs at the edge and down the middle
        half = (1, 2, 3, 3, 3, 3, 2, 1)[y - 4]
        for x in (8 - half, 8 + half - 1, 8, 7) if half > 1 else (7, 8):
            _pp(im, r, x, y, 0.45 + 0.4 * half / 3)
    for x in range(6, 10):                                # cap and foot of the cage
        _pp(im, r, x, 3, 0.3)
        _pp(im, r, x, 12, 0.25)
    return im
def _draw_spoolwort(r):
    """Spoolwort: a short dark stem with four long ribbon leaves curling loosely out and down from it, each ribbon
    twisting so its light face shows in bands."""
    import math
    im = _plant_canvas()
    for y in range(7, 16):                                # the stem
        _pp(im, r, 8, y, 0.1)
    for side, top, length in ((-1, 7, 7), (1, 8, 6), (-1, 10, 5), (1, 11, 5)):
        for s in range(length):                           # each ribbon arcs out then droops
            x = 8 + side * (1 + s)
            y = top - 2 + round(0.12 * (s - 2) ** 2 * 1.5)
            _pp(im, r, x, y, 0.4 + 0.45 * (s % 3 == 1))
            _pp(im, r, x, y + 1, 0.3)
    return im
def _draw_clampleaf(r):
    """Clampleaf: two thick rounded leaves opened out to either side of a short dark hinge, like a book lying open,
    each leaf with a pale rim and a darker vein."""
    im = _plant_canvas()
    for y in range(11, 16):                               # the hinge stalk
        _pp(im, r, 8, y, 0.08)
    for side in (-1, 1):                                  # each leaf an oval tilted up and out
        for i in range(6):
            for j in range(-2, 3):
                if abs(j) == 2 and i in (0, 5):
                    continue
                x = 8 + side * (1 + i)
                y = 10 - i // 2 + j
                _pp(im, r, x, y, 0.85 if abs(j) == 2 or i == 5 else (0.3 if j == 0 else 0.55))
    return im
def _draw_tufthorn(r):
    """Tufthorn: a squat dark knob sat on the ground with a spray of stiff straight bristles fanning up out of its
    crown, pale at their tips."""
    import math
    im = _plant_canvas()
    for y in range(11, 16):                               # the knob
        half = (2, 3, 3, 3, 2)[y - 11]
        for x in range(8 - half, 8 + half):
            _pp(im, r, x, y, 0.1 + 0.05 * (y == 11))
    for k in range(9):                                    # bristles from 145 to 35 degrees
        a = math.radians(145 - k * 110 / 8)
        for s in range(1, 8 - abs(k - 4) // 2):
            _pp(im, r, round(7.5 + math.cos(a) * s), round(10.5 - math.sin(a) * s), 0.45 + 0.07 * s)
    return im
def _draw_funnelwort(r):
    """Funnelwort: a low open funnel of broad grooved leaves seen side on, a dark heart at the bottom, each leaf with a
    pale groove down its middle."""
    im = _plant_canvas()
    for y in range(13, 16):                               # the dark heart
        for x in range(7, 9):
            _pp(im, r, x, y, 0.08)
    for side in (-1, 1):
        for lean in (1, 2, 3):                            # three leaves a side, leaning further out
            for s in range(6):
                x = round(7.5 + side * (0.5 + s * lean / 2.2))
                y = 13 - s
                _pp(im, r, x, y, 0.75 if s in (2, 3) else 0.4 + 0.06 * s)
    return im
def _draw_beadwort(r):
    """Beadwort: thin dark stalks fanning up from one point, each ending in a round bead two pixels across with a
    bright highlight."""
    im = _plant_canvas()
    for tx, ty in ((3, 6), (6, 3), (10, 4), (13, 7), (8, 8), (4, 10), (12, 11)):
        for k in range(9):                                # stalk from the foot (8, 15) toward the bead
            t = k / 8
            _pp(im, r, round(8 + (tx - 8) * t), round(15 + (ty + 1 - 15) * t), 0.15)
        for dx, dy, v in ((0, 0, 0.75), (1, 0, 0.6), (0, -1, 0.95), (1, -1, 0.7)):
            _pp(im, r, tx + dx, ty + dy, v)
    return im
def _draw_plateleaf(r):
    """Plateleaf: a short dark stem with four flat leaf plates tiered up it, widest at the bottom, each plate with a
    bright upper rim and a dark underside."""
    im = _plant_canvas()
    for y in range(3, 16):                                # the stem
        _pp(im, r, 8, y, 0.1)
    for y, half in ((13, 6), (10, 5), (7, 4), (4, 2)):    # plates
        for x in range(8 - half, 8 + half + 1):
            _pp(im, r, x, y, 0.85 - 0.04 * abs(x - 8))
            _pp(im, r, x, y + 1, 0.3)
    return im
def _draw_rollpad(r):
    """Rollpad: two short dark stalks each holding up a broad round pad seen edge-on, its rim curled up and bright, the
    middle darker."""
    im = _plant_canvas()
    for sx, top in ((5, 9), (11, 7)):
        for y in range(top + 2, 16):                      # the stalk
            _pp(im, r, sx, y, 0.1)
        for x in range(sx - 4, sx + 5):                   # the pad: a thick shallow dish, rim curled up
            if 0 <= x < 16:
                d = abs(x - sx)
                lift = 1 if d >= 3 else 0
                for k in range(3 - (d == 4)):
                    _pp(im, r, x, top - lift + k, (0.9 if d >= 3 else 0.6) if k == 0 else 0.45 - 0.12 * k)
    return im
def _draw_spearwort(r):
    """Spearwort: a straight green stem two pixels wide with two small leaves low down, crowned by a pale pointed head
    of overlapping bracts."""
    im = _plant_canvas()
    for y in range(7, 16):                                # the stem
        for x in (7, 8):
            _pp(im, r, x, y, 0.3 + 0.08 * (x == 8))
    for x, y in ((5, 12), (6, 11), (9, 13), (10, 12)):    # two low leaves
        _pp(im, r, x, y, 0.4)
    for y in range(1, 8):                                 # the spearhead, widest at y 5
        half = (0, 1, 1, 2, 2, 2, 1)[y - 1]
        for x in range(8 - half - (half > 0), 8 + half):
            _pp(im, r, x, y, 0.95 - 0.08 * abs(x - 7.5) - 0.03 * y)
    return im
def _draw_dewspire(r):
    """Dewspire: a slim dark core with five little cups stacked up it, each a short bowl with bright rims, smaller
    toward the top."""
    im = _plant_canvas()
    for y in range(1, 16):                                # the core
        _pp(im, r, 8, y, 0.15)
    for top, half in ((12, 3), (9, 3), (6, 2), (3, 2), (1, 1)):
        for x in range(8 - half, 8 + half + 1):           # each cup: rim row then a narrower bowl row
            _pp(im, r, x, top, 0.9 if abs(x - 8) == half else 0.6)
        for x in range(8 - half + 1, 8 + half):
            _pp(im, r, x, top + 1, 0.4)
    return im
def _draw_flaresprig(r):
    """Flaresprig: a dark upright stem forking twice into a Y of a Y, each of the four tips a bright magenta flare."""
    im = _plant_canvas()
    for y in range(10, 16):                               # the trunk
        _pp(im, r, 8, y, 0.12)
    for side in (-1, 1):
        for s in range(4):                                # first fork
            _pp(im, r, 8 + side * (s // 2 + 1), 9 - s, 0.2)
        bx, by = 8 + side * 2, 5
        for tip in (-1, 1):                               # second fork, each branch tipped with a flare
            for s in range(3):
                _pp(im, r, bx + tip * (s // 2 + (s > 0)), by - s, 0.3 + 0.15 * s)
            tx, ty = bx + tip * 2, by - 3
            for dx, dy in ((0, 0), (0, -1), (tip, -1)):
                _pp(im, r, tx + dx, ty + dy, 0.95)
    return im
def _draw_crookstem(r):
    """Crookstem: a stalk two pixels wide rising from a dark foot and bending over at the top into a crook whose tip
    curls back in, lighter on the outside of the curve."""
    import math
    im = _plant_canvas()
    for y in range(6, 16):                                # the shaft
        _pp(im, r, 5, y, 0.25 + 0.03 * (15 - y))
        _pp(im, r, 6, y, 0.5 + 0.03 * (15 - y))
    for k in range(20):                                   # the crook: an arc over the top and down the far side
        a = math.pi * (1 - k / 13)
        rad = 3.2 - 1.6 * max(0, k - 12) / 7
        x = round(8.5 + math.cos(a) * rad)
        y = round(5.5 - math.sin(a) * rad)
        _pp(im, r, x, y, 0.85)
        _pp(im, r, x, y + 1, 0.45)
    for x in range(4, 8):                                 # the dark foot
        _pp(im, r, x, 15, 0.1)
    return im
def _draw_bonewort(r):
    """Bonewort: an upright pale rib with a darker groove, paired spines angling up and out from it, longest low down,
    like a fish's backbone stood on end."""
    im = _plant_canvas()
    for y in range(2, 16):                                # the rib
        _pp(im, r, 7, y, 0.8)
        _pp(im, r, 8, y, 0.45)
    for i, y in enumerate(range(13, 3, -2)):              # spines
        length = 5 - i // 2
        for s in range(1, length + 1):
            _pp(im, r, 7 - s, y - s // 2, 0.9 - 0.06 * s)
            _pp(im, r, 8 + s, y - s // 2, 0.75 - 0.06 * s)
    return im
def _draw_clasproot(r):
    """Clasproot: seen from the side, a low flat dome hugging the ground, darker rim roots splayed at its edge, a ring of
    pale buds on top."""
    im = _plant_canvas()
    for y in range(11, 16):                               # the flat dome: wide at the foot, low
        half = 7 - max(0, 13 - y) * 2
        for x in range(8 - half, 8 + half + 1):
            if 0 <= x < 16:
                _pp(im, r, x, y, 0.35 + 0.3 * (15 - y) / 4 + 0.08 * ((x + y) % 2))
    for x in (0, 1, 14, 15, 3, 12):                       # rim roots splayed into the rock
        _pp(im, r, x, 15, 0.06)
    for x in (5, 7, 9, 11):                               # the ring of buds
        _pp(im, r, x, 10, 0.95)
    _pp(im, r, 8, 9, 0.85)
    return im
def _draw_shellcap(r):
    """Shellcap: a low rosette of flat overlapping scale-leaves, each with a pale rim and a dark seam under it, like roof
    tiles or a greatshell's plates; two scales on top lifted half open."""
    im = _plant_canvas()
    rows = ((15, 1, 15, 0.35), (13, 2, 14, 0.45), (11, 3, 13, 0.55), (9, 5, 11, 0.65))   # bottom row first, overlapped
    for y0, x0, x1, tone in rows:
        for sx in range(x0, x1, 3):                    # one scale every 3 pixels
            for dx in range(3):
                x = sx + dx
                if x > x1: continue
                _pp(im, r, x, y0 - 1, tone + 0.25)     # the scale's pale rim
                _pp(im, r, x, y0, tone - 0.1 * (dx == 2))
            _pp(im, r, sx + 2 if sx + 2 <= x1 else x1, y0 - 1, 0.08)   # dark seam between scales
    for x, y in ((6, 6), (7, 5), (8, 5), (10, 6), (11, 5)):  # two scales lifted, half open
        _pp(im, r, x, y, 0.9)
    return im
def _draw_floodwrack(r):
    """Floodwrack: broad strap leaves combed one way, low over the ground, from a knot of dark hooked roots."""
    im = _plant_canvas()
    leaves = ((2, 14, 2), (3, 14, 6), (4, 15, 10), (1, 15, 13), (5, 14, 4), (6, 15, 8))
    for i, (bx, by, tip_y) in enumerate(leaves):              # each leaf sweeps right, its tip lifted in the flow
        ln = 13 - bx // 2
        for t in range(ln + 1):
            f = t / ln
            x = bx + t; y = round(by + (tip_y - by) * f ** 1.4)
            for dy in ((0, 1) if 0.2 < f < 0.8 else (0,)):     # a strap: wide in the middle, narrow at base and tip
                if 0 <= x < 16 and y + dy < 16:
                    _pp(im, r, x, y + dy, 0.3 + 0.6 * f - 0.2 * (i % 2) - 0.12 * dy)
    for x in range(1, 7):                                     # hooked roots
        _pp(im, r, x, 15, 0.04 + 0.04 * (x % 2))
    return im
def _draw_stonefist(r):
    """Stonefist: a low shut bulb of overlapping shell plates, the seams between them a pale ochre line."""
    im = _plant_canvas()
    for y in range(7, 16):
        for x in range(2, 15):
            d = ((x - 8) ** 2 / 36 + (y - 12.5) ** 2 / 20) ** 0.5
            if d <= 1.0:
                seam = round(8 + (x - 8) * 0) == x and 9 < y < 14 or abs(x - 8) == 3 + (y > 12) and 9 < y < 15
                _pp(im, r, x, y, 0.95 if seam else 0.25 + 0.45 * (1 - d) + 0.1 * ((x + y) % 3 == 0))
    return im
def _draw_bellbloom(r):
    im = _plant_canvas()
    _line(im, r, 8, 15, 8, 2, 0.2, 0.3)
    _line(im, r, 8, 3, 12, 2, 0.3); _line(im, r, 8, 6, 4, 5, 0.3); _line(im, r, 8, 9, 12, 8, 0.3)
    for bx, by in ((12, 3), (4, 6), (12, 9), (8, 3)):
        for dy in range(3):
            for dx in range(-1 - (dy > 0), 2 + (dy > 0)):
                _pp(im, r, bx + dx, by + dy, 0.95 - 0.2 * dy - 0.15 * (dx < 0))
    return im
# pass 30: the rest of the plants still drawn from vanilla shapes
#   longroot:    a pale root snaking along the stone crack it grows in, a few long low leaves (TWoK 37: stone cracks
#                where storm water pools)
#   fourleaf:    four broad round leaves on short stems, a cross of two pairs (ours)
#   truthberry:  a bundle of stiff stalks with clusters of small berries (Azir; the stalks are what's smoked)
#   eyes_of_ishi: a spiky bush with big yellow flowers, dark-eyed (world guide picture of a Vedeny garden, Coppermind)
#   frostleaf:   a low hardy bush of small thick leaves all swept one way, downwind (WoR 17 as read in frostlands.md);
#                fallen, a few loose leaves on the ground
#   marat_grain: a stalk out of its burrow with a fat segmented seed head, not an ear of wheat (Marat grain, Coppermind)
#   glassferns:  Shadesmar's ferns as straight glass shards with bright facet edges (Coppermind: plants there are glass)
def _draw_longroot(r):
    im = _plant_canvas()
    for x in range(1, 15):                                       # the root along the crack
        y = 14 + (1 if (x // 3) % 2 else 0)
        _pp(im, r, x, y, 0.9); _pp(im, r, x, y - 1, 0.7 if x % 4 == 0 else 0.0) if x % 4 == 0 else None
    for bx, tx, ty in ((5, 1, 8), (7, 6, 4), (9, 13, 7), (8, 10, 3)):
        _line(im, r, bx, 13, tx, ty, 0.3, 0.6)
        _line(im, r, bx + (1 if tx > bx else -1), 13, tx + (1 if tx > bx else -1) * 0.5, ty + 1, 0.2, 0.45)
    return im
def _draw_fourleaf(r):
    im = _plant_canvas()
    _line(im, r, 8, 15, 8, 9, 0.25, 0.35)
    for cx, cy in ((4, 7), (12, 7), (6, 4), (10, 4)):
        _line(im, r, 8, 10, cx, cy + 2, 0.3)
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                if dx * dx + dy * dy <= 5:
                    _pp(im, r, cx + dx, cy + dy, 0.75 - 0.12 * dy - (0.25 if dx == 0 else 0) * (dy > -2))
    return im
def _draw_truthberry(r):
    im = _plant_canvas()
    for bx, tx, ty in ((7, 3, 2), (8, 7, 1), (8, 11, 2), (7, 13, 5), (8, 2, 6)):
        _line(im, r, bx, 15, tx, ty, 0.2, 0.45)
    for cx, cy in ((3, 3), (11, 3), (6, 7), (12, 8), (3, 9)):
        for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (2, 1)):
            _pp(im, r, cx + dx, cy + dy, 0.95 if (dx + dy) % 2 == 0 else 0.8)
    return im
def _draw_eyes_of_ishi(r):
    im = _plant_canvas()
    for bx, tx, ty in ((8, 1, 6), (8, 4, 2), (8, 12, 2), (8, 15, 7), (8, 8, 4), (8, 3, 11), (8, 14, 11)):
        _line(im, "ishi_bush", bx, 15, tx, ty, 0.25, 0.6)
    for cx, cy in ((5, 5), (11, 6)):
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                d = dx * dx + dy * dy
                if d <= 5:
                    _pp(im, "ishi_flower", cx + dx, cy + dy, 0.0 if d == 0 else (0.75 + 0.2 * (dy < 0)))
    return im
def _draw_frostleaf(r):
    im = _plant_canvas()
    _line(im, r, 8, 15, 6, 8, 0.2, 0.35); _line(im, r, 8, 15, 11, 10, 0.2, 0.35)
    for cx, cy in ((6, 8), (4, 10), (8, 6), (11, 10), (9, 12), (3, 13), (12, 7)):
        for dx in range(-2, 1):                                  # leaves swept to the left (downwind)
            _pp(im, r, cx + dx, cy + (1 if dx == -2 else 0), 0.85 + 0.1 * (dx == 0))
            _pp(im, r, cx + dx, cy + 1, 0.5)
    return im
def _draw_frostleaf_fallen(r):
    im = _plant_canvas()
    for cx, cy in ((3, 14), (9, 15), (12, 13), (6, 12)):
        for dx in range(3):
            _pp(im, r, cx + dx, cy, 0.85 - 0.2 * (dx == 2))
    return im
def _draw_marat_grain(r):
    im = _plant_canvas()
    for x in range(5, 11):
        _pp(im, r, x, 15, 0.0)
    for bx, tx, ty in ((7, 4, 4), (8, 8, 1), (9, 12, 3)):
        _line(im, r, bx, 14, tx, ty + 4, 0.3, 0.5)
        for k in range(4):                                       # the segmented head
            y = ty + k
            for dx in (-1, 0, 1):
                _pp(im, r, tx + dx, y, (0.95 if k % 2 == 0 else 0.7) - 0.15 * (dx == 1))
    return im
def _draw_glassfern(r):
    im = _plant_canvas()
    for bx, tx, ty in ((8, 2, 3), (8, 7, 0), (8, 13, 2), (8, 4, 8), (8, 12, 7)):
        _line(im, r, bx, 15, tx, ty, 0.35, 0.55)
        n = 4
        for k in range(1, n):                                    # shard barbs off each spine, bright on one edge
            f = k / n
            x, y = 8 + (tx - 8) * f, 15 + (ty - 15) * f
            side = 1 if tx >= 8 else -1
            _line(im, r, x, y, x + side * 2, y - 1, 0.95, 0.6)
    return im
RAMPS["ishi_bush"] = [(36, 52, 36), (66, 90, 58), (110, 132, 86)]
RAMPS["ishi_flower"] = [(70, 40, 20), (226, 178, 40), (252, 226, 110)]
PLANT_DRAW_MORE = {"longroot": _draw_longroot, "fourleaf": _draw_fourleaf, "truthberry_bush": _draw_truthberry,
                   "eyes_of_ishi": _draw_eyes_of_ishi, "frostleaf": _draw_frostleaf, "frostleaf_fallen": _draw_frostleaf_fallen,
                   "marat_grain": _draw_marat_grain, "glassfern": _draw_glassfern, "glassfern_black": _draw_glassfern,
                   "glassfern_rose": _draw_glassfern, "glassfern_amber": _draw_glassfern}
PLANT_DRAW = {"knobweed": _draw_knobweed, "blackbane": _draw_blackbane, "frillbloom": _draw_frillbloom,
              "winterwort": _draw_winterwort, "goldgrass": _draw_goldgrass, "bellbloom": _draw_bellbloom, "leetail": _draw_leetail, "mistcup": _draw_mistcup, "rimeknot": _draw_rimeknot, "rustcup": _draw_rustcup, "barnaclebud": _draw_barnaclebud, "shellcap": _draw_shellcap, "clasproot": _draw_clasproot, "boltcress": _draw_boltcress, "cremwort": _draw_cremwort, "pikeleaf": _draw_pikeleaf, "gritwort": _draw_gritwort, "foldbell": _draw_foldbell, "fancomb": _draw_fancomb, "crestwort": _draw_crestwort, "knucklewort": _draw_knucklewort, "rimebulb": _draw_rimebulb, "shellcoil": _draw_shellcoil, "dustplume": _draw_dustplume, "lanternwort": _draw_lanternwort, "spoolwort": _draw_spoolwort, "clampleaf": _draw_clampleaf, "tufthorn": _draw_tufthorn, "funnelwort": _draw_funnelwort, "beadwort": _draw_beadwort, "plateleaf": _draw_plateleaf, "rollpad": _draw_rollpad, "spearwort": _draw_spearwort, "dewspire": _draw_dewspire, "flaresprig": _draw_flaresprig, "crookstem": _draw_crookstem, "bonewort": _draw_bonewort, "floodwrack": _draw_floodwrack, "stonefist": _draw_stonefist, "nookwort": _draw_nookwort, "stormlichen": _draw_stormlichen, "fulgurite": _draw_fulgurite,
              **PLANT_DRAW_MORE}
for name, draw in PLANT_DRAW.items():
    Image.fromarray(draw(THIRD_PARTY[name][2].get("ramp")), "RGBA").save(os.path.join(tex, name + ".png"))
credits[:] = [c for c in credits if not any(c.startswith(f"| `{NS}:{n}` |") for n in PLANT_DRAW)]
credits.extend(f"| `{NS}:{n}` | drawn by tools/export_mod_data.py | this project |" for n in sorted(PLANT_DRAW))
# fake gemheart: deep red glass with paler facet lines and a bright glint, partly see-through
_fg = np.zeros((16, 16, 4), np.uint8)
_fg_rnd = np.random.default_rng(9500)
for _y in range(16):
    for _x in range(16):
        _facet = (_x + _y) % 5 == 0 or (_x - _y) % 7 == 0
        _k = 0.8 + 0.25 * _fg_rnd.random()
        _fg[_y, _x] = (int((210 if _facet else 150) * _k), int((70 if _facet else 24) * _k), int((90 if _facet else 40) * _k), 200 if _facet else 170)
_fg[5, 6] = _fg[5, 7] = _fg[6, 6] = (255, 230, 230, 240)
Image.fromarray(_fg, "RGBA").save(os.path.join(tex, "fake_gemheart.png"))
credits.append(f"| `{NS}:fake_gemheart` | drawn by tools/export_mod_data.py | this project |")
# shellfood: ridged fan shells, dark blue-grey and brown, in a knot (bed); one opened shell with its pale meat (items)
def _clam(im, cx, cy, w, h, col, rnd):
    for y in range(-h, 1):
        for x in range(-w, w + 1):
            if (x / (w + 0.5)) ** 2 + (y / (h + 0.5)) ** 2 <= 1:
                ridge = 0.78 if (x + 20) % 2 == 0 else 1.0
                lip = 1.15 if y == -h or abs(x) == w else 1.0
                px, py = cx + x, cy + y
                if 0 <= px < 16 and 0 <= py < 16:
                    k = ridge * lip * (0.9 + 0.2 * rnd.random())
                    im[py, px] = (*[min(255, int(c * k)) for c in col], 255)
_sf_rnd = np.random.default_rng(9300)
_sf = np.zeros((16, 16, 4), np.uint8)
for _cx, _cy, _w, _h, _col in ((4, 15, 3, 3, (88, 96, 112)), (11, 15, 3, 4, (112, 92, 70)), (8, 12, 3, 3, (96, 104, 122)),
                                (3, 10, 2, 2, (120, 100, 78)), (12, 9, 2, 3, (84, 92, 108)), (7, 7, 2, 2, (130, 110, 84))):
    _clam(_sf, _cx, _cy, _w, _h, _col, _sf_rnd)
Image.fromarray(_sf, "RGBA").save(os.path.join(tex, "shellfood_bed.png"))
# one fan shell seen from above: ribs spreading from the hinge (bottom), a pale lip, the band at the bottom rows reads as
# the shell's edge on the box sides
for _n, _col in (("shellfood_shell", (92, 100, 118)), ("shellfood_shell_brown", (122, 98, 74))):
    _sh = np.zeros((16, 16, 4), np.uint8)
    for _y in range(16):
        for _x in range(16):
            _ang = math.atan2(_x - 7.5, 16 - _y)
            _rib = 0.75 if int((_ang + 1.6) * 6) % 2 else 1.0
            _d = math.hypot(_x - 7.5, 16 - _y)
            _lip = 1.25 if _d > 13 else 1.0
            _k = _rib * _lip * (0.9 + 0.2 * _sf_rnd.random())
            _sh[_y, _x] = (*[min(255, int(c * _k)) for c in _col], 255)
    for _y in range(13, 16):
        for _x in range(16):
            _k = (1.2 if _y == 13 else 0.8) * (0.9 + 0.2 * _sf_rnd.random()) * (0.8 if _x % 3 == 0 else 1.0)
            _sh[_y, _x] = (*[min(255, int(c * _k)) for c in _col], 255)
    Image.fromarray(_sh, "RGBA").save(os.path.join(tex, f"{_n}.png"))
os.makedirs(os.path.join(ASSETS, "textures", "item"), exist_ok=True)
for _n, _meat in (("shellfood", (226, 196, 176)), ("cooked_shellfood", (214, 150, 96))):
    _it = np.zeros((16, 16, 4), np.uint8)
    _clam(_it, 8, 8, 6, 6, (96, 104, 120), _sf_rnd)         # the top shell, hinged open
    _clam(_it, 8, 14, 6, 4, (110, 116, 130), _sf_rnd)       # the bottom shell
    for _y in range(10, 14):
        for _x in range(4, 13):
            if ((_x - 8) / 4.5) ** 2 + ((_y - 12) / 2) ** 2 <= 1:
                _it[_y, _x] = (*_meat, 255)
    Image.fromarray(_it, "RGBA").save(os.path.join(ASSETS, "textures", "item", f"{_n}.png"))
credits.append(f"| `{NS}:shellfood_bed` (and its shells), `shellfood`, `cooked_shellfood` | drawn by tools/export_mod_data.py | this project |")
# crystal flecks (shell beds): a few pale shards of different tints, bright on one face
_sc = np.zeros((16, 16, 4), np.uint8)
for _bx, _tx, _ty, _col in ((7, 3, 6, (214, 236, 250)), (8, 8, 2, (236, 244, 252)), (9, 12, 5, (232, 206, 236)),
                             (6, 5, 10, (196, 226, 244)), (10, 11, 10, (226, 240, 230))):
    _n = 20
    for _i in range(_n + 1):
        _f = _i / _n
        _x, _y = _bx + (_tx - _bx) * _f, 15 + (_ty - 15) * _f
        for _dx in (0, 1):
            _xi, _yi = int(round(_x)) + _dx, int(round(_y))
            if 0 <= _xi < 16 and 0 <= _yi < 16:
                _k = 1.0 if _dx == 0 else 0.72
                _k *= 0.8 + 0.2 * (1 - _f)
                _sc[_yi, _xi] = (int(_col[0] * _k), int(_col[1] * _k), int(_col[2] * _k), 255)
    _sc[_ty, _tx] = (255, 255, 255, 255)
Image.fromarray(_sc, "RGBA").save(os.path.join(tex, "shell_crystals.png"))
credits.append(f"| `{NS}:shell_crystals` | drawn by tools/export_mod_data.py | this project |")
_bo = np.zeros((16, 16, 4), np.uint8)
_bo_rnd = np.random.default_rng(9200)
for _y in range(16):
    for _x in range(16):
        _v = 222 + int(_bo_rnd.integers(-18, 18)) - (14 if (_x + 2 * _y) % 5 == 0 else 0)
        _bo[_y, _x] = (_v, _v - 4, _v - 14, 255)
Image.fromarray(_bo, "RGBA").save(os.path.join(tex, "breachtree_leaves_bolls.png"))
credits[:] = [c for c in credits if not any(c.startswith(f"| `{NS}:{n}` |") for n in FOLIAGE)]
credits.append(f"| `{NS}:breachtree_leaves` (cotton bolls) | drawn by tools/export_mod_data.py | this project |")
credits.extend(f"| `{NS}:{n}` ({FOLIAGE[n]}{', and folded' if n in FOLDING else ''}) | drawn by tools/export_mod_data.py | this project |"
               for n in sorted(FOLIAGE))
# blocks adapted from free 3D models (tools/mesh_to_block.py; models in tools/third_party/models/)
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mesh_to_block
mesh_credits = []
for name, (obj, mtex, conv, where, who) in MESH_BLOCKS.items():
    conv = dict(conv); conv["ramp"] = RAMPS[conv["ramp"]]
    boxes, cols, grid = mesh_to_block.convert(os.path.join(TP, "models", obj), texture=os.path.join(TP, "models", mtex), **conv)
    mesh_to_block.write_block(os.path.join(ASSETS, "models", "block"), tex, name, NS, boxes, cols, grid, conv["voxel"])
    mesh_credits.append(f"| `{NS}:{name}` | {where} (`{os.path.basename(obj)}`) | {who} |")
credits += ["", "Sources: https://github.com/minetest/minetest_game (textures CC BY-SA 3.0, "
            "https://creativecommons.org/licenses/by-sa/3.0/), https://github.com/Athemis/PixelPerfectionCE "
            "(CC BY-SA 4.0, https://creativecommons.org/licenses/by-sa/4.0/). Changes: recoloured onto a colour ramp (or hue, "
            "saturation and brightness adjusted), and the first frame only of animated textures.", "",
            "## Block models adapted from free 3D models", "",
            "Voxelized, recoloured onto a colour ramp and merged into boxes by `tools/mesh_to_block.py`.", "",
            "| Block | Source | Author and licence |", "|---|---|---|", *mesh_credits, ""]
with open(os.path.join(ASSETS, "credits.md"), "w", encoding="utf-8") as fh:
    fh.write("\n".join(credits))

# ------------------------------------------------------------------ models and blockstates
def model(name, obj):
    write(os.path.join(ASSETS, "models", "block", f"{name}.json"), obj)

def item(name, parent=None):
    write(os.path.join(ASSETS, "models", "item", f"{name}.json"), {"parent": parent or f"{NS}:block/{name}"})

def state(name, variants):
    write(os.path.join(ASSETS, "blockstates", f"{name}.json"), {"variants": variants})

def _plane(a, b, facing, uv, rot=None):
    """A flat two-sided element (a blade or a stalk side)."""
    faces = {f: {"uv": uv, "texture": "#t"} for f in facing}
    e = {"from": a, "to": b, "faces": faces}
    if rot:
        e["rotation"] = {"origin": rot[0], "axis": rot[1], "angle": rot[2]}
    return e
def _box(a, b, side_uv, top_uv=None, bottom_uv=None, rot=None):
    faces = {f: {"uv": side_uv, "texture": "#t"} for f in ("north", "south", "east", "west")}
    faces["up"] = {"uv": top_uv or side_uv, "texture": "#t"}
    faces["down"] = {"uv": bottom_uv or side_uv, "texture": "#t"}
    e = {"from": a, "to": b, "faces": faces}
    if rot:
        e["rotation"] = {"origin": rot[0], "axis": rot[1], "angle": rot[2]}
    return e
def _blade(direction, tilt, length=11, width=8, base=3):
    """A frond blade out of the knob, leaning tilt degrees (22.5 or 45, or 0 upright) towards north/south/east/west."""
    lo, hi = 8 - width / 2, 8 + width / 2
    if direction in ("north", "south"):
        e = _plane([lo, base, 8], [hi, base + length, 8], ("north", "south"), [0, 0, 16, 16])
        ang = -tilt if direction == "north" else tilt
        if tilt:
            e["rotation"] = {"origin": [8, base, 8], "axis": "x", "angle": ang}
    else:
        e = _plane([8, base, lo], [8, base + length, hi], ("east", "west"), [0, 0, 16, 16])
        ang = tilt if direction == "west" else -tilt
        if tilt:
            e["rotation"] = {"origin": [8, base, 8], "axis": "z", "angle": ang}
    return e
FOLIAGE_SHAPES = {
    "frond": [
        [_box([5, 0, 5], [11, 4, 11], [5, 13, 11, 16], [5, 12, 11, 16]), _blade("north", 45), _blade("south", 45),
         _blade("east", 45), _blade("west", 45), _blade("north", 0, length=8, width=5)],
        [_box([6, 0, 6], [10, 3, 10], [6, 13, 10, 16]), _blade("north", 22.5, length=12), _blade("east", 45, width=7),
         _blade("west", 22.5, length=10, width=6), _blade("south", 45, length=9, width=6)],
    ],
    "frond_folded": [
        [_box([5, 0, 5], [11, 4, 11], [5, 13, 11, 16], [5, 12, 11, 16])]
        + [_plane([5.5, 3, z], [10.5, 12, z], ("north", "south"), [3, 0, 13, 16]) for z in (6.5, 9.5)]
        + [_plane([x, 3, 5.5], [x, 12, 10.5], ("east", "west"), [3, 0, 13, 16]) for x in (6.5, 9.5)],
    ],
    "pad": [
        [_box([7, 0, 7], [9, 10, 9], [0, 14, 2, 16]),
         _box([1, 3, 3], [15, 5, 13], [0, 12, 16, 14], [1, 1, 15, 11], [0, 14, 16, 16]),
         _box([3, 3, 1], [13, 5, 15], [0, 12, 16, 14], [3, 0, 13, 12], [0, 14, 16, 16]),
         _box([4, 9, 3], [12, 11, 11], [0, 12, 16, 14], [4, 2, 12, 10], [0, 14, 16, 16])],
        [_box([7, 0, 7], [9, 12, 9], [0, 14, 2, 16]),
         _box([2, 6, 2], [14, 8, 12], [0, 12, 16, 14], [2, 1, 14, 11], [0, 14, 16, 16]),
         _box([4, 6, 1], [12, 8, 14], [0, 12, 16, 14], [4, 0, 12, 12], [0, 14, 16, 16]),
         _box([6, 11, 7], [14, 13, 14], [0, 12, 16, 14], [6, 4, 14, 11], [0, 14, 16, 16]),
         _box([1, 1, 8], [7, 3, 15], [0, 12, 16, 14], [1, 5, 7, 12], [0, 14, 16, 16])],
    ],
    "pad_folded": [
        [_box([4, 0, 4], [12, 5, 12], [0, 12, 16, 14], [4, 2, 12, 10], [0, 14, 16, 16]),
         _box([5, 5, 5], [11, 7, 11], [0, 12, 16, 14], [5, 4, 11, 10], [0, 14, 16, 16])],
    ],
}
def _banner_row(y, length=12, width=6):
    e = _plane([8 - width / 2, y, 8], [8 + width / 2, y, 8 + length * 0.5], ("up", "down"), [0, 0, 16, 16])
    e["to"][2] = min(16, 8 + length * 0.66)
    e["rotation"] = {"origin": [8, y, 8], "axis": "x", "angle": -22.5}
    return e
FOLIAGE_SHAPES["banner"] = [
    [_box([7, 0, 6], [9, 16, 8], [5, 13, 7, 16]), _banner_row(3), _banner_row(8), _banner_row(13)],
    [_box([7, 0, 6], [9, 16, 8], [5, 13, 7, 16]), _banner_row(2, width=5), _banner_row(6), _banner_row(10, width=7), _banner_row(14, width=5)],
]
FOLIAGE_SHAPES["banner_folded"] = [
    [_box([7, 0, 6], [9, 16, 8], [5, 13, 7, 16])]
    + [_plane([4, 1, z], [12, 15, z], ("north", "south"), [0, 0, 16, 16]) for z in (8.5, 9.5)],
]
def _stalks(spots):
    """Tendril tufts: (x, z, height, lean axis, lean angle) per stalk, each a thin box using one texture column."""
    out = []
    for k, (x, z, h, ax, ang) in enumerate(spots):
        c = 2 * (k % 8)
        rot = ([x + 0.75, 0, z + 0.75], ax, ang) if ang else None
        out.append(_box([x, 0, z], [x + 1.5, h, z + 1.5], [c, 16 - h, c + 2, 16], [c, 0, c + 2, 2], None, rot))
    return out
FOLIAGE_SHAPES["tendril"] = [
    _stalks([(3, 4, 11, "x", 22.5), (7, 2, 14, None, 0), (11, 5, 9, "z", -22.5), (5, 9, 13, "z", 22.5),
             (9, 8, 12, None, 0), (12, 11, 10, "x", -22.5), (6, 12, 8, None, 0), (2, 11, 6, "x", -22.5)]),
    _stalks([(4, 3, 9, "z", 22.5), (8, 5, 13, "x", 22.5), (12, 3, 11, None, 0), (3, 8, 12, None, 0),
             (8, 10, 14, "z", -22.5), (12, 9, 8, "x", -22.5), (5, 12, 10, "x", -22.5)]),
]
FOLIAGE_SHAPES["tendril_folded"] = [
    _stalks([(3, 4, 3, None, 0), (7, 2, 4, None, 0), (11, 5, 3, None, 0), (5, 9, 4, None, 0), (9, 8, 3, None, 0),
             (12, 11, 3, None, 0), (6, 12, 2, None, 0)]),
]
def _boll(x, y, z):
    """A cotton boll sitting on a pad (texture #c)."""
    return {"from": [x, y, z], "to": [x + 3, y + 2, z + 3],
            "faces": {f: {"uv": [0, 0, 3, 2] if f not in ("up", "down") else [0, 0, 3, 3], "texture": "#c"}
                      for f in ("north", "south", "east", "west", "up", "down")}}
# breachtrees bear cotton (canon, TWoK 25, WoR 15): white bolls on their pads, one set per shape
FOLIAGE_EXTRA = {"breachtree_leaves": [[_boll(2, 5, 6), _boll(11, 5, 4), _boll(6, 11, 5)],
                                       [_boll(3, 8, 3), _boll(9, 13, 9), _boll(2, 3, 10)]]}
def foliage_models(name):
    """Models and blockstate for one foliage block: two shapes, each turned four ways, picked per position."""
    form = FOLIAGE[name]
    def write_set(suffix, shapes, texture):
        names = []
        for i, els in enumerate(shapes):
            mname = f"{name}{suffix}_{i}"
            textures = {"particle": f"{NS}:block/{texture}", "t": f"{NS}:block/{texture}"}
            if any(f["texture"] == "#c" for e in els for f in e["faces"].values()):
                textures["c"] = f"{NS}:block/{name}_bolls"
            model(mname, {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout",
                          "textures": textures, "elements": els})
            names.append(mname)
        return [{"model": f"{NS}:block/{m}", **({"y": y} if y else {})} for m in names for y in (0, 90, 180, 270)]
    shapes = FOLIAGE_SHAPES[form]
    if name in FOLIAGE_EXTRA:
        shapes = [els + extra for els, extra in zip(shapes, FOLIAGE_EXTRA[name])]
    open_ = write_set("", shapes, name)
    if form == "banner":
        # stumpweight's leaves grow only on the lee side (canon, TWoK 37); highstorms come from the east, so every
        # banner points west (the model's rows point south; turned 90 degrees they point west)
        open_ = [v for v in open_ if v.get("y") == 90]
    item(name, f"{NS}:block/{name}_0")
    if name in FOLDING:
        shut = write_set("_folded", FOLIAGE_SHAPES[form + "_folded"], name + "_folded")
        if form == "banner":
            shut = [v for v in shut if v.get("y") == 90]
        state(name, {"folded=false": open_, "folded=true": shut})
    else:
        state(name, {"": open_})

# stonegrass: a tinted cross (tint 0 = the biome's grass colour, client/SAClient), and shorter ones for pulling in
# (pull 1 right down, 2 and 3 rising: client/StonegrassMotion). The tips sink into the ground: the texture's base stays.
# pull 1 is snapped down; 2-8 rise back, easing out (fast, then settling), one step every ~0.12 s; 0 is at rest
STONEGRASS_PULL = {0: 1.0, 1: 0.2, **{k: round(0.2 + 0.8 * (1 - (1 - (k - 1) / 8) ** 2), 3) for k in range(2, 9)}}
for pull, h in STONEGRASS_PULL.items():
    top = round(16 * h, 2)
    face = {"uv": [0, round(16 - top, 2), 16, 16], "texture": "#cross", "tintindex": 0}
    rot = {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}
    model("stonegrass" if pull == 0 else f"stonegrass_pull{pull}", {
        "ambientocclusion": False, "render_type": "minecraft:cutout",
        "textures": {"cross": f"{NS}:block/stonegrass", "particle": f"{NS}:block/stonegrass"},
        "elements": [{"from": [0.8, 0, 8], "to": [15.2, top, 8], "rotation": rot, "shade": False,
                      "faces": {"north": face, "south": face}},
                     {"from": [8, 0, 0.8], "to": [8, top, 15.2], "rotation": rot, "shade": False,
                      "faces": {"west": face, "east": face}}]})
state("stonegrass", {f"pull={pull}": {"model": f"{NS}:block/" + ("stonegrass" if pull == 0 else f"stonegrass_pull{pull}")}
                     for pull in STONEGRASS_PULL})
write(os.path.join(ASSETS, "models", "item", "stonegrass.json"),
      {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/stonegrass"}})
for half in ("bottom", "top"):
    model(f"vinebud_{half}", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                              "textures": {"cross": f"{NS}:block/vinebud_{half}"}})
state("vinebud", {"half=lower": {"model": f"{NS}:block/vinebud_bottom"}, "half=upper": {"model": f"{NS}:block/vinebud_top"}})
write(os.path.join(ASSETS, "models", "item", "vinebud.json"),
      {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/vinebud_top"}})
# shalebark (Aaron 2026-12-09: like sea pickles, 1-4 to a block, mainly on the sides, a low version on top): thin
# rounded shelves with fringed rims; the round outline and the fringe are in the textures (cutout). A wall shelf uses
# the outer half of the disc, so it's round at the front and flat against the rock.
# each wall shelf at a fixed height, so shelves line up from block to block; n shelves are the first n of these
# (mid-height first, then above, below, top). A shelf joins the next block's only where that block has its height.
WALL_LEVELS = [(1, 15, 6, 10), (0, 12, 10, 8), (3, 16, 2, 11), (2, 11, 13, 7)]    # (x from, x to, y, depth)
FLOOR_SHELVES = [([3, 0, 3], [13, 1.5, 13]), ([7, 1, 1], [15, 2.5, 9]), ([1, 2, 7], [9, 3.5, 15]), ([5, 3, 5], [12, 4.5, 12])]
for c, _, _ in SHALEBARK_KINDS:
    sbtex = {"top": f"{NS}:block/shalebark_shelf_{c}", "edge": f"{NS}:block/shalebark_shelf_edge_{c}",
           "particle": f"{NS}:block/shalebark_plate_{c}"}
    edge = {"texture": "#edge", "uv": [0, 0, 16, 2]}
    sbtex.update({"band": f"{NS}:block/shalebark_band_{c}", "end": f"{NS}:block/shalebark_end_{c}"})
    sbtex.update({"plate": f"{NS}:block/shalebark_plate_{c}", "lip": f"{NS}:block/shalebark_lip_{c}",
                  "under": f"{NS}:block/shalebark_under_{c}"})
    def solid(fx, fy, fz, tx, ty, tz, skip=()):
        """A solid piece of shelf: plate on top, pale underside, the rim's lip-over-fringe round its sides."""
        h = (ty - fy) * 2                                      # rim rows: 2 px of shelf shows 4 rows of lip
        faces = {"up": {"texture": "#plate"}, "down": {"texture": "#under"}}
        for d, (u0, u1) in (("north", (16 - tx, 16 - fx)), ("south", (fx, tx)), ("east", (16 - tz, 16 - fz)),
                            ("west", (fz, tz))):
            if d not in skip:
                faces[d] = {"texture": "#lip", "uv": [u0, 0, u1, h]}
        return {"from": [fx, fy, fz], "to": [tx, ty, tz], "faces": faces}
    solid_tex = {k: sbtex[k] for k in ("plate", "lip", "under", "particle")}
    REACH = lambda r: (r - 1.5) * 1.8             # reach 0-3: how far the middle of the block dips in or bulges out
    # each shelf height takes the block's reach its own way (some swell where others dip), so a stack of shelves varies
    LEVEL_SWELL = {6: 1.0, 10: -0.7, 2: 0.6, 13: -1.0}
    def wall_shelf(x0, x1, y, d, left, right, reach):
        """One shelf of a wall model (facing north, on the block to the south), solid: a half-round built of three
        steps out from the wall. Joined on the left (east, x 16) or right (west, x 0) it runs to that edge, straight,
        with no step and no face there. Its depth is d at the block edges (so joined shelves always meet) and swells
        or dips smoothly across the block with its reach, in 2 px slices."""
        if left:
            x1 = 16
        if right:
            x0 = 0
        depth = lambda x: d + REACH(reach) * LEVEL_SWELL[y] * np.sin(np.pi * x / 16)
        out = []
        for inset, z0, z1 in ((0, 0.0, 0.55), (2, 0.55, 0.85), (4.5, 0.85, 1.0)):
            a, b = x0 + (0 if right else inset), x1 - (0 if left else inset)
            if b - a < 1:
                continue
            cuts = sorted({a, b} | {c for c in range(2, 16, 2) if a < c < b})
            for sa, sb in zip(cuts, cuts[1:]):
                dd = float(round(depth((sa + sb) / 2) * 2) / 2)
                skip = {"south"} | ({"east"} if left and sb == 16 else set()) | ({"west"} if right and sa == 0 else set())
                out.append(solid(sa, y, 16 - dd * z1, sb, y + 2, 16 - dd * z0, skip))
        return out
    for i, sh in enumerate(WALL_LEVELS):
        for left in (False, True):
            for right in (False, True):
                for reach in range(4):
                    if True:
                        suffix = ("_l" if left else "") + ("_r" if right else "") + f"_{reach}"
                        # 320 of these between the five kinds: written compact
                        write(os.path.join(ASSETS, "models", "block", f"shalebark_crust_{c}_shelf{i + 1}{suffix}.json"),
                              {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": solid_tex,
                               "elements": wall_shelf(*sh, left, right, reach)}, compact=True)
    for n in range(1, 5):
        floor = []
        for fa, fb in FLOOR_SHELVES[:n]:         # each a solid rounded disc: two crossing boxes, an octagon
            (ax, ay, az), (bx, by, bz) = fa, fb
            for ix, iz in ((1.5, 0), (0, 1.5)):
                floor.append(solid(ax + ix, ay, az + iz, bx - ix, by, bz - iz))
        model(f"shalebark_crust_{c}_floor{n}", {"parent": "minecraft:block/block", "textures": sbtex, "elements": floor})
    # multipart: on the ground, the clump for the count; on a wall, each shelf the count has, joined on each side
    # where the neighbour there has a shelf at that height (its count reaches that shelf)
    parts = [{"when": {"facing": "up", "shelves": str(n)},
              "apply": [{"model": f"{NS}:block/shalebark_crust_{c}_floor{n}", "y": y} for y in (0, 90, 180, 270)]}
             for n in range(1, 5)]
    for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        for i in range(4):
            have = "|".join(str(k) for k in range(i + 1, 5))          # neighbour counts that reach shelf i
            lack = "|".join(str(k) for k in range(0, i + 1))
            for left in (False, True):
                for right in (False, True):
                    for reach in range(4):
                        if True:
                            suffix = ("_l" if left else "") + ("_r" if right else "") + f"_{reach}"
                            parts.append({"when": {"facing": f, "shelves": have, "left": have if left else lack,
                                                   "right": have if right else lack, "reach": str(reach)},
                                          "apply": {"model": f"{NS}:block/shalebark_crust_{c}_shelf{i + 1}{suffix}", "y": y}})
    write(os.path.join(ASSETS, "blockstates", f"shalebark_crust_{c}.json"), {"multipart": parts}, compact=True)
    write(os.path.join(ASSETS, "models", "item", f"shalebark_crust_{c}.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/shalebark_shelf_{c}"}})
model("prickletac_stem", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/prickletac_stem"}})
state("prickletac_stem", {"": {"model": f"{NS}:block/prickletac_stem"}})
item("prickletac_stem")
model("prickletac_spines", {"parent": "minecraft:block/cube_all", "render_type": "minecraft:cutout",
                            "textures": {"all": f"{NS}:block/prickletac_spines"}})
state("prickletac_spines", {"": {"model": f"{NS}:block/prickletac_spines"}})
item("prickletac_spines")
# crem in its three stages: three texture variants each, every one turned four ways at random, so no grid shows
CREM_VARIANTS = ("", "_1", "_2")
for n in CREM_STAGES:
    for v in CREM_VARIANTS:
        model(f"{n}{v.replace('_', '_v')}", {"parent": "minecraft:block/cube_column", "textures": {
            "end": f"{NS}:block/{n}_top{v}", "side": f"{NS}:block/{n}{v}"}})
    state(n, {"": [{"model": f"{NS}:block/{n}{v.replace('_', '_v')}", "y": y} for v in CREM_VARIANTS for y in (0, 90, 180, 270)]})
    item(n)
layers = {}
for n in range(1, 9):
    name = f"crem_height{2 * n}" if n < 8 else "crem"
    if n < 8:           # like snow's layer models, with the flat top on the top and bottom and the bands on the sides
        h = 2 * n
        for v in CREM_VARIANTS:
            model(f"{name}{v.replace('_', '_v')}", {"parent": "minecraft:block/block",
                         "textures": {"top": f"{NS}:block/crem_top{v}", "side": f"{NS}:block/crem{v}", "particle": f"{NS}:block/crem"},
                         "elements": [{"from": [0, 0, 0], "to": [16, h, 16], "faces": {
                             **{d: {"uv": [0, 16 - h, 16, 16], "texture": "#side", "cullface": d} for d in ("north", "south", "east", "west")},
                             "up": {"uv": [0, 0, 16, 16], "texture": "#top"},
                             "down": {"uv": [0, 0, 16, 16], "texture": "#top", "cullface": "down"}}}]})
    layers[f"layers={n}"] = [{"model": f"{NS}:block/{name}{v.replace('_', '_v')}", "y": y}
                             for v in CREM_VARIANTS for y in (0, 90, 180, 270)]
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
# Hexi's storm ripple: a low lichen crust on the east (stormward) side, grass laid flat to the west behind it; three
# shapes picked at random so the rows don't read as laid bars
RIPPLE_SHAPES = [(10, 14, 2), (8, 13, 3), (11, 15, 1)]       # (ridge from x, to x, height in pixels)
for i, (x0, x1, h) in enumerate(RIPPLE_SHAPES):
    model(f"hexi_ripple_{i}", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
        "textures": {"lichen": f"{NS}:block/hexi_lichen", "grass": f"{NS}:block/hexi_flatgrass", "particle": f"{NS}:block/hexi_lichen"},
        "elements": [{"from": [x0, 0, 0], "to": [x1, h, 16], "faces": {
                         "up": {"uv": [x0, 0, x1, 16], "texture": "#lichen"}, "east": {"uv": [0, 16 - h, 16, 16], "texture": "#lichen"},
                         "west": {"uv": [0, 16 - h, 16, 16], "texture": "#lichen"}, "north": {"uv": [16 - x1, 16 - h, 16 - x0, 16], "texture": "#lichen", "cullface": "north"},
                         "south": {"uv": [x0, 16 - h, x1, 16], "texture": "#lichen", "cullface": "south"}}},
                     {"from": [0, 0.25, 0], "to": [x0, 0.25, 16], "shade": False, "faces": {
                         "up": {"uv": [0, 0, 16, 16], "rotation": 270, "texture": "#grass"}}},
                     {"from": [x1, 0.1, 0], "to": [16, 0.1, 16], "shade": False, "faces": {
                         "up": {"uv": [0, 0, 16, 16], "rotation": 270, "texture": "#grass"}}}]})
state("hexi_ripple", {"": [{"model": f"{NS}:block/hexi_ripple_{i}"} for i in range(len(RIPPLE_SHAPES))]})
item("hexi_ripple", f"{NS}:block/hexi_ripple_0")
for name, (src, file, recolour, kind) in THIRD_PARTY.items():
    if kind == "cube":
        model(name, {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/{name}"}})
        item(name)
    elif kind == "glass":
        model(name, {"parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent",
                     "textures": {"all": f"{NS}:block/{name}"}})
        item(name)
    elif kind == "texture":
        continue
    elif kind == "log":
        model(name, {"parent": "minecraft:block/cube_column", "textures": {"side": f"{NS}:block/{name}", "end": f"{NS}:block/{name}_top"}})
        model(name + "_horizontal", {"parent": "minecraft:block/cube_column_horizontal",
                                     "textures": {"side": f"{NS}:block/{name}", "end": f"{NS}:block/{name}_top"}})
        item(name)
        state(name, {"axis=y": {"model": f"{NS}:block/{name}"},
                     "axis=z": {"model": f"{NS}:block/{name}_horizontal", "x": 90},
                     "axis=x": {"model": f"{NS}:block/{name}_horizontal", "x": 90, "y": 90}})
        continue
    elif kind == "multiface":
        # glow lichen's model and blockstate, with our texture: one face per side it clings to
        model(name, {"ambientocclusion": False, "render_type": "minecraft:cutout",
                     "textures": {"particle": f"{NS}:block/{name}", "face": f"{NS}:block/{name}"},
                     "elements": [{"from": [0, 0, 0.1], "to": [16, 16, 0.1], "faces": {
                         "north": {"uv": [16, 0, 0, 16], "texture": "#face"}, "south": {"uv": [0, 0, 16, 16], "texture": "#face"}}}]})
        write(os.path.join(ASSETS, "models", "item", f"{name}.json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{name}"}})
        none = {d: "false" for d in ("down", "east", "north", "south", "up", "west")}
        parts = []
        for d, rot in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}), ("west", {"y": 270}),
                       ("up", {"x": 270}), ("down", {"x": 90})):
            m = {"model": f"{NS}:block/{name}", **({"uvlock": True} if rot else {}), **rot}
            parts.append({"apply": m, "when": {d: "true"}})
            parts.append({"apply": m, "when": dict(none)})
        write(os.path.join(ASSETS, "blockstates", f"{name}.json"), {"multipart": parts})
        continue
    elif kind == "water_cross":
        # a cross 11 pixels tall, so it stays under calf-deep water (the texture squeezed to fit)
        h = 11
        planes = [([0.8, 0, 8], [15.2, h, 8], "x"), ([8, 0, 0.8], [8, h, 15.2], "z")]
        model(name, {"ambientocclusion": False, "render_type": "minecraft:cutout", "textures": {"particle": f"{NS}:block/{name}", "cross": f"{NS}:block/{name}"},
                     "elements": [{"from": a, "to": b, "shade": False,
                                   "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                                   "faces": ({"north": {"uv": [0, 0, 16, 16], "texture": "#cross"}, "south": {"uv": [0, 0, 16, 16], "texture": "#cross"}}
                                             if ax == "x" else {"west": {"uv": [0, 0, 16, 16], "texture": "#cross"}, "east": {"uv": [0, 0, 16, 16], "texture": "#cross"}})}
                                  for a, b, ax in planes]})
        write(os.path.join(ASSETS, "models", "item", f"{name}.json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{name}"}})
    elif kind == "leaves":
        foliage_models(name)
        continue
    else:
        model(name, {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout",
                     "textures": {"cross": f"{NS}:block/{name}"}})
        write(os.path.join(ASSETS, "models", "item", f"{name}.json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{name}"}})
    state(name, {"": {"model": f"{NS}:block/{name}"}})
# rock moss as a carpet: chasm floors, warm pools and mines (vanilla's moss carpet glowed lime against Roshar's rock)
model("rock_moss_carpet", {"parent": "minecraft:block/carpet", "textures": {"wool": f"{NS}:block/rock_moss_carpet"}})
state("rock_moss_carpet", {"": {"model": f"{NS}:block/rock_moss_carpet"}})
item("rock_moss_carpet")
lang[f"block.{NS}.rock_moss_carpet"] = "Rock Moss Carpet"
# stormlichen: a crust one pixel thick on the ground, turned four ways
model("stormlichen", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "ambientocclusion": False,
      "textures": {"particle": f"{NS}:block/stormlichen", "c": f"{NS}:block/stormlichen"},
      "elements": [{"from": [0, 0, 0], "to": [16, 0.5, 16], "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#c"},
                                                                    "down": {"uv": [0, 0, 16, 16], "texture": "#c", "cullface": "down"}}}]})
write(os.path.join(ASSETS, "models", "item", "stormlichen.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/stormlichen"}})
state("stormlichen", {"": [{"model": f"{NS}:block/stormlichen", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]})
lang[f"block.{NS}.stormlichen"] = "Stormlichen"
# fake gemhearts: a faceted lump with a smaller crown on top, see-through coloured glass
model("fake_gemheart", {"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "ambientocclusion": False,
      "textures": {"particle": f"{NS}:block/fake_gemheart", "g": f"{NS}:block/fake_gemheart"},
      "elements": [{"from": [4, 0, 4], "to": [12, 5, 12], "faces": {f: {"uv": [4, 4, 12, 12] if f in ("up", "down") else [4, 6, 12, 11], "texture": "#g"}
                                                               for f in ("north", "south", "east", "west", "up", "down")}},
                   {"from": [5.5, 5, 5.5], "to": [10.5, 7, 10.5], "rotation": {"origin": [8, 6, 8], "axis": "y", "angle": 45},
                    "faces": {f: {"uv": [5, 5, 10, 10] if f in ("up", "down") else [5, 2, 10, 4], "texture": "#g"}
                              for f in ("north", "south", "east", "west", "up", "down")}}]})
item("fake_gemheart")
state("fake_gemheart", {"": [{"model": f"{NS}:block/fake_gemheart", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]})
write(os.path.join(DATA, "loot_table", "blocks", "fake_gemheart.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:fake_gemheart", "conditions": [{"condition": "minecraft:match_tool", "predicate": {
        "predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}]}]})
lang[f"block.{NS}.fake_gemheart"] = "Fake Gemheart"
# shellfood beds: a low knot of clams; drops 1-3 shellfood (itself with silk touch)
# a low knot of fan shells: each clam is a flat box with a smaller hump on it, turned a little, two tints of shell
_SF_CLAMS = ((3.5, 4, 3, 2.0, 0, "s"), (10, 3.5, 3.5, 2.5, 22.5, "t"), (7, 9.5, 3, 2.0, -22.5, "t"), (12, 11, 2.5, 1.5, 45, "s"),
             (3.5, 11.5, 2.5, 1.5, 22.5, "s"), (8, 6, 2.5, 3.0, -45, "s"))
def _sf_elements():
    els = []
    for cx, cz, r, h, ang, tex in _SF_CLAMS:
        for lo, hi, rr in ((0, h * 0.6, r), (h * 0.6, h, r * 0.6)):
            els.append({"from": [cx - rr, lo, cz - rr * 0.8], "to": [cx + rr, hi, cz + rr * 0.8],
                        "rotation": {"origin": [cx, 0, cz], "axis": "y", "angle": ang},
                        "faces": {f: {"uv": [0, 0, 16, 16] if f in ("up", "down") else [0, 13, 16, 16], "texture": "#" + tex}
                                  for f in ("north", "south", "east", "west", "up", "down")}})
    return els
model("shellfood_bed", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
      "textures": {"particle": f"{NS}:block/shellfood_bed", "s": f"{NS}:block/shellfood_shell", "t": f"{NS}:block/shellfood_shell_brown"},
      "elements": _sf_elements()})
write(os.path.join(ASSETS, "models", "item", "shellfood_bed.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/shellfood_bed"}})
state("shellfood_bed", {f"facing={f}": {"model": f"{NS}:block/shellfood_bed", **r} for f, r in (
    ("up", {}), ("down", {"x": 180}), ("north", {"x": 90}), ("south", {"x": 90, "y": 180}), ("west", {"x": 90, "y": 270}), ("east", {"x": 90, "y": 90}))})
write(os.path.join(DATA, "loot_table", "blocks", "shellfood_bed.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{NS}:shellfood_bed", "conditions": [{"condition": "minecraft:match_tool", "predicate": {
            "predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]},
        {"type": "minecraft:item", "name": f"{NS}:shellfood", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}},
            {"function": "minecraft:explosion_decay"}]}]}]}]})
for _kind, _t in (("smelting", 200), ("smoking", 100), ("campfire_cooking", 600)):
    write(os.path.join(DATA, "recipe", f"cooked_shellfood_{_kind}.json"), {"type": f"minecraft:{_kind}", "category": "food",
          "ingredient": {"item": f"{NS}:shellfood"}, "result": {"id": f"{NS}:cooked_shellfood"}, "experience": 0.35, "cookingtime": _t})
for _n in ("shellfood", "cooked_shellfood"):
    write(os.path.join(ASSETS, "models", "item", f"{_n}.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{_n}"}})
lang.update({f"block.{NS}.shellfood_bed": "Shellfood Bed", f"item.{NS}.shellfood": "Shellfood", f"item.{NS}.cooked_shellfood": "Cooked Shellfood"})
# crystal flecks: a cross that turns with the face it grows from, like vanilla's amethyst buds
model("shell_crystals", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": f"{NS}:block/shell_crystals"}})
write(os.path.join(ASSETS, "models", "item", "shell_crystals.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/shell_crystals"}})
state("shell_crystals", {f"facing={f}": {"model": f"{NS}:block/shell_crystals", **r} for f, r in (
    ("up", {}), ("down", {"x": 180}), ("north", {"x": 90}), ("south", {"x": 90, "y": 180}), ("west", {"x": 90, "y": 270}), ("east", {"x": 90, "y": 90}))})
write(os.path.join(DATA, "loot_table", "blocks", "shell_crystals.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:shell_crystals"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
lang[f"block.{NS}.shell_crystals"] = "Shell Crystals"
# the hinge at a hinge tree's foot (block/HingeFootBlock): looks like the trunk standing; drops a hinge tree log
model("hingetree_foot", {"parent": "minecraft:block/cube_column", "textures": {"side": f"{NS}:block/hingetree_log", "end": f"{NS}:block/hingetree_log_top"}})
state("hingetree_foot", {"": {"model": f"{NS}:block/hingetree_foot"}})
lang[f"block.{NS}.hingetree_foot"] = "Hinge Tree Foot"
write(os.path.join(DATA, "loot_table", "blocks", "hingetree_foot.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:hingetree_log"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# Shadesmar's glass ferns shatter when walked through (block/ShatteringPlantBlock): the stub left is a low cross of
# the fern's own stems, the bottom of its texture
for name in ("glassfern", "glassfern_black", "glassfern_rose", "glassfern_amber"):
    h = 3
    model(f"{name}_shattered", {"ambientocclusion": False, "render_type": "minecraft:cutout",
          "textures": {"particle": f"{NS}:block/{name}", "cross": f"{NS}:block/{name}"},
          "elements": [{"from": a, "to": b, "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                        "faces": {f1: {"uv": [3, 16 - h, 13, 16], "texture": "#cross"}, f2: {"uv": [3, 16 - h, 13, 16], "texture": "#cross"}}}
                       for a, b, f1, f2 in (([3, 0, 8], [13, h, 8], "north", "south"), ([8, 0, 3], [8, h, 13], "west", "east"))]})
    state(name, {"shattered=false": {"model": f"{NS}:block/{name}"}, "shattered=true": {"model": f"{NS}:block/{name}_shattered"}})
# songlings: a peaked disc on the face with four thin arms reaching from its sides over the top
def _box(f, t, uv):
    face = {"uv": uv, "texture": "#shell"}
    return {"from": f, "to": t, "faces": {d: face for d in ("south", "up", "down", "east", "west", "north")}}
model("songling", {"ambientocclusion": True, "textures": {"particle": f"{NS}:block/songling", "shell": f"{NS}:block/songling"},
                   "elements": [_box([4, 4, 0], [12, 12, 2], [4, 4, 12, 12]), _box([5.5, 5.5, 2], [10.5, 10.5, 3.5], [5, 5, 10, 10]),
                                _box([7, 7, 3.5], [9, 9, 4.5], [7, 7, 9, 9]),
                                _box([2, 7.5, 1], [6, 8.5, 3], [0, 0, 4, 1]), _box([10, 7.5, 1], [14, 8.5, 3], [0, 2, 4, 3]),
                                _box([7.5, 2, 1], [8.5, 6, 3], [0, 4, 1, 8]), _box([7.5, 10, 1], [8.5, 14, 3], [2, 4, 3, 8])]})
# hasper clusters: a few small two-part shells on the face (multiface blockstate as for lee vines, model replaced)
def _shell(x, y, w, h):
    f = {"uv": [x, y, x + w, y + h], "texture": "#shell"}
    return {"from": [x, y, 0], "to": [x + w, y + h, 1.5], "faces": {d: f for d in ("south", "up", "down", "east", "west")}}
model("hasper_cluster", {"ambientocclusion": True, "textures": {"particle": f"{NS}:block/hasper_cluster", "shell": f"{NS}:block/hasper_cluster"},
                         "elements": [_shell(2, 3, 3, 2), _shell(6, 2, 3, 3), _shell(10, 4, 3, 2), _shell(4, 8, 3, 2),
                                      _shell(9, 9, 4, 3), _shell(3, 12, 3, 2), _shell(11, 13, 2, 2)]})
for _kind, _t in (("smelting", 200), ("smoking", 100), ("campfire_cooking", 600)):
    write(os.path.join(DATA, "recipe", f"steamed_hasper_{_kind}.json"), {"type": f"minecraft:{_kind}", "category": "food",
          "ingredient": {"item": f"{NS}:hasper"}, "result": {"id": f"{NS}:steamed_hasper"}, "experience": 0.2, "cookingtime": _t})
lang.update({f"item.{NS}.hasper": "Hasper", f"item.{NS}.steamed_hasper": "Steamed Hasper"})
for _n in ("hasper", "steamed_hasper"):
    write(os.path.join(ASSETS, "models", "item", f"{_n}.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{_n}"}})
# kurl eggs: three ridged eggs in a huddle, one half sunk behind the others
def _egg(x, z, w, h):
    face = {"uv": [0, 0, w, h], "texture": "#egg"}
    top = {"uv": [0, 0, w, w], "texture": "#egg"}
    return {"from": [x, 0, z], "to": [x + w, h, z + w], "faces": {"north": face, "south": face, "east": face, "west": face,
                                                              "up": top, "down": top}}
model("kurl_eggs", {"ambientocclusion": True, "textures": {"particle": f"{NS}:block/kurl_eggs", "egg": f"{NS}:block/kurl_eggs"},
                    "elements": [_egg(3, 4, 4, 5), _egg(8, 3, 4, 4), _egg(6, 9, 5, 4)]})
state("kurl_eggs", {"": {"model": f"{NS}:block/kurl_eggs"}})
# graspers: a dark round hole drawn on whatever rock it lies on (a decal a pixel above the ground, cut out); struck, six
# tentacles hang up out of it
_gy, _gx = np.mgrid[0:16, 0:16] + 0.5
_gd = np.hypot(_gx - 8, _gy - 8)
_gr = np.zeros((16, 16, 4), np.uint8)
_gr[_gd < 4.6] = (52, 46, 44, 255)                                              # the worn lip
_gr[(_gd < 4.6) & ((_gx * 3 + _gy * 5).astype(int) % 7 == 0)] = (78, 70, 64, 255)
_gr[_gd < 3.4] = (16, 12, 14, 255)                                              # the hole
_gr[(_gd < 2.4) & ((_gx + _gy).astype(int) % 5 == 0)] = (90, 40, 48, 255)       # tentacle tips in the dark
Image.fromarray(_gr, "RGBA").save(os.path.join(ASSETS, "textures", "block", "grasper_top.png"))
def _tentacle(x, z, h, lean_x, lean_z):
    f = {"uv": [0, 16 - h, 2, 16], "texture": "#tentacle"}
    return {"from": [x, 0, z], "to": [x + 1.5, h, z + 1.5],
            "rotation": {"origin": [x + 0.75, 0, z + 0.75], "axis": "x" if lean_z else "z", "angle": lean_z or lean_x},
            "faces": {d: f for d in ("north", "south", "east", "west", "up")}}
_grasper_decal = {"from": [0, 0.05, 0], "to": [16, 0.05, 16], "shade": False,
                  "faces": {"up": {"texture": "#top"}, "down": {"texture": "#top"}}}
_grasper_tex = {"particle": f"{NS}:block/grasper_tentacle", "top": f"{NS}:block/grasper_top",
                "tentacle": f"{NS}:block/grasper_tentacle"}
model("grasper", {"render_type": "minecraft:cutout", "textures": _grasper_tex, "elements": [_grasper_decal]})
model("grasper_extended", {"render_type": "minecraft:cutout", "textures": _grasper_tex, "elements": [_grasper_decal,
      _tentacle(6, 6, 9, 0, -22.5), _tentacle(8.5, 6, 7, 22.5, 0), _tentacle(8.5, 8.5, 10, 0, 22.5),
      _tentacle(6, 8.5, 6, -22.5, 0), _tentacle(7.2, 7.2, 12, 0, 0), _tentacle(5, 7.5, 5, -45, 0)]})
state("grasper", {"extended=false": {"model": f"{NS}:block/grasper"}, "extended=true": {"model": f"{NS}:block/grasper_extended"}})
item("grasper", "minecraft:item/generated")
write(os.path.join(ASSETS, "models", "item", "grasper.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/grasper_top"}})
lang[f"block.{NS}.grasper"] = "Grasper"
# vivim (block/VivimBlock): a thin bark stem (6 px) with an arm to each joined side, like a chorus stem; drops sticks
# (wood for the farm country: Aaron wants storm-hard, squat wood plants), itself with silk touch
_viv = {"particle": f"{NS}:block/vivim", "bark": f"{NS}:block/vivim"}
_vf = lambda u: {f: {"uv": u, "texture": "#bark"} for f in ("north", "south", "east", "west", "up", "down")}
model("vivim_core", {"textures": _viv, "elements": [{"from": [5, 5, 5], "to": [11, 11, 11], "faces": _vf([5, 5, 11, 11])}]})
model("vivim_side", {"textures": _viv, "elements": [{"from": [5, 5, 0], "to": [11, 11, 5], "faces": _vf([5, 0, 11, 5])}]})
write(os.path.join(ASSETS, "blockstates", "vivim.json"), {"multipart": [{"apply": {"model": f"{NS}:block/vivim_core"}}] + [
    {"when": {d: "true"}, "apply": {"model": f"{NS}:block/vivim_side", **rot}}
    for d, rot in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}), ("west", {"y": 270}), ("up", {"x": 270}), ("down", {"x": 90}))]})
model("vivim_inventory", {"parent": "minecraft:block/block", "textures": _viv, "elements": [
    {"from": [5, 0, 5], "to": [11, 16, 11], "faces": _vf([5, 0, 11, 16])},
    {"from": [0, 8, 5], "to": [16, 12, 11], "faces": _vf([0, 4, 16, 8])}]})
item("vivim", f"{NS}:block/vivim_inventory")
lang[f"block.{NS}.vivim"] = "Vivim"
write(os.path.join(DATA, "loot_table", "blocks", "vivim.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
        {"type": "minecraft:item", "name": f"{NS}:vivim", "conditions": [{"condition": "minecraft:match_tool", "predicate": {
            "predicates": {"minecraft:enchantments": [{"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]},
        {"type": "minecraft:item", "name": "minecraft:stick",
         "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}]}],
     "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
write(os.path.join(DATA, "creature", "grasper.json"), {"_comment": "Graspers (block/GrasperBlock): a cremling within "
      "reach (blocks round the hole) on a random tick, or anything stepping on it (not sneaking), is struck; cremlings are "
      "eaten, anything else takes nip_damage and is held (slowness hold_strength) for hold_ticks, the tentacles out as long.",
      "reach": 1.5, "nip_damage": 1.0, "hold_ticks": 40, "hold_strength": 3})
item("kurl_eggs")
write(os.path.join(DATA, "loot_table", "blocks", "kurl_eggs.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:kurl_eggs"}],
     "conditions": [{"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
         {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}]})
# lurg cocoons: a small silk lump on the rock face instead of a flat crust (multiface blockstate as for lee vines)
model("lurg_cocoon", {"ambientocclusion": True, "textures": {"particle": f"{NS}:block/lurg_cocoon", "silk": f"{NS}:block/lurg_cocoon"},
      "elements": [{"from": [5, 3, 0], "to": [11, 10, 3.5], "faces": {d: {"uv": uv, "texture": "#silk"} for d, uv in (
          ("north", [5, 6, 11, 13]), ("south", [5, 6, 11, 13]), ("east", [0, 6, 4, 13]), ("west", [12, 6, 16, 13]),
          ("up", [5, 0, 11, 4]), ("down", [5, 12, 11, 16]))}},
                   {"from": [6, 2, 0], "to": [10, 11, 2.5], "faces": {d: {"uv": [6, 2, 10, 11], "texture": "#silk"} for d in ("south", "up", "down", "east", "west")}}]})
# snarlbrush greens when wet (block/WettingPlantBlock)
model("snarlbrush_wet", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": f"{NS}:block/snarlbrush_wet"}})
state("snarlbrush", {"wet=false": {"model": f"{NS}:block/snarlbrush"}, "wet=true": {"model": f"{NS}:block/snarlbrush_wet"}})
# plants that pull in near movement (canon; block/RetractingPlantBlock, client/StonegrassMotion): drawn, a low tight cross
# Marat grain pulls right down into its burrow (canon, docs/plans/roshar-regions/hexi.md): drawn, a stub two pixels high
RETRACTING = ("fingermoss", "frillbloom", "knobweed", "marat_grain")
for name in RETRACTING:
    h = 2 if name == "marat_grain" else 4
    model(f"{name}_drawn", {"ambientocclusion": False, "render_type": "minecraft:cutout",
          "textures": {"particle": f"{NS}:block/{name}", "cross": f"{NS}:block/{name}"},
          "elements": [{"from": a, "to": b, "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                        "faces": {f1: {"uv": [0, 0, 16, 16], "texture": "#cross"}, f2: {"uv": [0, 0, 16, 16], "texture": "#cross"}}}
                       for a, b, f1, f2 in (([5, 0, 8], [11, h, 8], "north", "south"), ([8, 0, 5], [8, h, 11], "west", "east"))]})
    state(name, {"drawn=false": {"model": f"{NS}:block/{name}"}, "drawn=true": {"model": f"{NS}:block/{name}_drawn"}})
# ribbonfrond pulls in too: drawn, a low tuft of its ribbons
model("ribbonfrond_drawn", {"ambientocclusion": False, "render_type": "minecraft:cutout",
      "textures": {"particle": f"{NS}:block/ribbonfrond", "cross": f"{NS}:block/ribbonfrond"},
      "elements": [{"from": a, "to": b, "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                    "faces": {f1: {"uv": [2, 11, 14, 16], "texture": "#cross"}, f2: {"uv": [2, 11, 14, 16], "texture": "#cross"}}}
                   for a, b, f1, f2 in (([4, 0, 8], [12, 4, 8], "north", "south"), ([8, 0, 4], [8, 4, 12], "west", "east"))]})
state("ribbonfrond", {"drawn=false": {"model": f"{NS}:block/ribbonfrond"}, "drawn=true": {"model": f"{NS}:block/ribbonfrond_drawn"}})
# crustspine pulls its green tips into the stalk (canon): drawn, the same branches bare
model("crustspine_drawn", {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": f"{NS}:block/crustspine_bare"}})
state("crustspine", {"drawn=false": {"model": f"{NS}:block/crustspine"}, "drawn=true": {"model": f"{NS}:block/crustspine_drawn"}})
# Shinovar's wild strawberries: a low cross per age; the berries are the item (they plant it)
for i in range(4):
    h = (7, 9, 10, 10)[i]
    model(f"strawberry_plant_stage{i}", {"ambientocclusion": False, "render_type": "minecraft:cutout",
          "textures": {"particle": f"{NS}:block/strawberry_plant_stage{i}", "cross": f"{NS}:block/strawberry_plant_stage{i}"},
          "elements": [{"from": a, "to": b, "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                        "faces": {f1: {"uv": [0, 0, 16, 16], "texture": "#cross"}, f2: {"uv": [0, 0, 16, 16], "texture": "#cross"}}}
                       for a, b, f1, f2 in (([0.8, 0, 8], [15.2, h, 8], "north", "south"), ([8, 0, 0.8], [8, h, 15.2], "west", "east"))]})
state("strawberry_plant", {f"age={i}": {"model": f"{NS}:block/strawberry_plant_stage{i}"} for i in range(4)})
write(os.path.join(ASSETS, "models", "item", "strawberries.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/strawberries"}})
lang.update({f"block.{NS}.strawberry_plant": "Wild Strawberries", f"item.{NS}.strawberries": "Strawberries"})
write(os.path.join(DATA, "loot_table", "blocks", "strawberry_plant.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:strawberries"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
for name in MESH_BLOCKS:
    model_path = f"{NS}:block/{name}"
    state(name, {"": {"model": model_path}})
    item(name)
STONE_LIKE = [n for n, v in THIRD_PARTY.items() if v[3] == "cube" and n != "sphere_lamp"]
PLANT_LIKE = [n for n, v in THIRD_PARTY.items() if v[3] == "cross"]
LOGS = [n for n, v in THIRD_PARTY.items() if v[3] == "log"]
LEAVES = [n for n, v in THIRD_PARTY.items() if v[3] == "leaves"]
write(os.path.join(RES, "data", "minecraft", "tags", "block", "logs.json"), {"replace": False, "values": [f"{NS}:{n}" for n in LOGS]})
write(os.path.join(RES, "data", "minecraft", "tags", "item", "logs.json"), {"replace": False, "values": [f"{NS}:{n}" for n in LOGS]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "leaves.json"), {"replace": False, "values": [f"{NS}:{n}" for n in LEAVES]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "pickaxe.json"),
      {"replace": False, "values": [f"{NS}:rockbud", f"{NS}:shell_crystals", f"{NS}:hardened_crem"] + [f"{NS}:{n}" for n in STONE_LIKE]
                                    + [f"{NS}:shalebark_crust_{c}" for c, _, _ in SHALEBARK_KINDS]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "axe.json"),
      {"replace": False, "values": [f"{NS}:prickletac_stem", f"{NS}:hingetree_foot", f"{NS}:vivim"] + [f"{NS}:{n}" for n in LOGS]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "mineable", "hoe.json"),
      {"replace": False, "values": [f"{NS}:prickletac_spines"] + [f"{NS}:{n}" for n in LEAVES]})
write(os.path.join(RES, "data", "minecraft", "tags", "block", "climbable.json"),
      {"replace": False, "values": [f"{NS}:beads", f"{NS}:chasmvine"]})
# Roshar's own rock counts as natural stone (forest_rock boulders settle on it; carvers and ores treat it as stone)
write(os.path.join(RES, "data", "minecraft", "tags", "block", "base_stone_overworld.json"),
      {"replace": False, "values": [f"{NS}:rock_moss", f"{NS}:azish_stone", f"{NS}:redrock", f"{NS}:frostland_shale", f"{NS}:lakebed_stone",
                                    f"{NS}:horneater_slate", f"{NS}:greatshell_carapace", f"{NS}:thaylen_marble", f"{NS}:veden_marble", f"{NS}:dead_carapace"] + [f"{NS}:strata_{c}" for c in STRATA]})
# the original blocks drop themselves too
for name in ("crem", "dried_crem", "hardened_crem", "loess", "rockbud", "prickletac_stem", "prickletac_spines", "hexi_ripple", "stormlichen", "rock_moss_carpet"):
    write(os.path.join(DATA, "loot_table", "blocks", f"{name}.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# shalebark drops one item per shelf, like sea pickles
for c, _, _ in SHALEBARK_KINDS:
    sb = f"{NS}:shalebark_crust_{c}"
    write(os.path.join(DATA, "loot_table", "blocks", f"shalebark_crust_{c}.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": sb, "functions": [
            {"function": "minecraft:set_count", "count": n, "add": False, "conditions": [
                {"condition": "minecraft:block_state_property", "block": sb, "properties": {"shelves": str(n)}}]}
            for n in range(2, 5)]}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# stonegrass, like grass, only with shears or silk touch; a vinebud drops one item, from its lower half
SHEARS_OR_SILK = {"condition": "minecraft:any_of", "terms": [
    {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}},
    {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
        {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}
write(os.path.join(DATA, "loot_table", "blocks", "stonegrass.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:stonegrass", "conditions": [SHEARS_OR_SILK]}]}]})
write(os.path.join(DATA, "loot_table", "blocks", "vinebud.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:vinebud"}], "conditions": [
        {"condition": "minecraft:block_state_property", "block": f"{NS}:vinebud", "properties": {"half": "lower"}},
        {"condition": "minecraft:survives_explosion"}]}]})
# loot: each drops itself (glass only with silk touch, like vanilla glass; plants only with shears or silk touch)
for name in MESH_BLOCKS:
    write(os.path.join(DATA, "loot_table", "blocks", f"{name}.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
lang.update({f"block.{NS}.{n}": n.replace("_", " ").title() for n in MESH_BLOCKS})
for name, (src, file, recolour, kind) in THIRD_PARTY.items():
    if kind == "texture":
        continue
    entry = {"type": "minecraft:item", "name": f"{NS}:{name}"}
    if kind in ("glass", "cross", "leaves", "water_cross", "multiface"):
        entry["conditions"] = [{"condition": "minecraft:any_of", "terms": [
            {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}},
            {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
                {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}]
    write(os.path.join(DATA, "loot_table", "blocks", f"{name}.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
lang.update({f"block.{NS}.{n}": n.replace("_", " ").title().replace(" Of ", " of ") for n, v in THIRD_PARTY.items() if v[3] != "texture"})
# ------------------------------------------------------------------ nature spren (spren/NatureSpren, client/NatureSprenFx)
# Canon: lifespren are tiny glowing green motes round healthy plants; windspren ribbons of light riding the wind;
# rainspren blue, candle-like, ankle-high, with one eye near the top, standing on the ground in rain (Coppermind). Particles drawn here (ours):
# a soft green dot; a pale blue-white ribbon in four frames (it ripples); a blue candle with a pale eye at its tip.
os.makedirs(os.path.join(ASSETS, "textures", "particle"), exist_ok=True)
def _glow_dot(size, rgb):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            d = ((x - c) ** 2 + (y - c) ** 2) ** 0.5 / (size / 2)
            a = max(0.0, 1 - d) ** 1.6
            core = 1 if d < 0.3 else 0
            im.putpixel((x, y), (min(255, rgb[0] + 90 * core), min(255, rgb[1] + 60 * core), min(255, rgb[2] + 90 * core), int(255 * a)))
    return im
_glow_dot(8, (120, 230, 90)).save(os.path.join(ASSETS, "textures", "particle", "lifespren.png"))
import math as _m
for f in range(4):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(16):
        yc = 7.5 + 3.2 * _m.sin(x / 15 * _m.pi * 2 + f * _m.pi / 2)
        fade = _m.sin(x / 15 * _m.pi)
        for y in range(16):
            a = max(0.0, 1 - abs(y - yc) / 1.6) * fade
            if a > 0.02:
                im.putpixel((x, y), (220, 236, 255, int(255 * a)))
    im.save(os.path.join(ASSETS, "textures", "particle", f"windspren_{f}.png"))
_rs = Image.new("RGBA", (8, 16), (0, 0, 0, 0))
for y in range(3, 16):
    half = 1.2 if y > 5 else 1.2 * (y - 2) / 3
    for x in range(8):
        a = max(0.0, 1 - abs(x - 3.5) / max(0.3, half + 0.5))
        if a > 0.05:
            shade = 0.75 + 0.25 * (1 - (y - 3) / 13)
            _rs.putpixel((x, y), (int(70 * shade), int(130 * shade), int(255 * shade), int(235 * a)))
for x, y in ((3, 4), (4, 4), (3, 5), (4, 5)):
    _rs.putpixel((x, y), (235, 245, 255, 255))
_rs.putpixel((3, 4), (30, 40, 80, 255))
_rs.save(os.path.join(ASSETS, "textures", "particle", "rainspren.png"))
# riverspren (canon: eel-like, common in rivers and the Purelake, TWoK Interlude 1): a translucent aqua eel in four
# wriggle frames, a pale eye at its head (ours); warm steam (Horneater crater lakes): a soft white puff
for f in range(4):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x in range(1, 15):
        yc = 8 + 2.2 * _m.sin(x / 14 * _m.pi * 2.2 + f * _m.pi / 2)
        thick = 1.8 if x > 4 else 1.0 + 0.2 * x
        for y in range(16):
            a = max(0.0, 1 - abs(y - yc) / thick)
            if a > 0.05:
                im.putpixel((x, y), (190, 250, 255, int(235 * a)))
    hx, hy = 13, int(round(8 + 2.2 * _m.sin(13 / 14 * _m.pi * 2.2 + f * _m.pi / 2)))
    im.putpixel((hx, hy), (240, 255, 255, 255))
    im.save(os.path.join(ASSETS, "textures", "particle", f"riverspren_{f}.png"))
_st = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y in range(16):
    for x in range(16):
        d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5 / 8
        _st.putpixel((x, y), (240, 244, 248, int(255 * max(0.0, 1 - d) ** 1.4)))
_st.save(os.path.join(ASSETS, "textures", "particle", "warm_steam.png"))
# flamespren (canon, Coppermind: small figures of fire that dance in flames and keep changing shape): four frames of a
# tiny flame-figure, each a different pose; the particle picks a new one every few ticks
_FL_POSES = (  # tiny dancing figures, 8x8: head, flame body, arms in a new pose each frame (# body, o head, + arm)
    ["...o....", "..ooo...", "+..#...+", ".+###.+.", "..###...", "..#.#...", ".##.##..", "........"],
    [".....o..", "....ooo.", "+...#...", ".+.###..", "..####+.", "...#.#.+", "..##.##.", "........"],
    ["..o.....", ".ooo...+", "..#...+.", ".###.+..", "+####...", ".+#.#...", ".##.##..", "........"],
    ["+..o...+", ".+ooo.+.", "..+#.+..", "..###...", "..###...", "..#.#...", ".##..##.", "........"],
)
for _f, _rows in enumerate(_FL_POSES):
    _fl = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    for _y, _row in enumerate(_rows):
        for _x, _ch in enumerate(_row):
            if _ch == "o":
                _fl.putpixel((_x, _y), (255, 248, 210, 255))
            elif _ch == "#":
                _fl.putpixel((_x, _y), (255, int(190 - 14 * _y), int(70 - 6 * _y), 255))
            elif _ch == "+":
                _fl.putpixel((_x, _y), (255, 150, 50, 220))
    _fl.save(os.path.join(ASSETS, "textures", "particle", f"flamespren_{_f}.png"))
write(os.path.join(ASSETS, "particles", "flamespren.json"), {"textures": [f"{NS}:flamespren_{f}" for f in range(4)]})
write(os.path.join(DATA, "tags", "block", "town_blocks.json"), {"replace": False, "values": [
    "#minecraft:planks", "#minecraft:stone_bricks", "minecraft:bricks", "minecraft:mud_bricks", "#minecraft:wool",
    "#minecraft:slabs", "#minecraft:stairs", "minecraft:smooth_stone", "minecraft:polished_andesite", "minecraft:polished_granite",
    "minecraft:polished_diorite", "minecraft:cobblestone", "minecraft:dirt_path"]})
write(os.path.join(DATA, "tags", "block", "flamespren_fires.json"), {"replace": False, "values": [
    "minecraft:fire", "minecraft:soul_fire", "minecraft:campfire", "minecraft:soul_campfire", "minecraft:lava",
    "#minecraft:candles", "minecraft:torch", "minecraft:wall_torch", "minecraft:soul_torch", "minecraft:soul_wall_torch"]})
# luckspren (canon, Coppermind: Mandra: tiny blue arrowhead-like fish darting round a great beast the way it travels):
# a small blue arrowhead, paler at its point
_ls = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
for y in range(8):
    half = (7 - y) * 0.45
    for x in range(8):
        a = max(0.0, 1 - max(0.0, abs(x - 3.5) - half) / 0.8)
        if a > 0.05 and y < 7:
            light = 1 - y / 9
            _ls.putpixel((x, y), (int(90 + 120 * light), int(150 + 80 * light), 255, int(240 * a)))
_ls.save(os.path.join(ASSETS, "textures", "particle", "luckspren.png"))
write(os.path.join(ASSETS, "particles", "luckspren.json"), {"textures": [f"{NS}:luckspren"]})
# who they swarm round: our santhids and larkins; the fauna branch's chasmfiends and skyeels when that branch is in
write(os.path.join(DATA, "tags", "entity_type", "luckspren_hosts.json"), {"replace": False, "values": [
    f"{NS}:santhid", f"{NS}:larkin", {"id": f"{NS}:chasmfiend", "required": False}, {"id": f"{NS}:skyeel", "required": False}]})
write(os.path.join(ASSETS, "particles", "riverspren.json"), {"textures": [f"{NS}:riverspren_{f}" for f in range(4)]})
write(os.path.join(ASSETS, "particles", "warm_steam.json"), {"textures": [f"{NS}:warm_steam"]})
write(os.path.join(DATA, "tags", "worldgen", "biome", "warm_water.json"), {"replace": False, "values":
    [f"{NS}:{b}" for b in ("horneater_foothills", "horneater_peaks")]
    + [f"{NS}:{v}" for v, d in VARIANTS.items() if d["parent"] in ("horneater_foothills", "horneater_peaks")]})
write(os.path.join(ASSETS, "particles", "lifespren.json"), {"textures": [f"{NS}:lifespren"]})
# windspren's other shapes (canon: ribbons of light, but also leaves, little people and other forms, Coppermind):
# frames 4-7 a pale leaf turning over, 8-11 a tiny figure with its arms flung out, skipping
for _f in range(4):
    _w = max(1, [3, 2, 1, 2][_f])                        # the leaf's width as it turns
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for _y in range(3, 13):
        _half = _w * math.sin(math.pi * (_y - 3) / 9)
        for _x in range(16):
            if abs(_x - 7.5) <= _half + 0.4:
                im.putpixel((_x, _y), (226, 238, 255, 220 if abs(_x - 7.5) > _half - 0.6 else 160))
    for _y in range(13, 15):
        im.putpixel((7 + (_f % 2), _y), (226, 238, 255, 200))
    im.save(os.path.join(ASSETS, "textures", "particle", f"windspren_{4 + _f}.png"))
_WF = (  # the figure, 8x8 poses drawn into 16x16 at 2x
    ["...o....", "..ooo...", "++.#.++.", "...#....", "..###...", "..#.#...", ".#...#..", "........"],
    ["...o....", "..ooo..+", ".+.#.++.", "+..#....", "..##....", "..#.#...", "..#..#..", "........"],
    ["...o....", "+.ooo.+.", ".+.#.+..", "...#....", "..###...", ".#...#..", "#.....#.", "........"],
    ["...o....", "..ooo...", ".++#.+..", "...#..+.", "...##...", "..#.#...", "..#.#...", "........"],
)
for _f, _rows in enumerate(_WF):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for _y, _row in enumerate(_rows):
        for _x, _ch in enumerate(_row):
            if _ch != ".":
                _a = 240 if _ch == "o" else 210
                for _dy in (0, 1):
                    for _dx in (0, 1):
                        im.putpixel((2 * _x + _dx, 2 * _y + _dy), (230, 242, 255, _a))
    im.save(os.path.join(ASSETS, "textures", "particle", f"windspren_{8 + _f}.png"))
write(os.path.join(ASSETS, "particles", "windspren.json"), {"textures": [f"{NS}:windspren_{f}" for f in range(12)]})
write(os.path.join(ASSETS, "particles", "rainspren.json"), {"textures": [f"{NS}:rainspren"]})
write(os.path.join(ASSETS, "spren", "nature.json"), {"_comment": "Nature spren round the player on Roshar "
    "(client/NatureSprenFx): spots sampled per tick within radius; chance per spot for each spren; lifespren need at "
    "least lifespren_min_sky_light (0: day and night, as in canon), windspren a wind of at least windspren_min_wind m/s (more in stronger wind, up to x4).",
    "samples_per_tick": 16, "radius": 12, "lifespren_chance": 0.25, "lifespren_min_sky_light": 0,
    "windspren_chance": 0.004, "windspren_min_wind": 6, "rainspren_chance": 0.03,
    "_comment_storms": "Highstorms: windspren crowd the front (canon) from storm_front_lead_ticks before it arrives until "
    "storm_wall_ticks after, windspren_chance x storm_front_windspren_boost in any wind; lifespren gather on plants after "
    "the storm (canon): x after_storm_lifespren_boost for after_storm_ticks, starting storm_riddens_ticks after the front.",
    "storm_front_lead_ticks": 600, "storm_wall_ticks": 100, "storm_front_windspren_boost": 40,
    "storm_riddens_ticks": 3100, "after_storm_ticks": 2400, "after_storm_lifespren_boost": 3,
    "_comment_water": "riverspren_chance: per sampled water block with air above; warm_steam_chance: per spot over water in "
    "a biome tagged stormlight_archive:warm_water (the Horneater lakes).",
    "riverspren_chance": 0.08, "warm_steam_chance": 0.2,
    "_comment_flame": "flamespren get their own close sampling (flamespren_samples_per_tick within flamespren_radius); flamespren_chance: per sampled spot in a fire or over a lit campfire, candle or lava (block tag "
    "flamespren_fires); rainspren_puddle_boost: rainspren_chance is multiplied by this where water lies at or beside the ground",
    "flamespren_chance": 0.6, "rainspren_puddle_boost": 4, "flamespren_samples_per_tick": 48, "flamespren_radius": 6,
    "_comment_wind_shapes": "share of windspren that show as a tumbling leaf and as a little skipping figure; the rest are ribbons",
    "windspren_leaf_share": 0.3, "windspren_figure_share": 0.1,
    "_comment_town": "lifespren_chance is multiplied by town_lifespren_factor where built blocks (block tag town_blocks) lie under or beside the spot",
    "town_lifespren_factor": 0.25})
write(os.path.join(DATA, "tags", "block", "lifespren_plants.json"), {"replace": False, "values":
    [f"{NS}:{n}" for n, v in THIRD_PARTY.items() if v[3] in ("cross", "water_cross", "leaves") and "dead" not in n]
    + [f"{NS}:stonegrass", f"{NS}:rockbud", f"{NS}:vinebud", f"{NS}:vivim"]})
# hasper clusters give haspers (by hand: no shears needed)
write(os.path.join(DATA, "loot_table", "blocks", "hasper_cluster.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:hasper",
                              "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}],
     "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
# breachtree leaves sometimes give cotton (canon: spun into a scratchy cloth); four make a block of white wool
write(os.path.join(DATA, "loot_table", "blocks", "breachtree_leaves.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:breachtree_leaves", "conditions": [SHEARS_OR_SILK]}],
     "conditions": [{"condition": "minecraft:survives_explosion"}]},
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:breachtree_cotton"}],
     "conditions": [{"condition": "minecraft:random_chance", "chance": 0.1}, {"condition": "minecraft:inverted", "term": SHEARS_OR_SILK}]}]})
write(os.path.join(ASSETS, "models", "item", "breachtree_cotton.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/breachtree_cotton"}})
write(os.path.join(DATA, "recipe", "breachtree_cloth.json"), {"type": "minecraft:crafting_shaped", "category": "building",
      "pattern": ["cc", "cc"], "key": {"c": {"item": f"{NS}:breachtree_cotton"}}, "result": {"id": "minecraft:white_wool", "count": 1}})
lang[f"item.{NS}.breachtree_cotton"] = "Breachtree Cotton"
# knobweed and blackbane give their herbs (knobweed sap sometimes, blackbane a leaf or two); the plant itself
# only with shears or silk touch, as for the other plants
for plant, herb, chance, most in (("knobweed", "knobweed_sap", 0.4, 1), ("blackbane", "blackbane_leaf", 1.0, 2),
                                  ("firemoss", "firemoss_pinch", 1.0, 2), ("ridgebark", "ridgebark_strip", 0.7, 2),
                                  ("fourleaf", "fourleaf_sap", 0.5, 1), ("winterwort", "winterwort_oil", 0.4, 1)):
    write(os.path.join(DATA, "loot_table", "blocks", f"{plant}.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{plant}", "conditions": [SHEARS_OR_SILK]}],
         "conditions": [{"condition": "minecraft:survives_explosion"}]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{herb}", "functions": [
            {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": most}}]}],
         "conditions": [{"condition": "minecraft:random_chance", "chance": chance}]}]})
    write(os.path.join(ASSETS, "models", "item", f"{herb}.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{herb}"}})
# truthberry bushes give berries (harmless food) and sometimes a sprig of stalk and leaves to burn
write(os.path.join(DATA, "loot_table", "blocks", "truthberry_bush.json"), {"type": "minecraft:block", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:truthberry_bush", "conditions": [SHEARS_OR_SILK]}],
     "conditions": [{"condition": "minecraft:survives_explosion"}]},
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:truthberries", "functions": [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 3}}]}]},
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:truthberry_sprig"}],
     "conditions": [{"condition": "minecraft:random_chance", "chance": 0.5}]}]})
for it in ("truthberries", "truthberry_sprig"):
    write(os.path.join(ASSETS, "models", "item", f"{it}.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:block/{it}"}})
lang.update({f"item.{NS}.fourleaf_sap": "Fourleaf Sap", f"item.{NS}.winterwort_oil": "Winterwort Oil",
             f"item.{NS}.truthberries": "Truthberries", f"item.{NS}.truthberry_sprig": "Truthberry Sprig"})
lang.update({f"item.{NS}.knobweed_sap": "Knobweed Sap", f"item.{NS}.blackbane_leaf": "Blackbane Leaf",
             f"item.{NS}.firemoss_pinch": "Pinch of Firemoss", f"item.{NS}.ridgebark_strip": "Ridgebark Strip"})
# ------------------------------------------------------------------ shalebark, after the book art (Aaron 2026-12-09)
# Dark rounded plates with pale fringed rims, like bracket fungus on the rock.
# Wild colours stay muted (the bright reds and blues are garden kinds); each kind keeps its hue in the rim and ribs.
def _sb_cols(c):
    lo, mid, hi = (np.array(v, float) for v in RAMPS[f"sb_{c}"])
    plate = lo * 0.55 + np.array([10, 12, 16])            # the plates read dark, a little cool, like the art
    return plate, mid, hi
def shelf_top(c, seed):
    """One shelf seen from above: a dark disc with faint ribs out from the centre, a pale bristly rim, clear outside."""
    r = np.random.default_rng(seed)
    plate, mid, hi = _sb_cols(c)
    y, x = np.mgrid[0:16, 0:16] + 0.5
    dx, dy = (x - 8) / 7.6, (y - 8) / 7.6
    rad, ang = np.hypot(dx, dy), np.arctan2(dy, dx)
    edge = 1 + r.normal(0, 0.035, (16, 16))                # a ragged outline
    out = np.zeros((16, 16, 4))
    body = rad < edge - 0.2
    rim = (rad >= edge - 0.2) & (rad < edge) & (r.random((16, 16)) < 0.85)
    shade = 1 + 0.10 * np.cos(ang * 7 + r.normal(0, 0.3)) * np.clip(rad, 0, 1) + r.normal(0, 0.05, (16, 16))
    col = plate[None, None] * shade[..., None] + (mid - plate)[None, None] * np.clip(rad - 0.5, 0, 1)[..., None] * 0.35
    out[body, :3], out[body, 3] = col[body], 255
    out[rim, :3] = (hi * 0.65 + mid * 0.35)[None] + r.normal(0, 8, (rim.sum(), 1))
    out[rim, 3] = 255
    specks = body & (r.random((16, 16)) < 0.025)            # the pale flecks in the drawing
    out[specks, :3] = hi
    return out
def shelf_edge(c, seed):
    """A shelf's rim from the side: a dark lip over a row of pale bristles, thinning out at the ends."""
    r = np.random.default_rng(seed)
    plate, mid, hi = _sb_cols(c)
    out = np.zeros((16, 16, 4))
    for x in range(16):
        keep = 1 - abs(x - 7.5) / 9
        if r.random() < keep:
            out[0, x] = [*(plate * 1.15 + r.normal(0, 6)), 255]
        if r.random() < keep * 0.9:
            out[1, x] = [*(hi * 0.65 + mid * 0.35 + r.normal(0, 8)), 255]
    return out
def shelf_band(c, seed):
    """A joined wall shelf from above, its outer edge at the top (v 0): a straight pale fringe, dark plate behind."""
    r = np.random.default_rng(seed)
    plate, mid, hi = _sb_cols(c)
    out = np.zeros((16, 16, 4))
    for y in range(8):
        for x in range(16):
            if y == 0 and r.random() > 0.8:
                continue                                       # a ragged fringe
            if y == 0 or (y == 1 and r.random() < 0.35):
                out[y, x] = [*(hi * 0.65 + mid * 0.35 + r.normal(0, 8)), 255]
            else:
                rib = 1 + 0.08 * np.cos(x * 1.4 + y * 0.3) + r.normal(0, 0.05)
                out[y, x] = [*(plate * rib + (mid - plate) * max(0, 2 - y) * 0.12), 255]
                if r.random() < 0.02:
                    out[y, x, :3] = hi
    out[8:] = out[:8]                                          # the lower half repeats, for the underside
    return out
def shelf_end(c, seed):
    """The end of a joined shelf: the left half of the round shelf, the right half running on as a band."""
    disc, band = shelf_top(c, seed), shelf_band(c, seed + 50)
    out = band.copy()
    out[:8, :8] = disc[:8, :8]
    out[8:] = out[:8]
    return out
def shelf_solid(c, seed):
    """Opaque faces for the solid (3D) shelves: the top (dark plate, faint ribs, pale flecks), the rim (a dark lip over a
    pale bristly band, rows 0-3, repeated) and the underside (pale, streaked like gills)."""
    r = np.random.default_rng(seed)
    plate, mid, hi = _sb_cols(c)
    fringe = hi * 0.65 + mid * 0.35
    y, x = np.mgrid[0:16, 0:16]
    top = plate[None, None] * (1 + 0.07 * np.cos(x * 1.2 + y * 0.4)[..., None] + r.normal(0, 0.05, (16, 16, 1)))
    top[r.random((16, 16)) < 0.02] = hi
    lip = np.zeros((16, 16, 3))
    for yy in range(16):
        k = yy % 4
        base = plate * 1.15 if k < 2 else fringe
        lip[yy] = base[None] + r.normal(0, 6 if k < 2 else 9, (16, 1))
    for xx in range(16):                                       # bristles: the fringe ragged into the lip here and there
        if r.random() < 0.3:
            lip[1::4, xx] = fringe + r.normal(0, 8)
    under = (fringe * 0.7 + mid * 0.3)[None, None] * (1 + 0.08 * np.cos(x * 2.1)[..., None] + r.normal(0, 0.04, (16, 16, 1)))
    return top, lip, under
for i, (c, _, _) in enumerate(SHALEBARK_KINDS):
    _t, _l, _u = shelf_solid(c, 3600 + i)
    save(f"shalebark_plate_{c}", _t)
    save(f"shalebark_lip_{c}", _l)
    save(f"shalebark_under_{c}", _u)
    save_rgba(f"shalebark_band_{c}", shelf_band(c, 3500 + i))
    save_rgba(f"shalebark_end_{c}", shelf_end(c, 3100 + i))
    save_rgba(f"shalebark_shelf_{c}", shelf_top(c, 3100 + i))
    save_rgba(f"shalebark_shelf_edge_{c}", shelf_edge(c, 3200 + i))
# ------------------------------------------------------------------ the map screen (client/MapScreen)
# the painted maps (our own renders, no labels baked in) and the labels drawn over them, in each map's own pixels
MAP_TEX = os.path.join(ASSETS, "textures", "gui", "map")
os.makedirs(MAP_TEX, exist_ok=True)
Image.open(os.path.join(GD, "roshar_parchment.jpg")).convert("RGB").save(os.path.join(MAP_TEX, "roshar.png"), optimize=True)
Image.open(os.path.join(SD, "view_sm_render.jpg")).convert("RGB").save(os.path.join(MAP_TEX, "shadesmar.png"), optimize=True)
smv = json.load(open(os.path.join(SD, "sm_view.json")))
# zoom powers (screen px per map px = 2^power) each kind shows between, its size, colour, and whether it is a dot
LABEL_KINDS = {"major": (-3.5, 0.5, 2.6, "ffffff", False), "sea": (-3.5, 1.0, 2.0, "d8ecff", False),
               "region": (-2.0, 2.5, 1.1, "fff4dc", False), "city": (-1.5, 4.5, 1.0, "ffffff", True)}
SM_KINDS = {"m": "major", "s": "sea", "r": "region", "c": "city"}
def labels_of(points, shift=0.0, size=1.0):
    out = []
    for name, kind, x, z in points:
        lo, hi, scale, colour, dot = LABEL_KINDS[kind]
        lo, hi = lo + shift, hi + shift
        out.append({"name": name, "kind": kind, "x": round(x, 1), "z": round(z, 1), "min_zoom": lo, "max_zoom": hi,
                    "scale": round(scale * size, 2), "color": colour, "dot": dot})
    return out
write(os.path.join(ASSETS, "map", "labels.json"), {
    "roshar": {"texture": f"{NS}:textures/gui/map/roshar.png", "width": meta["width"], "height": meta["height"],
               "labels": labels_of([(w["name"], w["kind"], w["x"], w["z"]) for w in meta["waypoints"]
                                    if w["realm"] == "physical"])},
    "shadesmar": {"texture": f"{NS}:textures/gui/map/shadesmar.png", "width": smv["WS"], "height": smv["HS"],
                  "labels": labels_of([(n, SM_KINDS[k], x * smv["WS"] / smv["VSW"], z * smv["HS"] / smv["VSH"])
                                       for n, k, x, z in smv["wp"]], shift=1.5, size=0.6)},
    # the Shattered Plains drawn from the world's own chasms (the server sends them): colours by what a pixel is
    "plains": {"chasm": "ff3a2a1e", "plateau_low": "ffa8916c", "plateau_high": "fff2e4c4", "core": "fffff4d6",
               "rim": "ffb4a07c"},
    "zoom": {"min": -3, "max": 4, "start": -1, "pan_pixels_per_tick": 12, "zoom_millis": 300}})
lang.update({"key.categories.stormlight_archive": "Stormlight Archive",
             "key.stormlight_archive.map_teleport": "Map: teleport to the cursor",
             "screen.stormlight_archive.map.roshar": "Roshar",
             "screen.stormlight_archive.map.shadesmar": "Shadesmar",
             "screen.stormlight_archive.map.coords": "x: %s, z: %s",
             "screen.stormlight_archive.map.tp": "Press '%s' to /tp",
             "screen.stormlight_archive.map.elsewhere": "You are not on Roshar",
             "screen.stormlight_archive.map.widget.zoom_in": "Zoom in",
             "screen.stormlight_archive.map.widget.zoom_out": "Zoom out",
             "screen.stormlight_archive.map.widget.fullscreen": "Fullscreen",
             "screen.stormlight_archive.map.widget.labels": "Toggle labels",
             "screen.stormlight_archive.map.widget.plains": "Toggle the Shattered Plains' chasms",
             "screen.stormlight_archive.map.widget.realm": "Show the other realm",
             "stormlight_archive.configuration.map_teleport_level": "Permission level for teleporting from the map"})

# ------------------------------------------------------------------ creatures (tools/chull.py: rig, skin, sounds)
# Chull growth (entity/ChullGrowth): six stages a molt apart. Each stage takes three times the last (half a day, then
# 1.5, 4.5, 13.5 and 40.5 in-game days of ticking near a player), so the early molts come quickly and an elder is
# about 60 days of growth from a larva. Food lately makes it 1.5x faster, crowding (6 more within 12 blocks) halves it,
# and nothing makes it more than 2x. Each chull's hidden potential is the last stage it can reach: 70% stop as adults,
# 25% at great, 5% can become elders; a calf takes a parent's potential 60% of the time (else a new roll).
CHULL_GROWTH = {
    "stages": [
        {"name": "cremling", "height": 0.35, "health": 6, "armor": 1, "ticks": 12000},
        {"name": "juvenile", "height": 0.8, "health": 14, "armor": 3, "ticks": 36000},
        {"name": "young", "height": 1.3, "health": 26, "armor": 5, "ticks": 108000},
        {"name": "adult", "height": 1.8, "health": 40, "armor": 8, "ticks": 324000},
        {"name": "great", "height": 2.5, "health": 70, "armor": 10, "ticks": 972000},
        {"name": "elder", "height": 3.2, "health": 110, "armor": 12, "ticks": 0}],
    "speed": {"fed": 1.5, "fed_ticks": 24000, "cap": 2.0},
    "crowding": {"radius": 12.0, "count": 6, "factor": 0.5},
    "potential_weights": {"4": 70, "5": 25, "6": 5},
    "inherit_chance": 0.6,
    "wild_stage_weights": {"1": 10, "2": 15, "3": 30, "4": 40, "5": 4, "6": 1},
    "plains_elder_boost": 4.0,
    "molt_ticks": 200, "soft_ticks": 1200, "soft_armor": -6.0, "breed_from_stage": 4,
    # chulls only carry tiny and small gemhearts, even elders (Aaron): the big ones are for chasmfiends
    "gemhearts": [{"stage": 4, "item": f"{NS}:tiny_gemheart", "chance": 0.35},
                  {"stage": 5, "item": f"{NS}:tiny_gemheart", "chance": 1.0},
                  {"stage": 6, "item": f"{NS}:small_gemheart", "chance": 1.0}]}

def paint_items():
    """Drawn here: a shed shell and three gemhearts (a cut gem, bigger and brighter with the stage)."""
    out = os.path.join(ASSETS, "textures", "item")
    os.makedirs(out, exist_ok=True)
    yy, xx = np.mgrid[0:16, 0:16] + 0.5
    def gem(name, r, light, dark):
        img = np.zeros((16, 16, 4), np.uint8)
        d = np.abs(xx - 8) + np.abs(yy - 8.5) * 0.8  # a rhombus
        inside = d < r
        shade = np.clip(1.15 - (xx + yy) / 26 + ((xx - 8) * (yy - 8) < 0) * 0.12, 0, 1)
        col = np.array(dark)[None, None, :] * (1 - shade[..., None]) + np.array(light)[None, None, :] * shade[..., None]
        edge = inside & (d > r - 1.1)
        img[inside, :3] = col[inside]
        img[edge, :3] = (np.array(dark) * 0.6).astype(np.uint8)
        img[inside, 3] = 255
        hl = inside & (np.abs(xx - (8 - r * 0.35)) < 1) & (np.abs(yy - (8.5 - r * 0.35)) < 1)
        img[hl, :3] = 255
        Image.fromarray(img, "RGBA").save(os.path.join(out, name + ".png"))
    def hasper(name, light, dark, open_):
        """A two-shelled hasper: a ridged oval shell, the two halves parted a little when steamed."""
        img = np.zeros((16, 16, 4), np.uint8)
        for half, oy in ((0, -1.2 - open_), (1, 1.2 + open_)):
            d = ((xx - 8) / 5.5) ** 2 + ((yy - 8 - oy) / 2.6) ** 2
            inside = d < 1
            ridge = (np.floor(xx) % 2 == 0)
            col = np.where(ridge[..., None], np.array(dark), np.array(light))
            img[inside, :3] = col[inside]
            img[inside & (d > 0.7), :3] = (np.array(dark) * 0.7).astype(np.uint8)
            img[inside, 3] = 255
        if open_:
            meat = (np.abs(xx - 8) < 3.5) & (np.abs(yy - 8) < 1)
            img[meat] = (232, 186, 150, 255)
        Image.fromarray(img, "RGBA").save(os.path.join(out, name + ".png"))
    hasper("hasper", (150, 118, 118), (70, 46, 52), 0)
    # a whitespine tusk: a curved white fang, its root darker, engraved bands (canon: artisans engrave them)
    img = np.zeros((16, 16, 4), np.uint8)
    for t in np.linspace(0, 1, 200):
        cx, cy = 3 + 9 * t, 13 - 10 * t + 4 * t * t
        w = 2.2 * (1 - t) + 0.4
        m = (xx - cx) ** 2 + (yy - cy) ** 2 < w * w
        shade = 236 - 40 * (1 - t)
        img[m] = (int(shade), int(shade * 0.97), int(shade * 0.9), 255)
    band = (img[..., 3] > 0) & (((xx + yy).astype(int) % 5) == 0)
    img[band, :3] = (img[band, :3] * 0.7).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(os.path.join(out, "whitespine_tusk.png"))
    hasper("steamed_hasper", (196, 140, 110), (110, 66, 52), 1.0)
    def fish(light, dark, eye=True):
        """A little fish lying on a slant: an oval body, a forked tail, a fin on its back."""
        img = np.zeros((16, 16, 4), np.uint8)
        u, v = (xx - 8 + yy - 8) / 1.414, (yy - 8 - (xx - 8)) / 1.414      # along and across the slant
        body = (u / 5.0) ** 2 + (v / 2.2) ** 2 < 1
        tail = (u < -4) & (u > -7) & (np.abs(v) < (-u - 3.5) * 0.9)
        fin = (np.abs(u) < 1.5) & (v < -1.8) & (v > -3.2)
        shade = np.clip(0.5 - v / 5, 0, 1)[..., None]
        col = np.array(dark) * (1 - shade) + np.array(light) * shade
        m = body | tail | fin
        img[m, :3] = col[m]
        img[(tail | fin) & ~body, :3] = (np.array(dark) * 0.8).astype(np.uint8)
        img[m, 3] = 255
        if eye:
            img[5, 11] = (10, 10, 12, 255)
        return img
    Image.fromarray(fish((250, 200, 100), (150, 80, 20)), "RGBA").save(os.path.join(out, "purelake_fish.png"))
    Image.fromarray(fish((214, 160, 100), (120, 70, 40), False), "RGBA").save(os.path.join(out, "cooked_purelake_fish.png"))
    Image.fromarray(fish((200, 210, 90), (70, 110, 30)), "RGBA").save(os.path.join(out, "kolgril.png"))
    Image.fromarray(fish((150, 122, 88), (70, 52, 36)), "RGBA").save(os.path.join(out, "stumpy_cort.png"))
    # the bucket: a plain iron pail drawn here, water in it, a fish leaping out
    img = np.zeros((16, 16, 4), np.uint8)
    pail = (yy > 7) & (yy < 15) & (np.abs(xx - 8) < 4 + (15 - yy) * 0.25)
    img[pail] = (168, 168, 172, 255)
    img[pail & (np.abs(xx - 8) > 3 + (15 - yy) * 0.25)] = (110, 110, 116, 255)
    img[(yy > 7) & (yy < 9) & pail] = (70, 120, 210, 255)
    small = fish((250, 200, 100), (150, 80, 20))
    small = np.array(Image.fromarray(small).resize((10, 10), Image.NEAREST))
    sel = small[..., 3] > 0
    img[0:10, 4:14][sel] = small[sel]
    Image.fromarray(img, "RGBA").save(os.path.join(out, "purelake_fish_bucket.png"))
    gem("tiny_gemheart", 3.4, (150, 230, 170), (20, 90, 50))
    gem("small_gemheart", 5.0, (130, 245, 165), (10, 100, 45))
    img = np.zeros((16, 16, 4), np.uint8)  # the shell: a curved plate with segment lines
    d = ((xx - 8) / 7) ** 2 + ((yy - 9) / 5) ** 2
    inside = d < 1
    v = np.clip(1 - d * 0.5 - (yy - 4) / 30, 0, 1)
    img[inside, 0] = (110 + 80 * v)[inside]
    img[inside, 1] = (90 + 60 * v)[inside]
    img[inside, 2] = (75 + 45 * v)[inside]
    img[inside & (np.abs((xx % 4) - 2) < 0.5)] = (70, 55, 45, 255)
    img[inside, 3] = 255
    Image.fromarray(img, "RGBA").save(os.path.join(out, "chull_molt.png"))
    # a sphere (weather/Highstorms): a glass bead with a cut diamond in it; dun, and infused with Stormlight after a
    # highstorm (glowing white-blue, a halo in the glass); the item model swaps by the "infused" property
    def sphere(name, lit):
        img = np.zeros((16, 16, 4), np.uint8)
        d = np.hypot(xx - 8, yy - 8.5)
        glass = d < 5.6
        rim = glass & (d > 4.6)
        gem = (np.abs(xx - 8) + np.abs(yy - 8.5)) < 2.6
        if lit:
            halo = np.clip(1 - d / 5.6, 0, 1)
            img[glass, 0] = (150 + 90 * halo)[glass]
            img[glass, 1] = (190 + 60 * halo)[glass]
            img[glass, 2] = (225 + 30 * halo)[glass]
            img[glass, 3] = (150 + 105 * halo)[glass]
            img[gem] = (255, 255, 255, 255)
            img[rim] = (120, 170, 215, 255)
        else:
            img[glass] = (150, 160, 168, 120)
            img[rim] = (98, 106, 114, 230)
            shade = np.clip(1.1 - (xx + yy) / 24, 0, 1)
            g = np.stack([150 + 50 * shade, 155 + 50 * shade, 165 + 50 * shade], -1).astype(np.uint8)
            img[gem, :3] = g[gem]
            img[gem, 3] = 255
        hl = glass & (np.abs(xx - 6) < 0.8) & (np.abs(yy - 6) < 0.8)
        img[hl] = (255, 255, 255, 255)
        Image.fromarray(img, "RGBA").save(os.path.join(out, name + ".png"))
    sphere("diamond_mark", False)
    sphere("diamond_mark_infused", True)
    write(os.path.join(ASSETS, "models", "item", "diamond_mark_infused.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/diamond_mark_infused"}})
    write(os.path.join(ASSETS, "models", "item", "diamond_mark.json"),
          {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/diamond_mark"},
           "overrides": [{"predicate": {f"{NS}:infused": 1}, "model": f"{NS}:item/diamond_mark_infused"}]})
    lang[f"item.{NS}.diamond_mark"] = "Diamond Mark"
    lang[f"entity.{NS}.storm_debris"] = "Storm Debris"
    lang[f"death.attack.{NS}.highstorm"] = "%1$s was battered to death by the highstorm"
    lang[f"death.attack.{NS}.highstorm.player"] = "%1$s was battered to death by the highstorm while fighting %2$s"
    lang[f"death.attack.{NS}.storm_debris"] = "%1$s was struck down by debris on the highstorm's wind"
    lang[f"death.attack.{NS}.storm_debris.player"] = "%1$s was struck down by storm debris while fighting %2$s"
    for n, title in (("chull_molt", "Chull Molt"), ("tiny_gemheart", "Tiny Gemheart"),
                     ("small_gemheart", "Small Gemheart")):
        write(os.path.join(ASSETS, "models", "item", f"{n}.json"),
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{n}"}})
        lang[f"item.{NS}.{n}"] = title
paint_items()
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import chull as chull_tool
sound_entries, sound_lang = chull_tool.export(RES)
write(os.path.join(ASSETS, "sounds.json"), sound_entries)
lang.update(sound_lang)
# the chull's numbers (read at startup by entity/CreatureStats), its food (a tag, reloadable)
write(os.path.join(DATA, "creature", "chull.json"), {
    "_comment": "Read at startup (attributes can't change while the game runs). Written by tools/export_mod_data.py.",
    "max_health": 40.0, "movement_speed": 0.16, "armor": 8.0, "knockback_resistance": 0.6, "step_height": 1.0,
    "follow_range": 16.0, "panic_speed": 1.3, "wander_speed": 0.7, "tempt_speed": 1.0, "clack_chance": 0.5,
    "rig_above_height": 2.0, "growth": CHULL_GROWTH})
write(os.path.join(DATA, "tags", "item", "chull_food.json"), {"values": [f"{NS}:rockbud"]})
# the small creatures' numbers (entity/Cremling, Lurg; read at startup as the chull's are). Skyeels: tools/fauna.py
# on the fauna branch (cremlings and lurgs belong in its skyeel_prey tag)
_small = "Read at startup (attributes can't change while the game runs). Written by tools/export_mod_data.py."
write(os.path.join(DATA, "creature", "cremling.json"), {"_comment": _small, "max_health": 2.0, "movement_speed": 0.3,
      "panic_speed": 1.6, "flee_distance": 5.0, "wander_speed": 0.9})
write(os.path.join(DATA, "creature", "marat_disc.json"), {"_comment": _small + " Disc creatures eat Marat grain "
      "(a search radius, one try in hunger_interval ticks while not digesting) and leave a polyp digest_ticks later; "
      "east_bias is the share of wanders aimed east.", "max_health": 6.0, "movement_speed": 0.18, "armor": 4.0,
      "panic_speed": 1.4, "wander_speed": 0.8, "search_radius": 6, "hunger_interval": 60, "digest_ticks": 1200,
      "east_bias": 0.6})
write(os.path.join(DATA, "creature", "whitespine.json"), {"_comment": _small + " Whitespines hunt by scent (follow "
      "range scent_range, no sight needed): players within player_range, minks, and kurls out of their shells; hit, "
      "they call the den in; they hunker still while a highstorm is near.",
      "max_health": 34.0, "movement_speed": 0.25, "armor": 6.0, "attack_damage": 7.0, "charge_speed": 1.35,
      "wander_speed": 0.8, "scent_range": 24.0, "player_range": 14.0})
write(os.path.join(DATA, "loot_table", "entities", "whitespine.json"), {"type": "minecraft:entity", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:whitespine_tusk", "functions": [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]}]})
write(os.path.join(DATA, "creature", "purelake_fish.json"), {"_comment": _small + " Purelake fish swim in schools of "
      "up to school_max; one startled by a player wading (not sneaking) within startle_radius bolts for scatter_ticks at "
      "up to scatter_speed, spread over spray_degrees, and alarms every fish within alarm_radius. A school is of kolgril "
      "(canon: lucky; the catch gives luck and eases aches) at kolgril_chance, of stumpy cort (canon: elusive) at "
      "stumpy_cort_chance; cort flee from stumpy_cort_wariness times as far, and from sneaking waders too.",
      "max_health": 2.0, "school_max": 10, "startle_radius": 4.0, "alarm_radius": 5.0, "scatter_ticks": 16,
      "scatter_speed": 0.12, "spray_degrees": 120.0, "kolgril_chance": 0.05, "stumpy_cort_chance": 0.03,
      "stumpy_cort_wariness": 2.5})
write(os.path.join(DATA, "creature", "cremling_swarm.json"), {"_comment": _small + " Cremling swarms (entity/CremlingSwarms): "
      "in a highstorm's riddens, every check_ticks*2 ticks round each player in cremling country up to batch cremlings come up "
      "between min_distance and radius blocks away, until swarm_cap are about.",
      "check_ticks": 50, "radius": 12.0, "min_distance": 4.0, "batch": 4, "swarm_cap": 12})
write(os.path.join(DATA, "creature", "rat.json"), {"_comment": _small + " Rats bolt from players within flee_distance "
      "and every scavenge_interval ticks look for food lying within scavenge_radius, eating it a bite at a time.",
      "max_health": 4.0, "movement_speed": 0.3, "panic_speed": 1.6, "flee_distance": 6.0, "scavenge_radius": 10.0,
      "scavenge_interval": 40})
lang.update({f"entity.{NS}.rat": "Rat", f"item.{NS}.rat_spawn_egg": "Rat Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "rat_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(DATA, "creature", "gumfrem.json"), {"_comment": _small + " Gumfrem graze in herds, follow and breed "
      "on the chulls' food (tag chull_food), and a grown one drops a tiny gemheart when killed.",
      "max_health": 16.0, "movement_speed": 0.16, "armor": 4.0, "wander_speed": 0.8})
lang.update({f"entity.{NS}.gumfrem": "Gumfrem", f"item.{NS}.gumfrem_spawn_egg": "Gumfrem Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "gumfrem_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(DATA, "creature", "larkin.json"), {"_comment": _small + " Larkins sense infused spheres (loose, or "
      "carried by anyone but their owner) within sense_range and drink one dun at a time, then rest drink_ticks; each "
      "heals drink_heal. A wild larkin handed an infused sphere drinks it and takes to the giver with tame_chance.",
      "max_health": 6.0, "movement_speed": 0.25, "flying_speed": 0.5, "sense_range": 16.0, "drink_ticks": 600,
      "drink_heal": 2.0, "tame_chance": 0.33})
lang.update({f"entity.{NS}.larkin": "Larkin", f"item.{NS}.larkin_spawn_egg": "Larkin Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "larkin_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(DATA, "creature", "santhid.json"), {"_comment": _small + " Santhids keep follow_distance beside the "
      "nearest boat with a player in it within follow_range, and linger within linger_radius of where it left the water for "
      "linger_ticks; a player under water within rescue_range with less than rescue_air_share of their air is taken on "
      "its back (breathing) and swum at carry_speed to the nearest dry column within shore_search, set down within "
      "set_down_distance; whoever kills one has bad luck for unluck_ticks.",
      "max_health": 120.0, "movement_speed": 0.6, "armor": 14.0, "follow_range": 48.0, "follow_distance": 6.0,
      "linger_radius": 12.0, "linger_ticks": 12000, "rescue_range": 16.0, "rescue_air_share": 0.35, "shore_search": 96,
      "carry_speed": 0.18, "set_down_distance": 3.0, "unluck_ticks": 72000})
lang.update({f"entity.{NS}.santhid": "Santhid", f"item.{NS}.santhid_spawn_egg": "Santhid Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "santhid_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(DATA, "creature", "sarpenthyn.json"), {"_comment": _small + " Small sarpenthyn hunt small fish "
      "within hunt_range; while a highstorm is near they grip the bed (unmoved, taking anchored_damage of any hurt).",
      "max_health": 12.0, "movement_speed": 0.9, "attack_damage": 2.0, "strike_speed": 1.3, "hunt_range": 10.0,
      "anchored_damage": 0.25})
write(os.path.join(DATA, "loot_table", "entities", "purelake_fish.json"), {"type": "minecraft:entity", "pools": [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:purelake_fish", "functions": [
        {"function": "minecraft:furnace_smelt", "conditions": [{"condition": "minecraft:entity_properties", "entity": "this",
                                                                "predicate": {"flags": {"is_on_fire": True}}}]}]}]}]})
for _kind, _t in (("smelting", 200), ("smoking", 100), ("campfire_cooking", 600)):
    write(os.path.join(DATA, "recipe", f"cooked_purelake_fish_{_kind}.json"), {"type": f"minecraft:{_kind}", "category": "food",
          "ingredient": {"item": f"{NS}:purelake_fish"}, "result": {"id": f"{NS}:cooked_purelake_fish"}, "experience": 0.35, "cookingtime": _t})
lang.update({f"entity.{NS}.purelake_fish": "Purelake Fish", f"item.{NS}.purelake_fish_spawn_egg": "Purelake Fish Spawn Egg",
             f"item.{NS}.purelake_fish": "Purelake Fish", f"item.{NS}.cooked_purelake_fish": "Cooked Purelake Fish",
             f"item.{NS}.purelake_fish_bucket": "Bucket of Purelake Fish",
             f"item.{NS}.kolgril": "Kolgril", f"item.{NS}.stumpy_cort": "Stumpy Cort",
             f"entity.{NS}.sarpenthyn": "Sarpenthyn", f"item.{NS}.sarpenthyn_spawn_egg": "Sarpenthyn Spawn Egg"})
for _n in ("purelake_fish_spawn_egg", "sarpenthyn_spawn_egg"):
    write(os.path.join(ASSETS, "models", "item", f"{_n}.json"), {"parent": "minecraft:item/template_spawn_egg"})
for _n in ("purelake_fish", "cooked_purelake_fish", "purelake_fish_bucket", "kolgril", "stumpy_cort"):
    write(os.path.join(ASSETS, "models", "item", f"{_n}.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/{_n}"}})
write(os.path.join(DATA, "creature", "mink.json"), {"_comment": _small + " Minks hunt cremlings and lurgs, pick hasper "
      "clusters within forage_radius (one look every forage_interval ticks), bolt from players within flee_distance, and "
      "den up (hidden, unharmed) while a highstorm is near.",
      "max_health": 6.0, "movement_speed": 0.34, "attack_damage": 2.0, "panic_speed": 1.6, "chase_speed": 1.4,
      "flee_distance": 7.0, "forage_radius": 8, "forage_interval": 100})
write(os.path.join(DATA, "creature", "songling.json"), {"_comment": _small + " Songlings (block/SonglingBlock): a beat "
      "every beat_ticks while a player is within hear_radius (else they check every idle_ticks), each its own 8-beat "
      "rhythm and pitches between pitch_low and pitch_high; quiet with anyone within quiet_radius.",
      "beat_ticks": 4, "idle_ticks": 60, "hear_radius": 20, "quiet_radius": 3, "volume": 0.35, "pitch_low": 1.2, "pitch_high": 1.9})
write(os.path.join(DATA, "creature", "hasper.json"), {"_comment": _small + " Hasper clusters (block/HasperBlock): on a "
      "random tick in the rain a cluster spreads with spread_chance until crowd_max clusters stand within crowd_radius; "
      "in the dry one dies with dry_die_chance while more than dry_keep are near.",
      "spread_chance": 0.35, "crowd_radius": 3, "crowd_max": 10, "dry_die_chance": 0.05, "dry_keep": 2})
write(os.path.join(DATA, "creature", "prickleshell.json"), {"_comment": _small + " A prickleshell pulls in under its "
      "spines for a coming highstorm or a person within tuck_distance (and when struck); tucked it takes "
      "shell_damage_reduction less harm. Whoever strikes it from within prick_reach takes spine_damage.",
      "max_health": 10.0, "movement_speed": 0.14, "armor": 4.0, "tuck_distance": 3.0, "shell_damage_reduction": 0.6,
      "prick_reach": 3.0, "spine_damage": 1.5})
lang.update({f"entity.{NS}.prickleshell": "Prickleshell", f"item.{NS}.prickleshell_spawn_egg": "Prickleshell Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "prickleshell_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(DATA, "creature", "kurl.json"), {"_comment": _small + " A kurl tucks into its shell for a coming "
      "highstorm or a person within tuck_distance (fathers by their clutch fight instead); tucked it takes "
      "shell_damage_reduction less harm. father_chance of natural spawns lay a clutch and guard it (guard_radius); a "
      "clutch hatches hatch_min-hatch_max young on a random tick with hatch_chance.",
      "max_health": 14.0, "movement_speed": 0.18, "armor": 6.0, "attack_damage": 3.0, "charge_speed": 1.3,
      "wander_speed": 0.7, "tuck_distance": 5.0, "scared_ticks": 100, "shell_damage_reduction": 0.75,
      "father_chance": 0.35, "guard_radius": 6, "hatch_chance": 0.02, "hatch_min": 2, "hatch_max": 4})
write(os.path.join(DATA, "creature", "lurg.json"), {"_comment": _small, "max_health": 3.0, "movement_speed": 0.25,
      "panic_speed": 1.5, "flee_distance": 4.0, "hop_interval": 6})
# big chulls (over two blocks): the shared large navigation (ringbearer_api navigation/SizeProfile)
write(os.path.join(DATA, "ringbearer", "navigation", "chull.json"), {
    "min_height": 2.0, "step": 1.0, "crush": f"#{NS}:chull_crushes", "turn": 6.0, "sync_path": True})
write(os.path.join(DATA, "tags", "block", "chull_crushes.json"), {"values": [
    "#minecraft:leaves", "#minecraft:flowers", "minecraft:short_grass", "minecraft:tall_grass", "minecraft:fern",
    "minecraft:dead_bush", "minecraft:moss_carpet", f"{NS}:rock_moss_carpet", f"{NS}:rockbud", f"{NS}:crem_layer", f"{NS}:azish_scrub",
    f"{NS}:dead_prickletac", f"{NS}:shalebark_fan_rose", f"{NS}:shalebark_fan_ember", f"{NS}:shalebark_fan_gold",
    f"{NS}:shalebark_fan_blue", f"{NS}:chasmvine"]})
# chulls pull carts with the harness mod (data only: read if that mod is installed)
write(os.path.join(RES, "data", "ringbearer_harness", "draught", "stormlight_chull.json"), {
    "entities": [f"{NS}:chull"], "tow_point": [0.0, 0.8, 1.4], "min_gap": 0.5, "max_gap": 3.0, "max_pull": 900.0,
    "max_push": 400.0, "stiffness_hz": 1.0, "damping_ratio": 0.6, "smoothing_hz": 3.0, "slack": 1.0,
    "break_distance": 10.0})
lang.update({f"entity.{NS}.chull": "Chull", f"item.{NS}.chull_spawn_egg": "Chull Spawn Egg"})
lang.update({f"entity.{NS}.cremling": "Cremling", f"item.{NS}.cremling_spawn_egg": "Cremling Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "cremling_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
lang.update({f"entity.{NS}.lurg": "Lurg", f"item.{NS}.lurg_spawn_egg": "Lurg Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "lurg_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
lang.update({f"entity.{NS}.whitespine": "Whitespine", f"item.{NS}.whitespine_spawn_egg": "Whitespine Spawn Egg",
             f"item.{NS}.whitespine_tusk": "Whitespine Tusk"})
write(os.path.join(ASSETS, "models", "item", "whitespine_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(ASSETS, "models", "item", "whitespine_tusk.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NS}:item/whitespine_tusk"}})
lang.update({f"entity.{NS}.mink": "Mink", f"item.{NS}.mink_spawn_egg": "Mink Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "mink_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
lang.update({f"entity.{NS}.kurl": "Kurl", f"item.{NS}.kurl_spawn_egg": "Kurl Spawn Egg", f"block.{NS}.kurl_eggs": "Kurl Eggs"})
write(os.path.join(ASSETS, "models", "item", "kurl_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
lang.update({f"entity.{NS}.marat_disc": "Marat Disc", f"item.{NS}.marat_disc_spawn_egg": "Marat Disc Spawn Egg"})
write(os.path.join(ASSETS, "models", "item", "marat_disc_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})
write(os.path.join(ASSETS, "models", "item", "chull_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})

lang[f"block.{NS}.frostleaf_fallen"] = "Fallen Frostleaf"
write(os.path.join(ASSETS, "lang", "en_us.json"), dict(sorted(lang.items())))
print("wrote", RES)
# no biome leaves here with a colour clash (the rules: tools/biome_colours.py)
import biome_colours
_, _clashes = biome_colours.check(MOD, VARIANT_PARENT)
_clashes = [f"{b}: {rule} ({what})" for b, fs in _clashes.items() for rule, _, what in fs]
assert not _clashes, "biome colours clash (tools/biome_colours.py):\n  " + "\n  ".join(_clashes)
