"""Shadesmar as a cartogram of attention.

The Cognitive Realm is shaped by minds: where few people live or travel, it compresses. This script
builds an attention field over the physical globe (cities, coasts, rivers, wilds, open sea, poles),
runs a Gastner-Newman diffusion cartogram on the cylinder (x wraps), then scales the result so
crowded country is close to 1:1 and everything emptier shrinks.

The tables are made on a cylinder, but in the mod Shadesmar does not wrap (Aaron 2026-12-19): it is cut at its own
map x 0, which lands in Roshar's far ocean, and world/ShadesmarMap holds Shadesmar x at the cut instead of wrapping it
(the inverse table's x is read clamped; the forward table's answers near the cut are compared round the circle).

    python3 shadesmar_warp.py <globe_dir> <out_dir>

Reads from globe_dir (roshar_globe_gen.py output): roshar_biomes.png, shadesmar_biomes.png,
shadesmar_render.jpg, rivers_shadesmar.png, view_shadesmar_biomes.png, roshar_globe.json.
Writes: shadesmar_biomes_warped.png (mod), shadesmar_warp.bin + shadesmar_warp.json (lookup tables),
viewer images and data, and an attention/compression map.
"""
import sys, json, math, struct
import numpy as np
from PIL import Image
from scipy import ndimage as nd
from scipy.interpolate import griddata

GD, OUT = sys.argv[1], sys.argv[2]
meta = json.load(open(f"{GD}/roshar_globe.json"))
W, H = meta["width"], meta["height"]
legend = {k.lower(): v for k, v in meta["biomes"].items()}

# ------------------------------------------------------------------ attention field (coarse grid)
CW, CH = 512, int(round(512 * H / W))           # 512 x 292: one cell = 8 globe pixels
CELL = W / CW
bio = np.asarray(Image.open(f"{GD}/roshar_biomes.png").convert("RGB").resize((CW, CH), Image.NEAREST))
names = np.empty((CH, CW), object)
hexes = (bio[..., 0].astype(np.int32) << 16) | (bio[..., 1].astype(np.int32) << 8) | bio[..., 2]
lut = {int(k[1:], 16): v for k, v in legend.items()}
names = np.vectorize(lambda c: lut.get(int(c), "ocean"))(hexes)

BASE = {"ocean": 0.04, "shallow_sea": 0.35, "purelake": 0.9, "pack_ice": 0.012, "polar_ice_sheet": 0.008,
        "storm_barrens": 0.12, "unclaimed_hills": 0.22, "frostlands": 0.22, "natanatan": 0.25,
        "aimia": 0.15, "uncharted_isles": 0.08, "emul_rocklands": 0.35, "hexi_highlands": 0.4,
        "misted_mountains": 0.15, "horneater_peaks": 0.25, "urithiru_peaks": 0.3, "thaylen_peaks": 0.3,
        "northern_highlands": 0.35, "herdaz_crags": 0.4, "shattered_plains": 0.6}
A = np.vectorize(lambda n: BASE.get(n, 0.55))(names).astype(np.float64)

# shipping lanes keep the near ocean from vanishing: sea within ~60 cells of Roshar's coast
land = ~np.isin(names, ["ocean", "shallow_sea", "pack_ice", "polar_ice_sheet"])
pad = 128
t3 = np.concatenate([land[:, -pad:], land, land[:, :pad]], 1)
dsea = nd.distance_transform_edt(~t3)[:, pad:pad + CW]
sea = ~land
A[sea] = np.maximum(A[sea], 0.35 * np.exp(-dsea[sea] / 14))

# people: every city and region adds attention
CAPITALS = {"Kholinar", "Azimir", "Thaylen City", "Kharbranth", "Vedenar", "Urithiru", "Narak",
            "Panatham", "Rall Elorim", "Kurth", "Revolar", "Sesemalex Dar"}
yy, xx = np.mgrid[0:CH, 0:CW].astype(np.float64)
def bump(cx, cy, amp, sig):
    dx = np.abs(xx - cx); dx = np.minimum(dx, CW - dx)
    return amp * np.exp(-(dx ** 2 + (yy - cy) ** 2) / (2 * sig ** 2))
