const L = require('./ill_lib');
const { REG, svg, lg, lgu, rg, shadow, wheel, wheelDefs, f } = L;
const { box, BOXDEFS } = require('./ill_heroes');
const arc = (cx, cy, r, a1, a2) => {
  const p = a => [cx + r * Math.cos(a * Math.PI / 180), cy + r * Math.sin(a * Math.PI / 180)];
  const [x1, y1] = p(a1), [x2, y2] = p(a2);
  return `M${f(x1)} ${f(y1)}A${r} ${r} 0 ${Math.abs(a2 - a1) > 180 ? 1 : 0} 1 ${f(x2)} ${f(y2)}`;
};
const sparkle = (x, y, s, c = '#fff', o = 1) => `<path d="M${x} ${y - s}C${x + s * .12} ${y - s * .12} ${x + s * .12} ${y - s * .12} ${x + s} ${y}C${x + s * .12} ${y + s * .12} ${x + s * .12} ${y + s * .12} ${x} ${y + s}C${x - s * .12} ${y + s * .12} ${x - s * .12} ${y + s * .12} ${x - s} ${y}C${x - s * .12} ${y - s * .12} ${x - s * .12} ${y - s * .12} ${x} ${y - s}Z" fill="${c}" opacity="${o}"/>`;
const BLUE_G = (id) => lg(id, [[0, '#6FA8FF'], [.5, '#1B6BFF'], [1, '#0436B0']], 0, 0, 1, 1);

// ---- parcels_stack ----
REG.parcels_stack = svg(512, 512, BOXDEFS, `${shadow(256, 440, 200, 20, .4)}
<g transform="translate(176 346) scale(.52)">${box('s1', { label: false })}</g>
<g transform="translate(336 350) scale(.52)">${box('s2', { label: true })}</g>
<g transform="translate(256 222) scale(.47)">${box('s3', { tape: true, label: false })}</g>`);

// ---- food_bag ----
REG.food_bag = svg(512, 512,
  lg('fbFront', [[0, '#E9BE8A'], [1, '#C58E55']], 0, 0, 1, 1) + lg('fbSide', [[0, '#C18A52'], [1, '#98652F']], 0, 0, 1, 1)
  + lg('fbFold', [[0, '#F3D2A6'], [1, '#D7A66F']]) + rg('fbSt', [[0, '#F0527F'], [1, '#85003F']], .35, .3, .8)
  + lg('fbCup', [[0, '#E8366F'], [.5, '#A00C4B'], [1, '#5E002E']], 0, 0, 1, 0) + lg('fbLid', [[0, '#FFFFFF'], [1, '#CAD3EA']], 0, 0, 0, 1),
  `${shadow(256, 442, 215, 17, .4)}
<path d="M168 168C166 92 286 92 284 168" fill="none" stroke="#9A6A38" stroke-width="12" stroke-linecap="round"/>
<path d="M168 168C166 92 286 92 284 168" fill="none" stroke="#D9AA73" stroke-width="7" stroke-linecap="round"/>
<path d="M290 188L344 174L350 402Q350 416 336 420L296 432Z" fill="url(#fbSide)" stroke="#98652F" stroke-width="8" stroke-linejoin="round"/>
<path d="M112 188H290L298 420Q298 434 284 434H122Q108 434 108 420Z" fill="url(#fbFront)" stroke="#C58E55" stroke-width="8" stroke-linejoin="round"/>
<path d="M104 150H290L346 138L352 176L290 192H112Z" fill="url(#fbFold)" stroke="#E2B785" stroke-width="8" stroke-linejoin="round"/>
<path d="M112 188H292" stroke="#7A4E22" stroke-opacity=".35" stroke-width="3"/>
<path d="M118 164H280" stroke="#fff" stroke-opacity=".5" stroke-width="4" stroke-linecap="round"/>
<path d="M120 214H280" stroke="#fff" stroke-opacity=".35" stroke-width="10" stroke-linecap="round" filter="url(#b4)"/>
<circle cx="204" cy="306" r="46" fill="#000" opacity=".2" filter="url(#b4)" transform="translate(3 5)"/>
<circle cx="204" cy="306" r="46" fill="url(#fbSt)" stroke="#fff" stroke-width="5"/>
<path d="M204 332C184 318 178 308 178 298C178 290 184 284 191 284C197 284 202 288 204 292C206 288 211 284 217 284C224 284 230 290 230 298C230 308 224 318 204 332Z" fill="#fff"/>
<path d="M176 332V420" stroke="#fff" stroke-opacity=".28" stroke-width="3" stroke-linecap="round"/>
<path d="M418 118L432 214" stroke="#85003F" stroke-width="12" stroke-linecap="round"/><path d="M418 118L424 168" stroke="#fff" stroke-width="12" stroke-linecap="round" stroke-dasharray="14 14"/>
<ellipse cx="410" cy="266" rx="62" ry="14" fill="#000" opacity=".18" filter="url(#b4)" transform="translate(0 10)"/>
<path d="M352 264H468L452 426Q451 440 438 440H382Q369 440 368 426Z" fill="url(#fbCup)"/>
<path d="M358 312H462L458 352H362Z" fill="#fff" opacity=".92"/>
<circle cx="410" cy="332" r="12" fill="#075BFF"/>
<path d="M368 270L378 430" stroke="#fff" stroke-opacity=".4" stroke-width="6" stroke-linecap="round" filter="url(#b2)"/>
<rect x="344" y="244" width="132" height="28" rx="14" fill="url(#fbLid)"/><rect x="354" y="228" width="112" height="24" rx="12" fill="url(#fbLid)"/>
<path d="M356 252H462" stroke="#fff" stroke-width="4" stroke-linecap="round"/>
`);

