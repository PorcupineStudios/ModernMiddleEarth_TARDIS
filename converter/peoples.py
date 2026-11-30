"""
People, monsters and buildings for the lands LOTR left empty (2026-11-30 worldgen audit: Rhun's 17,000 km2 had no
one living in it, Far Harad's bushland, cloud forest, mangroves and kanuka none and no building, the Last Desert and
Lostladen nobody, the Red and Wind Mountains nothing; the Dead Marshes' marsh-wraiths, the Harad pyramids' tomb wraiths
existed as NPCs that nothing ever spawned).

The tables are this port's, sparse on purpose (wide wild lands, not crowded ones): a land "like" a neighbour takes the
neighbour's spawn table (its people and their foes, as LOTR's lists) with its own cap and chance, or its own entries;
a land "like" a neighbour for buildings rolls the neighbour's LOTR structures with the neighbour's rolls and its share
that stood scaled by `factor` (fewer), optionally only some of them. Guards: NPCs set into a structure's templates
(LOTR's tomb spawners were not exported), beside its lowest chests under the ground.

Writes npc_spawns/lotr_port/<land>.json, the structures' rolls and has_structure tags, and the guards into the
templates. Runs after structures.py and regions.py (generate.py); idempotent; also alone: python peoples.py.
"""
import json
import os

import nbt
from woodsets import OUT, write_json

NS = "lotr_port"

SPAWNS = {
    # Easterling herders, hunters and their foes, thin over the wide steppe beyond the Sea of Rhun
    "rhun": {"like": "rhun_land", "cap": 5, "chance": 0.12},
    "rhun_forest": {"like": "rhun_land", "cap": 4, "chance": 0.1},
    "rhun_land_hills": {"like": "rhun_land", "cap": 6, "chance": 0.2},
    "rhun_island": {"like": "rhun_land", "cap": 3, "chance": 0.1},
    "rhun_island_forest": {"like": "rhun_land", "cap": 3, "chance": 0.1},
    # the Moredain range their bushland as well as the plains; the jungle folk the cloud forests and swamps
    "far_harad_bushland": {"like": "far_harad", "cap": 6, "chance": 0.2},
    "far_harad_bushland_hills": {"like": "far_harad", "cap": 5, "chance": 0.15},
    "far_harad_kanuka": {"like": "far_harad", "cap": 5, "chance": 0.15},
    "far_harad_cloud_forest": {"like": "far_harad_jungle", "cap": 5, "chance": 0.15},
    "far_harad_mangrove": {"like": "far_harad_jungle", "cap": 4, "chance": 0.12},
    "far_harad_swamp": {"like": "far_harad_jungle", "cap": 4, "chance": 0.12},
    "far_harad_jungle_mountains": {"like": "far_harad_jungle", "cap": 3, "chance": 0.08},
    # nomads cross even the worst of the deserts, rarely
    "last_desert": {"like": "near_harad", "cap": 3, "chance": 0.06},
    "lostladen": {"like": "near_harad", "cap": 4, "chance": 0.1},
    # orc bands and wargs crossing west out of Mordor, by night
    "brown_lands": {"like": "dagorlad", "cap": 5, "chance": 0.12},
    # the Dead Marshes: the faces in the pools rise as marsh-wraiths at night
    "dead_marshes": {"entries": [{"npc": "marsh_wraith", "weight": 100, "min": 1, "max": 2, "dark": True}],
                     "cap": 4, "chance": 0.3},
    "dead_marshes_bogs": {"entries": [{"npc": "marsh_wraith", "weight": 100, "min": 1, "max": 3, "dark": True}],
                          "cap": 5, "chance": 0.35},
    # the far eastern and southern ranges: dwarves of the East gone bad, and trolls by night (wild: nobody's land)
    "red_mountains": {"entries": [{"npc": "wicked_dwarf", "weight": 60, "min": 1, "max": 3},
                                  {"npc": "mountain_troll", "weight": 30, "min": 1, "max": 2, "dark": True}],
                      "cap": 4, "chance": 0.1, "wilderness": True},
    "red_mountains_foothills": {"entries": [{"npc": "wicked_dwarf", "weight": 60, "min": 1, "max": 3},
                                            {"npc": "mountain_troll", "weight": 20, "min": 1, "max": 1, "dark": True}],
                                "cap": 4, "chance": 0.12, "wilderness": True},
    "wind_mountains": {"entries": [{"npc": "wicked_dwarf", "weight": 50, "min": 1, "max": 2},
                                   {"npc": "mountain_troll", "weight": 30, "min": 1, "max": 2, "dark": True}],
                       "cap": 4, "chance": 0.1, "wilderness": True},
    "wind_mountains_foothills": {"entries": [{"npc": "wicked_dwarf", "weight": 50, "min": 1, "max": 3},
                                             {"npc": "mountain_troll", "weight": 20, "min": 1, "max": 1,
                                              "dark": True}],
                                 "cap": 4, "chance": 0.12, "wilderness": True},
    "harad_mountains": {"entries": [{"npc": "mountain_troll", "weight": 30, "min": 1, "max": 2, "dark": True},
                                    {"npc": "nomad", "weight": 20, "min": 1, "max": 2}],
                        "cap": 3, "chance": 0.08, "wilderness": True},
}
BUILDINGS = {
    "rhun": {"like": "rhun_land", "factor": 0.25},
    "rhun_forest": {"like": "rhun_land", "factor": 0.15},
    "rhun_land_hills": {"like": "rhun_land", "factor": 0.5},
    "far_harad_bushland": {"like": "far_harad", "factor": 0.5},
    "far_harad_bushland_hills": {"like": "far_harad", "factor": 0.35},
    "far_harad_kanuka": {"like": "far_harad", "factor": 0.35},
    "last_desert": {"like": "near_harad", "factor": 0.3, "only": ["harad_ruined_fort", "mumak_skeleton_1500"]},
    "lostladen": {"like": "near_harad", "factor": 0.4},
    "near_harad_red_desert": {"like": "near_harad", "factor": 0.6},
    # southern Mirkwood is Dol Guldur's: its camps and spider pits, not its tower and altar
    "mirkwood_corrupted": {"like": "dol_guldur", "factor": 0.2,
                           "only": ["dol_guldur_camp_50", "dol_guldur_spider_pit"]},
    "brown_lands": {"like": "eastern_desolation", "factor": 0.3, "only": ["mordor_camp_100", "mordor_warg_pit_300"]},
}
GUARDS = {
    # LOTR's pyramid tombs were guarded (spawners, not exported): two wraiths by the lowest chests
    "harad_pyramid": {"npc": "harad_pyramid_wraith", "count": 2},
}


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def spawns(data):
    out = 0
    spawn_dir = os.path.join(data, "npc_spawns", NS)
    for land, s in SPAWNS.items():
        if "like" in s:
            entries = load(os.path.join(spawn_dir, s["like"] + ".json"))["entries"]
        else:
            entries = [dict(e, npc=f"{NS}:{e['npc']}") for e in s["entries"]]
        for e in entries:
            if not os.path.exists(os.path.join(data, "npc", e["npc"].split(":", 1)[1] + ".json")):
                raise SystemExit(f"peoples: no NPC type {e['npc']}")
        table = {"entries": entries}
        # wilderness: borders.py leaves the land nobody's (wild ranges, not a kingdom's because trolls roam them)
        table.update({k: v for k, v in s.items() if k in ("cap", "chance", "hostiles_in_day", "wilderness")})
        write_json(os.path.join(spawn_dir, land + ".json"), table)
        out += 1
    return out


