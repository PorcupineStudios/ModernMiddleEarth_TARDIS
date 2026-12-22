"""Finds and generates a Great Library in a normal world on a dev server, checks it, and leaves the world at
tardis/run/world_library for library_shots.py. Run from the repo root: python3 tardis/tools/library_world.py [seed]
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

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
RUN = os.path.join(ROOT, "tardis", "run")
WORLD = "world_library"
PORT, WORD = 25599, "library"


class Rcon:
    def __init__(self):
        self.s = socket.create_connection(("127.0.0.1", PORT), 900)
        self.send(3, WORD)

    def send(self, kind, body):
        data = struct.pack("<ii", 7, kind) + body.encode() + b"\0\0"
        self.s.sendall(struct.pack("<i", len(data)) + data)
        size = struct.unpack("<i", self.read(4))[0]
        return self.read(size)[8:-2].decode(errors="replace")

    def read(self, n):
        out = b""
        while len(out) < n:
            part = self.s.recv(n - len(out))
            if not part:
                raise EOFError
            out += part
        return out

    def __call__(self, command):
        return self.send(2, command)


def main():
    props = os.path.join(RUN, "server.properties")
    was = open(props).read()
    shutil.rmtree(os.path.join(RUN, WORLD), ignore_errors=True)
    new = dict(line.split("=", 1) for line in was.splitlines() if "=" in line and not line.startswith("#"))
    new.update({"level-name": WORLD, "level-seed": sys.argv[1] if len(sys.argv) > 1 else "4022", "enable-rcon": "true",
                "rcon.password": WORD, "rcon.port": str(PORT), "max-tick-time": "-1"})
    open(props, "w").write("\n".join(f"{k}={v}" for k, v in new.items()) + "\n")
    server = subprocess.Popen(["./gradlew", ":tardis:runServer"], cwd=ROOT, stdin=subprocess.DEVNULL,
                              stdout=open("/tmp/library_world.log", "w"), stderr=subprocess.STDOUT, start_new_session=True)
    try:
        for _ in range(400):
            time.sleep(1)
            try:
                rcon = Rcon()
                break
            except OSError:
                if server.poll() is not None:
                    sys.exit("the server stopped; see /tmp/library_world.log")
        t = time.time()
        found = rcon("locate structure tardis_rb:great_library")
        print(found.strip(), f"({time.time() - t:.1f} s)")
        x, z = (int(v) for v in re.search(r"\[(-?\d+), ~, (-?\d+)\]", found).groups())
        x, z = x // 16 * 16, z // 16 * 16
        t = time.time()
        print(rcon(f"forceload add {x - 48} {z - 48} {x + 63} {z + 63}"), f"({time.time() - t:.1f} s)")
        time.sleep(15)
        info = ""
        for y in range(60, -40, -4):
            info = rcon(f"execute positioned {x + 8} {y} {z + 8} run great_library info")
            if "floor 1" in info:
                break
        print(info)
        json.dump({"x": x, "z": z, "info": info}, open(os.path.join(RUN, WORLD + ".json"), "w"))
        print(rcon("execute if entity @e[type=tardis_rb:vashta_suit]"))
        print(rcon("save-all flush"))
    finally:
        # Gradle's daemon owns the server's process, so killing gradlew alone would leave it running
        try:
            Rcon()("stop")
        except (OSError, EOFError):
            pass
        try:
            server.wait(60)
        except subprocess.TimeoutExpired:
            os.killpg(server.pid, signal.SIGTERM)
        open(props, "w").write(was)


if __name__ == "__main__":
    main()
