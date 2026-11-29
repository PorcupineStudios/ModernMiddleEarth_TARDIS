"""
Joins broken road chains (issue #115). The export stores each LOTR road as pieces joined end to start; a few chains
come out broken: near Bree the East Road (WestEast) leaves the village as a 63-block stub, a 21-point piece north of
it stops in a field, and the next piece starts 270 blocks away. The map then draws cut-off roads and RoadFeature lays
them cut off in the world.

The pieces are the sections between the road's control points (each ends about a block short of the next one). A
piece end is loose unless another piece's end is within JOIN blocks or it touches another road (a junction). Near
Bree two sections are missing, both ending at the control point (13760, 768) where the next piece starts: one from the
end of Bree's 63-block stub (the road out of Bree), one from the end of the piece north of it. So, per road name:
1. each loose start not at a waypoint takes every loose end of the same road within MAX_GAP (each end once);
2. a loose end still left, more than SETTLEMENT blocks from any waypoint (roads stop at places), runs on into the
   nearest point of the same road within MAX_GAP that lies ahead of it (within AHEAD degrees of its heading).
Each join is a cubic Hermite curve with the pieces' own headings (half the gap long), sampled every STEP blocks like
the export's points. They are not LOTR's exact curves (those sections are missing from the export), only the chain
made whole again: a re-export that has them makes this a no-op.
Run on its own to rewrite roads.json in place: python road_gaps.py <roads.json> <waypoint dir>.
"""
import json
import math
import os
import sys

JOIN = 3.0
TOUCH = 6.0
SETTLEMENT = 96.0
MAX_GAP = 512.0
AHEAD = 60.0
STEP = 16.0
CELL = 64


def _unit(dx, dz):
    n = math.hypot(dx, dz)
    return (dx / n, dz / n) if n > 1e-9 else (1.0, 0.0)


def _heading(points, at_end):
    # over a few points: the last step is often a short remainder
    if at_end:
        a, b = points[max(0, len(points) - 4)], points[-1]
    else:
        a, b = points[0], points[min(len(points) - 1, 3)]
    return _unit(b[0] - a[0], b[1] - a[1])


def _seg_dist(p, a, b):
    ax, az = b[0] - a[0], b[1] - a[1]
    t = ((p[0] - a[0]) * ax + (p[1] - a[1]) * az) / max(1e-9, ax * ax + az * az)
    t = max(0.0, min(1.0, t))
    return math.hypot(p[0] - a[0] - t * ax, p[1] - a[1] - t * az)


def _hermite(p0, t0, p1, t1):
    d = math.hypot(p1[0] - p0[0], p1[1] - p0[1])
    n = max(2, int(math.ceil(d / STEP)))
    m0 = (t0[0] * d * 0.5, t0[1] * d * 0.5)
    m1 = (t1[0] * d * 0.5, t1[1] * d * 0.5)
    out = []
    for i in range(n + 1):
        s = i / n
        h00, h10 = 2 * s ** 3 - 3 * s ** 2 + 1, s ** 3 - 2 * s ** 2 + s
        h01, h11 = -2 * s ** 3 + 3 * s ** 2, s ** 3 - s ** 2
        out.append([round(h00 * p0[0] + h10 * m0[0] + h01 * p1[0] + h11 * m1[0], 1),
                    round(h00 * p0[1] + h10 * m0[1] + h01 * p1[1] + h11 * m1[1], 1)])
    out[0] = [p0[0], p0[1]]
    out[-1] = [p1[0], p1[1]]
    return out


