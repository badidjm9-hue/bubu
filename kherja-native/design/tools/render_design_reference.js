// Renders every Stitch HTML screen to PNG (mobile 390px wide, admin a** 1440px). Needs network for Tailwind CDN + fonts.
const { chromium } = require('playwright'); const fs = require('fs'); const path = require('path');
const root = path.resolve(__dirname, '..', '..', 'design-reference');
(async () => {
  const b = await chromium.launch();
  const files = fs.readdirSync(path.join(root, 'screens')).filter(f => f.endsWith('.html')).sort();
  for (const f of files) {
    const n = f.replace('.html', ''); const admin = /^a\d/.test(n);
    const p = await b.newPage({ viewport: admin ? { width: 1440, height: 900 } : { width: 390, height: 844 }, deviceScaleFactor: admin ? 1 : 2 });
    await p.goto('file://' + path.join(root, 'screens', f), { waitUntil: 'networkidle', timeout: 60000 }).catch(() => {});
    await p.waitForTimeout(1200);
    await p.screenshot({ path: path.join(root, 'png', n + '.png'), fullPage: true }).catch(e => console.log('FAIL', n, e.message.slice(0, 60)));
    await p.close();
  }
  await b.close(); console.log('rendered', files.length);
})();
