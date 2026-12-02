const L = require('./ill_lib');
const { REG, svg, lg, lgu, rg, shadow, wheel, wheelDefs, car, carDefs, f } = L;

// ---- sedans ----
REG.sedan_white = svg(512, 512, carDefs('white'), `<g transform="translate(-22 -48) scale(1.09)">${car('white')}</g>`);
REG.sedan_blue = svg(512, 512, carDefs('blue'), `<g transform="translate(-22 -48) scale(1.09)">${car('blue')}</g>`);

// ---- cardboard box (isometric, soft) ----
const BOXDEFS = lg('cbTop', [[0, '#F2C795'], [1, '#DCA46A']], 0, 0, 1, 1)
  + lg('cbL', [[0, '#D9A468'], [1, '#B57C45']], 0, 0, 0, 1)
  + lg('cbR', [[0, '#BC8450'], [1, '#8B5A2F']], 0, 0, 0, 1)
  + lg('cbTape', [[0, '#FBEFD2'], [1, '#E9D09C']], 0, 0, 1, 1)
  + lg('cbTapeL', [[0, '#E8CE9C'], [1, '#CFAE74']], 0, 0, 0, 1)
  + lg('cbLabel', [[0, '#FFFFFF'], [1, '#EDEFF7']], 0, 0, 0, 1);
function box(k = 'b', o = {}) {
  const { tape = true, label = true, sc = 1 } = o;
  return `<g transform="scale(${sc})">
<path d="M0 -10L144 -80V80L0 150Z" fill="#8B5A2F" stroke="#8B5A2F" stroke-width="12" stroke-linejoin="round"/>
<path d="M-144 -80L0 -10V150L-144 80Z" fill="url(#cbL)" stroke="#B57C45" stroke-width="12" stroke-linejoin="round"/>
<path d="M0 -10L144 -80V80L0 150Z" fill="url(#cbR)" stroke="#8B5A2F" stroke-width="12" stroke-linejoin="round"/>
<path d="M0 -150L144 -80L0 -10L-144 -80Z" fill="url(#cbTop)" stroke="#E5B27C" stroke-width="12" stroke-linejoin="round"/>
<path d="M-144 -80L0 -10V150" fill="none" stroke="#000" stroke-opacity=".12" stroke-width="10" filter="url(#b8)" transform="translate(6 0)" clip-path="none"/>
<path d="M-72 -115L72 -45" stroke="#9A6A3A" stroke-width="3" stroke-linecap="round" opacity=".55"/>
${tape ? `
<path d="M-88 -53L-56 -37V123L-88 107Z" fill="#000" opacity=".16" filter="url(#b4)" transform="translate(4 4)"/>
<path d="M56 -123L88 -107L-56 -37L-88 -53Z" fill="#000" opacity=".16" filter="url(#b4)" transform="translate(3 5)"/>
<path d="M-88 -53L-56 -37V123L-88 107Z" fill="url(#cbTapeL)"/>
<path d="M56 -123L88 -107L-56 -37L-88 -53Z" fill="url(#cbTape)"/>
<path d="M60 -118L-84 -48" stroke="#fff" stroke-width="3" opacity=".75" stroke-linecap="round"/>
<path d="M-84 -44V100" stroke="#fff" stroke-width="2" opacity=".35" stroke-linecap="round"/>` : ''}
${label ? `<g transform="translate(0 -10) matrix(1 -0.486 0 1 0 0)">
<rect x="26" y="46" width="94" height="68" rx="6" fill="#000" opacity=".18" filter="url(#b4)" transform="translate(3 4)"/>
<rect x="26" y="46" width="94" height="68" rx="6" fill="url(#cbLabel)"/>
<path d="M44 58v22M38 64l6-8 6 8" stroke="#85003F" stroke-width="4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>
<path d="M64 62h44M64 74h34M38 94h68M38 104h44" stroke="#B9C0D9" stroke-width="4" stroke-linecap="round"/>
</g>` : ''}
<path d="M-136 -76L0 -145L136 -76" fill="none" stroke="#fff" stroke-opacity=".55" stroke-width="3" stroke-linecap="round" filter="url(#b1)"/>
<path d="M-139 -70V72" stroke="#fff" stroke-opacity=".25" stroke-width="3" stroke-linecap="round"/>
<path d="M-90 -112L-30 -142" stroke="#fff" stroke-width="10" opacity=".35" stroke-linecap="round" filter="url(#b4)"/>
</g>`;
}
REG.parcel_box = svg(512, 512, BOXDEFS, `${shadow(256, 432, 175, 22, .4)}<ellipse cx="256" cy="426" rx="150" ry="12" fill="#2A1A0A" opacity=".25" filter="url(#b8)"/><g transform="translate(256 262)">${box('p', { sc: .98 })}</g>`);

