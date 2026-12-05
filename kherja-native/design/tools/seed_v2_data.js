#!/usr/bin/env node
/* ===========================================================================================
 * BUBU ADMIN v2 — DEV / DEMO SEED for SOS, offline mesh and regional pricing (TEST DATA ONLY — NOT REAL DATA)
 * Everything goes through the public HTTP API of a THROWAWAY dev server (real signed mesh envelopes, real SOS alerts).
 *   KHERJA_BASE=http://localhost:PORT/api/v1 KHERJA_DB=/path/scratch.db node design/tools/seed_v2_data.js
 * ========================================================================================= */
'use strict';
const crypto = require('node:crypto');
const path = require('node:path');
const U = require(path.join(__dirname, '..', '..', 'backend', 'server', 'test-v2-util.js'));
const { req, phone, login, adminLogin, deviceKey } = U;
const signingString = (e) => ['BUBU_MESH_V1', e.protocol_version, e.message_id, e.request_id, e.origin_device_id, e.created_at_utc, e.expires_at_utc, e.max_hops, e.message_type, e.payload].map(String).join('|');
function envelope(key, dev, type, payload, o) {
  const x = o || {}; const now = Date.now();
  const e = { protocol_version: 1, message_id: x.message_id || crypto.randomUUID(), request_id: x.request_id || ('req_' + crypto.randomUUID().slice(0, 8)), origin_device_id: dev,
    created_at_utc: x.created ?? now - 5000, expires_at_utc: x.expires ?? now + 10 * 60 * 1000, hop_count: x.hop_count ?? 1, max_hops: x.max_hops ?? 5, message_type: type,
    payload: Buffer.from(JSON.stringify(payload)).toString('base64') };
  e.signature = key.sign(signingString(e)); return e;
}
(async () => {
  const admin = await adminLogin();
  // ---- SOS
  const names = ['Yasmine Haddad', 'Karim Boudiaf', 'Lina Merabet', 'Anis Cherif', 'Nadia Saidi'];
  const pax = []; for (const n of names) { const ph = phone(); await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234', full_name: n, role: 'rider' }); pax.push({ token: r.json.access_token, user: r.json.user, name: n }); }
  await req('POST', '/users/me/emergency-contacts', { name: 'Samira (sister)', phone: '+213555010101', relation: 'sister' }, pax[0].token);
  await req('POST', '/users/me/emergency-contacts', { name: 'Omar (friend)', phone: '+213555010102', relation: 'friend' }, pax[0].token);
  const now = new Date().toISOString();
  const sos = async (p, b) => { const r = await req('POST', '/sos', { captured_at: now, client_event_id: crypto.randomUUID(), ...b }, p.token); if (r.status !== 201) console.log('! sos', r.status, JSON.stringify(r.json)); return r.json; };
  const s1 = await sos(pax[0], { source: 'online', latitude: 36.7521, longitude: 3.0489, accuracy_m: 7 });
  const s2 = await sos(pax[1], { source: 'mesh' });
  const s3 = await sos(pax[2], { source: 'sms_fallback', latitude: 36.7119, longitude: 3.1207, accuracy_m: 25 });
  const s4 = await sos(pax[3], { source: 'online', latitude: 36.765, longitude: 3.055, accuracy_m: 12 });
  const s5 = await sos(pax[4], { source: 'online', latitude: 36.76, longitude: 3.06, accuracy_m: 10 });
  await req('POST', '/sos/' + s5.id + '/cancel', {}, pax[4].token);
  await req('POST', '/admin/sos/' + s3.id + '/acknowledge', { note: 'Called the rider, no answer yet' }, admin);
  await req('POST', '/admin/sos/' + s4.id + '/acknowledge', {}, admin); await req('POST', '/admin/sos/' + s4.id + '/resolve', { note: 'False alarm confirmed by phone' }, admin);
  console.log('SOS seeded: open', s1.id.slice(0, 8), s2.id.slice(0, 8), 'ack', s3.id.slice(0, 8), 'resolved', s4.id.slice(0, 8), 'cancelled', s5.id.slice(0, 8));
  // ---- mesh (real ECDSA device keys, signed envelopes)
  const origin = await login(phone()); const relay = await login(phone()); const key = deviceKey(); const DEV = 'seed-dev-' + crypto.randomUUID().slice(0, 6); const rogue = deviceKey();
  await req('POST', '/devices/keys', { device_id: DEV, public_key_spki_b64: key.spki }, origin.token);
  await req('PATCH', '/users/me', { mesh_relay_enabled: true }, relay.token);
  const ride = { pickup: { address_text: 'Hay Hydra', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste', latitude: 36.771, longitude: 3.059 }, vehicle_type: 'car', proposed_fare: 400 };
  const e1 = envelope(key, DEV, 'RIDE_REQUEST', ride, { hop_count: 3 }); const e2 = envelope(key, DEV, 'RIDE_REQUEST', ride, { hop_count: 2 });
  const sync = async (envs, tk) => (await req('POST', '/mesh/sync', { envelopes: envs }, tk)).json;
  await sync([e1], relay.token); await sync([e2], origin.token); await sync([e1], relay.token);
  const bad = envelope(key, DEV, 'RIDE_REQUEST', ride); bad.payload = Buffer.from('{}').toString('base64');
  const r = await sync([envelope(key, DEV, 'RIDE_REQUEST', ride, { created: Date.now() - 20 * 60e3, expires: Date.now() - 60e3 }), bad, envelope(rogue, DEV, 'RIDE_REQUEST', ride), envelope(key, DEV, 'RIDE_REQUEST', ride, { hop_count: 6 })], origin.token);
  console.log('mesh seeded', JSON.stringify((r.results || []).map((x) => x.result)));
  // ---- pricing v2
  const put = (w, b) => req('PUT', '/admin/pricing/regions/' + w, b, admin);
  await put('oran', { per_km_car_dzd: 45, min_fare_car_dzd: 300, grocery_per_km_dzd: 95 }); await put('constantine', { per_km_motorcycle_dzd: 42, parcel_per_km_dzd: 65 });
  console.log('regions seeded');
})().catch((e) => { console.error(e); process.exit(1); });
