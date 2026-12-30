"""Rigs the OIIA cat for the companion's animations: one mesh, every vertex tied to its bones by weights that blend
smoothly across each joint (so the fur bends there instead of the pieces parting). Bones and joints: BONES below
(client/OiiaCatRig has the same).

Its mouth is cut open first (cut.py, run with Blender's bpy: the slit along its mouth line and the inside of its mouth -
palate, floor, throat, teeth and tongue), writing cut.npz; this reads that, weights it and writes
models/complex/oiia_cat_rigged.glb (with the companion's tabby texture).

Run from the repository root:
    python tools/models/oiia_cat/cut.py /tmp/cut.npz        (Blender's bpy)
    python3 tools/models/oiia_cat/rig.py /tmp/cut.npz [--preview out.png]"""
import json, struct, sys
import numpy as np

CUT = sys.argv[1] if len(sys.argv) > 1 and not sys.argv[1].startswith("--") else "/tmp/cut.npz"
TEX = "src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png"
OUT = "src/main/resources/assets/skyblocks/models/complex/oiia_cat_rigged.glb"

d = np.load(CUT)
P, N, T, I = d["P"].astype(np.float32), d["N"].astype(np.float32), d["T"].astype(np.float32), d["I"].astype(np.uint32)
LOW, PART, JW = d["low"], d["part"], d["jw"]
FWD, RIGHT, UP, PT, PN = d["frame"]
RC, FRONT_Y, FRONT_F, CORNER_F, HALF_W = d["params"]
TONGUE = d["tongue"]
# (its own texture, inside it, small: only a stand-in - the game draws it in its coat's, OiiaCatCoats)
import cv2
PNG = cv2.imencode(".png", cv2.resize(cv2.imread(TEX), (512, 512), interpolation=cv2.INTER_AREA))[1].tobytes()

# the face looks a little to one side (its head's turned): its jaw hinges about the face's own across
JAW_AT = UP * 21.6 + FWD * 20.4 + RIGHT * RC  # (behind its mouth's corners, under its cheeks: where a cat's jaw hinges)

# the bones: name, parent, joint (model units). The body is the chest (the root); the back is in three (chest, the
# middle of the back, the hips - which carry the back legs and the tail), so it arches and curls; a neck carries the
# head, which carries its jaw (and its tongue) and ears; each leg has its paw below the knee, the front paws their toes;
# the tail is six.
BONES = [
    ("body", None, (0.0, 0.0, 0.0)),
    ("spine", "body", (0.0, 18.0, 2.0)),
    ("hips", "spine", (0.0, 17.0, -8.0)),
    ("neck", "body", (0.8, 20.5, 9.5)),
    ("head", "neck", (1.6, 22.45, 13.0)),
    ("jaw", "head", tuple(JAW_AT)),
    ("tongue", "jaw", tuple(TONGUE[0])),
    ("ear_l", "head", (4.8, 33.0, 19.5)),
    ("ear_r", "head", (-3.4, 33.0, 19.5)),
    ("leg_fl", "body", (8.10, 6.20, 16.90)),
    ("leg_fr", "body", (-5.60, 6.20, 17.40)),
    ("leg_bl", "hips", (6.00, 7.60, -13.60)),
    ("leg_br", "hips", (-7.20, 7.60, -15.30)),
    ("paw_fl", "leg_fl", (8.10, 2.6, 16.90)),
    ("paw_fr", "leg_fr", (-5.60, 2.6, 17.40)),
    ("paw_bl", "leg_bl", (6.00, 3.0, -13.60)),
    ("paw_br", "leg_br", (-7.20, 3.0, -15.30)),
    ("toe_fl", "paw_fl", (8.10, 0.6, 17.6)),
    ("toe_fr", "paw_fr", (-5.60, 0.6, 18.1)),
    ("tail_1", "hips", (-0.1, 22.0, -22.5)),
    ("tail_2", "tail_1", (-0.3, 21.0, -26.2)),
    ("tail_3", "tail_2", (-0.4, 19.6, -29.9)),
    ("tail_4", "tail_3", (-0.5, 17.9, -33.6)),
    ("tail_5", "tail_4", (-0.9, 16.0, -37.4)),
    ("tail_6", "tail_5", (-1.1, 14.9, -41.0)),
]
NAMES = [b[0] for b in BONES]
LEGS = {"leg_fl": (8.1, 16.9, 6.2), "leg_fr": (-5.6, 17.4, 6.2), "leg_bl": (6.0, -13.6, 7.6), "leg_br": (-7.2, -15.3, 7.6)}
KNEES = {"leg_fl": 2.6, "leg_fr": 2.6, "leg_bl": 3.0, "leg_br": 3.0}
RADIUS = 3.9
NECK_C = np.array([13.0, 22.45])   # (z, y): where the head meets the neck
NECK_N = np.array([0.609, 0.793])  # (z, y): forward and up
NECK2_C = NECK_C - NECK_N * 5.5    # (where the neck meets the shoulders)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3 - 2 * t)