def buildings(data):
    out = 0
    for land, b in BUILDINGS.items():
        src, dst = f"{NS}:{b['like']}", f"{NS}:{land}"
        for name in sorted(os.listdir(os.path.join(data, "worldgen", "structure"))):
            sid = name[:-5]
            if b.get("only") and sid not in b["only"]:
                continue
            path = os.path.join(data, "worldgen", "structure", name)
            st = load(path)
            if st.get("type") != f"{NS}:lotr" or src not in st["rolls"]:
                continue
            st["rolls"][dst] = list(st["rolls"][src])
            st["rolls"] = dict(sorted(st["rolls"].items()))
            share = st.get("lotr_success", {}).get(src, 1.0) * b["factor"]
            st.setdefault("lotr_success", {})[dst] = round(share, 6)
            st["lotr_success"] = dict(sorted(st["lotr_success"].items()))
            write_json(path, st)
            tag_path = os.path.join(data, "tags", "worldgen", "biome", "has_structure", sid + ".json")
            tag = load(tag_path)
            if dst not in tag["values"]:
                tag["values"] = sorted(tag["values"] + [dst])
                write_json(tag_path, tag)
            out += 1
    return out


def guards(data):
    out = 0
    for sid, g in GUARDS.items():
        ground = None
        for name in os.listdir(os.path.join(data, "worldgen", "structure")):
            st = load(os.path.join(data, "worldgen", "structure", name))
            if any(t.startswith(f"{NS}:{sid}/") for t in st.get("templates", [])):
                ground = st["ground"]
        folder = os.path.join(data, "structure", sid)
        for name in sorted(os.listdir(folder)):
            path = os.path.join(folder, name)
            t = nbt.read(path)
            names = [p["Name"] for p in t["palette"]]
            at = {tuple(b["pos"]): names[b["state"]] for b in t["blocks"]}
            chests = sorted((p for p, n in at.items() if n.endswith("chest") and p[1] < ground), key=lambda p: p[1])
            npc = f"{NS}:{g['npc']}"
            t["entities"] = [e for e in t["entities"] if e["nbt"].get("NpcType") != npc]
            placed = 0
            for (x, y, z) in chests:
                if placed >= g["count"]:
                    break
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    spot = (x + dx, y, z + dz)
                    if at.get(spot) == "minecraft:air" and at.get((x + dx, y + 1, z + dz)) == "minecraft:air":
                        t["entities"].append({
                            "pos": [nbt.Double(spot[0] + 0.5), nbt.Double(spot[1]), nbt.Double(spot[2] + 0.5)],
                            "blockPos": [nbt.Int(v) for v in spot],
                            "nbt": {"id": f"{NS}:npc", "NpcType": npc, "Fresh": nbt.Byte(1),
                                    "PersistenceRequired": nbt.Byte(1)}})
                        placed += 1
                        break
            nbt.write(path, t)
            out += placed
    return out


def run(out=OUT):
    data = os.path.join(out, "data", NS)
    return {"spawn_tables": spawns(data), "building_rolls": buildings(data), "guards": guards(data)}


if __name__ == "__main__":
    print(json.dumps(run()))
