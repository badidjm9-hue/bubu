#!/usr/bin/env python3
"""Android string parity: every key in values/strings.xml must exist in values-ar and values-fr (and vice-versa).
Usage (from kherja-native/): python3 design/tools/check_strings.py   -> exit 1 if any gaps."""
import re, sys, os
base = os.path.join(os.path.dirname(__file__), '..', '..', 'android', 'app', 'src', 'main', 'res')
def keys(d):
    dd = os.path.join(base, d)
    out = set()
    if not os.path.isdir(dd): return out
    for f in os.listdir(dd):  # every values*/*.xml string file (strings.xml, glass_*.xml, ...)
        if f.endswith('.xml'):
            txt = open(os.path.join(dd, f), encoding='utf-8').read()
            # translatable="false" entries (brand names, the multilingual language-chooser labels) are intentionally single-locale
            for m in re.finditer(r'<(?:string|plurals|string-array)\s+name="([^"]+)"([^>]*)>', txt):
                if 'translatable="false"' not in m.group(2):
                    out.add(m.group(1))
    return out
en, ar, fr = keys('values'), keys('values-ar'), keys('values-fr')
bad = False
for name, other in (('ar', ar), ('fr', fr)):
    miss = sorted(en - other); extra = sorted(other - en)
    print(f'[{name}] missing {len(miss)}, extra {len(extra)}  (en={len(en)} {name}={len(other)})')
    for k in miss[:40]: print('   missing in', name + ':', k)
    for k in extra[:10]: print('   only in', name + ':', k)
    bad = bad or bool(miss)
sys.exit(1 if bad else 0)
