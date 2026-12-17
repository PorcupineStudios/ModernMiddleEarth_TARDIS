"""
Real in-game screenshots of one of The Cyberman Mod's exteriors on a TARDIS with our room inside, from the headless dev
client (docs/headless-client.md): the box from all round in daylight and at dusk (the glass glows), its doors open, and
its interior doors from our room. Made for the steampunk exterior (tools/steampunk_exterior.py, Kayla 2026-12-17).

Needs Xvfb, ImageMagick `import`, nbtlib, and the GameTest server's world in tardis/run/world (run
`:tardis:runGameTestServer` once). Run from the repo root:
  python3 tardis/tools/exterior_shots.py [exterior id] [out dir]
  default tardis_rb:steampunk, /mnt/project-files/steampunk-exterior/shots
"""
import os
import re
import shutil
import signal
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import cyberman_shots  # noqa: E402  (same save and datapack set-up)
import room_shots  # noqa: E402

ROOT = room_shots.ROOT
SAVE = cyberman_shots.SAVE
# the box lands 2 blocks south of where the player stood (they face south), doors to the north; every view is placed
# from that spot (a marker), x z relative to it, then yaw and pitch
AT = "execute as @a at @e[tag=shots_origin,limit=1] run tp @s"
OUTSIDE = [
    ("front", [f"{AT} ~0.5 ~1.5 ~-2.5 0 5"]),
    ("front_left", [f"{AT} ~-2.5 ~1.5 ~-0.5 -45 10"]),
    ("left", [f"{AT} ~-3.5 ~1.5 ~2.5 -90 8"]),
    ("back", [f"{AT} ~3.5 ~2 ~6.5 143 12"]),
    ("right", [f"{AT} ~4.5 ~1.5 ~2.5 90 8"]),
    ("roof", [f"{AT} ~-1.5 ~5.5 ~0.5 -45 50"]),
    ("door_close", [f"{AT} ~0.5 ~1 ~0 0 10"]),
    ("dusk", ["time set 13400", f"{AT} ~-2.5 ~1.5 ~-0.5 -45 10"]),
    ("open", ["time set 6000", "execute as @a run tardis door", f"{AT} ~0.5 ~1.5 ~-2.5 0 5"]),
]
INSIDE = [
    ("in_front", ["execute as @a at @s run tp @s ~ ~ ~-3.5 0 8"]),
    ("in_open", ["execute as @a run tardis door", "execute as @a at @s run tp @s ~-1.6 ~ ~-0.5 -10 8"]),
    ("in_open_side", ["execute as @a at @s run tp @s ~-0.6 ~ ~2.2 -45 15"]),
]


def datapack(room, exterior):
    cyberman_shots.datapack(room)
    fn = os.path.join(SAVE, "datapacks", "shots", "data", "shots", "function")
    for f in os.listdir(fn):
        os.remove(os.path.join(fn, f))
    lines = {
        "load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                 "time set 6000", "weather clear", "schedule function shots:make 200t"],
        "make": ["gamemode creative @a", "execute as @a at @s run tp @s ~ ~ ~ 0 10",
                 "execute as @a at @s run summon marker ~ ~ ~ {Tags:[\"shots_origin\"]}",
                 "execute as @a at @s run tardis create", f"execute as @a run tardis disguise {exterior}",
                 "say SHOTS made", "schedule function shots:o0 300t"],
    }
    views = [("o", OUTSIDE), ("i", INSIDE)]
    for p, (prefix, items) in enumerate(views):
        for i, (name, cmds) in enumerate(items):
            if i + 1 < len(items):
                nxt = [f"schedule function shots:{prefix}{i + 1} 300t"]
            elif p + 1 < len(views):
                nxt = ["execute as @a run tardis door", "execute as @a run tardis enter", "gamemode spectator @a",
                       f"schedule function shots:{views[p + 1][0]}0 240t"]
            else:
                nxt = ["say SHOTS done"]
            lines[f"{prefix}{i}"] = ["gamemode spectator @a"] + cmds + [f"say SHOT {name}"] + nxt
    for name, body in lines.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def main():
    exterior = sys.argv[1] if len(sys.argv) > 1 else "tardis_rb:steampunk"
    out = os.path.abspath(sys.argv[2] if len(sys.argv) > 2 else "/mnt/project-files/steampunk-exterior/shots")
    os.makedirs(out, exist_ok=True)
    room_shots.save()
    with open(os.path.join(room_shots.RUN, "options.txt"), "a") as f:
        f.write("chatVisibility:2\n")
    datapack("tardis_rb:create_console_room", exterior)
    xvfb = subprocess.Popen(["Xvfb", ":98", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":98", LIBGL_ALWAYS_SOFTWARE="1")
    logname = "/tmp/exterior_shots.log"
    log = open(logname, "w")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    try:
        deadline = time.time() + 1800
        while time.time() < deadline:
            time.sleep(1)
            text = open(logname, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    time.sleep(8)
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
