"""Score every Roshar biome's colours, and fail on clashes.

    python3 biome_colours.py [mod_folder]

export_mod_data.py runs check() at the end, so a clashing ground mix never reaches the generated files. It reads what
the game reads: the surface rules (which blocks floor a biome, and how much of it), the biome files (tints, plants) and
the block textures. Vanilla blocks' average colours are in vanilla_colours.json (numbers only, no textures).

Colours are CIE L*C*h (L lightness 0-100, C strength, h hue in degrees); a difference is CIEDE2000, where about 2 is
just visible side by side and 20 or more is plainly another colour. The rules (LIMITS) are set so that the approved
Shattered Plains palette (2026-12-08: crem in three drying stages, 18 apart in L, one hue) passes:

  ground step    two ground blocks lying side by side differ in lightness by at most `step`: more reads as blotches
  ground hue     their difference in hue alone (CIE delta H, which counts for more the stronger both colours are) stays
                 under `hue`: rust on tan is fine, rust on lichen green is not
  ground clash   and by `clash` at most counting everything (L, C and hue)
  orange earth   brown earth stronger than `earth` never touches a clean grey, which makes the eye see it as orange
  ground blend   ... and differ by at least `visible`, or the patch might as well not be there
  loud ground    a ground covering over a tenth of the floor stays under `chroma`; strong colour is for the small things
  grass          the stonegrass stands out from the ground it mostly grows on by `plant`
  loud plants    plants over `loud` in strength cover at most `loud_cover` of the floor (the accent of a 60-30-10 palette)
  lost plants    a plant differs from the main ground by `plant`, or it can't be seen
  twins          a biome differs from its map neighbours by `apart` over the whole palette, and so does a sub-biome from
                 its parent, unless trees, boulders, water or buildings tell the two apart
"""
import glob
import json
import math
import os
import sys
from statistics import NormalDist

import numpy as np
from PIL import Image

NS = "stormlight_archive"
LIMITS = {"step": 22, "hue": 21, "clash": 21, "earth": 20, "visible": 4, "chroma": 31, "plant": 8, "loud": 45, "loud_cover": 0.08, "apart": 3}
SNOW = {"snow_block", "packed_ice", "snow", "ice"}      # snow and ice may lie on any rock: a high step there is weather, not palette
HERE = os.path.dirname(os.path.abspath(__file__))
VANILLA = json.load(open(os.path.join(HERE, "vanilla_colours.json")))


def to_linear(c):
    c = np.asarray(c, float) / 255
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def to_lab(rgb):
    xyz = np.array([[0.4124564, 0.3575761, 0.1804375], [0.2126729, 0.7151522, 0.0721750],
                    [0.0193339, 0.1191920, 0.9503041]]) @ to_linear(rgb) / np.array([0.95047, 1, 1.08883])
    f = np.where(xyz > 216 / 24389, np.cbrt(xyz), (24389 / 27 * xyz + 16) / 116)
    return np.array([116 * f[1] - 16, 500 * (f[0] - f[1]), 200 * (f[1] - f[2])])


def chroma(lab):
    return math.hypot(lab[1], lab[2])


def hue(lab):
    return math.degrees(math.atan2(lab[2], lab[1])) % 360


def hue_gap(a, b):
    d = abs(hue(a) - hue(b))
    return min(d, 360 - d)


def delta(a, b):
    """CIEDE2000."""
    c7 = ((chroma(a) + chroma(b)) / 2) ** 7
    g = 0.5 * (1 - math.sqrt(c7 / (c7 + 25 ** 7)))
    a1, a2 = a[1] * (1 + g), b[1] * (1 + g)
    c1, c2 = math.hypot(a1, a[2]), math.hypot(a2, b[2])
    h1, h2 = math.degrees(math.atan2(a[2], a1)) % 360, math.degrees(math.atan2(b[2], a2)) % 360
    dl, dc = b[0] - a[0], c2 - c1
    dh = 0 if c1 * c2 == 0 else (h2 - h1 + 180) % 360 - 180
    dhh = 2 * math.sqrt(c1 * c2) * math.sin(math.radians(dh / 2))
    l, c = (a[0] + b[0]) / 2, (c1 + c2) / 2
    h = h1 + h2 if c1 * c2 == 0 else (h1 + dh / 2) % 360
    t = (1 - 0.17 * math.cos(math.radians(h - 30)) + 0.24 * math.cos(math.radians(2 * h))
         + 0.32 * math.cos(math.radians(3 * h + 6)) - 0.20 * math.cos(math.radians(4 * h - 63)))
    sl = 1 + 0.015 * (l - 50) ** 2 / math.sqrt(20 + (l - 50) ** 2)
    sc, sh = 1 + 0.045 * c, 1 + 0.015 * c * t
    rt = -2 * math.sqrt(c ** 7 / (c ** 7 + 25 ** 7)) * math.sin(math.radians(60 * math.exp(-((h - 275) / 25) ** 2)))
    return math.sqrt((dl / sl) ** 2 + (dc / sc) ** 2 + (dhh / sh) ** 2 + rt * dc / sc * dhh / sh)


