#!/usr/bin/env python3
"""Install design/assets_photoreal/photo_*.png into Android (webp), iOS (imageset) and Admin (png).
A higher-resolution original supplied by the owner with the same file name simply replaces the extracted one.
Run: /tmp/venv/bin/python design/tools/install_photoreal.py   (then python3 design/tools/gen_asset_ids.py)"""
import os, json, shutil
from PIL import Image
root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
src = os.path.join(root, 'design', 'assets_photoreal')
and_dir = os.path.join(root, 'android/app/src/main/res/drawable-nodpi'); os.makedirs(and_dir, exist_ok=True)
ios_dir = os.path.join(root, 'ios/Assets.xcassets')
adm_dir = os.path.join(root, 'admin-site/assets/ill'); os.makedirs(adm_dir, exist_ok=True)
n = 0
for f in sorted(os.listdir(src)):
    if not (f.startswith('photo_') and f.endswith('.png')): continue
    name = f[:-4]                                   # photo_car_road
    im = Image.open(os.path.join(src, f)).convert('RGB')
    im.save(os.path.join(and_dir, 'bubu_ill_' + name + '.webp'), 'WEBP', quality=92, method=6)
    pascal = ''.join(p.capitalize() for p in name.split('_'))   # PhotoCarRoad
    d = os.path.join(ios_dir, 'BubuIll_' + pascal + '.imageset'); os.makedirs(d, exist_ok=True)
    shutil.copy(os.path.join(src, f), os.path.join(d, name + '.png'))
    json.dump({'images': [{'idiom': 'universal', 'filename': name + '.png', 'scale': '3x'}], 'info': {'version': 1, 'author': 'xcode'}},
              open(os.path.join(d, 'Contents.json'), 'w'), indent=2)
    shutil.copy(os.path.join(src, f), os.path.join(adm_dir, name + '.png'))
    n += 1
print(n, 'photoreal assets installed')
