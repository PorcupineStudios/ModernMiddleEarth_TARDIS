"""How far off target a dead-reckoned flight lands, by trip length and pilot skill (docs/plans/progression-design.md).

A model, not game code. The ship steers to its target from where the pilot believes it is, while a smooth current the
pilot can't see carries it off. A reading takes bearings on three sounds and moves the pilot's estimate to where the
lines cross. Practised pilots also work out the current from the gap and lean into it. Run: python3 flight_model.py
"""
from itertools import combinations

import numpy as np

SPEED = 60.0          # blocks a second
CURRENT = 6.0         # blocks a second, typical
CURRENT_SIZE = 6000.0  # blocks over which the current changes
HEARING = 3000        # blocks: how far sounds carry
FLIGHTS = 4000
rng = np.random.default_rng(7)


class Current:
    """A smooth random current for each flight, made of a few waves."""

    def __init__(self, n, waves=8):
        self.k = rng.normal(0, 2 * np.pi / CURRENT_SIZE / 1.5, (n, waves, 2))
        self.phase = rng.uniform(0, 2 * np.pi, (n, waves))
        self.angle = rng.uniform(0, 2 * np.pi, (n, waves))
        self.scale = CURRENT * np.sqrt(2 / waves)

    def at(self, pos):
        a = np.cos((self.k * pos[:, None, :]).sum(-1) + self.phase) * self.scale
        return np.stack([(a * np.cos(self.angle)).sum(1), (a * np.sin(self.angle)).sum(1)], 1)


def lines(offsets):
    """Unit normals of the bearing lines to sounds at these offsets, and how much each line is worth (nearer = more)."""
    a = np.arctan2(offsets[..., 1], offsets[..., 0])
    return np.stack([-np.sin(a), np.cos(a)], -1), 1 / np.maximum(np.linalg.norm(offsets, axis=-1), 300) ** 2


def pick_sounds(n, heard):
    """The three sounds of those heard whose lines cross best. With three heard there is nothing to choose."""
    offsets = rng.uniform(-1, 1, (n, heard, 2)) * HEARING
    best, picked = np.full(n, np.inf), np.zeros((n, 3, 2))
    for trio in combinations(range(heard), 3):
        some = offsets[:, trio, :]
        normal, weight = lines(some)
        spread = np.trace(np.linalg.inv(np.einsum("ij,ijk,ijl->ikl", weight, normal, normal) + np.eye(2) * 1e-15),
                          axis1=1, axis2=2)
        better = spread < best
        best[better], picked[better] = spread[better], some[better]
    return picked


def fly(distance, compass, readings=0, bearing=0.0, leans=False, heard=3):
    """Blocks off target for each flight. compass, bearing: the pilot's errors in degrees."""
    n = FLIGHTS
    current, sounds = Current(n), pick_sounds(n, heard)
    target = np.tile([float(distance), 0.0], (n, 1))
    pos, believed, known = np.zeros((n, 2)), np.zeros((n, 2)), np.zeros((n, 2))
    skew = np.radians(rng.normal(0, compass, n))
    steps = max(1, round(distance / SPEED))
    dt = distance / SPEED / steps
    share = np.linspace(0.45, 0.88, readings) if readings > 1 else [0.8] * readings  # how far along each reading is
    when = {int(steps * x) for x in share}
    landed, last = np.zeros(n, bool), 0
    for step in range(1, int(steps * 1.6) + 2):
        to = target - believed
        ahead = to / np.maximum(np.linalg.norm(to, axis=1), 1e-6)[:, None]
        across = known - (known * ahead).sum(1)[:, None] * ahead
        heading = ahead * np.sqrt(np.maximum(SPEED ** 2 - (across ** 2).sum(1), 1))[:, None] - across
        c, s = np.cos(skew), np.sin(skew)
        real = np.stack([c * heading[:, 0] - s * heading[:, 1], s * heading[:, 0] + c * heading[:, 1]], 1)
        flying = ~landed
        pos[flying] += ((real + current.at(pos)) * dt)[flying]
        believed[flying] += ((heading + known) * dt)[flying]
        landed |= np.linalg.norm(target - believed, axis=1) < SPEED * dt * 0.6
        if step in when:
            at = pos[:, None, :] + sounds
            angle = np.arctan2(sounds[..., 1], sounds[..., 0]) + np.radians(rng.normal(0, bearing, (n, 3)))
            normal, weight = np.stack([-np.sin(angle), np.cos(angle)], -1), lines(sounds)[1]
            a = np.einsum("ij,ijk,ijl->ikl", weight, normal, normal)
            b = np.einsum("ij,ijk,ij->ik", weight, normal, (normal * at).sum(-1))
            fix = np.linalg.solve(a + np.eye(2) * 1e-12, b[..., None])[..., 0]
            silly = np.linalg.norm(fix - believed, axis=1) > 4 * CURRENT * step * dt + 400
            fix[silly] = believed[silly]
            if leans:
                known = known + (fix - believed) / ((step - last) * dt)
            believed, last = fix.copy(), step
        if landed.all():
            break
    return np.linalg.norm(pos - target, axis=1)


PILOTS = {
    "beginner, no readings": dict(compass=1.5),
    "beginner, 1 reading": dict(compass=1.5, readings=1, bearing=6),
    "practised, 2 readings": dict(compass=0.7, readings=2, bearing=2, leans=True, heard=6),
    "expert, 3 readings": dict(compass=0.4, readings=3, bearing=1, leans=True, heard=6),
}

if __name__ == "__main__":
    print("blocks off target: half of flights land within / 9 in 10 land within")
    for blocks in (300, 1000, 3000, 10000):
        print(f"{blocks} blocks, {blocks / SPEED:.0f} s")
        for name, pilot in PILOTS.items():
            off = fly(blocks, **pilot)
            print(f"  {name:22} {np.median(off):5.0f} / {np.percentile(off, 90):5.0f}")
