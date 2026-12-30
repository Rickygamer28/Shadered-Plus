"""Doubles a texture's size with a super-resolution network (EDSR x2, OpenCV's dnn_superres; its model:
github.com/Saafke/EDSR_Tensorflow, models/EDSR_x2.pb): sharper than resampling - fine edges and detail kept.
python3 upscale.py IN.png OUT.png EDSR_x2.pb   (in tiles, overlapped, blended)"""
import sys
import numpy as np, cv2

src, out, model = sys.argv[1], sys.argv[2], sys.argv[3]
sr = cv2.dnn_superres.DnnSuperResImpl_create()
sr.readModel(model)
sr.setModel("edsr", 2)
img = cv2.imread(src)
h, w = img.shape[:2]
T, O = 192, 16
res = np.zeros((h * 2, w * 2, 3), np.float32)
wt = np.zeros((h * 2, w * 2, 1), np.float32)
ramp = np.minimum(np.arange(2 * (T + 2 * O)) + 1, np.arange(2 * (T + 2 * O))[::-1] + 1).astype(np.float32)
ramp = np.minimum(ramp, 4 * O) / (4 * O)
for y in range(0, h, T):
    for x in range(0, w, T):
        y0, x0 = max(0, y - O), max(0, x - O)
        y1, x1 = min(h, y + T + O), min(w, x + T + O)
        up = sr.upsample(img[y0:y1, x0:x1]).astype(np.float32)
        wy = ramp[:up.shape[0]] if y0 > 0 and y1 < h else np.ones(up.shape[0], np.float32)
        wx = ramp[:up.shape[1]] if x0 > 0 and x1 < w else np.ones(up.shape[1], np.float32)
        k = np.outer(np.minimum(wy, wy[::-1]) if y0 > 0 and y1 < h else wy, np.minimum(wx, wx[::-1]) if x0 > 0 and x1 < w else wx)[..., None]
        res[2 * y0:2 * y1, 2 * x0:2 * x1] += up * k
        wt[2 * y0:2 * y1, 2 * x0:2 * x1] += k
        print(".", end="", flush=True)
cv2.imwrite(out, np.clip(res / np.maximum(wt, 1e-6), 0, 255).astype(np.uint8))
print(" done")
