#!/usr/bin/env python3
"""
Turns the LOTR export (converter/export/*.json, written by the 1.7.10 exporter in CI) plus the LOTR jar's textures and
lang files into the 1.21.1 port's generated resources:

  lotr/src/generated/resources/lotr_port/content/   block, item and creative tab lists the mod registers from
  lotr/src/generated/resources/assets/lotr_port/     blockstates, models, textures, lang files
  lotr/src/generated/resources/data/                 recipes, loot tables, tags, Middle-earth world gen (world.py)
  lotr/src/generated/resources/lotr_port/map/        the Middle-earth biome map (world.py)
  lotr/src/generated/resources/data/lotr_port/faction/  LOTR's factions (factions.py)
  converter/idtable.json                              old id + metadata -> new id (for structures and saves later)
  converter/report.json                               everything that was skipped or guessed

Run from the repo root: python3 converter/generate.py
"""
import collections
import io
import json
import os
import shutil
import struct
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from assets import NS, Jar, Textures, id_from_name, snake, write_json  # noqa: E402
import vanilla  # noqa: E402
import vessels  # noqa: E402
from world import World  # noqa: E402
from factions import FactionData  # noqa: E402
from npcs import Npcs  # noqa: E402
from structures import Structures  # noqa: E402
from quests import Quests  # noqa: E402
from colonies import Colonies  # noqa: E402
from saplings import Saplings  # noqa: E402
from classfile import ClassFile  # noqa: E402
from armor_models import ArmorModels  # noqa: E402
from create_compat import CreateCompat  # noqa: E402
from sounds import Sounds  # noqa: E402
from extra import Extra  # noqa: E402
from drinks import Drinks  # noqa: E402
from machines import Machines
from farming import Farming  # noqa: E402
from ores import Ores  # noqa: E402
from thrown import Thrown  # noqa: E402
from mounts import Mounts  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
EXPORT = os.path.join(ROOT, "converter", "export")
OUT = os.path.join(ROOT, "lotr", "src", "generated", "resources")
ASSETS = os.path.join(OUT, "assets", NS)
DATA = os.path.join(OUT, "data")

SKIP_ITEMS = {"lotr:item.spawnEgg", "lotr:item.structureSpawner"}  # NPC and structure phases
# LOTR items that modern Minecraft has itself (1.7.10 had no mutton): use the vanilla item everywhere.
VANILLA_ITEMS = {"lotr:item.muttonRaw": "minecraft:mutton", "lotr:item.muttonCooked": "minecraft:cooked_mutton",
                # LOTR made these from vanilla horse armor (templateItem)
                "lotr:item.horseArmorIron": "minecraft:iron_horse_armor",
                "lotr:item.horseArmorGold": "minecraft:golden_horse_armor",
                "lotr:item.horseArmorDiamond": "minecraft:diamond_horse_armor"}
TAB_MAP = {"buildingBlocks": "blocks", "redstone": "util"}  # LOTR things LOTR put in vanilla tabs
SKIP_TABS = {"spawning"}
REQUIRES_TOOL = {"rock", "iron", "anvil"}
CUTOUT = "minecraft:cutout"
# the blocks LotrBlocks makes PieBlocks (behaviors.json "pie"): eaten a slice at a time, a model per bite
with open(os.path.join(ROOT, "lotr", "src", "main", "resources", "lotr_port", "content", "behaviors.json"),
          encoding="utf-8") as _f:
    PIES = set(json.load(_f)["pie"].values())


def load(name):
    with open(os.path.join(EXPORT, name), encoding="utf-8") as f:
        return json.load(f)


# LOTR blocks whose metadata 2-5 says which way the front faces, like a furnace.
FACING_CLASSES = {"LOTRBlockForgeBase", "LOTRBlockHobbitOven", "LOTRBlockBarrel", "LOTRBlockKebabStand",
                  "LOTRBlockChest", "LOTRBlockMillstone", "LOTRBlockDartTrap", "LOTRBlockSignCarved",
                  "LOTRBlockSpawnerChest", "LOTRBlockUnsmeltery"}


# LOTR's melee weapon families, most specific first (a pike is a long polearm is a polearm is a sword).
WEAPON_TYPES = (("LOTRItemLance", "lance"), ("LOTRItemPike", "pike"), ("LOTRItemPolearmLong", "long_polearm"),
                ("LOTRItemTrident", "trident"), ("LOTRItemPolearm", "polearm"), ("LOTRItemSpear", "spear"),
                ("LOTRItemDagger", "dagger"), ("LOTRItemSauronMace", "hammer"), ("LOTRItemHammer", "hammer"),
                ("LOTRItemBattleaxe", "battleaxe"), ("LOTRItemBalrogWhip", "whip"))
# 1.7.10 LOTR: a player's melee attack takes LOTRWeaponStats.basePlayerMeleeTime / speed factor ticks, a mob's
# baseMobMeleeTime / speed factor; reach is 3 blocks x the reach factor. Read from LOTRWeaponStats' fields would need
# the running game, so these two are the class's constants (bipush 15 / bipush 20 in its <clinit>).
LOTR_PLAYER_MELEE_TICKS = 15
LOTR_MOB_MELEE_TICKS = 20
# LOTRItemDagger.applyStandardPoison (daggers, bolts, darts): n = 1 + 2 x difficulty, Poison I for n to 2n - 1
# seconds. A 1.21 arrow carries a fixed effect, so poisoned arrows and bolts take the normal-difficulty middle (7 s).
LOTR_POISON = {"base_seconds": 1, "per_difficulty": 2, "arrow_ticks": 140}
# Only plain swords sweep (1.9's sweeping edge; LOTR had none). Daggers, spears, polearms and hammers hit one target.
SWEEPING_WEAPONS = {"sword", "battleaxe"}
# Extra sweeping_damage_ratio (player attribute; a sweep hits for 1 + ratio x damage). Battleaxes cleave harder than
# swords: +0.5 is Sweeping Edge II's worth on top (Aaron, 2026-11-04).
SWEEP_RATIO = {"battleaxe": 0.5}
# Armor toughness (1.9; LOTR had none). Mithril like netherite, dwarven like diamond (Aaron, 2026-11-04).
ARMOR_TOUGHNESS = {"mithril": 3.0, "dwarven": 2.0, "blue_dwarven": 2.0}
# LOTR draws icons in folders large/ (2x) and large2/ (3x) at that scale in the hand (LOTRRenderLargeItem).
LARGE_ICON_FOLDERS = (("large2", 3), ("large", 2))


# Armor items whose texture is their own file in assets/lotr/armor/ (no _1/_2 layers): item id -> file stem.
ITEM_ARMOR = {"dalish_gambeson": "gambeson_dale", "dol_amroth_gambeson": "gambeson_dolAmroth",
              "gondorian_gambeson": "gambeson_gondor", "lamedon_jacket": "jacket_lamedon",
              "lebennin_gambeson": "gambeson_lebennin", "dol_amroth_chaps": "gambeson_dolAmrothLegs",
              "leather_hat": "hat", "party_hat": "partyhat"}
# Armor items with a texture that doesn't follow the item's material (LOTRItemHaradTurban.getArmorTexture).
FIXED_ARMOR = {"helmetHaradRobes": "harad_turban"}
# LOTR dyes its hats; these are the undyed colours (leather brown, a festive red).
HAT_TINTS = {"leather_hat": (0x68, 0x4A, 0x36), "party_hat": (0xC8, 0x3A, 0x3A)}


def armor_extras(jar):
    """LOTRMod item field -> (LOTRMaterial constant, extra) for every `new LOTRItemArmor(material, slot, "extra")` in
    LOTRMod's bytecode (getstatic LOTRMaterial.X ... ldc "extra" ... invokespecial <init> ... putstatic LOTRMod.f)."""
    cf = ClassFile(jar.read("lotr/common/LOTRMod.class"))
    lengths = {0x10: 2, 0x12: 2, 0x15: 2, 0x16: 2, 0x17: 2, 0x18: 2, 0x19: 2, 0x36: 2, 0x37: 2, 0x38: 2, 0x39: 2,
               0x3A: 2, 0xA9: 2, 0xBC: 2, 0xB9: 5, 0xBA: 5, 0xC5: 4}
    out = {}
    for code in cf.methods.values():
        if not code:
            continue
        i, last, mat, pending = 0, None, None, None
        while i < len(code):
            op = code[i]
            ref = struct.unpack(">H", code[i + 1:i + 3])[0] if i + 3 <= len(code) else 0
            if op == 0x12:
                last = cf.constant(code[i + 1])
            elif op == 0x13:
                last = cf.constant(ref)
            elif op == 0xB2:
                owner, name, _ = cf.ref_full(ref)
                if owner == "lotr/common/item/LOTRMaterial":
                    mat = name
            elif op == 0xB7:
                owner, name, desc = cf.ref_full(ref)
                if name == "<init>" and desc == "(Llotr/common/item/LOTRMaterial;ILjava/lang/String;)V":
                    pending = (mat, last) if isinstance(last, str) and mat else None
            elif op == 0xB3:
                owner, name, _ = cf.ref_full(ref)
                if owner == "lotr/common/LOTRMod" and pending:
                    out[name] = pending
                pending = None
            elif op in (0xAA, 0xAB):
                break  # no switches among the item constructions; stop rather than misread the padding
            i += lengths.get(op, 3 if op in (0x11, 0x13, 0x14, 0x84, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xBB,
                                             0xBD, 0xC0, 0xC1, 0xC6, 0xC7) or 0x99 <= op <= 0xA8 else 1)
    return out


