"""Mends the OIIA cat's texture where its photo was stretched round the sides and top of its head (the photo was taken
from in front, so there its fur is long streaks): there its colours are kept, softened, and given fresh fur grain -
the grain of its own back, laid on by where each texel is on the cat (from three sides, blended). Writes the
companion's tabby texture over itself. Run after cut.py (its mesh): python3 tools/models/oiia_cat/defur.py /tmp/cut.npz"""
import sys
import numpy as np, cv2

TEX = "src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png"
d = np.load(sys.argv[1] if len(sys.argv) > 1 else "/tmp/cut.npz")
P, N, T, I, PART = d["P"], d["N"], d["T"], d["I"], d["part"]
FWD = d["frame"][0]
S = 1024
tri = I[(PART[I] == 0).all(1)]
nor = np.zeros((S, S, 3), np.float32); pos = np.zeros((S, S, 3), np.float32); cov = np.zeros((S, S), np.float32)
for t in tri:
    uv = T[t] * S
    x0, y0 = np.floor(uv.min(0)).astype(int); x1, y1 = np.ceil(uv.max(0)).astype(int)
    x0, y0, x1, y1 = max(x0, 0), max(y0, 0), min(x1, S - 1), min(y1, S - 1)
    if x1 < x0 or y1 < y0:
        continue
    gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
    a, b, c = uv
    den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
    if abs(den) < 1e-12:
        continue
    l0 = ((b[1] - c[1]) * (gx - c[0]) + (c[0] - b[0]) * (gy - c[1])) / den
    l1 = ((c[1] - a[1]) * (gx - c[0]) + (a[0] - c[0]) * (gy - c[1])) / den
    l2 = 1 - l0 - l1
    m = (l0 >= -0.03) & (l1 >= -0.03) & (l2 >= -0.03)
    ys, xs = np.nonzero(m)
    w = np.stack([l0[m], l1[m], l2[m]], 1)
    nor[ys + y0, xs + x0] = w @ N[t]; pos[ys + y0, xs + x0] = w @ P[t]; cov[ys + y0, xs + x0] = 1
n = nor / np.maximum(np.linalg.norm(nor, axis=2, keepdims=True), 1e-6)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


# where: the head (in front of the neck), turned away from the photo, but not the face itself nor the ears
z, y = pos[..., 2], pos[..., 1]
headish = smooth(-2.0, 2.5, (np.stack([z, y], -1) - np.array([13.0, 22.45])) @ np.array([0.609, 0.793]))
facing = n @ FWD
mask = cov * headish * smooth(0.62, 0.3, facing) * (1 - smooth(32.0, 33.5, y) * smooth(14.0, 15.5, z) * 0)
mask = cv2.GaussianBlur(mask.astype(np.float32), (0, 0), 3)
tex = cv2.imread(TEX).astype(np.float32) / 255
if len(sys.argv) > 2: tex = cv2.imread(sys.argv[2]).astype(np.float32) / 255  # (from an earlier copy of it)
# its colours, softened (more so the more stretched)
soft1, soft2 = cv2.GaussianBlur(tex, (0, 0), 5), cv2.GaussianBlur(tex, (0, 0), 9)
k = smooth(0.2, 0.9, mask)[..., None]
base = soft1 * (1 - k) + soft2 * k
# fresh grain: the fine detail of its back's fur (a patch of it, mirrored to tile), laid on from three sides by position
src = tex[330:590, 520:780]
L = src.mean(2)
grain = L - cv2.GaussianBlur(L, (0, 0), 6)  # (its fur and its stripes)
tile = np.block([[grain, grain[:, ::-1]], [grain[::-1], grain[::-1, ::-1]]])
th, tw = tile.shape
PX = 8.5  # (texture pixels to a model unit, about the head)


def look(a, b):
    return tile[(np.round(b * PX).astype(int)) % th, (np.round(a * PX).astype(int)) % tw]


wx, wy, wz = np.abs(n[..., 0]) ** 4, np.abs(n[..., 1]) ** 4, np.abs(n[..., 2]) ** 4
ws = wx + wy + wz + 1e-6
g = (look(pos[..., 2], pos[..., 1]) * wx + look(pos[..., 0], pos[..., 2]) * wy + look(pos[..., 0], pos[..., 1]) * wz) / ws
mended = np.clip(base + g[..., None] * 1.7, 0, 1)
m = mask[..., None]
out = tex * (1 - m) + mended * m
cv2.imwrite(TEX, (out * 255 + 0.5).astype(np.uint8))
cv2.imwrite("/tmp/defur_mask.png", (mask * 255).astype(np.uint8))
print("mended", int((mask > 0.5).sum()), "texels")
