"""
Real in-game screenshots of the Weeping Angels, from the headless dev client (docs/headless-client.md): a line-up of
every pose and hunger, a statue being raised and woken, an angel drained with a siphon (needs python-xlib), drawings, a garden, then a survival player who looks away from
waking angels until they are taken. Needs what room_shots.py needs.

Run from the repo root: python3 tardis/tools/angel_shots.py <out dir> [first step] [last step]
  only those steps (the garden is always built), e.g. form woke
"""
import os
import signal
import subprocess
import sys
import time

import room_shots as rs

NAME = "angel_shots"
rs.SAVE = os.path.join(rs.RUN, "saves", NAME)
LOG = "/tmp/angel_shots.log"
FED = (0.0, 0.3, 0.65, 1.0)
AT = "summon tardis_rb:weeping_angel {x} 101 {z} {{NoAI:1b,Fed:{fed}f,AngelPose:{pose}b,Rotation:[{yaw}f,0f]}}"


def use(down):
    """Presses or lets go of the right mouse button."""
    from Xlib import X, display
    from Xlib.ext import xtest
    d = display.Display(":97")
    xtest.fake_input(d, X.ButtonPress if down else X.ButtonRelease, 3)
    d.sync()


def functions():
    """name -> (lines, ticks to the next); each is a step, shot once it has settled"""
    hedge = [f"setblock {x} {y} {z} mossy_stone_bricks" for x in range(-12, 13, 4) for z in (-12, 12) for y in (101, 102)]
    build = ["fill -24 101 -24 24 116 24 air", "fill -24 99 -24 24 99 24 stone", "fill -24 100 -24 24 100 24 grass_block",
             *hedge, *[f"setblock {x} 103 {z} lantern" for x in (-12, -4, 4, 12) for z in (-12, 12)],
             "kill @e[type=!player]"]
    row = [AT.format(x=-4.5 + 3 * i, z=0.5, fed=FED[i], pose=i, yaw=0) for i in range(4)]
    worn = [AT.format(x=-4.5 + 3 * i, z=0.5, fed=FED[i], pose=0, yaw=0) for i in range(4)]
    clear = "kill @e[type=tardis_rb:weeping_angel]"
    hunt = [clear, "time set 18000",
            *[f"summon tardis_rb:weeping_angel {x} 101 {z} {{Awake:1b,Fed:{f}f}}"
              for x, z, f in ((-3.5, 9.5, 1), (0.5, 11.5, .6), (4.5, 8.5, .2))],
            "effect give @a resistance 1 4", "gamemode survival @a", "tp @a 0.5 101 -4.5 0 0"]
    return [
        ("build", ["gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false",
                   "forceload add -32 -32 32 32", "time set 3000", *build], 200),
        ("poses", [*row, "gamemode creative @a", "tp @a 0.0 101 7.5 180 0"], 160),
        ("scream", ["tp @a 4.5 101 2.9 180 0"], 120),
        ("reach", ["tp @a 3.5 101 3.2 145 0"], 120),
        ("weep", ["tp @a -4.0 101 3 170 0"], 120),
        ("back", ["tp @a -1.5 101 -5 0 5"], 120),
        ("hunger", [clear, *worn, "tp @a 0.0 101 7.5 180 0"], 160),
        ("dusk", ["time set 13200", "tp @a 0.0 101 6 180 -5"], 120),
        ("form", [clear, "kill @e[type=item]", "time set 3000", "gamemode creative @a", "clear @a",
                  "setblock -2 101 0 stone_bricks", "setblock -2 102 0 stone_bricks", "setblock -3 102 0 smooth_stone",
                  "setblock -1 102 0 smooth_stone", "setblock 2 101 0 stone_bricks", "setblock 2 102 0 stone_bricks",
                  "setblock 1 102 0 smooth_stone", "setblock -2 103 0 tardis_rb:angel_face[facing=south]",
                  "setblock 3 101 0 tardis_rb:angel_face[facing=south]", "tp @a 0.5 101 4.5 180 5"], 120),
        ("statues", ["fill -4 101 -1 5 104 1 air",
                     *[f"setblock {3 * i - 4} 10{1 + u} 0 tardis_rb:angel_statue[rotation=0,half={h}]"
                       + (f"{{Pose:{i}b}}" if not u else "") for i in range(4) for u, h in enumerate(("lower", "upper"))],
                     AT.format(x=0.5, z=-3.5, fed=1.0, pose=0, yaw=0)], 120),
        ("wake", [clear, "fill -6 101 -4 8 104 1 air",
                  *[f"setblock {x} 10{1 + u} 0 tardis_rb:angel_statue[rotation=0,half={h}]"
                    + ("{Energy:6000d}" if not u else "") for x in (-1, 2) for u, h in enumerate(("lower", "upper"))],
                  "tp @a 0.5 101 9.5 0 0"], 60),
        ("woke", ["execute as @a at @s run tp @s ~ ~ ~ 180 0"], 60),
        ("siphon", [clear, "gamemode survival @a", "fill -6 101 -4 8 104 1 air", AT.format(x=0.5, z=0.5, fed=0.6, pose=2, yaw=0),
                    "item replace entity @a weapon.mainhand with tardis_rb:time_siphon", "tp @a 0.5 101 4.5 180 8"], 240),
        ("siphoned", [], 60),
        ("pages", ["clear @a", clear, "time set 3000", "fill -5 101 -3 5 104 -3 stripped_dark_oak_log[axis=x]",
                   *[f"summon item_frame {2 * i - 3} 102 -2 {{Facing:3b,Item:{{id:'tardis_rb:angel_drawing',count:1,"
                     f"components:{{'tardis_rb:angel_likeness':{{real:1b,grown:{g}f,since:-1L,ticks:6000}}}}}}}}"
                     for i, g in enumerate((0, .3, .55, .8))],
                   "give @a tardis_rb:sketchbook", "gamemode creative @a", "tp @a 0.5 101 1.2 180 0"], 120),
        ("garden", ["kill @e[type=!player]", "fill -5 101 -3 5 104 -3 air",
                    "place feature tardis_rb:angel_garden 0 101 0", "tp @a 0.5 104 12.5 180 25"], 120),
        ("garden2", ["tp @a 1.5 101 0.5 -120 0"], 100),
        ("night", hunt, 60),
        *[(f"night{i}", ["execute as @a at @s run tp @s ~ ~ ~ 180 0", "schedule function shots:turn_back 8t"], 60)
          for i in range(2, 6)], ("taken", ["execute as @a at @s run tp @s ~ ~ ~ 180 0"], 300), ("taken2", [], 100),
        ("end", ["say SHOTS done"], 20),
    ]


