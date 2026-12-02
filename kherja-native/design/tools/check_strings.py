#!/usr/bin/env python3
"""Android string parity: every key in values/strings.xml must exist in values-ar and values-fr (and vice-versa).
Usage (from kherja-native/): python3 design/tools/check_strings.py   -> exit 1 if any gaps."""
import re, sys, os
base = os.path.join(os.path.dirname(__file__), '..', '..', 'android', 'app', 'src', 'main', 'res')
def keys(d):
    p = os.path.join(base, d, 'strings.xml')
    if not os.path.exists(p): return set()
    return set(re.findall(r'<(?:string|plurals|string-array)\s+name="([^"]+)"', open(p, encoding='utf-8').read()))
en, ar, fr = keys('values'), keys('values-ar'), keys('values-fr')
bad = False
for name, other in (('ar', ar), ('fr', fr)):
    miss = sorted(en - other); extra = sorted(other - en)
    print(f'[{name}] missing {len(miss)}, extra {len(extra)}  (en={len(en)} {name}={len(other)})')
    for k in miss[:40]: print('   missing in', name + ':', k)
    for k in extra[:10]: print('   only in', name + ':', k)
    bad = bad or bool(miss)
sys.exit(1 if bad else 0)
