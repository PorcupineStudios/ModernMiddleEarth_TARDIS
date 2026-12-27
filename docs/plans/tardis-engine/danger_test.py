"""When does a danger zone hurt the ship, how badly, and which part? See ../tardis-engine-parts.md.

When: two rules with the same average are compared. Dice: every second in the zone has the same chance. Strain: every second in
the zone adds strain, calm water takes it away again, and trouble starts when it is full. How much it takes is a little
different each time and never shown.
Which part: parts with more strain on them are likelier. Pressure (how full), heat and being near the outer wall add up.
Run: python3 danger_test.py
"""
import random

FULL = (10.0, 20.0)                # seconds of a zone of ordinary strength before something gives
EASES = 0.5                        # strain lost each second in calm water
TIMES = 20000


def dice(pick, stay, chance=1 / 15):
    return any(pick.random() < chance for _ in range(int(stay)))


def strain(pick, stay, before=0.0):
    return before + stay >= pick.uniform(*FULL)


def when():
    pick = random.Random(1)
    print("chance of trouble after some seconds in one zone")
    for stay in (4, 8, 12, 16, 20, 30):
        d = sum(dice(pick, stay) for _ in range(TIMES)) / TIMES
        s = sum(strain(pick, stay) for _ in range(TIMES)) / TIMES
        print(f"  {stay:3} s   dice {d:4.0%}   strain {s:4.0%}")
    print("the same 24 s in a zone, crossed in three goes of 8 s with calm between")
    for calm in (0, 8, 16):
        hits = 0
        for _ in range(TIMES):
            full, now = pick.uniform(*FULL), 0.0
            for _ in range(3):
                now += 8
                if now >= full:
                    hits += 1
                    break
                now = max(now - calm * EASES, 0.0)
        print(f"  {calm:3} s of calm between   strain {hits / TIMES:4.0%}")


def weight(part):
    """How likely a part is to be the one that gives. An empty pipe has no pressure behind it, so it can't burst."""
    full, heat, outside = part
    return 0.0 if full == 0 else full * (0.5 + heat) * (2.0 if outside else 1.0)


def which():
    print("two coolant lines and two fuel lines: how often each is the one that bursts")
    ships = {
        "all full, all near the outer wall": {"coolant 1": (1, .6, True), "coolant 2": (1, .6, True), "fuel 1": (1, .2, True), "fuel 2": (1, .2, True)},
        "second coolant line drained": {"coolant 1": (1, .6, True), "coolant 2": (0, 0, True), "fuel 1": (1, .2, True), "fuel 2": (1, .2, True)},
        "coolant moved inside the ship": {"coolant 1": (1, .6, False), "coolant 2": (1, .6, False), "fuel 1": (1, .2, True), "fuel 2": (1, .2, True)},
    }
    for name, parts in ships.items():
        total = sum(weight(p) for p in parts.values())
        print(f"  {name:36}" + ", ".join(f"{k} {weight(p) / total:.0%}" for k, p in parts.items()))


def how_bad():
    """Heat, cold and growths work on the ship by the second. Rough water works on it by the block, and hits harder at speed."""
    print("a 450-block zone at different speeds")
    for speed in (0.5, 1.0, 1.7):
        crossing = 450 / (30 * speed)
        pick = random.Random(2)
        chance = sum(strain(pick, crossing) for _ in range(TIMES)) / TIMES
        rough = sum(strain(pick, 450 / 30) for _ in range(TIMES)) / TIMES
        print(f"  speed x{speed}: {crossing:3.0f} s; heat, cold or growths {chance:4.0%}, as bad as ever; rough water {rough:4.0%}, x{speed} as bad")


if __name__ == "__main__":
    when()
    how_bad()
    which()