class Palette:
    """Reads a mod folder's generated resources: blocks to colours, biomes to ground shares and plants."""

    def __init__(self, mod):
        res = os.path.join(mod, "src", "generated", "resources")
        self.data = os.path.join(res, "data", NS)
        self.tex = os.path.join(res, "assets", NS, "textures", "block")
        self.colours, self.features, self.touching = {}, {}, {}
        self.biomes = {os.path.basename(p)[:-5]: json.load(open(p))
                       for p in sorted(glob.glob(os.path.join(self.data, "worldgen", "biome", "*.json")))}
        self.ground = self._ground()

    def block(self, name):
        """A block's average colour seen from above, as Lab."""
        if name not in self.colours:
            short = name.split(":")[-1]
            if name.startswith(NS):
                path = next((p for p in (os.path.join(self.tex, short + s + ".png")
                                         for s in ("_top", "", "_0", "_bottom")) if os.path.exists(p)), None)
                if path is None:
                    self.colours[name] = None
                    return None
                a = np.asarray(Image.open(path).convert("RGBA")).astype(float)
                a = a[:a.shape[1]]
                lin = to_linear(a[a[..., 3] > 40][:, :3]).mean(0)
                rgb = np.where(lin <= 0.0031308, lin * 12.92, 1.055 * lin ** (1 / 2.4) - 0.055) * 255
            else:
                rgb = VANILLA.get(short.replace("_carpet", "_block"))
            self.colours[name] = None if rgb is None else to_lab(rgb)
        return self.colours[name]

    def _ground(self):
        """biome -> {block: share of the floor}, worked out from the surface rules' noise thresholds."""
        norm = NormalDist(0, 0.33)
        out = {}
        rules = json.load(open(os.path.join(self.data, "worldgen", "noise_settings", "roshar.json")))["surface_rule"]
        for rule in rules["sequence"][1]["then_run"]["sequence"]:
            biome = rule["if_true"].get("biome_is", [""])[0].split(":")[-1]
            if biome not in self.biomes:
                continue
            shares, left, used, rings, order = {}, 1.0, {}, {}, []
            floor = rule["then_run"]["sequence"][0]["then_run"]["sequence"]
            for step in floor:
                if step["type"] == "minecraft:block":
                    name = step["result_state"]["Name"]
                    shares[name] = shares.get(name, 0) + left
                    order.append(name)
                    break
                cond, then = step["if_true"], step["then_run"]
                if then["type"] != "minecraft:block":
                    continue
                name = then["result_state"]["Name"]
                if cond["type"] == "minecraft:noise_threshold":     # one noise's later bands lie outside its earlier ones
                    over = 1 - norm.cdf(cond["min_threshold"])
                    seen = used.get(cond["noise"], 0)
                    part = left * max(0, over - seen) / (1 - seen)
                    used[cond["noise"]] = max(over, seen)
                    rings.setdefault(cond["noise"], []).append(name)
                    order.append(name)
                elif cond["type"] == "minecraft:y_above":            # snow over the snow line: count the whole floor
                    shares = {name: 0.75}
                    left = 0.25
                    continue
                else:                                                # beach sand: the shore only
                    continue
                shares[name] = shares.get(name, 0) + part
                left -= part
            out[biome] = shares
            # one noise's bands lie in rings, so each touches only the next; the outermost touches everything else
            inner = {n: r[r.index(n) + 1] for r in rings.values() for n in r[:-1]}
            outer = [n for n in order if n not in inner]
            self.touching[biome] = ({frozenset(x) for x in inner.items()}
                                    | {frozenset((x, y)) for x in outer for y in outer if x != y})
        return out

    def _placed(self, fid):
        """A placed feature -> (its blocks, roughly how many land in a chunk); only plant patches are counted."""
        if fid in self.features:
            return self.features[fid]
        got = ([], 0)
        ns, name = fid.split(":")
        path = os.path.join(self.data, "worldgen", "placed_feature", name + ".json")
        if ns == NS and os.path.exists(path):
            placed = json.load(open(path))
            conf = placed["feature"]
            if isinstance(conf, str):
                cpath = os.path.join(self.data, "worldgen", "configured_feature", conf.split(":")[-1] + ".json")
                conf = json.load(open(cpath)) if os.path.exists(cpath) else {"type": ""}
            if conf["type"] == "minecraft:random_patch":
                n = conf["config"]["tries"] * 0.6
                for p in placed["placement"]:
                    if p["type"] == "minecraft:count" and isinstance(p["count"], int):
                        n *= p["count"]
                    elif p["type"] == "minecraft:noise_threshold_count":
                        n *= (p["below_noise"] + p["above_noise"]) / 2
                    elif p["type"] == "minecraft:rarity_filter":
                        n /= p["chance"]
                inner = conf["config"]["feature"]["feature"]
                place = inner.get("config", {}).get("to_place", {}) if isinstance(inner, dict) else {}
                states = [place["state"]["Name"]] if "state" in place else []
                states += [e["data"]["Name"] for e in place.get("entries", []) if "Name" in e.get("data", {})]
                got = (sorted(set(states)), n)
        self.features[fid] = got
        return got

    def shapes(self, biome):
        """The features that aren't plant patches: trees, boulders, fields, towns, which tell a place apart by shape."""
        return {f for step in self.biomes[biome].get("features", []) for f in step if not self._placed(f)[1]}

    def plants(self, biome):
        """{plant block: share of the floor it covers}, the biome's stonegrass tinted as the game tints it."""
        out = {}
        for step in self.biomes[biome].get("features", []):
            for fid in step:
                blocks, n = self._placed(fid)
                for b in blocks:
                    out[b] = min(0.6, out.get(b, 0) + n / len(blocks) / 256)
        return out

    def plant_colour(self, biome, block):
        if block == f"{NS}:stonegrass":
            tint = self.biomes[biome]["effects"].get("grass_color", 0x7FB238)
            shade = to_linear([(tint >> 16) & 255, (tint >> 8) & 255, tint & 255])
            path = os.path.join(self.tex, "stonegrass.png")
            a = np.asarray(Image.open(path).convert("RGBA")).astype(float)
            lin = to_linear(a[a[..., 3] > 40][:, :3]).mean(0) * shade
            return to_lab(np.where(lin <= 0.0031308, lin * 12.92, 1.055 * lin ** (1 / 2.4) - 0.055) * 255)
        return self.block(block)

    def overall(self, biome):
        """[(colour, share)] of everything on the floor."""
        plants = {b: s for b, s in self.plants(biome).items() if self.plant_colour(biome, b) is not None}
        cover = min(0.7, sum(plants.values()) * 0.5)          # a tuft is half gaps
        total = sum(plants.values()) or 1
        return ([(self.block(b), s * (1 - cover)) for b, s in self.ground[biome].items()]
                + [(self.plant_colour(biome, b), s / total * cover) for b, s in plants.items()])

    def distance(self, a, b):
        """How far apart two biomes' palettes are: each colour to the other's nearest share, both ways (greedy transport)."""
        pa, pb = [list(x) for x in self.overall(a)], [list(x) for x in self.overall(b)]
        pairs = sorted(((delta(x[0], y[0]), i, j) for i, x in enumerate(pa) for j, y in enumerate(pb)))
        cost = 0
        for d, i, j in pairs:
            move = min(pa[i][1], pb[j][1])
            pa[i][1] -= move
            pb[j][1] -= move
            cost += d * move
        return cost


