"""Paints the inside of the OIIA cat's mouth into the top right corner of its tabby texture (in pixels of a 1024 one,
scaled to the texture: palate 896-959 x 0-61, floor 960-1023 x 0-61, throat 896-959 x 62-127, teeth 960-991 x 62-95,
its lips' dark lining 960-991 x 96-127, tongue 992-1023 x 62-127) - kept as it is in every coat (coat masks: blue).
python3 tools/models/oiia_cat/paint_mouth.py   (after retexture.py)"""
import numpy as np, cv2

TEX = "src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png"
t = cv2.imread(TEX)
k = t.shape[0] / 1024.0
rng = np.random.RandomState(4)


def fill(x0, x1, y0, y1, fn):
    X0, X1, Y0, Y1 = int(x0 * k), int(x1 * k), int(y0 * k), int(y1 * k)
    ys, xs = np.mgrid[Y0:Y1, X0:X1]
    u, v = (xs - X0) / max(1, X1 - X0 - 1), (ys - Y0) / max(1, Y1 - Y0 - 1)
    c = fn(u, v)
    c = np.clip(c + rng.normal(0, 0.012, c.shape), 0, 1)
    c = cv2.GaussianBlur(c.astype(np.float32), (0, 0), 0.6 * k)
    t[Y0:Y1, X0:X1] = (c[..., ::-1] * 255).astype(np.uint8)


def mix(a, b, w):
    return np.array(a) * (1 - w[..., None]) + np.array(b) * w[..., None]


def palate(u, v):  # pink, deeper red further in; soft ridges across it
    c = mix((0.88, 0.55, 0.57), (0.45, 0.14, 0.17), v ** 1.2)
    ridge = 0.5 + 0.5 * np.cos((v * 6.0 + 0.2 * np.cos((u - 0.5) * 3.0)) * 2 * np.pi)
    return lining(c * (0.9 + 0.12 * ridge[..., None]), v)


def floor_(u, v):
    return lining(mix((0.84, 0.48, 0.5), (0.4, 0.12, 0.14), v ** 1.1) * (1 - 0.12 * np.abs(u - 0.5)[..., None]), v)


def lining(c, v):  # the top of the palate's and floor's boxes: its lips' dark lining (their first two rows of the mesh)
    w = 1 - np.clip((v - 0.1) / 0.24, 0, 1)
    w = w * w * (3 - 2 * w)
    return c * (1 - w[..., None]) + np.array((0.15, 0.09, 0.09)) * w[..., None]


def throat(u, v):
    w = np.clip(1 - np.abs(u - 0.5) * 2, 0, 1)
    return mix((0.4, 0.12, 0.14), (0.06, 0.012, 0.018), w ** 0.6)


def teeth(u, v):  # ivory, a little shaded towards the root
    return mix((0.98, 0.96, 0.9), (0.86, 0.82, 0.74), v ** 1.5)


def lips(u, v):  # the dark lining of its lips, a little pinker inside
    return mix((0.13, 0.09, 0.09), (0.42, 0.22, 0.24), np.clip((v - 0.3) / 0.7, 0, 1))


def tongue(u, v):  # pink, lighter towards its tip, a groove down its middle, rough little papillae
    c = mix((0.84, 0.44, 0.5), (0.97, 0.66, 0.7), v)
    g = np.exp(-((u - 0.5) / 0.07) ** 2)
    pap = rng.rand(*u.shape) * 0.06
    return c * (1 - 0.18 * g[..., None]) * (0.97 + pap[..., None])


fill(896, 960, 0, 62, palate)
fill(960, 1024, 0, 62, floor_)
fill(896, 960, 62, 128, throat)
fill(960, 992, 62, 96, teeth)
fill(960, 992, 96, 128, lips)
fill(992, 1024, 62, 128, tongue)
cv2.imwrite(TEX, t, [cv2.IMWRITE_PNG_COMPRESSION, 9])
print("painted")