class _Grid:
    """Road segments by 64-block cell, for "does this end touch another road" and "nearest point of this road"."""

    def __init__(self, roads):
        self.cells = {}
        for i, r in enumerate(roads):
            pts = r["points"]
            for k in range(len(pts) - 1):
                a, b = pts[k], pts[k + 1]
                for cx in range(int(min(a[0], b[0]) // CELL), int(max(a[0], b[0]) // CELL) + 1):
                    for cz in range(int(min(a[1], b[1]) // CELL), int(max(a[1], b[1]) // CELL) + 1):
                        self.cells.setdefault((cx, cz), []).append((i, k))

    def near(self, p, radius):
        r = int(math.ceil(radius / CELL))
        cx, cz = int(p[0] // CELL), int(p[1] // CELL)
        seen = set()
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                for s in self.cells.get((x, z), ()):
                    if s not in seen:
                        seen.add(s)
                        yield s


def join_gaps(roads, waypoints, log=print):
    """Adds join pieces to roads (a list of {"name", "points"}) in place; returns how many."""
    grid = _Grid(roads)
    ends = [(i, at_end) for i in range(len(roads)) for at_end in (False, True)]

    def point(i, at_end):
        return roads[i]["points"][-1 if at_end else 0]

    def loose_end(i, at_end):
        p = point(i, at_end)
        for j, e in ends:
            if j != i and math.hypot(point(j, e)[0] - p[0], point(j, e)[1] - p[1]) <= JOIN:
                return False
        for j, k in grid.near(p, TOUCH):
            pts = roads[j]["points"]
            if j != i and _seg_dist(p, pts[k], pts[k + 1]) <= TOUCH:
                return False
        return True

    def at_place(p):
        return any(math.hypot(w[0] - p[0], w[1] - p[1]) <= SETTLEMENT for w in waypoints)

    loose = [(i, e) for i, e in ends if loose_end(i, e)]
    starts = [(i, e) for i, e in loose if not e and not at_place(point(i, False))]
    finishes = [(i, e) for i, e in loose if e]
    added = []

    # 1. loose ends -> a loose start of the same road (a start may take several: a junction), nearest pairs first
    pairs = []
    for i, _ in finishes:
        for j, _ in starts:
            if i != j and roads[i]["name"] == roads[j]["name"]:
                a, b = point(i, True), point(j, False)
                d = math.hypot(b[0] - a[0], b[1] - a[1])
                if d <= MAX_GAP:
                    pairs.append((d, i, j))
    used_end = set()
    for d, i, j in sorted(pairs):
        if i in used_end:
            continue
        used_end.add(i)
        pts = _hermite(point(i, True), _heading(roads[i]["points"], True), point(j, False),
                       _heading(roads[j]["points"], False))
        added.append({"name": roads[i]["name"], "points": pts})
        log(f"  {roads[i]['name']}: joined {point(i, True)} to {point(j, False)} ({d:.0f} blocks)")

    # 2. a dangling end left runs on into its own road ahead of it
    cos_ahead = math.cos(math.radians(AHEAD))
    for i, _ in finishes:
        if i in used_end or at_place(point(i, True)):
            continue
        p, h = point(i, True), _heading(roads[i]["points"], True)
        best = None
        for j, r in enumerate(roads + added):
            if j == i or r["name"] != roads[i]["name"]:
                continue
            for k, q in enumerate(r["points"]):
                dx, dz = q[0] - p[0], q[1] - p[1]
                d = math.hypot(dx, dz)
                if 0 < d <= MAX_GAP and (dx * h[0] + dz * h[1]) / d >= cos_ahead and (best is None or d < best[0]):
                    best = (d, r["points"], k)
        if best is None:
            continue
        d, pts, k = best
        a, b = pts[max(0, k - 1)], pts[min(len(pts) - 1, k + 1)]
        t = _unit(b[0] - a[0], b[1] - a[1])
        q = pts[k]
        if t[0] * (q[0] - p[0]) + t[1] * (q[1] - p[1]) < 0:
            t = (-t[0], -t[1])
        added.append({"name": roads[i]["name"], "points": _hermite(p, h, q, t)})
        log(f"  {roads[i]['name']}: ran {p} on into the road at {q} ({d:.0f} blocks)")
    roads.extend(added)
    return len(added)


def _waypoints(folder):
    out = []
    for f in sorted(os.listdir(folder)):
        if f.endswith(".json"):
            with open(os.path.join(folder, f), encoding="utf-8") as fh:
                w = json.load(fh)
            if "x" in w and "z" in w:
                out.append((w["x"], w["z"]))
    return out


def rewrite(path, waypoint_dir, log=print):
    """Joins roads.json's gaps in place (after the waypoints are written: they mark where roads may stop)."""
    with open(path, encoding="utf-8") as f:
        data = json.load(f)
    n = join_gaps(data["roads"], _waypoints(waypoint_dir) if os.path.isdir(waypoint_dir) else [], log)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, separators=(",", ":"))
    return n


if __name__ == "__main__":
    print(f"{rewrite(sys.argv[1], sys.argv[2])} joins")
