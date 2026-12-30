"""Remakes the OIIA cat's tabby texture at twice the size (2048) with real fur: its colours and its tabby pattern kept
from the photo, but fresh fur over all of it - fine strands laid along the way its fur grows (from its nose back over
its head, along its back to its tail, down its legs and flanks, out along its tail), drawn by smearing noise along that
flow (line integral convolution); where the photo was smeared, its smears put away; its face kept as the photo has
it, its eyes and nose untouched; its stripes a little crisper.

Its fur shaded too: darker where it's tucked away (under its body, between its legs, in its ears: its ambient
occlusion, baked by bake_ao.py), the insides of its ears pink.

Run from the repository root (after rig.py, whose model it reads):
    python3 tools/models/oiia_cat/retexture.py SOURCE.png AO.npy   (the tabby texture it's made from - upscale.py's 2048 copy
    of the 1024 one; bake_ao.py's)"""
import json, struct, sys
import numpy as np, cv2

SRC = sys.argv[1]
AO = np.load(sys.argv[2]) if len(sys.argv) > 2 else None
OUT = "src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png"
GLB = "src/main/resources/assets/skyblocks/models/complex/oiia_cat_rigged.glb"
MASKS = "src/main/resources/assets/skyblocks/textures/entity/oiia_cat_coat_masks.png"
S = 2048
rng = np.random.RandomState(7)

# ---- the model: its mesh and its bones' weights ----
b = open(GLB, "rb").read()
jl = struct.unpack("<I", b[12:16])[0]
gj = json.loads(b[20:20 + jl])
BIN = b[20 + jl + 8:]


def acc(i):
    a = gj["accessors"][i]
    bv = gj["bufferViews"][a["bufferView"]]
    n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3, "VEC4": 4}[a["type"]]
    dt = {5126: np.float32, 5125: np.uint32, 5123: np.uint16}[a["componentType"]]
    arr = np.frombuffer(BIN, dtype=dt, count=a["count"] * n, offset=bv.get("byteOffset", 0) + a.get("byteOffset", 0))
    return arr.reshape(-1, n) if n > 1 else arr


pr = gj["meshes"][0]["primitives"][0]
P, Nn, T = acc(pr["attributes"]["POSITION"]), acc(pr["attributes"]["NORMAL"]), acc(pr["attributes"]["TEXCOORD_0"])
J4, W4 = acc(pr["attributes"]["JOINTS_0"]).astype(int), acc(pr["attributes"]["WEIGHTS_0"])
I = acc(pr["indices"]).reshape(-1, 3)
names = [gj["nodes"][k]["name"] for k in gj["skins"][0]["joints"]]
FWD = np.array([-0.48022, 0.0, 0.87715])


def unit(v):
    v = np.asarray(v, float)
    return v / np.linalg.norm(v)


# the way its fur grows, bone by bone
FLOW = {}
for n in names:
    if n in ("head", "jaw", "tongue"):
        FLOW[n] = unit(-FWD + np.array([0, -0.75, 0]))     # (back from its nose, and down the back of its head)
    elif n == "neck":
        FLOW[n] = unit([0, -0.45, -1])
    elif n.startswith("ear"):
        FLOW[n] = unit([0, 1, -0.2])
    elif n in ("body", "spine", "hips"):
        FLOW[n] = unit([0, -0.3, -1])                      # (along its back, a little down its sides)
    elif n.startswith(("leg", "paw", "toe")):
        FLOW[n] = unit([0, -1, 0.12])                      # (down its legs)
    else:
        FLOW[n] = unit([-0.05, -0.36, -0.93])              # (out along its tail)
