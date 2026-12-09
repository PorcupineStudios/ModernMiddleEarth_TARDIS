"""
The console's fixed layout (docs/plans/console-redesign.md, section 2): six stations, one per panel, each with a rim
control, working rows and (later) a readout, and the tiers that put controls in their sockets. Replaces
tools/console_layout.py (2026-12-08): controls now name a KIND, and the interior style gives the model
(tools/console_kinds.py).

Writes:
  data/tardis_rb/tardis/station/<station>.json   panel, sockets (kind, u, v, scale), tiers (socket -> control)
  data/tardis_rb/tardis/control/<id>.json        kind, actions on the kind's parts, shows, notch, requirements
                                                 (requirements kept from the files already there)
  assets/tardis_rb/lang/en_us.json               names of new controls
  tools/console_stations/layout.png              every panel from above with its sockets, for review

Run from the repo root after tools/console_kinds.py: python3 tardis/tools/console_stations.py
"""
import json
import math
import os

from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources")
DATA = os.path.join(RES, "data", "tardis_rb", "tardis")
CDIR = os.path.join(DATA, "control")
SDIR = os.path.join(DATA, "station")
KINDS = os.path.join(RES, "assets", "tardis_rb", "console", "controls", "create")
LANG = os.path.join(RES, "assets", "tardis_rb", "lang", "en_us.json")
OUT = os.path.join(HERE, "console_stations")

# the panel (the Create body, tools/create_console.py): outer edge 1.8 blocks from the rotor axis, 15 degrees,
# 1.29 deep, rim lip 0.72 up (2026-12-08: "Bigger console, about 3.6 blocks"; low for hobbits)
APOTHEM, SLOPE, DEPTH, MARGIN, EDGE_Y = 1.8, 15.0, 1.2941, 0.08, 0.72
# who looks at it (2026-12-08: "the player ... might be hobbit height at 1.5 blocks, or tall like 3 blocks"): eye
# height and how far from the rim they stand (half their width + a little), in blocks
VIEWERS = {"hobbit (1.5 tall)": (1.3, 0.35), "player (1.8 tall)": (1.62, 0.35), "tall (3 tall)": (2.6, 0.6)}
MIN_GRAZE = 14.0    # the view ray must meet every socket at least this steeply, degrees
GAP, ROW_GAP = 0.04, 0.05
MIN_SCALE = 0.3


def half_width(v):
    return (APOTHEM - v * math.cos(math.radians(SLOPE))) * math.tan(math.radians(30)) - MARGIN


def footprint(kind):
    m = json.load(open(os.path.join(KINDS, kind + ".json")))
    pts = [p for part in m["parts"].values() for q in part["quads"] for p in q["v"]]
    return (max(p[0] for p in pts) - min(p[0] for p in pts), max(p[2] for p in pts) - min(p[2] for p in pts))


# actions per kind part, for building control files
def act(kind, action):
    part = {"lever": "handle", "hero_lever": "handle", "fader": "handle", "wheel": "wheel",
            "hero_wheel": "wheel", "dial": "knob", "hero_dial": "knob", "button": "button", "switch": "switch",
            "screen": "screen"}[kind]
    return {part: action}


# (control id, kind, actions, extra) per socket; extra: notch, shows, name, scale (relative)
def c(cid, kind, actions=None, **extra):
    return {"id": cid, "kind": kind, "actions": actions if actions is not None else {}, **extra}


X = [c("x_wheel_1", "wheel", act("wheel", "x4"))] + \
    [c(f"x_lever_{n + 1}", "fader", act("fader", f"x{n}")) for n in range(4)] + \
    [c("x_wheel_2", "wheel", act("wheel", "x5"))]
Z = [c("z_wheel_1", "wheel", act("wheel", "z4"))] + \
    [c(f"z_lever_{n + 1}", "fader", act("fader", f"z{n}")) for n in range(4)] + \
    [c("z_wheel_2", "wheel", act("wheel", "z5"))]

