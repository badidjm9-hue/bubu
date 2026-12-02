// Builds contact_sheet_icons.png and contact_sheet_illustrations.png on #E6EBFD with names under each item.
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const A = path.join(__dirname, '..', 'assets');
const which = process.argv[2] || 'all';
const subset = process.argv[3] || ''; // optional name filter (comma separated) for review sheets
const tile = (inner, name, size, glass) => `<div class="c" style="width:${size + 24}px"><div class="t${glass ? ' g' : ''}" style="width:${size}px;height:${size}px">${inner}</div><div class="n">${name}</div></div>`;
const inline = (f, size) => fs.readFileSync(f, 'utf8').replace(/<svg([^>]*?)\swidth="[^"]*"/, '<svg$1').replace(/<svg([^>]*?)\sheight="[^"]*"/, '<svg$1').replace('<svg ', `<svg style="width:${size}px;height:${size}px;display:block" `);
function page(items, cols, out, W) {
  return `<!doctype html><html><head><style>
body{margin:0;background:#E6EBFD;font-family:Inter,Helvetica,Arial,sans-serif;width:${W}px;padding:20px;box-sizing:border-box}
.grid{display:flex;flex-wrap:wrap;gap:14px}
.c{display:flex;flex-direction:column;align-items:center;gap:6px}
.t{display:flex;align-items:center;justify-content:center}
.g{background:linear-gradient(145deg,#F6F7FF,#EBEEFD);border-radius:22px;border:1px solid #fff;box-shadow:0 6px 16px rgba(60,90,200,.14);}
.n{font-size:11px;color:#101A3C;text-align:center;word-break:break-all}
h2{margin:18px 0 8px;color:#101A3C;font-size:15px}
</style></head><body>${items}</body></html>`;
}
(async () => {
  const browser = await chromium.launch();
  const p = await browser.newPage({ deviceScaleFactor: 1 });
  const filt = subset ? subset.split(',') : null;
  if (which === 'icons' || which === 'all') {
    const dir = path.join(A, 'icons');
    let files = fs.readdirSync(dir).filter(f => f.endsWith('.svg')).sort();
    if (filt) files = files.filter(f => filt.includes(f.replace(/^ic_|\.svg$/g, '')));
    const html = page(`<div class="grid">${files.map(f => tile(inline(path.join(dir, f), 56), f.replace(/^ic_|\.svg$/g, ''), 76, true)).join('')}</div>`, 0, '', 1500);
    await p.setViewportSize({ width: 1500, height: 800 });
    await p.setContent(html);
    await p.screenshot({ path: path.join(A, filt ? 'review_icons.png' : 'contact_sheet_icons.png'), fullPage: true });
  }
  if (which === 'ill' || which === 'all') {
    const dir = path.join(A, 'illustrations');
    let files = fs.readdirSync(dir).filter(f => f.endsWith('.svg') && !f.startsWith('scene_')).sort();
    if (filt) files = files.filter(f => filt.includes(f.replace(/^ill_|\.svg$/g, '')));
    const size = filt && filt.length <= 4 ? 460 : 280;
    const scenes = filt ? [] : fs.readdirSync(dir).filter(f => f.startsWith('scene_')).sort();
    let html = `<div class="grid">${files.map(f => tile(inline(path.join(dir, f), size), f.replace(/^ill_|\.svg$/g, ''), size, true)).join('')}</div>`;
    if (scenes.length) html += `<h2>Scenes</h2><div class="grid">${scenes.map(f => { const s = fs.readFileSync(path.join(dir, f), 'utf8'); const m = s.match(/viewBox="0 0 (\d+) (\d+)"/); const h = 420, w = Math.round(h * m[1] / m[2]); return `<div class="c"><div class="t g" style="width:${w}px;height:${h}px;overflow:hidden">${inline(path.join(dir, f), 1).replace('width:1px;height:1px', `width:${w}px;height:${h}px`)}</div><div class="n">${f}</div></div>`; }).join('')}</div>`;
    const W = size === 460 ? 2000 : 1560;
    await p.setViewportSize({ width: W, height: 800 });
    await p.setContent(page(html, 0, '', W));
    await p.screenshot({ path: path.join(A, filt ? 'review_ill.png' : 'contact_sheet_illustrations.png'), fullPage: true });
  }
  await browser.close();
})();
