"""
Real in-game screenshots of the Sontarans from the headless dev client (docs/headless-client.md): ranks in a row, a
squad fighting, a stunned one, their machines. Needs Xvfb, ImageMagick `import`, nbtlib, and the GameTest server's world
in tardis/run/world (run `:tardis:runGameTestServer` once). Run from the repo root:
  python3 tardis/tools/sontaran_shots.py [out dir] [scene...]     default /tmp/sontarans, every scene
"""
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import room_shots  # noqa: E402  (same save set-up)

RANKS = ["trooper", "grenadier", "medic", "commander", "general"]


def one(rank, x, z, yaw, extra=""):
    return (f'summon tardis_rb:sontaran {x} 101 {z} {{NoAI:1b,PersistenceRequired:1b,rank:"tardis_rb:{rank}",'
            f'Rotation:[{yaw}f,0f]{extra}}}')


LINE = [one(r, 0.5 + 1.7 * (i - 2), 0.5, 0) for i, r in enumerate(RANKS)]
# clones at a tenth, half and nearly all of their growth: began is set back from the game's clock in the function
VATS = [c for i, (rank, look) in enumerate((("trooper", "trooper"), ("medic", "medic"), ("commander", "commander")))
        for c in (f"setblock {2 * i - 2} 101 0 tardis_rb:sontaran_clone_vat[half=lower,facing=south]",
                  f"setblock {2 * i - 2} 102 0 tardis_rb:sontaran_clone_vat[half=upper,facing=south]",
                  f'data merge block {2 * i - 2} 101 0 {{growing:"tardis_rb:{rank}",look:"{look}",'
                  f'began:{(0, -45000, -90000)[i]}L,takes:100000}}')]
SUIT = 'ArmorItems:[{id:"tardis_rb:sontaran_boots",count:1},{id:"tardis_rb:sontaran_greaves",count:1},{id:"tardis_rb:sontaran_cuirass",count:1},{id:"tardis_rb:sontaran_helmet",count:1}]'
CLEAR = ["kill @e[type=!player]", "fill -16 101 -16 16 112 16 air"]
# name: (commands, ticks to wait, camera x y z yaw pitch); the stage is a 33x33 lawn with its top at y 101
SCENES = {
    "line_front": (CLEAR + LINE, 60, (0.5, 101.2, 6.0, 180, 6)),
    "line_back": ([], 10, (0.5, 101.4, -5.0, 0, 8)),
    "face": ([], 10, (-2.9, 100.9, 2.3, 180, 0)),
    "commander": ([], 10, (3.4, 101.0, 3.0, 150, 4)),
    "stunned": (CLEAR + [one("trooper", -0.9, 0.5, 20, ",squad:[I;1,2,3,4],stun:4000,grenades:0"),
                         one("trooper", 1.7, 0.5, 200, ",squad:[I;1,2,3,5],stun:4000,grenades:0")], 60,
                (0.5, 101.2, 4.2, 180, 14)),
    "squad": (CLEAR + ["execute positioned -6 101 0 run sontaran squad 7",
                       "summon iron_golem 7 101 2 {attributes:[{id:\"generic.max_health\",base:900}],Health:900f}"],
              75, (0.5, 104.5, 11.0, 180, 24)),
    "squad_near": ([], 50, (-9.0, 103.0, 6.0, -125, 14)),
    "salute": (CLEAR + ["sontaran honour @p 100", "execute positioned 0 101 0 run sontaran squad 5"], 90,
               (0.5, 101.2, 5.5, 180, 8)),
    "sphere": (CLEAR + ["kill @e[type=tardis_rb:sontaran_scout_sphere]", "execute positioned 0 101 0 rotated 0 0 run sontaran sphere",
                        "setblock 5 101 3 tardis_rb:cordolaine_emitter"], 190, (1.5, 102.5, 9.5, 170, 12)),
    "emitter": ([], 10, (5.5, 100.8, 5.6, 180, 20)),
    "falling": (CLEAR + ["execute positioned 0 101 0 run sontaran sphere"], 50, (0.5, 101.0, 14.0, 180, -40)),
    "vats": (CLEAR + ["kill @e[type=tardis_rb:sontaran_scout_sphere]"] + VATS, 40, (0.5, 101.3, 4.6, 180, 6)),
    "rutan": (CLEAR + ["summon tardis_rb:rutan 0.5 101 0.5 {NoAI:1b,PersistenceRequired:1b}"], 60,
              (0.5, 100.6, 3.2, 180, 12)),
    "rutan_war": (CLEAR + ["execute positioned 5 101 0 run sontaran squad 4"]
                  + [f"summon tardis_rb:rutan {x} 101 {z} {{PersistenceRequired:1b}}" for x, z in ((-3, 0), (-4, 3))],
                  34, (0.5, 103.5, 9.5, 180, 22)),
    # the datapack makes this one discharge without pause (quick_rutans), so the picture falls on an arc
    "rutan_arc": (CLEAR + ["summon tardis_rb:rutan -2 101 0.5 {PersistenceRequired:1b}",
                           one("trooper", 2.5, 0.5, 90), one("trooper", 4.5, 2, 90),
                           "effect give @e[type=tardis_rb:sontaran] resistance infinite 4 true"], 60, (1.0, 101.4, 6.5, 180, 10)),
    # their armour on a person's body, front and back, beside the four pieces as items
    "suit": (CLEAR + ["summon armor_stand -0.7 101 0.5 {ShowArms:1b,NoBasePlate:1b,Rotation:[10f,0f]," + SUIT + "}",
                      "summon armor_stand 0.9 101 0.5 {ShowArms:1b,NoBasePlate:1b,Rotation:[200f,0f]," + SUIT + "}"]
             + [f"summon item_display {x} 101.4 0.8 {{item:{{id:\"tardis_rb:sontaran_{n}\",count:1}},item_display:\"gui\","
                f"transformation:{{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                f"scale:[0.6f,0.6f,0.6f]}}}}"
                for x, n in ((-3.1, "helmet"), (-2.2, "cuirass"), (2.3, "greaves"), (3.2, "boots"))], 60,
             (0.1, 100.7, 3.7, 180, 3)),
    "vat_near": ([], 10, (1.9, 101.1, 2.7, 160, 4)),
}


