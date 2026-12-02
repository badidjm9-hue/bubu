const L = require('./ill_lib');
const { REG, svg, lg, rg, car, carDefs, f } = L;
function rnd(seed) { return () => { seed |= 0; seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
function skyline(w, baseY, seed, minH, maxH, color, op, minW = 40, maxW = 90, id = 'a') {
  const r = rnd(seed); let x = -20, s = '';
  while (x < w + 20) {
    const bw = minW + r() * (maxW - minW), bh = minH + r() * (maxH - minH), top = r();
    let shape;
    if (top < .25) shape = `M${f(x)} ${baseY}V${f(baseY - bh)}L${f(x + bw)} ${f(baseY - bh - 18)}V${baseY}Z`;
    else if (top < .4) shape = `M${f(x)} ${baseY}V${f(baseY - bh)}H${f(x + bw * .3)}V${f(baseY - bh - 30)}H${f(x + bw * .7)}V${f(baseY - bh)}H${f(x + bw)}V${baseY}Z`;
    else shape = `M${f(x)} ${baseY}V${f(baseY - bh + 8)}Q${f(x)} ${f(baseY - bh)} ${f(x + 8)} ${f(baseY - bh)}H${f(x + bw - 8)}Q${f(x + bw)} ${f(baseY - bh)} ${f(x + bw)} ${f(baseY - bh + 8)}V${baseY}Z`;
    s += `<path d="${shape}" fill="${color}"/><path d="${shape}" fill="url(#win${id})"/><path d="${shape}" fill="url(#shade${id})"/>`;
    x += bw + 2 + r() * 14;
  }
  return `<g opacity="${op}">${s}</g>`;
}
const tree = (x, y, s, c1, c2) => `<g transform="translate(${x} ${y}) scale(${s})"><rect x="-3" y="-8" width="6" height="30" rx="3" fill="#8DA2D6" opacity=".6"/><circle cx="0" cy="-26" r="26" fill="${c1}"/><circle cx="-16" cy="-12" r="18" fill="${c1}"/><circle cx="16" cy="-12" r="18" fill="${c1}"/><circle cx="-6" cy="-34" r="12" fill="${c2}" opacity=".7"/></g>`;
const sceneDefs = (id, w, h) => lg('sky' + id, [[0, '#DCE7FF'], [.45, '#EAF1FF'], [1, '#F6F8FF']])
  + `<pattern id="win${id}" width="12" height="16" patternUnits="userSpaceOnUse"><rect x="2" y="3" width="7" height="9" rx="1.500" fill="#fff" opacity=".28"/></pattern>`
  + lg('shade' + id, [[0, '#fff', .28], [.6, '#fff', 0], [1, '#10205F', .08]], 0, 0, 1, 0)
  + lg('haze' + id, [[0, '#F4F7FF', 0], [1, '#F4F7FF', .95]])
  + lg('road' + id, [[0, '#DCE5F8'], [1, '#B9C7E8']])
  + lg('grass' + id, [[0, '#CFE4E4'], [1, '#BDD7DD']])
  + carDefs('white', 's');
const road = (id, w, y0, h) => `<rect x="0" y="${y0}" width="${w}" height="${h}" fill="url(#road${id})"/>
<rect x="0" y="${y0 - 26}" width="${w}" height="30" fill="url(#grass${id})" opacity=".8"/>
<path d="M0 ${y0 + 4}H${w}" stroke="#fff" stroke-opacity=".7" stroke-width="3"/>`;

// ---------- scene_city_car 1200x600 ----------
{
  const W = 1200, H = 600, id = 'a';
  let lanes = '';
  for (let i = 0; i < 9; i++) lanes += `<rect x="${-40 + i * 160}" y="${H - 66}" width="86" height="8" rx="4" fill="#fff" opacity=".8"/>`;
  REG.scene_city_car = svg(W, H, sceneDefs(id, W, H) + rg('glowA', [[0, '#fff', .9], [1, '#fff', 0]]),
    `<rect width="${W}" height="${H}" fill="url(#sky${id})"/>
<ellipse cx="900" cy="120" rx="320" ry="110" fill="url(#glowA)"/>
<ellipse cx="260" cy="80" rx="200" ry="50" fill="#fff" opacity=".55" filter="url(#b12)"/>
${skyline(W, 380, 7, 130, 260, '#C3D3F6', .55, 50, 110)}
${skyline(W, 392, 21, 90, 200, '#A9BFEF', .6, 44, 90)}
<rect x="0" y="260" width="${W}" height="140" fill="url(#haze${id})"/>
${skyline(W, 404, 33, 50, 130, '#92ADE6', .7, 36, 80)}
${tree(70, 410, 1.1, '#BFDCD8', '#A9CFCB')}${tree(150, 414, .8, '#C9E2DE', '#B2D4D0')}${tree(1130, 410, 1.2, '#BFDCD8', '#A9CFCB')}${tree(1040, 414, .85, '#C9E2DE', '#B2D4D0')}
${road(id, W, 410, H - 410)}
<rect x="0" y="352" width="${W}" height="60" fill="url(#haze${id})" opacity=".6"/>
${lanes}
<g transform="translate(560 112) scale(.98)">${car('white', 's')}</g>
<rect x="0" y="${H - 60}" width="${W}" height="60" fill="url(#haze${id})" opacity=".0"/>`);
}

// ---------- scene_splash 900x1600 ----------
{
  const W = 900, H = 1600, id = 'b';
  let lanes = '';
  for (let i = 0; i < 6; i++) { const y = 1130 + i * i * 14 + i * 46; const sc = .5 + i * .22; lanes += `<path d="M${450 - 8 * sc} ${y}H${450 + 8 * sc}L${450 + 12 * sc} ${y + 50 * sc}H${450 - 12 * sc}Z" fill="#fff" opacity=".75"/>`; }
  REG.scene_splash = svg(W, H, sceneDefs(id, W, H)
    + lg('swB', [[0, '#3F86FF'], [1, '#032A86']], 0, 0, 1, 1) + lg('swR', [[0, '#C2175B'], [1, '#6A0032']], 0, 0, 1, 1)
    + rg('bub', [[0, '#9DC2FF', .9], [.7, '#4A8BFF', .55], [1, '#1B6BFF', .35]], .35, .3, .75),
    `<rect width="${W}" height="${H}" fill="url(#sky${id})"/>
<circle cx="800" cy="70" r="140" fill="url(#bub)"/><circle cx="760" cy="30" r="40" fill="#fff" opacity=".35" filter="url(#b8)"/>
<ellipse cx="170" cy="330" rx="230" ry="46" fill="#fff" opacity=".7" filter="url(#b12)"/><ellipse cx="700" cy="560" rx="260" ry="40" fill="#fff" opacity=".6" filter="url(#b12)"/>
${skyline(W, 1010, 4, 220, 520, '#C3D3F6', .55, 50, 100)}
${skyline(W, 1030, 12, 150, 380, '#A9BFEF', .6, 44, 90)}
<rect x="0" y="780" width="${W}" height="280" fill="url(#haze${id})"/>
${skyline(W, 1046, 25, 80, 230, '#92ADE6', .7, 40, 84)}
${tree(60, 1054, 1.8, '#BFDCD8', '#A9CFCB')}${tree(840, 1050, 2, '#BFDCD8', '#A9CFCB')}${tree(720, 1056, 1.3, '#C9E2DE', '#B2D4D0')}
${road(id, W, 1050, H - 1050)}
<rect x="0" y="980" width="${W}" height="90" fill="url(#haze${id})" opacity=".55"/>
${lanes}
<g transform="translate(6 700) scale(1.72)">${car('white', 's')}</g>
<path d="M0 1380C180 1420 340 1510 420 1600H0Z" fill="url(#swB)"/>
<path d="M0 1230C230 1280 470 1440 600 1600H430C350 1510 180 1420 0 1380Z" fill="url(#swR)"/>
<path d="M0 1384C180 1424 340 1514 424 1600" stroke="#fff" stroke-opacity=".6" stroke-width="4" fill="none"/>
<path d="M0 1236C230 1286 470 1446 604 1600" stroke="#fff" stroke-opacity=".55" stroke-width="3" fill="none"/>
<path d="M0 1300C140 1330 280 1390 360 1460" stroke="#fff" stroke-opacity=".3" stroke-width="10" fill="none" stroke-linecap="round" filter="url(#b4)"/>`);
}
