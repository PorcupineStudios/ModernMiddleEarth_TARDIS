"""Screenshots of the Vashta Nerada from the headless dev client (docs/headless-client.md): a grove in a flat world,
with a swarm, a player's extra shadow, a walking suit, the parley screen and the gear. Needs what room_shots.py needs.
The torch's use key is held with python-xlib. Run from the repo root: python3 tardis/tools/vashta_shots.py <out dir>
"""
import json
import os
import re
import signal
import subprocess
import sys
import time

import room_shots as rs

# name: (commands, x, y, z, yaw, pitch); the grove's floor is y 100
SETUP = [
    "fill -24 99 -24 24 99 24 grass_block", "fill -24 100 -24 24 118 24 air",
    "fill -9 99 -3 -3 99 5 podzol", "fill 2 99 -9 2 99 9 dirt_path",
    "setblock -4 100 -1 mossy_cobblestone", "setblock -8 100 2 oak_slab", "setblock -5 100 3 oak_stairs",
    *[f"fill {x} 100 {z} {x} 106 {z} dark_oak_log" for x, z in ((-11, -6), (-3, -8), (6, -9), (12, -4), (-13, 5))],
    *[f"fill {x - 3} 106 {z - 3} {x + 3} 108 {z + 3} dark_oak_leaves replace air"
      for x, z in ((-11, -6), (-3, -8), (6, -9), (12, -4), (-13, 5))],
]
ARMOUR = ('ArmorItems:[{id:"tardis_rb:expedition_suit_boots",count:1},{id:"tardis_rb:expedition_suit_leggings",count:1},'
          '{id:"tardis_rb:expedition_suit_chestplate",count:1},{id:"tardis_rb:expedition_suit_helmet",count:1}]')
GEAR = ["photon_torch", "shadow_counter", "neural_relay", "containment_jar", "vashta_spores", "expedition_suit_helmet"]
VIEWS = {
    "swarm": (["gamemode creative @a", "summon tardis_rb:vashta_nerada -6 100 1 {mass:14f,NoAI:1b}",
               "summon pig -6 100 5 {NoAI:1b}"], -6.5, 101.5, -5.5, 0, 28),
    "extra_shadow": (["gamemode survival @a", "effect give @a resistance infinite 5 true", "kill @e[type=pig]",
                      "vashta shadow @p"], 6.5, 100, 3.5, 40, 84),
    "suit": (["vashta shadow @p off", f"summon tardis_rb:vashta_suit 6 100 -2 {{NoAI:1b,Rotation:[20f,0f],{ARMOUR}}}"],
             5.0, 100, 1.6, 200, 14),
    "gear": (["gamemode creative @a", "fill -4 100 14 4 103 14 stripped_dark_oak_log", "setblock -4 101 13 tardis_rb:sunlamp",
              "setblock 4 101 13 tardis_rb:sunlamp[lit=true]", "setblock 4 100 13 redstone_block",
              *[f'summon item_frame {i - 3} 102 13 {{Facing:2b,Item:{{id:"tardis_rb:{g}",count:1}}}}'
                for i, g in enumerate(GEAR)],
              f"summon armor_stand 0 100 12 {{Rotation:[180f,0f],ShowArms:1b,{ARMOUR}}}"], 0.0, 100.3, 7.6, 0, 0),
    "torch": (["clear @a", "item replace entity @a weapon.mainhand with tardis_rb:photon_torch",
               "fill -3 100 -13 3 104 -13 stone", "summon tardis_rb:vashta_nerada 0 100 -10 {mass:18f,NoAI:1b}"],
              0.0, 100, -5.0, 180, 12),
    "parley": (["execute as @p at @s run vashta parley"], 5.0, 100, 1.0, 200, 8),
    # the real thing: a hungry swarm, a player in a suit, night. The log tells how far it got.
    "hunted": (["kill @e[type=tardis_rb:vashta_suit]", "kill @e[type=tardis_rb:vashta_nerada]", "clear @a",
                "effect clear @a", "time set 18000", "gamemode survival @a",
                "item replace entity @a armor.head with iron_helmet", "item replace entity @a armor.chest with iron_chestplate",
                "summon tardis_rb:vashta_nerada 0 100 -1 {mass:12f}"], 0.0, 100, 6.0, 180, 25),
}


def datapack():
    data = os.path.join(rs.SAVE, "datapacks", "shots", "data")
    fn = os.path.join(data, "shots", "function")
    tag = os.path.join(data, "minecraft", "tags", "function")
    tune = os.path.join(data, "tardis_rb", "tardis", "vashta")
    for d in (fn, tag, tune):
        os.makedirs(d, exist_ok=True)
    open(os.path.join(rs.SAVE, "datapacks", "shots", "pack.mcmeta"), "w").write(
        '{"pack":{"pack_format":48,"description":"vashta shots"}}')
    open(os.path.join(tag, "load.json"), "w").write('{"values":["shots:load"]}')
    # daylight must not burn the sitters away
    numbers = json.load(open(os.path.join(rs.ROOT, "tardis/src/main/resources/data/tardis_rb/tardis/vashta/settings.json")))
    numbers["light"]["burn"] = 16
    numbers["swarm"]["starve_rate"] = 0
    numbers["latch"]["patience"] = 120
    json.dump(numbers, open(os.path.join(tune, "settings.json"), "w"))
    names = list(VIEWS)
    files = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "gamerule sendCommandFeedback false", "time set 4000", "forceload add -32 -32 32 32",
                      "schedule function shots:place 60t"],
             "place": [*SETUP, "tp @a 0 101 0", "schedule function shots:v0 200t"]}
    for i, n in enumerate(names):
        commands, x, y, z, yaw, pitch = VIEWS[n]
        after = f"schedule function shots:v{i + 1} 240t" if i + 1 < len(names) else "say SHOTS done"
        files[f"v{i}"] = [f"tp @a {x} {y} {z} {yaw} {pitch}", *commands, f"say SHOT {n}", after]
    for name, body in files.items():
        open(os.path.join(fn, name + ".mcfunction"), "w").write("\n".join(body) + "\n")


def use_key(down):
    from Xlib import X, display
    from Xlib.ext import xtest
    d = display.Display(":97")
    xtest.fake_input(d, X.ButtonPress if down else X.ButtonRelease, 3)
    d.sync()


def main():
    out = os.path.abspath(sys.argv[1])
    os.makedirs(out, exist_ok=True)
    rs.save()
    opts = os.path.join(rs.RUN, "options.txt")
    text = open(opts).read().replace("hideGui:true", "hideGui:false")
    open(opts, "w").write(text)
    datapack()
    log_path = "/tmp/vashta_shots.log"
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stderr=subprocess.DEVNULL)
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=rs.ROOT, env=env, stdout=open(log_path, "w"), stderr=subprocess.STDOUT,
                              start_new_session=True)
    taken = set()
    try:
        end = time.time() + 900
        while time.time() < end and client.poll() is None:
            time.sleep(1)
            text = open(log_path, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(3)
                    if n == "torch":
                        use_key(True)
                    time.sleep(3)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    if n == "torch":
                        use_key(False)
                    print("shot", n, flush=True)
            if len(taken) == len(VIEWS):
                time.sleep(25)
                subprocess.run(["import", "-window", "root", os.path.join(out, "after.png")], env=env)
                break
    finally:
        os.killpg(client.pid, signal.SIGTERM)
        xvfb.terminate()


if __name__ == "__main__":
    main()
