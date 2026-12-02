// Shared helpers for hand-authored soft-3D SVG illustrations.
const REG = {};
const f = n => (Math.round(n * 100) / 100).toString();
const stops = s => s.map(([o, c, op]) => `<stop offset="${o}" stop-color="${c}"${op !== undefined ? ` stop-opacity="${op}"` : ''}/>`).join('');
const lg = (id, s, x1 = 0, y1 = 0, x2 = 0, y2 = 1) => `<linearGradient id="${id}" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}">${stops(s)}</linearGradient>`;
const lgu = (id, s, x1, y1, x2, y2) => `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${x1}" y1="${y1}" x2="${x2}" y2="${y2}">${stops(s)}</linearGradient>`;
const rg = (id, s, cx = .5, cy = .5, r = .5, fx, fy) => `<radialGradient id="${id}" cx="${cx}" cy="${cy}" r="${r}"${fx !== undefined ? ` fx="${fx}" fy="${fy}"` : ''}>${stops(s)}</radialGradient>`;
const blur = (id, sd) => `<filter id="${id}" filterUnits="userSpaceOnUse" x="-1500" y="-1500" width="5000" height="5000" color-interpolation-filters="sRGB"><feGaussianBlur stdDeviation="${sd}"/></filter>`;
const BLURS = blur('b1', 1) + blur('b2', 2) + blur('b4', 4) + blur('b8', 8) + blur('b12', 12) + blur('b20', 20);
const shadow = (cx, cy, rx, ry, op = .38, col = '#16245F') => `<ellipse cx="${cx}" cy="${cy}" rx="${rx}" ry="${ry}" fill="${col}" opacity="${op}" filter="url(#b12)"/>`;
const svg = (w, h, defs, body) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">\n<defs>\n${BLURS}\n${defs}\n</defs>\n${body}\n</svg>\n`;

// ---------- Wheel (shared by car & scooter) ----------
const wheelDefs = (p = 'wh') => rg(p + 'Tire', [[0, '#3A4466'], [.7, '#1A2140'], [1, '#0B0F22']], .45, .4, .65)
  + lg(p + 'Rim', [[0, '#FFFFFF'], [.5, '#CBD3E6'], [1, '#7C88A8']], 0, 0, 1, 1)
  + rg(p + 'Hub', [[0, '#FFFFFF'], [1, '#8D99B8']], .35, .3, .8);
function wheel(cx, cy, r, p = 'wh', rot = 0) {
  let spokes = '';
  for (let i = 0; i < 5; i++) {
    const a = rot + i * 72;
    spokes += `<path d="M-4 0 L-7 -${f(r * .66)} L7 -${f(r * .66)} L4 0Z" transform="rotate(${a})" fill="#8E9AB8"/>`;
  }
  return `<g transform="translate(${cx} ${cy})">
<circle r="${r}" fill="url(#${p}Tire)"/>
<circle r="${f(r * .86)}" fill="none" stroke="#2B3558" stroke-width="2"/>
<circle r="${f(r * .66)}" fill="url(#${p}Rim)"/>
<circle r="${f(r * .66)}" fill="none" stroke="#6F7C9E" stroke-width="1.6"/>
<circle r="${f(r * .5)}" fill="#1A2140" opacity=".92"/>
${spokes.replace(/#8E9AB8/g, '#D5DCEC')}
<circle r="${f(r * .5)}" fill="none" stroke="#E8EDF8" stroke-width="2.4" opacity=".9"/>
<circle r="${f(r * .16)}" fill="url(#${p}Hub)"/>
<path d="M${f(-r * .8)} ${f(-r * .35)} A${f(r * .88)} ${f(r * .88)} 0 0 1 ${f(-r * .2)} ${f(-r * .84)}" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" opacity=".35" filter="url(#b1)"/>
</g>`;
}