// ---- wallet ----
REG.wallet = svg(512, 512,
  BLUE_G('wlBody') + lg('wlBack', [[0, '#0A47CF'], [1, '#032A86']]) + lg('wlCard', [[0, '#E8366F'], [1, '#85003F']], 0, 0, 1, 1)
  + lg('wlCard2', [[0, '#FFFFFF'], [1, '#D9E3FA']], 0, 0, 1, 1) + lg('wlGold', [[0, '#FFE9A8'], [1, '#D8A93A']], 0, 0, 1, 1)
  + lg('wlTab', [[0, '#2F78FF'], [1, '#0436B0']]) + lg('wlMetal', [[0, '#FFFFFF'], [1, '#8D99B8']], 0, 0, 1, 1),
  `${shadow(256, 438, 205, 18, .42)}
<g transform="rotate(7 300 180)"><rect x="150" y="96" width="230" height="140" rx="18" fill="url(#wlCard2)" stroke="#fff" stroke-width="2"/><rect x="150" y="124" width="230" height="22" fill="#B7C6EA" opacity=".6"/></g>
<g transform="rotate(-8 250 190)"><rect x="124" y="108" width="236" height="144" rx="20" fill="#000" opacity=".22" filter="url(#b4)" transform="translate(4 8)"/>
<rect x="124" y="108" width="236" height="144" rx="20" fill="url(#wlCard)"/>
<rect x="124" y="108" width="236" height="144" rx="20" fill="none" stroke="#fff" stroke-opacity=".4" stroke-width="2"/>
<rect x="146" y="140" width="46" height="36" rx="8" fill="url(#wlGold)"/><path d="M146 158H192M169 140V176" stroke="#B88A24" stroke-width="2" opacity=".6"/>
<circle cx="326" cy="226" r="20" fill="#fff" opacity=".35"/><circle cx="344" cy="226" r="20" fill="#fff" opacity=".25"/>
<path d="M146 214H236" stroke="#fff" stroke-opacity=".7" stroke-width="6" stroke-linecap="round"/>
<path d="M140 120C190 112 250 112 330 124" stroke="#fff" stroke-width="5" opacity=".5" fill="none" stroke-linecap="round" filter="url(#b2)"/></g>
<rect x="66" y="212" width="380" height="228" rx="48" fill="url(#wlBack)"/>
<rect x="66" y="192" width="380" height="236" rx="48" fill="url(#wlBody)"/>
<path d="M66 240C66 212 88 192 114 192H398C424 192 446 212 446 240V262H66Z" fill="#fff" opacity=".16"/>
<path d="M92 222C150 204 330 200 420 214" stroke="#fff" stroke-width="7" opacity=".6" fill="none" stroke-linecap="round" filter="url(#b2)"/>
<rect x="84" y="210" width="344" height="200" rx="36" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="2.500" stroke-dasharray="10 8"/>
<path d="M92 404C150 424 360 424 420 404" stroke="#021E66" stroke-opacity=".45" stroke-width="10" fill="none" filter="url(#b4)"/>
<rect x="352" y="278" width="118" height="84" rx="34" fill="#000" opacity=".3" filter="url(#b4)" transform="translate(2 6)"/>
<rect x="352" y="278" width="118" height="84" rx="34" fill="url(#wlTab)" stroke="#6FA8FF" stroke-width="3"/>
<circle cx="404" cy="320" r="17" fill="url(#wlMetal)" stroke="#fff" stroke-width="2"/><circle cx="404" cy="320" r="7" fill="#1A2A66"/>
<path d="M368 290C384 284 420 284 448 292" stroke="#fff" stroke-width="4" opacity=".5" fill="none" stroke-linecap="round"/>
`);

