"""
In-game screenshots of the Silence from the headless dev client (docs/headless-client.md; same method as
tools/room_shots.py, whose save() it uses). Needs Xvfb, ImageMagick `import`, nbtlib and the GameTest server's world in
tardis/run/world (run `:tardis:runGameTestServer` once).

Run from the repo root: python3 tardis/tools/silence_shots.py [out dir] [scene ...]   (default: every scene)
"""
import json
import os
import re
import signal
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import room_shots as rs  # noqa: E402

S = "tardis_rb:silent"
STILL = "NoAI:1b,PersistenceRequired:1b"
drive = '{id:"tardis_rb:eye_drive",count:1}'
A, C = "tardis_rb:order_agent", "tardis_rb:confessor"
GUN = "HandItems:[{id:\"tardis_rb:order_sidearm\",count:1},{}]"
# the last digits of an agent's id choose its face
WHO = lambda n: f"UUID:[I;0,0,0,{n}]"
CLEAN = [*(f"kill @e[type={t}]" for t in (S, A, C, "ringrealms:colonist")), "kill @e[type=item]", "fill -12 100 -12 12 118 16 air", "fill -12 95 -12 12 98 16 air", "fill -12 99 -12 12 99 16 smooth_stone",
         "effect clear @a", "clear @a",
         "silence free @p"]
FIGHT = (["time set 18000", "fill -8 100 -8 8 106 9 deepslate_bricks hollow", "setblock 4 101 6 campfire",
          "setblock -4 101 5 campfire", "effect give @a resistance 60 4 true"], "0.5 101 0.5 0 0", "survival",
         # an eye drive, or they would come round somewhere else
         ["silence free @p", "item replace entity @p armor.head with tardis_rb:eye_drive", f"summon {S} 0.5 101 5.5",
          # a moment later: a hit in a mob's first tick makes no enemy
          "schedule function shots:hit 5t"])
# name: (commands to set up, camera "x y z yaw pitch", game mode, commands once the camera is there, seconds to wait)
PERSON = lambda skin, slim: (f'Skin:"minecraft:textures/entity/player/{"slim" if slim else "wide"}/{skin}.png",Slim:{slim}b,'
                             'ArmorItems:[{},{id:"minecraft:leather_leggings",count:1},{},{}]')
# three colonists (Ring Realms) and, second from the left, somebody who isn't one
TOWN = ["time set 6000", "fill -6 100 7 6 104 7 spruce_planks",
        *(f"summon ringrealms:colonist {x} 100 5 {{{STILL},{PERSON(*w)},Rotation:[180f,0f]}}"
          for x, w in ((2.6, ("kai", 0)), (-0.6, ("noor", 1)), (-2.2, ("efe", 0)))),
        f"summon {A} 1.0 100 5 {{{STILL},{WHO(1)},{GUN},Rotation:[180f,0f],home:[I;1,100,5],"
        f"cover:{{id:\"ringrealms:colonist\",{PERSON('zuri', 0)}}}}}"]
HALL = ["time set 18000", "fill -8 100 -8 8 106 9 deepslate_bricks hollow", "setblock 4 101 6 campfire",
        "setblock -4 101 5 campfire"]
# two rooms and a door: a study, and somebody's kitchen behind it
HOME = ["time set 14000", "fill -7 100 -12 7 105 8 spruce_planks hollow", "fill -7 100 -3 7 105 -3 spruce_planks",
        "setblock 0 101 -3 oak_door[half=lower]", "setblock 0 102 -3 oak_door[half=upper]",
        "setblock 5 103 4 lantern[hanging=false]", "setblock -5 101 5 lantern", "setblock 5 101 -10 lantern",
        "setblock -5 101 -11 furnace[facing=south]", "setblock -4 101 -11 crafting_table", "setblock -3 101 -11 barrel",
        "setblock -6 101 -6 lantern"]