// ---- scooter ----
const SD = wheelDefs('sw')
  + lg('scBody', [[0, '#E83A78'], [.45, '#B30F52'], [1, '#6A0032']])
  + lg('scBodyH', [[0, '#F0527F'], [1, '#A00C4B']], 0, 0, 1, 1)
  + lg('scBox', [[0, '#D8266A'], [.5, '#A00C4B'], [1, '#6E0036']])
  + lg('scBoxTop', [[0, '#F36A98'], [1, '#D01F63']], 0, 0, 1, 1)
  + lg('scSeat', [[0, '#3A4363'], [1, '#12172F']])
  + lg('scChrome', [[0, '#F4F6FB'], [.5, '#AEB8D0'], [1, '#6C7898']], 0, 0, 1, 0)
  + lg('scLens', [[0, '#FFFFFF'], [.6, '#CFE3FF'], [1, '#6AA2FF']], .2, 0, .8, 1)
  + lg('scFloor', [[0, '#3A4363'], [1, '#161C38']]);
REG.scooter_red = svg(512, 512, SD, `<g transform="translate(-14 -22) scale(.97)">
<ellipse cx="288" cy="412" rx="246" ry="15" fill="#0F1A55" opacity=".42" filter="url(#b12)"/>
<ellipse cx="118" cy="410" rx="46" ry="6" fill="#050A22" opacity=".55" filter="url(#b4)"/>
<ellipse cx="392" cy="410" rx="46" ry="6" fill="#050A22" opacity=".55" filter="url(#b4)"/>
${wheel(392, 362, 46, 'sw', 20)}
${wheel(118, 362, 46, 'sw', 50)}
<!-- rack + box -->
<path d="M330 276H480" stroke="#232B4A" stroke-width="10" stroke-linecap="round"/>
<path d="M346 148L486 148L506 126L366 126Z" fill="url(#scBoxTop)" stroke="#D01F63" stroke-width="8" stroke-linejoin="round"/>
<path d="M486 148L506 126V232L486 262Z" fill="#6A0032" stroke="#6A0032" stroke-width="8" stroke-linejoin="round"/>
<rect x="346" y="148" width="140" height="116" rx="14" fill="url(#scBox)" stroke="#A00C4B" stroke-width="6" stroke-linejoin="round"/>
<path d="M352 184H480" stroke="#4E0027" stroke-opacity=".55" stroke-width="3"/>
<path d="M352 187H480" stroke="#fff" stroke-opacity=".25" stroke-width="2"/>
<rect x="364" y="206" width="104" height="14" rx="7" fill="#fff" opacity=".85"/>
<rect x="364" y="228" width="60" height="8" rx="4" fill="#fff" opacity=".4"/>
<path d="M358 156H474" stroke="#fff" stroke-width="5" opacity=".55" stroke-linecap="round" filter="url(#b2)"/>
<ellipse cx="380" cy="214" rx="26" ry="52" fill="#fff" opacity=".13" filter="url(#b8)"/>
<!-- rear body -->
<path d="M300 342L300 296C300 280 316 270 336 270L432 266C456 266 470 280 470 300L462 338L450 362A58 58 0 0 0 334 362L320 352Z" fill="url(#scBody)"/>
<path d="M312 292C318 280 330 276 346 275L430 271" stroke="#fff" stroke-width="5" opacity=".6" fill="none" stroke-linecap="round" filter="url(#b2)"/>
<path d="M336 362A56 56 0 0 1 448 362" stroke="#2A0016" stroke-opacity=".55" stroke-width="8" fill="none" filter="url(#b2)" transform="translate(0 0)"/>
<path d="M466 288L474 288L474 308L462 308Z" fill="#FF3B6B"/>
<!-- seat -->
<path d="M238 272C238 254 262 248 292 248L350 250C364 251 366 264 354 268L276 276C254 278 238 280 238 272Z" fill="url(#scSeat)"/>
<path d="M250 256C264 252 290 252 322 254" stroke="#fff" stroke-width="3" opacity=".3" fill="none" stroke-linecap="round"/>
<!-- floorboard -->
<path d="M206 338L312 336L312 354C300 362 232 362 218 354Z" fill="url(#scFloor)"/>
<path d="M214 340H306" stroke="#fff" stroke-opacity=".2" stroke-width="2"/>
<!-- fork -->
<path d="M126 354L154 238" stroke="#5F6B8C" stroke-width="13" stroke-linecap="round"/>
<path d="M126 354L154 238" stroke="url(#scChrome)" stroke-width="9" stroke-linecap="round"/>
<!-- front fender -->
<path d="M62 360C58 318 86 302 118 302C152 302 178 318 180 356L166 356C162 332 146 320 118 320C92 320 76 334 76 360Z" fill="url(#scBodyH)"/>
<path d="M72 340C78 324 96 314 118 314" stroke="#fff" stroke-width="4" opacity=".6" fill="none" stroke-linecap="round" filter="url(#b1)"/>
<!-- legshield -->
<path d="M148 218C188 210 214 236 222 286L232 340L198 344C192 302 178 262 148 240Z" fill="url(#scBody)"/>
<path d="M156 226C186 224 204 244 210 280" stroke="#fff" stroke-width="5" opacity=".6" fill="none" stroke-linecap="round" filter="url(#b2)"/>
<path d="M200 300L216 340" stroke="#4E0027" stroke-opacity=".5" stroke-width="10" filter="url(#b4)"/>
<!-- head -->
<path d="M110 214C110 190 130 178 154 182L176 188L172 238L152 240C126 238 110 232 110 214Z" fill="url(#scBodyH)"/>
<ellipse cx="130" cy="208" rx="17" ry="21" fill="url(#scLens)" stroke="#E7ECF8" stroke-width="3"/>
<ellipse cx="124" cy="200" rx="6" ry="9" fill="#fff" opacity=".9"/>
<path d="M118 188C128 182 138 182 146 186" stroke="#fff" stroke-width="4" opacity=".6" fill="none" stroke-linecap="round"/>
<path d="M152 190C176 160 226 162 240 192L226 204L172 208Z" fill="url(#scBodyH)"/>
<path d="M170 180C190 168 214 170 226 186" stroke="#fff" stroke-width="4" opacity=".55" fill="none" stroke-linecap="round" filter="url(#b1)"/>
<!-- handlebar + mirror -->
<path d="M160 178L214 168" stroke="#161C38" stroke-width="13" stroke-linecap="round"/>
<path d="M164 174L208 166" stroke="#fff" stroke-opacity=".3" stroke-width="3" stroke-linecap="round"/>
<path d="M190 170L198 132" stroke="#8E9AB8" stroke-width="5" stroke-linecap="round"/>
<ellipse cx="208" cy="126" rx="17" ry="10" transform="rotate(-18 208 126)" fill="url(#scBodyH)" stroke="#6A0032" stroke-width="2"/>
<ellipse cx="204" cy="124" rx="9" ry="4" transform="rotate(-18 204 124)" fill="#fff" opacity=".7"/>
</g>`);