// ---- map_pin ----
REG.map_pin = svg(512, 512,
  rg('mpBody', [[0, '#FF6E9A'], [.35, '#C2175B'], [.75, '#85003F'], [1, '#4A0024']], .36, .3, .85)
  + rg('mpInner', [[0, '#FFFFFF'], [.7, '#F0E1EA'], [1, '#C9A9BC']], .45, .35, .7)
  + rg('mpRing', [[0, '#1B6BFF', .0], [.6, '#1B6BFF', .0], [.8, '#1B6BFF', .3], [1, '#1B6BFF', 0]]),
  `<ellipse cx="256" cy="450" rx="150" ry="34" fill="url(#mpRing)"/>
<ellipse cx="256" cy="452" rx="112" ry="22" fill="none" stroke="#1B6BFF" stroke-opacity=".28" stroke-width="3"/>
${shadow(262, 454, 70, 11, .55)}
<path d="M256 458C256 458 138 334 138 226A118 118 0 0 1 374 226C374 334 256 458 256 458Z" fill="url(#mpBody)"/>
<path d="M256 458C256 458 138 334 138 226A118 118 0 0 1 374 226C374 334 256 458 256 458Z" fill="none" stroke="#FF8FB1" stroke-opacity=".45" stroke-width="3"/>
<path d="M166 262C150 190 190 118 262 112" stroke="#fff" stroke-width="12" opacity=".55" fill="none" stroke-linecap="round" filter="url(#b4)"/>
<path d="M340 300C326 340 296 380 262 420" stroke="#2A0016" stroke-width="22" opacity=".35" fill="none" stroke-linecap="round" filter="url(#b8)"/>
<circle cx="256" cy="228" r="58" fill="#2A0016" opacity=".5" filter="url(#b4)" transform="translate(0 6)"/>
<circle cx="256" cy="228" r="56" fill="url(#mpInner)"/>
<circle cx="256" cy="228" r="56" fill="none" stroke="#6A0032" stroke-opacity=".35" stroke-width="3"/>
<path d="M222 214A38 38 0 0 1 262 192" stroke="#fff" stroke-width="7" fill="none" stroke-linecap="round" opacity=".9"/>
`);

// ---- hand_truck_parcels ----
REG.hand_truck_parcels = svg(512, 512,
  BOXDEFS + lg('htRail', [[0, '#6FA8FF'], [.5, '#1B6BFF'], [1, '#0436B0']], 0, 0, 1, 0) + lg('htPlate', [[0, '#3C86FF'], [1, '#0A3FB5']]) + wheelDefs('ht'),
  `${shadow(270, 446, 196, 16, .42)}
<g transform="translate(300 332) scale(.5)">${box('h1', { label: true })}</g>
<g transform="translate(300 232) scale(.42)">${box('h2', { label: false })}</g>
<path d="M156 78V400" stroke="#032A86" stroke-width="22" stroke-linecap="round"/>
<path d="M156 78V400" stroke="url(#htRail)" stroke-width="16" stroke-linecap="round"/>
<path d="M150 90V380" stroke="#fff" stroke-opacity=".45" stroke-width="3" stroke-linecap="round"/>
<path d="M156 86C156 58 130 52 96 58" stroke="#032A86" stroke-width="18" stroke-linecap="round" fill="none"/>
<path d="M156 86C156 62 132 58 98 62" stroke="url(#htRail)" stroke-width="13" stroke-linecap="round" fill="none"/>
<rect x="82" y="46" width="36" height="22" rx="11" fill="#161C38"/>
<path d="M156 170H214M156 260H214" stroke="#85003F" stroke-width="10" stroke-linecap="round" opacity=".0"/>
<path d="M158 412H388" stroke="#032A86" stroke-width="22" stroke-linecap="round"/>
<path d="M158 410H388" stroke="url(#htPlate)" stroke-width="16" stroke-linecap="round"/>
<path d="M170 405H378" stroke="#fff" stroke-opacity=".5" stroke-width="3" stroke-linecap="round"/>
${wheel(190, 408, 42, 'ht', 10)}
`);

