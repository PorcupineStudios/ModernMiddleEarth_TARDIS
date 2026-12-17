"""Roshar as a whole globe: biome map, river layer and Shadesmar, all seamless east-west.

    python3 roshar_globe_gen.py <out_dir> <locations.json> [seed]

Projection: equidistant cylindrical (plate carree with a standard parallel at
28.8 S, the atlas's centre), so a pixel is square at Roshar's middle latitudes.
x wraps: column W-1 sits next to column 0. Every noise field is periodic in x
and every distance is measured across the seam, so the world loops.
Poles: rows near the top and bottom are a uniform ice sheet. A player who walks
off the top edge at column x comes back in on the top edge at column x + W/2
heading south (the same for the bottom), which is how a real globe behaves.

Place positions come from jofwu/roshar-map's locations.json (azimuthal
equidistant, its projection.js). Coastline, regions, ranges and islands are
hand-placed around those points in the atlas's units and roughened with seeded
noise. Nothing is traced from a published map image.
"""
import json, sys, math, heapq
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage as nd
from scipy.spatial import cKDTree

OUT, LOC = sys.argv[1], sys.argv[2]
SEED = int(sys.argv[3]) if len(sys.argv) > 3 else 1173

W = 4096
LAT0 = -math.pi * 0.16                       # atlas projection centre
H = int(round(W / (2 * math.cos(LAT0))))     # square pixels at the standard parallel
RR = 2100 / (2 * math.pi)                    # atlas units per radian
UNIT = (H / math.pi) / RR                    # globe pixels per atlas unit (at the centre)
f32 = np.float32

# ------------------------------------------------------------------ projection
def az_geo(x, y):
    X = ((x - 512) - 5) / RR
    Y = (256 - y) / RR
    rho = math.hypot(X, Y)
    if rho == 0:
        return LAT0, 0.0
    c, s = math.cos(rho), math.sin(rho)
    lng = math.atan2(X * s, rho * math.cos(LAT0) * c - Y * math.sin(LAT0) * s)
    lat = math.asin(c * math.sin(LAT0) + Y * s * math.cos(LAT0) / rho)
    return lat, lng

def geo_px(lat, lng):
    return ((lng / (2 * math.pi) + 0.5) * W) % W, (0.5 - lat / math.pi) * H

def P(x, y):
    return geo_px(*az_geo(x, y))

def dens(poly, closed=True, step=1.0):
    pts = list(poly) + ([poly[0]] if closed else [])
    out = []
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        n = max(1, int(math.hypot(x1 - x0, y1 - y0) / step))
        for t in range(n):
            out.append(P(x0 + (x1 - x0) * t / n, y0 + (y1 - y0) * t / n))
    if not closed:
        out.append(P(*pts[-1]))
    return out

def local_scale(x, y):
    a, b, c = P(x, y), P(x + 1, y), P(x, y + 1)
    return math.hypot(b[0] - a[0], b[1] - a[1]), math.hypot(c[0] - a[0], c[1] - a[1])

# ------------------------------------------------------------------ periodic noise
def noise(gw, seed):
    r = np.random.default_rng(seed)
    gh = max(2, int(round(gw * H / W)))
    g = r.random((gh, gw)).astype(f32)
    z = nd.zoom(g, (H / gh, W / gw), order=3, mode="grid-wrap", grid_mode=True)
    return z[:H, :W]

def fbm(base, seed, octaves=5, gain=0.5):
    out = np.zeros((H, W), f32); amp = 1.0
    for o in range(octaves):
        out += f32(amp) * noise(int(base * 2 ** o), seed * 31 + o)
        amp *= gain
    out -= out.mean(); out /= out.std() + 1e-9
    return out

def edt_wrap(a, pad=640):
    """distance_transform_edt across the x seam (distance to the nearest False)."""
    t = np.concatenate([a[:, -pad:], a, a[:, :pad]], 1)
    return nd.distance_transform_edt(t)[:, pad:pad + W].astype(f32)

def sample(field, sy, sx):
    return nd.map_coordinates(field, [np.clip(sy, 0, H - 1), sx], order=1, mode="grid-wrap")

yy, xx = np.indices((H, W), dtype=f32)
LAT = ((0.5 - (np.arange(H) + 0.5) / H) * math.pi).astype(f32)[:, None]   # radians per row

# ------------------------------------------------------------------ geography (atlas units)
MAINLAND = [
    (256, 262), (262, 232), (274, 204), (290, 178), (306, 156), (322, 146), (338, 132),
    (352, 118), (368, 106), (388, 108), (406, 122), (424, 134), (440, 146), (456, 156),
    (462, 172), (468, 192), (474, 210), (490, 212), (510, 208), (532, 204), (552, 198),
    (574, 190), (596, 180), (614, 168), (628, 152), (640, 132), (652, 116), (668, 116),
    (682, 130), (694, 146), (712, 156), (730, 162), (748, 160), (762, 154), (776, 160),
    (786, 176), (800, 196), (818, 206), (836, 220), (852, 238), (862, 262), (858, 292),
    (864, 322), (866, 350), (858, 378), (842, 396), (818, 408), (792, 414), (770, 410),
    (748, 408), (724, 404), (700, 400), (676, 396), (656, 392), (642, 380),
    (646, 362), (640, 346), (628, 340), (612, 340), (598, 344), (588, 354), (584, 366),
    (586, 380), (574, 390), (552, 390), (530, 388), (510, 394), (490, 396), (468, 398),
    (448, 400), (428, 402), (410, 402), (390, 400), (370, 398), (350, 398), (330, 400),
    (312, 398), (298, 392), (286, 376), (278, 352), (270, 324), (262, 296),
]
ISLANDS = [
    [(584, 414), (600, 408), (624, 410), (646, 416), (654, 430), (640, 444), (612, 448),
     (592, 442), (582, 428)],                                                  # Thaylenah
    [(176, 300), (192, 292), (206, 302), (204, 322), (190, 334), (176, 326), (172, 312)],  # Aimia
]
ISLETS = [(510, 121, 7), (498, 132, 4), (524, 112, 4), (501, 88, 5), (476, 89, 5), (432, 95, 5),
          (488, 102, 3), (455, 112, 3), (540, 128, 3), (518, 145, 3), (468, 128, 2.5),
          (215, 318, 3), (660, 428, 4), (668, 440, 2.5), (575, 425, 2.5), (619, 405, 2.2),
          (875, 300, 3), (880, 340, 2.5)]
