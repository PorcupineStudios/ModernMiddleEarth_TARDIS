"""Screenshots of the Great Library that library_world.py generated, from the headless dev client
(docs/headless-client.md). Run from the repo root, after library_world.py: python3 tardis/tools/library_shots.py <out>
"""
import json
import os
import re
import shutil
import signal
import subprocess
import sys
import time

import room_shots as rs

SPOT = re.compile(r"(lights|stairs|nest|camp|returns) \d-\w\d \((-?\d+), (-?\d+), (-?\d+)\)")


def views(w):
    """name: (commands, x, y, z, yaw, pitch). Room spots in the info are 8 east and 3 south of the room's corner."""
    x, z = w["x"], w["z"]
    floors = []
    for line in w["info"].splitlines()[1:]:
        if line.startswith("floor"):
            floors.append({m[1]: tuple(int(v) for v in m.groups()[1:]) for m in SPOT.finditer(line)})
    core = [int(v) for v in re.search(r"core (-?\d+), (-?\d+), (-?\d+)", w["info"]).groups()]
    vol = [int(v) for v in re.search(r"volume \d-\w\d-(\d) \((-?\d+), (-?\d+), (-?\d+)\)", w["info"]).groups()]
    top = floors[0]["lights"][1]
    run = "execute as @p at @s run "
    night = "effect give @a night_vision infinite 0 true"

    def room(f, name, dx, dy, dz, yaw, pitch, *commands):
        a, b, c = floors[f][name]
        return list(commands), a - 8 + dx, b + dy, c - 3 + dz, yaw, pitch

    out = {
        "outside": (["time set 1000", "effect clear @a"], x + 26, top + 39, z + 44, 145, 22),
        "hall": ([], x + 9.5, top + 29.2, z + 13.8, 160, 12),
        "atrium": ([night], x + 13.2, top + 4, z + 13.2, 135, -28),
        "stacks": ([], vol[1] - 0.5 + (-2 if vol[0] in (2, 4) else 2), vol[2] - 1, vol[3] + (3 if vol[0] in (1, 2) else -2),
                   180 if vol[0] in (1, 2) else 0, 5),
        "lighting_desk": room(0, "lights", 8.5, 0, 12.5, 170, 8),
        "camp": room(0, "camp", 11.5, 0, 13.0, 155, 10),
        "nest": room(1, "nest", 2.5, 0, 13.0, 222, 2),
        "stairs": room(0, "stairs", 7.5, 0, 2.2, 0, 32),
        "dark": room(0, "lights", 8.5, 0, 13.2, 180, 5, "effect clear @a"),
        "lit": room(0, "lights", 8.5, 0, 13.2, 180, 5, "gamemode creative @a", run + "great_library lights"),
        "core": ([run + "great_library wake"], core[0] + 0.5, core[1], core[2] + 4.8, 180, 8),
        "core_talk": ([run + "great_library talk"], core[0] + 0.5, core[1], core[2] + 4.8, 180, 8),
    }
    return out


def datapack(shots):
    data = os.path.join(rs.SAVE, "datapacks", "shots", "data")
    fn, tag = os.path.join(data, "shots", "function"), os.path.join(data, "minecraft", "tags", "function")
    os.makedirs(fn)
    os.makedirs(tag)
    open(os.path.join(rs.SAVE, "datapacks", "shots", "pack.mcmeta"), "w").write(
        '{"pack":{"pack_format":48,"description":"library shots"}}')
    open(os.path.join(tag, "load.json"), "w").write('{"values":["shots:load"]}')
    first = next(iter(shots.values()))
    files = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                      "gamerule sendCommandFeedback false", "gamerule keepInventory true", "schedule function shots:place 80t"],
             "place": ["gamemode spectator @a", "tp @a %s %s %s %s %s" % first[1:], "schedule function shots:v0 500t"]}
    names = list(shots)
    for i, n in enumerate(names):
        commands, *at = shots[n]
        after = f"schedule function shots:v{i + 1} 200t" if i + 1 < len(names) else "say SHOTS done"
        tp = "tp @a %s %s %s %s %s" % tuple(at)
        files[f"v{i}"] = [tp, *commands, f"schedule function shots:s{i} 60t"]
        files[f"s{i}"] = [tp, f"say SHOT {n}", after]
    for name, body in files.items():
        open(os.path.join(fn, name + ".mcfunction"), "w").write("\n".join(body) + "\n")


def main():
    out = os.path.abspath(sys.argv[1])
    os.makedirs(out, exist_ok=True)
    world = os.path.join(rs.RUN, "world")
    os.rename(world, world + "_aside")
    try:
        shutil.copytree(world + "_library", world)
        rs.save()
    finally:
        shutil.rmtree(world, ignore_errors=True)
        os.rename(world + "_aside", world)
    opts = os.path.join(rs.RUN, "options.txt")
    text = open(opts).read().replace("renderDistance:6", "renderDistance:8").replace("fov:0.25", "fov:0.5")
    open(opts, "w").write(text)
    shots = views(json.load(open(world + "_library.json")))
    datapack(shots)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    log = "/tmp/library_shots.log"
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stderr=subprocess.DEVNULL)
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", "-PquickPlay=room_shots", "-PwindowSize=1280x720"],
                              cwd=rs.ROOT, env=env, stdout=open(log, "w"), stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    try:
        end = time.time() + 1100
        while time.time() < end and client.poll() is None and len(taken) < len(shots):
            time.sleep(1)
            for n in re.findall(r"SHOT (\w+)", open(log, errors="replace").read()):
                if n not in taken:
                    taken.add(n)
                    time.sleep(3)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    print("shot", n, flush=True)
    finally:
        os.killpg(client.pid, signal.SIGTERM)
        xvfb.terminate()
        # the game is a child of Gradle's daemon, not of gradlew
        subprocess.run(["pkill", "-f", "quickPlaySingleplayer room_shots"])


if __name__ == "__main__":
    main()
