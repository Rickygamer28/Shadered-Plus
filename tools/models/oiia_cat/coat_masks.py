"""The OIIA cat's coat masks, for client/OiiaCatCoats (which makes each coat from the tabby the same way preview() here
does - keep the two in step):

  textures/entity/oiia_cat_coat_masks.png (1024)  red: a Siamese's points (its mask, ears, legs, tail), green: a tuxedo's
      white (its muzzle and a blaze up between its eyes, its chin, throat and bib, its belly, its socks), blue: kept as
      it is in every coat (eyes, nose, the inside of its mouth), alpha: the pink insides of its ears
  textures/entity/oiia_cat_coat_masks2.png (1024) red: its shading (tucked-away fur darker, a faint mottle), green: its
      underside (above a half: belly, chest, chin) or its back (below), blue: its tabby stripes (a half: none), alpha:
      how much fur it shows (softer on its face, none at its eyes)

Run from the repository root after retexture.py (whose maps of where each texel sits on the cat it reads):
    python3 tools/models/oiia_cat/coat_masks.py [--preview OUTDIR]"""
import sys
import numpy as np, cv2

TEX = "src/main/resources/assets/skyblocks/textures/entity/"
M = np.load("/tmp/coatmaps.npz")
pos, nor, aot, ew, hw, lw, tw = [M[k] for k in ("pos", "nor", "aot", "ew", "hw", "lw", "tw")]
S = 1024
FWD, RIGHT = np.array([-0.48022, 0, 0.87715]), np.array([0.87715, 0, 0.48022])