PURELAKE = [(446, 252), (452, 240), (466, 236), (482, 240), (490, 252), (482, 264),
            (466, 268), (452, 264)]

REGIONS = {
    "shinovar":            [(272, 250), (282, 290), (290, 320), (276, 220), (296, 230)],
    "steen_coast":         [(304, 356), (300, 384), (318, 372)],
    "iri_plains":          [(338, 172), (350, 192), (318, 172), (360, 205), (334, 208)],
    "rira_woods":          [(398, 140), (420, 148), (440, 162), (380, 124), (404, 168)],
    "babatharnam_jungle":  [(386, 232), (400, 248), (368, 240), (420, 230), (428, 210)],
    "makabak_plains":      [(360, 318), (344, 338), (372, 290), (380, 345), (348, 300)],
    "azir_scrubland":      [(412, 300), (402, 326), (426, 328), (436, 300), (418, 276)],
    "emul_rocklands":      [(440, 345), (415, 380), (400, 362), (455, 370), (432, 388)],
    "marat_steppe":        [(480, 372), (500, 384), (465, 385)],
    "purelake_shores":     [(456, 262), (470, 232), (440, 248), (494, 246)],
    "reshi_coast":         [(492, 218), (515, 214), (460, 205)],
    "central_highlands":   [(495, 270), (535, 245), (526, 224), (470, 286), (555, 225)],
    "hexi_highlands":      [(528, 335), (512, 354), (555, 330), (545, 368), (522, 380)],
    "jah_keved":           [(588, 245), (610, 280), (585, 300), (625, 300), (566, 272),
                            (632, 334), (654, 352), (600, 318), (572, 320)],
    "northern_highlands":  [(636, 168), (652, 138), (614, 196), (592, 200)],
    "kharbranth_cliffs":   [(576, 372), (566, 382)],
    "herdaz_crags":        [(690, 186), (706, 204), (672, 200), (680, 160)],
    "alethkar":            [(720, 262), (742, 240), (700, 285), (732, 304), (752, 272),
                            (722, 226), (745, 200), (700, 240), (760, 230), (676, 300)],
    "unclaimed_hills":     [(796, 290), (782, 334), (810, 252), (818, 324), (790, 230)],
    "storm_barrens":       [(850, 262), (846, 300), (844, 232), (852, 332)],
    "natanatan":           [(832, 372), (846, 350), (814, 392)],
    "frostlands":          [(700, 386), (732, 398), (680, 388), (760, 400), (742, 380),
                            (664, 378), (712, 366)],
}
RANGES = {
    "misted_mountains": ([(282, 206), (304, 198), (322, 212), (330, 246), (326, 284),
                          (318, 318), (310, 344)], 8.0),
    "horneater_peaks":  ([(628, 248), (642, 260), (656, 274), (648, 284)], 9.0),
    "urithiru_peaks":   ([(470, 310), (486, 306), (502, 316), (500, 334), (484, 342),
                          (468, 332), (470, 310)], 5.0),
    "thaylen_peaks":    ([(600, 426), (620, 422), (640, 430)], 5.0),
}
FOOTHILLS = {"misted_mountains": "misted_foothills", "horneater_peaks": "horneater_foothills",
             "urithiru_peaks": "urithiru_foothills", "thaylen_peaks": "thaylen_highlands"}
SHATTERED = (768, 365, 21.0)

# id, colour, base height, roughness
BIOMES = [
    ("ocean", (32, 58, 112), -1, 0), ("shallow_sea", (64, 104, 160), -1, 0),
    ("purelake", (104, 172, 198), -0.2, 0), ("pack_ice", (196, 214, 232), -1, 0),
    ("polar_ice_sheet", (236, 242, 250), .1, .02),
    ("shinovar", (84, 162, 62), .16, .06), ("misted_mountains", (214, 214, 224), .95, .25),
    ("misted_foothills", (148, 150, 118), .45, .14), ("steen_coast", (138, 142, 98), .14, .07),
    ("iri_plains", (204, 182, 88), .14, .05), ("rira_woods", (66, 108, 78), .2, .08),
    ("babatharnam_jungle", (38, 122, 58), .12, .06), ("makabak_plains", (186, 170, 108), .12, .05),
    ("azir_scrubland", (204, 158, 86), .18, .08), ("emul_rocklands", (172, 118, 78), .26, .14),
    ("marat_steppe", (176, 182, 98), .1, .04), ("purelake_shores", (140, 192, 140), .05, .02),
    ("reshi_coast", (78, 170, 108), .08, .04), ("central_highlands", (150, 162, 88), .3, .1),
    ("hexi_highlands", (162, 140, 98), .32, .12), ("urithiru_peaks", (238, 240, 248), 1.0, .2),
    ("urithiru_foothills", (172, 172, 168), .5, .14), ("jah_keved", (108, 150, 68), .18, .08),
    ("horneater_peaks", (182, 168, 192), .9, .22), ("horneater_foothills", (140, 128, 120), .45, .14),
    ("northern_highlands", (150, 166, 150), .34, .12), ("kharbranth_cliffs", (162, 150, 140), .36, .14),
    ("herdaz_crags", (152, 128, 98), .34, .16), ("alethkar", (162, 150, 88), .16, .07),
    ("unclaimed_hills", (138, 118, 78), .26, .12), ("shattered_plains", (118, 98, 82), .22, .02),
    ("storm_barrens", (108, 100, 96), .2, .12), ("natanatan", (120, 132, 110), .16, .08),
    ("frostlands", (172, 190, 202), .18, .07), ("thaylen_highlands", (108, 140, 108), .3, .12),
    ("thaylen_peaks", (192, 192, 204), .8, .2), ("reshi_isles", (58, 150, 88), .1, .06),
    ("aimia", (122, 108, 142), .18, .1), ("uncharted_isles", (96, 128, 96), .14, .1),
]
BID = {b[0]: i for i, b in enumerate(BIOMES)}
assert len({b[1] for b in BIOMES}) == len(BIOMES)

# ------------------------------------------------------------------ land
warp_x = fbm(10, SEED + 1) * f32(6 * UNIT) + fbm(70, SEED + 2, 3) * f32(1.6 * UNIT)
warp_y = fbm(10, SEED + 3) * f32(6 * UNIT) + fbm(70, SEED + 4, 3) * f32(1.6 * UNIT)
fine = fbm(100, SEED + 5, 3)

