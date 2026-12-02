"""
RingRealms colonies: who migrates into each faction's colonies, and the English text of the colony, quest, travel
and map screens (the mod's own strings, so they sit in the generated lang files beside LOTR's).

  data/lotr_port/colony_migration/<faction>.json   NPC types (not traders, captains, leaders or rare races), weighted
  data/lotr_port/tags/block/colony/<counter>.json  blocks a building's room counts (beds, chests, tables...), read by
                                                   colony_building requirements

Rare races (data/lotr_port/recruit/*.json, hand-written in lotr/src/main/resources) never migrate.
"""
import json
import os
import re

from assets import NS, write_json

NOT_SETTLERS = re.compile(r"banner_bearer|captain|chieftain|lord|warlord|marshal|commander|champion|slaver|renegade"
                          r"|bandit|scrap_trader|spy|brute|gandalf|saruman|tormented|slave|wraith|wight|balrog|gollum")
FIGHTERS = re.compile(r"warrior|soldier|archer|guard|levyman|berserker|axe|scout|marine|knight|uruk|bombardier"
                      r"|crossbower|sapper|thrower|blowgunner|warden|shirriff|ranger")

# first match wins: half-trolls before orcs (no word clash today, but order is the rule)
RACES = [
    ("half_troll", re.compile(r"half_troll")),
    ("hobbit", re.compile(r"hobbit")),
    ("dwarf", re.compile(r"dwarf")),
    ("elf", re.compile(r"elf|galadhrim|rivendell")),
    ("goblin", re.compile(r"goblin")),
    ("orc", re.compile(r"orc|uruk|snaga")),
]

