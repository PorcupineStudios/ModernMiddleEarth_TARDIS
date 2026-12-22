"""
In-game screenshots of the Ood from the headless dev client (docs/headless-client.md): every look side by side, faces close
up, red eyes, a communion, the talk screen, the dampers, song sight, and the Ood Sphere with its circle and compound.

Needs what room_shots.py needs (Xvfb, ImageMagick `import`, nbtlib, the GameTest server's world in tardis/run/world).
Run from the repo root: python3 tardis/tools/ood_shots.py [out dir] [only these views, comma separated]
"""
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import room_shots  # noqa: E402

SAVE = room_shots.SAVE
Y = 100  # a snow platform in the air
SPHERE = "execute in tardis_rb:ood_sphere run "


def ood(x, z, role="worker", condition="wild", yaw=180, extra=""):
    return ("summon tardis_rb:ood %s %s %s {NoAI:1b,Role:\"tardis_rb:%s\",Condition:\"%s\",Rotation:[%sf,0f]%s}"
            % (x, Y, z, role, condition, yaw, extra))


CLEAR = ["kill @e[type=tardis_rb:ood]", "kill @e[type=item]", "ood calm", "effect clear @a"]
LINE = [ood(-4, 0), ood(-2, 0, condition="captive"), ood(0, 0, condition="free"), ood(2, 0, "elder"),
        ood(4, 0, "sigma", "free")]
RED = ",Influence:\"tardis_rb:red_eye\""
# name: (commands, ticks to wait before the shot)
VIEWS = {
    "lineup": (CLEAR + LINE + [f"tp @a 0.5 {Y} -5.5 0 6"], 60),
    "faces": ([f"tp @a -1 {Y + .1} -2 0 0"], 40),
    "elder": ([f"tp @a 3.2 {Y + .2} -2 0 4"], 40),
    "side": ([f"tp @a -7.4 {Y + .1} -1.2 -70 4"], 40),
    "red_eye": (CLEAR + ["time set 13800", ood(-1.5, 0, condition="captive", extra=RED),
                         ood(1.5, 1, condition="captive", extra=RED), ood(0, 3, condition="free",
                                                                         extra=",Influence:\"tardis_rb:house\""),
                         f"tp @a 0.3 {Y} -3 0 2"], 60),
    "communion": (CLEAR + ["time set 13500", f"setblock 0 {Y} 0 soul_campfire"]
                  + [ood(x, z, condition=c).replace("NoAI:1b,", "") for x, z, c in (
                      (2, 2, "free"), (-2, 2, "wild"), (2, -2, "free"), (-2, -2, "wild"), (0, 3, "free"))]
                  + [f"execute positioned 0 {Y} 0 run ood communion", f"tp @a 0.5 {Y + 1.2} -6.5 0 14"], 200),
    "damper": (CLEAR + ["time set 13000", f"setblock 0 {Y} 0 tardis_rb:telepathic_damper",
                        f"setblock 2 {Y} 0 tardis_rb:telepathic_damper", f"setblock 3 {Y} 0 redstone_block",
                        f"fill -4 {Y} 0 -3 {Y + 1} 1 tardis_rb:ood_brain", f"tp @a -0.2 {Y} -3.6 0 10"], 60),
    "minds": ([f"fill -4 {Y} 0 4 {Y + 2} 1 stone", ood(-2, 5), ood(0, 6, extra=RED, condition="captive"),
               f"summon cow 3 {Y} 6 {{NoAI:1b}}", f"summon zombie 5 {Y} 7 {{NoAI:1b}}",
               "effect give @a tardis_rb:song_sight 600", f"tp @a 0.5 {Y} -5 0 4"], 60),
    "talk": (["effect clear @a", f"fill -4 {Y} 0 4 {Y + 2} 1 air"] + CLEAR + ["time set 6000",
              ood(0, 0, "elder", "free"), "ood standing @a[limit=1] 40", "gamemode creative @a", f"tp @a 0.5 {Y} -2.5 0 4",
              "execute as @a at @s run ood talk"], 60),
}


def found(name):
    """Where the GameTest run logged the nearest structure of this name (OodTests.dataLoads)."""
    m = re.search(rf"Nearest {name}: (-?\d+), (-?\d+), (-?\d+)", open(os.path.join(room_shots.RUN, "logs", "latest.log")).read())
    return int(m[1]), int(m[3])


