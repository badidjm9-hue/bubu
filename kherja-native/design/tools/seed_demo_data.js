#!/usr/bin/env node
/* ===========================================================================================
 * BUBU ADMIN — DEV / DEMO SEED  (TEST DATA FOR SCREENSHOTS AND E2E ONLY — NOT REAL DATA)
 * Fills a THROWAWAY dev database through the public HTTP API. The only direct SQLite access is
 * back-dating commission accruals (same technique as backend/server/test-commission.js) so that
 * "last week" settlements, overdue and paid states exist. Every name, phone, plate and image
 * below is synthetic. Never run this against production.
 *
 *   cd backend/server && rm -f /tmp/admin-agent.db* && KHERJA_DB=/tmp/admin-agent.db DEMO_OTP=true PORT=8095 node server.js &
 *   KHERJA_DB=/tmp/admin-agent.db KHERJA_BASE=http://localhost:8095/api/v1 node design/tools/seed_demo_data.js
 * ========================================================================================= */
'use strict';
const zlib = require('node:zlib');
const { DatabaseSync } = require('node:sqlite');
const B = process.env.KHERJA_BASE || 'http://localhost:8095/api/v1';
const DB_PATH = process.env.KHERJA_DB;
if (!DB_PATH) { console.error('Set KHERJA_DB to the dev database file the server uses.'); process.exit(1); }
let n = 0; const phoneOf = () => '+2135' + String(55000100 + (n++)).padStart(8, '0');

async function req(method, path, body, token, form) {
  const headers = {}; if (token) headers.Authorization = 'Bearer ' + token; if (!form) headers['Content-Type'] = 'application/json';
  const res = await fetch(B + path, { method, headers, body: form || (body ? JSON.stringify(body) : undefined) });
  const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* empty */ }
  return { status: res.status, json };
}
const ok = (r, what) => { if (r.status >= 300) console.log('  ! ' + what + ' -> ' + r.status + ' ' + JSON.stringify(r.json).slice(0, 160)); return r; };
async function login(phone, name, role) {
  await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234', purpose: 'login', full_name: name, role });
  if (!r.json || !r.json.access_token) throw new Error('login failed ' + phone + ' ' + r.status);
  return r.json;
}
/* synthetic placeholder document image (solid card with a header band), pure zlib PNG */
function png(w, h, base, accent) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; for (let x = 0; x < w; x++) { const o = y * (w * 4 + 1) + 1 + x * 4; const band = y < h * 0.22 || (y > h * 0.5 && y < h * 0.54 && x > w * 0.1 && x < w * 0.9) || (y > h * 0.64 && y < h * 0.68 && x > w * 0.1 && x < w * 0.6); const c = band ? accent : base; raw[o] = c[0]; raw[o + 1] = c[1]; raw[o + 2] = c[2]; raw[o + 3] = 255; } }
  const crcT = []; for (let i = 0; i < 256; i++) { let c = i; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; crcT[i] = c >>> 0; }
  const crc = (b) => { let c = 0xffffffff; for (const x of b) c = crcT[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
  const chunk = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); };
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
const form = (fields, name, buf) => { const f = new FormData(); for (const [k, v] of Object.entries(fields)) f.append(k, v); if (buf) f.append('file', new Blob([buf], { type: 'image/png' }), name); return f; };
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
const PL = { hydra: ['Hydra, Algiers', 36.7448, 3.0394], poste: ['Grande Poste, Algiers', 36.7745, 3.0586], bab: ['Bab El Oued, Algiers', 36.7889, 3.0510], kouba: ['Kouba, Algiers', 36.727, 3.083], harrach: ['El Harrach, Algiers', 36.713, 3.137], ezzouar: ['Bab Ezzouar, Algiers', 36.724, 3.184], bmr: ['Bir Mourad Raïs, Algiers', 36.734, 3.045], dely: ['Dely Ibrahim, Algiers', 36.7536, 2.9842] };
const P = (k) => ({ address_text: PL[k][0], latitude: PL[k][1], longitude: PL[k][2] });