// ---- driver_wheel ----
REG.driver_wheel = svg(512, 512,
  lgu('dwRing', [[0, '#4A5680'], [.5, '#1A2140'], [1, '#080C20']], 80, 60, 400, 420)
  + rg('dwHub', [[0, '#5F9BFF'], [.55, '#075BFF'], [1, '#032A86']], .35, .3, .85)
  + lg('dwKey', [[0, '#FFFFFF'], [.5, '#CFD7EA'], [1, '#7D89AA']], 0, 0, 1, 1) + lg('dwFob', [[0, '#E8366F'], [1, '#6A0032']], 0, 0, 1, 1),
  `${shadow(250, 452, 190, 17, .4)}
<g transform="translate(-6 -22) rotate(-8 256 256)">
<ellipse cx="256" cy="272" rx="190" ry="168" fill="none" stroke="#000" stroke-opacity=".25" stroke-width="48" filter="url(#b8)" transform="translate(6 18)"/>
<path d="M256 272L90 244M256 272L422 244M256 272V430" stroke="#05081A" stroke-width="46" stroke-linecap="round"/>
<path d="M256 272L90 244M256 272L422 244M256 272V430" stroke="url(#dwRing)" stroke-width="40" stroke-linecap="round"/>
<ellipse cx="256" cy="260" rx="186" ry="162" fill="none" stroke="#05081A" stroke-width="52"/>
<ellipse cx="256" cy="260" rx="186" ry="162" fill="none" stroke="url(#dwRing)" stroke-width="44"/>
<path d="M92 240A188 164 0 0 1 250 100" stroke="#fff" stroke-width="7" opacity=".4" fill="none" stroke-linecap="round" filter="url(#b1)"/>
<ellipse cx="256" cy="272" rx="72" ry="62" fill="#02051A"/>
<ellipse cx="256" cy="268" rx="68" ry="58" fill="url(#dwHub)"/>
<ellipse cx="256" cy="268" rx="68" ry="58" fill="none" stroke="#9DC2FF" stroke-opacity=".6" stroke-width="3"/>
<path d="M214 252A44 36 0 0 1 266 226" stroke="#fff" stroke-width="8" fill="none" stroke-linecap="round" opacity=".75"/>
<circle cx="256" cy="272" r="12" fill="#fff" opacity=".9"/>
</g>
<g transform="rotate(28 410 400)">
<rect x="372" y="372" width="76" height="104" rx="26" fill="#000" opacity=".28" filter="url(#b4)" transform="translate(4 6)"/>
<rect x="372" y="372" width="76" height="104" rx="26" fill="url(#dwFob)"/>
<rect x="372" y="372" width="76" height="104" rx="26" fill="none" stroke="#fff" stroke-opacity=".4" stroke-width="2"/>
<circle cx="410" cy="422" r="16" fill="#fff" opacity=".9"/><circle cx="410" cy="422" r="7" fill="#85003F"/>
<path d="M386 388C398 382 424 382 436 388" stroke="#fff" stroke-width="5" opacity=".55" fill="none" stroke-linecap="round"/>
<path d="M410 372V316" stroke="#7D89AA" stroke-width="10" stroke-linecap="round"/>
<path d="M410 372V322" stroke="url(#dwKey)" stroke-width="7" stroke-linecap="round"/>
<path d="M410 330h14M410 342h10" stroke="#7D89AA" stroke-width="5" stroke-linecap="round"/>
</g>
`);

// ---- shield_check ----
const SH = 'M256 56L424 118V248C424 362 350 432 256 470C162 432 88 362 88 248V118Z';
REG.shield_check = svg(512, 512,
  lg('shOut', [[0, '#6FA8FF'], [.5, '#1B6BFF'], [1, '#0436B0']], 0, 0, 1, 1) + lg('shIn', [[0, '#3F86FF'], [1, '#0A3FB5']])
  + lg('shChk', [[0, '#FFFFFF'], [1, '#D6E4FF']]) + `<clipPath id="shClip"><path d="${SH}"/></clipPath>`,
  `${shadow(256, 466, 150, 16, .42)}
<path d="${SH}" fill="url(#shOut)"/>
<path d="${SH}" fill="none" stroke="#9DC2FF" stroke-width="4" stroke-opacity=".8"/>
<g transform="translate(256 262) scale(.84) translate(-256 -262)"><path d="${SH}" fill="url(#shIn)" stroke="#032A86" stroke-opacity=".5" stroke-width="3"/></g>
<g clip-path="url(#shClip)"><path d="M70 90L300 40L120 300Z" fill="#fff" opacity=".2"/><path d="M256 470C350 432 424 362 424 248V300C424 400 350 440 256 480Z" fill="#021E66" opacity=".3"/></g>
<path d="M176 262L236 322L342 196" stroke="#021E66" stroke-opacity=".5" stroke-width="44" stroke-linecap="round" stroke-linejoin="round" fill="none" filter="url(#b4)" transform="translate(0 10)"/>
<path d="M176 262L236 322L342 196" stroke="url(#shChk)" stroke-width="40" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
<path d="M182 256L236 308" stroke="#fff" stroke-width="8" stroke-linecap="round" opacity=".7" fill="none"/>
<path d="M120 150C150 120 210 100 262 96" stroke="#fff" stroke-width="10" opacity=".5" fill="none" stroke-linecap="round" filter="url(#b2)"/>
${sparkle(404, 92, 22, '#fff', .9)}${sparkle(112, 380, 14, '#fff', .8)}
`);