for name, realm, kind, x, z, *_ in [(w["name"], w["realm"], w["kind"], w["x"], w["z"]) for w in meta["waypoints"]]:
    if realm != "physical" or kind == "sea":
        continue
    cx, cy = x / CELL, z / CELL
    if name in CAPITALS:
        A += bump(cx, cy, 2.6, 5.5)
    elif kind == "city":
        A += bump(cx, cy, 1.0, 3.5)
    else:
        A += bump(cx, cy, 0.25, 12)
# rivers draw people along them
riv = np.asarray(Image.open(f"{GD}/roshar_rivers.png").resize((CW, CH), Image.BILINEAR), np.float64) / 240
A += nd.gaussian_filter(riv, 1.5) * 1.2
A = nd.gaussian_filter(A, (2.0, 2.0), mode=("nearest", "wrap"))
A = np.clip(A, 0.01, None)
np.save(f"{OUT}/attention.npy", A)

# ------------------------------------------------------------------ diffusion cartogram on the cylinder
PADY = 110                                   # rows of average density above and below (y isn't periodic)
mean = A.mean()
R = np.full((CH + 2 * PADY, CW), mean)
R[PADY:PADY + CH] = A
NY, NX = R.shape
ky = 2 * np.pi * np.fft.fftfreq(NY)[:, None]
kx = 2 * np.pi * np.fft.fftfreq(NX)[None, :]
K2 = kx ** 2 + ky ** 2
Rk = np.fft.fft2(R)

def velocity_field(t):
    e = np.exp(-K2 * t)
    rho = np.real(np.fft.ifft2(Rk * e))
    gx = np.real(np.fft.ifft2(1j * kx * Rk * e))
    gy = np.real(np.fft.ifft2(1j * ky * Rk * e))
    return -gx / rho, -gy / rho

def sample(f, px_, py_):
    return nd.map_coordinates(f, [py_, px_], order=1, mode="grid-wrap")

# points: every node of the coarse physical grid (cell centres), in padded coords
gy0, gx0 = np.mgrid[0:CH, 0:CW].astype(np.float64)
px_, py_ = gx0.ravel().copy(), gy0.ravel() + PADY
t = 0.0
dt = 0.02
TMAX = 6.0 / K2[K2 > 0].min()                # long enough for the density to flatten out
steps = 0
while t < TMAX and steps < 4000:
    vx1, vy1 = velocity_field(t)
    vmax = max(np.abs(vx1).max(), np.abs(vy1).max(), 1e-9)
    dt = min(0.45 / vmax, max(dt * 1.25, 0.02), TMAX - t + 1e-9)
    a1x, a1y = sample(vx1, px_, py_), sample(vy1, px_, py_)
    vx2, vy2 = velocity_field(t + dt)
    mx, my = px_ + a1x * dt, py_ + a1y * dt
    a2x, a2y = sample(vx2, mx, my), sample(vy2, mx, my)
    px_ += 0.5 * (a1x + a2x) * dt
    py_ += 0.5 * (a1y + a2y) * dt
    t += dt; steps += 1
print("cartogram steps", steps, "t", round(t, 1))
FX = px_.reshape(CH, CW)                     # cartogram x of each physical cell (unwrapped)
FY = py_.reshape(CH, CW) - PADY

# local area scale of the cartogram ~ A / mean; scale everything so busy country is ~1:1
ref = np.percentile(A[land], 98.5)
f = math.sqrt(mean / ref)
print("attention mean", round(mean, 3), "ref", round(ref, 3), "linear scale", round(f, 3))
WS, HS = int(round(W * f)), int(round(H * f))
# forward map in globe pixels: physical (x, z) -> Shadesmar (x, z)
SX = np.mod(FX * CELL * f, WS)
SY = FY * CELL * f
# straighten the poles: per column, the first and last physical rows map to the map's top and bottom
span = (SY[-1] - SY[0]).mean()
SY = (SY - SY[0][None]) / (SY[-1] - SY[0])[None] * span
HS = int(math.ceil(span)) + 1
print("Shadesmar", WS, "x", HS, "globe px vs physical", W, "x", H)