def places():
    """The views of the structures as they were generated: a captive marks the compound's floor, an elder the circle's."""
    views = {}
    for name, who, tag in (("circle", 'Role:"tardis_rb:elder"', "ring"), ("compound", 'Condition:"captive"', "yard")):
        x, z = found("ood_" + name)
        views[name] = (["gamemode spectator @a", "time set 13000", SPHERE + f"forceload add {x - 60} {z - 60} {x + 60} {z + 60}",
                        SPHERE + "schedule function shots:%s 200t" % name,
                        SPHERE + f"tp @a {x} 200 {z} 0 30"], 500)
        mark = (f"execute in tardis_rb:ood_sphere positioned {x} 100 {z} at @e[type=tardis_rb:ood,nbt={{{who}}},limit=1,"
                f"distance=..160] run summon marker {x}.5 ~ {z}.5 {{Tags:[\"{tag}\"]}}")
        go = f"execute in tardis_rb:ood_sphere as @a at @e[tag={tag},limit=1] run tp @s "
        if name == "circle":
            views["circle_close"] = ([mark, go + "~-9 ~6 ~-7 -50 28"], 160)
            views["land"] = (["time set 3000", go + "~50 ~30 ~50 -45 12"], 200)
        else:
            views["compound_over"] = ([mark, go + "~-20 ~22 ~34 -150 32"], 200)
            views["gate"] = ([go + "~0 ~1 ~30 180 0"], 100)
            views["brain"] = ([go + "~10 ~2.5 ~9 132 10"], 100)
            views["crate"] = ([go + "~-6 ~0.3 ~-11 90 2"], 100)
    return views


def datapack(names):
    sites = {n: found("ood_" + n) for n in ("circle", "compound")}
    pack = os.path.join(SAVE, "datapacks", "shots")
    fn = os.path.join(pack, "data", "shots", "function")
    tags = os.path.join(pack, "data", "minecraft", "tags", "function")
    os.makedirs(fn, exist_ok=True)
    os.makedirs(tags, exist_ok=True)
    with open(os.path.join(pack, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"pack_format": 48, "description": "ood shots"}}, f)
    with open(os.path.join(tags, "load.json"), "w") as f:
        json.dump({"values": ["shots:load"]}, f)
    lines = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "gamerule sendCommandFeedback false", "weather clear", "time set 6000",
                      "forceload add -32 -32 32 32", "schedule function shots:make 100t"],
             "make": [f"fill -14 {Y - 1} -14 14 {Y - 1} 14 snow_block", "gamemode spectator @a",
                      f"tp @a 0 {Y} -5 0 0", "schedule function shots:v0 100t"]}
    for n, (x, z) in sites.items():
        lines[n] = [SPHERE + f"place structure tardis_rb:ood_{n} {x} 100 {z}"]
    for i, n in enumerate(names):
        cmds, wait = VIEWS[n]
        lines[f"v{i}"] = cmds + [f"schedule function shots:s{i} {wait}t"]
        # the next view waits for the picture to be taken: a second or two of real time
        lines[f"s{i}"] = [f"say SHOT {n}", f"schedule function shots:v{i + 1} 70t" if i + 1 < len(names)
                          else "say SHOTS done"]
    for name, body in lines.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def games():
    """The process ids of the clients open on our save."""
    found = subprocess.run(["pgrep", "-f", "java.*quickPlaySingleplayer.*room_shots"], capture_output=True, text=True)
    return {int(p) for p in found.stdout.split()}


def main():
    out = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else "/mnt/project-files/ood/v1")
    VIEWS.update(places())
    names = sys.argv[2].split(",") if len(sys.argv) > 2 else list(VIEWS)
    os.makedirs(out, exist_ok=True)
    room_shots.save()
    datapack(names)
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    log = "/tmp/ood_shots.log"
    before = games()
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=room_shots.ROOT, env=env, stdout=open(log, "w"), stderr=subprocess.STDOUT,
                              start_new_session=True)
    taken = set()
    try:
        deadline = time.time() + 900
        while time.time() < deadline and client.poll() is None:
            time.sleep(0.3)
            text = open(log, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(1)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text and len(taken) == len(names):
                break
    finally:
        try:
            os.killpg(client.pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        xvfb.terminate()
        # the game itself is a child of the Gradle daemon: stop the one that appeared since we started
        for pid in games() - before:
            os.kill(pid, signal.SIGTERM)
        shutil.rmtree(os.path.join(SAVE, "datapacks", "shots"), ignore_errors=True)


if __name__ == "__main__":
    main()