base = Image.new("L", (W, H), 0)
dr = ImageDraw.Draw(base)
for poly in [MAINLAND] + ISLANDS:
    dr.polygon(dens(poly), fill=255)
for (x, y, r) in ISLETS:
    for k in (dens([(x + r * math.cos(t), y + r * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 24)[:-1]], True, 0.5),):
        dr.polygon(k, fill=255)
base = np.asarray(base.filter(ImageFilter.GaussianBlur(4)), f32) / 255
land = sample(base, yy + warp_y, xx + warp_x) + 0.13 * fine + 0.05 * fbm(200, SEED + 15, 2) > 0.5

# uncharted archipelagos across the far ocean, so a circumnavigation has landfalls
sea_d0 = edt_wrap(~land)
far = (sea_d0 > 150 * UNIT) & (np.abs(LAT) < math.radians(56))
arch = far & (fbm(6, SEED + 16, 3) > 1.25) & (fbm(70, SEED + 6, 4) > 0.9 - 0.25 * fbm(6, SEED + 16, 3))
arch = nd.binary_opening(arch, iterations=2)
land |= arch
near = (sea_d0 > 3 * UNIT) & (sea_d0 < 14 * UNIT) & (fbm(120, SEED + 26, 2) > 2.55)
land |= nd.binary_dilation(near, iterations=2)
land = nd.binary_fill_holes(land)

locs = [l for l in json.load(open(LOC)) if not l["id"].endswith("oathgate")]
SEA_IDS = {"steamwaterocean", "ocean-of-origins", "northern-depths", "southern-depths",
           "endless-ocean", "aimian-sea", "tarat-sea", "shallow-crypts", "reshi-sea",
           "longbrows-straits"}
seen_phys = set()
for l in locs:
    if l.get("shadesmar") or l["id"] in ("purelake", "riinos-lighthouse") or l["id"] in seen_phys:
        continue
    seen_phys.add(l["id"])
    qx, qy = P(l["coordinates"]["x"], l["coordinates"]["y"])
    disc = (xx - qx) ** 2 + (yy - qy) ** 2 < (3.2 * UNIT) ** 2 * (1 + 0.3 * fine)
    if l["id"] in SEA_IDS:
        land &= ~disc
    elif not land[int(qy), int(qx) % W]:
        land |= disc

lake = Image.new("L", (W, H), 0)
ImageDraw.Draw(lake).polygon(dens(PURELAKE), fill=255)
lake = sample(np.asarray(lake.filter(ImageFilter.GaussianBlur(3)), f32) / 255, yy + warp_y, xx + warp_x) > 0.5
lake &= land

# ------------------------------------------------------------------ regions
biome = np.full((H, W), BID["ocean"], np.uint8)
rwx = xx + fbm(8, SEED + 7) * f32(11 * UNIT) + fbm(40, SEED + 8, 3) * f32(2.5 * UNIT)
rwy = yy + fbm(8, SEED + 9) * f32(11 * UNIT) + fbm(40, SEED + 10, 3) * f32(2.5 * UNIT)
seeds, sb = [], []
for name, pts in REGIONS.items():
    for p in pts:
        seeds.append(P(*p)); sb.append(BID[name])
ly, lx = np.nonzero(land)
_, idx = cKDTree(np.array(seeds)).query(np.stack([rwx[ly, lx], rwy[ly, lx]], 1))
biome[ly, lx] = np.array(sb, np.uint8)[idx]
del rwx, rwy

lab, n = nd.label(land, structure=np.ones((3, 3)))
# join labels across the seam
for yv in range(H):
    a, b = lab[yv, 0], lab[yv, W - 1]
    if a and b and a != b:
        lab[lab == b] = a
mx, my = P(620, 260)
main = lab[int(my), int(mx)]
anchors = {"thaylen_highlands": P(615, 428), "aimia": P(190, 312), "reshi_isles": P(500, 110)}
coast_main = np.argwhere(nd.binary_erosion(lab == main) ^ (lab == main))
ctree = cKDTree(coast_main[:, ::-1].astype(f32))
for k, sl in enumerate(nd.find_objects(lab), start=1):
    if k == main or sl is None:
        continue
    m = lab[sl] == k
    cy, cx = nd.center_of_mass(m)
    cy += sl[0].start; cx += sl[1].start
    best = min(anchors, key=lambda a: math.hypot(anchors[a][0] - cx, anchors[a][1] - cy))
    da = math.hypot(anchors[best][0] - cx, anchors[best][1] - cy)
    dm, im = ctree.query((cx, cy))
    if da < 28 * UNIT:
        val = BID[best]
    elif dm < 40 * UNIT:
        yv, xv = coast_main[im]
        val = biome[yv, xv]
    else:
        val = BID["uncharted_isles"]
    biome[sl][m] = val

dist_in = edt_wrap(land)          # distance inland from the coast
kh = biome == BID["kharbranth_cliffs"]
biome[kh & (dist_in > 9 * UNIT)] = BID["jah_keved"]

# ------------------------------------------------------------------ ranges
height_extra = np.zeros((H, W), f32)
mwx = xx + fbm(24, SEED + 11, 4) * f32(3.5 * UNIT)
mwy = yy + fbm(24, SEED + 12, 4) * f32(3.5 * UNIT)
for name, (line, hw) in RANGES.items():
    pts = dens(line, closed=False, step=0.5)
    x0 = int(min(p[0] for p in pts) - 40 * UNIT); x1 = int(max(p[0] for p in pts) + 40 * UNIT)
    y0 = int(min(p[1] for p in pts) - 40 * UNIT); y1 = int(max(p[1] for p in pts) + 40 * UNIT)
    m = Image.new("L", (W, H), 0)
    ImageDraw.Draw(m).line(pts, fill=255, width=3)
    d = nd.distance_transform_edt(np.asarray(m)[y0:y1, x0:x1] == 0).astype(f32)
    sy = mwy[y0:y1, x0:x1] - y0; sx = mwx[y0:y1, x0:x1] - x0
    d = nd.map_coordinates(d, [np.clip(sy, 0, y1 - y0 - 1), np.clip(sx, 0, x1 - x0 - 1)], order=1)
    wv = hw * UNIT * np.clip(0.8 + 0.3 * fbm(30, SEED + sum(map(ord, name)), 3)[y0:y1, x0:x1], 0.5, 1.3)
    L = land[y0:y1, x0:x1]
    peak = (d < wv) & L
    foot = (d < wv * 1.9) & L & ~peak
    sub = biome[y0:y1, x0:x1]
    sub[foot] = BID[FOOTHILLS[name]]
    sub[peak] = BID[name]
    he = height_extra[y0:y1, x0:x1]
    np.maximum(he, np.clip(1 - d / (wv * 1.9), 0, 1) ** 1.4 * L, out=he)
