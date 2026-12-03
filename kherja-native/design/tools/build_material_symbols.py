#!/usr/bin/env python3
"""Install the exact Material Symbols (Outlined, weight 400, Apache-2.0) that the Stitch designs use, for all platforms.
Source: npm package @material-symbols/svg-400 unpacked at /tmp/ms/pkg/package  (npm pack @material-symbols/svg-400)
Outputs:
  android/app/src/main/res/drawable/ms_<name>.xml / ms_<name>_fill.xml  (VectorDrawable, tint in Compose)
  android/.../ui/glass/BubuSymbolIds.kt                                  (typed ids; Paparazzi cannot resolve by name)
  ios/Assets.xcassets/MS_<Pascal>[Fill].imageset                         (SVG, template rendering, preserves vector)
  admin-site/assets/symbols/<name>[-fill].svg                            (currentColor)
Usage: python3 design/tools/build_material_symbols.py [extra_name ...]
"""
import os, re, sys, glob, json
root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
src = '/tmp/ms/pkg/package/outlined'
names = set()
for f in glob.glob(os.path.join(root, 'design/stitch_reference/html/*.html')):
    names |= set(re.findall(r'<span[^>]*class="[^"]*material-symbols-outlined[^"]*"[^>]*>\s*([a-z0-9_]+)\s*</span>', open(f, encoding='utf-8', errors='ignore').read()))
# extras the redesign needs beyond the 70 Stitch frames (flows Stitch did not draw)
names |= set('arrow_back arrow_forward chevron_left chevron_right close check add remove search filter_list tune delete lock language share star favorite history receipt_long visibility_off help info error cancel done done_all schedule timer map directions_car two_wheeler local_shipping inventory_2 restaurant payments account_balance_wallet person home notifications settings logout edit camera_alt photo_camera upload_file description verified_user location_on my_location navigation call chat support_agent warning'.split())
names |= set(sys.argv[1:])
res = os.path.join(root, 'android/app/src/main/res/drawable'); os.makedirs(res, exist_ok=True)
ios = os.path.join(root, 'ios/Assets.xcassets')
adm = os.path.join(root, 'admin-site/assets/symbols'); os.makedirs(adm, exist_ok=True)
ids, missing = [], []
# Not in the npm package build: standard Material Icons 24x24 'auto_awesome' (sparkles) path, and honest aliases.
EXTRA24 = {'auto_awesome': 'M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z'}
ALIASES = {'camera_alt': 'photo_camera', 'cloud_queue': 'cloud', 'done': 'check', 'smartphone': 'phone_android', 'assistant': 'auto_awesome'}
def pascal(n): return ''.join(p.capitalize() for p in n.split('_'))
for n in sorted(names):
    if n in ALIASES: continue
    if n in EXTRA24:
        key = n; d = EXTRA24[n]
        open(os.path.join(res, f'ms_{key}.xml'), 'w').write('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n'
            f'    <path android:fillColor="#FF000000" android:pathData="{d}"/>\n</vector>\n')
        ids.append(key)
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24"><path d="{d}"/></svg>'
        iset = os.path.join(ios, f'MS_{pascal(n)}.imageset'); os.makedirs(iset, exist_ok=True); open(os.path.join(iset, key + '.svg'), 'w').write(svg)
        json.dump({'images': [{'filename': key + '.svg', 'idiom': 'universal'}], 'info': {'author': 'xcode', 'version': 1}, 'properties': {'preserves-vector-representation': True, 'template-rendering-intent': 'template'}}, open(os.path.join(iset, 'Contents.json'), 'w'), indent=2)
        open(os.path.join(adm, key + '.svg'), 'w').write(svg.replace('<svg ', '<svg fill="currentColor" '))
        continue
    for fill in (False, True):
        fn = os.path.join(src, n + ('-fill' if fill else '') + '.svg')
        if not os.path.exists(fn):
            if not fill: missing.append(n)
            continue
        svg = open(fn, encoding='utf-8').read()
        d = re.findall(r'<path d="([^"]+)"', svg)
        key = n + ('_fill' if fill else '')
        # Android VectorDrawable (viewBox "0 -960 960 960" -> shift by +960)
        paths = ''.join(f'\n        <path android:fillColor="#FF000000" android:pathData="{p}"/>' for p in d)
        open(os.path.join(res, f'ms_{key}.xml'), 'w').write(
            '<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="24dp" android:height="24dp" android:viewportWidth="960" android:viewportHeight="960">\n'
            f'    <group android:translateY="960">{paths}\n    </group>\n</vector>\n')
        ids.append(key)
        # iOS SVG imageset
        iset = os.path.join(ios, f'MS_{pascal(n)}{"Fill" if fill else ""}.imageset'); os.makedirs(iset, exist_ok=True)
        open(os.path.join(iset, key + '.svg'), 'w').write(svg)
        json.dump({'images': [{'filename': key + '.svg', 'idiom': 'universal'}], 'info': {'author': 'xcode', 'version': 1},
                   'properties': {'preserves-vector-representation': True, 'template-rendering-intent': 'template'}}, open(os.path.join(iset, 'Contents.json'), 'w'), indent=2)
        # admin SVG (currentColor, scalable)
        open(os.path.join(adm, key.replace('_fill', '-fill') + '.svg'), 'w').write(re.sub(r'width="48" height="48"', 'width="24" height="24" fill="currentColor"', svg))
import shutil
for a, t in ALIASES.items():                      # alias = same glyph under the Stitch name
    for suf in ('', '_fill'):
        if os.path.exists(os.path.join(res, f'ms_{t}{suf}.xml')):
            shutil.copy(os.path.join(res, f'ms_{t}{suf}.xml'), os.path.join(res, f'ms_{a}{suf}.xml')); ids.append(a + suf)
kt = ['// GENERATED by design/tools/build_material_symbols.py — DO NOT EDIT BY HAND.', 'package dz.kherja.app.ui.glass', '', 'import dz.kherja.app.R', '',
      'object BubuSymbolIds {', '    val ids: Map<String, Int> = mapOf(']
kt += [f'        "{k}" to R.drawable.ms_{k},' for k in ids] + ['    )', '}']
open(os.path.join(root, 'android/app/src/main/java/dz/kherja/app/ui/glass/BubuSymbolIds.kt'), 'w').write('\n'.join(kt) + '\n')
print(len(ids), 'symbol ids;', 'not in package (aliased/handcrafted):', [m for m in missing if m not in ALIASES and m not in EXTRA24], 'aliases:', ALIASES)
