#!/usr/bin/env python3
"""
Finds a Silurian shelter in a normally generated world and photographs it from the headless dev client
(docs/headless-client.md). Two steps, so that views can be changed without generating the world again:

    python3 tardis/tools/silurian_shots.py world          a dedicated server makes the world, locates a shelter, checks
                                                          its core through /silurian status, saves
    python3 tardis/tools/silurian_shots.py shots [dir] [name...]   the client opens a copy and takes the views below

Needs Xvfb, ImageMagick's import and nbtlib. Run from the repository root.
"""
import json
import os
import re
import shutil
import signal
import socket
import struct
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RUN = os.path.join(ROOT, "tardis", "run")
WORLD = "silurian-world"
FOUND = os.path.join(RUN, "silurian_shelter.json")
PORT, PASSWORD = 25599, "local"


class Rcon:
    """The game's own remote console protocol."""

    def __init__(self):
        self.s = socket.create_connection(("127.0.0.1", PORT), 120)
        self.send(3, PASSWORD)

    def send(self, kind, text):
        body = struct.pack("<ii", 1, kind) + text.encode() + b"\0\0"
        self.s.sendall(struct.pack("<i", len(body)) + body)
        n = struct.unpack("<i", self.read(4))[0]
        return self.read(n)[8:-2].decode()

    def read(self, n):
        out = b""
        while len(out) < n:
            part = self.s.recv(n - len(out))
            if not part:
                raise EOFError
            out += part
        return out

    def __call__(self, command):
        answer = self.send(2, command)
        print(">", command, "\n ", answer[:300], flush=True)
        return answer


def world():
    os.makedirs(RUN, exist_ok=True)
    shutil.rmtree(os.path.join(RUN, WORLD), ignore_errors=True)
    open(os.path.join(RUN, "eula.txt"), "w").write("eula=true\n")
    open(os.path.join(RUN, "server.properties"), "w").write("\n".join([
        "online-mode=false", "level-seed=418820253", f"level-name={WORLD}", "enable-rcon=true", f"rcon.port={PORT}",
        f"rcon.password={PASSWORD}", "view-distance=6", "max-tick-time=-1"]) + "\n")
    log = open("/tmp/silurian_world.log", "w")
    server = subprocess.Popen(["./gradlew", ":tardis:runServer"], cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    try:
        for _ in range(300):
            time.sleep(1)
            text = open("/tmp/silurian_world.log", errors="replace").read()
            if "RCON running" in text and "Done (" in text:
                break
            if server.poll() is not None:
                sys.exit("the server stopped; see /tmp/silurian_world.log")
        rcon = Rcon()
        at = "execute in minecraft:overworld run "
        where = rcon(at + "locate structure tardis_rb:silurian_shelter")
        m = re.search(r"\[(-?\d+), .*?, (-?\d+)\]", where)
        x, z = int(m[1]) + 8, int(m[2]) + 8
        rcon(at + f"forceload add {x - 40} {z - 40} {x + 40} {z + 40}")
        for _ in range(60):
            time.sleep(2)
            status = rcon(f"execute in minecraft:overworld positioned {x} 0 {z} run silurian status")
            m = re.search(r"at (-?\d+), (-?\d+), (-?\d+)", status)
            if m:
                json.dump([int(v) for v in m.groups()], open(FOUND, "w"))
                break
        rcon("save-all flush")
        rcon("stop")
        server.wait(120)
    finally:
        if server.poll() is None:
            os.killpg(server.pid, signal.SIGTERM)
        # the GameTest server reads this file too, and would run its tests in our world
        os.remove(os.path.join(RUN, "server.properties"))


# taken as fast as they can be, to catch what lasts a moment
BURST = {"fight": 14, "snare": 5}


def look(x, y, z, tx, ty, tz):
    """Yaw and pitch from a player's feet at one place to see another."""
    import math
    dx, dy, dz = tx - x, ty - (y + 1.62), tz - z
    return math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz)))


# name: (commands first, eye from the core, looked at from the core). {x} {y} {z} are the core's.
VIEWS = {
    "hub": ([], (7, 1.2, 0.5), (-2, 1.2, 0.5)),
    "hub_wide": ([], (-7.5, 0.2, 1.5), (3, 2.5, -1)),
    "east": ([], (12, 0, 0.5), (24, 1, 0.5)),
    "west": ([], (-11, 0, 0.5), (-24, 1, 0.5)),
    "south": ([], (0.5, 0, 12), (0.5, 1, 24)),
    "north": ([], (0.5, 0, -11), (0.5, 1, -24)),
    "awake": (["silurian noise 150"], (7, 1.2, 0.5), (-2, 1.2, 0.5)),
    # last of these, once the land over the shelter is loaded
    "surface": ([], "surface", None),
}