del mwx, mwy

ux, uy = P(486, 322)
kx, ky = local_scale(486, 322)
biome[((xx - ux) / (4.5 * kx)) ** 2 + ((yy - uy) / (4.5 * ky)) ** 2 < 1] = BID["urithiru_foothills"]

spx, spy = P(SHATTERED[0], SHATTERED[1])
skx, sky = local_scale(SHATTERED[0], SHATTERED[1])
srad = SHATTERED[2] * (1 + 0.12 * fbm(20, SEED + 13, 3))
plains_r = np.hypot((xx - spx) / skx, (yy - spy) / sky)     # in atlas units, round on the globe
plains = (plains_r < srad) & land
biome[plains] = BID["shattered_plains"]

# ------------------------------------------------------------------ water, poles
sea_d = edt_wrap(~land)
water = ~land | lake
biome[~land] = BID["ocean"]
biome[~land & (sea_d < 6 * UNIT)] = BID["shallow_sea"]
biome[lake] = BID["purelake"]
alat = np.abs(LAT) + np.radians(2.5) * fbm(14, SEED + 40, 3)
biome[(alat > np.radians(66)) & ~land] = BID["pack_ice"]
ice_sheet = alat > np.radians(77)
biome[ice_sheet] = BID["polar_ice_sheet"]

# ------------------------------------------------------------------ heights (for rivers and shading)
bh = np.array([b[2] for b in BIOMES], f32)[biome]
rough = np.array([b[3] for b in BIOMES], f32)[biome]
bh = nd.gaussian_filter(bh, 6, mode="wrap")
detail = np.clip(fbm(50, SEED + 21, 5), -2.0, 2.0)
ridge = 1 - np.abs(fbm(36, SEED + 20, 5, 0.55)) * 0.5
hgt = bh + rough * detail * 0.6 + height_extra * ridge * 0.9 \
      + 0.25 * np.clip(dist_in / (60 * UNIT), 0, 1)
hgt[water] = 0
hgt = hgt.astype(f32)

# ------------------------------------------------------------------ rivers
CITIES = {"kholinar", "urithiru", "narak", "thaylen-city", "kharbranth", "vedenar", "azimir",
          "rall-elorim", "kurth", "panatham", "revolar", "hearthstone", "sesemalex-dar", "yeddaw",
          "rathalas", "karanak", "dumadari", "kasitor", "icewater"}

# Rivers are for travel: Create's boats and ships should get from the sea to the inland cities. So the network
#  - routes round the Shattered Plains (the chasms take the plains' water; rivers through them would be cut),
#  - gives every inland city a river of its own down to the sea (a city's people, wells and drains add to the flow,
#    so a river starts at the city at the latest),
#  - keeps tributaries joined: a tributary ends exactly on its parent's line, so boats can turn into it,
#  - carries a width in blocks for the mod (16 for the smallest, up to 96 at the big mouths); the mod carves each
#    river as flat reaches with rock weirs between them (lock sites), so water stays still and navigable.
F = 4
Hc, Wc = H // F, W // F
hc = nd.gaussian_filter(hgt, 2, mode="wrap")[:Hc * F:F, :Wc * F:F].astype(np.float64)
wc = water[:Hc * F:F, :Wc * F:F] | ice_sheet[:Hc * F:F, :Wc * F:F]
plc = nd.binary_dilation(plains[:Hc * F:F, :Wc * F:F], iterations=2)   # with a margin: the plains' rim stays dry
hc += np.random.default_rng(SEED + 50).random(hc.shape) * 1e-3
# rain: highstorms dump more water the further east (nearer the Origin); Shinovar keeps gentle rain
wx0, _ = P(256, 262); wx1, _ = P(866, 300)
colx = np.arange(Wc) * F
rain = np.clip(0.6 + 0.8 * (colx - wx0) / (wx1 - wx0), 0.6, 1.4)[None, :].repeat(Hc, 0)
shin = (biome[:Hc * F:F, :Wc * F:F] == BID["shinovar"])
rain[shin] = 1.0
rain[plc] = 0
T = 190.0
CITY_BOOST = 1.05 * T          # enough that a river always starts at an inland city
river_cities = []
for l in locs:
    if l.get("shadesmar") or not (l.get("cityDot") or l["id"] in CITIES):
        continue
    cx, cy = P(l["coordinates"]["x"], l["coordinates"]["y"])
    iy, ix = int(cy) // F, int(cx) // F % Wc
    if 0 <= iy < Hc and not wc[iy, ix] and not plc[iy, ix] and dist_in[int(cy), int(cx) % W] > 10 * UNIT:
        river_cities.append((l["id"], iy, ix, cx, cy))

rec = np.full(Hc * Wc, -1, np.int64)
filled = np.where(wc, 0.0, np.inf)
seen = wc | plc
heap = []
NB = [(-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 1), (1, -1), (1, 0), (1, 1)]
border = wc & ~nd.binary_erosion(wc, structure=np.ones((3, 3)), border_value=1)
for yv, xv in np.argwhere(border):
    heapq.heappush(heap, (0.0, int(yv), int(xv)))
order = []
while heap:
    h0, yv, xv = heapq.heappop(heap)
    if not wc[yv, xv]:
        order.append(yv * Wc + xv)
    for dy, dx in NB:
        ny, nx = yv + dy, (xv + dx) % Wc
        if 0 <= ny < Hc and not seen[ny, nx]:
            seen[ny, nx] = True
            hf = max(hc[ny, nx], h0 + 1e-5)
            filled[ny, nx] = hf
            rec[ny * Wc + nx] = yv * Wc + xv
            heapq.heappush(heap, (hf, ny, nx))
