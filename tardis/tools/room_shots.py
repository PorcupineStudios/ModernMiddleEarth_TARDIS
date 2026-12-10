"""
Real in-game screenshots of a console room structure, from the headless dev client (docs/headless-client.md).
Places the structure in a flat test world at 0,100,0 (its corner) and moves a
spectator through the views below, taking a screenshot of each. Needs Xvfb, ImageMagick `import`, nbtlib, and the
GameTest server's world in tardis/run/world (run `:tardis:runGameTestServer` once).

Run from the repo root: python3 tardis/tools/room_shots.py [structure id] [out dir]
  default tardis_rb:interior/console_room_create, tardis/tools/create_room/in_game
"""
import os
import re
import shutil
import signal
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RUN = os.path.join(ROOT, "tardis", "run")
SAVE = os.path.join(RUN, "saves", "room_shots")
CORNER = (0, 100, 0)
ROOM_MIN = (-15, -6, -15)   # the Create room's corner from the console block (create_room.ROOM_MIN)
# name: (x, y, z from the console block's floor, yaw, pitch); yaw 180 looks north, -90 east, 90 west, 0 south
VIEWS = {
    "door": (0.5, 0.0, 6.8, 180, 2),
    "north": (0.5, 0.0, 3.5, 180, -22),
    "east": (-4.5, 0.0, -1.0, -90, -5),
    "west": (5.5, 0.0, -1.0, 90, -5),
    "gallery": (-8.5, 5.0, 5.5, -140, 18),
    "deck": (-2.5, -3.0, -6.0, -115, -5),
    "dome": (2.5, 0.0, 3.5, 160, -65),
    "engine": (0.5, -4.0, 4.6, 180, 8),
    "ports": (-5.5, -3.0, -3.5, 120, 12),
}


def datapack(structure):
    ox, oy, oz = (CORNER[i] - ROOM_MIN[i] for i in range(3))   # the console block
    fn = os.path.join(SAVE, "datapacks", "shots", "data", "shots", "function")
    os.makedirs(fn, exist_ok=True)
    os.makedirs(os.path.join(SAVE, "datapacks", "shots", "data", "minecraft", "tags", "function"), exist_ok=True)
    with open(os.path.join(SAVE, "datapacks", "shots", "pack.mcmeta"), "w") as f:
        f.write('{"pack":{"pack_format":48,"description":"room shots"}}')
    with open(os.path.join(SAVE, "datapacks", "shots", "data", "minecraft", "tags", "function", "load.json"),
              "w") as f:
        f.write('{"values":["shots:load"]}')
    lines = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "time set 18000", "forceload add -16 -16 48 48", "schedule function shots:place 60t"],
             "place": ["fill -2 98 -2 34 127 30 air", f"place template {structure} {CORNER[0]} {CORNER[1]} {CORNER[2]}",
                       "gamemode spectator @a", "say SHOTS placed", "schedule function shots:v0 240t"]}
    names = list(VIEWS)
    for i, n in enumerate(names):
        x, y, z, yaw, pitch = VIEWS[n]
        nxt = [f"schedule function shots:v{i + 1} 140t"] if i + 1 < len(names) else ["say SHOTS done"]
        lines[f"v{i}"] = [f"tp @a {ox + x} {oy + y} {oz + z} {yaw} {pitch}", f"say SHOT {n}"] + nxt
    for name, body in lines.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def save():
    import nbtlib
    shutil.rmtree(SAVE, ignore_errors=True)
    shutil.copytree(os.path.join(RUN, "world"), SAVE, ignore=shutil.ignore_patterns("session.lock", "playerdata"))
    shutil.rmtree(os.path.join(SAVE, "datapacks", "shots"), ignore_errors=True)
    f = nbtlib.load(os.path.join(SAVE, "level.dat"))
    f["Data"]["confirmedExperimentalSettings"] = nbtlib.Byte(1)
    f["Data"]["GameType"] = nbtlib.Int(3)
    f["Data"]["allowCommands"] = nbtlib.Byte(1)
    f.save()
    opts = os.path.join(RUN, "options.txt")
    with open(opts, "w") as f:
        f.write("onboardAccessibility:false\npauseOnLostFocus:false\nrenderDistance:6\nfov:0.25\nguiScale:2\n"
                "tutorialStep:none\nhideGui:true\n")
    ip = os.path.join(RUN, "config", "immersive_portals.json")
    if os.path.exists(ip):
        t = open(ip).read().replace('"initialScreenShown": false', '"initialScreenShown": true')
        open(ip, "w").write(t)


def main():
    structure = sys.argv[1] if len(sys.argv) > 1 else "tardis_rb:interior/console_room_create"
    out = os.path.abspath(sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, "create_room", "in_game"))
    os.makedirs(out, exist_ok=True)
    save()
    datapack(structure)
    xvfb = subprocess.Popen(["Xvfb", ":98", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":98", LIBGL_ALWAYS_SOFTWARE="1")
    log = open("/tmp/room_shots.log", "w")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    try:
        deadline = time.time() + 1200
        while time.time() < deadline:
            time.sleep(1)
            text = open("/tmp/room_shots.log", errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(5)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text:
                break
            if client.poll() is not None:
                print("the client stopped; see /tmp/room_shots.log")
                break
    finally:
        os.killpg(client.pid, signal.SIGTERM)
        xvfb.terminate()
        subprocess.run("pkill -f 'fml.modFolders=ringbearer_api' || true", shell=True)


if __name__ == "__main__":
    main()