def ss(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def blur(a, s):
    return cv2.GaussianBlur(a.astype(np.float32), (0, 0), s)


n = nor / np.maximum(np.linalg.norm(nor, axis=2, keepdims=True), 1e-6)
tab = cv2.imread(TEX + "oiia_cat_tabby.png").astype(np.float32) / 255
L = cv2.resize(tab, (S, S), interpolation=cv2.INTER_AREA) @ np.array([0.114, 0.587, 0.299], np.float32)
old = cv2.imread(TEX + "oiia_cat_coat_masks.png", cv2.IMREAD_UNCHANGED)
old = cv2.resize(old, (S, S), interpolation=cv2.INTER_LINEAR).astype(np.float32) / 255
keep, ear = old[..., 0], old[..., 3]

# where each texel is on its face: across it (0 its middle), back from its nose, up
fr, ff, y = pos @ RIGHT - 10.45, pos @ FWD, pos[..., 1]
head = ss(0.3, 0.7, hw)
front = ss(0.1, 0.45, n @ FWD)                      # (facing the way its face does)
NOSE_Y = 23.4                                       # (its nose; its mouth just under, its eyes at 27)

# ---- a Siamese's points: its mask (round its muzzle, out under its eyes, fading up its forehead), its ears, its legs
# darkening to its paws, its tail darkening to its tip ----
mask = head * ss(1.3, 0.55, np.hypot(fr / 5.2, (y - (NOSE_Y + 0.4)) / np.where(y > NOSE_Y + 0.4, 4.6, 3.2))) * ss(18.0, 21.5, ff)
points = np.maximum.reduce([mask, ss(0.3, 0.75, ew), lw * ss(10.5, 2.5, y) ** 0.8, tw * ss(-19.0, -34.0, pos[..., 2]) ** 0.7])
points = blur(points, 2.5)

# ---- a tuxedo's white: its muzzle and an upturned blaze between its eyes, its chin and throat, a bib down its chest,
# its belly, its socks ----
muzzle = ss(1.0, 0.8, np.hypot(fr / 3.0, (y - (NOSE_Y - 0.7)) / 1.9)) * head * ss(20.5, 22.5, ff)
blaze = (ss(1.0, 0.75, np.abs(fr) / (0.3 + 0.8 * ss(NOSE_Y + 3.6, NOSE_Y, y))) * ss(NOSE_Y + 4.0, NOSE_Y + 3.3, y)
         * (y > NOSE_Y - 0.5) * head * ss(21.5, 23.5, ff))
under = ss(0.0, 0.75, -n[..., 1])
chin = head * ss(NOSE_Y - 0.3, NOSE_Y - 1.4, y) * np.maximum(under, front)
xb = pos[..., 0] - 0.6                              # (across its chest and belly)
bib = (1 - head) * (1 - lw) * (1 - tw) * ss(11.0, 17.0, pos[..., 2]) * ss(3.6, 2.4, np.abs(xb) - 0.25 * np.clip(19.0 - y, 0, None)) \
      * ss(0.0, 0.4, n[..., 2])
belly = (1 - head) * (1 - tw) * ss(0.35, 0.8, -n[..., 1]) * ss(3.0, 1.8, np.abs(xb) * 0.6)
socks = lw * ss(3.6, 2.4, y)
tux = np.maximum.reduce([muzzle, blaze, chin, bib, belly, socks])
tux = blur(tux, 1.2)

# ---- its shading, underside and back, stripes, the tabby's own light patches ----
rng = np.random.RandomState(3)
mott = blur(rng.rand(S, S), 18)
mott = (mott - mott.mean()) / (mott.std() + 1e-6)
shade = (0.5 + 0.5 * np.clip(blur(aot, 2), 0, 1) ** 0.9) * (1 + 0.035 * np.clip(mott, -2.5, 2.5))
und = ss(0.0, 0.75, -n[..., 1]) * (1 - hw) * 0.8 + hw * ss(21.8, 20.4, y)
dorsal = ss(0.35, 0.9, n[..., 1]) * (1 - hw)
pat = blur(L, 1.6) - blur(L, 14)
fs = (1 - 0.55 * head) * (1 - 0.7 * blur(ss(0.55, 0.95, keep), 1.5))   # (its fur softer on its face, none at its eyes)


def u8(a):
    return (np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)


m1 = np.dstack([u8(keep), u8(tux), u8(points), u8(ear)])
m2 = np.dstack([u8(np.clip(0.5 + 2 * pat, 0, 1)), u8(0.5 + 0.5 * und - 0.5 * dorsal), u8((shade - 0.4) / 0.7), u8(fs)])  # (BGRA)
cv2.imwrite(TEX + "oiia_cat_coat_masks.png", m1)
cv2.imwrite(TEX + "oiia_cat_coat_masks2.png", m2)
print("masks written")

# ---- the coats, as OiiaCatCoats makes them ----
COATS = {  # body, its light patches, its underside, how much of each it takes (patches, underside, stripes, fur), sheen, its back darker
    "ginger": ("d07c3a", "f4d4a8", "f0cc9c", 0.85, 0.35, 0.8, 0.85, 0.0, 0.12),
    "grey": ("6f7781", "acb3bc", "98a0aa", 0.1, 0.3, 0.22, 0.95, 1.0, 0.12),
    "black": ("141416", "1c1c20", "19191c", 0.05, 0.05, 0.05, 0.9, 2.2, 0.0),
    "white": ("f4f1ea", "fcfbf8", "faf8f4", 0.2, 0.2, 0.02, 0.6, 0.0, 0.05),
    "cream": ("e6c294", "f7e8d2", "f4e0c4", 0.4, 0.35, 0.4, 0.8, 0.0, 0.12),
    "chocolate": ("5a3b2a", "7d5a45", "6c4c3a", 0.1, 0.25, 0.1, 0.95, 1.2, 0.16),
    "siamese": ("efe3ce", "f8f1e5", "f6efe3", 0.3, 0.3, 0.03, 0.6, 0.0, 0.06),
    "points": ("3a271c", "4a3426", "44301f", 0.0, 0.0, 0.05, 0.85, 0.5, 0.0),
}
# its eyes (in a 1024 texture: centre, radius - as retexture.py's): the tabby's own, in every coat - its iris kept, the shading round it
# (its outline, its lids' crease) carried over onto the coat's colour
EYES = (((175.7, 495.4), 11.0), ((163.6, 547.9), 10.5))
ORDER = ["ginger", "grey", "black", "white", "cream", "chocolate", "siamese", "tuxedo"]


def box3(a, r):
    k = 2 * r + 1
    for _ in range(3):
        a = cv2.blur(a, (k, 1), borderType=cv2.BORDER_REPLICATE)
        a = cv2.blur(a, (1, k), borderType=cv2.BORDER_REPLICATE)
    return a


def hx(h):
    return np.array([int(h[i:i + 2], 16) for i in (4, 2, 0)], np.float32) / 255  # (BGR)


def preview(outdir):
    """Every coat at the tabby's own size, made as client/OiiaCatCoats makes it."""
    T = tab.shape[0]
    up = lambda a: cv2.resize(a.astype(np.float32) / 255, (T, T), interpolation=cv2.INTER_LINEAR)
    k1, k2 = [up(m) for m in (m1, m2)]
    keep_, tux_, pts_, ear_ = k1[..., 0], k1[..., 1], k1[..., 2], k1[..., 3]
    pat_, ud, sh, fs_ = (k2[..., 0] - 0.5) / 2, k2[..., 1], k2[..., 2] * 0.7 + 0.4, k2[..., 3]
    under_, back_ = np.clip(ud * 2 - 1, 0, 1), np.clip(1 - ud * 2, 0, 1)
    Lt = tab @ np.array([0.114, 0.587, 0.299], np.float32)
    mid = box3(Lt, 3)
    fur = (Lt - mid) * fs_
    # (the tabby's own light patches: an eighth the size, blurred, back up)
    sm = cv2.resize(Lt, (T // 8, T // 8), interpolation=cv2.INTER_AREA)
    mark_ = ss(0.5, 0.74, cv2.resize(box3(sm, 1), (T, T), interpolation=cv2.INTER_LINEAR))

    def coat(name):
        body, mk, bel, markK, bellyK, patK, furK, sheen, back = COATS[name]
        c = hx(body) * (1 - back * back_)[..., None]
        c = c + (hx(mk) - c) * (mark_ * markK)[..., None]
        c = c * (1 + pat_ * patK * 3.0)[..., None]
        c = c + (hx(bel) - c) * (under_ * bellyK)[..., None]
        c = c * sh[..., None]
        c = c * (1 + fur * furK * 2.6)[..., None]
        c = c + np.clip(fur, 0, None)[..., None] * furK * 0.5 * (1 - c)
        c = c + (sheen * 0.08 * back_ * sh ** 3)[..., None]
        return c

    for name in ORDER:
        if name == "siamese":
            a, b = coat("siamese"), coat("points")
            c, pink = a + (b - a) * pts_[..., None], 0.35
        elif name == "tuxedo":
            a, b = coat("black"), coat("white")
            c, pink = a + (b - a) * ss(0.25, 0.75, tux_)[..., None], 0.75
        else:
            c, pink = coat(name), 0.75
        p = np.array([0.66, 0.66, 0.92], np.float32) * (0.55 + 0.45 * mid)[..., None] * sh[..., None]
        c = c + (p - c) * (ear_ * pink)[..., None]
        kk = ss(0.55, 0.95, keep_)
        yy, xx = np.mgrid[0:T, 0:T].astype(np.float32) + 0.5
        tone = cv2.resize(box3(sm, 1), (T, T), interpolation=cv2.INTER_LINEAR)
        rec = np.clip(Lt / np.maximum(tone, 0.05), 0.15, 1.15)   # (the tabby's own light and dark round its eyes, as a shade)
        for (cu, cv), r in EYES:
            d = np.hypot(xx - cu * T / 1024, yy - cv * T / 1024) / (r * T / 1024)
            near = d < 1.7
            wgt = ss(1.7, 1.25, d[near])
            c[near] = c[near] * (1 + (rec[near] - 1) * wgt)[:, None]
            kk[near] = ss(1.02, 0.94, d[near])
        c = c + (tab - c) * kk[..., None]
        cv2.imwrite("%s/%s.png" % (outdir, name), u8(c))


if "--preview" in sys.argv:
    preview(sys.argv[sys.argv.index("--preview") + 1])
    print("previews written")
