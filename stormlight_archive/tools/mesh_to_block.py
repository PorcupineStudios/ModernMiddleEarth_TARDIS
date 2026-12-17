"""Adapt a free 3D model into a Minecraft block model: voxelize it, colour each voxel from the model's texture,
recolour to a Rosharan ramp, and merge the voxels into as few boxes as it takes.

    python3 mesh_to_block.py model.obj out_dir name [--texture tex.png] [--box 2 0 2 14 10 14] [--voxel 1]
                             [--ramp 40,30,20 120,90,60 200,170,120] [--colours 6] [--rot-x 0] [--rot-y 0]

Used by export_mod_data.py (table MESH_BLOCKS) for the models kept in third_party/models/; run alone to try a model
out (it also writes <name>_preview.png, an isometric view). OBJ and glTF load directly; convert FBX first with
`assimp export in.fbx out.obj` (keep the texture beside it). Needs numpy, Pillow and trimesh.

The block model's elements are axis-aligned boxes in 0-16 pixel units, each face mapped to one cell of a small
palette texture (4x4 cells of 4x4 pixels), so the model renders like any baked block model (shader packs, Sodium).
"""
import argparse, json, os
import numpy as np
from PIL import Image


def load_mesh(path, rot_x=0.0, rot_y=0.0):
    import trimesh
    m = trimesh.load(path, force="mesh", process=False)
    if rot_x:
        m.apply_transform(trimesh.transformations.rotation_matrix(np.radians(rot_x), [1, 0, 0]))
    if rot_y:
        m.apply_transform(trimesh.transformations.rotation_matrix(np.radians(rot_y), [0, 1, 0]))
    return m


def fit(mesh, box):
    """Scale uniformly (keeping proportions) and move the mesh into box = (x0, y0, z0, x1, y1, z1) in pixels: centred in
    x and z, standing on y0."""
    lo, hi = mesh.bounds
    size = hi - lo
    room = np.array(box[3:]) - np.array(box[:3])
    s = float(np.min(room / np.maximum(size, 1e-9)))
    m = mesh.copy()
    m.apply_translation(-lo)
    m.apply_scale(s)
    lo2, hi2 = m.bounds
    off = np.array([box[0] + (room[0] - (hi2 - lo2)[0]) / 2, box[1], box[2] + (room[2] - (hi2 - lo2)[2]) / 2])
    m.apply_translation(off)
    return m


def surface_colour(mesh, pts, texture=None):
    """The colour of the surface nearest each point: texture at the interpolated UV, else face or vertex colours."""
    import trimesh
    closest, _, fid = trimesh.proximity.closest_point(mesh, pts)
    uv = getattr(mesh.visual, "uv", None)
    img = None
    if texture is not None:
        img = np.asarray(Image.open(texture).convert("RGB"))
    elif uv is not None and getattr(getattr(mesh.visual, "material", None), "image", None) is not None:
        img = np.asarray(mesh.visual.material.image.convert("RGB"))
    if img is not None and uv is not None:
        bary = trimesh.triangles.points_to_barycentric(mesh.triangles[fid], closest)
        tuv = (bary[:, :, None] * uv[mesh.faces[fid]]).sum(1) % 1.0
        h, w = img.shape[:2]
        x = np.clip((tuv[:, 0] * w).astype(int), 0, w - 1)
        y = np.clip(((1 - tuv[:, 1]) * h).astype(int), 0, h - 1)
        return img[y, x].astype(float)
    try:
        return np.asarray(mesh.visual.face_colors)[fid, :3].astype(float)
    except Exception:
        return np.full((len(pts), 3), 160.0)


def voxelize(mesh, voxel):
    """Filled voxels at `voxel` pixels each, on the 0-16 grid: a boolean grid and the voxel centres."""
    n = int(round(16 / voxel))
    vg = mesh.voxelized(pitch=voxel).fill()
    grid = np.zeros((n, n, n), bool)
    pts = vg.points
    idx = np.floor(pts / voxel).astype(int)
    keep = np.all((idx >= 0) & (idx < n), axis=1)
    idx = idx[keep]
    grid[idx[:, 0], idx[:, 1], idx[:, 2]] = True
    return grid


def ramp_colours(rgb, ramp, contrast=1.0):
    """Gradient-map colours onto a (shadow, middle, light) ramp by their luminance, stretched to its 3rd-97th
    percentile (same idea as export_mod_data.py's texture recolour)."""
    lum = rgb @ np.array([0.299, 0.587, 0.114])
    lo, hi = np.percentile(lum, 3), np.percentile(lum, 97)
    t = np.clip((lum - lo) / max(hi - lo, 1e-6), 0, 1)
    t = np.clip(0.5 + (t - 0.5) * contrast, 0, 1)
    r = np.array(ramp, float)
    a = np.where(t[:, None] < 0.5, r[0] + (r[1] - r[0]) * (t[:, None] * 2), r[1] + (r[2] - r[1]) * (t[:, None] * 2 - 1))
    return a


