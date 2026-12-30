"""The OIIA cat's face, measured off its rigged mesh for client/OiiaCatFace: each eye's grid (where its eyelids and
pupils are drawn over it: rest positions, normals and texture coordinates over the eye's own frame - up and across it,
in the eye's radii), its iris, and where its whiskers grow. Writes cat/oiia_cat_face.json.
Run from the repository root after cut.py: python3 tools/models/oiia_cat/face.py /tmp/cut.npz"""
import json, sys
import numpy as np

d = np.load(sys.argv[1] if len(sys.argv) > 1 else "/tmp/cut.npz")
P, N, T, I, PART = d["P"], d["N"], d["T"], d["I"], d["part"]
FWD, RIGHT, UP, PT, PN = d["frame"]
RC = float(d["params"][0])
skin = I[(PART[I] == 0).all(1)]
A, B, C = T[skin[:, 0]], T[skin[:, 1]], T[skin[:, 2]]
v0, v1 = B - A, C - A
den = v0[:, 0] * v1[:, 1] - v1[:, 0] * v0[:, 1]


def surf(uv):
    v2 = uv - A
    l1 = (v2[:, 0] * v1[:, 1] - v1[:, 0] * v2[:, 1]) / den
    l2 = (v0[:, 0] * v2[:, 1] - v2[:, 0] * v0[:, 1]) / den
    l0 = 1 - l1 - l2
    k = np.where((l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6))[0]
    if len(k) == 0:
        return None
    i, w = k[0], np.array([l0[k[0]], l1[k[0]], l2[k[0]]])
    t = skin[i]
    p = w @ P[t]
    n = w @ N[t]
    return p, n / np.linalg.norm(n)


EYES = [((175.7, 495.4), 11.0), ((163.6, 547.9), 10.5)]  # (texture pixels of 1024: its middle, its radius)
EU = np.arange(-1.6, 1.61, 0.2)
EV = np.arange(-2.2, 2.61, 0.2)
eyes = []
for (cx, cy), r in EYES:
    pos, nor, uvs = [], [], []
    for ev in EV:
        for eu in EU:
            uv = np.array([cx + ev * r, cy + eu * r]) / 1024.0  # (up the eye is +x in the texture, across it +y)
            s = surf(uv)
            if s is None:
                # (off the face's own piece of texture: the nearest point on it)
                for k in range(1, 12):
                    s = surf(np.array([cx + ev * r * (1 - k * 0.06), cy + eu * r * (1 - k * 0.06)]) / 1024.0)
                    if s is not None:
                        break
            pos.append(np.round(s[0], 4).tolist()); nor.append(np.round(s[1], 4).tolist()); uvs.append(np.round(uv, 6).tolist())
    eyes.append({"centre": [cx / 1024, cy / 1024], "radius": r / 1024, "pupil": 0.55, "iris": [0.66, 0.93],
                 "cols": len(EU), "rows": len(EV), "u0": float(EU[0]), "v0": float(EV[0]), "step": 0.2,
                 "pos": sum(pos, []), "nor": sum(nor, []), "uv": sum(uvs, [])})
# whiskers: from the pads either side of its muzzle, four a side
heads = np.where((PART == 0) & ((P @ FWD) > 21.5))[0]
Fv, Rv = P[heads] @ FWD, P[heads] @ RIGHT - RC
whiskers = []
for side in (-1, 1):
    for k, yy in enumerate((21.95, 22.35, 22.75, 23.15)):
        rr = side * (1.55 + 0.12 * k)
        near = heads[(np.abs(Rv - rr) < 0.35) & (np.abs(P[heads, 1] - yy) < 0.3)]
        if len(near) == 0:
            continue
        v = near[np.argmax(P[near] @ FWD)]
        whiskers.append({"at": np.round(P[v] - FWD * 0.05, 4).tolist(), "side": side, "row": k})
out = {"eyes": eyes, "dark": [0.1716, 0.4838], "white": [173.5 / 1024, 491.5 / 1024],
       "fwd": np.round(FWD, 5).tolist(), "right": np.round(RIGHT, 5).tolist(), "whiskers": whiskers}
open("src/main/resources/assets/skyblocks/cat/oiia_cat_face.json", "w").write(json.dumps(out, separators=(",", ":")))
print(len(whiskers), "whiskers;", [len(e["pos"]) // 3 for e in eyes], "grid points")
