#!/usr/bin/env python3
"""Generate the BUBU 3D glossy-glass icon set (SVG) from the Material Symbols glyphs already in admin-site/assets/symbols.
Each icon = a volumetric glass tile (gradient body, rim light, specular highlight, soft ground shadow) with the embossed glyph.
Usage: python3 design/tools/gen_icons3d.py   ->  design/icons3d/svg/<name>.svg (+ preview.html)
"""
import os, re, sys
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
SYM = os.path.join(ROOT, 'admin-site/assets/symbols')
POP = os.environ.get('POP') == '1'
OUT = os.path.join(ROOT, 'design/icons3d/svg_pop' if POP else 'design/icons3d/svg'); os.makedirs(OUT, exist_ok=True)
# name -> (symbol, tone)
ICONS = {
 'home': ('home', 'green'), 'trips': ('directions_car', 'green'), 'deliveries': ('local_shipping', 'green'), 'profile': ('person', 'green'),
 'wallet': ('account_balance_wallet', 'green'), 'bell': ('notifications', 'amber'), 'shield': ('verified_user', 'green'), 'star': ('star', 'amber'),
 'pin': ('location_on', 'orange'), 'moto': ('two_wheeler', 'green'), 'ai': ('auto_awesome', 'violet'), 'sos': ('warning', 'red'),
 'mic': ('mic', 'green'), 'send': ('send', 'green'), 'call': ('call', 'green'), 'chat': ('chat', 'green'),
 'settings': ('settings', 'slate'), 'language': ('language', 'slate'), 'payments': ('payments', 'green'), 'support': ('support_agent', 'slate'),
 'logout': ('logout', 'red'), 'history': ('history', 'green'), 'favorite': ('favorite', 'orange'), 'receipt': ('receipt_long', 'green'),
 'parcel': ('inventory_2', 'amber'), 'food': ('restaurant', 'orange'), 'lock': ('lock', 'slate'), 'camera': ('photo_camera', 'green'), 'check': ('check_circle', 'green'), 'women': ('face_3', 'violet'),
}
TONES = {  # top, mid, bottom, rim, glyph_shadow
 'green':  ('#7BF2C0', '#2FCB88', '#0A7A50', '#C9FFE8', '#05402A'),
 'amber':  ('#FFD98A', '#F4A93A', '#B8680B', '#FFF0CC', '#5C3300'),
 'orange': ('#FFC27A', '#FA9E26', '#B25E00', '#FFE6C2', '#552B00'),
 'violet': ('#CDBBFF', '#A98CFB', '#5B3FC4', '#EFE8FF', '#251466'),
 'red':    ('#FF9E96', '#F0594D', '#A12019', '#FFD9D5', '#4D0A06'),
 'slate':  ('#9FB6B0', '#5F7A72', '#2B3C37', '#DCEBE6', '#0E1815'),
 'pv':     ('#A99BFF', '#6F55F7', '#3A22B8', '#E5DFFF', '#170B66'),
 'lime':   ('#E4FF9E', '#C7F25E', '#84A81B', '#F4FFD0', '#3A4D05'),
 'pink':   ('#FFB3D1', '#F0609A', '#B02A63', '#FFE0EE', '#5A0F30'),
}
# Fresh Pop re-tones the Night/Aqua set: green -> violet, amber -> lime (ink glyph), orange/violet -> pink
POP_TONE = {'green': 'pv', 'amber': 'lime', 'orange': 'pink', 'violet': 'lime'}
INK_TONES = {'lime'}
def glyph_path(sym):
    for cand in (sym + '-fill.svg', sym + '.svg'):
        p = os.path.join(SYM, cand)
        if os.path.exists(p):
            s = open(p).read(); d = re.search(r'<path d="([^"]+)"', s).group(1)
            vb = re.search(r'viewBox="([^"]+)"', s).group(1).split()
            return d, [float(x) for x in vb]
    return None, None
def svg(name, sym, tone):
    d, vb = glyph_path(sym)
    if not d: return None
    if POP: tone = POP_TONE.get(tone, tone)
    t, m, b, rim, gs = TONES[tone]
    glyph_top, glyph_bot = ('#2B2560', '#1E1A3C') if tone in INK_TONES else ('#FFFFFF', '#E6FFF4')
    vx, vy, vw, vh = vb; k = 46 / max(vw, vh)  # glyph box 46 px
    gx = 48 - vw * k / 2 - vx * k; gy = 45 - vh * k / 2 - vy * k
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="192" height="192" viewBox="0 0 96 96">
<defs>
 <linearGradient id="body" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{t}"/><stop offset=".55" stop-color="{m}"/><stop offset="1" stop-color="{b}"/></linearGradient>
 <linearGradient id="rim" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{rim}" stop-opacity=".95"/><stop offset=".5" stop-color="{rim}" stop-opacity=".08"/><stop offset="1" stop-color="{rim}" stop-opacity=".45"/></linearGradient>
 <linearGradient id="spec" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".62"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>
 <radialGradient id="glow" cx=".5" cy="1" r=".75"><stop offset="0" stop-color="{t}" stop-opacity=".55"/><stop offset="1" stop-color="{t}" stop-opacity="0"/></radialGradient>
 <linearGradient id="gl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{glyph_top}"/><stop offset="1" stop-color="{glyph_bot}"/></linearGradient>
 <filter id="blur" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="3"/></filter>
 <filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation=".7"/></filter>
 <clipPath id="tile"><rect x="10" y="8" width="76" height="76" rx="24"/></clipPath>
</defs>
<ellipse cx="48" cy="88" rx="30" ry="5" fill="#000" opacity=".45" filter="url(#blur)"/>
<rect x="10" y="8" width="76" height="76" rx="24" fill="url(#body)"/>
<g clip-path="url(#tile)">
 <rect x="10" y="8" width="76" height="76" fill="url(#glow)"/>
 <ellipse cx="48" cy="16" rx="38" ry="22" fill="url(#spec)"/>
</g>
<rect x="10.8" y="8.8" width="74.4" height="74.4" rx="23.2" fill="none" stroke="url(#rim)" stroke-width="1.6"/>
<g transform="translate({gx:.2f},{gy:.2f}) scale({k:.4f})">
 <path d="{d}" fill="{gs}" opacity=".55" transform="translate(0,{1.8/k:.1f})" filter="url(#soft)"/>
 <path d="{d}" fill="url(#gl)"/>
</g>
</svg>'''
made = []
for name, (sym, tone) in ICONS.items():
    s = svg(name, sym, tone)
    if s is None: print('missing glyph', sym); continue
    open(os.path.join(OUT, name + '.svg'), 'w').write(s); made.append(name)
cells = ''.join(f'<figure><img src="{"svg_pop" if POP else "svg"}/{n}.svg" width="96" height="96"><figcaption>{n}</figcaption></figure>' for n in made)
open(os.path.join(ROOT, 'design/icons3d/preview_pop.html' if POP else 'design/icons3d/preview.html'), 'w').write(f'<!doctype html><meta charset="utf-8"><body style="margin:0;background:#0E1210;color:#A9BDB5;font:12px Inter,sans-serif"><div style="display:grid;grid-template-columns:repeat(7,1fr);gap:18px;padding:24px;max-width:820px;margin:auto">{cells}</div><style>figure{{margin:0;text-align:center}}</style>')
print(len(made), 'icons')