def faults(p, biome):
    """[(rule, how far past its limit (1 = at the limit), what)] for one biome."""
    out, lim = [], LIMITS
    short = lambda n: n.split(":")[-1]
    ground = {b: s for b, s in p.ground.get(biome, {}).items() if s >= 0.04}
    names = sorted(ground, key=lambda b: -ground[b])
    for i, a in enumerate(names):
        la = p.block(a)
        if la is None:
            out.append(("unknown", 9, f"no colour known for {a}"))
            continue
        if ground[a] > 0.1 and chroma(la) > lim["chroma"] and short(a) not in SNOW:
            out.append(("loud ground", chroma(la) / lim["chroma"], f"{short(a)} C{chroma(la):.0f} on {ground[a]:.0%}"))
        for b in names[i + 1:]:
            lb = p.block(b)
            if lb is None or short(a) in SNOW or short(b) in SNOW or frozenset((a, b)) not in p.touching[biome]:
                continue
            step, d = abs(la[0] - lb[0]), delta(la, lb)
            if step > lim["step"]:
                out.append(("ground step", step / lim["step"], f"{short(a)}/{short(b)} L{step:.0f} apart"))
            dh = 2 * math.sqrt(chroma(la) * chroma(lb)) * math.sin(math.radians(hue_gap(la, lb) / 2))
            if dh > lim["hue"]:
                out.append(("ground hue", dh / lim["hue"], f"{short(a)}/{short(b)} dH {dh:.0f}"))
            if d > lim["clash"]:
                out.append(("ground clash", d / lim["clash"], f"{short(a)}/{short(b)} dE {d:.1f}"))
            grey, warm = (la, lb) if chroma(la) < chroma(lb) else (lb, la)
            if chroma(grey) < 6 and 50 < hue(warm) < 80 and chroma(warm) > lim["earth"]:
                out.append(("orange earth", chroma(warm) / lim["earth"], f"{short(a)}/{short(b)} C{chroma(warm):.0f} beside grey"))
            if d < lim["visible"]:
                out.append(("ground blend", lim["visible"] / max(d, 0.1), f"{short(a)}/{short(b)} dE {d:.1f}"))
    if names and p.block(names[0]) is not None:
        main, loud = p.block(names[0]), 0
        for plant, cover in p.plants(biome).items():
            c = p.plant_colour(biome, plant)
            if c is None:
                continue
            if chroma(c) > lim["loud"]:
                loud += cover
            if cover > 0.01 and plant.startswith(NS) and delta(main, c) < lim["plant"]:
                out.append(("grass" if short(plant) == "stonegrass" else "lost plants", lim["plant"] / max(delta(main, c), 0.1),
                            f"{short(plant)} on {short(names[0])} dE {delta(main, c):.1f}"))
        if loud > lim["loud_cover"]:
            out.append(("loud plants", loud / lim["loud_cover"], f"{loud:.0%} of the floor"))
    return out


