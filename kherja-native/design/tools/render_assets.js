// Renders every SVG under design/assets to transparent PNGs under design/assets/png.
// Icons -> 256x256, illustrations -> 1024x1024, scenes -> 2x viewBox.
// Usage: node render_assets.js [filterSubstring]
const fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const A = path.join(__dirname, '..', 'assets');
const OUT = path.join(A, 'png');
fs.mkdirSync(OUT, { recursive: true });
const filter = process.argv[2] || '';

function jobs() {
  const j = [];
  for (const f of fs.readdirSync(path.join(A, 'icons')).filter(f => f.endsWith('.svg')).sort())
    j.push({ src: path.join(A, 'icons', f), out: f.replace('.svg', '.png'), w: 256, h: 256 });
  for (const f of fs.readdirSync(path.join(A, 'illustrations')).filter(f => f.endsWith('.svg')).sort()) {
    const svg = fs.readFileSync(path.join(A, 'illustrations', f), 'utf8');
    const m = svg.match(/viewBox="0 0 (\d+) (\d+)"/);
    const vw = +m[1], vh = +m[2];
    if (f.startsWith('scene_')) j.push({ src: path.join(A, 'illustrations', f), out: f.replace('.svg', '.png'), w: vw * 2, h: vh * 2 });
    else j.push({ src: path.join(A, 'illustrations', f), out: f.replace('.svg', '.png'), w: 1024, h: 1024 });
  }
  return j.filter(x => x.out.includes(filter));
}

(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ deviceScaleFactor: 1 });
  let n = 0;
  for (const job of jobs()) {
    let svg = fs.readFileSync(job.src, 'utf8').replace(/<\?xml[^>]*\?>/, '');
    svg = svg.replace(/<svg([^>]*?)\swidth="[^"]*"/, '<svg$1').replace(/<svg([^>]*?)\sheight="[^"]*"/, '<svg$1');
    await page.setViewportSize({ width: job.w, height: job.h });
    await page.setContent(`<!doctype html><html><head><style>html,body{margin:0;padding:0;background:transparent}svg{display:block;width:${job.w}px;height:${job.h}px}</style></head><body>${svg}</body></html>`);
    await page.screenshot({ path: path.join(OUT, job.out), omitBackground: true, clip: { x: 0, y: 0, width: job.w, height: job.h } });
    n++;
  }
  await browser.close();
  console.log('rendered', n, 'PNGs ->', OUT);
})();
