"""
In-game pictures of the Zygons from the headless dev client: the castes, pods, vat and boxes, the Skarasen, a ship.
Same needs as room_shots.py (whose client run it uses). Run from the repo root:
    python3 tardis/tools/zygon_shots.py <out dir> [view ...]
"""
import os
import shutil
import sys

import room_shots as rs

G = -60     # the flat test world's ground
ME = "tardis_rb:"
SHIP = (56, G + 28, 8)      # the bed of a tank of water built for the ship (the middle of a chunk)
VIEWS = {   # x, y, z, yaw, pitch; what to run on arriving
    "castes": ((0.5, G + 0.3, 5.4, 180, 6), []),
    "castes_side": ((4.6, G + 1.2, 4.4, 130, 14), []),
    "pods": ((0.5, G + 0.4, 15.2, 0, 6), []),
    "pod_close": ((-1.0, G + 0.2, 17.4, 0, 4), []),
    "impostor": ((1.5, G + 0.3, 57.0, 0, 6), []),
    "discharge": ((-17.0, G + 0.4, 3.0, 28, 4), ["schedule function shots:provoke 90t"]),
    "skarasen": ((-24.0, G + 3.5, 34.0, 60, 6), []),
    "skarasen_side": ((-38.0, G + 3.0, 46.0, 180, 4), []),
    "ship_in": ((SHIP[0] + 6.5, SHIP[1] - 3.2, SHIP[2] + 5.0, 128, 8), []),
    "ship_up": ((SHIP[0] - 5.0, SHIP[1] - 3.4, SHIP[2] + 4.0, -128, -28), []),
    "ship_out": ((SHIP[0] + 14.0, SHIP[1] + 6.0, SHIP[2] + 14.0, 135, 28), []),
    "items": ((20.5, G + 0.2, 3.2, 180, 0), []),
}


def zygon(caste, x, z, yaw, extra=""):
    return (f"summon {ME}zygon {x} {G} {z} {{Caste:\"{ME}{caste}\",NoAI:1b,PersistenceRequired:1b,"
            f"Rotation:[{yaw}f,0f]{extra}}}")


def scene():
    out = []
    out += [zygon(c, x, 1.0, 0) for c, x in (("hatchling", -2.6), ("zygon", -0.7), ("warrior", 1.2), ("commander", 3.2))]
    # pods with a colony's people in them, and what else stands in a ship; the look-alikes stand by a pod further off
    for i, taken in enumerate((True, True, False, True)):
        x = -3 + i * 2
        out += [f"setblock {x} {G} 20 {ME}zygon_pod[facing=north,half=lower]",
                f"setblock {x} {G + 1} 20 {ME}zygon_pod[facing=north,half=upper]"]
        if taken:
            out += [f"tag @e[type=ringrealms:colonist,tag=!used,limit=1] add v{i}", f"tag @e[tag=v{i}] add used",
                    f"tp @e[tag=v{i},limit=1] {x}.5 {G} 21.6", f"zygon replace @e[tag=v{i},limit=1]"]
    out += ["tag @e[type=tardis_rb:zygon,nbt=!{NoAI:1b}] add impostor",
            "execute as @e[tag=impostor] run data merge entity @s {NoAI:1b}"]
    for i in range(3):
        out += [f"tp @e[tag=impostor,tag=!placed,limit=1] {i * 1.5} {G} 60.5 180 0",
                f"tag @e[tag=impostor,x={i * 1.5},y={G},z=60.5,distance=..0.5] add placed"]
    out += [f"setblock 5 {G} 20 {ME}zygon_vat[level=3]", f"setblock 7 {G} 20 {ME}osgood_box_red[facing=north]",
            f"setblock 8 {G} 20 {ME}osgood_box_blue[facing=north,open=true]",
            f"fill -6 {G} 23 9 {G + 3} 23 {ME}zygon_flesh", f"fill -4 {G} 23 -4 {G + 3} 23 {ME}zygon_ribbed_flesh",
            f"fill 2 {G} 23 2 {G + 3} 23 {ME}zygon_ribbed_flesh", f"setblock 0 {G + 2} 23 {ME}zygon_nodule",
            f"fill 5 {G} 23 6 {G + 2} 23 {ME}zygon_membrane"]
    # a warrior and something it can be made to fight
    out += [f"summon armor_stand -22 {G} 7 {{Marker:1b,Invisible:1b,NoGravity:1b,Passengers:[{{id:\"{ME}zygon\","
            f"Caste:\"{ME}warrior\",Tags:[\"warrior\"],PersistenceRequired:1b}}]}}",    # seated, so it stays put
            f"summon iron_golem -16 {G} 9.5 {{Tags:[\"prey\"],NoAI:1b}}"]
    out += [f"summon {ME}skarasen -38 {G} 34 {{NoAI:1b,Rotation:[-60f,0f]}}"]
    x, y, z = SHIP
    out += [f"fill {x - 20} {y - 14} {z - 20} {x + 20} {y - 8} {z + 20} stone",
            f"fill {x - 20} {y - 7} {z - 20} {x + 20} {y - 1} {z + 20} stone",
            f"fill {x - 20} {y} {z - 20} {x + 20} {y + 8} {z + 20} glass",
            f"fill {x - 19} {y} {z - 19} {x + 19} {y + 8} {z + 19} water",
            f"execute positioned {x} {y} {z} run zygon ship"]
    names = ["zygon_tissue", "hair_ball", "lactic_fluid", "body_print_receptor", "zygon_scanner", "trilanic_activator",
             "zygon_pod", "zygon_vat", "osgood_box_red", "osgood_box_blue"]
    out += [f"fill 16 {G} -1 25 {G + 2} -1 white_concrete"]
    for i, n in enumerate(names):
        out.append(f"summon item_frame {18 + i % 5} {G + 1 - i // 5} 0 {{Facing:3b,Invisible:1b,Item:{{id:\"{ME}{n}\",count:1}}}}")
    return out