FB = np.array([FLOW[n] for n in names])
vflow = np.einsum("vk,vkd->vd", W4, FB[J4])
# (and on its flanks, more downward: the further out to the side, the more)
side = np.clip(np.abs(P[:, 0]) / 10.0, 0, 1)[:, None] * (np.array(names)[J4[:, 0]] != "head")[:, None]
vflow = vflow + side * np.array([0, -0.45, 0]) * (vflow[:, 2:3] < -0.3)
headw = np.einsum("vk->v", W4 * np.isin(np.array(names)[J4], ["head", "jaw"]))
earw = np.einsum("vk->v", W4 * np.isin(np.array(names)[J4], ["ear_l", "ear_r"]))
NJ = np.array(names)[J4]
legw = np.einsum("vk->v", W4 * (np.char.startswith(NJ, "leg") | np.char.startswith(NJ, "paw") | np.char.startswith(NJ, "toe")))
tailw = np.einsum("vk->v", W4 * np.char.startswith(np.array(names)[J4], "tail"))
ao = AO if AO is not None and len(AO) == len(P) else np.ones(len(P), np.float32)

# ---- texel by texel: where it is, its normal, its fur's way (in the texture), the face ----
pos = np.zeros((S, S, 3), np.float32); nor = np.zeros((S, S, 3), np.float32); flow = np.zeros((S, S, 2), np.float32)
hw = np.zeros((S, S), np.float32); cov = np.zeros((S, S), np.uint8); aot = np.ones((S, S), np.float32); ew = np.zeros((S, S), np.float32); lw = np.zeros((S, S), np.float32); tw = np.zeros((S, S), np.float32)
for t in I:
    uv = T[t] * S
    x0, y0 = np.floor(uv.min(0)).astype(int); x1, y1 = np.ceil(uv.max(0)).astype(int)
    x0, y0, x1, y1 = max(x0, 0), max(y0, 0), min(x1, S - 1), min(y1, S - 1)
    if x1 < x0 or y1 < y0:
        continue
    a, bb, c = uv
    den = (bb[1] - c[1]) * (a[0] - c[0]) + (c[0] - bb[0]) * (a[1] - c[1])
    if abs(den) < 1e-12:
        continue
    gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
    l0 = ((bb[1] - c[1]) * (gx - c[0]) + (c[0] - bb[0]) * (gy - c[1])) / den
    l1 = ((c[1] - a[1]) * (gx - c[0]) + (a[0] - c[0]) * (gy - c[1])) / den
    l2 = 1 - l0 - l1
    m = (l0 >= -0.02) & (l1 >= -0.02) & (l2 >= -0.02)
    if not m.any():
        continue
    ys, xs = np.nonzero(m)
    w = np.stack([l0[m], l1[m], l2[m]], 1)
    # the 3D -> texture map of this triangle: a direction on it, into texture pixels
    e1, e2 = P[t[1]] - P[t[0]], P[t[2]] - P[t[0]]
    d1, d2 = uv[1] - uv[0], uv[2] - uv[0]
    G = np.array([[e1 @ e1, e1 @ e2], [e1 @ e2, e2 @ e2]])
    if abs(np.linalg.det(G)) < 1e-12:
        continue
    f3 = w @ vflow[t]
    nrm = w @ Nn[t]
    ab = np.linalg.solve(G, np.stack([f3 @ e1, f3 @ e2], 0))  # (2, k)
    f2 = ab[0][:, None] * d1 + ab[1][:, None] * d2
    f2 /= np.maximum(np.linalg.norm(f2, axis=1, keepdims=True), 1e-6)
    Y, X = ys + y0, xs + x0
    pos[Y, X] = w @ P[t]; nor[Y, X] = nrm; flow[Y, X] = f2; hw[Y, X] = w @ headw[t]; cov[Y, X] = 1; aot[Y, X] = w @ ao[t]; ew[Y, X] = w @ earw[t]; lw[Y, X] = w @ legw[t]; tw[Y, X] = w @ tailw[t]