UI_EN = {
    "screen.lotr_port.capes.title": "Capes",
    "screen.lotr_port.capes.none": "No capes",
    "screen.lotr_port.capes.unlocked": "Unlocked",
    "screen.lotr_port.capes.locked": "You haven't unlocked that cape",
    "screen.lotr_port.capes.gondor": "Gondor",
    "screen.lotr_port.capes.tower_guard": "Tower Guard of Minas Tirith",
    "screen.lotr_port.capes.ranger": "Ranger of the North",
    "screen.lotr_port.capes.ranger_ithilien": "Ranger of Ithilien",
    "screen.lotr_port.capes.lossarnach": "Lossarnach",
    "screen.lotr_port.capes.pelargir": "Pelargir",
    "screen.lotr_port.capes.blackroot": "Blackroot Vale",
    "screen.lotr_port.capes.pinnath_gelin": "Pinnath Gelin",
    "screen.lotr_port.capes.lamedon": "Lamedon",
    "screen.lotr_port.capes.rohan": "Rohan",
    "screen.lotr_port.capes.dale": "Dale",
    "screen.lotr_port.capes.dunlending_berserker": "Dunlending Berserker",
    "screen.lotr_port.capes.galadhrim": "Galadhrim",
    "screen.lotr_port.capes.galadhrim_trader": "Galadhrim Trader",
    "screen.lotr_port.capes.wood_elf": "Wood-elf",
    "screen.lotr_port.capes.high_elf": "High Elf",
    "screen.lotr_port.capes.rivendell": "Rivendell",
    "screen.lotr_port.capes.rivendell_trader": "Rivendell Trader",
    "screen.lotr_port.capes.near_harad": "Near Harad",
    "screen.lotr_port.capes.southron_champion": "Southron Champion",
    "screen.lotr_port.capes.gulf_harad": "Gulf of Harad",
    "screen.lotr_port.capes.taurethrim": "Taurethrim",
    "screen.lotr_port.capes.dorwinion_captain": "Dorwinion Captain",
    "screen.lotr_port.capes.dorwinion_elf_captain": "Dorwinion Elf Captain",
    "screen.lotr_port.capes.gandalf": "Grey Wizard",
    "screen.lotr_port.capes.gandalf_santa": "Midwinter",
    "key.lotr_port.menu": "Middle-earth Menu",
    "screen.lotr_port.fellowships.bad_name": "Pick a name of 1 to %s letters",
    "screen.lotr_port.fellowships.cannot_remove": "You can't remove that player",
    "screen.lotr_port.fellowships.leader_leaves": "The leader disbands the fellowship or hands it over",
    "screen.lotr_port.fellowships.no_player": "No player called %s",
    "screen.lotr_port.fellowships.none": "You aren't in any fellowship",
    "screen.lotr_port.fellowships.not_in": "You're not in %s",
    "screen.lotr_port.fellowships.not_leader": "Only the leader and guides can do that",
    "screen.lotr_port.fellowships.only_leader": "Only the leader can do that",
    "screen.lotr_port.fellowships.not_member": "That player isn't a member",
    "screen.lotr_port.fellowships.unknown": "Unknown request",
    "screen.lotr_port.shields.cannot_stamp": "Put a shield in the slot and pick a shield you have unlocked",
    "screen.lotr_port.shields.clear": "Clear",
    "screen.lotr_port.shields.clear.tip": "Take the design off the shield in the slot",
    "screen.lotr_port.shields.locked": "You haven't unlocked that shield",
    "screen.lotr_port.shields.locked_tag": "Locked",
    "screen.lotr_port.shields.none": "No shields",
    "screen.lotr_port.shields.stamp": "Stamp",
    "screen.lotr_port.shields.stamp.tip": "Put this design on the shield in the slot (it must be one you have unlocked)",
    "screen.lotr_port.titles.locked": "You haven't earned that title",
    "item.lotr_port.s_smiths_scroll.blank": "Blank",
    "item.lotr_port.s_smiths_scroll.desc": "On an anvil: puts its modifier on gear; two alike make a better scroll",
    "item.lotr_port.ancient.desc": "Use it to see what it was",
    "key.lotr_port.map": "Middle-earth Map",
    "key.lotr_port.jukebox": "Jukebox (music here)",
    "key.lotr_port.map_teleport": "Map Teleport",
    "key.lotr_port.fast_travel": "Fast Travel",
    "key.lotr_port.units": "Units (hired and colony soldiers)",
    "key.lotr_port.race_admin": "Race admin (server admins)",
    "key.lotr_port.alignment_prev": "Alignment bar: previous faction",
    "key.lotr_port.alignment_region_prev": "Alignment bar: previous region",
    "key.lotr_port.alignment_region_next": "Alignment bar: next region",
    "key.lotr_port.alignment_next": "Alignment bar: next faction",
    "key.lotr_port.factions": "Factions",
    "key.categories.lotr_port": "The Lord of the Rings",
    "screen.lotr_port.map": "Middle-earth",
    "item.lotr_port.colony_charter": "Colony Charter",
    "itemGroup.lotr_port.colonies": "Colonies",
    "item.lotr_port.building_writ": "Building Writ",
    "item.lotr_port.one_ring": "The One Ring",
    "item.lotr_port.one_ring.desc": "One Ring to rule them all. Wear it in a ring slot to pass unseen.",
    "item.lotr_port.one_ring.lore": "Ash nazg durbatulûk, ash nazg gimbatul",
    "block.lotr_port.building_plaque": "Building Plaque",
    "block.lotr_port.treasury_ledger": "Treasury Ledger",
    "block.lotr_port.town_hall_ledger": "Town Hall Ledger",
    "block.lotr_port.customs_counter": "Customs Counter",
    "block.lotr_port.heart_of_the_mountain": "Heart of the Mountain",
    "block.lotr_port.goblin_planks": "Goblin Planks",
    "block.lotr_port.goblin_plank_slab": "Goblin Plank Slab",
    "block.lotr_port.goblin_plank_stairs": "Goblin Plank Stairs",
    "block.lotr_port.lashed_post": "Lashed Post",
    "block.lotr_port.goblin_scaffold": "Goblin Scaffold",
    "block.lotr_port.rope_bridge": "Rope Bridge",
    "block.lotr_port.rope_rail": "Rope Rail",
    "block.lotr_port.goblin_cage": "Goblin Cage",
    "block.lotr_port.goblin_brazier": "Goblin Brazier",
    # halflife/HalfLife and time/LotrParadox (docs/plans/half-life-ores.md, past-worlds-and-paradox.md)
    "itemGroup.lotr_port.half_life": "Fading of the Ages",
    "block.lotr_port.ithilite_ore": "Ithilite Ore",
    "block.lotr_port.westernesse_crystal_ore": "Westernesse Crystal Ore",
    "block.lotr_port.treelight_shard_ore": "Treelight Shard Ore",
    "block.lotr_port.song_stone": "Song-stone",
    "block.lotr_port.depleted_rock": "Depleted Rock",
    "item.lotr_port.charge_cell": "Charge Cell",
    "item.lotr_port.charge_cell.of": "%s Cell",
    "item.lotr_port.charge_cell.held": "%s / %s (tier %s)",
    "item.lotr_port.charge_cell.empty": "Empty: use on a half-life ore to drain it",
    "lotr_port.energy.moonlight": "Moonlight",
    "lotr_port.energy.westlight": "Westlight",
    "lotr_port.energy.treelight": "Treelight",
    "lotr_port.energy.song": "Song",
    "lotr_port.half_life.wrong_energy": "This cell holds another energy",
    "lotr_port.half_life.full": "The cell is full",
    "lotr_port.half_life.refused": "Something holds the cell back: someone drains this later",
    "lotr_port.half_life.drained": "Drained %s %s (cell %s / %s)",
    "lotr_port.paradox.killed": "This one had days ahead of them.",
    "lotr_port.paradox.killed_someone": "Someone with a name, a following or a master: they were meant to live on.",
    "lotr_port.paradox.alignment": "Middle-earth will remember this of you.",
    "block.lotr_port.goblin_straw": "Filthy Straw",
    "block.lotr_port.porch_floor": "Dusty Cave Floor",
    "npc.lotr_port.great_goblin": "Great Goblin",
    "faction.lotr_port.goblins": "Goblins",
    "faction.lotr_port.goblins.entity": "Goblin of the Misty Mountains",
    "faction.lotr_port.goblins.achieveRank": "Reach %s alignment with the Goblins of the Misty Mountains",
    "faction.lotr_port.goblins.achieveRankPledge": "Pledge and reach %s alignment with the Goblins of the Misty Mountains",
    "faction.lotr_port.goblins.rank.thrall": "Thrall",
    "faction.lotr_port.goblins.rank.thrall.f": "Goblin Thrall",
    "faction.lotr_port.goblins.rank.scrounger": "Scrounger",
    "faction.lotr_port.goblins.rank.scrounger.f": "Goblin Scrounger",
    "faction.lotr_port.goblins.rank.cutthroat": "Cutthroat",
    "faction.lotr_port.goblins.rank.cutthroat.f": "Goblin Cutthroat",
    "faction.lotr_port.goblins.rank.slaver": "Slaver",
    "faction.lotr_port.goblins.rank.slaver.f": "Goblin Slaver",
    "faction.lotr_port.goblins.rank.tunnel_captain": "Tunnel Captain",
    "faction.lotr_port.goblins.rank.tunnel_captain.f": "Goblin Tunnel Captain",
    "faction.lotr_port.goblins.rank.warchief": "Warchief",
    "faction.lotr_port.goblins.rank.warchief.f": "Goblin Warchief",
    "faction.lotr_port.goblins.rank.hand": "Hand of the Great Goblin",
    "faction.lotr_port.goblins.rank.hand.f": "Hand of the Great Goblin",
    "npc.lotr_port.goblin": "Goblin",
    "npc.lotr_port.goblin_archer": "Goblin Archer",
    "block.lotr_port.diplomacy_table": "Diplomacy Table",
}