def datapack(*_):
    import json
    pack = os.path.join(rs.SAVE, "datapacks", "shots")
    fn = os.path.join(pack, "data", "shots", "function")
    tags = os.path.join(pack, "data", "minecraft", "tags", "function")
    shutil.rmtree(pack, ignore_errors=True)
    os.makedirs(fn)
    os.makedirs(tags)
    json.dump({"pack": {"pack_format": 48, "description": "zygon shots"}}, open(os.path.join(pack, "pack.mcmeta"), "w"))
    json.dump({"values": ["shots:load"]}, open(os.path.join(tags, "load.json"), "w"))
    lines = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "gamerule commandModificationBlockLimit 200000",
                      "time set 5000", "forceload add -64 -16 96 64", "schedule function shots:colony 80t"],
             # the colony's people have bodies a little after it is founded
             "colony": ["kill @e[type=!player]", "gamemode creative @a", f"tp @a 0 {G} 40", "execute as @p at @s run ringrealms colony found Loch Ness",
                        "execute as @p at @s run ringrealms colony settle 4", "schedule function shots:place 100t"],
             "place": scene() + ["gamemode spectator @a", "say SHOTS placed", "schedule function shots:v0 160t"]}
    names = [v for v in VIEWS if not ONLY or v in ONLY]
    for i, n in enumerate(names):
        (x, y, z, yaw, pitch), run = VIEWS[n]
        after = f"schedule function shots:v{i + 1} 170t" if i + 1 < len(names) else "say SHOTS done"
        lines[f"v{i}"] = [f"tp @a {x} {y} {z} {yaw} {pitch}", *run, f"say SHOT {n}", after]
    # the picture comes about 100 ticks after the view: the warrior is charging by then
    lines["provoke"] = ["damage @e[tag=warrior,limit=1] 1 minecraft:mob_attack by @e[tag=prey,limit=1]"]
    for name, body in lines.items():
        open(os.path.join(fn, name + ".mcfunction"), "w").write("\n".join(body) + "\n")


ONLY = sys.argv[2:]
if __name__ == "__main__":
    rs.datapack = datapack
    rs.GRADLE = ["-PwithRingRealms"]     # its colonists are who gets taken
    sys.argv = [sys.argv[0], "zygons", sys.argv[1]]
    rs.main()