acc = rain.ravel().astype(np.float64).copy()
for _, iy, ix, _, _ in river_cities:
    acc[iy * Wc + ix] += CITY_BOOST
acc[wc.ravel()] = 0
for c in reversed(order):
    r = rec[c]
    if r >= 0:
        acc[r] += acc[c]
isriv = (acc > T) & ~wc.ravel() & ~plc.ravel()
up_count = np.zeros(Hc * Wc, np.int32)
riv_idx = np.nonzero(isriv)[0]
np.add.at(up_count, rec[riv_idx][rec[riv_idx] >= 0], 1)
sources = [c for c in riv_idx if up_count[c] == 0]
owner = np.full(Hc * Wc, -1, np.int64)       # which river first drew each cell (tributaries end on it)
rivers = []          # smoothed polylines of (x, y, flow), x unwrapped along each river
river_into = []      # index of the river each one joins, -1 for the sea, a lake or the polar ice

def chaikin(pts, it=3):
    for _ in range(it):
        if len(pts) < 3:
            break
        q = [pts[0]]
        for a, b in zip(pts, pts[1:]):
            q += [(0.75 * a[0] + 0.25 * b[0], 0.75 * a[1] + 0.25 * b[1], a[2]),
                  (0.25 * a[0] + 0.75 * b[0], 0.25 * a[1] + 0.75 * b[1], b[2])]
        q.append(pts[-1]); pts = q
    return pts

# the stair-stepped D8 line is wiggled a little before smoothing, the same for every river through a cell
jit = np.random.default_rng(SEED + 70).normal(0, 0.9, (Hc * Wc, 2))

city_at = {iy * Wc + ix: (cx, cy) for _, iy, ix, cx, cy in river_cities}

def cell_xy(c):
    if c in city_at:     # a river through a city's cell runs through the city itself
        return city_at[c]
    yv, xv = divmod(c, Wc)
    return xv * F + F / 2 + jit[c, 0], yv * F + F / 2 + jit[c, 1]

def snap(pt, line):
    """The point on a polyline nearest pt (x compared across the seam)."""
    best, bq = 1e18, None
    for a, b in zip(line, line[1:]):
        for shift in (0, -W, W):
            ax, ay, bx, by = a[0] + shift, a[1], b[0] + shift, b[1]
            dx, dy = bx - ax, by - ay
            t = min(1, max(0, ((pt[0] - ax) * dx + (pt[1] - ay) * dy) / (dx * dx + dy * dy + 1e-12)))
            qx, qy = ax + dx * t, ay + dy * t
            d = (qx - pt[0]) ** 2 + (qy - pt[1]) ** 2
            if d < best:
                best, bq = d, (qx, qy, a[2] + (b[2] - a[2]) * t)
    return bq

