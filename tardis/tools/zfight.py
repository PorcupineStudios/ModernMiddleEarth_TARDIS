"""
Finds texture clipping (z-fighting) in the mod's models: two faces in the same plane, facing the same way, that
overlap, so the game can't tell which to draw and they flicker through each other (2026-12-10, Kayla: "there's texture
clipping in almost every model you made").

Checks every block model (models/block/**, Minecraft elements, rotations included) and every quad model
(console/**: console bodies, control kinds; all parts at rest, together). Faces of one element never fight each other.
A face hidden inside another element still counts: the game draws it.

Run from the repo root: python3 tardis/tools/zfight.py [--fix] [path ...]   (exit code 1 if anything still fights)
--fix (and fix(path), which every model generator calls on what it writes) lifts the smaller of two clipping faces
off the bigger one by a hair (LIFT blocks, about 1/20 px; the smaller face is the detail meant to show): a quad is
moved along its normal, an element is grown on that side. Faces stacked three deep get one hair each.
"""
import bisect
import glob
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "src", "main", "resources", "assets", "tardis_rb")
PLANE_EPS = 1e-4       # blocks: faces closer than this along their normal are in one plane
AREA_EPS = 4e-4        # square blocks (0.1 px2): smaller overlaps are edges touching, or rounding
LIFT = 0.003           # blocks between two faces that clipped, so the depth buffer tells them apart at ~10 blocks


def sub(a, b):
    return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]


def cross(a, b):
    return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def norm(a):
    length = math.sqrt(dot(a, a))
    return [x / length for x in a] if length > 1e-12 else None


def normal(pts):
    n = [0.0, 0.0, 0.0]
    for i in range(len(pts)):
        n = [n[k] + c for k, c in enumerate(cross(pts[i], pts[(i + 1) % len(pts)]))]
    return norm(n)


def clip(subject, clipper):
    """Sutherland-Hodgman: the part of convex polygon subject inside convex polygon clipper (both 2D, CCW)."""
    out = subject
    for i in range(len(clipper)):
        a, b = clipper[i], clipper[(i + 1) % len(clipper)]
        if not out:
            break
        src, out = out, []

        def inside(p):
            return (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]) >= -1e-12

        def meet(p, q):
            x1, y1, x2, y2 = p[0], p[1], q[0], q[1]
            x3, y3, x4, y4 = a[0], a[1], b[0], b[1]
            den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
            if abs(den) < 1e-15:
                return q
            t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / den
            return (x1 + t * (x2 - x1), y1 + t * (y2 - y1))
        for j in range(len(src)):
            p, q = src[j], src[(j + 1) % len(src)]
            if inside(q):
                if not inside(p):
                    out.append(meet(p, q))
                out.append(q)
            elif inside(p):
                out.append(meet(p, q))
    return out


def area(poly):
    return sum(poly[i][0] * poly[(i + 1) % len(poly)][1] - poly[(i + 1) % len(poly)][0] * poly[i][1]
               for i in range(len(poly))) / 2


def flat(pts, n):
    """The polygon in 2D coordinates in its plane, counter-clockwise."""
    a = norm(cross(n, [1, 0, 0] if abs(n[0]) < 0.9 else [0, 1, 0]))
    b = cross(n, a)
    poly = [(dot(p, a), dot(p, b)) for p in pts]
    return poly if area(poly) >= 0 else poly[::-1]


def fights(faces, pairs=False):
    """faces: [(label, owner, [points])]. Returns [(label a, label b, overlap area)] for faces in one plane, facing
    the same way, overlapping, from different owners."""
    keyed, buckets = [], {}
    for label, owner, pts in faces:
        n = normal(pts)
        if n is None:
            continue
        f = (label, owner, pts, n, dot(n, pts[0]))
        key = tuple(round(x * 200) for x in n)
        buckets.setdefault(key, []).append((f[4], len(keyed)))
        keyed.append((f, key))
    for lst in buckets.values():
        lst.sort()
    out = []
    for i, (a, key) in enumerate(keyed):
        for dk in [(x, y, z) for x in (-1, 0, 1) for y in (-1, 0, 1) for z in (-1, 0, 1)]:
            lst = buckets.get((key[0] + dk[0], key[1] + dk[1], key[2] + dk[2]))
            if not lst:
                continue
            k = bisect.bisect_left(lst, (a[4] - PLANE_EPS, -1))
            while k < len(lst) and lst[k][0] <= a[4] + PLANE_EPS:
                j = lst[k][1]
                k += 1
                if j <= i:
                    continue
                b = keyed[j][0]
                if a[1] == b[1] or dot(a[3], b[3]) < 0.9999:
                    continue
                got = clip(flat(a[2], a[3]), flat(b[2], a[3]))
                ov = area(got) if len(got) >= 3 else 0.0
                if ov > AREA_EPS:
                    out.append((a, b, ov) if pairs else (a[0], b[0], ov))
    return out


def layers(faces):
    """For faces that clip: {owner: how many hairs to lift it}."""
    got = fights(faces, pairs=True)
    if not got:
        return {}
    link, size = {}, {}
    for a, b, _ in got:
        for f in (a, b):
            size[f[1]] = abs(area(flat(f[2], f[3])))
            link.setdefault(f[1], set())
        link[a[1]].add(b[1])
        link[b[1]].add(a[1])
    # biggest first; each face goes one hair above the highest face it clips that is bigger than it, so a cog's ten
    # teeth on its body all sit one hair up, not ten
    order = sorted(link, key=lambda o: (-size[o], str(o)))
    rank = {o: i for i, o in enumerate(order)}
    out = {}
    for o in order:
        below = [out.get(x, 0) for x in link[o] if rank[x] < rank[o]]
        if below:
            out[o] = max(below) + 1
    return out