// ---- document_stack ----
const sheet = (rot, x, y, lines, fill) => `<g transform="rotate(${rot} 256 270)"><rect x="${x}" y="${y}" width="236" height="304" rx="22" fill="#10205F" opacity=".25" filter="url(#b8)" transform="translate(5 10)"/>
<rect x="${x}" y="${y}" width="236" height="304" rx="22" fill="${fill}" stroke="#fff" stroke-width="2"/>${lines}</g>`;
REG.document_stack = svg(512, 512,
  lg('dsA', [[0, '#FFFFFF'], [1, '#DCE6FB']]) + lg('dsB', [[0, '#EAF1FF'], [1, '#C4D6FA']]) + lg('dsC', [[0, '#F9EAF1'], [1, '#E8C6D8']])
  + lg('dsSeal', [[0, '#FF6E9A'], [.5, '#B30F52'], [1, '#6A0032']], 0, 0, 1, 1) + lg('dsClip', [[0, '#6FA8FF'], [1, '#0A3FB5']], 0, 0, 1, 1),
  `${shadow(256, 452, 170, 15, .4)}
${sheet(-12, 132, 104, '', 'url(#dsC)')}
${sheet(6, 140, 100, '', 'url(#dsB)')}
${sheet(-2, 138, 110, `<path d="M300 110v56h-0" fill="none"/><path d="M374 110v50c0 8-6 14-14 14h-46z" fill="#C9D6F2"/>
<rect x="164" y="148" width="112" height="14" rx="7" fill="#075BFF"/><rect x="164" y="182" width="160" height="9" rx="4.500" fill="#B7C6EA"/><rect x="164" y="204" width="146" height="9" rx="4.500" fill="#B7C6EA"/><rect x="164" y="226" width="160" height="9" rx="4.500" fill="#B7C6EA"/><rect x="164" y="248" width="110" height="9" rx="4.500" fill="#B7C6EA"/>
<rect x="164" y="290" width="70" height="42" rx="10" fill="#EAF1FF" stroke="#C4D6FA" stroke-width="2"/>`, 'url(#dsA)')}
<g transform="translate(338 352)"><circle r="46" fill="#000" opacity=".25" filter="url(#b4)" transform="translate(3 6)"/><circle r="46" fill="url(#dsSeal)" stroke="#fff" stroke-width="4"/><circle r="34" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="2" stroke-dasharray="4 5"/><path d="M-18 2L-5 15L19 -12" stroke="#fff" stroke-width="10" stroke-linecap="round" stroke-linejoin="round" fill="none"/></g>
<g transform="rotate(8 190 96)"><path d="M178 70V122a14 14 0 0 0 28 0V64a22 22 0 0 0-44 0V118" stroke="url(#dsClip)" stroke-width="9" stroke-linecap="round" fill="none"/></g>
`);