// ---- business bag ----
const BD = lg('bgFront', [[0, '#5A9BFF'], [.5, '#1B6BFF'], [1, '#0436B0']])
  + lg('bgFlap', [[0, '#6FA8FF'], [1, '#2F78FF']])
  + lg('bgSide', [[0, '#1457E8'], [1, '#032A86']])
  + lg('bgTop', [[0, '#8DBBFF'], [1, '#4A8BFF']], 0, 0, 1, 1)
  + lg('bgHandle', [[0, '#3F86FF'], [1, '#0A3FB5']])
  + lg('bgMetal', [[0, '#FFFFFF'], [.5, '#D5DDEE'], [1, '#8794B4']], 0, 0, 1, 1)
  + lg('bgSq', [[0, '#fff', .38], [1, '#fff', .08]]);
let squares = '';
for (let r = 0; r < 2; r++) for (let c = 0; c < 4; c++) {
  const x = 112 + c * 60, y = 304 + r * 46;
  squares += `<rect x="${x}" y="${y}" width="52" height="38" rx="9" fill="url(#bgSq)" stroke="#fff" stroke-opacity=".28" stroke-width="1.5"/><path d="M${x + 8} ${y + 7}H${x + 30}" stroke="#fff" stroke-opacity=".6" stroke-width="3" stroke-linecap="round"/>`;
}
REG.business_bag = svg(512, 512, BD, `${shadow(262, 430, 200, 18, .42)}
<path d="M176 200C176 128 196 104 262 104S348 128 348 200" fill="none" stroke="#032A86" stroke-width="22" stroke-linecap="round"/>
<path d="M176 200C176 128 196 104 262 104S348 128 348 200" fill="none" stroke="url(#bgHandle)" stroke-width="16" stroke-linecap="round"/>
<path d="M186 180C190 132 208 116 262 114" fill="none" stroke="#fff" stroke-opacity=".45" stroke-width="4" stroke-linecap="round"/>
<path d="M372 206L440 186C448 184 452 192 452 206V382C452 398 442 406 428 410L372 420Z" fill="url(#bgSide)" stroke="#043394" stroke-width="6" stroke-linejoin="round"/>
<path d="M390 220L436 200" stroke="#fff" stroke-opacity=".3" stroke-width="3" stroke-linecap="round"/>
<path d="M98 200L168 172L394 172L448 188L372 202Z" fill="url(#bgTop)" stroke="#6FA8FF" stroke-width="8" stroke-linejoin="round"/>
<rect x="82" y="196" width="292" height="218" rx="42" fill="url(#bgFront)"/>
<path d="M82 240C82 214 100 196 124 196H332C356 196 374 214 374 240V282H82Z" fill="url(#bgFlap)"/>
<path d="M82 283H374" stroke="#021E66" stroke-opacity=".55" stroke-width="3"/>
<path d="M82 288H374" stroke="#021E66" stroke-opacity=".3" stroke-width="8" filter="url(#b4)"/>
<path d="M112 226C140 208 200 204 330 206" stroke="#fff" stroke-width="6" opacity=".55" fill="none" stroke-linecap="round" filter="url(#b2)"/>
<rect x="206" y="236" width="32" height="38" rx="7" fill="#0A3FB5" stroke="#032A86" stroke-width="2"/>
<rect x="198" y="266" width="48" height="36" rx="11" fill="#000" opacity=".25" filter="url(#b4)" transform="translate(2 4)"/>
<rect x="198" y="262" width="48" height="36" rx="11" fill="url(#bgMetal)" stroke="#fff" stroke-width="2"/>
<circle cx="222" cy="277" r="5.500" fill="#1A2A66"/><path d="M222 280V288" stroke="#1A2A66" stroke-width="3.500" stroke-linecap="round"/>
<path d="M206 268H236" stroke="#fff" stroke-width="3" stroke-linecap="round" opacity=".9"/>
${squares}
<rect x="82" y="376" width="292" height="38" rx="30" fill="url(#bgFront)" opacity="0"/>
<path d="M92 392C100 408 120 412 146 412H312C340 412 360 408 366 392" fill="none" stroke="#021E66" stroke-opacity=".45" stroke-width="10" filter="url(#b4)"/>
<ellipse cx="128" cy="236" rx="40" ry="14" fill="#fff" opacity=".3" filter="url(#b8)"/>
<rect x="116" y="410" width="34" height="12" rx="6" fill="#0E1636"/><rect x="304" y="410" width="34" height="12" rx="6" fill="#0E1636"/>
`);

module.exports = { box, BOXDEFS };