def shots(out, only):
    import nbtlib
    x, y, z = json.load(open(FOUND))
    save = os.path.join(RUN, "saves", WORLD)
    shutil.rmtree(save, ignore_errors=True)
    shutil.copytree(os.path.join(RUN, WORLD), save, ignore=shutil.ignore_patterns("session.lock", "playerdata"))
    f = nbtlib.load(os.path.join(save, "level.dat"))
    f["Data"]["confirmedExperimentalSettings"] = nbtlib.Byte(1)
    f["Data"]["GameType"] = nbtlib.Int(3)
    f["Data"]["allowCommands"] = nbtlib.Byte(1)
    f.save()
    open(os.path.join(RUN, "options.txt"), "w").write("onboardAccessibility:false\npauseOnLostFocus:false\nrenderDistance:6\n"
                                                      "fov:0.0\nguiScale:2\ntutorialStep:none\nchatVisibility:2\ngamma:0.6\n")
    ip = os.path.join(RUN, "config", "immersive_portals.json")
    if os.path.exists(ip):
        text = open(ip).read().replace('"initialScreenShown": false', '"initialScreenShown": true')
        open(ip, "w").write(text)
    fn = os.path.join(save, "datapacks", "shots", "data", "shots", "function")
    tags = os.path.join(save, "datapacks", "shots", "data", "minecraft", "tags", "function")
    os.makedirs(fn)
    os.makedirs(tags)
    open(os.path.join(save, "datapacks", "shots", "pack.mcmeta"), "w").write('{"pack":{"pack_format":48,"description":"shots"}}')
    open(os.path.join(tags, "load.json"), "w").write('{"values":["shots:load"]}')
    over = "execute in minecraft:overworld positioned %d %d %d run " % (x, y, z)
    sx, sy, sz = x + 0.5, 250, z + 0.5
    steps = []

    def view(name, before, eye, at, wait=120):
        yaw, pitch = look(*eye, *at)
        steps.append((name, before + [over + f"tp @a {eye[0]:.2f} {eye[1]:.2f} {eye[2]:.2f} {yaw:.1f} {pitch:.1f}"], wait))
    for name, (before, eye, at) in VIEWS.items():
        if eye == "surface":
            lift = f"execute in minecraft:overworld positioned {x + 5} 0 {z + 5} positioned over motion_blocking_no_leaves run tp @a ~-7 ~9 ~-7 -45 45"
            steps.append((name, [lift], 160))
        else:
            view(name, [over + b for b in before], [x + eye[0], y + eye[1], z + eye[2]], [x + at[0], y + at[1], z + at[2]],
                 400 if name == "awake" else 120)
    stage = [over + f"fill {x - 9} {sy - 1} {z - 9} {x + 9} {sy - 1} {z + 9} tardis_rb:silurian_tiles",
             over + f"fill {x - 9} {sy} {z + 5} {x + 9} {sy + 6} {z + 5} tardis_rb:silurian_stone"]

    def summon(kind, dx, dz, yaw, tag):
        return over + f"summon tardis_rb:{kind} {sx + dx} {sy} {sz + dz} {{Rotation:[{yaw}f,0f],{tag}}}"

    def one(caste, dx, masked=0, extra="NoAI:1b,", heat=28, dz=2, yaw=180):
        return summon("silurian", dx, dz, yaw, f'{extra}Caste:"tardis_rb:{caste}",Masked:{masked}b,BodyHeat:{heat}f')
    clear = over + f"kill @e[type=!player,x={x - 20},y={sy - 5},z={z - 20},dx=40,dy=20,dz=40]"
    sweep = over + "kill @e[type=item]"
    view("castes", stage + [clear, one("warrior", -3, 1), one("warrior", -1), one("scholar", 1), one("elder", 3)],
         [sx, sy, sz - 4], [sx, sy + 1, sz + 2])
    view("faces", [], [sx - 1, sy + 0.1, sz - 0.2], [sx, sy + 1.6, sz + 2])
    view("backs", [clear, one("warrior", -2, 1, yaw=20), one("scholar", 0, yaw=0), one("elder", 2, yaw=-20)], [sx, sy, sz - 3], [sx, sy + 1, sz + 2])
    view("raptors", [clear, summon("shelter_raptor", -1.5, 1.5, 120, "NoAI:1b,BodyHeat:28f"), summon("shelter_raptor", 2, 2, 200, "NoAI:1b,BodyHeat:28f"),
                     summon("shelter_raptor", 0.5, -0.5, 150, "NoAI:1b,BodyHeat:28f,Age:-20000")], [sx, sy + 0.2, sz - 4.5], [sx, sy + 0.9, sz + 2])
    view("torpid", [clear, one("warrior", -2, 0, "", -20), one("scholar", 0, 0, "", -20), summon("shelter_raptor", 2.5, 2, 200, "BodyHeat:-20f"),
                    over + f"fill {x - 4} {sy} {z + 1} {x + 4} {sy} {z + 3} minecraft:air"], [sx, sy, sz - 3.5], [sx, sy + 0.6, sz + 2], 60)
    home = f"Home:[I;{x},{y},{z}],"
    view("fight", [clear, over + f"fill {x - 9} {sy} {z + 5} {x + 9} {sy + 6} {z + 5} air", one("warrior", -5, 1, home, 28, 0, -90), one("warrior", -4, 0, home, 28, 3, -90),
                   over + "silurian noise 200",
                   over + f"summon minecraft:villager {sx + 5} {sy} {sz + 1} {{NoAI:1b,Health:900f,attributes:[{{id:\"minecraft:generic.max_health\",base:900}}]}}"], [sx, sy + 1, sz - 7], [sx, sy + 1, sz + 2], 45)
    rider = f'{{id:"tardis_rb:silurian",Caste:"tardis_rb:warrior",Masked:1b,BodyHeat:28f,NoAI:1b}}'
    view("riding", [clear, over + f'summon tardis_rb:shelter_raptor {sx} {sy} {sz + 1} {{Rotation:[120f,0f],NoAI:1b,BodyHeat:28f,Passengers:[{rider}]}}'],
         [sx, sy + 0.8, sz - 3], [sx, sy + 1.2, sz + 1])
    view("talk", [clear, one("elder", 0, extra=home), "gamemode creative @a", over + "silurian standing @p 45"], [sx, sy, sz - 1], [sx, sy + 1.6, sz + 2], 60)
    steps[-1][1].append(over + "schedule function shots:talk 30t")
    view("held", [clear, "gamemode creative @a", "item replace entity @a weapon.mainhand with tardis_rb:heat_ray"], [sx, sy, sz - 3], [sx, sy + 1.6, sz + 2], 60)
    view("masked", [clear, one("warrior", -2, yaw=150), summon("shelter_raptor", 2, 2, 200, "NoAI:1b,BodyHeat:28f"), "gamemode creative @a",
                    "item replace entity @a armor.head with tardis_rb:warrior_mask", "item replace entity @a weapon.mainhand with air",
                    over + f"fill {x - 4} {sy} {z + 1} {x + 4} {sy + 3} {z + 1} tardis_rb:silurian_stone"], [sx, sy, sz - 4], [sx, sy + 1.6, sz + 2], 60)
    view("snare", [clear, over + f"fill {x - 3} {sy - 1} {z - 3} {x + 3} {sy - 1} {z + 3} grass_block",
                   over + f"fill {x - 4} {sy} {z + 1} {x + 4} {sy + 3} {z + 1} air", "gamemode survival @a", "effect give @a resistance 60 4", over + "silurian snare @p"],
         [sx, sy, sz], [sx, sy, sz + 1.2], 30)
    for name, commands, _ in steps:
        # what falls from the last view's killed
        for i, c in enumerate(commands):
            if c == clear:
                commands.insert(i + 1, sweep)
                break
    if only:
        steps[:] = [s for s in steps if s[0] in only]
        first = next((i for i, s in enumerate(steps) if s[0] not in VIEWS), None)
        if first is not None and steps[first][0] != "castes":
            steps.insert(first, ("stage", stage, 20))
    lines = {"load": ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "time set 3000",
                      "schedule function shots:s0 100t"]}
    for i, (name, commands, wait) in enumerate(steps):
        after = f"schedule function shots:s{i + 1} 120t" if i + 1 < len(steps) else "schedule function shots:done 120t"
        lines[f"s{i}"] = ["gamemode spectator @a", "clear @a"] + commands + [f"schedule function shots:t{i} {wait}t"]
        lines[f"t{i}"] = [f"say SHOT {name}", after]
    lines["talk"] = ["execute as @p at @s run silurian talk @s"]
    lines["done"] = ["say SHOTS done"]
    for name, body in lines.items():
        open(os.path.join(fn, name + ".mcfunction"), "w").write("\n".join(body) + "\n")

    os.makedirs(out, exist_ok=True)
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    log = open("/tmp/silurian_shots.log", "w")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", f"-PquickPlay={WORLD}", "-PwindowSize=1280x720"], cwd=ROOT, env=env, stdout=log,
                              stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    try:
        end = time.time() + 540
        while time.time() < end:
            time.sleep(0.5)
            text = open("/tmp/silurian_shots.log", errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    burst = BURST.get(n, 1)
                    if burst == 1:
                        time.sleep(1.5)
                    for i in range(burst):
                        subprocess.run(["import", "-window", "root", os.path.join(out, n + (f"_{i}" if burst > 1 else "") + ".png")], env=env)
                    print("shot", n, flush=True)
            if "SHOTS done" in text or client.poll() is not None:
                break
    finally:
        try:
            os.killpg(client.pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        xvfb.terminate()
        # the game runs under Gradle's daemon, not under the client process: stop only the one with our save open
        for pid in filter(str.isdigit, os.listdir("/proc")):
            try:
                line = open(f"/proc/{pid}/cmdline", errors="replace").read()
            except OSError:
                continue
            if "quickPlaySingleplayer" in line and WORLD in line and int(pid) != os.getpid():
                os.kill(int(pid), signal.SIGTERM)


if __name__ == "__main__":
    if sys.argv[1:2] == ["world"]:
        world()
    else:
        shots(os.path.abspath(sys.argv[2] if len(sys.argv) > 2 else "/tmp/silurian_shots"), set(sys.argv[3:]))