// ---- money_cash ----
const D = 'M0 0V22H9C19 22 24 17 24 11S19 0 9 0Z', Z = 'M0 0H22L0 22H22';
const dzd = (x, y, s, col) => `<g transform="translate(${x} ${y}) scale(${s})" fill="none" stroke="${col}" stroke-width="4.500" stroke-linecap="round" stroke-linejoin="round"><path d="${D}"/><path d="${Z}" transform="translate(34 0)"/><path d="${D}" transform="translate(70 0)"/></g>`;
const note = (rot, cx, cy, g1, g2, ink, withText) => `<g transform="translate(${cx} ${cy}) rotate(${rot})">
<rect x="-156" y="-86" width="312" height="172" rx="20" fill="#0A1650" opacity=".3" filter="url(#b8)" transform="translate(4 12)"/>
<rect x="-156" y="-86" width="312" height="172" rx="20" fill="url(#${g1})"/>
<rect x="-144" y="-74" width="288" height="148" rx="14" fill="none" stroke="#fff" stroke-opacity=".6" stroke-width="3"/>
<circle cx="0" cy="0" r="54" fill="url(#${g2})" stroke="#fff" stroke-opacity=".7" stroke-width="3"/>
<circle cx="0" cy="0" r="40" fill="none" stroke="${ink}" stroke-opacity=".35" stroke-width="2" stroke-dasharray="3 5"/>
<path d="M-132 40C-100 10 -80 60 -56 30M132 -40C100 -10 80 -60 56 -30" stroke="#fff" stroke-opacity=".5" stroke-width="3" fill="none" stroke-linecap="round"/>
<circle cx="-118" cy="-52" r="10" fill="#fff" opacity=".5"/><circle cx="118" cy="52" r="10" fill="#fff" opacity=".5"/>
${withText ? dzd(-45, -11, 1.15, '#fff') : ''}
<path d="M-140 -72L-40 -78" stroke="#fff" stroke-width="6" opacity=".4" stroke-linecap="round" filter="url(#b2)"/></g>`;
REG.money_cash = svg(512, 512,
  lg('mnA', [[0, '#9BE3C3'], [1, '#3FAE82']], 0, 0, 1, 1) + lg('mnB', [[0, '#8DBBFF'], [1, '#1B6BFF']], 0, 0, 1, 1) + lg('mnC', [[0, '#F6B7D0'], [1, '#B3235F']], 0, 0, 1, 1)
  + rg('mnG1', [[0, '#C8F3DF'], [1, '#5CC596']]) + rg('mnG2', [[0, '#C9DFFF'], [1, '#4A8BFF']]) + rg('mnG3', [[0, '#FFD3E3'], [1, '#D6457F']]),
  `${shadow(256, 420, 205, 20, .4)}
${note(-14, 236, 188, 'mnC', 'mnG3', '#85003F', false)}
${note(6, 276, 244, 'mnB', 'mnG2', '#075BFF', false)}
${note(-4, 246, 312, 'mnA', 'mnG1', '#1F8A5F', true)}
`);

// ---- route_dots ----
const bez = (t, p) => { const u = 1 - t; return [0, 1].map(i => u * u * u * p[0][i] + 3 * u * u * t * p[1][i] + 3 * u * t * t * p[2][i] + t * t * t * p[3][i]); };
const P = [[120, 408], [90, 270], [430, 330], [384, 150]];
const mix = (a, b, t) => { const h = s => [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16)); const A = h(a), B = h(b); return '#' + A.map((v, i) => Math.round(v + (B[i] - v) * t).toString(16).padStart(2, '0')).join(''); };
let dots = '';
for (let i = 0; i <= 15; i++) { const t = 0.12 + i * (0.74 / 15); const [x, y] = bez(t, P); const c = mix('#1B6BFF', '#B30F52', t); dots += `<circle cx="${f(x)}" cy="${f(y + 6)}" r="${f(6 + t * 3)}" fill="#10205F" opacity=".22" filter="url(#b2)"/><circle cx="${f(x)}" cy="${f(y)}" r="${f(7 + t * 3)}" fill="${c}"/><circle cx="${f(x - 2)}" cy="${f(y - 3)}" r="${f(2.6 + t)}" fill="#fff" opacity=".7"/>`; }
REG.route_dots = svg(512, 512,
  rg('rdBall', [[0, '#9DC2FF'], [.45, '#1B6BFF'], [1, '#0436B0']], .35, .3, .8) + rg('rdPulse', [[0, '#1B6BFF', .0], [.55, '#1B6BFF', .0], [.75, '#1B6BFF', .28], [1, '#1B6BFF', 0]])
  + rg('mpBody2', [[0, '#FF6E9A'], [.35, '#C2175B'], [.75, '#85003F'], [1, '#4A0024']], .36, .3, .85) + rg('mpInner2', [[0, '#FFFFFF'], [1, '#D8BFCE']], .45, .35, .7),
  `<path d="M${P[0]} C${P[1]} ${P[2]} ${P[3]}" stroke="#9DB8F5" stroke-opacity=".35" stroke-width="40" stroke-linecap="round" fill="none" filter="url(#b8)"/>
<ellipse cx="120" cy="424" rx="96" ry="34" fill="url(#rdPulse)"/>
${shadow(128, 436, 46, 9, .5)}
${dots}
<circle cx="120" cy="408" r="36" fill="#fff" stroke="#fff" stroke-width="2"/><circle cx="120" cy="408" r="28" fill="url(#rdBall)"/><circle cx="110" cy="397" r="9" fill="#fff" opacity=".7"/>
${shadow(386, 214, 42, 8, .5)}
<g transform="translate(384 150) scale(.46) translate(-256 -226)">
<path d="M256 458C256 458 138 334 138 226A118 118 0 0 1 374 226C374 334 256 458 256 458Z" fill="url(#mpBody2)"/>
<path d="M166 262C150 190 190 118 262 112" stroke="#fff" stroke-width="14" opacity=".55" fill="none" stroke-linecap="round" filter="url(#b4)"/>
<circle cx="256" cy="228" r="56" fill="url(#mpInner2)"/></g>
`);