x, y, z = P[:, 0], P[:, 1], P[:, 2]
F, R = P @ FWD, P @ RIGHT - RC
W = np.zeros((len(P), len(BONES)), dtype=np.float32)
col = lambda n: NAMES.index(n)
skin = PART == 0
# the head: in front of the neck line, blending over 5 units across it; the neck, between that and the shoulders
zy = np.stack([z, y], 1)
head = smooth(-2.5, 2.5, (zy - NECK_C) @ NECK_N)
neck = smooth(-2.5, 2.5, (zy - NECK2_C) @ NECK_N) * (y > 12.0) * smooth(12.0, 16.0, y)
neck = np.maximum(neck - head, 0.0)
# the jaw: its lower lip (the back edge of its mouth slot) and the underside of its head behind it. Which skin goes with
# it is a smooth field over the skin round its mouth - one on its lower lip, nothing on its upper, settling between
# (so round the corners it eases, no seams) - and, further off, by height: under its lips, with its jaw. Then it eases
# shut at the corners, and out behind its hinge and down its neck.
from scipy.sparse import coo_matrix
from scipy.sparse.linalg import spsolve
LIPU, LIPL = d["lipu"], d["lipl"]
LIPS = np.concatenate([LIPU, LIPL])
dcorner = np.minimum(np.linalg.norm(P - LIPL[0], axis=1), np.linalg.norm(P - LIPL[-1], axis=1))
near = np.sqrt(((P[:, None, :] - LIPS[None, :, :]) ** 2).sum(-1))
dslot, ylip = near.min(1), LIPS[near.argmin(1), 1]
prior = smooth(ylip + 0.4, ylip - 0.5, y)          # (far off: by height)
reg = skin & (dslot < 3.0)
fixed = skin & ((LOW == 1) | (LOW == 3) | (dcorner < 0.05) | (reg & (dslot > 2.6)))
val = np.where(LOW == 1, 1.0, np.where((LOW == 3) | (dcorner < 0.05), 0.0, prior))
E = I.reshape(-1, 3)
ea = np.concatenate([E[:, 0], E[:, 1], E[:, 2]]); eb = np.concatenate([E[:, 1], E[:, 2], E[:, 0]])
m = reg[ea] & reg[eb]
ea, eb = np.concatenate([ea[m], eb[m]]), np.concatenate([eb[m], ea[m]])
free = np.where(reg & ~fixed)[0]
idx = -np.ones(len(P), int); idx[free] = np.arange(len(free))
deg = np.bincount(ea, minlength=len(P)).astype(float)
rows, cols, vals = [idx[free]], [idx[free]], [deg[free]]
rhs = np.zeros(len(free))
fa = idx[ea] >= 0
ff = fa & (idx[eb] >= 0)
rows.append(idx[ea[ff]]); cols.append(idx[eb[ff]]); vals.append(-np.ones(ff.sum()))
fx = fa & (idx[eb] < 0)
np.add.at(rhs, idx[ea[fx]], val[eb[fx]])
A = coo_matrix((np.concatenate(vals), (np.concatenate(rows), np.concatenate(cols))), shape=(len(free), len(free))).tocsr()
field = prior.copy()
field[fixed] = val[fixed]
field[free] = np.clip(spsolve(A, rhs), 0, 1)
taper = smooth(0.25, 1.6, dcorner)
jaw = field * taper * smooth(18.0, 21.0, F) * smooth(17.6, 19.6, y) * skin
jaw = jaw * head
ears = smooth(32.6, 34.6, y) * smooth(13.0, 15.5, z) * head * smooth(2.0, 3.6, np.abs(x - 0.7))  # (the ears only: not the top of its head between them)
W[:, col("ear_l")] = ears * smooth(0.6, 1.8, x)
W[:, col("ear_r")] = ears * (1.0 - smooth(0.6, 1.8, x))
W[:, col("jaw")] = jaw
W[:, col("head")] = head - ears - jaw
W[:, col("neck")] = neck
# each leg: below its hip, blending over the hip, close round the leg; its paw below the knee; a front paw's toes
for name, (cx, cz, top) in LEGS.items():
    r = np.sqrt((x - cx) ** 2 + (z - cz) ** 2)
    leg = (1.0 - smooth(top - 2.5, top + 2.5, y)) * (1.0 - smooth(RADIUS * 0.9, RADIUS * 1.35, r)) * (1.0 - head - neck).clip(0, 1)
    paw = leg * (1.0 - smooth(KNEES[name] - 1.2, KNEES[name] + 1.2, y))
    k = name[4:]
    if k in ("fl", "fr"):
        toe = paw * smooth(cz + 0.2, cz + 1.4, z) * (1.0 - smooth(1.6, 2.6, y))
        W[:, col("toe_" + k)] = toe
        paw = paw - toe
    W[:, col("paw_" + k)] += paw
    W[:, col(name)] = leg - paw - (W[:, col("toe_" + k)] if k in ("fl", "fr") else 0)