def tint(img, rgb):
    """Multiplies an image by a colour, as LOTR's dyed hats are drawn."""
    r, g, b, a = img.split()
    r = r.point(lambda x: x * rgb[0] // 255)
    g = g.point(lambda x: x * rgb[1] // 255)
    b = b.point(lambda x: x * rgb[2] // 255)
    return Image.merge("RGBA", (r, g, b, a))


class Gen:
    def __init__(self):
        self.report = collections.defaultdict(list)
        self.jar = Jar()
        self.tex = Textures(self.jar, ASSETS, self.report)
        self.lang_en = self.jar.lang("en_US")
        self.used = set()
        self.hidden = set()  # blocks with no item
        self.tables = {}  # old table id ("gondorianCraftingTable") -> new block id
        self.idtable = {}  # "lotr:tile.rock#1" -> "lotr_port:gondor_rock"
        self.old_to_new = collections.defaultdict(list)  # "lotr:tile.rock" -> [new ids]
        self.blocks = []  # content entries
        self.armor_extras = None  # LOTRMod field -> (LOTRMaterial name, texture extra), see armor_extra_texture
        self.items = []
        self.lang = collections.defaultdict(dict)  # code -> key -> text
        self.unloc = {}  # new id -> old unlocalized key (for other languages)
        self.tags = collections.defaultdict(set)  # "minecraft:block/mineable/pickaxe" -> ids
        self.recipe_count = 0
        self.tab_after = {}
        self.pending_vessels = []  # vessels met before the water mug got its id
        self.melee = self.weapon_tables()
        self.drinks = Drinks(self, EXPORT, ASSETS, DATA, os.path.join(OUT, NS, "content"))

    def weapon_tables(self):
        """LOTR's per-class melee speed, reach and knockback tables, read from LOTRWeaponStats' static initialiser
        (registerMeleeSpeed(LOTRItemDagger.class, 1.5F) ...)."""
        out = {"registerMeleeSpeed": {}, "registerMeleeReach": {}, "registerMeleeExtraKnockback": {}}
        cf = ClassFile(self.jar.read("lotr/common/item/LOTRWeaponStats.class"))
        for name, args in cf.static_calls():
            if name in out and len(args) == 2 and isinstance(args[0], tuple):
                out[name][args[0][1].split("/")[-1]] = round(args[1], 3)
        return out

    def class_stat(self, chain, table, default):
        for c in chain:
            if c in self.melee[table]:
                return self.melee[table][c]
        return default

    # ------------------------------------------------------------------ names

    def english(self, unlocalized, fallback):
        if unlocalized and unlocalized + ".name" in self.lang_en:
            return self.lang_en[unlocalized + ".name"]
        return fallback

    def claim(self, name, old_base, suffix=None):
        base = id_from_name(name) or snake(old_base)
        new = base
        if new in self.used:
            new = f"{base}_{suffix}" if suffix else f"{base}_{snake(old_base)}"
        n = 2
        while new in self.used:
            new = f"{base}_{n}"
            n += 1
        self.used.add(new)
        return new

    def map_id(self, old, meta, new):
        self.idtable[f"{old}#{meta}"] = f"{NS}:{new}"
        self.old_to_new[old].append(f"{NS}:{new}")

    # ------------------------------------------------------------------ items

    def do_items(self):
        self.items_by_old = {}
        for it in load("items.json"):
            self.items_by_old[it["id"]] = it
            if it["id"] in SKIP_ITEMS:
                self.report["skipped_items"].append(it["id"])
                continue
            if it["id"] in VANILLA_ITEMS:
                self.idtable[f"{it['id']}#0"] = VANILLA_ITEMS[it["id"]]
                self.old_to_new[it["id"]].append(VANILLA_ITEMS[it["id"]])
                continue
            variants = it["variants"]
            names = {self.english(v.get("unlocalized"), v.get("name")) for v in variants}
            if len(variants) > 1 and len(names) == 1:
                # Same name for every meta (drink strengths, vessel states): one item; the state becomes data later.
                for v in variants[1:]:
                    self.report["merged_item_metas"].append(f"{it['id']}#{v['meta']}")
                variants = variants[:1]
            for v in variants:
                self.item(it, v)
        water = self.idtable.get("lotr:item.mugWater#0")
        for e in self.pending_vessels:
            if water:
                e["fills"] = water.split("[")[0]

    def item(self, it, v):
        old_base = it["id"].split(".", 1)[1]
        name = self.english(v.get("unlocalized"), v.get("name")) or old_base
        new = self.claim(name, old_base if v["meta"] == 0 else f"{old_base}_{v['meta']}")
        self.map_id(it["id"], v["meta"], new)
        classes = {c.split(".")[-1] for c in it["classes"]}
        e = {"id": new}
        kind = "item"
        for cls, k in (("ItemSword", "sword"), ("ItemPickaxe", "pickaxe"), ("ItemAxe", "axe"),
                       ("ItemSpade", "shovel"), ("ItemHoe", "hoe"), ("ItemArmor", "armor"),
                       ("LOTRItemRedBook", "red_book")):
            if cls in classes and (k != "armor" or "armor" in it):
                kind = k
                break
        chain = [c.split(".")[-1] for c in it["classes"]]
        if kind == "item":
            if "LOTRItemCrossbow" in chain:
                kind = "crossbow"
            elif "ItemBow" in chain:
                kind = "bow"
            elif "LOTRItemCrossbowBolt" in chain:
                kind = "bolt"
            elif "LOTRItemArrowPoisoned" in chain:
                kind = "arrow"
            elif "LOTRItemCommandHorn" in chain or "LOTRItemConquestHorn" in chain:
                kind = "horn"
            elif "LOTRItemHobbitPipe" in chain:
                kind = "pipe"
            elif chain[0] == "LOTRItemVessel":
                kind = "vessel"  # empty mugs, goblets, cups: fill with water (lotr:item.mugWater)
        e["kind"] = kind
        if kind == "vessel":
            water = self.idtable.get("lotr:item.mugWater#0")
            if water:
                e["fills"] = water.split("[")[0]
            else:
                self.pending_vessels.append(e)
        if it.get("maxDamage", 0) > 0 and not it.get("hasSubtypes"):
            e["durability"] = it["maxDamage"]
        else:
            e["stack"] = v.get("maxStack") or 64
        if it.get("enchantability"):
            e["enchant"] = it["enchantability"]
        dmg = v.get("attributes", {}).get("generic.attackDamage")
        if dmg is not None:
            e["damage"] = round(dmg, 2)
        levels = list(v.get("toolClasses", {}).values())
        level = max(levels) if levels else 2
        e["level"] = level
        e["speed"] = {0: 2.0, 1: 4.0, 2: 6.0, 3: 8.0}.get(level, 9.0)
        if kind == "sword":
            e["weapon"] = self.melee_weapon(it, v, chain)
        elif kind in ("bow", "crossbow"):
            e["ranged"] = self.ranged_weapon(it, v)
        if kind == "bolt":
            self.tags[f"{NS}:item/crossbow_bolts"].add(new)
        if (v.get("weapon") or {}).get("poisoned") or (kind in ("sword", "bolt", "arrow") and "oisoned" in it["id"]):
            e["poison"] = dict(LOTR_POISON)
        if "armor" in it:
            a = it["armor"]
            mat = snake(a["material"].replace("LOTR_", "")) or "armor"
            slot = ["head", "chest", "legs", "feet"][a["slot"]]
            texture = self.item_armor_texture(new, slot, old_base) or self.armor_texture(mat)
            e["armor"] = {"slot": slot, "defense": a["defense"], "material": mat, "texture": texture}
            if mat in ARMOR_TOUGHNESS:
                e["armor"]["toughness"] = ARMOR_TOUGHNESS[mat]
        food = v.get("food")
        if food and food.get("heal") is not None:
            e["food"] = {"nutrition": food["heal"], "saturation": food.get("saturation") or 0.3}
        self.items.append(e)
        self.unloc[new] = (v.get("unlocalized") or "") + ".name"
        self.lang["en_us"][f"item.{NS}.{new}"] = name

        if self.drinks.is_drink(it["id"]) and self.drinks.models(new, next((i for i in v.get("icons", []) if i), None)):
            return  # the drink in each vessel (drinks.py)
        icons = []
        for i in v.get("icons", []):
            if not i:
                continue
            got = self.tex.item(i)
            if not got and i.endswith("_mug"):
                # Drinks are drawn as the empty vessel with the drink's liquid on top.
                liquid = i.split("/")[-1][:-len("_mug")] + "_liquid"
                icons += [x for x in (self.tex.item("lotr:mug"), self.tex.item("lotr:" + liquid)) if x]
                continue
            if got:
                icons.append(got)
        if not icons:
            self.report["items_without_texture"].append(new)
            icons = ["minecraft:item/barrier"]
        parent = "minecraft:item/handheld" if it.get("full3D") or kind in ("sword", "pickaxe", "axe", "shovel",
                                                                             "hoe") else "minecraft:item/generated"
        raw = next((i for i in v.get("icons", []) if i), None)
        self.item_models(new, kind, icons, parent, raw)

    def melee_weapon(self, it, v, chain):
        """
        1.7.10 LOTR had no attack cooldown: a weapon's speed was LOTR's own timer (15 ticks for a sword, divided by the
        class's speed factor), and reach was 3 blocks times a reach factor. 1.21 has both as attributes: attack speed
        is attacks per second (20 / ticks; vanilla swords 1.6), reach is player.entity_interaction_range (base 3).
        Exported numbers (LOTRWeaponStats read in the running game) win; the class tables are the fallback.
        """
        typ = next((t for c, t in WEAPON_TYPES if c in chain), "sword")
        ex = v.get("weapon") or {}
        speed = ex.get("meleeSpeed", self.class_stat(chain, "registerMeleeSpeed", 1.0))
        reach = ex.get("meleeReach", self.class_stat(chain, "registerMeleeReach", 1.0))
        knock = ex.get("knockback", self.class_stat(chain, "registerMeleeExtraKnockback", 0))
        if not ex:
            self.report["weapon_stats_from_class_tables"].append(it["id"])
        ticks = ex.get("playerTicks") or max(1, round(LOTR_PLAYER_MELEE_TICKS / speed))
        mob_ticks = ex.get("mobTicks") or max(1, round(LOTR_MOB_MELEE_TICKS / speed))
        return {"type": typ, "attack_speed": round(20 / ticks, 3), "lotr_ticks": ticks, "mob_ticks": mob_ticks,
                "reach": round(3.0 * (reach - 1.0), 3), "knockback": knock, "sweep": typ in SWEEPING_WEAPONS,
                "sweep_ratio": SWEEP_RATIO.get(typ, 0.0)}

    def ranged_weapon(self, it, v):
        """Draw time (ticks to full power; vanilla bows 20) and arrow damage factor of a LOTR bow or crossbow, from
        the export. Until the exporter has run with weapon stats, vanilla's numbers stand in."""
        ex = v.get("weapon") or {}
        if "drawTime" not in ex:
            self.report["ranged_stats_defaulted"].append(it["id"])
        return {"draw_time": ex.get("drawTime", 20), "damage_factor": round(ex.get("damageFactor", 1.0), 3)}

    def large_icon(self, icon):
        """LOTR's bigger in-hand icon for a texture name, with its scale, or None."""
        if not icon or not icon.startswith("lotr:"):
            return None
        path = icon.split(":", 1)[1]
        for folder, scale in LARGE_ICON_FOLDERS:
            if self.jar.has(f"assets/lotr/textures/items/{folder}/{path}.png"):
                return self.tex.item(f"lotr:{folder}/{path}"), scale, folder, path
        return None

    def item_models(self, new, kind, icons, parent, raw_icon):
        """
        The item model. LOTR draws many weapons (and bows' pull frames) with a bigger icon in the hand, scaled 2x or 3x
        about the item's centre: those get NeoForge's separate_transforms model, the small icon in the GUI, on the
        ground and in frames, and the big one (on lotr_port:item/large_<n>x, vanilla handheld scaled) elsewhere.
        """
        small = {"parent": parent, "textures": {f"layer{i}": t for i, t in enumerate(icons)}}
        large = self.large_icon(raw_icon)

        def model(layer0_large, small_model):
            if not large:
                return small_model
            # gui_light: a model with no parent defaults to "side" (block) lighting, which drew these icons dark
            return {"loader": "neoforge:separate_transforms", "gui_light": "front",
                    "base": {"parent": f"{NS}:item/large_{large[1]}x", "textures": {"layer0": layer0_large}},
                    "perspectives": {p: small_model for p in ("gui", "ground", "fixed")}}

        top = model(large[0] if large else None, small)
        if kind in ("bow", "crossbow"):
            frames = []
            if large:
                for n in range(3):
                    t = self.tex.item(f"lotr:{large[2]}/{large[3]}_pull_{n}")
                    if t:
                        frames.append(model(t, small))
            elif raw_icon:
                for n in range(3):
                    t = self.tex.item(f"{raw_icon}_pull_{n}")
                    if t:
                        frames.append({"parent": parent, "textures": {"layer0": t}})
            if frames:
                overrides = []
                for n, (f, pull) in enumerate(zip(frames, (0.0, 0.65, 0.9))):
                    name = f"{new}_pulling_{n}"
                    write_json(os.path.join(ASSETS, "models", "item", name + ".json"), f)
                    pred = {"minecraft:pulling": 1}
                    if pull:
                        pred["minecraft:pull"] = pull
                    overrides.append({"predicate": pred, "model": f"{NS}:item/{name}"})
                if kind == "crossbow":
                    overrides.append({"predicate": {"minecraft:charged": 1},
                                      "model": f"{NS}:item/{new}_pulling_{len(frames) - 1}"})
                top["overrides"] = overrides
            else:
                self.report["bows_without_pull_frames"].append(new)
        if large:
            self.report["large_in_hand_icons"].append(f"{new} ({large[2]})")
        write_json(os.path.join(ASSETS, "models", "item", new + ".json"), top)

    def armor_texture(self, mat):
        """Copies armor/<name>_1.png and _2.png to the 1.21.1 armor layer paths."""
        for cand in (mat, mat.replace("_", ""), mat.split("_")[0]):
            for src_name in self.armor_sources(cand):
                if src_name:
                    for layer in (1, 2):
                        src = src_name.replace("_1.png", f"_{layer}.png")
                        if self.jar.has(src):
                            dst = os.path.join(ASSETS, "textures", "models", "armor", f"{mat}_layer_{layer}.png")
                            os.makedirs(os.path.dirname(dst), exist_ok=True)
                            with open(dst, "wb") as f:
                                f.write(self.jar.read(src))
                    return mat
        self.report["armor_without_texture"].append(mat)
        return mat

    def item_armor_texture(self, item, slot, old_field=None):
        """
        Armor whose LOTR texture is per item, not per material: the gambesons and jacket (one armor/<name>.png already
        in the vanilla layer layout) and the hats (LOTR's own hat models, ported by armor_models.py, so the texture
        keeps LOTR's layout, tinted the colour LOTR dyes it). Returns the texture name (the item id), or None.
        """
        src = ITEM_ARMOR.get(item) or self.armor_extra_texture(old_field)
        if src is None or not self.jar.has(f"assets/lotr/armor/{src}.png"):
            return None
        img = Image.open(io.BytesIO(self.jar.read(f"assets/lotr/armor/{src}.png"))).convert("RGBA")
        if item in HAT_TINTS:
            # drawn on LOTR's own hat model (armor_models.py), so the texture keeps LOTR's layout; LOTR dyes it
            img = tint(img, HAT_TINTS[item])
        layer = 2 if slot == "legs" else 1
        dst = os.path.join(ASSETS, "textures", "models", "armor", f"{item}_layer_{layer}.png")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        img.save(dst)
        return item

    def armor_extra_texture(self, field):
        """
        LOTR's helmets with their own models (winged, crested, warlord...), the Dol Amroth winged body, the Harnedor and
        Gulf bodies and the dwarven silver/gold/mithril sets are built as new LOTRItemArmor(material, slot, extra), and
        LOTRItemArmor.getArmorTexture then draws them from armor/<material>_<extra>.png instead of the material's
        layers. Their models' extra boxes only have UVs in that file, so the material texture shows them broken.
        """
        if field is None:
            return None
        if self.armor_extras is None:
            self.armor_extras = armor_extras(self.jar)
        if field in FIXED_ARMOR:
            return FIXED_ARMOR[field]
        if field not in self.armor_extras:
            return None
        mat, extra = self.armor_extras[field]
        return f"{mat.lower()}_{extra}"

    def armor_sources(self, cand):
        want = cand.replace("_", "").lower()
        for n in self.jar.names:
            if n.startswith("assets/lotr/armor/") and n.endswith("_1.png"):
                stem = n[len("assets/lotr/armor/"):-len("_1.png")]
                if stem.replace("_", "").lower() == want:
                    yield n

    # ------------------------------------------------------------------ blocks

    def kind(self, b):
        c = " ".join(x.split(".")[-1] for x in b["classes"])
        rt = b["renderType"]
        if "LOTRBlockGate" in c.split():
            return "gate"
        if "LOTRBlockBarrel" in c.split():
            return "keg"  # LOTR's barrel; a keg so it isn't taken for vanilla's barrel
        if "LOTRBlockReed" in c.split():
            return "reed"  # content/ReedBlock: waterlogged stem from the bed, LOTR's lower/mid/upper icons
        if "LOTRBlockDoubleTorch" in c.split():
            return "double_torch"  # content/DoubleTorchBlock: two blocks tall, lit at the top
        if "LOTRBlockSaplingBase" in c.split():
            return "sapling"
        if "BlockBed" in c.split():
            return "bed"
        for cls, k in (("BlockStairs", "stairs"), ("BlockSlab", "slab"), ("BlockWall", "wall"),
                       ("LOTRBlockFenceGate", "fence_gate"), ("BlockFence", "fence"), ("BlockPane", "pane"),
                       ("BlockDoor", "door"), ("BlockTrapDoor", "trapdoor"), ("BlockLadder", "ladder"),
                       ("BlockLeavesBase", "leaves"), ("BlockTorch", "torch"), ("BlockButton", "button"),
                       ("BlockBasePressurePlate", "pressure_plate"), ("BlockRotatedPillar", "pillar"),
                       ("BlockBush", "plant"), ("BlockVine", "plant")):
            if cls in c.split():
                return k
        if "LOTRBlockCraftingTable" in c.split():
            return "faction_table"
        if rt == 1:
            return "plant"
        if rt == 0 and b["opaque"] and b["normalCube"]:
            return "cube"
        return "shaped"

    def do_blocks(self):
        self.in_tabs = {f"{s['item']}#{s.get('meta', 0)}" for t in load("tabs.json") for s in t["items"] if s}
        for b in load("blocks.json"):
            old_base = b["id"].split(".", 1)[1]
            kind = self.kind(b)
            if kind == "slab" and "Double" in old_base:
                continue  # double slabs become the slab's type=double state; mapped after singles
            variants = b["variants"]
            if kind == "slab":
                variants = [v for v in variants if v["meta"] < 8]
            for v in variants:
                self.block(b, v, kind, old_base)
        # Double slab ids point at their single slab (state type=double).
        for b in load("blocks.json"):
            old_base = b["id"].split(".", 1)[1]
            if self.kind(b) == "slab" and "Double" in old_base:
                single = b["id"].replace("Double", "Single")
                for v in b["variants"]:
                    new = self.idtable.get(f"{single}#{v['meta'] & 7}")
                    if new:
                        self.idtable[f"{b['id']}#{v['meta']}"] = new + "[type=double]"

    def block(self, b, v, kind, old_base):
        unloc = v.get("itemUnlocalized") or b.get("unlocalized")
        name = self.english(unloc, v.get("name"))
        if not name or name.endswith(".name"):
            name = self.english(b.get("unlocalized"), None)
        if not name:
            # Placed forms of items (filled mugs, pies, beds...) have no name of their own.
            name = snake(old_base).replace("_", " ").title()
            self.report["blocks_named_from_id"].append(b["id"])
        if kind == "keg":
            name = "Keg"
        new = self.claim(name, old_base if v["meta"] == 0 else f"{old_base}_{v['meta']}", suffix="block")
        self.map_id(b["id"], v["meta"], new)
        icons = [self.tex.block(i) for i in v["icons"]]
        fallback = next((i for i in icons if i), None)
        if fallback is None:
            fallback = self.tex.item(v.get("itemIcon")) or "minecraft:block/stone"
            self.report["blocks_without_texture"].append(new)
        icons = [i or fallback for i in icons]
        hardness = b.get("hardness")
        e = {"id": new, "kind": kind,
             "hardness": -1 if hardness is not None and hardness < 0 else round(hardness or 0, 3),
             "resistance": round((b.get("resistance") or 0) / 3.0, 3),  # 1.7.10 stores resistance x3
             "light": b.get("light", 0), "sound": b.get("sound") or "stone",
             "requiresTool": b.get("material") in REQUIRES_TOOL and (hardness or 0) > 0,
             "solid": bool(b["opaque"]) and kind in ("cube", "pillar")}
        if b.get("slipperiness") and abs(b["slipperiness"] - 0.6) > 1e-6:
            e["friction"] = b["slipperiness"]
        if kind == "gate" and (b.get("bounds") or [])[:6] == [0, 0, 0, 1, 1, 1]:
            e["full"] = True  # LOTR's setFullBlock gates (dwarven doors): a whole block while shut
        if kind in ("shaped", "keg"):
            bb = b.get("bounds") or [0, 0, 0, 1, 1, 1]
            e["shape"] = [round(x * 16, 3) for x in bb]
            if b["material"] in ("plants", "vine", "circuits", "carpet", "portal", "web"):
                e["collision"] = False
        if kind == "plant" and (b.get("blockColor", 0xFFFFFF) & 0xFFFFFF) != 0xFFFFFF:
            # LOTR's grey grasses and clovers (LOTRBlockTallGrass, LOTRBlockClover): colorMultiplier is the biome's
            # grass colour; getBlockColor (exported) is the item's default. The client tints these (LotrClient).
            e["tint"] = "grass"
        if "LOTRBlockClover" in " ".join(b["classes"]):
            e["offset"] = "xz"  # LOTRRenderBlocks.renderClover's random translation
        if kind == "plant" and (b["material"] == "vine" or "LOTRBlockClover" in " ".join(b["classes"])):
            # LOTR's grasses (Material.vine) were replaced by a placed block, as vanilla's short grass is; clovers too
            # (Aaron 2026-11-28, #93), though LOTR's weren't
            e["replaceable"] = True
        if kind == "reed" and "LOTRBlockReedDry" in " ".join(b["classes"]):
            e["grows"] = False  # LOTRBlockReedDry.canReedGrow
        if kind == "door":
            e["item"] = "double_high"
        if kind == "double_torch":
            e["light"] = 14  # LOTRBlockDoubleTorch.getLightValue: the top half only (DoubleTorchBlock)
        if kind in ("bed", "double_torch"):
            # LOTR's bed item (lotr:item.strawBed) and torch items (LOTRItemDoubleTorch) place this block; it becomes the port item's block
            drop = next((d for d in b.get("drops") or [] if d.get("item")), None)
            item = drop and self.idtable.get(f"{drop['item']}#0")
            for it in self.items:
                if item and it["id"] == item.split(":", 1)[1]:
                    it["places"] = new
        if kind in ("cube", "shaped", "keg") and FACING_CLASSES & {x.split(".")[-1] for x in b["classes"]}:
            e["facing"] = True  # furnace-like: metadata 2-5 is the way the front faces
        if kind == "faction_table":
            self.tables[old_base] = new
        if f"{b['id']}#{v['meta']}" not in self.in_tabs:
            e["item"] = "none"  # never obtainable as a block in 1.7.10 either
            self.hidden.add(new)
        self.blocks.append(e)
        self.kind_of_block = getattr(self, "kind_of_block", {})
        self.kind_of_block[new] = kind
        self.unloc[new] = (unloc or "") + ".name"
        self.lang["en_us"][f"block.{NS}.{new}"] = name

        tool = v.get("harvestTool")
        if tool is None and b.get("material") in REQUIRES_TOOL and (hardness or 0) > 0:
            tool = "pickaxe"  # 1.7.10's ForgeHooks made rock/iron blocks pickaxe-mined without a set harvest tool
        if tool in ("pickaxe", "axe", "shovel", "hoe"):
            self.tags[f"minecraft:block/mineable/{tool}"].add(new)
        lvl = v.get("harvestLevel", -1)
        if lvl == 1:
            self.tags["minecraft:block/needs_stone_tool"].add(new)
        elif lvl == 2:
            self.tags["minecraft:block/needs_iron_tool"].add(new)
        elif lvl >= 3:
            self.tags["minecraft:block/needs_diamond_tool"].add(new)
        wood = b.get("material") == "wood"
        for k, tag in (("wall", "walls"), ("fence_gate", "fence_gates"), ("slab", "slabs"), ("stairs", "stairs"),
                       ("leaves", "leaves"), ("door", "doors"), ("trapdoor", "trapdoors"),
                       ("button", "buttons"), ("pressure_plate", "pressure_plates"), ("ladder", "climbable")):
            if kind == k:
                self.tags[f"minecraft:block/{tag}"].add(new)
                if k in ("slab", "stairs", "leaves", "door", "trapdoor", "button") or k == "fence_gate":
                    self.tags[f"minecraft:item/{tag}"].add(new)
        if kind == "fence":
            self.tags["minecraft:block/wooden_fences" if wood else "minecraft:block/fences"].add(new)
            self.tags["minecraft:block/fences"].add(new)
        if kind == "pillar" and wood:
            self.tags["minecraft:block/logs"].add(new)
            self.tags["minecraft:item/logs"].add(new)

        self.models(new, kind, icons, v, b)
        if new not in self.hidden:
            self.loot(new, kind)
        else:
            self.placed_loot(new, b, v)

    # ------------------------------------------------------------------ models and blockstates

    def bm(self, name, parent, textures, extra=None):
        data = {"parent": parent, "textures": textures}
        if extra:
            data.update(extra)
        write_json(os.path.join(ASSETS, "models", "block", name + ".json"), data)
        return f"{NS}:block/{name}"

    def grass_overlay(self, icon):
        """LOTRBlockTallGrass's untinted overlay (flowers, wheat ears, thistle heads): <icon>_overlay, if the jar has it."""
        path = (icon or "").split(":", 1)[-1]
        if self.jar.has(f"assets/lotr/textures/blocks/{path}_overlay.png"):
            return self.tex.block(f"lotr:{path}_overlay")
        return None

    def tinted_overlay(self, new, base, overlay):
        """LOTR's render type 55: the grass-tinted cross, then its overlay drawn on it untinted."""
        def plane(rot_from, rot_to, faces, tex, tint):
            f = {d: {"uv": [0, 0, 16, 16], "texture": tex, **({"tintindex": 0} if tint else {})} for d in faces}
            return {"from": rot_from, "to": rot_to, "shade": False,
                    "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}, "faces": f}
        elements = []
        for tex, tint in (("#cross", True), ("#overlay", False)):
            elements.append(plane([0.8, 0, 8], [15.2, 16, 8], ("north", "south"), tex, tint))
            elements.append(plane([8, 0, 0.8], [8, 16, 15.2], ("west", "east"), tex, tint))
        write_json(os.path.join(ASSETS, "models", "block", new + ".json"),
                   {"ambientocclusion": False, "render_type": CUTOUT,
                    "textures": {"particle": base, "cross": base, "overlay": overlay}, "elements": elements})
        return f"{NS}:block/{new}"

    # LOTR's clover (LOTRBlockClover, render type 51): round petals lying flat round a short stem, three or four (the
    # four-leaf clover), all tinted by the biome's grass. A block model can only turn an element by 22.5 or 45
    # degrees (no 120 for three petals), so the petals are one model of the custom loader `lotr_port:petals`
    # (client/PetalsModel), which turns them 360/n degrees apart: equidistant. Each petal sits a little higher than
    # the last so where they meet at the stem they don't flicker. The petal texture's leaf points up from its centre,
    # its stem below it.
    CLOVER_HEIGHT = 5.0  # pixels: the stem's top (LOTR's bounds are 0.4 high)
    CLOVER_SIZE = 10.0  # pixels: each petal quad (the leaf is 7/16 of it long)

    def clover(self, new, petal, leaves):
        h = self.CLOVER_HEIGHT
        tint = {"texture": "#petal", "tintindex": 0}
        base = {"ambientocclusion": False, "render_type": CUTOUT, "textures": {"particle": petal, "petal": petal}}
        stem = dict(base, elements=[
            {"from": [7.5, 0, 8], "to": [8.5, h, 8], "shade": False,
             "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": 45},
             "faces": {d: dict(tint, uv=[7, 7, 9, 8]) for d in ("north", "south")}},
            {"from": [8, 0, 7.5], "to": [8, h, 8.5], "shade": False,
             "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": 45},
             "faces": {d: dict(tint, uv=[7, 7, 9, 8]) for d in ("west", "east")}}])
        write_json(os.path.join(ASSETS, "models", "block", new + "_stem.json"), stem)
        write_json(os.path.join(ASSETS, "models", "block", new + "_petals.json"),
                   {"loader": f"{NS}:petals", "petals": leaves, "height": h, "size": self.CLOVER_SIZE, "step": 0.15,
                    "render_type": CUTOUT, "textures": {"particle": petal, "petal": petal}})
        self.bs(new, {"multipart": [{"apply": {"model": f"{NS}:block/{new}_stem"}},
                                    {"apply": {"model": f"{NS}:block/{new}_petals"}}]})
        # the item is the plant itself, petals round the stem, as LOTRRenderBlocks drew it in the inventory (issue
        # #113: an item/generated icon of the petal texture showed one lone petal); seen from above like a block,
        # a little larger, the petals at the slot's middle
        write_json(os.path.join(ASSETS, "models", "item", new + ".json"),
                   {"parent": "minecraft:block/block", "loader": f"{NS}:petals", "petals": leaves, "height": h,
                    "size": self.CLOVER_SIZE, "step": 0.15, "stem": True, "render_type": CUTOUT,
                    "textures": {"particle": petal, "petal": petal},
                    "display": {"gui": {"rotation": [30, 225, 0], "translation": [0, 1.5, 0], "scale": [0.9, 0.9, 0.9]},
                                "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.5, 0.5, 0.5]},
                                "fixed": {"rotation": [90, 0, 0], "translation": [0, 0, -2], "scale": [0.8, 0.8, 0.8]},
                                "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                                                          "scale": [0.5, 0.5, 0.5]},
                                "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 3, 0],
                                                          "scale": [0.6, 0.6, 0.6]},
                                "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 3, 0],
                                                         "scale": [0.6, 0.6, 0.6]}}})

    def bs(self, new, data):
        write_json(os.path.join(ASSETS, "blockstates", new + ".json"), data)

    def item_model(self, new, parent=None, layer=None, overlay=None):
        if layer:
            data = {"parent": "minecraft:item/generated", "textures": {"layer0": layer}}
            if overlay:
                data["textures"]["layer1"] = overlay  # untinted over the tinted icon (LotrClient tints layer 0)
        else:
            data = {"parent": parent}
        write_json(os.path.join(ASSETS, "models", "item", new + ".json"), data)

    def models(self, new, kind, icons, v, b):
        down, up, north, south, west, east = icons
        side = north
        rt = {"render_type": "minecraft:translucent"} if b.get("renderPass") == 1 else None
        item_icon = self.tex.item(v.get("itemIcon")) or side
        if kind in ("cube", "shaped", "keg") and FACING_CLASSES & {x.split(".")[-1] for x in b["classes"]}:
            # the exported front (LOTR's side 3) is south; turn it to face the block's facing
            m = self.cube(new, icons, rt) if kind == "cube" else self.shaped(new, icons, b)
            if kind == "keg":
                self.keg_tap(new)
            self.bs(new, {"variants": {f"facing={f}": ({"model": m, "y": y} if y else {"model": m})
                                       for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270))}})
            self.item_model(new, m)
        elif kind == "gate":
            self.gate(new, side, (b.get("bounds") or [])[:6] == [0, 0, 0, 1, 1, 1])
        elif kind in ("cube", "faction_table"):
            m = self.cube(new, icons, rt)
            sheet = self.tex.connected.get(up) if kind == "cube" and len(set(icons)) == 1 else None
            self.bs(new, {"variants": {"": {"model": self.connected_model(new, sheet, up, "cube") if sheet else m}}})
            self.item_model(new, m)
        elif kind == "pillar":
            m = self.bm(new, "minecraft:block/cube_column", {"end": up, "side": side})
            h = self.bm(new + "_horizontal", "minecraft:block/cube_column_horizontal", {"end": up, "side": side})
            self.bs(new, {"variants": {"axis=y": {"model": m}, "axis=z": {"model": h, "x": 90},
                                       "axis=x": {"model": h, "x": 90, "y": 90}}})
            self.item_model(new, m)
        elif kind == "slab":
            t = {"bottom": down, "top": up, "side": side}
            m = self.bm(new, "minecraft:block/slab", t)
            mt = self.bm(new + "_top", "minecraft:block/slab_top", t)
            md = self.bm(new + "_double", "minecraft:block/cube_bottom_top", t)
            self.bs(new, {"variants": {"type=bottom": {"model": m}, "type=top": {"model": mt},
                                       "type=double": {"model": md}}})
            self.item_model(new, m)
        elif kind == "stairs":
            self.stairs(new, {"bottom": down, "top": up, "side": side})
        elif kind == "wall":
            t = {"wall": side}
            post = self.bm(new + "_post", "minecraft:block/template_wall_post", t)
            low = self.bm(new + "_side", "minecraft:block/template_wall_side", t)
            tall = self.bm(new + "_side_tall", "minecraft:block/template_wall_side_tall", t)
            inv = self.bm(new + "_inventory", "minecraft:block/wall_inventory", t)
            parts = [{"when": {"up": "true"}, "apply": {"model": post}}]
            for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
                parts.append({"when": {d: "low"}, "apply": {"model": low, "y": y, "uvlock": True}})
                parts.append({"when": {d: "tall"}, "apply": {"model": tall, "y": y, "uvlock": True}})
            self.bs(new, {"multipart": parts})
            self.item_model(new, inv)
        elif kind == "fence":
            t = {"texture": side}
            post = self.bm(new + "_post", "minecraft:block/fence_post", t)
            sm = self.bm(new + "_side", "minecraft:block/fence_side", t)
            inv = self.bm(new + "_inventory", "minecraft:block/fence_inventory", t)
            parts = [{"apply": {"model": post}}]
            for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
                parts.append({"when": {d: "true"}, "apply": {"model": sm, "y": y, "uvlock": True}})
            self.bs(new, {"multipart": parts})
            self.item_model(new, inv)
        elif kind == "fence_gate":
            t = {"texture": side}
            ms = {k: self.bm(new + suf, "minecraft:block/template_fence_gate" + suf, t)
                  for k, suf in (("c", ""), ("o", "_open"), ("wc", "_wall"), ("wo", "_wall_open"))}
            var = {}
            for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)):
                for wall in ("false", "true"):
                    for op in ("false", "true"):
                        key = ("w" if wall == "true" else "") + ("o" if op == "true" else "c")
                        var[f"facing={f},in_wall={wall},open={op}"] = {"model": ms[key], "y": y, "uvlock": True}
            self.bs(new, {"variants": var})
            self.item_model(new, ms["c"])
        elif kind == "pane":
            t = {"pane": side, "edge": side}
            m = {s: self.bm(f"{new}_{s}", f"minecraft:block/template_glass_pane_{s}", t, {"render_type": CUTOUT})
                 for s in ("post", "side", "side_alt", "noside", "noside_alt")}
            self.bs(new, {"multipart": [
                {"apply": {"model": m["post"]}},
                {"when": {"north": "true"}, "apply": {"model": m["side"]}},
                {"when": {"east": "true"}, "apply": {"model": m["side"], "y": 90}},
                {"when": {"south": "true"}, "apply": {"model": m["side_alt"]}},
                {"when": {"west": "true"}, "apply": {"model": m["side_alt"], "y": 90}},
                {"when": {"north": "false"}, "apply": {"model": m["noside"]}},
                {"when": {"east": "false"}, "apply": {"model": m["noside_alt"]}},
                {"when": {"south": "false"}, "apply": {"model": m["noside_alt"], "y": 90}},
                {"when": {"west": "false"}, "apply": {"model": m["noside"], "y": 270}}]})
            self.item_model(new, layer=item_icon if item_icon != side else side)
        elif kind == "door":
            self.door(new, side, b, v)
        elif kind == "trapdoor":
            t = {"texture": up}
            ms = {k: self.bm(f"{new}_{k}", f"minecraft:block/template_orientable_trapdoor_{k}", t,
                             {"render_type": CUTOUT}) for k in ("bottom", "top", "open")}
            var = {}
            for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
                var[f"facing={f},half=bottom,open=false"] = {"model": ms["bottom"], "y": y}
                var[f"facing={f},half=top,open=false"] = {"model": ms["top"], "y": y}
                var[f"facing={f},half=bottom,open=true"] = {"model": ms["open"], "y": y}
                var[f"facing={f},half=top,open=true"] = {"model": ms["open"], "x": 180, "y": (y + 180) % 360}
            self.bs(new, {"variants": var})
            self.item_model(new, ms["bottom"])
        elif kind == "ladder":
            m = self.bm(new, "minecraft:block/ladder", {"particle": side, "texture": side}, {"render_type": CUTOUT})
            self.bs(new, {"variants": {f"facing={f}": {"model": m, "y": y} for f, y in
                                       (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
            self.item_model(new, layer=item_icon)
        elif kind == "leaves":
            m = self.bm(new, "minecraft:block/leaves", {"all": side}, {"render_type": CUTOUT})
            self.bs(new, {"variants": {"": {"model": m}}})
            self.item_model(new, m)
        elif kind == "reed":
            # LOTRBlockReed's icons: <name>_lower on the bed, _mid, _upper at the top (part = ReedBlock.Part)
            base = (v["icons"][2] or "").rsplit("_", 1)[0]
            var = {}
            for part, icon in (("lower", "lower"), ("middle", "mid"), ("upper", "upper")):
                tex = self.tex.block(f"{base}_{icon}")
                var[f"part={part}"] = {"model": self.bm(f"{new}_{icon}", "minecraft:block/cross", {"cross": tex},
                                                        {"render_type": CUTOUT})}
            self.bs(new, {"variants": var})
            self.item_model(new, layer=item_icon)
        elif kind == "plant" and "LOTRBlockClover" in " ".join(b["classes"]):
            self.clover(new, side, 4 if v["meta"] == 1 else 3)  # writes its item model too
        elif kind in ("plant", "sapling"):
            tinted = kind == "plant" and (b.get("blockColor", 0xFFFFFF) & 0xFFFFFF) != 0xFFFFFF
            overlay = self.grass_overlay(v["icons"][2]) if tinted else None
            if overlay:
                m = self.tinted_overlay(new, side, overlay)
            else:
                m = self.bm(new, "minecraft:block/tinted_cross" if tinted else "minecraft:block/cross",
                            {"cross": side}, {"render_type": CUTOUT})
            self.bs(new, {"variants": {"": {"model": m}}})
            self.item_model(new, layer=item_icon, overlay=overlay)
        elif kind == "double_torch":
            # LOTRRenderBlocks.renderDoubleTorch: a 2-pixel post, 16 high in the lower block and 8 in the upper, each
            # half with its own icon (_bottom, _top); default UVs take the texture's middle as 1.7.10's did
            base = (v["icons"][2] or "").rsplit("_", 1)[0]  # lotr:orcTorch_bottom
            var = {}
            for half, icon, h in (("lower", "bottom", 16), ("upper", "top", 8)):
                tex = self.tex.block(f"{base}_{icon}")
                write_json(os.path.join(ASSETS, "models", "block", f"{new}_{half}.json"),
                           {"parent": "minecraft:block/block", "render_type": CUTOUT, "ambientocclusion": False,
                            "textures": {"particle": side, "all": tex or side},
                            "elements": [{"from": [7, 0, 7], "to": [9, h, 9],
                                          "faces": {d: {"texture": "#all"} for d in
                                                    ("down", "up", "north", "south", "west", "east")}}]})
                var[f"half={half}"] = {"model": f"{NS}:block/{new}_{half}"}
            self.bs(new, {"variants": var})
            self.item_model(new, layer=item_icon)
        elif kind == "torch":
            # LOTR's torches stand or hang on walls (metadata 1-4, as vanilla's 1.7.10 torch): one block with a
            # facing, up for standing (content/LotrTorchBlock)
            m = self.bm(new, "minecraft:block/template_torch", {"torch": side}, {"render_type": CUTOUT})
            w = self.bm(new + "_wall", "minecraft:block/template_torch_wall", {"torch": side}, {"render_type": CUTOUT})
            var = {"facing=up": {"model": m}}
            for f, y in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
                var[f"facing={f}"] = {"model": w, "y": y} if y else {"model": w}
            self.bs(new, {"variants": var})
            self.item_model(new, layer=item_icon)
        elif kind == "bed":
            heads = [self.tex.block(i.replace("_feet_", "_head_")) if i and "_feet_" in i else None
                     for i in v.get("icons") or []]
            self.bed(new, icons, [h or f for h, f in zip(heads, icons)] if len(heads) == 6 else icons)
        elif kind == "button":
            t = {"texture": side}
            m = self.bm(new, "minecraft:block/button", t)
            mp = self.bm(new + "_pressed", "minecraft:block/button_pressed", t)
            inv = self.bm(new + "_inventory", "minecraft:block/button_inventory", t)
            var = {}
            rot = {"floor": {"east": 90, "north": 0, "south": 180, "west": 270},
                   "wall": {"east": 90, "north": 0, "south": 180, "west": 270},
                   "ceiling": {"east": 270, "north": 180, "south": 0, "west": 90}}
            for face, xr in (("floor", 0), ("wall", 90), ("ceiling", 180)):
                for f, y in rot[face].items():
                    for p in ("false", "true"):
                        d = {"model": mp if p == "true" else m, "y": y}
                        if xr:
                            d["x"] = xr
                        if face == "wall":
                            d["uvlock"] = True
                        var[f"face={face},facing={f},powered={p}"] = d
            self.bs(new, {"variants": var})
            self.item_model(new, inv)
        elif kind == "pressure_plate":
            t = {"texture": side}
            up_m = self.bm(new, "minecraft:block/pressure_plate_up", t)
            dn = self.bm(new + "_down", "minecraft:block/pressure_plate_down", t)
            self.bs(new, {"variants": {"powered=false": {"model": up_m}, "powered=true": {"model": dn}}})
            self.item_model(new, up_m)
        elif new in PIES:
            self.pie(new, icons, b)
        else:  # shaped
            m = self.shaped(new, icons, b)
            self.bs(new, {"variants": {"": {"model": m}}})
            self.item_model(new, m)

    def pie(self, new, icons, b):
        """LOTR's pies and cakes (content/PieBlock, a cake): a model per bite, the west side eaten away a seventh at a
        time and the cut face LOTR's _inner icon, as vanilla's cake (#94: the hitbox shrank but the model didn't)."""
        down, up, side = icons[0], icons[1], icons[2]
        inner = self.tex.block(next(i for i in b["variants"][0]["icons"] if i.endswith("_side"))
                               .replace("_side", "_inner")) or side
        bb = [round(x * 16, 3) for x in b["bounds"]]
        var = {}
        for bite in range(7):
            x0 = round(bb[0] + (bb[3] - bb[0]) * bite / 7, 3)
            faces = {f: {"texture": "#" + f} for f in ("down", "up", "north", "south", "east")}
            faces["west"] = {"texture": "#inner" if bite else "#west"}
            m = self.bm(new if bite == 0 else f"{new}_slice{bite}", "minecraft:block/block",
                        {"down": down, "up": up, "north": side, "south": side, "west": side, "east": side,
                         "inner": inner, "particle": side},
                        {"render_type": CUTOUT, "elements": [{"from": [x0] + bb[1:3], "to": bb[3:], "faces": faces}]})
            var[f"bites={bite}"] = {"model": m}
        self.bs(new, {"variants": var})
        self.item_model(new, var["bites=0"]["model"])

    def cube(self, new, icons, extra):
        down, up, north, south, west, east = icons
        if len(set(icons)) == 1:
            return self.bm(new, "minecraft:block/cube_all", {"all": up}, extra)
        if north == south == west == east:
            if up == down:
                return self.bm(new, "minecraft:block/cube_column", {"end": up, "side": north}, extra)
            return self.bm(new, "minecraft:block/cube_bottom_top", {"top": up, "bottom": down, "side": north}, extra)
        return self.bm(new, "minecraft:block/cube", {"down": down, "up": up, "north": north, "south": south,
                                                      "west": west, "east": east, "particle": north}, extra)

    def connected_model(self, new, sheet, particle, shape):
        """
        A block model on the port's connected loader (lotr_port:connected, client/ConnectedModel): each face drawn
        from the sheet a quarter at a time by its neighbours, as LOTR's connected textures. shape: cube, or a gate's
        panel (full_gate: a whole block while shut).
        """
        write_json(os.path.join(ASSETS, "models", "block", new + "_connected.json"),
                   {"loader": f"{NS}:connected", "shape": shape, "render_type": CUTOUT,
                    "textures": {"sheet": sheet, "particle": particle}})
        return f"{NS}:block/{new}_connected"

    def gate(self, new, tex, full):
        """
        LOTR's gates (round hobbit doors, portcullises, dwarven doors): a 4 px panel facing its direction (dwarven
        doors a whole block while shut) on the connected model, which frames the whole gate and, open, draws only the
        frame (LOTR drew open gates without their base). The plain panel is the item, and the block for a gate with
        no texture of its own to frame.
        """
        faces = {f: {"texture": "#all"} for f in ("down", "up", "north", "south", "west", "east")}
        wall = self.bm(new, "minecraft:block/block", {"all": tex, "particle": tex},
                       {"render_type": CUTOUT, "elements": [{"from": [0, 0, 6], "to": [16, 16, 10], "faces": faces}]})
        sheet = self.tex.gate_sheet(tex)
        if sheet:
            shape = "full_gate" if full else "gate"
            self.bs(new, {"variants": {"": {"model": self.connected_model(new, sheet, tex, shape)}}})
        else:
            floor = self.bm(new + "_flat", "minecraft:block/block", {"all": tex, "particle": tex},
                            {"render_type": CUTOUT,
                             "elements": [{"from": [0, 6, 0], "to": [16, 10, 16], "faces": faces}]})
            cube = self.bm(new + "_full", "minecraft:block/cube_all", {"all": tex}) if full else None
            var = {}
            for f in ("north", "south", "east", "west", "up", "down"):
                panel = {"model": floor} if f in ("up", "down") else (
                    {"model": wall, "y": 90} if f in ("east", "west") else {"model": wall})
                var[f"facing={f},open=false"] = {"model": cube} if cube else panel
                var[f"facing={f},open=true"] = panel  # nothing to frame: open, the panel stays (and lets you by)
            self.report["gates_without_frame"].append(new)
            self.bs(new, {"variants": var})
        self.item_model(new, wall)

    def shaped(self, new, icons, b):
        if new == "flower_pot":
            # LOTR's flower pot is vanilla's shape; a plain box with the whole pot texture looked like a brown cube
            return self.bm(new, "minecraft:block/flower_pot", {"flowerpot": "minecraft:block/flower_pot",
                                                                 "dirt": "minecraft:block/dirt",
                                                                 "particle": "minecraft:block/flower_pot"},
                           {"render_type": CUTOUT})
        if new in vessels.VESSELS:
            # LOTR's set-down mugs, cups and horns: open 3D vessels; the client draws the drink inside
            write_json(os.path.join(ASSETS, "models", "block", new + ".json"), vessels.model(new))
            return f"{NS}:block/{new}"
        bb = [round(x * 16, 3) for x in (b.get("bounds") or [0, 0, 0, 1, 1, 1])]
        if bb[3] - bb[0] <= 0 or bb[4] - bb[1] <= 0 or bb[5] - bb[2] <= 0:
            bb = [0, 0, 0, 16, 16, 16]
        down, up, north, south, west, east = icons
        faces = {}
        for face, tex in (("down", "#down"), ("up", "#up"), ("north", "#north"), ("south", "#south"),
                          ("west", "#west"), ("east", "#east")):
            faces[face] = {"texture": tex}
        return self.bm(new, "minecraft:block/block",
                       {"down": down, "up": up, "north": north, "south": south, "west": west, "east": east,
                        "particle": north},
                       {"render_type": CUTOUT, "elements": [{"from": bb[:3], "to": bb[3:], "faces": faces}]})

    def keg_tap(self, new):
        """LOTR's barrel tap (LOTRRenderBlocks.renderBarrel, its _tap icon): a spout out of the front a third of the
        way up and a nozzle under its end. The model's front is south (facing=south is unturned), so the tap is there;
        the blockstate turns it with the keg, which a structure's barrel metadata sets (2026-11-15: no spout)."""
        path = os.path.join(ASSETS, "models", "block", new + ".json")
        with open(path) as f:
            model = json.load(f)
        model["textures"]["tap"] = self.tex.block("lotr:barrel_tap")
        faces = lambda: {d: {"texture": "#tap"} for d in ("down", "up", "north", "south", "west", "east")}
        model["elements"] += [{"from": [7, 4, 14], "to": [9, 6, 16], "faces": faces()},
                              {"from": [7.5, 2, 15], "to": [8.5, 4, 16], "faces": faces()}]
        write_json(path, model)

    def bed(self, new, icons, head_icons):
        """LOTR's beds as 1.7.10 drew them: a 9/16 high block per half, top, end and sides from its icons (the
        export lists the foot's; the head's are the same names with _head_). Facing points from foot to head."""
        down, top, end, _, side, _ = icons
        _, h_top, h_end, _, h_side, _ = head_icons
        models = {}
        for part, (t, e, sd) in (("foot", (top, end, side)), ("head", (h_top, h_end, h_side))):
            # drawn for facing=north: the head is north, so the foot's end shows south and the head's north
            end_face = "south" if part == "foot" else "north"
            faces = {"down": {"texture": "#bottom", "uv": [0, 0, 16, 16]},
                     # 1.7.10's bed icons lie sideways, the head end at the icon's right (the pillow strip):
                     # turned 270 so it lies at the head (2026-11-15: pillows ran down the bed's length)
                     "up": {"texture": "#top", "uv": [0, 0, 16, 16], "rotation": 270},
                     "east": {"texture": "#side", "uv": [0, 7, 16, 16]},
                     "west": {"texture": "#side", "uv": [16, 7, 0, 16]},
                     end_face: {"texture": "#end", "uv": [0, 7, 16, 16]}}
            models[part] = self.bm(f"{new}_{part}", "minecraft:block/block",
                                   {"top": t, "end": e, "side": sd, "bottom": down, "particle": sd},
                                   {"render_type": CUTOUT, "elements": [{"from": [0, 0, 0], "to": [16, 9, 16],
                                                                         "faces": faces}]})
        var = {}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for part in ("foot", "head"):
                for occ in ("false", "true"):
                    var[f"facing={f},occupied={occ},part={part}"] = {"model": models[part], "y": y} if y \
                        else {"model": models[part]}
        self.bs(new, {"variants": var})
        self.item_model(new, models["foot"])

    def stairs(self, new, t):
        s = self.bm(new, "minecraft:block/stairs", t)
        i = self.bm(new + "_inner", "minecraft:block/inner_stairs", t)
        o = self.bm(new + "_outer", "minecraft:block/outer_stairs", t)
        var = {}
        for f, y in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
            for half in ("bottom", "top"):
                for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                    model = s if shape == "straight" else (i if shape.startswith("inner") else o)
                    yy = y
                    if half == "bottom" and shape.endswith("left"):
                        yy = y - 90
                    if half == "top" and shape.endswith("right"):
                        yy = y + 90
                    d = {"model": model}
                    if half == "top":
                        d["x"] = 180
                    if yy % 360:
                        d["y"] = yy % 360
                    if "x" in d or "y" in d:
                        d["uvlock"] = True
                    var[f"facing={f},half={half},shape={shape}"] = d
        self.bs(new, {"variants": var})
        self.item_model(new, s)

    def door(self, new, lower, b, v):
        upper_name = (v["icons"][2] or "").replace("_lower", "_upper")
        upper = self.tex.block(upper_name) if "_upper" in upper_name else None
        if not upper:
            upper = lower
            self.report["doors_without_upper_texture"].append(new)
        t = {"bottom": lower, "top": upper}
        ms = {}
        for half in ("bottom", "top"):
            for hinge in ("left", "right"):
                for op in ("", "_open"):
                    k = f"{half}_{hinge}{op}"
                    ms[k] = self.bm(f"{new}_{k}", f"minecraft:block/door_{k}", t, {"render_type": CUTOUT})
        var = {}
        for f, y in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
            for half, hk in (("lower", "bottom"), ("upper", "top")):
                for hinge in ("left", "right"):
                    for op in ("false", "true"):
                        k = f"{hk}_{hinge}" + ("_open" if op == "true" else "")
                        yy = y
                        if op == "true":
                            yy = y + (90 if hinge == "left" else 270)
                        d = {"model": ms[k]}
                        if yy % 360:
                            d["y"] = yy % 360
                        var[f"facing={f},half={half},hinge={hinge},open={op}"] = d
        self.bs(new, {"variants": var})
        self.item_model(new, layer=self.tex.item(v.get("itemIcon")) or lower)

    # ------------------------------------------------------------------ loot

    def loot(self, new, kind):
        item = f"{NS}:{new}"
        entry = {"type": "minecraft:item", "name": item}
        pool = {"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}
        if kind == "slab":
            entry["functions"] = [{"function": "minecraft:set_count", "count": 2, "add": False, "conditions": [
                {"condition": "minecraft:block_state_property", "block": item, "properties": {"type": "double"}}]},
                {"function": "minecraft:explosion_decay"}]
            pool.pop("conditions")
        if kind == "door":
            pool["conditions"].append({"condition": "minecraft:block_state_property", "block": item,
                                       "properties": {"half": "lower"}})
        if kind == "leaves":
            pool["conditions"] = [{"condition": "minecraft:any_of", "terms": [
                {"condition": "minecraft:match_tool", "predicate": {"items": "minecraft:shears"}},
                {"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
                    {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]}]
        write_json(os.path.join(DATA, NS, "loot_table", "blocks", new + ".json"),
                   {"type": "minecraft:block", "pools": [pool]})

    def placed_loot(self, new, b, v):
        """
        Blocks only an item places (crops, beds, placed food, plates, mugs, torches) drop what LOTR's block dropped:
        Block.getItemDropped / damageDropped / quantityDropped per metadata, exported as `drops`. The port's block
        has no age or part state yet, so the variant's own metadata is used, else the first that drops something.
        Blocks that drop nothing in LOTR (portals, placed food eaten in place) get no loot table.
        """
        drops = b.get("drops")
        if drops is None:
            self.report["placed_blocks_without_drop_export"].append(new)
            return
        hits = [d for d in drops if d.get("item")]
        d = next((x for x in hits if x["meta"] == v["meta"]), hits[0] if hits else None)
        if d is None:
            self.report["placed_blocks_dropping_nothing"].append(new)
            return
        ing = self.ingredient({"item": d["item"], "meta": d.get("damage", 0)})
        if not ing or "item" not in ing:
            self.report["placed_block_drops_unmapped"].append(f"{new}: {d['item']}#{d.get('damage', 0)}")
            return
        if ing["item"].split(":")[1] in self.hidden:
            # LOTR dropped the block itself (its contents came from the tile entity); the port's block has no item.
            # Vessels drop the empty vessel (the port keeps no drink in the placed block), vines their grapes' vine
            # seeds, the storage bookshelf a bookshelf; portals, fire and rails dropped nothing a player could get.
            item = self.SELF_DROPS.get(new)
            if item:
                ing = {"item": item}
            else:
                self.report["placed_blocks_dropping_themselves"].append(new)
                return
        entry = {"type": "minecraft:item", "name": ing["item"]}
        lo, hi = d.get("min", 1), d.get("max", 1)
        if hi == 0:
            self.report["placed_blocks_dropping_nothing"].append(new)
            return
        if (lo, hi) != (1, 1):
            entry["functions"] = [{"function": "minecraft:set_count",
                                   "count": lo if lo == hi else {"type": "minecraft:uniform", "min": lo, "max": hi}}]
        write_json(os.path.join(DATA, NS, "loot_table", "blocks", new + ".json"),
                   {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [entry],
                    "conditions": [{"condition": "minecraft:survives_explosion"}] + (
                        # a bed drops once, from its head half (as vanilla's beds)
                        [{"condition": "minecraft:block_state_property", "block": f"{NS}:{new}",
                          "properties": {"part": "head"}}] if self.kind_of_block.get(new) == "bed" else
                        # a double torch from its lower half (as vanilla's doors)
                        [{"condition": "minecraft:block_state_property", "block": f"{NS}:{new}",
                          "properties": {"half": "lower"}}] if self.kind_of_block.get(new) == "double_torch" else [])}]})
        self.report["placed_blocks_with_loot"].append(f"{new} -> {ing['item']}")

    SELF_DROPS = {"mug_block": f"{NS}:mug", "ceramic_mug_block": f"{NS}:ceramic_mug",
                  "goblet_gold": f"{NS}:golden_goblet", "goblet_silver": f"{NS}:silver_goblet",
                  "goblet_copper": f"{NS}:copper_goblet", "goblet_wood": f"{NS}:wooden_cup",
                  "skull_cup_block": f"{NS}:skull_cup", "wine_glass_block": f"{NS}:wine_glass",
                  "ale_horn_block": f"{NS}:ale_horn", "ale_horn_gold": f"{NS}:golden_ale_horn",
                  "glass_bottle": "minecraft:glass_bottle", "flower_pot": "minecraft:flower_pot",
                  "bookshelf_storage": "minecraft:bookshelf", "grapevine_red": f"{NS}:red_grape_seeds",
                  "grapevine_white": f"{NS}:green_grape_seeds"}

    # ------------------------------------------------------------------ recipes

    def ingredient(self, x):
        """Old ingredient -> 1.21.1 ingredient JSON, or None when it can't be mapped."""
        if x is None:
            return None
        if isinstance(x, list):
            parts = [self.ingredient(y) for y in x]
            parts = [p for p in parts if p]
            flat = []
            for p in parts:
                flat.extend(p if isinstance(p, list) else [p])
            return flat or None
        if "ore" in x:
            tag = vanilla.ORE_TAG.get(x["ore"]) or f"{NS}:{snake(x['ore'])}"
            self.used_ore_tags[tag] = x["ore"]
            return {"tag": tag}
        old, meta = x["item"], x.get("meta", 0)
        if old.startswith("lotr:"):
            if meta == 32767:
                news = sorted(set(self.old_to_new.get(old, [])))
                if not news:
                    return None
                return [{"item": n} for n in news] if len(news) > 1 else {"item": news[0]}
            new = self.idtable.get(f"{old}#{meta}") or self.idtable.get(f"{old}#0")
            return {"item": new.split("[")[0]} if new else None
        v = vanilla.vanilla_item(old, meta)
        if v is None:
            return None
        return {"tag": v[1]} if v[0] == "tag" else {"item": v[1]}

    def result(self, x):
        if not x:
            return None
        ing = self.ingredient({"item": x["item"], "meta": x.get("meta", 0)})
        if not ing or isinstance(ing, list) or "item" not in ing:
            return None
        r = {"id": ing["item"]}
        if x.get("count", 1) != 1:
            r["count"] = x["count"]
        return r

    def do_recipes(self):
        self.used_ore_tags = {}
        rec = load("recipes.json")
        out_dir = os.path.join(DATA, NS, "recipe")
        seen = collections.Counter()
        groups = [("crafting", rec["crafting"], None)]
        for k, v in rec["stations"].items():
            g = k.replace("Recipes", "")
            if g == "uncraftableUnsmelting":
                continue  # LOTR's list of things the unsmeltery may not take apart; read with that machine
            table = self.tables.get(g.replace("blueMountains", "blueDwarven") + "CraftingTable")
            if g != "woodenSlab" and not table:
                self.report["recipe_lists_without_table"].append(k)
                continue
            groups.append((snake(g) if table else "crafting", v, table))
        for group, recipes, table in groups:
            for r in recipes:
                j = self.recipe(r, group)
                if not j:
                    continue
                name = j["result"]["id"].split(":")[1]
                if table:
                    # Faction table recipes only work at their own table (lotr_port:faction_crafting).
                    j = {"type": f"{NS}:faction_crafting", "table": f"{NS}:{table}", "recipe": j}
                seen[(group, name)] += 1
                n = seen[(group, name)]
                fname = name if n == 1 else f"{name}_{n}"
                write_json(os.path.join(out_dir, group, fname + ".json"), j)
                self.recipe_count += 1
        self.machine_counts = collections.Counter()
        if rec.get("machines"):
            self.do_machine_recipes(rec["machines"], out_dir, seen)
        else:
            self.report["machine_recipes_not_exported"].append("recipes.json has no machines section")
        # LOTR keeps smelting in a HashMap: sort so file names (name, name_2) don't change between exports
        smelting = sorted(rec["smelting"], key=lambda s: json.dumps(s, sort_keys=True))
        for s in smelting:
            ing = self.ingredient(s["input"])
            res = self.result(s["output"])
            if not ing or not res:
                self.report["unmapped_smelting"].append(s)
                continue
            if res["id"].startswith("minecraft:") and isinstance(ing, dict) and ing.get("item", "").startswith("minecraft:"):
                continue  # vanilla already smelts it (mutton)
            name = res["id"].split(":")[1]
            seen[("smelting", name)] += 1
            n = seen[("smelting", name)]
            j = {"type": "minecraft:smelting", "ingredient": ing, "result": res,
                 "experience": s.get("xp") or 0.1, "cookingtime": 200}
            write_json(os.path.join(out_dir, "smelting", (name if n == 1 else f"{name}_{n}") + ".json"), j)
            self.recipe_count += 1

    def special_recipe(self, r, group):
        """
        LOTR's code-only crafting recipes. Poisoning a weapon (LOTRRecipePoisonWeapon: weapon + catalyst, usually a
        bottle of poison) is a plain shapeless recipe once its fields are known. Dyeing (armor, hats, feathers, robes,
        pouches) needs dyed-colour support on those items first (listed under Items in lotr/docs/missing-features.md), so it stays reported.
        """
        f = r.get("fields") or {}
        if r["class"].endswith("LOTRRecipePoisonWeapon") and f.get("inputItem") and f.get("resultItem"):
            ings = [self.ingredient(f["inputItem"]), self.ingredient(f.get("catalystObj"))]
            res = self.result(dict(f["resultItem"], meta=0))
            if res and all(i for i in ings):
                return {"type": "minecraft:crafting_shapeless", "category": "equipment", "group": "poison_weapon",
                        "ingredients": ings, "result": res}
        self.report["special_recipes"].append(r["class"])
        return None

    # LOTR forge tile entity -> the port's forge block
    FORGE_BLOCKS = {"LOTRTileEntityAlloyForge": "alloy_forge", "LOTRTileEntityDwarvenForge": "dwarven_forge",
                    "LOTRTileEntityElvenForge": "elven_forge", "LOTRTileEntityOrcForge": "orc_forge"}

    def do_machine_recipes(self, machines, out_dir, seen):
        """LOTR's machine recipes (exported by StationExporter) as lotr_port:<machine> recipes (MachineRecipe)."""
        def write(machine, inputs, output, extra=None):
            ings = [self.ingredient(i) for i in inputs]
            res = self.result(output) if output else None
            if not res or not ings or any(i is None for i in ings):
                self.report[f"unmapped_{machine}_recipes"].append({"in": inputs, "out": output})
                return
            if machine == "brewing" and res.get("count", 1) > 1:
                # a barrel brews servings of an unstackable drink (LOTRBrewingRecipes.BARREL_CAPACITY)
                extra = {**(extra or {}), "servings": res.pop("count")}
            j = {"type": f"{NS}:{machine}", "ingredients": ings, "result": res, **(extra or {})}
            name = res["id"].split(":")[1]
            if machine == "unsmelting" and "item" in ings[0]:
                name = ings[0]["item"].split(":")[1]  # one per piece of gear, named after it
            seen[(machine, name)] += 1
            n = seen[(machine, name)]
            write_json(os.path.join(out_dir, machine, (name if n == 1 else f"{name}_{n}") + ".json"), j)
            self.recipe_count += 1
            self.machine_counts[machine] += 1

        key = lambda x: json.dumps(x, sort_keys=True)  # noqa: E731 - stable file names across exports
        brewing = machines.get("brewing") or {}
        for r in sorted(brewing.get("recipes", []), key=key):
            write("brewing", r.get("input") or [], r.get("output"))
        for r in sorted(machines.get("millstone", []), key=key):
            write("millstone", [r["input"]], r.get("output"),
                  {"chance": r["chance"]} if r.get("chance") not in (None, 1, 1.0) else None)
        for r in sorted(machines.get("ent_jar", []), key=key):
            write("ent_jar", [r["input"]], r.get("output"))
        for te, forge in sorted((machines.get("forges") or {}).items()):
            block = self.FORGE_BLOCKS.get(te)
            if not block:
                self.report["forges_without_block"].append(te)
                continue
            station = {"station": f"{NS}:{block}"}
            for r in sorted(forge.get("smelting", []), key=key):
                write("alloy_forge", [r["input"]], r.get("output"), station)
            for r in sorted(forge.get("alloys", []), key=key):
                write("alloy_forge", [r["input"], r["alloy"]], r.get("output"), station)
        for r in sorted(machines.get("unsmeltery", []), key=key):
            write("unsmelting", [r["input"]], r.get("output"))
        if not machines.get("unsmeltery"):
            self.unsmelting(write)
        self.oven_and_kebab(write)

    def oven_and_kebab(self, write):
        """LOTR's hobbit oven cooks any furnace recipe whose result is food (LOTRTileEntityHobbitOven
        isCookResultAcceptable), nine at a time; the kebab stand takes raw meat that a furnace could cook
        (LOTRTileEntityKebabStand.isMeat: wolves' meat with a smelting result) and turns it into kebab."""
        rec = load("recipes.json")
        food = {i["id"] for i in self.items if i.get("food")}
        vanilla_food = ("cooked", "baked_potato", "bread")
        meat = ("beef", "porkchop", "chicken", "mutton", "rabbit", "rotten_flesh", "deer", "rabbit", "camel",
                "manflesh", "zebra", "rhino", "lion", "giraffe", "boar", "gemsbok", "mutton")
        # vanilla's own furnace foods (1.7.10 FurnaceRecipes held them; the export lists only LOTR's additions)
        vanilla = [({"item": f"minecraft:{a}"}, {"item": f"minecraft:{b}"}) for a, b in (
            ("beef", "cooked_beef"), ("porkchop", "cooked_porkchop"), ("chicken", "cooked_chicken"),
            ("potato", "baked_potato"), ("fish", "cooked_fished"))]
        smelt = [{"input": a, "output": b} for a, b in vanilla] + sorted(
            rec["smelting"], key=lambda x: json.dumps(x, sort_keys=True))
        for sm in smelt:
            out = self.result(sm["output"])
            ing = self.ingredient(sm["input"])
            if not out or not ing:
                continue
            path = out["id"].split(":")[1]
            if out["id"].startswith(f"{NS}:") and path in food or out["id"].startswith("minecraft:") and any(
                    v in path for v in vanilla_food):
                write("hobbit_oven", [sm["input"]], sm["output"])
                src = (ing.get("item") or "").split(":")[-1]
                if any(m in src for m in meat):
                    write("kebab_stand", [sm["input"]], {"item": "lotr:item.kebab", "meta": 0})

    # ingredients an unsmeltery never gives back (handles, bindings), as LOTRTileEntityUnsmeltery's material is the
    # gear's repair material
    NOT_MATERIAL = ("minecraft:stick", "minecraft:string", "lotr:item.reedBar", "minecraft:leather",
                    "lotr:item.gildedIron")

    ORE_ITEMS = {"ingotIron": {"item": "minecraft:iron_ingot"}, "ingotGold": {"item": "minecraft:gold_ingot"},
                 "gemDiamond": {"item": "minecraft:diamond"}, "stickWood": None, "plankWood": None,
                 "leather": None, "string": None}

    def unsmelting(self, write):
        """The unsmeltery takes gear apart into its material (LOTRTileEntityUnsmeltery): as many as the recipe used
        (determineResourcesUsed; JEI shows that), and at run time 0.8 x that x the durability left x 0.7-1.0
        (getRandomUnsmeltingResult, numbers in content/unsmelting.json). The export had no list, so it is computed
        here: every crafting recipe for gear with durability, its most used ingredient as the material."""
        rec = load("recipes.json")
        ores = load("oredict.json")
        banned = {json.dumps(r["output"], sort_keys=True) for r in rec["stations"].get("uncraftableUnsmeltingRecipes",
                                                                                         [])}
        gear = {i["id"] for i in self.items if i.get("kind") in ("sword", "armor", "pickaxe", "axe", "shovel", "hoe",
                                                                 "bow", "crossbow") and i.get("durability", 0) > 0}
        done = set()
        lists = [rec["crafting"]] + [v for k, v in rec["stations"].items() if k != "uncraftableUnsmeltingRecipes"]
        for recipes in lists:
            for r in recipes:
                out = r.get("output")
                if not out or r.get("type") == "special" or json.dumps(out, sort_keys=True) in banned:
                    continue
                new = self.idtable.get(f"{out['item']}#{out.get('meta', 0)}") or self.idtable.get(f"{out['item']}#0")
                if not new or new.split(":")[1] in done or new.split(":")[1] not in gear:
                    continue
                counts = collections.Counter()
                for i in r.get("input") or []:
                    if isinstance(i, dict) and "ore" in i:
                        i = self.ORE_ITEMS.get(i["ore"]) or (ores.get(i["ore"]) or [None])[0]
                    if isinstance(i, dict) and i.get("item") and i.get("item") not in self.NOT_MATERIAL:
                        counts[json.dumps({"item": i["item"], "meta": i.get("meta", 0)}, sort_keys=True)] += 1
                if not counts:
                    continue
                mat, n = counts.most_common(1)[0]
                mat = json.loads(mat)
                done.add(new.split(":")[1])
                write("unsmelting", [out], {**mat, "count": n})
        write_json(os.path.join(OUT, NS, "content", "unsmelting.json"),
                   [{"yield": 0.8, "random_min": 0.7, "random_max": 1.0, "scale_by_durability": True}])

    def recipe(self, r, group):
        if r["type"] == "special":
            return self.special_recipe(r, group)
        res = self.result(r.get("output"))
        if not res:
            self.report["unmapped_recipe_results"].append(r.get("output"))
            return None
        cat = "building" if res["id"] in {f"{NS}:{b['id']}" for b in self.blocks_by_id.values()} else "misc"
        if r["type"] == "shapeless":
            ings = [self.ingredient(i) for i in r["input"]]
            if not ings or any(i is None for i in ings):
                self.report["unmapped_recipe_inputs"].append(r)
                return None
            return {"type": "minecraft:crafting_shapeless", "category": cat, "group": group,
                    "ingredients": ings, "result": res}
        w, h = r.get("width"), r.get("height")
        cells = r["input"]
        if not w or not h or len(cells) != w * h:
            self.report["bad_shaped_recipes"].append(r)
            return None
        key, pattern, letters = {}, [], {}
        alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        for row in range(h):
            line = ""
            for col in range(w):
                cell = cells[row * w + col]
                if cell is None:
                    line += " "
                    continue
                ing = self.ingredient(cell)
                if ing is None:
                    self.report["unmapped_recipe_inputs"].append(r)
                    return None
                k = json.dumps(ing, sort_keys=True)
                if k not in letters:
                    letters[k] = alphabet[len(letters)]
                    key[letters[k]] = ing
                line += letters[k]
            pattern.append(line)
        return {"type": "minecraft:crafting_shaped", "category": cat, "group": group, "pattern": pattern,
                "key": key, "result": res}

    def ore_tags(self):
        """Tags for the ore dictionary names recipes use, filled from the exported ore dictionary."""
        ore = load("oredict.json")
        for tag, ore_name in self.used_ore_tags.items():
            values = set(vanilla.VANILLA_IN_TAG.get(tag, []))
            for s in ore.get(ore_name, []):
                new = self.idtable.get(f"{s['item']}#{s.get('meta', 0)}")
                if new:
                    values.add(new.split("[")[0])
            ns, path = tag.split(":", 1)
            if not values and ns != NS:
                continue  # an existing common tag (c:ingots/iron...) filled by vanilla and other mods
            write_json(os.path.join(DATA, ns, "tags", "item", path + ".json"),
                       {"replace": False, "values": sorted(values)})

    # ------------------------------------------------------------------ tabs, lang, tags

    def do_tabs(self):
        tabs = collections.OrderedDict()
        placed = set()
        for t in load("tabs.json"):
            label = TAB_MAP.get(t["label"], t["label"])
            if label in SKIP_TABS:
                continue
            tab = tabs.setdefault(label, {"id": label, "items": []})
            if "name" in t and t["label"] not in TAB_MAP:
                tab["name"] = t["name"]
            for s in t["items"]:
                if not s or not s["item"].startswith("lotr:"):
                    continue
                new = self.idtable.get(f"{s['item']}#{s.get('meta', 0)}")
                if not new or not new.startswith(NS + ":"):
                    continue
                new = new.split("[")[0].split(":")[1]
                if new not in placed and new not in self.hidden:
                    placed.add(new)
                    tab["items"].append(new)
        for new, anchor in self.tab_after.items():  # the port's own items go beside a LOTR item
            for tab in tabs.values():
                if anchor in tab["items"] and new not in placed:
                    tab["items"].insert(tab["items"].index(anchor) + 1, new)
                    placed.add(new)
        everything = [e["id"] for e in self.blocks if e["id"] not in self.hidden] + [e["id"] for e in self.items]
        missing = [i for i in everything if i not in placed]
        if missing:
            tabs.setdefault("misc", {"id": "misc", "items": []})["items"].extend(missing)
            self.report["added_to_misc_tab"] = missing
        out = []
        for t in tabs.values():
            if t["items"]:
                t["icon"] = t["items"][0]
                self.lang["en_us"][f"itemGroup.{NS}.{t['id']}"] = t.pop("name", t["id"].title())
                out.append(t)
        return out

    def other_langs(self):
        for code in self.jar.langs():
            if code == "en_US":
                continue
            src = self.jar.lang(code)
            dst = self.lang[code.lower()]
            for key in self.lang["en_us"]:
                new = key.split(".", 2)[-1]
                old = self.unloc.get(new)
                if old and old in src:
                    dst[key] = src[old]

    def write_tags(self):
        # hand-registered blocks (content/HeartOfTheMountain): one tag file per path, so they go in here
        self.tags["minecraft:block/mineable/pickaxe"].add("heart_of_the_mountain")
        self.tags["minecraft:block/needs_diamond_tool"].add("heart_of_the_mountain")
        for tag, ids in self.tags.items():
            ns, path = tag.split(":", 1)
            write_json(os.path.join(DATA, ns, "tags", path + ".json"),
                       {"replace": False, "values": sorted(f"{NS}:{i}" for i in ids)})

    def large_parents(self):
        """lotr_port:item/large_2x and _3x: vanilla's handheld transforms with x and y scaled (LOTRRenderLargeItem
        scales the icon about its centre and leaves its thickness)."""
        hand = {"thirdperson_righthand": ([0, -90, 55], [0, 4.0, 0.5], [0.85, 0.85, 0.85]),
                "thirdperson_lefthand": ([0, 90, -55], [0, 4.0, 0.5], [0.85, 0.85, 0.85]),
                "firstperson_righthand": ([0, -90, 25], [1.13, 3.2, 1.13], [0.68, 0.68, 0.68]),
                "firstperson_lefthand": ([0, 90, -25], [1.13, 3.2, 1.13], [0.68, 0.68, 0.68])}
        for k in (2, 3):
            display = {p: {"rotation": r, "translation": t, "scale": [sc[0] * k, sc[1] * k, sc[2]]}
                       for p, (r, t, sc) in hand.items()}
            write_json(os.path.join(ASSETS, "models", "item", f"large_{k}x.json"),
                       {"parent": "minecraft:item/generated", "display": display})

    # ------------------------------------------------------------------ main

    def run(self):
        for sub in ("assets", "data", NS):
            shutil.rmtree(os.path.join(OUT, sub), ignore_errors=True)
        self.do_items()
        self.do_blocks()
        self.blocks_by_id = {b["id"]: b for b in self.blocks}
        self.do_recipes()
        drinks = self.drinks.run()
        self.ore_tags()
        create = CreateCompat(self, DATA, EXPORT).run()
        machines = Machines(self, EXPORT, ASSETS, DATA, self.jar).run()
        machines.update(Farming(self, EXPORT, ASSETS, DATA).run())
        machines.update(Ores(self, EXPORT, DATA).run())
        machines.update(Thrown(self, EXPORT, DATA).run())
        machines.update(Mounts(self, EXPORT, DATA, ASSETS, os.path.join(OUT, NS, "content"),
                               os.path.join(ROOT, "converter", "cache")).run())
        tabs = self.do_tabs()
        self.other_langs()
        extra = Extra(self, EXPORT, DATA, ASSETS, os.path.join(OUT, NS, "content"), self.jar).run()
        self.write_tags()
        sounds = Sounds(self, self.jar, ASSETS, os.path.join(OUT, NS, "content"), load("world.json")).run()
        world_gen = World(self, load("world.json"), OUT, self.jar)
        world = world_gen.run()
        world.update(Saplings(self, DATA, self.jar, world_gen.trees).run())
        factions = FactionData(self, load("factions.json"), DATA, self.jar).run()
        npc_gen = Npcs(self, load("npcs.json"), DATA, ASSETS, self.jar)
        npcs = npc_gen.run()
        npcs.update(Structures(self, EXPORT, load("world.json"), DATA, npc_gen.written).run())
        quests = load("quests.json") if os.path.exists(os.path.join(EXPORT, "quests.json")) else {}
        npcs.update(Quests(self, quests, load("npcs.json"), load("world.json"), DATA, ASSETS, self.jar, npc_gen).run())
        # broken road chains (issue #115), once the waypoints (where roads may stop) are written
        import road_gaps
        world["road_joins"] = road_gaps.rewrite(os.path.join(OUT, NS, "map", "roads.json"),
                                                os.path.join(DATA, NS, "waypoint"))
        recruit_dir = os.path.join(ROOT, "lotr", "src", "main", "resources", "data", NS, "recruit")
        npcs.update(Colonies(self, DATA, npc_gen.written, recruit_dir).run())
        extra.update(Extra(self, EXPORT, DATA, ASSETS, os.path.join(OUT, NS, "content"), self.jar).biome_data())
        content = os.path.join(OUT, NS, "content")
        self.large_parents()
        armor_models = ArmorModels(self.jar, self.idtable, self.report).run()
        write_json(os.path.join(content, "armor_models.json"), armor_models)
        write_json(os.path.join(content, "blocks.json"), self.blocks)
        write_json(os.path.join(content, "items.json"), self.items)
        write_json(os.path.join(content, "tabs.json"), tabs)
        write_json(os.path.join(content, "summary.json"), [{"recipes": self.recipe_count, **create, **factions,
                                                            **npcs}])
        for code, entries in self.lang.items():
            write_json(os.path.join(ASSETS, "lang", code + ".json"), dict(sorted(entries.items())))
        write_json(os.path.join(ROOT, "converter", "idtable.json"), dict(sorted(self.idtable.items())))
        summary = {"blocks": len(self.blocks), "items": len(self.items), "recipes": self.recipe_count, **sounds, **extra,
                   "textures": len(self.tex.copied), "languages": len(self.lang), "tabs": len(tabs), **world, **factions, **npcs,
                   **drinks, **machines}
        self.report["missing_textures"] = [m for m in self.report["missing_textures"] if not m.endswith("_mug")]
        rep = {"summary": summary}
        for k, v in sorted(self.report.items()):
            rep[k] = {"count": len(v), "entries": v[:200] if not isinstance(v[0] if v else "", dict) else v[:30]}
        write_json(os.path.join(ROOT, "converter", "report.json"), rep)
        print(json.dumps(summary))
        for k, v in sorted(self.report.items()):
            print(f"  {k}: {len(v)}")
        # post-steps that work on the written content (each can also be rerun alone)
        import renames
        print(json.dumps({"renames": renames.run(OUT)}))
        import vanilla_swaps
        print(json.dumps({"vanilla_swaps": vanilla_swaps.run(OUT)}))
        import raw_ores
        print(json.dumps({"raw_ores": raw_ores.run(OUT)}))
        from woodsets import WoodSets
        print(json.dumps({"woodsets": WoodSets(OUT).run()}))
        from tags import Tagger
        print(json.dumps({"tags": Tagger(OUT).run()}))
        import waterlog
        print(json.dumps({"waterlog": waterlog.run(OUT)}))
        import falling
        print(json.dumps({"falling": falling.run(OUT)}))
        import shaders
        print(json.dumps({"shaders": shaders.run(OUT)}))
        import shader_biomes
        print(json.dumps({"shader_biomes": shader_biomes.run(OUT)}))
        import stonecutting
        print(json.dumps({"stonecutting": stonecutting.run(OUT)}))
        from waters import Waters
        print(json.dumps({"waters": Waters(OUT).run()}))
        from mountains import Mountains
        print(json.dumps({"mountains": Mountains(OUT).run()}))
        from land import Land
        print(json.dumps({"land": Land(OUT).run()}))
        import leaf_drops
        print(json.dumps({"leaf_drops": leaf_drops.run(OUT)}))
        import plant_drops
        print(json.dumps({"plant_drops": plant_drops.run(OUT)}))
        import animal_balance
        print(json.dumps({"animal_balance": animal_balance.run(OUT)}))
        import noisecaves
        print(json.dumps({"noisecaves": noisecaves.run(OUT)}))
        from caves import Caves
        print(json.dumps({"caves": Caves(OUT).run()}))
        import details  # before regions.py, like peoples.py: the sub-biomes take the lands' air
        print(json.dumps({"details": details.run(OUT)}))
        import peoples  # before regions.py: the sub-biomes then take the new spawns and buildings too
        print(json.dumps({"peoples": peoples.run(OUT)}))
        import regions
        print(json.dumps({"regions": regions.run(OUT)}))
        # again: what they set for sub-biomes themselves (the Dead Marshes' bogs: more marsh-wraiths, more lights)
        # stands only once regions.py has rebuilt the sub-biomes from their bases
        print(json.dumps({"details_subbiomes": details.run(OUT)}))
        print(json.dumps({"peoples_subbiomes": peoples.run(OUT)}))
        import edges
        print(json.dumps({"edges": edges.run(OUT)}))
        import wilds
        print(json.dumps({"wilds": wilds.run(OUT)}))
        import landmarks  # Rivendell's valley (regions.py painted its old lowland over as upland)
        print(json.dumps({"landmarks": landmarks.run(OUT)}))
        import terrain_rules  # the treeline, alpine meadows and scree, barrows, stone rings, cairns, vents
        print(json.dumps({"terrain_rules": terrain_rules.run(OUT)}))
        import variety
        print(json.dumps({"variety": variety.run(OUT)}))
        import fallen_tint
        print(json.dumps({"fallen_tint": fallen_tint.run(OUT)}))
        import biomeconfig
        print(json.dumps({"biomeconfig": biomeconfig.run(OUT)}))
        import borders
        print(json.dumps({"borders": borders.run(OUT)}))
        import compat
        print(json.dumps({"compat": compat.run(OUT)}))
        import create_extra
        print(json.dumps({"create_extra": create_extra.run(OUT)}))
        import create_crafters
        print(json.dumps({"create_crafters": create_crafters.run(OUT)}))
        import rank_achievements  # LOTR made these at run time from the faction ranks: not in the dump
        print(json.dumps({"rank_achievements": rank_achievements.run(OUT)}))


if __name__ == "__main__":
    Gen().run()