def neighbours(p):
    """Pairs of painted biomes that share a border on the map, longest borders first."""
    m = json.load(open(os.path.join(p.data, "map", "roshar_map.json")))
    legend = m["roshar"]["legend"]
    img = np.asarray(Image.open(os.path.join(p.data, "map", "roshar_biomes.png")).convert("RGB")).astype(int)
    code = (img[..., 0] << 16) | (img[..., 1] << 8) | img[..., 2]
    name = {int(e["color"][1:], 16): e["biome"].split(":")[-1] for e in legend}
    pairs = {}
    for a, b in ((code[:, :-1], code[:, 1:]), (code[:-1], code[1:])):
        edge = a != b
        lo, hi = np.minimum(a[edge], b[edge]), np.maximum(a[edge], b[edge])
        for key, n in zip(*np.unique(lo.astype(np.int64) << 24 | hi, return_counts=True)):
            k = tuple(sorted((name.get(int(key >> 24)), name.get(int(key & 0xFFFFFF))), key=str))
            pairs[k] = pairs.get(k, 0) + int(n)
    return {k: n for k, n in pairs.items() if None not in k and n >= 12}


WATER = {"ocean", "shallow_sea", "pack_ice", "polar_ice_sheet"}


def check(mod, parents):
    """{biome: [faults]} over every Roshar biome. parents: {sub-biome: its parent}."""
    p = Palette(mod)
    report = {b: faults(p, b) for b in p.ground if b not in WATER}
    twins = [(v, q) for v, q in parents.items() if v in p.biomes and p.shapes(v) == p.shapes(q)] + [k for k in neighbours(p) if not WATER & set(k)]
    for a, b in twins:
        if a in p.ground and b in p.ground:
            d = p.distance(a, b)
            if d < LIMITS["apart"]:
                report[a].append(("twins", LIMITS["apart"] / max(d, 0.1), f"{a}/{b} {d:.1f} apart"))
    return p, report


def main():
    mod = next((a for a in sys.argv[1:] if not a.startswith("-")), os.path.join(HERE, ".."))
    m = json.load(open(os.path.join(mod, "src", "generated", "resources", "data", NS, "map", "roshar_map.json")))
    parents = dict(variant_entries(m))
    _, report = check(mod, parents)
    bad = {b: f for b, f in report.items() if f}
    rules = {}
    for b, fs in bad.items():
        for rule in {f[0] for f in fs}:
            rules[rule] = rules.get(rule, 0) + 1
        print(f"{b}: " + "; ".join(f"{r} ({what})" for r, _, what in sorted(fs, key=lambda f: -f[1])))
    print(f"{len(report) - len(bad)} of {len(report)} biomes pass; " + ", ".join(f"{r} {n}" for r, n in sorted(rules.items())))
    return 1 if bad else 0


def variant_entries(m):
    """(sub-biome, parent) of every variant in roshar_map.json."""
    for parent, kinds in m["roshar"]["variants"]["parents"].items():
        for kind in kinds[1:]:
            yield kind["biome"].split(":")[-1], parent.split(":")[-1]


if __name__ == "__main__":
    sys.exit(main())