// ---- success_burst ----
let rays = '', conf = '';
for (let i = 0; i < 16; i++) { const a = i * 22.5 * Math.PI / 180, r1 = 190, r2 = i % 2 ? 214 : 228; rays += `<path d="M${f(256 + r1 * Math.cos(a))} ${f(256 + r1 * Math.sin(a))}L${f(256 + r2 * Math.cos(a))} ${f(256 + r2 * Math.sin(a))}" stroke="${i % 4 === 1 ? '#B30F52' : '#6FA8FF'}" stroke-width="9" stroke-linecap="round"/>`; }
const confs = [[66, 118, '#B30F52', 0], [440, 96, '#1B6BFF', 30], [452, 330, '#B30F52', 60], [58, 360, '#1B6BFF', 15], [120, 470, '#6FA8FF', 40], [400, 452, '#F0527F', 70]];
for (const [x, y, c, r] of confs) conf += `<rect x="${x - 9}" y="${y - 5}" width="18" height="10" rx="4" fill="${c}" transform="rotate(${r} ${x} ${y})"/>`;
REG.success_burst = svg(512, 512,
  rg('sbMain', [[0, '#8DBBFF'], [.5, '#1B6BFF'], [1, '#0436B0']], .35, .28, .85) + lg('sbChk', [[0, '#FFFFFF'], [1, '#D6E4FF']]) + lg('sbRim', [[0, '#FFFFFF'], [1, '#9DB8F5']], 0, 0, 1, 1),
  `${shadow(256, 452, 140, 14, .38)}${rays}${conf}${sparkle(80, 240, 16, '#6FA8FF')}${sparkle(436, 220, 18, '#F0527F', .9)}${sparkle(392, 62, 14, '#fff', .9)}
<circle cx="256" cy="256" r="156" fill="#10205F" opacity=".28" filter="url(#b8)" transform="translate(0 12)"/>
<circle cx="256" cy="256" r="156" fill="url(#sbRim)"/>
<circle cx="256" cy="256" r="140" fill="url(#sbMain)"/>
<path d="M150 200A128 128 0 0 1 300 128" stroke="#fff" stroke-width="12" opacity=".5" fill="none" stroke-linecap="round" filter="url(#b4)"/>
<path d="M186 262L240 316L332 202" stroke="#021E66" stroke-opacity=".5" stroke-width="40" stroke-linecap="round" stroke-linejoin="round" fill="none" filter="url(#b4)" transform="translate(0 9)"/>
<path d="M186 262L240 316L332 202" stroke="url(#sbChk)" stroke-width="36" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
<path d="M192 256L240 304" stroke="#fff" stroke-width="7" stroke-linecap="round" opacity=".7" fill="none"/>
`);

