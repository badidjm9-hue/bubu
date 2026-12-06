#!/usr/bin/env python3
"""icon-512 (passenger, driver) from design-reference/images/bubu_logo_aqua.jpg: crop inside the glass squircle (Play masks the corners itself),
upscale to 512. Driver = same + the steering-wheel badge from android/.../ic_bubu_fg_driver.xml (same geometry, bottom-end)."""
import json, os, pathlib, subprocess
from PIL import Image
D = pathlib.Path(__file__).resolve().parents[1]; R = D.parents[1]
out = D / "assets"
src = Image.open(R / "design-reference/images/bubu_logo_aqua.jpg").convert("RGB")
l, t, r, b = 216, 220, 808, 808; ins = int(0.085 * (r - l))
crop = src.crop((l + ins, t + ins, r - ins, b - ins)).resize((512, 512), Image.LANCZOS)
crop.convert("RGBA").save(out / "icon-512-passenger.png")
badge = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512" width="512" height="512" style="position:absolute;left:0;top:0">'
 '<g transform="translate(402 402) scale(7.1)"><circle r="9.5" fill="#fff"/><circle r="7.8" fill="#001F27"/><circle r="4.8" fill="none" stroke="#fff" stroke-width="1.5"/>'
 '<circle r="1.4" fill="#fff"/><path d="M-4.6,-.8 H4.6 M0,1.2 V4.6" stroke="#fff" stroke-width="1.3" fill="none"/></g></svg>')
html = f'<body style="margin:0;position:relative;width:512px;height:512px"><img src="file://{out}/icon-512-passenger.png" style="position:absolute;left:0;top:0">{badge}</body>'
(out / "_i.html").write_text(html)
js = "const {chromium}=require('playwright');(async()=>{const b=await chromium.launch();const p=await b.newPage({viewport:{width:512,height:512}});await p.goto('file://'+process.argv[2]);await p.screenshot({path:process.argv[3]});await b.close()})()"
(out / "_i.js").write_text(js)
subprocess.check_call(["node", str(out / "_i.js"), str(out / "_i.html"), str(out / "icon-512-driver.png")],
                      env={**os.environ, "NODE_PATH": subprocess.check_output(["npm", "root", "-g"]).decode().strip()})
(out / "_i.html").unlink(); (out / "_i.js").unlink()
for n in ("icon-512-passenger.png", "icon-512-driver.png"):
    im = Image.open(out / n).convert("RGBA"); im.save(out / n)
    print(n, im.size, im.mode, "alpha", im.getchannel("A").getextrema())