# ---------------------------------------------------------------------------------------------- block models

FACE = {"down": (1, 0, -1), "up": (1, 1, 1), "north": (2, 0, -1), "south": (2, 1, 1), "west": (0, 0, -1),
        "east": (0, 1, 1)}


def element_faces(e):
    lo = [x / 16 for x in e["from"]]
    hi = [x / 16 for x in e["to"]]
    out = []
    for name in e.get("faces", {}):
        axis, side, sign = FACE[name]
        others = [k for k in range(3) if k != axis]
        pts = []
        for du, dv in ((0, 0), (1, 0), (1, 1), (0, 1)):
            p = [0.0, 0.0, 0.0]
            p[axis] = hi[axis] if side else lo[axis]
            p[others[0]] = hi[others[0]] if du else lo[others[0]]
            p[others[1]] = hi[others[1]] if dv else lo[others[1]]
            pts.append(p)
        if dot(normal(pts), [1 if k == axis else 0 for k in range(3)]) * sign < 0:
            pts = pts[::-1]
        out.append((name, pts))
    r = e.get("rotation")
    if r and r.get("angle"):
        o = [x / 16 for x in r["origin"]]
        ang = math.radians(r["angle"])
        c, s = math.cos(ang), math.sin(ang)
        ax = r["axis"]

        def rot(p):
            x, y, z = sub(p, o)
            if ax == "x":
                y, z = y * c - z * s, y * s + z * c
            elif ax == "y":
                x, z = x * c + z * s, -x * s + z * c
            else:
                x, y = x * c - y * s, x * s + y * c
            return [x + o[0], y + o[1], z + o[2]]
        out = [(n, [rot(p) for p in pts]) for n, pts in out]
    return out


def block_faces(m):
    faces = []
    for i, e in enumerate(m.get("elements", [])):
        for name, pts in element_faces(e):
            faces.append((f"element {i} {name} {e['from']}..{e['to']}", (i, name), pts))
    return faces


def block_model(path):
    return fights(block_faces(json.load(open(path))))


def fix_block(m):
    lift = layers(block_faces(m))
    for (i, name), n in lift.items():
        e = m["elements"][i]
        axis, side, _ = FACE[name]
        d = n * LIFT * 16
        if side:
            e["to"][axis] = round(e["to"][axis] + d, 4)
        else:
            e["from"][axis] = round(e["from"][axis] - d, 4)
    return len(lift)


# ---------------------------------------------------------------------------------------------- quad models

def quads_of(m):
    for pname, part in m.get("parts", {}).items():
        quads = part["quads"] if isinstance(part, dict) else part
        for i, q in enumerate(quads):
            yield pname, i, q


def quad_faces(m):
    # one quad is one owner: a cuboid's own faces never share a plane
    return [(f"{pname} quad {i} {[round(x, 3) for x in q['v'][0][:3]]}", (pname, i), [list(v[:3]) for v in q["v"]])
            for pname, i, q in quads_of(m)]


def quad_model(path):
    return fights(quad_faces(json.load(open(path))))


def fix_quads(m, lift_size):
    lift = layers(quad_faces(m))
    for pname, i, q in quads_of(m):
        n = lift.get((pname, i))
        if n:
            nn = normal([v[:3] for v in q["v"]])
            for v in q["v"]:
                for k in range(3):
                    v[k] = round(v[k] + nn[k] * n * lift_size, 5)
    return len(lift)


def fix(path, lift=None):
    """Lifts clipping faces apart in a model file, keeping its layout (compact or indented); passes until clean
    (growing an element can make a new pair). Returns how many faces moved."""
    text = open(path).read()
    m = json.loads(text)
    moved = 0
    for _ in range(8):
        if "elements" in m:
            n = fix_block(m)
        elif "parts" in m:
            # a control kind is drawn at about a third of its size: lift it more so the hair survives the scale
            n = fix_quads(m, lift or (LIFT * 3 if "/controls/" in path.replace(os.sep, "/") else LIFT))
        else:
            n = 0
        moved += n
        if not n:
            break
    if moved:
        with open(path, "w") as fh:
            if "\n  " in text[:200]:
                json.dump(m, fh, indent=2)
                fh.write("\n")
            else:
                json.dump(m, fh, separators=(",", ":"))
    return moved


def every():
    return sorted(glob.glob(os.path.join(ASSETS, "models", "block", "**", "*.json"), recursive=True)) + \
        sorted(glob.glob(os.path.join(ASSETS, "console", "**", "*.json"), recursive=True))


def fix_all():
    """What every model generator runs last: lifts clipping faces apart in all the mod's models."""
    moved = sum(fix(p) for p in every())
    left = sum(1 for p in every() if (block_model(p) if "elements" in json.load(open(p)) else quad_model(p)))
    print(f"zfight: lifted {moved} faces, {left} models still clip")


def main(paths):
    fixing = "--fix" in paths
    paths = [p for p in paths if p != "--fix"]
    if not paths:
        paths = every()
    bad = 0
    for p in paths:
        if fixing:
            moved = fix(p)
            if moved:
                print(f"{os.path.relpath(p, ASSETS)}: lifted {moved} faces")
        m = json.load(open(p))
        if "elements" in m:
            got = block_model(p)
        elif "parts" in m:
            got = quad_model(p)
        else:
            continue
        if got:
            bad += 1
            rel = os.path.relpath(p, ASSETS)
            print(f"{rel}: {len(got)} overlapping face pairs")
            for a, b, ov in got[:4]:
                print(f"    {a}  x  {b}  ({ov * 256:.2f} px2)")
    print(f"{bad} models with clipping faces")
    return bad


if __name__ == "__main__":
    sys.exit(1 if main(sys.argv[1:]) else 0)