def quick_rutans(base):
    src = os.path.join(room_shots.ROOT, "tardis/src/main/resources/data/tardis_rb/tardis/rutan/settings.json")
    with open(src) as f:
        settings = json.load(f)
    settings["shock"].update(charge=6, cooldown=1)
    out = os.path.join(base, "data", "tardis_rb", "tardis", "rutan")
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "settings.json"), "w") as f:
        json.dump(settings, f)


def datapack(names):
    base = os.path.join(room_shots.SAVE, "datapacks", "shots")
    fn = os.path.join(base, "data", "shots", "function")
    tags = os.path.join(base, "data", "minecraft", "tags", "function")
    os.makedirs(fn, exist_ok=True)
    os.makedirs(tags, exist_ok=True)
    with open(os.path.join(base, "pack.mcmeta"), "w") as f:
        f.write('{"pack":{"pack_format":48,"description":"sontaran shots"}}')
    with open(os.path.join(tags, "load.json"), "w") as f:
        json.dump({"values": ["shots:load"]}, f)
    if "rutan_arc" in names:
        quick_rutans(base)
    lines = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "gamerule doMobLoot false", "gamerule sendCommandFeedback false", "time set 4000",
                      "weather clear 1000000", "schedule function shots:stage 160t"],
             "stage": ["gamemode spectator @a", "tp @a 0.5 104 8 180 20", "schedule function shots:floor 60t"],
             "floor": ["fill -16 98 -16 16 99 16 dirt", "fill -16 100 -16 16 100 16 grass_block",
                       f"schedule function shots:s_{names[0]} 20t"]}
    for i, name in enumerate(names):
        cmds, wait, cam = SCENES[name]
        nxt = f"schedule function shots:s_{names[i + 1]} 70t" if i + 1 < len(names) else "say SHOTS done"
        # the view first, then the wait: chunks and poses settle in front of the camera
        lines["s_" + name] = [f"tp @a {' '.join(map(str, cam))}"] + cmds + [f"schedule function shots:t_{name} {wait}t"]
        lines["t_" + name] = [f"tp @a {' '.join(map(str, cam))}", f"say SHOT {name}", nxt]
    for name, body in lines.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else "/tmp/sontarans")
    names = sys.argv[2:] or list(SCENES)
    os.makedirs(out, exist_ok=True)
    room_shots.save()
    datapack(names)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    logname = "/tmp/sontaran_shots.log"
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=room_shots.ROOT, env=env, stdout=open(logname, "w"), stderr=subprocess.STDOUT,
                              start_new_session=True)
    taken = set()
    try:
        deadline = time.time() + 900
        while time.time() < deadline and client.poll() is None:
            time.sleep(0.3)
            text = open(logname, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(1)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text and taken >= set(names):
                break
        else:
            print("the client stopped or ran out of time; see " + logname)
    finally:
        try:
            os.killpg(client.pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        xvfb.terminate()
        shutil.rmtree(os.path.join(room_shots.SAVE, "datapacks", "shots"), ignore_errors=True)


if __name__ == "__main__":
    main()
