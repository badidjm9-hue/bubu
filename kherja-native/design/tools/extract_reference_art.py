#!/usr/bin/env python3
"""Extract the realistic 3D art panels from the approved reference board and upscale them 4x with the
open-source Real-ESRGAN (general-x4v3, BSD-3) ONNX model, run locally (free, no external service).

Usage: /tmp/venv/bin/python design/tools/extract_reference_art.py
Requires: pillow numpy onnxruntime; model at /tmp/sr/sr.onnx
  (curl -L -o /tmp/sr/sr.onnx https://huggingface.co/Samo629/real-esrgan-onnx/resolve/main/realesr-general-x4v3-dynfix.onnx)
Output: design/assets_photoreal/photo_<name>.png (+ raw_<name>.png crops for audit)

These are NOT redrawn: they are pixels of the approved reference, enlarged. Any file the owner later drops into
design/assets_photoreal/ with the same name (higher resolution original) replaces them via install_photoreal.py.
"""
import os, sys
import numpy as np
from PIL import Image
import onnxruntime as ort

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
REF = os.path.join(ROOT, 'design', 'reference', 'bubu-reference.png')
OUT = os.path.join(ROOT, 'design', 'assets_photoreal')
os.makedirs(OUT, exist_ok=True)
sess = ort.InferenceSession('/tmp/sr/sr.onnx', providers=['CPUExecutionProvider'])
im = Image.open(REF).convert('RGB')

# name: (x0, y0, x1, y1) on the 1536x1024 board
REGIONS = {
    'food_panel':     (38, 654, 203, 743),    # Delivery screen: paper bag + drink cup
    'courier_panel':  (38, 856, 207, 973),    # Delivery screen: courier on burgundy scooter
    'parcel_panel':   (239, 656, 403, 741),   # Parcels screen: cardboard box
    'trolley_panel':  (239, 856, 407, 973),   # Parcels screen: parcels on hand truck
    'car_road':       (1216, 233, 1444, 322), # Ride-on-the-way screen: white sedan
    'splash_city':    (36, 366, 240, 553),    # Splash screen: skyline + sedan + blue/burgundy curve
    'tile_car':       (726, 366, 764, 399),   # Home service tiles (small 3D icons)
    'tile_scooter':   (778, 366, 818, 399),
    'tile_parcel':    (833, 366, 872, 399),
    'tile_bag':       (885, 366, 926, 399),
    'driver_banner_car': (1005, 925, 1058, 972),  # Driver home: blue sedan banner
}

def upscale4(img):
    a = np.asarray(img).astype(np.float32) / 255.0
    pad = 8
    a = np.pad(a, ((pad, pad), (pad, pad), (0, 0)), mode='reflect')
    x = np.transpose(a, (2, 0, 1))[None]
    y = sess.run(None, {'input': x})[0][0]
    y = np.clip(np.transpose(y, (1, 2, 0)), 0, 1)
    y = y[pad * 4:-pad * 4, pad * 4:-pad * 4]
    return Image.fromarray((y * 255 + 0.5).astype(np.uint8))

for name, box in REGIONS.items():
    crop = im.crop(box)
    crop.save(os.path.join(OUT, f'raw_{name}.png'))
    up = upscale4(crop)
    up.save(os.path.join(OUT, f'photo_{name}.png'))
    print(name, crop.size, '->', up.size)

# ---- post-process: remove the baked loading spinner + phone-corner artefacts from the splash scene
import cv2
p = os.path.join(OUT, 'photo_splash_city.png')
a = cv2.imread(p)
h, w = a.shape[:2]
mask = np.zeros((h, w), np.uint8)
cv2.circle(mask, (int(w * 0.512), int(h * 0.862)), int(w * 0.075), 255, -1)   # spinner ring
a = cv2.inpaint(a, mask, 9, cv2.INPAINT_TELEA)
trim = 14                                                                       # drop the phone's rounded corner pixels
a = a[trim:h - trim, trim:w - trim]
cv2.imwrite(p, a)
print('splash cleaned', a.shape[1], 'x', a.shape[0])