# the tail: back from where it leaves the body, in six, each blending into the next across its joint
tailish = smooth(9.0, 12.0, y)
tz = [b[2][2] for b in BONES if b[0].startswith("tail_")]
starts = [smooth(j + 1.4, j - 1.4, z) * tailish for j in [-21.0] + tz[1:]]
for k in range(6):
    nxt = starts[k + 1] if k < 5 else 0.0
    W[:, col("tail_%d" % (k + 1))] = starts[k] - nxt
# the back: what's left - the chest at the front, the middle of the back, the hips, blending along it
rest = np.clip(1.0 - W.sum(1), 0.0, 1.0)
a, b = smooth(8.0, 1.0, z), smooth(-1.0, -8.0, z)
W[:, col("hips")] = rest * b
W[:, col("spine")] = rest * (a - b)
W[:, col("body")] = np.clip(1.0 - W.sum(1), 0.0, 1.0)
# the inside of its mouth: its palate and upper teeth the head's; its floor and lower teeth the jaw's; its throat
# stretched between; its tongue its own (its root on the jaw)
inner = ~skin
W[inner] = 0
bag = (PART >= 1) & (PART <= 5)   # (its jaw's share of each row of it, as cut.py made it, easing to its corners)
W[bag, col("jaw")] = taper[bag] * JW[bag]
W[bag, col("head")] = 1 - W[bag, col("jaw")]
tg = PART == 6
along = np.clip(((P - TONGUE[0]) @ (TONGUE[1] - TONGUE[0])) / np.sum((TONGUE[1] - TONGUE[0]) ** 2), 0, 1)
W[tg, col("tongue")] = smooth(0.0, 0.35, along[tg])
W[tg, col("jaw")] = 1 - W[tg, col("tongue")]
# four at most a vertex, adding up to one
J4 = np.zeros((len(P), 4), dtype=np.uint16)
W4 = np.zeros((len(P), 4), dtype=np.float32)
order = np.argsort(-W, axis=1)[:, :4]
for k in range(4):
    J4[:, k] = order[:, k]
    W4[:, k] = W[np.arange(len(P)), order[:, k]]
W4 /= np.maximum(W4.sum(1, keepdims=True), 1e-6)
J4[W4 == 0] = 0
np.save("/tmp/cat_rig_weights.npy", W)