(async () => {
  console.log('Seeding DEV DEMO DATA into ' + B + ' (synthetic, for screenshots only)');
  const admin = (await login('+213555000000')).access_token;
  const raw = new DatabaseSync(DB_PATH); raw.exec('PRAGMA busy_timeout = 5000');

  /* ---- riders */
  const riders = []; for (const nm of ['Samira Benali', 'Amina Khelifi', 'Yacine Merabet', 'Lina Haddad', 'Karim Bouzid', 'Nadia Cherif']) { const ph = phoneOf(); const a = await login(ph, nm, 'rider'); riders.push({ ...a, name: nm, phone: ph }); }
  console.log('riders', riders.length);

  /* ---- drivers */
  async function makeDriver(spec) {
    const ph = phoneOf(); const a = await login(ph, spec.name, 'driver');
    const reg = ok(await req('POST', '/drivers/register', { vehicle: { type: spec.type, make: spec.make, model: spec.model, year: spec.year, color: spec.color, plate_number: spec.plate }, city: 'Algiers', wilaya: 'Alger', role: 'driver' }, a.access_token), 'register ' + spec.name);
    const pid = reg.json.id; const tok = (await login(ph)).access_token; const docs = {};
    const ndocs = spec.docs === undefined ? 5 : spec.docs;
    for (const [i, d] of DOCS.slice(0, ndocs).entries()) { const up = ok(await req('POST', '/drivers/documents', null, tok, form({ type: d }, d + '.png', png(320, 220, [238, 243, 255], [[7, 91, 255], [133, 0, 63], [18, 161, 80], [232, 163, 23], [31, 79, 192]][i]))), 'doc ' + d); docs[d] = up.json && up.json.id; }
    return { ...spec, pid, token: tok, userId: a.user.id, phone: ph, docs };
  }
  const specs = [
    { name: 'Ahmed Bensalem', type: 'car', make: 'Toyota', model: 'Corolla', year: 2021, color: 'White', plate: '12345 112 16', k: 'd0', state: 'approved', loc: 'hydra' },
    { name: 'Rachid Mansouri', type: 'car', make: 'Hyundai', model: 'Accent', year: 2020, color: 'Silver', plate: '23456 113 16', k: 'd1', state: 'approved', loc: 'poste' },
    { name: 'Mourad Ferhat', type: 'motorcycle', make: 'Yamaha', model: 'NMAX', year: 2022, color: 'Red', plate: '3456 114 16', k: 'd2', state: 'approved', loc: 'kouba' },
    { name: 'Sofiane Kaci', type: 'car', make: 'Dacia', model: 'Logan', year: 2019, color: 'Grey', plate: '45678 109 16', k: 'd3', state: 'approved', loc: 'bab' },
    { name: 'Walid Amrani', type: 'motorcycle', make: 'Honda', model: 'PCX', year: 2021, color: 'Black', plate: '5678 115 16', k: 'd4', state: 'approved', loc: 'harrach' },
    { name: 'Hakim Belkacem', type: 'car', make: 'Renault', model: 'Symbol', year: 2018, color: 'Blue', plate: '67890 108 16', k: 'd5', state: 'review_pending' },
    { name: 'Tarek Ouali', type: 'car', make: 'Peugeot', model: '208', year: 2022, color: 'White', plate: '78901 122 16', k: 'd6', state: 'review_mixed' },
    { name: 'Ilyes Madani', type: 'motorcycle', make: 'Piaggio', model: 'Liberty', year: 2020, color: 'Green', plate: '8901 116 16', k: 'd7', state: 'partial', docs: 2 },
    { name: 'Zoubir Hamdi', type: 'car', make: 'Kia', model: 'Picanto', year: 2017, color: 'Yellow', plate: '90123 107 16', k: 'd8', state: 'rejected' },
    { name: 'Fares Djaballah', type: 'car', make: 'Skoda', model: 'Octavia', year: 2021, color: 'Black', plate: '01234 121 16', k: 'd9', state: 'ready' },
  ];
  const D = {}; for (const s of specs) { D[s.k] = await makeDriver(s); console.log('driver', s.k, s.name, D[s.k].pid.slice(0, 8)); }
  const approveAll = async (d) => { for (const id of Object.values(d.docs)) ok(await req('POST', '/admin/drivers/' + d.pid + '/documents/' + id + '/review', { status: 'approved' }, admin), 'approve doc'); };
  for (const k of ['d0', 'd1', 'd2', 'd3', 'd4']) { await approveAll(D[k]); ok(await req('POST', '/admin/drivers/' + D[k].pid + '/approve', {}, admin), 'approve ' + k); }
  await approveAll(D.d9);
  const d6docs = Object.entries(D.d6.docs); for (const [, id] of d6docs.slice(0, 3)) ok(await req('POST', '/admin/drivers/' + D.d6.pid + '/documents/' + id + '/review', { status: 'approved' }, admin), 'doc');
  await approveAll(D.d8); ok(await req('POST', '/admin/drivers/' + D.d8.pid + '/documents/' + D.d8.docs.insurance + '/review', { status: 'rejected', reason: 'Insurance certificate expired in 2025' }, admin), 'rej doc');
  ok(await req('POST', '/admin/drivers/' + D.d8.pid + '/reject', { reason: 'Insurance certificate expired. Please upload a valid one.' }, admin), 'reject driver');
  for (const k of ['d0', 'd1', 'd2', 'd3', 'd4']) { const d = D[k]; ok(await req('POST', '/drivers/online', { latitude: PL[d.loc][1], longitude: PL[d.loc][2] }, d.token), 'online ' + k); }

  /* ---- job helpers */
  const rideDone = async (d, r, a, b, vt, fare) => {
    const ride = ok(await req('POST', '/rides', { pickup: P(a), dropoff: P(b), vehicle_type: vt, payment_method: 'cash', ...(fare ? { proposed_fare: fare } : {}) }, r.access_token), 'ride');
    const acc = ok(await req('POST', '/drivers/requests/' + ride.json.id + '/accept', {}, d.token), 'accept ride');
    for (const s of ['driver_en_route', 'arrived', 'in_progress', 'completed']) ok(await req('POST', '/trips/' + acc.json.id + '/status', { status: s }, d.token), 'trip ' + s);
    return ride.json.id;
  };
  const rideTo = async (d, r, a, b, vt, upTo) => {
    const ride = ok(await req('POST', '/rides', { pickup: P(a), dropoff: P(b), vehicle_type: vt, payment_method: 'cash' }, r.access_token), 'ride');
    const acc = ok(await req('POST', '/drivers/requests/' + ride.json.id + '/accept', {}, d.token), 'accept'); const seq = ['driver_en_route', 'arrived', 'in_progress'];
    for (const s of seq.slice(0, upTo)) ok(await req('POST', '/trips/' + acc.json.id + '/status', { status: s }, d.token), 'trip'); return ride.json.id;
  };
  const parcelDone = async (d, r, a, b) => {
    const p = ok(await req('POST', '/parcels', { pickup: P(a), dropoff: P(b), recipient_name: 'Recipient ' + (n++), recipient_phone: '+213555777' + String(100 + n).slice(-3), size: 'small', weight_kg: 1.5, payment_method: 'cash', description: 'Documents envelope' }, r.access_token), 'parcel');
    ok(await req('POST', '/drivers/requests/' + p.json.id + '/accept', {}, d.token), 'accept parcel');
    ok(await req('POST', '/parcels/' + p.json.id + '/confirm-delivery', { pin: p.json.delivery_pin }, d.token), 'pin'); return p.json;
  };
  const goodsDone = async (d, r, a, b, cat) => {
    const g = ok(await req('POST', '/goods-deliveries', { category: cat, pickup: P(a), dropoff: P(b), description: 'Order ' + cat, payment_method: 'cash' }, r.access_token), 'goods');
    ok(await req('POST', '/goods-deliveries/' + g.json.id + '/assign', { driver_id: d.pid }, admin), 'assign goods');
    for (const s of ['picked_up', 'in_transit']) ok(await req('POST', '/goods-deliveries/' + g.json.id + '/status', { status: s }, d.token), 'goods ' + s);
    ok(await req('POST', '/goods-deliveries/' + g.json.id + '/confirm-delivery', { pin: g.json.delivery_pin }, d.token), 'goods pin'); return g.json;
  };
  const rest = (await req('GET', '/restaurants', null, riders[0].access_token)).json.data;
  const menus = []; for (const r0 of rest) menus.push({ id: r0.id, items: (await req('GET', '/restaurants/' + r0.id + '/menu', null, riders[0].access_token)).json.data || [] });
  const food = async (r, items) => { const m = menus[0]; const o = ok(await req('POST', '/food-orders', { restaurant_id: m.id, items: m.items.slice(0, items).map((x, i) => ({ menu_item_id: x.id, quantity: 1 + i })), delivery_address: PL.hydra[0], delivery_latitude: PL.hydra[1], delivery_longitude: PL.hydra[2], payment_method: 'cash' }, r.access_token), 'food'); return o.json; };
  const foodDone = async (d, r) => { const o = await food(r, 2); ok(await req('POST', '/food-orders/' + o.id + '/accept', {}, d.token), 'food accept'); for (const s of ['preparing', 'ready', 'picked_up']) ok(await req('PATCH', '/food-orders/' + o.id + '/status', { status: s }, d.token), 'food ' + s); ok(await req('POST', '/food-orders/' + o.id + '/confirm-delivery', { pin: o.delivery_pin }, d.token), 'food pin'); return o; };

  /* ---- completed work that accrues commission */
  const R = riders; const routes = [['hydra', 'poste'], ['bab', 'kouba'], ['bmr', 'harrach'], ['dely', 'ezzouar'], ['poste', 'hydra'], ['kouba', 'bab']];
  for (let i = 0; i < 8; i++) await rideDone(D.d0, R[i % 6], routes[i % 6][0], routes[i % 6][1], 'car');
  await parcelDone(D.d0, R[0], 'hydra', 'ezzouar'); await goodsDone(D.d0, R[1], 'bmr', 'kouba', 'clothes'); await foodDone(D.d0, R[2]);
  for (let i = 0; i < 3; i++) await rideDone(D.d1, R[(i + 2) % 6], routes[i][0], routes[i][1], 'car');
  await parcelDone(D.d1, R[3], 'poste', 'dely');
  for (let i = 0; i < 4; i++) await rideDone(D.d2, R[(i + 1) % 6], routes[i + 1][0], routes[i + 1][1], 'motorcycle');
  await foodDone(D.d2, R[4]);
  for (let i = 0; i < 3; i++) await rideDone(D.d3, R[(i + 3) % 6], routes[i + 2][0], routes[i + 2][1], 'car'); await goodsDone(D.d3, R[5], 'hydra', 'bab', 'parcel');
  for (let i = 0; i < 2; i++) await rideDone(D.d4, R[i], routes[i + 3][0], routes[i + 3][1], 'motorcycle'); await parcelDone(D.d4, R[2], 'kouba', 'hydra');
  console.log('completed jobs created');

  /* ---- live / in-flight work (drivers still working) */
  await rideTo(D.d0, R[3], 'hydra', 'ezzouar', 'car', 3);            // in progress
  const mID = await rideTo(D.d2, R[4], 'bab', 'poste', 'motorcycle', 0); // matched
  for (const [r0, a, b, vt] of [[R[0], 'hydra', 'bab', 'car'], [R[5], 'kouba', 'poste', 'car'], [R[2], 'bmr', 'dely', 'motorcycle']]) ok(await req('POST', '/rides', { pickup: P(a), dropoff: P(b), vehicle_type: vt, payment_method: 'cash' }, r0.access_token), 'searching ride');
  const rc = ok(await req('POST', '/rides', { pickup: P('poste'), dropoff: P('bmr'), vehicle_type: 'car', payment_method: 'cash' }, R[1].access_token), 'ride'); ok(await req('POST', '/rides/' + rc.json.id + '/cancel', { reason: 'other' }, R[1].access_token), 'rider cancel');
  const pT = ok(await req('POST', '/parcels', { pickup: P('hydra'), dropoff: P('harrach'), recipient_name: 'Omar Slimani', recipient_phone: '+213555777001', size: 'medium', weight_kg: 4, payment_method: 'cash', description: 'Shoe box' }, R[4].access_token), 'parcel'); ok(await req('POST', '/drivers/requests/' + pT.json.id + '/accept', {}, D.d0.token), 'accept');
  for (const st of ['picked_up', 'in_transit']) ok(await req('POST', '/parcels/' + pT.json.id + '/events', { stage: st, note: 'Scanned by driver app' }, D.d0.token), 'event');
  ok(await req('POST', '/parcels/' + pT.json.id + '/confirm-delivery', { pin: pT.json.delivery_pin === '1111' ? '2222' : '1111' }, D.d0.token), 'wrong pin');
  ok(await req('POST', '/parcels/' + pT.json.id + '/confirm-delivery', { pin: pT.json.delivery_pin === '1111' ? '3333' : '2222' }, D.d0.token), 'wrong pin 2');
  ok(await req('POST', '/parcels', { pickup: P('poste'), dropoff: P('ezzouar'), recipient_name: 'Meriem Taleb', recipient_phone: '+213555777002', size: 'small', weight_kg: 1, payment_method: 'cash' }, R[0].access_token), 'parcel created');
  ok(await req('POST', '/parcels', { pickup: P('bab'), dropoff: P('kouba'), recipient_name: 'Nassim Rahmani', recipient_phone: '+213555777003', size: 'large', weight_kg: 9, payment_method: 'cash' }, R[3].access_token), 'parcel created 2');
  const g2 = ok(await req('POST', '/goods-deliveries', { category: 'documents', pickup: P('hydra'), dropoff: P('poste'), description: 'Legal folder', payment_method: 'cash' }, R[2].access_token), 'goods');
  const g3 = ok(await req('POST', '/goods-deliveries', { category: 'clothes', pickup: P('kouba'), dropoff: P('bmr'), description: 'Two boxes', payment_method: 'cash' }, R[5].access_token), 'goods');
  ok(await req('POST', '/goods-deliveries/' + g3.json.id + '/assign', { driver_id: D.d0.pid }, admin), 'assign'); ok(await req('POST', '/goods-deliveries/' + g3.json.id + '/status', { status: 'picked_up' }, D.d0.token), 'picked');
  const f2 = await food(R[1], 3); ok(await req('POST', '/food-orders/' + f2.id + '/accept', {}, D.d0.token), 'food accept'); ok(await req('PATCH', '/food-orders/' + f2.id + '/status', { status: 'preparing' }, D.d0.token), 'preparing');
  await food(R[4], 2);
  void mID; void g2;

  /* ---- support tickets + offline requests */
  for (const [r0, subj, cat, msg] of [[R[0], 'Driver did not arrive', 'ride', 'My driver cancelled twice, please check.'], [R[3], 'Parcel PIN not received', 'parcel', 'The recipient did not get the delivery PIN.'], [R[5], 'Question about invoice', 'payment', 'Where can I find the receipt?']]) ok(await req('POST', '/support/tickets', { subject: subj, category: cat, message: msg }, r0.access_token), 'ticket');
  for (const [ph, a, b, vt, fare] of [['+213555880001', 'Hydra', 'Grande Poste', 'car', 700], ['+213555880002', 'Kouba', 'Bab El Oued', 'motorcycle', 450], ['+213555880003', 'El Harrach', 'Hydra', 'car', null]]) ok(await req('POST', '/offline-requests', { phone: ph, pickup: a, dropoff: b, vehicle_type: vt, ...(fare ? { proposed_fare: fare } : {}) }, admin), 'offline');

  /* ---- weekly commission: back-date accruals, roll settlements, submit payments */
  const ago = (days) => new Date(Date.now() - days * 864e5).toISOString();
  raw.prepare('UPDATE commission_accruals SET created_at = ? WHERE driver_id = ?').run(ago(24), D.d1.pid);
  raw.prepare('UPDATE commission_accruals SET created_at = ? WHERE driver_id = ?').run(ago(12), D.d2.pid);
  raw.prepare('UPDATE commission_accruals SET created_at = ? WHERE driver_id = ?').run(ago(22), D.d3.pid);
  raw.prepare('UPDATE commission_accruals SET created_at = ? WHERE driver_id = ?').run(ago(23), D.d4.pid);
  const run = ok(await req('POST', '/admin/commissions/run-settlement', {}, admin), 'run settlement'); console.log('settlement run', JSON.stringify(run.json));
  const settlementOf = async (d) => (await req('GET', '/drivers/commission/settlements', null, d.token)).json.data[0];
  const pay = async (d, method, withImage, reference, amount) => { const s = await settlementOf(d); const amt = amount || s.outstanding_dzd; const body = { method, amount_dzd: amt, reference }; if (withImage) return ok(await req('POST', '/drivers/commission/settlements/' + s.id + '/payments', null, d.token, form({ method, amount_dzd: String(amt), reference }, 'proof.png', png(360, 480, [250, 250, 255], [18, 161, 80]))), 'pay'); return ok(await req('POST', '/drivers/commission/settlements/' + s.id + '/payments', { ...body, proof_url: 'https://example.com/proofs/' + reference + '.png' }, d.token), 'pay'); };
  const p1 = await pay(D.d1, 'flexy', true, 'FX-20933');                 // pending, with uploaded proof image (overdue, blocked)
  const p2 = await pay(D.d2, 'baridimob', false, 'BM-77120');            // pending, external proof link
  const p3 = await pay(D.d3, 'flexy', true, 'FX-20871');                 // will be approved -> paid
  const p4 = await pay(D.d4, 'baridimob', false, 'BM-77001');            // will be rejected
  ok(await req('POST', '/admin/commissions/payments/' + p3.json.id + '/approve', {}, admin), 'approve pay');
  ok(await req('POST', '/admin/commissions/payments/' + p4.json.id + '/reject', { reason: 'Proof image unreadable, please resubmit' }, admin), 'reject pay');
  void p1; void p2;
  // a third pending payment (kept for the e2e reject) from d4 resubmitting
  await pay(D.d4, 'flexy', true, 'FX-20990');
  ok(await req('PATCH', '/admin/drivers/' + D.d0.pid + '/commission-rate', { rate: 0.12, note: 'Loyalty rate for top driver' }, admin), 'driver rate');

  /* ---- payment instructions, config history, staff */
  ok(await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '0555 00 11 22', holder: 'BUBU SARL' }, baridimob: { rip: '00799999 0012345678 41', holder: 'BUBU SARL' }, chargily: { enabled: false } }, admin), 'payment info');
  ok(await req('PATCH', '/admin/config', { food_delivery_per_km_dzd: 95 }, admin), 'cfg'); ok(await req('PATCH', '/admin/config', { food_delivery_per_km_dzd: 90 }, admin), 'cfg');
  ok(await req('PATCH', '/admin/config', { commission_rate: 0.18, note: 'Seasonal test' }, admin), 'cfg'); ok(await req('PATCH', '/admin/config', { commission_rate: 0.15, note: 'Back to standard' }, admin), 'cfg');
  const staff = [['Sofia Meziane', ['users.view', 'drivers.view', 'rides.view', 'parcels.view', 'goods.view', 'tickets.view', 'tickets.manage', 'offline.view', 'offline.manage']],
    ['Farid Haddou', ['stats.view', 'finance.view', 'finance.manage', 'payments.confirm', 'commissions.view', 'commissions.manage', 'commissions.review', 'config.view']],
    ['Djamel Rezig', ['users.view', 'drivers.view', 'drivers.approve', 'drivers.manage']],
    ['Aicha Boudiaf', ['stats.view', 'users.view', 'drivers.view', 'rides.view', 'parcels.view', 'goods.view', 'finance.view', 'commissions.view', 'config.view', 'audit.view']],
    ['Mehdi Zerrouki', ['stats.view', 'rides.view', 'rides.cancel', 'parcels.view', 'parcels.cancel', 'goods.view', 'goods.cancel']]];
  const sids = []; for (const [nm, perms] of staff) { const ph = phoneOf(); const r = ok(await req('POST', '/admin/staff', { phone: ph, full_name: nm, permissions: perms }, admin), 'staff'); sids.push(r.json.id); }
  ok(await req('PATCH', '/admin/staff/' + sids[4] + '/suspend', {}, admin), 'suspend staff');
  const fin = await req('GET', '/admin/commissions/overview', null, admin); console.log('commission overview', JSON.stringify(fin.json));
  console.log('Seed complete. Admin: +213555000000 / OTP 1234 (dev). Staff phones are listed in Staff.');
})().catch((e) => { console.error('SEED FAILED', e); process.exit(1); });
