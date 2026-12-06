#!/usr/bin/env python3
"""iOS consistency check: (1) every BubuIcon/BubuIllustration/BubuIc_*/BubuIll_* name referenced in Swift exists
as an imageset in ios/Assets.xcassets; (2) every L("key") used exists in Localizable.xcstrings with en/ar/fr.
Dynamic keys (L("a.\\(x)")) are expanded for known enums where listed in DYNAMIC. Usage: python3 design/tools/check_ios_assets.py"""
import json, os, re, sys
root = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', 'ios'))
swift = []
for d, _, fs in os.walk(os.path.join(root, 'KHERJA')):
    swift += [os.path.join(d, f) for f in fs if f.endswith('.swift')]
assets = {n[:-9] for n in os.listdir(os.path.join(root, 'Assets.xcassets')) if n.endswith('.imageset')}
pascal = lambda s: ''.join(p[:1].upper() + p[1:] for p in s.split('_'))
cat = json.load(open(os.path.join(root, 'KHERJA/Localizable.xcstrings'), encoding='utf-8'))['strings']
DYNAMIC = {'ride.tier.': ['economy', 'comfort', 'moto'], 'payment.method.': ['cash', 'digital'],
           'payment.status.': ['pending', 'paid', 'failed', 'refunded'], 'delivery.status.': ['created','searching','matched','picked_up','in_transit','delivered','cancelled','failed','placed','confirmed','preparing','ready'],
           'driver.approval.': [], 'driver.documents.': [], 'driver.trip.next_': [], 'trip.status.': [],
           'driver.commission.source.': ['ride', 'trip', 'parcel', 'goods', 'goods_delivery', 'food_order']}
# Stitch Material Symbols: a legacy/alias name resolves through BubuSymbolAlias (Design/BubuTheme.swift) to MS_<Pascal> (or MS_<Pascal>Fill).
_theme = open(os.path.join(root, 'KHERJA/Design/BubuTheme.swift'), encoding='utf-8').read()
ALIAS = dict(re.findall(r'"([a-z0-9_]+)":\s*"([a-z0-9_]+)"', _theme[_theme.index('enum BubuSymbolAlias'):_theme.index('enum BubuAssets')]))
def icon_ok(n):
    sym = ALIAS.get(n, n)
    return ('MS_' + pascal(sym)) in assets or ('BubuIc_' + pascal(n)) in assets
missing_assets, missing_keys = set(), set()
icon_re = re.compile(r'(?:BubuIcon|GlassIconTile|GlassIconButton|BubuIllustration)\(\s*"([a-z0-9_]+)"')
lab_re = re.compile(r'\b(icon|leadingIcon|trailingIcon|illustration|actionIcon|tint)\s*:\s*"([a-z0-9_]+)"')
menu_re = re.compile(r'(?:menuLink|navRow|link|row|summaryRow)\(\s*"([a-z0-9_]+)"')
art_re = re.compile(r'(?:art|photoPanel|hubCard\(photo:|PageInfo\(art:)\(?\s*"([a-z0-9_]+)"')
direct = re.compile(r'"(BubuIc_[A-Za-z0-9]+|BubuIll_[A-Za-z0-9]+)"')
l_re = re.compile(r'\bL\("([^"\\]+)"\)')
# BUBU AI keys are also passed around as plain literals (failure / voice-problem / row keys resolved with L(key) in the UI).
ai_lit = re.compile(r'"((?:ai|sr|rt|mem|sd)\.[a-z0-9_]+)"')
ldyn = re.compile(r'\bL\("([^"\\]*)\\\(')
kinds = {'ic': 'BubuIc_', 'ill': 'BubuIll_'}
for f in swift:
    t = open(f, encoding='utf-8').read()
    base = os.path.basename(f)
    for m in icon_re.finditer(t):
        n = m.group(1)
        if 'BubuIllustration(' in m.group(0):
            if 'BubuIll_' + pascal(n) not in assets: missing_assets.add(('BubuIll_' + pascal(n), base))
        elif not icon_ok(n): missing_assets.add(('MS_' + pascal(ALIAS.get(n, n)), base))
    for m in lab_re.finditer(t):
        k, n = m.groups()
        if k == 'tint': continue
        if k == 'illustration':
            if 'BubuIll_' + pascal(n) not in assets: missing_assets.add(('BubuIll_' + pascal(n), base))
        elif not icon_ok(n): missing_assets.add(('MS_' + pascal(ALIAS.get(n, n)), base))
    for m in menu_re.finditer(t):
        if not icon_ok(m.group(1)): missing_assets.add(('MS_' + pascal(ALIAS.get(m.group(1), m.group(1))), base))
    for m in art_re.finditer(t):
        if 'BubuIll_' + pascal(m.group(1)) not in assets: missing_assets.add(('BubuIll_' + pascal(m.group(1)), base))
    for m in direct.finditer(t):
        if m.group(1) not in assets: missing_assets.add((m.group(1), base))
    for m in l_re.finditer(t):
        k = m.group(1)
        v = cat.get(k, {}).get('localizations', {})
        if not all(l in v and v[l].get('stringUnit', {}).get('value') for l in ('en', 'ar', 'fr')): missing_keys.add((k, base))
    for m in ai_lit.finditer(t):
        k = m.group(1)
        v = cat.get(k, {}).get('localizations', {})
        if not all(l in v and v[l].get('stringUnit', {}).get('value') for l in ('en', 'ar', 'fr')): missing_keys.add((k, base))
    for m in ldyn.finditer(t):
        pre = m.group(1)
        if pre not in DYNAMIC: missing_keys.add((pre + '<dynamic>', base))
for pre, vals in DYNAMIC.items():
    for v in vals:
        if pre + v not in cat: missing_keys.add((pre + v, 'dynamic'))
print('swift files:', len(swift), 'imagesets:', len(assets))
for a, f in sorted(missing_assets): print('MISSING ASSET', a, 'in', f)
for k, f in sorted(missing_keys): print('MISSING KEY', k, 'in', f)
print('RESULT:', 'FAIL' if (missing_assets or missing_keys) else 'PASS')
sys.exit(1 if (missing_assets or missing_keys) else 0)