def quantize(rgb, k, seed=0):
    """k-means in RGB: (labels, centres). Few colours keep the box count down."""
    rng = np.random.default_rng(seed)
    k = min(k, len(np.unique(rgb.round(), axis=0)))
    c = rgb[rng.choice(len(rgb), k, replace=False)].copy()
    for _ in range(25):
        lab = np.argmin(((rgb[:, None] - c[None]) ** 2).sum(-1), 1)
        for j in range(k):
            if np.any(lab == j):
                c[j] = rgb[lab == j].mean(0)
    order = np.argsort(c @ np.array([0.299, 0.587, 0.114]))       # dark to light, so cells read as a ramp
    remap = np.empty(k, int); remap[order] = np.arange(k)
    return remap[lab], c[order]


def greedy_boxes(labels):
    """Merge a labelled voxel grid (-1 empty) into boxes of one label: grow along x, then y, then z."""
    n = labels.shape[0]
    done = labels < 0
    boxes = []
    for z in range(n):
        for y in range(n):
            for x in range(n):
                if done[x, y, z]:
                    continue
                L = labels[x, y, z]
                x1 = x
                while x1 + 1 < n and not done[x1 + 1, y, z] and labels[x1 + 1, y, z] == L:
                    x1 += 1
                y1 = y
                while y1 + 1 < n and np.all(~done[x:x1 + 1, y1 + 1, z]) and np.all(labels[x:x1 + 1, y1 + 1, z] == L):
                    y1 += 1
                z1 = z
                while z1 + 1 < n and np.all(~done[x:x1 + 1, y:y1 + 1, z1 + 1]) and np.all(labels[x:x1 + 1, y:y1 + 1, z1 + 1] == L):
                    z1 += 1
                done[x:x1 + 1, y:y1 + 1, z:z1 + 1] = True
                boxes.append(((x, y, z), (x1 + 1, y1 + 1, z1 + 1), int(L)))
    return boxes


def palette_png(colours, seed=0):
    """16x16 texture: one 4x4 cell per colour, with a little grain so flat faces don't look plastic."""
    rng = np.random.default_rng(seed)
    img = np.zeros((16, 16, 4), np.uint8)
    for i, c in enumerate(colours[:16]):
        cy, cx = divmod(i, 4)
        cell = np.clip(np.array(c)[None, None] * (1 + rng.normal(0, 0.035, (4, 4, 1))), 0, 255)
        img[cy * 4:cy * 4 + 4, cx * 4:cx * 4 + 4, :3] = cell
        img[cy * 4:cy * 4 + 4, cx * 4:cx * 4 + 4, 3] = 255
    return Image.fromarray(img, "RGBA")


FACES = {"north": (2, 0), "south": (2, 1), "west": (0, 0), "east": (0, 1), "down": (1, 0), "up": (1, 1)}


def block_model(boxes, voxel, texture, interior=None):
    """Model JSON: one element per box, every face drawn from its colour's palette cell; faces on the block's edge
    cull against neighbours; faces buried against other boxes are left out."""
    elements = []
    for (a, b, lab) in boxes:
        fr = [v * voxel for v in a]; to = [v * voxel for v in b]
        cy, cx = divmod(lab, 4)
        uv = [cx * 4 + 1, cy * 4 + 1, cx * 4 + 3, cy * 4 + 3]
        faces = {}
        for name, (axis, side) in FACES.items():
            if interior is not None and interior(a, b, axis, side):
                continue
            f = {"uv": uv, "texture": "#palette"}
            edge = to[axis] if side else fr[axis]
            if (side and edge >= 16) or (not side and edge <= 0):
                f["cullface"] = name
            faces[name] = f
        if faces:
            elements.append({"from": fr, "to": to, "faces": faces})
    return {"ambientocclusion": True, "textures": {"palette": texture, "particle": texture}, "elements": elements}


def buried(grid):
    """A face is buried when every voxel just beyond it is filled."""
    n = grid.shape[0]
    def test(a, b, axis, side):
        sl = [slice(a[i], b[i]) for i in range(3)]
        k = b[axis] if side else a[axis] - 1
        if k < 0 or k >= n:
            return False
        sl[axis] = slice(k, k + 1)
        return bool(np.all(grid[tuple(sl)]))
    return test