def pack(first, last):
    root = os.path.join(rs.SAVE, "datapacks", "shots")
    fn = os.path.join(root, "data", "shots", "function")
    tags = os.path.join(root, "data", "minecraft", "tags", "function")
    os.makedirs(fn)
    os.makedirs(tags)
    with open(os.path.join(root, "pack.mcmeta"), "w") as f:
        f.write('{"pack":{"pack_format":48,"description":"angel shots"}}')
    with open(os.path.join(tags, "load.json"), "w") as f:
        f.write('{"values":["shots:load"]}')
    steps = functions()
    names = [s[0] for s in steps]
    steps = steps[:1] + steps[max(1, names.index(first)):names.index(last) + 1] + steps[-1:]
    bodies = {"load": ["schedule function shots:wait 20t"],
              # nothing starts until the player is in
              "wait": ["execute unless entity @a run schedule function shots:wait 20t",
                       "execute if entity @a run schedule function shots:build 100t"]}
    bodies["turn_back"] = ["execute as @a at @s run tp @s ~ ~ ~ 0 0"]
    for i, (name, lines, ticks) in enumerate(steps):
        nxt = [f"schedule function shots:{steps[i + 1][0]} {ticks}t"] if i + 1 < len(steps) else []
        bodies[name] = lines + [f"say SHOT {name}"] + nxt
    for name, body in bodies.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(body) + "\n")


def main():
    import re
    out = os.path.abspath(sys.argv[1])
    os.makedirs(out, exist_ok=True)
    rs.save()
    opts = os.path.join(rs.RUN, "options.txt")
    text = open(opts).read().replace("fov:0.25", "fov:0.0").replace("hideGui:true\n", "")
    with open(opts, "w") as f:
        f.write(text)
    pack(*(sys.argv[2:4] + ["poses", "taken2"][len(sys.argv) - 2:]))
    xvfb = subprocess.Popen(["Xvfb", ":97", "-screen", "0", "1280x720x24"], stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL)
    env = dict(os.environ, DISPLAY=":97", LIBGL_ALWAYS_SOFTWARE="1")
    log = open(LOG, "w")
    client = subprocess.Popen(["./gradlew", ":tardis:runClient", f"-PquickPlay={NAME}", "-PwindowSize=1280x720"],
                              cwd=rs.ROOT, env=env, stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
    taken = set()
    names = [s[0] for s in functions()]
    try:
        deadline = time.time() + 540
        while time.time() < deadline and client.poll() is None:
            time.sleep(0.5)
            text = open(LOG, errors="replace").read()
            for n in re.findall(r"SHOT (\w+)", text):
                if n not in taken:
                    taken.add(n)
                    if n == "siphon":
                        use(True)  # until the next shot
                    time.sleep(4 if n in ["build", "poses", "hunger", "pages", "garden", "form", "statues"] else 1)
                    subprocess.run(["import", "-window", "root", os.path.join(out, n + ".png")], env=env)
                    if n == "siphoned":
                        use(False)
                    print("shot", n, flush=True)
            if "to a broken mod state" in text:
                print("the client failed to load; see", LOG)
                break
            if "SHOTS done" in text:
                break
    finally:
        os.killpg(client.pid, signal.SIGTERM)
        # the game itself is a child of Gradle's daemon
        subprocess.run(["pkill", "-f", f"quickPlaySingleplayer {NAME}"])
        xvfb.terminate()


if __name__ == "__main__":
    main()
