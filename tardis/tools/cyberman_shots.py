"""
Real in-game screenshots of a TARDIS of The Cyberman Mod's with one of our rooms inside (docs/plans/cyberman-addon.md),
from the headless dev client (docs/headless-client.md): the box outside, then its interior door from the room, shut and
open, from the front and both sides. Made for the door fit (Kayla 2026-12-15: "Making sure the Tardis door is in the
right place of our interiors and doesn't have empty space around the sides").

Needs Xvfb, ImageMagick `import`, nbtlib, and the GameTest server's world in tardis/run/world (run
`:tardis:runGameTestServer` once). Run from the repo root:
  python3 tardis/tools/cyberman_shots.py [room id] [out dir]
  default tardis_rb:create_console_room, /mnt/project-files/cyberman-addon/door
The room is the one a claimed box of ours gets (data tardis/cyberman_rooms, overridden in the save's datapack).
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
import room_shots  # noqa: E402  (same save set-up)

ROOT = room_shots.ROOT
SAVE = os.path.join(room_shots.RUN, "saves", "room_shots")
# name: commands run as the player before the shot (relative to where /tardis enter puts them: just inside the door,
# looking into the room; the door is about 1.5 blocks behind, to the south)
VIEWS = [
    ("in_front", ["execute as @a at @s run tp @s ~ ~ ~-3.5 0 8"]),
    ("in_close", ["execute as @a at @s run tp @s ~ ~ ~2 0 8"]),
    ("in_left", ["execute as @a at @s run tp @s ~-1.6 ~ ~0.3 -40 8"]),
    ("in_right", ["execute as @a at @s run tp @s ~3.2 ~ ~ 40 8"]),
    ("open_front", ["execute as @a run tardis door", "execute as @a at @s run tp @s ~-1.6 ~ ~-2.5 0 8"]),
    ("open_left", ["execute as @a at @s run tp @s ~-1.6 ~ ~2.2 -40 8"]),
    # close up on the door's edges, shut, where depth fighting shows (Kayla 2026-12-15)
    ("edge_left", ["execute as @a run tardis door", "execute as @a at @s run tp @s ~0.7 ~0.3 ~2.1 -35 10"]),
    ("edge_right", ["execute as @a at @s run tp @s ~1.8 ~ ~ 35 10"]),
]


def datapack(room):
    fn = os.path.join(SAVE, "datapacks", "shots", "data", "shots", "function")
    os.makedirs(fn, exist_ok=True)
    tags = os.path.join(SAVE, "datapacks", "shots", "data", "minecraft", "tags", "function")
    os.makedirs(tags, exist_ok=True)
    with open(os.path.join(SAVE, "datapacks", "shots", "pack.mcmeta"), "w") as f:
        f.write('{"pack":{"pack_format":48,"description":"cyberman shots"}}')
    with open(os.path.join(tags, "load.json"), "w") as f:
        f.write('{"values":["shots:load"]}')
    rooms = os.path.join(SAVE, "datapacks", "shots", "data", "tardis_rb", "tardis", "cyberman_rooms")
    os.makedirs(rooms, exist_ok=True)
    with open(os.path.join(rooms, "rooms.json"), "w") as f:
        json.dump({"claimed": room, "unclaimed": room}, f)
    lines = {
        "load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                 "time set 6000", "schedule function shots:make 200t"],
        "make": ["gamemode creative @a", "execute as @a at @s run tp @s ~ ~ ~ 0 10",
                 "execute as @a at @s run tardis create", "say SHOTS made", "schedule function shots:outside 200t"],
        "outside": ["execute as @a at @s run tp @s ~-2 ~1 ~-2 -30 15", "say SHOT exterior",
                    "schedule function shots:enter 120t"],
        "enter": ["execute as @a run tardis enter", "gamemode spectator @a", "schedule function shots:v0 200t"],
    }
    for i, (name, cmds) in enumerate(VIEWS):
        nxt = [f"schedule function shots:v{i + 1} 140t"] if i + 1 < len(VIEWS) else ["say SHOTS done"]
        lines[f"v{i}"] = cmds + [f"say SHOT {name}"] + nxt
    for name, body in lines.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def main():
    room = sys.argv[1] if len(sys.argv) > 1 else "tardis_rb:create_console_room"
    out = os.path.abspath(sys.argv[2] if len(sys.argv) > 2 else "/mnt/project-files/cyberman-addon/door")
    os.makedirs(out, exist_ok=True)
    room_shots.save()
    datapack(room)
    xvfb = subprocess.Popen(["Xvfb", ":98", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":98", LIBGL_ALWAYS_SOFTWARE="1")
    logname = "/tmp/cyberman_shots.log"
    log = open(logname, "w")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    try:
        deadline = time.time() + 1500
        while time.time() < deadline:
            time.sleep(1)
            text = open(logname, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(6)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text:
                time.sleep(8)
                break
            if client.poll() is not None:
                print("the client stopped; see " + logname)
                break
    finally:
        try:
            os.killpg(client.pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        xvfb.terminate()
        subprocess.run("pkill -f 'fml.modFolders=ringbearer_api' || true", shell=True)
        shutil.rmtree(os.path.join(SAVE, "datapacks", "shots"), ignore_errors=True)


if __name__ == "__main__":
    main()