SCENES = {
    # a service duct under its gratings, one of them lifted
    "duct": (["time set 18000", "fill -8 99 -4 8 106 9 deepslate_bricks outline", "fill -9 95 2 9 98 7 deepslate_tiles",
              "fill -8 97 4 8 98 5 air", "fill -8 99 4 8 99 5 tardis_rb:duct_grating", "setblock 0 99 4 air",
              "setblock 3 100 2 lantern", "setblock -3 100 7 lantern", f"summon {S} 0.5 97 4.5 {{{STILL},Rotation:[180f,-20f]}}"],
             "0.5 100 2.3 0 38", "adventure", [], 5),
    # a real colony with an agent planted in it
    "colony": (["time set 6000", "tp @p 0 100 4", "execute as @p run ringrealms colony found Leadworth",
                "execute as @p run ringrealms colony settle 3"], "0.5 100 -5.5 0 4", "adventure", ["silence cover @p"], 9),
    # the same, passing for somebody from one of the small peoples
    "town_small": ([c.replace("cover:", 'attributes:[{id:"minecraft:generic.scale",base:0.6}],cover:') if A in c else c
                    for c in [c.replace(WHO(1), WHO(5)) for c in TOWN]], "0.2 100 0.8 0 3", "adventure", [], 0.5),
    "town": (TOWN, "0.2 100 0.8 0 3", "adventure", [], 0.5),
    "town_drive": ([c.replace(WHO(1), WHO(2)) for c in TOWN], "0.2 100 0.8 0 3", "adventure", ["item replace entity @p armor.head with tardis_rb:eye_drive"], 0.7),
    "front": (["time set 6000", f"summon {S} 0.5 100 4.5 {{{STILL},Rotation:[180f,0f]}}",
               f"summon {S} 3.5 100 5.5 {{{STILL},Rotation:[125f,0f]}}",
               f"summon {S} -2.5 100 5.5 {{{STILL},Rotation:[0f,0f]}}"], "0.5 100 0.5 0 3", "spectator", [], 6),
    "head": (["time set 6000", f"summon {S} 0.5 100 2.3 {{{STILL},Rotation:[165f,0f]}}"], "0.5 100.45 0.8 0 -4",
             "spectator", [], 6),
    # what the photograph is made of (tools/silence_photo.png)
    "portrait": (["time set 18000", "fill -4 100 -1 4 104 6 dark_oak_planks hollow", "fill -3 101 5 3 103 5 bookshelf",
                  "setblock -2 101 4 oak_stairs[facing=south]", "setblock 0 101 1 light[level=13]",
                  f"summon {S} 0.5 101 3.9 {{{STILL},Rotation:[172f,0f]}}"], "0.5 101.3 1.1 0 3", "spectator", [], 5),
    "photo": (HALL, "0.5 101 0.5 0 0", "adventure", ["item replace entity @p weapon.mainhand with tardis_rb:silent_photograph",
              f"summon {S} -0.8 101 5.5 {{{STILL},Rotation:[188f,0f]}}"], 3),
    "camera": (["time set 6000", *(f"setblock {x} 100 3 tardis_rb:trap_camera[facing={f},print={p}]" for x, f, p in
                                   ((-1, "north", "true"), (0, "west", "false"), (1, "south", "false"), (2, "north", "false")))],
               "0.8 100 0.7 0 38", "adventure", ["give @p tardis_rb:silent_photograph", "give @p tardis_rb:trap_camera"], 4),
    # the camera's flash; then coming round: before, eyes opening, after
    "flash": (HALL + ["setblock 2 101 3 tardis_rb:trap_camera[facing=west]{film:3}"], "0.5 101 -1.5 -8 8", "spectator",
              [f"summon {S} -1.5 101 3.5 {{{STILL},Rotation:[-90f,0f]}}"], 0.05),
    **{f"wake_{n}": (HOME, "0.5 101 0.5 0 0", "adventure", [f"summon {S} 0.5 101 4.5 {{{STILL},Rotation:[180f,0f]}}"], w)
       for n, w in (("glimpse", 0.02), ("opening", 1.9), ("after", 3.6))},
    "nest": (["time set 18000", "place template tardis_rb:silence/nest -12 100 -12"], "0.5 101 -8.5 0 -14", "spectator",
             [], 9),
    "nest_up": (["time set 18000", "place template tardis_rb:silence/nest -12 100 -12"], "5.5 101 -4.5 35 -48",
                "spectator", [], 9),
    "charge": (*FIGHT, 1.2),
    "strike": (*FIGHT, 2.0),
    "wall": (["time set 6000", "fill -5 100 4 5 105 4 spruce_planks", "fill -5 100 4 -1 105 4 deepslate_bricks",
              "fill 3 100 4 5 105 4 white_concrete"]
             + [f"setblock {-4 + i} 102 3 tardis_rb:tally_wall[facing=north,marks={k}]"
                for i, k in enumerate((1, 4, 5, 9, 12, 15, 17, 19, 20))], "0.5 100 0.3 0 -8", "adventure", [], 5),
    # aboard a TARDIS of the player's own: the monitor's life signs (one player, two stowaways), then one of them
    "signs": (["gamemode creative @a", "execute as @p at @s run tardis create Shots",
               "execute as @p at @s run tardis enter", "execute as @p at @s run silence aboard @s 2"], "@p", "creative",
              ["execute as @p at @s run data merge block ~ ~ ~-6 {monitor_angle:150f}",
               "execute as @p at @s run tp @s ~-2.6 ~ ~-4.5 -120 0"], 4),
    "stowaway": (["execute as @p at @s run tardis enter"], "@p", "adventure",
                 ["item replace entity @p armor.head with tardis_rb:eye_drive", "execute as @p at @s run tp @s ~ ~ ~-1", f"execute as @p at @s run summon {S} ~2 ~ ~-3"], 2.5),
    "agents": (["time set 6000", *(f"summon {A} {x} 100 {z} {{{STILL},{WHO(n)},{GUN if n != 3 else 'Tags:[a]'},"
                                   f"ArmorItems:[{{}},{{}},{{}},{'{}' if n % 2 else drive}],Rotation:[{r}f,0f]}}"
                                   for n, (x, z, r) in enumerate(((-1.6, 3.6, 190), (-0.2, 3.2, 180), (1.2, 3.4, 172),
                                                                  (2.7, 3.7, 20))))], "0.5 100 0.5 0 4", "spectator", [], 6),
    "squad": (["time set 6000"], "0.5 100 3.5 0 0", "survival",
              ["give @p tardis_rb:nano_recorder", f"summon {A} -2.5 100 7.5", f"summon {A} 0.5 100 8.5",
               f"summon {A} 3 100 7", "schedule function shots:hit 5t",
               "effect give @a resistance 60 4 true"], 1.6),
    "confessor": (["time set 18000", "fill -8 100 -8 8 106 9 deepslate_bricks hollow", "setblock 4 101 6 soul_campfire",
                   "setblock -4 101 5 campfire", *(f"setblock {x} 104 {z} light[level=9]" for x, z in
                                                    ((-3, 3), (4, 3), (0, 1))),
                   "effect give @a resistance 60 4 true"], "0.5 101 0.5 0 -4", "survival",
                  ["give @p iron_sword", "item replace entity @p armor.head with tardis_rb:eye_drive", f"summon {C} 0.5 101 6", f"summon {S} 3.5 101 7.5 {{{STILL},Rotation:[160f,0f]}}"], 1.8),
    "confessor_front": (["time set 6000", f"summon {C} 0.5 100 5 {{{STILL},Rotation:[180f,0f]}}",
                         f"summon {S} 3 100 5.5 {{{STILL},Rotation:[160f,0f]}}",
                         f"summon {C} -2.2 100 6 {{{STILL},Rotation:[60f,0f]}}"], "0.5 100 0.5 0 0", "spectator", [], 6),
    "gear": (["time set 6000", "give @a tardis_rb:order_sidearm", "give @a tardis_rb:confessor_drive",
              "give @a tardis_rb:order_agent_spawn_egg", "give @a tardis_rb:confessor_spawn_egg"], "0.5 100 1.3 0 0",
             "adventure", [], 5),
    "playback": (["time set 18000", "item replace entity @p weapon.mainhand with tardis_rb:nano_recorder["
                  "tardis_rb:silence_recordings={unheard:1,entries:["
                  "{day:53100L,count:3,distance:4,seconds:17,wounds:6,suggestion:'tardis_rb:open_doors',order:true}]}]",
                  "silence suggest @p tardis_rb:open_doors"], "0.5 100 0.5 0 0", "adventure", ["silence play @p"], 8),
    "house": (["time set 6000", "place template tardis_rb:silence/house -7 99 0"], "12.5 105 -9.5 38 12", "spectator", [], 9),
    "house_door": (["time set 13500", "place template tardis_rb:silence/house -7 99 0"], "8.2 100 -3.2 25 2", "spectator", [], 9),
    "house_room": (["time set 13500", "place template tardis_rb:silence/house -7 99 0"], "-3.2 100.2 10 -125 0", "spectator", [], 9),
    "ship": (["time set 13500", "place template tardis_rb:silence/house -7 99 0"], "2.6 105.3 3.6 34 18", "spectator", [], 9),
    "ship_held": (["time set 13500", "place template tardis_rb:silence/house -7 99 0"], "2.5 105 4.4 35 28", "survival", ["silence ship @p"], 1.6),
    "blocks": (["time set 6000", "setblock 0 100 4 tardis_rb:perception_filter_core",
                "setblock 2 100 4 tardis_rb:transmitter[facing=north,lit=true,loaded=true]",
                "setblock -2 100 4 tardis_rb:scratched_deepslate", "setblock -2 101 4 tardis_rb:scratched_deepslate",
                "setblock 2 99 4 redstone_block", "give @a tardis_rb:nano_recorder", "give @a tardis_rb:tally_marker",
                "give @a tardis_rb:eye_drive", "give @a tardis_rb:filter_shard", "give @a tardis_rb:transmitter",
                "give @a tardis_rb:perception_filter_core", "give @a tardis_rb:silent_spawn_egg"],
               "0.5 100 1.3 0 14", "adventure", [], 5),
}