# station -> (panel, name, rim, rows); rim may be None (an empty socket kept for later tiers: Prime, Regulate)
STATIONS = {
    "outside": (0, "Outside", c("door_control", "hero_wheel", act("hero_wheel", "door")), [
        [c("facing_compass", "dial", act("dial", "facing"), notch=90), c("phase_key", "switch", act("switch", "phase_key")),
         c("phase_lever", "lever", act("lever", "phase")), c("thrusters", "switch", act("switch", "thrusters"))],
        [c("flight_yoke", "lever", act("lever", "pilot"))]]),
    "where_x": (1, "Where: X", ("hero_lever", "regulate"), [
        X, [c("x_lever_5", "fader", act("fader", "x6"), scale=1.2),
            c("relative_switch", "switch", act("switch", "relative"))]]),
    "where_zy": (2, "Where: Z and Y", None, [
        Z, [c("z_lever_5", "fader", act("fader", "z6"), scale=1.2),
            c("land_switch", "switch", act("switch", "land"))],
        [c(f"y_lever_{n + 1}", "dial", act("dial", f"y{n}"), notch=90) for n in range(4)]]),
    "go": (3, "Go", c("demat_lever", "hero_lever", act("hero_lever", "jump")), [
        [c("handbrake", "lever", act("lever", "handbrake")), c("randomiser", "button", act("button", "random")),
         c("fast_return", "button", act("button", "fast_return"))]]),
    "when": (4, "When", c("dimension_dial", "hero_dial", act("hero_dial", "destination")), [
        [c("time_drums", "drums", {f"drum_{n + 1}": f"time{n}" for n in range(3)}),
         c("time_unit_dial", "dial", act("dial", "time_unit"), notch=90), c("time_lever", "lever", act("lever", "time_from"))],
        [c("telepathic_circuits", "button", act("button", "none"))]]),
    "ship": (5, "Ship", ("hero_lever", "prime"), [
        [c("memory_bank", "memory", {f"slot_{n}": "memory" for n in range(20)}), c("save_switch", "switch", act("switch", "save")),
         c("scanner_screen", "screen", act("screen", "screen"))],
        [c("room_prev", "button", act("button", "schema_prev"), name="Previous Room Plan"),
         c("room_next", "button", act("button", "schema_next"), name="Next Room Plan"),
         c("room_build", "button", act("button", "add_room"), name="Build Room"),
         c("room_info", "button", act("button", "schema_info"), name="Room Plan Check"),
         c("room_deleter", "button", act("button", "none"))],
        [c("charge_gauge", "gauge", shows=["charge"], name="Charge Gauge"),
         c("rooms_gauge", "gauge", shows=["rooms"], name="Rooms Gauge")]]),
}
# controls the new layout replaces (split in two or more)
REPLACED = {"schema_chooser": "room_prev", "twin_gauge": None}


def fit(rim, rows, f):
    """Sockets for a station at scale f: [(socket, kind, u, v, scale)] and whether it fits."""
    out, ok, v0 = [], True, 0.02
    groups = ([[rim]] if rim else []) + rows
    for gi, row in enumerate(groups):
        sizes = []
        for x in row:
            sc = f * x.get("scale", 1.0) * (1.25 if gi == 0 and rim else 1.0)
            w, d = footprint(x["kind"])
            sizes.append((w * sc, d * sc, sc))
        depth = max(d for _, d, _ in sizes)
        v = v0 + depth / 2
        v0 += depth + ROW_GAP
        width = sum(w for w, _, _ in sizes)
        room = 2 * half_width(v + depth / 2) - width
        gap = max(GAP, room / (len(row) + 1)) if len(row) > 1 else 0
        total = width + gap * (len(row) - 1)
        u = -total / 2
        if total > 2 * half_width(v + depth / 2) + 1e-6 or v + depth / 2 > DEPTH:
            ok = False
        # staggered (2026-12-08): every other row moves half a step sideways, as far as the panel allows, so no
        # control stands straight behind the one in front of it
        if gi % 2 == 1 and len(row) > 1:
            pitch = total / len(row)
            u += min(pitch / 2, max(0.0, half_width(v + depth / 2) - total / 2))
        for x, (w, d, sc) in zip(row, sizes):
            out.append((x, round(u + w / 2, 4), round(v, 4), round(sc, 3)))
            u += w + gap
    return out, ok


def sight(v, height_px, scale):
    """For each viewer: the angle (degrees) at which their view meets the panel at v blocks up the slope."""
    s = math.radians(SLOPE)
    out = {}
    for who, (eye, stand) in VIEWERS.items():
        horiz = stand + v * math.cos(s)
        drop = eye - (EDGE_Y + v * math.sin(s) + height_px / 16 * scale)
        out[who] = math.degrees(math.atan2(drop, horiz)) + SLOPE
    return out


def check_sight():
    """Every socket must be seen fairly steeply by every viewer; prints the worst case per station."""
    bad = []
    for sid in STATIONS:
        data = json.load(open(os.path.join(SDIR, sid + ".json")))
        worst = (90.0, "", "")
        for name, sk in data["sockets"].items():
            m = json.load(open(os.path.join(KINDS, sk["kind"] + ".json")))
            h = max(p[1] for part in m["parts"].values() for q in part["quads"] for p in q["v"]) * 16
            fw, fd = footprint(sk["kind"])
            far = sk["v"] + fd * sk["scale"] / 2
            for who, g in sight(far, h, sk["scale"]).items():
                if g < worst[0]:
                    worst = (g, who, name)
                if g < MIN_GRAZE:
                    bad.append(f"{sid}/{name}: {who} sees it at {g:.0f} degrees")
        print(f"  {sid}: shallowest view {worst[0]:.0f} degrees ({worst[1]}, {worst[2]})")
    if bad:
        raise SystemExit("hard to see:\n  " + "\n  ".join(bad))


