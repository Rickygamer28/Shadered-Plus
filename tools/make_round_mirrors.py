"""The round mirror's frames (RoundMirrorBlock.FRAME): each one's block model, its face's texture (seen when the mirror
isn't drawn live: far off, or mirrors switched off) and the block states. 0 gold ring (the original texture), 1 silver,
2 dark wood, 3 gold sunburst, 4 bathroom oval with bulbs. Run from the repository root: python3 tools/make_round_mirrors.py"""
import json, math
import numpy as np, cv2

A = "src/main/resources/assets/skyblocks/"
gold = cv2.imread(A + "textures/block/round_mirror.png", cv2.IMREAD_UNCHANGED)  # (BGRA)


def glass(x, y):
    # (pale blue glass, a diagonal sheen - as the gold one's)
    s = abs((x - y) * 0.7071) < 1.6
    return (235, 216, 196) if s else (214, 192, 170)


def save(name, img):
    cv2.imwrite(A + "textures/block/%s.png" % name, img)


def circle_frame(ring_col_light, ring_col_dark, inner):
    img = np.zeros((16, 16, 4), np.uint8)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if r > 8.05:
                continue
            if r > inner:
                t = ((x - y) / 16.0 + 1) / 2  # (lit from the top left)
                c = [int(ring_col_dark[i] + (ring_col_light[i] - ring_col_dark[i]) * (1 - t)) for i in range(3)]
            else:
                c = glass(x, y)
            img[y, x] = (*c, 255)
    return img


silver = circle_frame((250, 246, 240), (150, 140, 130), 6.6)
wood = circle_frame((40, 70, 110), (18, 30, 52), 5.8)
# the wood's grain: a darker pixel here and there
for y in range(16):
    for x in range(16):
        r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
        if 5.8 < r <= 8.05 and (x * 7 + y * 3) % 5 == 0:
            wood[y, x, :3] = (wood[y, x, :3] * 0.8).astype(np.uint8)
sun = np.zeros((16, 16, 4), np.uint8)
for y in range(16):
    for x in range(16):
        dx, dy = x + 0.5 - 8, y + 0.5 - 8
        r = math.hypot(dx, dy)
        a = math.atan2(dy, dx)
        u = a / (2 * math.pi) * 24
        i = round(u)
        off = abs(u - i)
        length = 8.05 if i % 2 == 0 else 6.8
        if r < 4.3:
            sun[y, x] = (*glass(x, y), 255)
        elif r < 5.0 or (r <= length and off < 0.42 - 0.3 * (r - 5.0) / (length - 5.0)):
            t = ((x - y) / 16.0 + 1) / 2
            sun[y, x] = (int(30 + 60 * (1 - t)), int(110 + 110 * (1 - t)), int(170 + 80 * (1 - t)), 255)
oval = np.zeros((16, 16, 4), np.uint8)
bulbs = [((math.cos((k + 0.5) * math.pi / 4) * 5.4 * 0.94 + 8), (math.sin((k + 0.5) * math.pi / 4) * 7.5 * 0.94 + 8)) for k in range(8)]
for y in range(16):
    for x in range(16):
        ex, ey = (x + 0.5 - 8) / 5.76, (y + 0.5 - 8) / 7.52
        r = math.hypot(ex, ey)
        if r > 1.02:
            continue
        if r > 0.86:
            t = ((x - y) / 16.0 + 1) / 2
            c = (int(150 + 100 * (1 - t)), int(145 + 100 * (1 - t)), int(140 + 105 * (1 - t)))
            if min(math.hypot(x + 0.5 - bx, y + 0.5 - by) for bx, by in bulbs) < 0.9:
                c = (150, 225, 255)
        else:
            c = glass(x, y)
        oval[y, x] = (*c, 255)

save("round_mirror_silver", silver)
save("round_mirror_wood", wood)
save("round_mirror_sunburst", sun)
save("round_mirror_oval", oval)

base = json.load(open(A + "models/block/round_mirror.json"))


def model(name, front, rim, rows=None):
    m = json.loads(json.dumps(base))
    m["textures"] = {"particle": "skyblocks:block/" + front, "front": "skyblocks:block/" + front, "rim": rim}
    if rows is not None:
        # (its own outline: one strip of pixels a row, as wide as its shape is there; row 0 the bottom)
        proto = m["elements"][0]
        els = []
        for y0, (x0, x1) in rows:
            e = json.loads(json.dumps(proto))
            e["from"], e["to"] = [x0, y0, 0], [x1, y0 + 1, 1]
            v = 15 - y0
            e["faces"]["south"]["uv"] = [x0, v, x1, v + 1]
            e["faces"]["north"]["uv"] = [x1, v, x0, v + 1]
            e["faces"]["up"]["uv"] = [x0, 0, x1, 1]
            e["faces"]["down"]["uv"] = [x0, 0, x1, 1]
            els.append(e)
        m["elements"] = els
    json.dump(m, open(A + "models/block/%s.json" % name, "w"), indent=1)


def rows_of(img):
    out = []
    for y0 in range(16):
        row = img[15 - y0, :, 3] > 0
        xs = np.where(row)[0]
        if len(xs):
            out.append((y0, (int(xs.min()), int(xs.max()) + 1)))
    return out


model("round_mirror_silver", "round_mirror_silver", "minecraft:block/iron_block")
model("round_mirror_wood", "round_mirror_wood", "minecraft:block/dark_oak_planks")
model("round_mirror_sunburst", "round_mirror_sunburst", "minecraft:block/gold_block")
model("round_mirror_oval", "round_mirror_oval", "minecraft:block/iron_block", rows_of(oval))
names = ["round_mirror", "round_mirror_silver", "round_mirror_wood", "round_mirror_sunburst", "round_mirror_oval"]
variants = {}
for facing, rot in (("south", 0), ("west", 90), ("north", 180), ("east", 270)):
    for f, n in enumerate(names):
        v = {"model": "skyblocks:block/" + n}
        if rot:
            v["y"] = rot
        variants["facing=%s,frame=%d" % (facing, f)] = v
json.dump({"variants": variants}, open(A + "blockstates/round_mirror.json", "w"), indent=2)
print("round mirror frames made")