# ------------------------------------------------------------------ inverse map (Shadesmar -> physical)
IW, IH = 640, int(round(640 * HS / WS))      # coarse inverse grid, upsampled later
# unwrapped x for the triangulation: a cell at the map edge can drift just past the seam, and wrapping it would
# pair it with cells from the far side of the world
SXu = FX * CELL * f
pts = np.stack([SXu.ravel(), SY.ravel()], 1)
src = np.stack([(gx0.ravel() + 0.5) * CELL, (gy0.ravel() + 0.5) * CELL], 1)
P3 = np.concatenate([pts, pts + [WS, 0], pts - [WS, 0]])
S3 = np.concatenate([src, src + [W, 0], src - [W, 0]])
qy, qx = np.mgrid[0:IH, 0:IW]
q = np.stack([(qx.ravel() + 0.5) * WS / IW, (qy.ravel() + 0.5) * HS / IH], 1)
inv_x = griddata(P3, S3[:, 0], q, method="linear").reshape(IH, IW)
inv_y = griddata(P3, S3[:, 1], q, method="linear").reshape(IH, IW)
bad = ~np.isfinite(inv_x) | ~np.isfinite(inv_y)
if bad.any():
    nx_ = griddata(P3, S3[:, 0], q[bad.ravel()], method="nearest"); ny_ = griddata(P3, S3[:, 1], q[bad.ravel()], method="nearest")
    inv_x[bad], inv_y[bad] = nx_, ny_
inv_x = np.mod(inv_x, W)

def inverse_at(w, h):
    """physical source coords for a w x h raster of Shadesmar."""
    sy, sx = (np.arange(h) + 0.5) / h * IH - 0.5, (np.arange(w) + 0.5) / w * IW - 0.5
    YY, XX = np.meshgrid(sy, sx, indexing="ij")
    # x of the source wraps: interpolate its unwrapped sin/cos to avoid seams
    ang = inv_x / W * 2 * np.pi
    c = nd.map_coordinates(np.cos(ang), [YY, XX], order=1, mode="nearest")
    s = nd.map_coordinates(np.sin(ang), [YY, XX], order=1, mode="nearest")
    X = np.mod(np.arctan2(s, c) / (2 * np.pi) * W, W)
    Y = nd.map_coordinates(inv_y, [YY, XX], order=1, mode="nearest")
    return X, Y

def warp_image(path, w, h, nearest, mode="RGB"):
    im = np.asarray(Image.open(path).convert(mode)).astype(np.float32)
    ih, iw = im.shape[:2]
    X, Y = inverse_at(w, h)
    X = X * iw / W - 0.5; Y = Y * ih / H - 0.5
    ch = [nd.map_coordinates(im[..., k], [Y, X], order=0 if nearest else 1, mode="grid-wrap") for k in range(im.shape[2])]
    return Image.fromarray(np.clip(np.stack(ch, -1), 0, 255).astype(np.uint8), mode)

# ------------------------------------------------------------------ outputs for the mod
warped_bio = warp_image(f"{GD}/shadesmar_biomes.png", WS, HS, True)
warped_bio.save(f"{OUT}/shadesmar_biomes_warped.png")

# lookup tables: forward (physical coarse grid -> Shadesmar px) and inverse (Shadesmar coarse grid -> physical px)
with open(f"{OUT}/shadesmar_warp.bin", "wb") as fh:
    fh.write(b"SMWP")
    fh.write(struct.pack("<6i", CW, CH, IW, IH, WS, HS))
    fh.write(np.stack([SX, SY], -1).astype("<f4").tobytes())
    fh.write(np.stack([inv_x, inv_y], -1).astype("<f4").tobytes())

# area scale per physical cell (how much 1 physical block becomes in Shadesmar), for the legend and the mod
jx = np.gradient(np.unwrap(SX / WS * 2 * np.pi, axis=1) * WS / (2 * np.pi), axis=1) / CELL
jy = np.gradient(SY, axis=0) / CELL
lin = np.sqrt(np.clip(np.abs(jx * jy), 1e-6, None))

def fwd(x, z):
    """physical globe px -> Shadesmar px, bilinear on the forward grid (x unwrapped locally)."""
    gx_, gy_ = x / CELL - 0.5, np.clip(z / CELL - 0.5, 0, CH - 1)
    ang = SX / WS * 2 * np.pi
    c = nd.map_coordinates(np.cos(ang), [[gy_], [gx_]], order=1, mode="grid-wrap")[0]
    s = nd.map_coordinates(np.sin(ang), [[gy_], [gx_]], order=1, mode="grid-wrap")[0]
    sy = nd.map_coordinates(SY, [[gy_], [gx_]], order=1, mode="grid-wrap")[0]
    return float(np.mod(math.atan2(s, c) / (2 * math.pi) * WS, WS)), float(sy)