def write(path, data):
    with open(path, "w") as fh:
        json.dump(data, fh, indent=2)
        fh.write("\n")


def main():
    os.makedirs(SDIR, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    lang = json.load(open(LANG))
    placed_all = {}
    for sid, (panel, name, rim, rows) in STATIONS.items():
        rim_ctl = rim if isinstance(rim, dict) else (c("", rim[0]) if rim else None)
        f = 1.0
        while True:
            got, ok = fit(rim_ctl, rows, f)
            if ok:
                break
            if f <= MIN_SCALE:
                raise SystemExit(f"station {sid} doesn't fit")
            f = round(f - 0.025, 3)
        sockets, controls = {}, {}
        for i, (x, u, v, sc) in enumerate(got):
            sock = "rim" if (rim_ctl and i == 0) else (x["id"] or f"socket_{i}")
            if rim and not isinstance(rim, dict) and i == 0:
                sock = "rim"  # kept empty for a later tier (Prime / Regulate)
            sockets[sock] = {"kind": x["kind"], "u": u, "v": v, "scale": sc}
            if x["id"]:
                controls[sock] = "tardis_rb:" + x["id"]
                placed_all[x["id"]] = (x, panel)
        write(os.path.join(SDIR, sid + ".json"), {
            "_comment": f"{name}. Made by tardis/tools/console_stations.py; edit the script, not this file.",
            "panel": panel, "sockets": sockets, "tiers": [{"controls": controls}]})
        lang[f"tardis_rb.station.{sid}"] = name
        print(f"{sid}: scale {f}, {len(sockets)} sockets")
    for cid, (x, panel) in placed_all.items():
        path = os.path.join(CDIR, cid + ".json")
        old = json.load(open(path)) if os.path.exists(path) else {}
        if not old:
            src = next((k for k, v in REPLACED.items() if v == cid), None)
            if src and os.path.exists(os.path.join(CDIR, src + ".json")):
                old = json.load(open(os.path.join(CDIR, src + ".json")))
        data = {"kind": x["kind"], "actions": x["actions"]}
        if x.get("shows"):
            data["shows"] = x["shows"]
        if x.get("notch"):
            data["notch"] = x["notch"]
        if "requirements" in old:
            data["requirements"] = old["requirements"]
        elif cid.startswith("room_") and os.path.exists(os.path.join(CDIR, "schema_chooser.json")):
            data["requirements"] = json.load(open(os.path.join(CDIR, "schema_chooser.json")))["requirements"]
        write(path, data)
        if x.get("name"):
            lang[f"tardis_rb.control.{cid}"] = x["name"]
    for gone in REPLACED:
        p = os.path.join(CDIR, gone + ".json")
        if os.path.exists(p):
            os.remove(p)
    with open(LANG, "w") as fh:
        json.dump(lang, fh, indent=2, ensure_ascii=False)
        fh.write("\n")
    check_sight()
    picture()


def picture():
    """Every station's panel unrolled flat, with its sockets as boxes, for review."""
    sc = 260
    w, h = int(1.5 * sc) + 40, int(DEPTH * sc) + 60
    img = Image.new("RGB", (w * 3, h * 2), (24, 24, 28))
    d = ImageDraw.Draw(img)
    try:
        font = ImageFont.truetype("DejaVuSans.ttf", 13)
        small = ImageFont.truetype("DejaVuSans.ttf", 10)
    except OSError:
        font = small = ImageFont.load_default()
    for i, sid in enumerate(STATIONS):
        data = json.load(open(os.path.join(SDIR, sid + ".json")))
        ox, oy = (i % 3) * w + w // 2, (i // 3) * h + h - 20
        poly = [(ox - half_width(0) * sc, oy), (ox + half_width(0) * sc, oy),
                (ox + half_width(DEPTH) * sc, oy - DEPTH * sc), (ox - half_width(DEPTH) * sc, oy - DEPTH * sc)]
        d.polygon(poly, fill=(70, 68, 64), outline=(140, 134, 120))
        d.text((i % 3 * w + 10, i // 3 * h + 8), f"panel {data['panel']}: {STATIONS[sid][1]}", fill=(240, 230, 200),
               font=font)
        tier = data["tiers"][0]["controls"]
        for name, s in data["sockets"].items():
            fw, fd = footprint(s["kind"])
            bw, bd = fw * s["scale"] * sc, fd * s["scale"] * sc
            cx, cy = ox + s["u"] * sc, oy - s["v"] * sc
            empty = name not in tier
            d.rectangle([cx - bw / 2, cy - bd / 2, cx + bw / 2, cy + bd / 2],
                        outline=(120, 120, 120) if empty else (230, 180, 80), width=2)
            label = (tier.get(name, "(empty: " + name + ")").split(":")[-1]).replace("_", " ")
            d.text((cx - bw / 2 + 2, cy - 6), label[:14], fill=(220, 220, 220), font=small)
    img.save(os.path.join(OUT, "layout.png"))


if __name__ == "__main__":
    main()
