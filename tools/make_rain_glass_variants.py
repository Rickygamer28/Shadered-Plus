"""Rain glass's lighter and heavier rain (RainGlassBlock.DROPS), from its own textures:
few drops - only some of its streaks kept (whole bands of columns, each streak running down a band), the rest of the
glass as it is when no drop's there (each pixel's middle value over the animation);
streaming - its drops and a second set of them, the same drops half the animation later and shifted across."""
import numpy as np
from PIL import Image
import random, json, sys

T = 'src/main/resources/assets/skyblocks/textures/block/'
FR = 64

def frames(path):
    a = np.asarray(Image.open(path).convert('RGBA')).astype(np.float32) / 255.0
    return a.reshape(-1, FR, FR, 4)

def save(f, path, ft=2):
    a = (np.clip(f, 0, 1) * 255 + 0.5).astype(np.uint8).reshape(-1, FR, 4)
    Image.fromarray(a, 'RGBA').save(T + path + '.png')
    json.dump({"animation": {"frametime": ft, "interpolate": True}}, open(T + path + '.png.mcmeta', 'w'), indent=2)

def keep_mask(seed=7, share=0.38):
    rnd = random.Random(seed)
    m = np.zeros(FR, np.float32)
    x = 0
    while x < FR:
        w = rnd.randint(3, 6)
        if rnd.random() < share:
            m[x:x + w] = 1.0
        x += w
    # soft edges, a pixel
    s = m.copy()
    s[1:] = np.maximum(s[1:], m[:-1] * 0.5)
    s[:-1] = np.maximum(s[:-1], m[1:] * 0.5)
    return s  # (per column)

def over(top, bottom):
    a = top[..., 3:4] + bottom[..., 3:4] * (1 - top[..., 3:4])
    rgb = (top[..., :3] * top[..., 3:4] + bottom[..., :3] * bottom[..., 3:4] * (1 - top[..., 3:4])) / np.maximum(a, 1e-6)
    return np.concatenate([rgb, a], -1)

def shifted(f, frames_on, dx):
    return np.roll(np.roll(f, frames_on, axis=0), dx, axis=2)

for name in ('rain_glass_overlay', 'rain_glass'):
    f = frames(T + name + '.png')
    m = keep_mask()[None, None, :, None]
    if name == 'rain_glass_overlay':
        few = f.copy()
        few[..., 3:4] = f[..., 3:4] * m  # (the overlay: only drops - those out of the kept bands gone)
    else:
        dry = np.median(f, axis=0, keepdims=True)  # (the glass with no drop on it)
        few = f * m + dry * (1 - m)
    save(few, name + '_few')
    ov = frames(T + 'rain_glass_overlay.png')
    extra = shifted(ov, f.shape[0] // 2, 21)
    heavy = over(extra, f)
    save(heavy, name + '_heavy')
print('ok')