def datapack(names):
    root = os.path.join(rs.SAVE, "datapacks", "shots")
    fn = os.path.join(root, "data", "shots", "function")
    tag = os.path.join(root, "data", "minecraft", "tags", "function")
    os.makedirs(fn, exist_ok=True)
    os.makedirs(tag, exist_ok=True)
    json.dump({"pack": {"pack_format": 48, "description": "shots"}}, open(os.path.join(root, "pack.mcmeta"), "w"))
    json.dump({"values": ["shots:load"]}, open(os.path.join(tag, "load.json"), "w"))
    fns = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                    "gamerule sendCommandFeedback false", "difficulty normal", "forceload add -32 -32 32 32",
                    "schedule function shots:s0 100t"],
           "hit": [f"execute as @a run damage @e[type={S},limit=1] 1 minecraft:player_attack by @s",
                   f"execute as @a at @s as @e[type={A}] run damage @s 1 minecraft:player_attack by @p"]}
    for i, n in enumerate(names):
        setup, camera, mode, then, wait = SCENES[n]
        fns[f"s{i}"] = CLEAN + setup + [f"gamemode {mode} @a", f"tp @a {camera}", f"schedule function shots:t{i} 60t"]
        fns[f"t{i}"] = [f"tp @a {camera}"] + then + [f"say SHOT {n}", f"schedule function shots:s{i + 1} "
                                                    f"{int(wait * 20) + 100}t"]
    fns[f"s{len(names)}"] = ["say SHOTS done"]
    for k, v in fns.items():
        with open(os.path.join(fn, k + ".mcfunction"), "w") as f:
            f.write("\n".join(v) + "\n")


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else "/tmp/silence")
    names = sys.argv[2:] or list(SCENES)
    os.makedirs(out, exist_ok=True)
    rs.save()
    opts = os.path.join(rs.RUN, "options.txt")
    text = open(opts).read().replace("hideGui:true\n", "").replace("fov:0.25", "fov:0.0") + "gamma:0.5\n"
    open(opts, "w").write(text)
    datapack(names)
    log = os.path.join(out, "client.log")
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-Pringrealms", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=rs.ROOT, env=env, stdout=open(log, "w"), stderr=subprocess.STDOUT,
                              start_new_session=True)
    taken = set()
    try:
        end = time.time() + 900
        while time.time() < end and client.poll() is None:
            time.sleep(0.2)
            text = open(log, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(SCENES[n][4])
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text:
                break
    finally:
        os.killpg(client.pid, signal.SIGTERM)
        xvfb.terminate()


if __name__ == "__main__":
    main()