nodes = [{"name": "OiiaCat", "mesh": 0, "skin": 0}]
index = {name: i + 1 for i, (name, parent, j) in enumerate(BONES)}
for i, (name, parent, j) in enumerate(BONES):
    pj = np.array(BONES[NAMES.index(parent)][2]) if parent else np.zeros(3)
    node = {"name": name, "translation": (np.array(j, dtype=float) - pj).tolist()}
    kids = [index[c] for c, p, _ in BONES if p == name]
    if kids:
        node["children"] = kids
    nodes.append(node)
ibm = np.zeros((len(BONES), 16), dtype=np.float32)
for i, (name, parent, j) in enumerate(BONES):
    m = np.eye(4, dtype=np.float32)
    m[:3, 3] = -np.array(j)
    ibm[i] = m.T.reshape(-1)  # (column major)

blobs = [P.tobytes(), N.tobytes(), T.tobytes(), J4.tobytes(), W4.tobytes(), I.astype(np.uint32).tobytes(), ibm.tobytes(), PNG]
views, data = [], b""
for i, blob in enumerate(blobs):
    data += b"\0" * ((-len(data)) % 4)
    v = {"buffer": 0, "byteOffset": len(data), "byteLength": len(blob)}
    if i < 5:
        v["target"] = 34962
    elif i == 5:
        v["target"] = 34963
    views.append(v)
    data += blob
data += b"\0" * ((-len(data)) % 4)
j = {
    "asset": {"version": "2.0", "generator": "Shadered+ tools (oiia_cat rigged)"},
    "scene": 0, "scenes": [{"nodes": [0, 1]}], "nodes": nodes,
    "skins": [{"joints": list(range(1, len(BONES) + 1)), "inverseBindMatrices": 6, "skeleton": 1}],
    "meshes": [{"name": "OiiaCat", "primitives": [{"attributes": {"POSITION": 0, "NORMAL": 1, "TEXCOORD_0": 2, "JOINTS_0": 3, "WEIGHTS_0": 4},
                                                   "indices": 5, "material": 0, "mode": 4}]}],
    "accessors": [
        {"bufferView": 0, "componentType": 5126, "count": len(P), "type": "VEC3", "min": P.min(0).tolist(), "max": P.max(0).tolist()},
        {"bufferView": 1, "componentType": 5126, "count": len(N), "type": "VEC3"},
        {"bufferView": 2, "componentType": 5126, "count": len(T), "type": "VEC2"},
        {"bufferView": 3, "componentType": 5123, "count": len(J4), "type": "VEC4"},
        {"bufferView": 4, "componentType": 5126, "count": len(W4), "type": "VEC4"},
        {"bufferView": 5, "componentType": 5125, "count": int(I.size), "type": "SCALAR"},
        {"bufferView": 6, "componentType": 5126, "count": len(BONES), "type": "MAT4"},
    ],
    "bufferViews": views,
    "buffers": [{"byteLength": len(data)}],
    "materials": [{"name": "OiiaCat", "pbrMetallicRoughness": {"baseColorTexture": {"index": 0}, "metallicFactor": 0.0, "roughnessFactor": 1.0}}],
    "textures": [{"sampler": 0, "source": 0}], "samplers": [{"magFilter": 9729, "minFilter": 9987}],
    "images": [{"bufferView": 7, "mimeType": "image/png", "name": "oiia_cat_tabby"}],
}
js = json.dumps(j, separators=(",", ":")).encode()
js += b" " * ((-len(js)) % 4)
out = struct.pack("<III", 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(data))
out += struct.pack("<II", len(js), 0x4E4F534A) + js + struct.pack("<II", len(data), 0x004E4942) + data
open(OUT, "wb").write(out)
for k, name in enumerate(NAMES):
    print("%-8s %5d vertices mostly its own, %5d touched  joint %s" % (name, int((W[:, k] > 0.5).sum()), int((W[:, k] > 0.01).sum()),
                                                                     np.round(BONES[k][2], 2).tolist()))