// ---- empty_box ----
REG.empty_box = svg(512, 512,
  BOXDEFS + lg('ebIn', [[0, '#5E3A1A'], [1, '#8C5E33']]) + lg('ebFlapL', [[0, '#E7BC88'], [1, '#C99057']], 0, 0, 0, 1) + lg('ebFlapR', [[0, '#D8A870'], [1, '#B27A44']], 0, 0, 0, 1)
  + lg('ebFlapB', [[0, '#D6A56C'], [1, '#B98350']], 0, 0, 1, 0),
  `${shadow(256, 450, 180, 20, .4)}
<g transform="translate(256 292) scale(.96)">
<path d="M-144 -80L0 -150L-24 -240L-166 -170Z" fill="url(#ebFlapB)" stroke="#CF9C62" stroke-width="10" stroke-linejoin="round"/>
<path d="M0 -150L144 -80L166 -170L24 -240Z" fill="#B88350" stroke="#A8743F" stroke-width="10" stroke-linejoin="round"/>
<path d="M0 -10L144 -80V80L0 150Z" fill="url(#cbR)" stroke="#8B5A2F" stroke-width="12" stroke-linejoin="round"/>
<path d="M-144 -80L0 -10V150L-144 80Z" fill="url(#cbL)" stroke="#B57C45" stroke-width="12" stroke-linejoin="round"/>
<path d="M0 -150L144 -80L0 -10L-144 -80Z" fill="url(#ebIn)" stroke="#E5B27C" stroke-width="12" stroke-linejoin="round"/>
<clipPath id="ebC"><path d="M0 -150L144 -80L0 -10L-144 -80Z"/></clipPath>
<g clip-path="url(#ebC)"><path d="M-144 -80L0 -150V-80L-144 -10Z" fill="#9A683A" opacity=".85"/><path d="M0 -150L144 -80V-10L0 -80Z" fill="#6F4824" opacity=".9"/><path d="M0 -80L144 -10L0 60L-144 -10Z" fill="#000" opacity=".12"/>
<ellipse cx="0" cy="-60" rx="80" ry="26" fill="#000" opacity=".25" filter="url(#b8)"/></g>
<path d="M-144 -80L-170 20L-26 94L0 -10Z" fill="url(#ebFlapL)" stroke="#D9A86E" stroke-width="10" stroke-linejoin="round"/>
<path d="M0 -10L26 94L170 20L144 -80Z" fill="url(#ebFlapR)" stroke="#B27A44" stroke-width="10" stroke-linejoin="round"/>
<path d="M-132 -70L-40 -28" stroke="#fff" stroke-opacity=".45" stroke-width="4" stroke-linecap="round"/>
</g>
${sparkle(110, 150, 14, '#fff', .9)}${sparkle(410, 120, 18, '#fff', .9)}${sparkle(440, 240, 10, '#fff', .8)}${sparkle(256, 100, 10, '#6FA8FF', .9)}
<circle cx="90" cy="250" r="5" fill="#fff" opacity=".8"/><circle cx="420" cy="196" r="4" fill="#fff" opacity=".8"/>
`);

// ---- error_cloud ----
REG.error_cloud = svg(512, 512,
  lg('ecCloud', [[0, '#FFFFFF'], [.6, '#E3ECFF'], [1, '#B7CAF5']]) + lg('ecShade', [[0, '#8EA6E6', 0], [1, '#5F7BCB', .55]])
  + rg('ecBadge', [[0, '#FF6E9A'], [.5, '#B30F52'], [1, '#5E002E']], .35, .3, .85),
  `${shadow(250, 428, 170, 16, .35)}
<g id="ecShape">
<circle cx="180" cy="270" r="68" fill="url(#ecCloud)"/><circle cx="262" cy="204" r="92" fill="url(#ecCloud)"/><circle cx="352" cy="262" r="74" fill="url(#ecCloud)"/>
<rect x="118" y="254" width="308" height="92" rx="46" fill="url(#ecCloud)"/>
</g>
<path d="M118 300C118 340 140 346 164 346H382C410 346 426 326 426 300C426 300 400 330 360 336H190C150 336 124 320 118 300Z" fill="url(#ecShade)"/>
<path d="M126 246C130 206 150 190 178 192M232 150C250 128 290 118 322 134" stroke="#fff" stroke-width="9" opacity=".9" fill="none" stroke-linecap="round"/>
<path d="${arc(262, 318, 30, -135, -45)}" stroke="#1B6BFF" stroke-width="13" stroke-linecap="round" fill="none"/>
<path d="${arc(262, 318, 62, -135, -45)}" stroke="#1B6BFF" stroke-width="13" stroke-linecap="round" fill="none" stroke-dasharray="30 22" opacity=".85"/>
<path d="${arc(262, 318, 94, -135, -45)}" stroke="#9DB8F5" stroke-width="13" stroke-linecap="round" fill="none" stroke-dasharray="6 26"/>
<circle cx="262" cy="318" r="12" fill="#1B6BFF"/>
<circle cx="392" cy="372" r="58" fill="#10205F" opacity=".3" filter="url(#b4)" transform="translate(2 8)"/>
<circle cx="392" cy="372" r="58" fill="url(#ecBadge)" stroke="#fff" stroke-width="6"/>
<path d="M392 346V380" stroke="#fff" stroke-width="12" stroke-linecap="round"/><circle cx="392" cy="400" r="7" fill="#fff"/>
<path d="M358 350A40 40 0 0 1 392 330" stroke="#fff" stroke-width="5" opacity=".45" fill="none" stroke-linecap="round"/>
`);