sm_wp = []
for w in meta["waypoints"]:
    sx, sy = fwd(w["x"], w["z"])
    sm_wp.append({**w, "sx": round(sx, 1), "sz": round(sy, 1)})

def zone_scale(name):
    zs = [lin[int(w["z"] / CELL), int(w["x"] / CELL) % CW] for w in meta["waypoints"] if w["name"] == name]
    return round(float(zs[0]), 2) if zs else None

summary = {n: zone_scale(n) for n in ["Kholinar", "Thaylen City", "Azimir", "Kharbranth", "Alethkar", "Unclaimed Hills",
                                      "Frostlands", "Shattered Plains", "Shinovar", "Southern Depths", "Ocean of Origins"]}
far_x = int(((CW // 2) + CW // 2) % CW)
summary["far side of the ocean"] = round(float(lin[CH // 2, 0]), 3)
summary["poles"] = round(float(lin[2, CW // 3]), 3)
print(json.dumps(summary, indent=1))
json.dump({"physical": [W, H], "shadesmar": [WS, HS], "linear_scale_overall": round(f, 4),
           "circumference_ratio": round(WS / W, 4),
           "forward_grid": [CW, CH], "inverse_grid": [IW, IH],
           "bin_layout": "magic 'SMWP', 6 x int32 (CW, CH, IW, IH, WS, HS), then forward float32[CH][CW][2] = Shadesmar (x, z) px of each physical cell centre (cell = W/CW px), then inverse float32[IH][IW][2] = physical (x, z) px of each Shadesmar cell centre (cell = WS/IW px). x wraps in both.",
           "local_scale_at": summary,
           "waypoints": [{"id": w["id"], "name": w["name"], "realm": w["realm"], "physical": [w["x"], w["z"]], "shadesmar": [w["sx"], w["sz"]]} for w in sm_wp]},
          open(f"{OUT}/shadesmar_warp.json", "w"), indent=1)

# ------------------------------------------------------------------ viewer layers
VW = 2560
VSW = 2048; VSH = int(round(VSW * HS / WS))
warp_image(f"{GD}/shadesmar_render.jpg", VSW, VSH, False).save(f"{OUT}/view_sm_render.jpg", quality=86)
warp_image(f"{GD}/view_shadesmar_biomes.png", VSW, VSH, True).save(f"{OUT}/view_sm_biomes.png")
warp_image(f"{GD}/rivers_shadesmar.png", VSW, VSH, False, "RGBA").save(f"{OUT}/view_sm_rivers.png")
# compression shading for the viewer: per Shadesmar pixel, how much physical ground it stands for
Xs, Ys = inverse_at(VSW, VSH)
L = nd.map_coordinates(lin, [Ys / CELL - 0.5, Xs / CELL - 0.5], order=1, mode="grid-wrap")
lvl = np.clip(np.log2(1 / np.clip(L, 1e-3, None)) / 5, 0, 1)            # 0 = 1:1, 1 = 32x compressed
rgba = np.zeros((VSH, VSW, 4), np.uint8)
rgba[..., 0], rgba[..., 1], rgba[..., 2] = 255, 200, 120
rgba[..., 3] = (lvl * 150).astype(np.uint8)
Image.fromarray(rgba, "RGBA").save(f"{OUT}/view_sm_compress.png")
# inverse/forward tables for the viewer, small enough to ship as JSON
fx_s = SX[::4, ::4] / WS; fy_s = SY[::4, ::4] / HS
ix_s = inv_x[::5, ::5] / W; iy_s = inv_y[::5, ::5] / H
json.dump({"WS": WS, "HS": HS, "VSW": VSW, "VSH": VSH,
           "fwd": {"w": fx_s.shape[1], "h": fx_s.shape[0], "x": np.round(fx_s, 4).ravel().tolist(), "y": np.round(fy_s, 4).ravel().tolist()},
           "inv": {"w": ix_s.shape[1], "h": ix_s.shape[0], "x": np.round(ix_s, 4).ravel().tolist(), "y": np.round(iy_s, 4).ravel().tolist()},
           "wp": [[w["name"], w["kind"][0], round(w["sx"] * VSW / WS, 1), round(w["sz"] * VSH / HS, 1)] for w in sm_wp if w["realm"] == "shadesmar" or w["kind"] in ("major",)],
           "scale": summary},
          open(f"{OUT}/sm_view.json", "w"), separators=(",", ":"))
print("done")