BUILDINGS_EN = {
    "house": "House", "storehouse": "Storehouse", "lumber_camp": "Lumber Camp", "farmstead": "Farmstead",
    "kitchen": "Kitchen", "market": "Market", "tavern": "Tavern", "town_hall": "Town Hall", "smeltery": "Smeltery", "workshop": "Workshop",
    "smithy": "Smithy", "masonry": "Masonry", "brewery": "Brewery", "mill": "Mill", "library": "Library",
    "barracks": "Barracks",
}

JOBS_EN = {
    "courier": "Courier", "forester": "Forester", "farmer": "Farmer", "cook": "Cook", "merchant": "Merchant",
    "innkeeper": "Innkeeper", "smelter": "Smelter", "carpenter": "Carpenter", "smith": "Smith", "mason": "Mason",
    "brewer": "Brewer", "miller": "Miller", "researcher": "Researcher",
}


def opt(tag):
    """A tag entry that may be missing (another mod's tag)."""
    return {"id": tag, "required": False}


class Colonies:
    def __init__(self, gen, data_dir, npc_types, recruit_dir):
        self.gen = gen
        self.data = os.path.join(data_dir, NS)
        self.types = npc_types
        self.recruit_dir = recruit_dir

    def rare(self):
        out = set()
        if os.path.isdir(self.recruit_dir):
            for f in os.listdir(self.recruit_dir):
                with open(os.path.join(self.recruit_dir, f), encoding="utf-8") as fh:
                    out.add(json.load(fh)["npc"].split(":")[1])
        return out

    def run(self):
        rare = self.rare()
        tables = {}
        for tid, t in sorted(self.types.items()):
            fac = (t.get("faction") or "").split(":")[-1]
            # creatures (wargs, spiders, trolls, ents) are drawn on their own model: never colonists
            if not fac or tid in rare or NOT_SETTLERS.search(tid) or ":" in (t.get("model") or "") \
                    or any(k in t for k in ("buy", "sell", "units")):
                continue
            tables.setdefault(fac, []).append({"npc": f"{NS}:{tid}", "weight": 1 if FIGHTERS.search(tid) else 3})
        for fac, entries in tables.items():
            write_json(os.path.join(self.data, "colony_migration", fac + ".json"), {"entries": entries})
        # LOTR's faction banners claim land (LOTR placed them as protecting banner entities): kind "banner"
        banners = 0
        for it in self.gen.items:
            if it["id"].startswith("banner_of_") and it.get("kind") == "item":
                it["kind"] = "banner"
                banners += 1
        counters = self.counter_tags()
        races = self.races()
        en = self.gen.lang["en_us"]
        for k, v in BUILDINGS_EN.items():
            en.setdefault(f"colony_building.{NS}.{k}", v)
        for k, v in JOBS_EN.items():
            en.setdefault(f"colony_job.{NS}.{k}", v)
        for k, v in UI_EN.items():
            en.setdefault(k, v)
        return {"migration_tables": len(tables), "claim_banners": banners, "room_counters": counters, "colony_races": races}

    def races(self):
        """Each person type's race, for job proficiency (RingRealms' races): colony_race/<race>.json lists its types;
        a type in no list is a man."""
        out = {}
        for tid, t in sorted(self.types.items()):
            if ":" in (t.get("model") or ""):
                continue
            race = next((r for r, rx in RACES if rx.search(tid)), None)
            if race:
                out.setdefault(race, []).append(f"{NS}:{tid}")
        for race, types in out.items():
            write_json(os.path.join(self.data, "colony_race", race + ".json"), {"types": types})
        return {r: len(v) for r, v in out.items()}

    def counter_tags(self):
        """What a colony room counts (RingRealms' Validator counts), from the block kinds and machines."""
        blocks = self.gen.blocks
        ids = lambda f: sorted(f"{NS}:{b['id']}" for b in blocks if f(b))
        machine = lambda *m: ids(lambda b: b.get("machine") in m)
        tags = {
            "beds": ["#minecraft:beds"] + ids(lambda b: b["kind"] == "bed"),
            "chests": [opt("#c:chests"), "minecraft:barrel"] + machine("chest"),
            "faction_tables": ids(lambda b: b["kind"] == "faction_table"),
            "tables": ["minecraft:crafting_table", f"#{NS}:colony/faction_tables"],
            "furnaces": ["minecraft:furnace", "minecraft:smoker", "minecraft:blast_furnace"] + machine("oven"),
            "smelters": ["minecraft:furnace", "minecraft:blast_furnace"] + machine("forge"),
            "kegs": ids(lambda b: b["kind"] == "keg"),
            "millstones": machine("millstone"),
            "bookshelves": ["minecraft:bookshelf", "minecraft:chiseled_bookshelf"]
                           + ids(lambda b: b["id"] == "bookshelf_storage"),
            "bars": ["minecraft:iron_bars"] + ids(lambda b: b["id"].endswith("_bars")),
            "racks": machine("weapon_rack", "armor_stand"),
        }
        for name, values in tags.items():
            write_json(os.path.join(self.data, "tags", "block", "colony", name + ".json"),
                       {"replace": False, "values": values})
        return len(tags)