// ---------- Sedan (side / slight 3-4) ----------
const BODY = 'M50 342C42 328 42 296 60 286C72 280 100 272 130 266L168 252C190 246 205 222 232 192C244 178 258 170 280 168L342 168C372 170 396 196 416 228C440 232 462 246 468 272C473 292 473 328 466 342C463 348 458 350 450 350L66 350C58 350 53 347 50 342Z';
const PAINT = {
  white: { top: '#FFFFFF', mid: '#EDF1FB', low: '#B9C6E6', dark: '#6E7DB0', line: '#7F8DBA', roof: '#FFFFFF' },
  blue: { top: '#6FA6FF', mid: '#1B6BFF', low: '#0434A6', dark: '#021A66', line: '#021A66', roof: '#5A98FF' },
};
function carDefs(p, k = 'c') {
  const c = PAINT[p];
  return lg(k + 'Body', [[0, c.top], [.38, c.mid], [.82, c.low], [1, c.dark]])
    + lg(k + 'Side', [[0, '#fff', .35], [.35, '#fff', 0], [.75, '#0A1650', .0], [1, '#0A1650', .22]], 0, 0, 1, 0)
    + lg(k + 'Glass', [[0, '#9FC0F5'], [.45, '#4F76C8'], [1, '#1D2F72']])
    + lg(k + 'Head', [[0, '#FFFFFF'], [1, '#9CC4FF']], 0, 0, 1, 1)
    + lg(k + 'Tail', [[0, '#FF5A7E'], [1, '#85003F']], 0, 0, 0, 1)
    + lg(k + 'Rock', [[0, '#0A1650', 0], [1, '#0A1650', .45]])
    + `<clipPath id="${k}Clip"><path d="${BODY}"/></clipPath>`
    + wheelDefs(k + 'w');
}
function car(p = 'white', k = 'c') {
  const c = PAINT[p];
  return `<g>
<ellipse cx="262" cy="381" rx="226" ry="13" fill="#0F1A55" opacity=".42" filter="url(#b12)"/>
<ellipse cx="132" cy="380" rx="50" ry="6" fill="#050A22" opacity=".55" filter="url(#b4)"/>
<ellipse cx="392" cy="380" rx="50" ry="6" fill="#050A22" opacity=".55" filter="url(#b4)"/>
<path d="${BODY}" fill="url(#${k}Body)"/>
<g clip-path="url(#${k}Clip)">
  <rect x="40" y="160" width="440" height="200" fill="url(#${k}Side)"/>
  <rect x="40" y="318" width="440" height="40" fill="url(#${k}Rock)"/>
  <ellipse cx="132" cy="336" rx="52" ry="50" fill="#0A1030" opacity=".92"/>
  <ellipse cx="392" cy="336" rx="52" ry="50" fill="#0A1030" opacity=".92"/>
  <path d="M82 336a50 48 0 0 1 100 0" fill="none" stroke="#000" stroke-opacity=".35" stroke-width="6" filter="url(#b2)" transform="translate(0 -2)"/>
  <path d="M342 336a50 48 0 0 1 100 0" fill="none" stroke="#000" stroke-opacity=".35" stroke-width="6" filter="url(#b2)" transform="translate(0 -2)"/>
  <!-- shoulder crease & highlights -->
  <path d="M214 254L458 262" stroke="#fff" stroke-width="3" opacity="${p === 'white' ? .85 : .45}" stroke-linecap="round" filter="url(#b1)"/>
  <path d="M214 259L458 267" stroke="${c.dark}" stroke-width="3" opacity=".28" stroke-linecap="round" filter="url(#b2)"/>
  <path d="M68 284C100 274 130 268 168 256" stroke="#fff" stroke-width="7" opacity=".75" stroke-linecap="round" filter="url(#b2)" fill="none"/>
  <path d="M262 172L340 172" stroke="#fff" stroke-width="5" opacity=".7" stroke-linecap="round" filter="url(#b2)"/>
  <path d="M416 232C440 236 458 250 464 270" stroke="#fff" stroke-width="5" opacity=".5" stroke-linecap="round" fill="none" filter="url(#b2)"/>
  <ellipse cx="300" cy="300" rx="120" ry="26" fill="#fff" opacity="${p === 'white' ? .3 : .16}" filter="url(#b12)"/>
</g>
<!-- door seams, handles -->
<g fill="none" stroke="${c.line}" stroke-opacity=".5" stroke-width="1.6" stroke-linecap="round">
  <path d="M208 240L202 346"/><path d="M300 238V346"/><path d="M398 240L404 342"/>
</g>
<rect x="262" y="250" width="26" height="6" rx="3" fill="${c.low}" opacity=".85"/>
<rect x="262" y="249" width="26" height="3" rx="1.5" fill="#fff" opacity=".7"/>
<rect x="352" y="252" width="26" height="6" rx="3" fill="${c.low}" opacity=".85"/>
<rect x="352" y="251" width="26" height="3" rx="1.5" fill="#fff" opacity=".7"/>
<!-- glass -->
<path d="M208 236L242 195C248 187 258 183 272 183L296 183L296 236Z" fill="url(#${k}Glass)"/>
<path d="M304 183L340 183C362 185 380 208 392 236L304 236Z" fill="url(#${k}Glass)"/>
<path d="M222 232L248 197C252 192 258 190 266 190L276 190L252 232Z" fill="#fff" opacity=".38"/>
<path d="M312 190L338 190C350 192 358 204 366 218L336 218Z" fill="#fff" opacity=".28"/>
<path d="M208 236L242 195C248 187 258 183 272 183L340 183C362 185 380 208 392 236" fill="none" stroke="${p === 'white' ? '#C9D3EE' : '#0A2C8A'}" stroke-width="3" stroke-linejoin="round"/>
<path d="M300 183V236" stroke="${p === 'white' ? '#D8E0F4' : '#0A2C8A'}" stroke-width="8"/>
<path d="M300 186V234" stroke="#fff" stroke-opacity=".5" stroke-width="2"/>
<!-- mirror -->
<path d="M216 242C206 238 194 240 192 247C198 253 210 254 220 251Z" fill="url(#${k}Body)"/>
<path d="M198 245C204 243 210 244 214 246" stroke="#fff" stroke-width="2" opacity=".8" fill="none" stroke-linecap="round"/>
<!-- lights & bumpers -->
<path d="M54 292C70 283 96 278 114 278L116 290C98 294 76 300 56 306Z" fill="url(#${k}Head)" stroke="${c.line}" stroke-opacity=".35"/>
<path d="M64 292C78 287 92 284 104 283" stroke="#fff" stroke-width="3" stroke-linecap="round" fill="none"/>
<path d="M56 318C70 314 108 312 124 314L122 330C104 333 70 335 54 331Z" fill="#141B3C" opacity=".88"/>
<path d="M62 322C80 319 104 318 116 319" stroke="#7B87AD" stroke-width="2" fill="none" stroke-linecap="round" opacity=".7"/>
<path d="M440 248C456 252 466 264 468 286L450 286C450 272 446 260 436 252Z" fill="url(#${k}Tail)"/>
<path d="M444 254C454 258 460 264 462 272" stroke="#fff" stroke-width="2" opacity=".6" fill="none" stroke-linecap="round"/>
<path d="M60 340H462" stroke="#0A1030" stroke-opacity=".28" stroke-width="3" stroke-linecap="round"/>
${wheel(132, 336, 43, k + 'w', 10)}
${wheel(392, 336, 43, k + 'w', 40)}
</g>`;
}

module.exports = { REG, svg, lg, lgu, rg, blur, BLURS, shadow, wheel, wheelDefs, car, carDefs, f, stops };