def preview(boxes, colours, voxel, path, scale=12):
    """An isometric picture of the voxels (painter's order), to look at a conversion without starting the game."""
    n = int(round(16 / voxel))
    W = H = int(scale * n * 2.2)
    img = Image.new("RGB", (W, H), (40, 44, 52))
    from PIL import ImageDraw
    d = ImageDraw.Draw(img)
    vox = []
    for (a, b, lab) in boxes:
        for x in range(a[0], b[0]):
            for y in range(a[1], b[1]):
                for z in range(a[2], b[2]):
                    vox.append((x, y, z, lab))
    vox.sort(key=lambda v: (v[0] + v[2], v[1]))
    s = scale
    ox, oy = W / 2, H / 2 + n * s * 0.25
    def P(x, y, z):
        return (ox + (x - z) * s * 0.87, oy + (x + z) * s * 0.5 - y * s)
    for x, y, z, lab in vox:
        c = np.array(colours[lab])
        top = [P(x, y + 1, z), P(x + 1, y + 1, z), P(x + 1, y + 1, z + 1), P(x, y + 1, z + 1)]
        left = [P(x, y, z + 1), P(x + 1, y, z + 1), P(x + 1, y + 1, z + 1), P(x, y + 1, z + 1)]
        right = [P(x + 1, y, z), P(x + 1, y, z + 1), P(x + 1, y + 1, z + 1), P(x + 1, y + 1, z)]
        d.polygon(top, fill=tuple(int(v) for v in c))
        d.polygon(left, fill=tuple(int(v) for v in c * 0.75))
        d.polygon(right, fill=tuple(int(v) for v in c * 0.6))
    img.save(path)


def convert(src, box=(0, 0, 0, 16, 16, 16), voxel=1, texture=None, ramp=None, contrast=1.0, colours=6, rot_x=0.0,
            rot_y=0.0, tint=None, seed=0):
    """Returns (boxes, colours, grid). ramp: (shadow, middle, light) to recolour onto; tint: multiply instead."""
    mesh = fit(load_mesh(src, rot_x, rot_y), box)
    grid = voxelize(mesh, voxel)
    idx = np.argwhere(grid)
    centres = (idx + 0.5) * voxel
    rgb = surface_colour(mesh, centres, texture)
    rgb = rgb * (0.88 + 0.24 * (idx[:, 1:2] / max(idx[:, 1].max(), 1)))     # lighter on top, as if lit from above
    if ramp is not None:
        rgb = ramp_colours(rgb, ramp, contrast)
    elif tint is not None:
        rgb = rgb * np.array(tint) / 255.0
    lab, cols = quantize(rgb, colours, seed)
    labels = np.full(grid.shape, -1, int)
    labels[idx[:, 0], idx[:, 1], idx[:, 2]] = lab
    return greedy_boxes(labels), [tuple(int(v) for v in c) for c in cols], grid


def write_block(out_models, out_textures, name, ns, boxes, cols, grid, voxel, seed=0):
    os.makedirs(out_models, exist_ok=True); os.makedirs(out_textures, exist_ok=True)
    palette_png(cols, seed).save(os.path.join(out_textures, f"{name}.png"))
    m = block_model(boxes, voxel, f"{ns}:block/{name}", buried(grid))
    with open(os.path.join(out_models, f"{name}.json"), "w") as f:
        json.dump(m, f, indent=1)
        f.write("\n")
    return len(m["elements"])


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("src"); ap.add_argument("out"); ap.add_argument("name")
    ap.add_argument("--texture"); ap.add_argument("--box", type=float, nargs=6, default=[0, 0, 0, 16, 16, 16])
    ap.add_argument("--voxel", type=float, default=1); ap.add_argument("--colours", type=int, default=6)
    ap.add_argument("--ramp", nargs=3); ap.add_argument("--contrast", type=float, default=1.0)
    ap.add_argument("--rot-x", type=float, default=0); ap.add_argument("--rot-y", type=float, default=0)
    a = ap.parse_args()
    ramp = [tuple(int(v) for v in r.split(",")) for r in a.ramp] if a.ramp else None
    boxes, cols, grid = convert(a.src, a.box, a.voxel, a.texture, ramp, a.contrast, a.colours, a.rot_x, a.rot_y)
    n = write_block(a.out, a.out, a.name, "example", boxes, cols, grid, a.voxel)
    preview(boxes, cols, a.voxel, os.path.join(a.out, f"{a.name}_preview.png"))
    print(f"{a.name}: {n} elements, {len(cols)} colours")