for s in sorted(sources, key=lambda c: -acc[c]):
    c = s; cells = []
    while c >= 0:
        cells.append(c)
        if wc.ravel()[c] or owner[c] >= 0:
            break
        c = rec[c]
    if len(cells) < 4:
        continue
    joins = int(owner[cells[-1]])
    idx = len(rivers)
    for cc in cells[:-1]:
        owner[cc] = idx
    path, prevx = [], None
    for k, cc in enumerate(cells):
        x, y = cell_xy(cc) if k < len(cells) - 1 or joins >= 0 else (cc % Wc * F + F / 2, cc // Wc * F + F / 2)
        if prevx is not None and abs(x - prevx) > W / 2:      # crossed the seam: unwrap
            x += W if x < prevx else -W
        path.append((x, y, float(acc[cc])))
        prevx = x
    pts = chaikin(path)
    if joins >= 0:   # end exactly on the parent's smoothed line
        q = snap(pts[-1], rivers[joins])
        dx = q[0] - pts[-1][0]
        dx -= W * round(dx / W)
        pts[-1] = (pts[-1][0] + dx, q[1], pts[-1][2])
    rivers.append(pts)
    river_into.append(joins)

def width_px(a):
    return float(np.clip(1.0 + 1.25 * math.log10(a / T + 1) * 2.2, 1.0, 5.0))

def width_blocks(a):
    return float(np.clip(16 * (a / T) ** 0.5, 16, 96))

riv_img = Image.new("L", (W, H), 0)
rd = ImageDraw.Draw(riv_img)
for pts in rivers:
    for shift in (0, -W, W):
        for a, b in zip(pts, pts[1:]):
            w = width_px(b[2])
            rd.line([(a[0] + shift, a[1]), (b[0] + shift, b[1])], fill=int(min(4, 1 + w // 1.2)) * 60,
                    width=max(1, int(round(w))))
riv = np.asarray(riv_img)
riv = np.where(land & ~lake, riv, 0).astype(np.uint8)
Image.fromarray(riv, "L").save(f"{OUT}/roshar_rivers.png")

# ground height for the mod: land rises from the coast with the biome heights and ranges; the sea floor deepens
# away from the coast. 16-bit PNG, value = (y + 64) * 64, at half the map's size (the mod samples it bilinearly)
yland = 64 + hgt * 160
ysea = 62 - np.clip(4 + sea_d / UNIT * 0.8, 4, 48)
yground = np.where(land, np.maximum(yland, 65), ysea)
# the Purelake: mostly calf-deep (one block of water), two in broad shallow hollows, never deeper (canon: never more
# than about six feet); its drain holes are features (docs/plans/roshar-regions/purelake.md)
_hollow = nd.gaussian_filter(np.random.default_rng(SEED + 7).random(yground.shape).astype(f32), 6)
_hollow = (_hollow - _hollow.min()) / max(float(_hollow.max() - _hollow.min()), 1e-6)
yground = np.where(lake, np.where(_hollow > 0.62, 60.6, 61.4), yground)
yground = np.where(ice_sheet & ~land, 64.0, yground)                      # the walkable polar sheet
hh = ((yground + 64) * 64).clip(0, 65535)
hh = nd.zoom(hh, 0.5, order=1, mode="grid-wrap", grid_mode=True)
Image.fromarray(hh.astype(np.uint16)).save(f"{OUT}/roshar_height.png")

# ------------------------------------------------------------------ Shadesmar
# Physical land is an ocean of beads; physical sea is obsidian ground. Rivers become
# obsidian causeways across the beads, lakes become islands, people show as candle-lights.
SH_BIOMES = [
    ("bead_shallows", (92, 104, 168)),
    ("sea_of_regret", (70, 60, 138)), ("sea_of_souls", (48, 96, 150)),
    ("sea_of_lost_lights", (110, 56, 124)), ("sea_of_oracles", (60, 70, 120)),
    ("salavashi_trench", (40, 40, 96)), ("glasswater_deep", (36, 84, 116)),
    ("luminous_shallows", (120, 150, 196)), ("radiant_depths", (54, 52, 112)),
    ("empyrean_gulf", (82, 80, 150)), ("astral_banks", (100, 92, 170)),
    ("basin_of_the_veiled_sun", (126, 96, 150)), ("lost_bead_pools", (80, 120, 140)),
    ("obsidian_shore", (64, 62, 70)), ("obsidian_causeway", (88, 82, 96)),
    ("obsidian_isle", (78, 74, 86)),
    ("expanse_of_the_broken_sky", (46, 44, 56)), ("expanse_of_the_vapors", (52, 48, 52)),
    ("expanse_of_vibrance", (40, 50, 50)), ("expanse_of_the_densities", (44, 42, 48)),
    ("nexus_of_imagination", (70, 56, 80)), ("nexus_of_truth", (56, 70, 82)),
    ("nexus_of_transition", (74, 70, 58)), ("frosted_obsidian", (150, 154, 170)),
    ("obsidian_wastes", (34, 33, 40)),
]
SID = {b[0]: i for i, b in enumerate(SH_BIOMES)}
assert len({b[1] for b in SH_BIOMES}) == len(SH_BIOMES)
SEA_SEEDS = {"sea-of-regret": "sea_of_regret", "sea-of-souls": "sea_of_souls",
             "sea-of-lost-lights": "sea_of_lost_lights", "sea-of-oracles": "sea_of_oracles",
             "salavashi-trench": "salavashi_trench", "glasswater-deep": "glasswater_deep",
             "luminous-shallows": "luminous_shallows", "radiant-depths": "radiant_depths",
             "empyrean-gulf": "empyrean_gulf", "astral-banks": "astral_banks",
             "basin-of-the-veiled-sun": "basin_of_the_veiled_sun"}
LAND_SEEDS = {"expanse-of-the-broken-sky": "expanse_of_the_broken_sky",
              "expanse-of-the-vapors": "expanse_of_the_vapors",
              "expanse-of-vibrance": "expanse_of_vibrance",
              "expanse-of-the-densities": "expanse_of_the_densities"}
NEXUS = {"nexus-of-imagination": "nexus_of_imagination", "nexus-of-truth": "nexus_of_truth",
         "nexus-of-transition": "nexus_of_transition"}
ISLE_IDS = {"celebrant", "lasting-integrity", "nohadons-stairways", "nameless"}
sh_locs = [l for l in locs if l.get("shadesmar")]

sh = np.zeros((H, W), np.uint8)
ss, sv = [], []
for l in sh_locs:
    if l["id"] in SEA_SEEDS:
        ss.append(P(l["coordinates"]["x"], l["coordinates"]["y"])); sv.append(SID[SEA_SEEDS[l["id"]]])
bx = xx + fbm(8, SEED + 80) * f32(14 * UNIT); by = yy + fbm(8, SEED + 81) * f32(14 * UNIT)
lyy, lxx = np.nonzero(land)
_, i2 = cKDTree(np.array(ss)).query(np.stack([bx[lyy, lxx], by[lyy, lxx]], 1))
sh[lyy, lxx] = np.array(sv, np.uint8)[i2]
ls, lv = [], []
for l in sh_locs:
    if l["id"] in LAND_SEEDS:
        ls.append(P(l["coordinates"]["x"], l["coordinates"]["y"])); lv.append(SID[LAND_SEEDS[l["id"]]])
oyy, oxx = np.nonzero(~land)
_, i3 = cKDTree(np.array(ls), boxsize=[W, 10 * H]).query(
    np.stack([np.mod(bx[oyy, oxx], W), np.clip(by[oyy, oxx], 0, H - 1)], 1))
sh[oyy, oxx] = np.array(lv, np.uint8)[i3]
del bx, by
sh[~land & (sea_d > (110 + 30 * fbm(10, SEED + 82, 3)) * UNIT)] = SID["obsidian_wastes"]
for l in sh_locs:
    if l["id"] in NEXUS:
        cxn, cyn = P(l["coordinates"]["x"], l["coordinates"]["y"])
        kx, ky = local_scale(l["coordinates"]["x"], l["coordinates"]["y"])
        dn = np.hypot((xx - cxn) / kx, (yy - cyn) / ky) * (1 + 0.25 * fine)
        sh[(dn < 22) & ~land] = SID[NEXUS[l["id"]]]
sh[land & (lab != main) & (biome == BID["uncharted_isles"])] = SID["lost_bead_pools"]
sh[land & (dist_in < 4 * UNIT)] = SID["bead_shallows"]
sh[~land & (sea_d < 5 * UNIT)] = SID["obsidian_shore"]
sh[lake] = SID["obsidian_isle"]
causeway = nd.binary_dilation(riv > 0, iterations=2) & land & ~lake
sh[causeway] = SID["obsidian_causeway"]
sh_isles = []
for l in sh_locs:
    if l["id"] in ISLE_IDS:
        cxi, cyi = P(l["coordinates"]["x"], l["coordinates"]["y"])
        kx, ky = local_scale(l["coordinates"]["x"], l["coordinates"]["y"])
        di = np.hypot((xx - cxi) / kx, (yy - cyi) / ky) * (1 + 0.3 * fine)
        sh[di < 6] = SID["obsidian_isle"]
sh[ice_sheet] = SID["frosted_obsidian"]

spal = np.array([b[1] for b in SH_BIOMES], np.uint8)
Image.fromarray(spal[sh]).save(f"{OUT}/shadesmar_biomes.png")
pal = np.array([b[1] for b in BIOMES], np.uint8)
Image.fromarray(pal[biome]).save(f"{OUT}/roshar_biomes.png")

# ------------------------------------------------------------------ waypoints and data
NAMES = {"jah-keved": "Jah Keved", "longbrows-straits": "Longbrow's Straits",
         "dawns-shadow": "Dawn's Shadow", "new-natanan": "New Natanan", "thaylen-city": "Thaylen City",
         "sesemalex-dar": "Sesemalex Dar", "tu-fallia": "Tu Fallia", "tu-bayla": "Tu Bayla",
         "ru-parat": "Ru Parat", "fu-namir": "Fu Namir", "greater-hexi": "Greater Hexi",
         "rall-elorim": "Rall Elorim", "reshi-isles": "Reshi Isles", "reshi-sea": "Reshi Sea",
         "shattered-plains": "Shattered Plains", "unclaimed-hills": "Unclaimed Hills",
         "horneater-peaks": "Horneater Peaks", "misted-mountains": "Misted Mountains",
         "steamwaterocean": "Steamwater Ocean", "ocean-of-origins": "Ocean of Origins",
         "northern-depths": "Northern Depths", "southern-depths": "Southern Depths",
         "endless-ocean": "Endless Ocean", "aimian-sea": "Aimian Sea", "tarat-sea": "Tarat Sea",
         "shallow-crypts": "Shallow Crypts", "nohadons-stairways": "Nohadon's Stairways",
         "basin-of-the-veiled-sun": "Basin of the Veiled Sun"}
MAJOR = {"alethkar", "jah-keved", "azir", "shinovar", "frostlands", "thaylenah", "iri", "rira",
         "herdaz", "babatharnam", "unclaimed-hills", "shattered-plains"}
def title(i):
    if i in NAMES:
        return NAMES[i]
    return " ".join(w if w in ("of", "the") else w.capitalize() for w in i.split("-"))

def kind(l):
    i = l["id"]
    if l.get("shadesmar"):
        if i in SEA_SEEDS: return "sea"
        if i in ISLE_IDS: return "city"
        return "region"
    if i in SEA_IDS: return "sea"
    if i in MAJOR: return "major"
    if l.get("cityDot") or i in CITIES: return "city"
    return "region"

waypoints, seen_ids = [], set()
for l in locs:
    key = (l["id"], round(l["coordinates"]["x"]))
    if key in seen_ids or l["id"] in ("riinos-lighthouse", "valley", "narak", "celebrant" if not l.get("shadesmar") else ""):
        continue
    seen_ids.add(key)
    gx, gy = P(l["coordinates"]["x"], l["coordinates"]["y"])
    lat, lng = az_geo(l["coordinates"]["x"], l["coordinates"]["y"])
    waypoints.append({"id": l["id"], "name": title(l["id"]), "realm": "shadesmar" if l.get("shadesmar") else "physical",
                      "kind": kind(l), "x": round(gx, 1), "z": round(gy, 1),
                      "lat": round(math.degrees(lat), 2), "lng": round(math.degrees(lng), 2)})
gx, gy = P(768, 364)
waypoints.append({"id": "narak", "name": "Narak", "realm": "physical", "kind": "city",
                  "x": round(gx, 1), "z": round(gy, 1), "lat": 0, "lng": 0})

river_lines = []
for pts in rivers:
    river_lines.append([[round(p[0] % W, 1), round(p[1], 1), round(width_px(p[2]), 2)] for p in pts[::2] + [pts[-1]]])

json.dump({
    "seed": SEED, "width": W, "height": H,
    "projection": {"kind": "equidistant_cylindrical", "standard_parallel_deg": round(math.degrees(LAT0), 2),
                   "x": "longitude, wraps (column W-1 touches column 0)",
                   "z": "latitude, north at 0",
                   "poles": "rows within ~13 deg of a pole are ice sheet; leaving the top or bottom edge at x re-enters the same edge at x + W/2",
                   "atlas_units_per_pixel_at_centre": round(1 / UNIT, 4)},
    "rivers_png": "0 = none, 60/120/180/240 = width class 1-4 (map pixels wide ~1, 2, 3, 4+)",
    "biomes": {"#%02x%02x%02x" % b[1]: b[0] for b in BIOMES},
    "shadesmar_biomes": {"#%02x%02x%02x" % b[1]: b[0] for b in SH_BIOMES},
    "waypoints": waypoints,
    "rivers": river_lines,
    "river_network": {
        "_comment": "Each river from its source to where it ends: points [x, z, width in blocks], x unwrapped along "
                    "the river (add or take the map width to compare across the seam); into = the river it joins "
                    "(its last point lies on that river's line), -1 for the sea, a lake or the polar ice.",
        "rivers": [{"into": j, "points": [[round(p[0], 2), round(p[1], 2), round(width_blocks(p[2]), 1)] for p in pts]}
                   for pts, j in zip(rivers, river_into)],
        "cities": [c[0] for c in river_cities],
    },
}, open(f"{OUT}/roshar_globe.json", "w"), separators=(",", ":"))
print("globe", W, H, "unit", round(UNIT, 3), "rivers", len(rivers), "sources", len(sources),
      "points", sum(len(r) for r in rivers), "joined", sum(j >= 0 for j in river_into), "city rivers", len(river_cities))

# ================================================================== renders (no labels: the viewer draws them)
gy_, gx_ = np.gradient(nd.gaussian_filter(hgt, 1.2, mode="wrap"))
shade = np.clip(0.5 + (-gx_ - gy_) * 55, 0, 1).astype(f32)
del gx_, gy_
grain = (fbm(240, SEED + 30, 3) * 5 + fbm(12, SEED + 31, 4) * 7).astype(f32)

def save_jpeg(col, name, w=2560):
    img = Image.fromarray(np.clip(col, 0, 255).astype(np.uint8))
    img.resize((w, int(round(H * w / W))), Image.LANCZOS).save(f"{OUT}/{name}", quality=86)

# ---- physical parchment
parch = np.array([226, 208, 168], f32)
col = pal[biome].astype(f32)
col = col * 0.55 + col.mean(2, keepdims=True) * 0.45
col = col * 0.5 + parch * 0.5
col *= (0.7 + 0.6 * shade[..., None])
wcol = np.array([168, 182, 178], f32)
deep = np.clip(sea_d / (120 * UNIT), 0, 1)[..., None]
wimg = wcol * (1 - deep * 0.2)
rip = (np.mod(sea_d, 11) < 1.1) & (sea_d < 60) & (sea_d > 3)
wimg[rip] *= 0.86
col = np.where(~land[..., None], wimg, col)
pack = (biome == BID["pack_ice"]) | (biome == BID["polar_ice_sheet"])
col[pack] = col[pack] * 0.25 + np.array([228, 232, 230], f32) * 0.75
col[lake] = np.array([150, 176, 178], f32)
edge = land ^ nd.binary_erosion(land, iterations=2)
col[edge] = np.array([92, 70, 48], f32)
ledge = lake ^ nd.binary_erosion(lake, iterations=1)
col[ledge] = np.array([92, 80, 66], f32)
bb = biome.astype(np.int16)
bord = land & ~lake & ((bb != np.roll(bb, 1, 0)) | (bb != np.roll(bb, 1, 1)))
dash = np.mod(xx + yy, 9) < 5
col[bord & dash] *= 0.82
# Shattered Plains chasms: seeded log-polar Voronoi, measured in true (globe) distances
th = np.arctan2((yy - spy) / sky, (xx - spx) / skx)
pr = np.random.default_rng(SEED + 99)
N = int(pr.integers(5, 9)); sector = 2 * np.pi / N
phi = np.mod(th + pr.random() * sector, sector)
pts = []
for k in range(-1, 2):
    for ring in np.arange(0.4, 5.5, 0.34):
        for t in np.linspace(0.08, 0.92, 4):
            pts.append(((t + k + pr.normal(0, 0.09)) * 1.35, ring + pr.normal(0, 0.08)))
inside = plains & (plains_r < srad * 0.98)
iy, ix = np.nonzero(inside)
rr = plains_r[iy, ix] * UNIT * 1.6
dd, _ = cKDTree(np.array(pts)).query(np.stack([phi[iy, ix] / sector * 1.35, np.log1p(rr / 6.0)], 1), k=2)
gap = dd[:, 1] - dd[:, 0]
pphi = phi[iy, ix]
crack = ((gap < 0.035 + 0.02 * plains_r[iy, ix] / srad[iy, ix]) |
         (pphi < 0.036 * sector) | (pphi > sector * 0.964)) & (rr > 8)
chasm = np.zeros((H, W), bool); chasm[iy[crack], ix[crack]] = True
chasm = nd.binary_dilation(chasm)
col[chasm] = np.array([70, 52, 40], f32)
del th, phi
# rivers, as wide as they are (at least a thin line), drawn at twice the size and averaged so they stay smooth
rmask = Image.new("L", (W * 2, H * 2), 0)
rdm = ImageDraw.Draw(rmask)
for pts in rivers:
    for shift in (0, -W, W):
        for a, b in zip(pts, pts[1:]):
            rdm.line([((a[0] + shift) * 2, a[1] * 2), ((b[0] + shift) * 2, b[1] * 2)], fill=255,
                     width=max(3, int(round(width_blocks(b[2]) / 64 * 2 * 1.6))))
rmask = np.asarray(rmask.resize((W, H), Image.BOX), f32)[..., None] / 255 * land[..., None]
col = col * (1 - rmask) + np.array([72, 112, 136], f32) * rmask
del rmask
col += grain[..., None]
save_jpeg(col, "roshar_parchment.jpg")
del col, wimg

# ---- Shadesmar: obsidian under a black sky, oceans of beads that glitter
scol = spal[sh].astype(f32)
beads = land & ~causeway & ~lake & (sh != SID["obsidian_isle"])
glint = noise(1400, SEED + 90)
spark = beads & (glint > 0.82)
scol[beads] *= (0.55 + 0.25 * fbm(160, SEED + 91, 3)[beads, None] * 0.3 + 0.2)
scol[spark] = scol[spark] * 0.4 + np.array([230, 226, 255], f32) * 0.6 * ((glint[spark, None] - 0.82) / 0.18 + 0.4)
obs = ~beads
oshade = np.clip(0.5 + (fbm(90, SEED + 92, 5) * 0.18) + (np.abs(fbm(40, SEED + 93, 4)) < 0.08) * 0.25, 0.2, 1.2)
scol[obs] *= (0.6 + 0.6 * oshade[obs, None])
shoreline = land ^ nd.binary_erosion(land, iterations=2)
scol[shoreline] = np.array([170, 160, 210], f32)
# candle-lights where people live in the Physical Realm
glow = np.zeros((H, W), f32)
for wp in waypoints:
    if wp["realm"] == "physical" and wp["kind"] in ("city", "major"):
        r = np.random.default_rng(int(wp["x"] * 7 + wp["z"]))
        for _ in range(60 if wp["kind"] == "major" else 26):
            a = r.random() * 2 * math.pi; d = abs(r.normal(0, 9 if wp["kind"] == "major" else 4)) * UNIT
            qx = int(wp["x"] + math.cos(a) * d) % W; qy = int(np.clip(wp["z"] + math.sin(a) * d, 0, H - 1))
            glow[qy, qx] += 1
glow = nd.gaussian_filter(glow, 1.6, mode="wrap") * 9
scol += np.clip(glow, 0, 1.4)[..., None] * np.array([255, 190, 110], f32)
vig = (np.abs(LAT) / (math.pi / 2)) ** 3
scol *= (1 - 0.6 * vig)[..., None]
scol += grain[..., None] * 0.4
save_jpeg(scol, "shadesmar_render.jpg")
del scol

# ---- river overlays for the viewer (transparent, crisp at viewer size)
VW = 2560; VH = int(round(H * VW / W)); s = VW / W
for name, rgb in (("rivers_physical.png", (58, 96, 120, 255)), ("rivers_shadesmar.png", (96, 90, 108, 255))):
    im = Image.new("RGBA", (VW * 2, VH * 2), (0, 0, 0, 0))
    d2 = ImageDraw.Draw(im)
    for pts in rivers:
        for shift in (0, -W, W):
            for a, b in zip(pts, pts[1:]):
                w = width_px(b[2]) * s * 2 * (1.0 if "physical" in name else 2.2)
                d2.line([((a[0] + shift) * s * 2, a[1] * s * 2), ((b[0] + shift) * s * 2, b[1] * s * 2)],
                        fill=rgb, width=max(1, int(round(w))))
    im.resize((VW, VH), Image.LANCZOS).save(f"{OUT}/{name}")
Image.fromarray(pal[biome]).resize((VW, VH), Image.NEAREST).save(f"{OUT}/view_biomes.png")
Image.fromarray(spal[sh]).resize((VW, VH), Image.NEAREST).save(f"{OUT}/view_shadesmar_biomes.png")
print("done")
