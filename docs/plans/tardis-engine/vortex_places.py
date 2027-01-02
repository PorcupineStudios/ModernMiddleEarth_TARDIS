"""What the vortex map already says about each place, and which danger lives there. See ../tardis-engine-parts.md.

Uses the current maths of blind flight (pull request 300: curl of simplex noise in three sizes, with broken patches) and its
numbers, copied from tardis/currents/vortex.json. The noise itself is a standard simplex with its own shuffle, so a seed here
isn't the same map as in the game, only the same kind of map. Nothing is random in flight: the place decides.
Needs numpy and matplotlib. Run: python3 vortex_places.py [picture.jpg]
"""
import functools
import heapq
import sys

import numpy as np

LAYERS = ((1600, 4.0), (700, 3.0), (280, 1.5))
BROKEN = dict(scale=1500, above=0.3, edge=0.2)
SLOPE, FULL_SPEED = 2.98, 30.0
GRADIENTS = np.array([(1, 1), (-1, 1), (1, -1), (-1, -1), (1, 0), (-1, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (0, 1), (0, -1)], float)
F2, G2 = 0.5 * (3 ** 0.5 - 1), (3 - 3 ** 0.5) / 6


@functools.lru_cache(64)
def noise(seed):
    return Noise(seed)


class Noise:
    def __init__(self, seed):
        rng = np.random.default_rng(seed)
        self.xo, self.yo, self.p = rng.uniform(0, 256), rng.uniform(0, 256), np.tile(rng.permutation(256), 2)

    def __call__(self, x, y):
        s = (x + y) * F2
        i, j = np.floor(x + s).astype(int), np.floor(y + s).astype(int)
        t = (i + j) * G2
        x0, y0 = x - (i - t), y - (j - t)
        first = x0 > y0
        out = 0.0
        for a, b, dx, dy in ((0, 0, x0, y0), (first * 1, ~first * 1, x0 - first + G2, y0 - ~first + G2), (1, 1, x0 - 1 + 2 * G2, y0 - 1 + 2 * G2)):
            g = GRADIENTS[self.p[(i & 255) + a + self.p[(j & 255) + b]] % 12]
            left = np.maximum(0.5 - dx * dx - dy * dy, 0)
            out = out + left ** 4 * (g[..., 0] * dx + g[..., 1] * dy)
        return 70 * out


def currents(seed, x, z, layers=LAYERS):
    """The push in blocks a second, and how broken the flow is, 0 to 1."""
    vx = vz = 0.0
    for i, (scale, strength) in enumerate(layers):
        n, h = noise((seed, i)), 1e-3
        u, v = x / scale + n.xo, z / scale + n.yo
        vx = vx + (n(u, v + h) - n(u, v - h)) / (2 * h) / SLOPE * strength
        vz = vz - (n(u + h, v) - n(u - h, v)) / (2 * h) / SLOPE * strength
    n = noise((seed, 99))
    b = np.clip((n(x / BROKEN["scale"] + n.xo, z / BROKEN["scale"] + n.yo) - BROKEN["above"]) / BROKEN["edge"], 0, 1)
    b = b * b * (3 - 2 * b)
    c, s = np.cos(b * np.pi / 2), np.sin(b * np.pi / 2)
    return vx * c - vz * s, vx * s + vz * c, b


PLACES = {                         # name: colour, danger (dangers.py)
    "fast stream": ("#d9822b", "time wind"),
    "seam between currents": ("#d8c33a", "shear"),
    "pressed together": ("#c8323c", "hot water"),
    "pulled apart": ("#4a90d9", "thin water"),
    "middle of a big loop": ("#2f8f6b", "still water"),
    "small tight whirl": ("#9a5fd0", "echo"),
}


CROWDED = dict(layers=LAYERS, wide=0, whirl=0.06, slow_whirl=3.5, fast=6.3, shear=0.072, still=1.4, still_spin=0.045, gather=0.026)
# Dangers read from the two large currents only, averaged over 120 blocks each way: fewer, larger places with lanes between them.
# The small currents still push the ship.
LANES = dict(layers=LAYERS[:2], wide=3, whirl=0.036, slow_whirl=3.6, fast=6.7, shear=0.061, still=2.35, still_spin=0.0307, gather=0.0207)


def averaged(v, wide):
    """Each square as the average of the squares up to wide away from it."""
    if not wide:
        return v
    n, side = v.shape[0], range(2 * wide + 1)
    padded = np.pad(v, wide, mode="edge")
    return sum(padded[a:a + n, b:b + n] for a in side for b in side) / len(side) ** 2


def masks(seed, size=6000, cell=40, rules=LANES):
    """Where each danger is, in the order of PLACES, and the currents. All of it follows from the seed, nothing is stored."""
    at = np.arange(0, size, cell) + cell / 2
    x, z = np.meshgrid(at, at)
    vx, vz, _ = currents(seed, x, z, rules["layers"])
    fast = np.hypot(vx, vz)
    dvx_dz, dvx_dx = np.gradient(vx, cell)
    dvz_dz, dvz_dx = np.gradient(vz, cell)
    shear, gather, spin = np.hypot(dvx_dz + dvz_dx, dvx_dx - dvz_dz), dvx_dx + dvz_dz, np.abs(dvz_dx - dvx_dz)
    fast, shear, gather, spin = (averaged(v, rules["wide"]) for v in (fast, shear, gather, spin))
    return (fast > rules["fast"], shear > rules["shear"], gather < -rules["gather"], gather > rules["gather"],
            (fast < rules["still"]) & (spin < rules["still_spin"]), (spin > rules["whirl"]) & (fast < rules["slow_whirl"])), (x, z)


def places(seed, size=6000, cell=40, rules=LANES):
    """Which danger each square of the map is: -1 calm, else an index into PLACES."""
    found, (x, z) = masks(seed, size, cell, rules)
    kind = np.full(x.shape, -1)
    for i in (5, 0, 1, 4, 2, 3):
        kind[found[i]] = i
    vx, vz, _ = currents(seed, x, z)
    return kind, (x, z, vx, vz)


def route(kind, start, end, danger, cell=40):
    """The best way over the map when a square of trouble counts as danger extra squares."""
    n = kind.shape[0]
    best, came, queue = {start: 0.0}, {}, [(0.0, start)]
    while queue:
        cost, at = heapq.heappop(queue)
        if at == end:
            break
        if cost > best[at]:
            continue
        for dz, dx in ((0, 1), (0, -1), (1, 0), (-1, 0), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            to = (at[0] + dz, at[1] + dx)
            if 0 <= to[0] < n and 0 <= to[1] < n:
                new = cost + (dz * dz + dx * dx) ** 0.5 * (1 + danger * (kind[to] >= 0))
                if new < best.get(to, 1e18):
                    best[to], came[to] = new, at
                    heapq.heappush(queue, (new, to))
    path = [end]
    while path[-1] != start:
        path.append(came[path[-1]])
    path.reverse()
    steps = [np.hypot(a[0] - b[0], a[1] - b[1]) * cell for a, b in zip(path, path[1:])]
    trouble = sum(s for s, p in zip(steps, path[1:]) if kind[p] >= 0)
    return path, sum(steps), trouble


def straight(kind, start, end, cell=40):
    n = max(abs(end[0] - start[0]), abs(end[1] - start[1]))
    path = [(round(start[0] + (end[0] - start[0]) * i / n), round(start[1] + (end[1] - start[1]) * i / n)) for i in range(n + 1)]
    length = np.hypot(end[0] - start[0], end[1] - start[1]) * cell
    return path, length, length * np.mean([kind[p] >= 0 for p in path])


def picture(seed, name):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from matplotlib.patches import Patch
    kind, (x, z, vx, vz) = places(seed)
    fig, ax = plt.subplots(figsize=(11, 8.4), dpi=130)
    fig.patch.set_facecolor("#10131c")
    ax.set_facecolor("#171c29")
    for i, (colour, _) in enumerate(PLACES.values()):
        ax.contourf(x, z, (kind == i).astype(float), levels=[0.5, 1.5], colors=[colour], alpha=0.75)
    ax.streamplot(x[0], z[:, 0], vx, vz, color="#aeb8cc", linewidth=0.5, density=2.2, arrowsize=0.7)
    a, b = (120, 12), (25, 138)
    for way, style, label in ((straight(kind, a, b), "--", "Straight"), (route(kind, a, b, 6), "-", "Around the trouble")):
        path, length, trouble = way
        ax.plot([p[1] * 40 + 20 for p in path], [p[0] * 40 + 20 for p in path], style, color="white", linewidth=2.6,
                label=f"{label}: {length:,.0f} blocks, {trouble:,.0f} in trouble")
    ax.set_xlim(0, 6000), ax.set_ylim(6000, 0)
    ax.set_aspect("equal")
    ax.set_xticks([]), ax.set_yticks([])
    ax.set_title("The currents already say where each kind of danger lives", color="white", fontsize=15, loc="left")
    handles = [Patch(color=c, label=f"{n.capitalize()}: {t}") for n, (c, t) in PLACES.items()] + ax.get_legend_handles_labels()[0]
    ax.legend(handles=handles, loc="upper left", bbox_to_anchor=(1.01, 1), facecolor="#10131c", edgecolor="none", labelcolor="white", fontsize=10)
    fig.savefig(name, bbox_inches="tight", facecolor=fig.get_facecolor(), pil_kwargs={"quality": 88})


def tell(name, rules):
    share, plain, careful, sizes = np.zeros(len(PLACES)), [], [], []
    for seed in range(12):
        kind, _ = places(seed, rules=rules)
        share += [np.mean(kind == i) / 12 for i in range(len(PLACES))]
        sizes += runs(kind)
        rng = np.random.default_rng(seed)
        for _ in range(3):
            while True:
                a, b = (tuple(int(v) for v in rng.integers(5, 145, 2)) for _ in range(2))
                if np.hypot(a[0] - b[0], a[1] - b[1]) > 75 and kind[a] < 0 and kind[b] < 0:
                    break
            plain.append(straight(kind, a, b)[1:])
            careful.append(route(kind, a, b, 6)[1:])
    print(f"{name}: calm {1 - share.sum():.0%}; " + ", ".join(f"{d} {s:.0%}" for (_, d), s in zip(PLACES.values(), share)))
    p, c = np.mean(plain, axis=0), np.mean(careful, axis=0)
    print(f"  a danger is {np.median(sizes):.0f} blocks across on a straight line (typical). 36 trips: straight {p[0]:.0f} blocks with {p[1]:.0f} in danger; "
          f"careful {c[0]:.0f} with {c[1]:.0f}: {c[0] / p[0] - 1:.0%} longer, {1 - c[1] / p[1]:.0%} less danger")


def runs(kind, cell=40):
    """How long a straight line stays in danger each time it enters one."""
    out = []
    for row in kind >= 0:
        edges = np.flatnonzero(np.diff(np.concatenate(([0], row.astype(int), [0]))))
        out += list((edges[1::2] - edges[::2]) * cell)
    return out


if __name__ == "__main__":
    tell("crowded (first version)", CROWDED)
    tell("lanes", LANES)
    if len(sys.argv) > 1:
        picture(3, sys.argv[1])