# (outside the pieces: their nearest texel's, so nothing tears at their edges)
dist, lab = cv2.distanceTransformWithLabels((1 - cov).astype(np.uint8), cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
ys, xs = np.nonzero(cov)
src = np.zeros((lab.max() + 1, 2), int)
src[lab[ys, xs]] = np.stack([ys, xs], 1)
near = src[lab]
for arr in (pos, nor, flow, hw, aot, ew, lw, tw):
    arr[...] = arr[near[..., 0], near[..., 1]]
edge = cv2.distanceTransform(cov, cv2.DIST_L2, 5)
# (the flow smoothed: no sudden turns from triangle to triangle)
flow = np.dstack([cv2.GaussianBlur(flow[..., 0], (0, 0), 5), cv2.GaussianBlur(flow[..., 1], (0, 0), 5)])
flow /= np.maximum(np.linalg.norm(flow, axis=2, keepdims=True), 1e-4)

# ---- fur: noise smeared along the flow, both ways (line integral convolution) ----
noise = rng.rand(S, S).astype(np.float32)
noise = cv2.GaussianBlur(noise, (0, 0), 0.75)
L, H = 11, 1.0
acc_ = noise.copy(); wsum = np.ones((S, S), np.float32)
for sign in (1, -1):
    px, py = np.meshgrid(np.arange(S, dtype=np.float32), np.arange(S, dtype=np.float32))
    for k in range(1, L + 1):
        ix, iy = np.clip(px.astype(int), 0, S - 1), np.clip(py.astype(int), 0, S - 1)
        f = flow[iy, ix]
        px = np.clip(px + sign * H * f[..., 0], 0, S - 1); py = np.clip(py + sign * H * f[..., 1], 0, S - 1)
        wk = 1.0 - k / (L + 1.0)  # (a tapering kernel: strands fade at their ends)
        acc_ += wk * cv2.remap(noise, px, py, cv2.INTER_LINEAR)
        wsum += wk
strand = acc_ / wsum
strand = (strand - cv2.GaussianBlur(strand, (0, 0), 6)) / (strand.std() + 1e-6)
# (clumps: the strands lie in tufts, stronger here, softer there)
clump = cv2.GaussianBlur(rng.rand(S, S).astype(np.float32), (0, 0), 10)
clump = 0.65 + 0.7 * (clump - clump.min()) / (np.ptp(clump) + 1e-6)
strand = np.clip(strand * clump, -3.0, 3.0)

# ---- its colours: the photo, twice the size; its fine smears put away, its pattern kept ----
tex = cv2.imread(SRC).astype(np.float32) / 255
base = tex if tex.shape[0] == S else cv2.resize(tex, (S, S), interpolation=cv2.INTER_LANCZOS4)  # (upscale.py's, best: sharper)
lowp = cv2.GaussianBlur(base, (0, 0), 3.2)
lum = base.mean(2)
# (the photo's own smears: fine, long streaks - its fine detail where the structure's strongly one way)
gx = cv2.Sobel(lum, cv2.CV_32F, 1, 0, ksize=3); gy = cv2.Sobel(lum, cv2.CV_32F, 0, 1, ksize=3)
Jxx, Jyy, Jxy = (cv2.GaussianBlur(a, (0, 0), 5) for a in (gx * gx, gy * gy, gx * gy))
tr = Jxx + Jyy
disc = np.sqrt((Jxx - Jyy) ** 2 + 4 * Jxy ** 2)
coh = np.where(tr > 1e-6, disc / (tr + 1e-6), 0)
streaky = np.clip((coh - 0.55) / 0.3, 0, 1)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


n = nor / np.maximum(np.linalg.norm(nor, axis=2, keepdims=True), 1e-6)
facing = n @ FWD
face = smooth(0.35, 0.7, facing) * smooth(0.4, 0.8, hw) * (pos[..., 1] > 19.0)
masks = cv2.resize(cv2.imread(MASKS), (S, S), interpolation=cv2.INTER_LINEAR).astype(np.float32) / 255
keep = cv2.GaussianBlur(masks[..., 0], (0, 0), 2)  # (eyes, nose, the inside of its mouth: as they are)
fine = base - lowp
fineKeep = np.clip(face + keep, 0, 1) + (1 - np.clip(face + keep, 0, 1)) * (1 - streaky) * 0.55
col = lowp + fine * fineKeep[..., None]
# ---- its stripes a little crisper, its browns a touch warmer ----
labc = cv2.cvtColor(np.clip(col, 0, 1).astype(np.float32), cv2.COLOR_BGR2LAB)
Lc = labc[..., 0] / 100.0
cl = cv2.createCLAHE(clipLimit=1.5, tileGridSize=(16, 16)).apply((Lc * 255).astype(np.uint8)).astype(np.float32) / 255
labc[..., 0] = (Lc * 0.55 + cl * 0.45) * 100
labc[..., 1] *= 1.06
labc[..., 2] *= 1.08
col = cv2.cvtColor(labc, cv2.COLOR_LAB2BGR)
# ---- the fur on top: each strand lighter along its tip, darker at its root; less on its face, none on its eyes ----
amp = 0.15 * (1 - 0.6 * face) * (1 - keep) * (0.45 + 0.55 * smooth(0, 6, edge))
li = col.mean(2, keepdims=True)
out = col * (1 + amp[..., None] * strand[..., None]) + 0.05 * amp[..., None] * np.maximum(strand, 0)[..., None] * (1 - li)
# ---- shaded: tucked-away fur darker (soft), the insides of its ears pink ----
shade = 0.42 + 0.58 * np.clip(cv2.GaussianBlur(aot, (0, 0), 2), 0, 1) ** 0.85
out = out * (1 - 0.6 * (1 - shade))[..., None]
inner = smooth(0.6, 0.92, ew) * smooth(0.25, 0.65, n @ np.array([0.1, 0.1, 0.98])) * smooth(32.6, 34.8, pos[..., 1])
pink = np.array([0.62, 0.62, 0.86])  # (BGR: a soft pink)
out = out * (1 - 0.45 * inner[..., None]) + (out.mean(2, keepdims=True) * 0.6 + 0.4 * 0.7) * pink * 0.45 * inner[..., None]
out = np.where(keep[..., None] > 0.5, col, out)
# (the insides of its ears, for the coats: the masks' alpha - so every coat's ears are pink inside too)
m4 = cv2.imread(MASKS, cv2.IMREAD_UNCHANGED)
if m4.shape[2] == 3:
    m4 = np.dstack([m4, np.zeros(m4.shape[:2], np.uint8)])
m4[..., 3] = (cv2.resize(inner, (m4.shape[1], m4.shape[0]), interpolation=cv2.INTER_AREA) * 255 + 0.5).astype(np.uint8)
# (and what's kept as it is, tightened round its eyes: their irises, not the fur round them - so a white cat's eyes aren't ringed dark)
ms = m4.shape[0]
yy, xx = np.mgrid[0:ms, 0:ms].astype(np.float32) + 0.5
eyes = np.zeros((ms, ms), np.float32); near = np.zeros((ms, ms), np.float32)
for (cu, cv), r in (((175.7, 495.4), 11.0), ((163.6, 547.9), 10.5)):
    d = np.hypot(xx - cu * ms / 1024, yy - cv * ms / 1024) / (r * ms / 1024)
    eyes = np.maximum(eyes, smooth(1.08, 0.92, d)); near = np.maximum(near, smooth(2.6, 2.2, d))
m4[..., 0] = (np.maximum(eyes, m4[..., 0] / 255.0 * (1 - near)) * 255 + 0.5).astype(np.uint8)
cv2.imwrite(MASKS, m4)
cv2.imwrite(OUT, (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8))
half = lambda a: cv2.resize(a, (1024, 1024), interpolation=cv2.INTER_AREA)
np.savez("/tmp/coatmaps.npz", pos=half(pos), nor=half(nor), aot=half(aot), ew=half(ew), hw=half(hw), lw=half(lw), tw=half(tw), cov=half(cov.astype(np.float32)),
         lum=half(base.mean(2)))
cv2.imwrite("/tmp/retex_flow.png", (np.dstack([cov, flow[..., 1] * 0.5 + 0.5, flow[..., 0] * 0.5 + 0.5]) * 255).astype(np.uint8))
print("done", OUT)
