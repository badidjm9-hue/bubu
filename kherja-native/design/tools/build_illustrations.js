const fs = require('fs'), path = require('path');
const { REG } = require('./ill_lib');
require('./ill_heroes');
for (const m of ['./ill_more', './ill_scenes']) { try { require(m); } catch (e) { if (e.code !== 'MODULE_NOT_FOUND') throw e; } }
const OUT = path.join(__dirname, '..', 'assets', 'illustrations');
fs.mkdirSync(OUT, { recursive: true });
let n = 0;
for (const [name, s] of Object.entries(REG)) { fs.writeFileSync(path.join(OUT, (name.startsWith('scene_') ? name : 'ill_' + name) + '.svg'), s); n++; }
console.log('illustrations/scenes written:', n);
