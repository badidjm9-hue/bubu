// Contracts v2 §3 — BUBU Mesh sync: real ECDSA P-256 keys generated here, signed BUBU_MESH_V1 envelopes,
// replay / expired / over-hop / bad-signature / duplicate / DRIVER_ACK → negotiation thread / consent / admin.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v2.db node test-mesh.js
'use strict';
const crypto = require('node:crypto');
const { makeChecker, req, phone, login, adminLogin, makeDriver, makeStaff, rawDb, deviceKey } = require('./test-v2-util');
const { check, done } = makeChecker('MESH TESTS');

// Signed string (see server.js meshSigningString / openapi MeshEnvelope): hop_count is NOT signed.
const signingString = (e) => ['BUBU_MESH_V1', e.protocol_version, e.message_id, e.request_id, e.origin_device_id, e.created_at_utc, e.expires_at_utc, e.max_hops, e.message_type, e.payload].map(String).join('|');
function envelope(key, deviceId, type, payload, o) {
  const opts = o || {};
  const now = Date.now();
  const e = { protocol_version: 1, message_id: opts.message_id || crypto.randomUUID(), request_id: opts.request_id || ('req_' + crypto.randomUUID().slice(0, 8)),
    origin_device_id: deviceId, created_at_utc: opts.created ?? now - 5000, expires_at_utc: opts.expires ?? now + 10 * 60 * 1000,
    hop_count: opts.hop_count ?? 1, max_hops: opts.max_hops ?? 5, message_type: type,
    payload: Buffer.from(JSON.stringify(payload)).toString('base64') };
  e.signature = key.sign(signingString(e));
  return e;
}

(async () => {
  const admin = await adminLogin();
  const pax = await login(phone());
  const relay = await login(phone());
  const drv = await makeDriver(admin);
  const raw = rawDb();
  const sync = (envs, tk) => req('POST', '/mesh/sync', { envelopes: envs }, tk);
  const paxKey = deviceKey(), drvKey = deviceKey(), rogueKey = deviceKey();
  const PAX_DEV = 'pax-dev-' + crypto.randomUUID().slice(0, 6), DRV_DEV = 'drv-dev-' + crypto.randomUUID().slice(0, 6);
  check('device keys registered', (await req('POST', '/devices/keys', { device_id: PAX_DEV, public_key_spki_b64: paxKey.spki }, pax.token)).status === 201
    && (await req('POST', '/devices/keys', { device_id: DRV_DEV, public_key_spki_b64: drvKey.spki }, drv.token)).status === 201);
  const me = await req('GET', '/users/me', null, relay.token);
  check('mesh_relay_enabled defaults to false', me.json.mesh_relay_enabled === false);
  const ridePayload = { pickup: { address_text: 'Hay Hydra', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste', latitude: 36.771, longitude: 3.059 }, vehicle_type: 'car', proposed_fare: 400 };

  // ---- RIDE_REQUEST relayed by another user: consent required
  const reqId = 'req_' + crypto.randomUUID().slice(0, 10);
  const rr = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { request_id: reqId, hop_count: 2 });
  const noConsent = await sync([rr], relay.token);
  check('relay without consent → invalid (relay_consent_required)', noConsent.json.results[0].result === 'invalid' && /relay_consent_required/.test(noConsent.json.results[0].detail), JSON.stringify(noConsent.json));
  const badConsent = await req('PATCH', '/users/me', { mesh_relay_enabled: 'yes' }, relay.token);
  check('PATCH mesh_relay_enabled non-boolean → 400', badConsent.status === 400);
  const on = await req('PATCH', '/users/me', { mesh_relay_enabled: true }, relay.token);
  check('PATCH /users/me {mesh_relay_enabled:true}', on.status === 200 && on.json.mesh_relay_enabled === true);
  const acc = await sync([rr], relay.token);
  const a0 = acc.json.results[0];
  check('relayed RIDE_REQUEST → accepted(resource_id = ride)', a0.result === 'accepted' && a0.resource_type === 'ride' && !!a0.resource_id, JSON.stringify(a0));
  const ride = raw.prepare('SELECT * FROM rides WHERE id = ?').get(a0.resource_id);
  check('real ride created for the ORIGINATOR (not the relay), sync_state confirmed_online', ride && ride.rider_id === pax.user.id && ride.sync_state === 'confirmed_online' && ride.status === 'offered');

  // ---- duplicate / replay
  const again = await sync([rr], relay.token);
  check('same envelope again → duplicate (same resource)', again.json.results[0].result === 'duplicate' && again.json.results[0].resource_id === a0.resource_id);
  const hopped = { ...rr, hop_count: 3 };
  const replayHop = await sync([hopped], pax.token);
  check('replay after a further hop (hop_count unsigned) → duplicate', replayHop.json.results[0].result === 'duplicate');
  const sameReq = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { request_id: reqId });
  const dupReq = await sync([sameReq], pax.token);
  check('new message_id, same request_id → duplicate, no second ride', dupReq.json.results[0].result === 'duplicate' && dupReq.json.results[0].resource_id === a0.resource_id
    && raw.prepare('SELECT COUNT(*) c FROM mesh_requests WHERE request_id = ?').get(reqId).c === 1);
  const fresh = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload);
  const par = await Promise.all([sync([fresh], pax.token), sync([fresh], relay.token)]);
  const parRes = par.map((p) => p.json.results[0].result).sort();
  check('same envelope synced concurrently by two devices → one accepted, one duplicate', JSON.stringify(parRes) === JSON.stringify(['accepted', 'duplicate']), parRes.join(','));

  // ---- rejections
  const expired = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { created: Date.now() - 20 * 60e3, expires: Date.now() - 60e3 });
  const overHop = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { hop_count: 6, max_hops: 5 });
  const maxHops6 = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { hop_count: 1, max_hops: 6 });
  const tampered = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload); tampered.payload = Buffer.from(JSON.stringify({ ...ridePayload, proposed_fare: 1 })).toString('base64');
  const rogue = envelope(rogueKey, PAX_DEV, 'RIDE_REQUEST', ridePayload);
  const unknownDev = envelope(rogueKey, 'never-registered', 'RIDE_REQUEST', ridePayload);
  const future = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { created: Date.now() + 3600e3, expires: Date.now() + 7200e3 });
  const longTtl = envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { expires: Date.now() + 48 * 3600e3 });
  const badType = envelope(paxKey, PAX_DEV, 'TELEPORT', ridePayload);
  const maxHopTampered = { ...envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { max_hops: 2 }), max_hops: 5 };
  const rej = await sync([expired, overHop, maxHops6, tampered, rogue, unknownDev, future, longTtl, badType, maxHopTampered, { protocol_version: 2 }], pax.token);
  const got = rej.json.results.map((r) => r.result);
  const want = ['expired', 'invalid', 'invalid', 'bad_signature', 'bad_signature', 'bad_signature', 'invalid', 'invalid', 'invalid', 'bad_signature', 'invalid'];
  check('expired / over-hop / max_hops>5 / tampered payload / wrong key / unknown device / future / TTL>24h / bad type / raised max_hops / bad version',
    JSON.stringify(got) === JSON.stringify(want), JSON.stringify(got));
  check('over-hop detail says over_hop', /over_hop/.test(rej.json.results[1].detail));
  const ridesAfter = raw.prepare('SELECT COUNT(*) c FROM rides WHERE rider_id = ?').get(pax.user.id).c;
  check('no rejected envelope created a ride (2 rides total)', ridesAfter === 2, 'rides=' + ridesAfter);

  // ---- DRIVER_ACK → the driver's negotiation thread; passenger-only confirmation preserved
  const ack = envelope(drvKey, DRV_DEV, 'DRIVER_ACK', { fare_dzd: 420 }, { request_id: reqId });
  const ackRes = (await sync([ack], relay.token)).json.results[0];
  check('DRIVER_ACK (resolved by request_id) → accepted(resource = driver_offer)', ackRes.result === 'accepted' && ackRes.resource_type === 'driver_offer', JSON.stringify(ackRes));
  const threads = await req('GET', '/rides/' + a0.resource_id + '/driver-offers', null, pax.token);
  const th = threads.json.data.find((o) => o.id === ackRes.resource_id);
  check('passenger sees the mesh driver thread (driver, fare 420, pending)', th && th.driver_id === drv.pid && th.current_fare_dzd === 420 && th.status === 'pending' && th.events.length === 1);
  const stillOpen = await req('GET', '/rides/' + a0.resource_id, null, pax.token);
  check('INVARIANT: a DRIVER_ACK never confirms the ride', ['searching', 'offered', 'counter_offered'].includes(stillOpen.json.status));
  const ack2 = (await sync([envelope(drvKey, DRV_DEV, 'DRIVER_ACK', { fare_dzd: 430 }, { request_id: reqId })], drv.token)).json.results[0];
  check('second DRIVER_ACK while the thread is open → duplicate (same thread)', ack2.result === 'duplicate' && ack2.resource_id === ackRes.resource_id);
  const paxAck = (await sync([envelope(paxKey, PAX_DEV, 'DRIVER_ACK', { ride_id: a0.resource_id }, {})], pax.token)).json.results[0];
  check('DRIVER_ACK signed by a non-driver → invalid', paxAck.result === 'invalid');
  const drvConfirm = (await sync([envelope(drvKey, DRV_DEV, 'BOOKING_CONFIRM', { offer_id: ackRes.resource_id })], drv.token)).json.results[0];
  check('BOOKING_CONFIRM signed by the DRIVER → invalid (passenger-only confirmation)', drvConfirm.result === 'invalid', JSON.stringify(drvConfirm));
  const confirm = (await sync([envelope(paxKey, PAX_DEV, 'BOOKING_CONFIRM', { offer_id: ackRes.resource_id })], relay.token)).json.results[0];
  const rideNow = await req('GET', '/rides/' + a0.resource_id, null, pax.token);
  check('BOOKING_CONFIRM by the passenger → ride accepted with that driver at 420, one trip', confirm.result === 'accepted' && rideNow.json.status === 'accepted' && rideNow.json.driver_id === drv.pid
    && rideNow.json.fare_dzd === 420 && raw.prepare('SELECT COUNT(*) c FROM trips WHERE ride_id = ?').get(a0.resource_id).c === 1, JSON.stringify(confirm));

  // ---- originator state
  const st = await req('GET', '/mesh/requests/' + reqId, null, pax.token);
  check('GET /mesh/requests/:request_id (originator) → current server state', st.status === 200 && st.json.resource_id === a0.resource_id && st.json.status === 'accepted' && st.json.sync_state === 'confirmed_online');
  const stOther = await req('GET', '/mesh/requests/' + reqId, null, relay.token);
  check('GET /mesh/requests/:request_id by a non-originator → 404', stOther.status === 404);

  // ---- DELIVERY_REQUEST / SOS_ALERT / CANCEL
  const dReq = 'req_' + crypto.randomUUID().slice(0, 10);
  const del = (await sync([envelope(paxKey, PAX_DEV, 'DELIVERY_REQUEST', { kind: 'parcel', pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'R', recipient_phone: '+213555987654', size: 'small' }, { request_id: dReq })], relay.token));
  const d0 = del.json.results[0];
  const parcel = raw.prepare('SELECT * FROM parcels WHERE id = ?').get(d0.resource_id);
  check('DELIVERY_REQUEST → real parcel for the originator, confirmed_online, 6-digit PIN', d0.result === 'accepted' && parcel && parcel.sender_id === pax.user.id && parcel.sync_state === 'confirmed_online' && parcel.pin_length === 6);
  check('the PIN never travels back through the relay response', !/\b\d{6}\b/.test(JSON.stringify(del.json).replace(/[0-9a-f-]{36}/g, '')));
  const pinOwner = await req('GET', '/parcels/' + d0.resource_id + '/pin', null, pax.token);
  check('originator reads the PIN with GET /parcels/:id/pin', pinOwner.status === 200 && /^\d{6}$/.test(pinOwner.json.pin));
  const sosRes = (await sync([envelope(paxKey, PAX_DEV, 'SOS_ALERT', { latitude: 36.7, longitude: 3.0, accuracy_m: 30 })], relay.token)).json.results[0];
  const sosRow = raw.prepare('SELECT * FROM sos_alerts WHERE id = ?').get(sosRes.resource_id);
  check('SOS_ALERT → SOS alert for the originator with source=mesh', sosRes.result === 'accepted' && sosRow && sosRow.user_id === pax.user.id && sosRow.source === 'mesh');
  const cReq = 'req_' + crypto.randomUUID().slice(0, 10);
  const r2 = (await sync([envelope(paxKey, PAX_DEV, 'RIDE_REQUEST', ridePayload, { request_id: cReq })], pax.token)).json.results[0];
  const cancel = (await sync([envelope(paxKey, PAX_DEV, 'CANCEL', {}, { request_id: cReq })], pax.token)).json.results[0];
  check('CANCEL → the originator\'s mesh ride is cancelled', cancel.result === 'accepted' && raw.prepare('SELECT status FROM rides WHERE id = ?').get(r2.resource_id).status === 'cancelled');

  // ---- input bounds
  const tooMany = await sync(Array.from({ length: 51 }, () => ({})), pax.token);
  check('more than 50 envelopes → 400', tooMany.status === 400);
  const unauth = await req('POST', '/mesh/sync', { envelopes: [rr] });
  check('unauthenticated /mesh/sync → 401', unauth.status === 401);

  // ---- admin
  const noPerm = await makeStaff(admin, ['stats.view']);
  const meshStaff = await makeStaff(admin, ['mesh.view']);
  check('staff without mesh.view → 403', (await req('GET', '/admin/mesh/stats', null, noPerm)).status === 403 && (await req('GET', '/admin/mesh/events', null, noPerm)).status === 403);
  const stats = await req('GET', '/admin/mesh/stats', null, meshStaff);
  check('admin mesh stats (mesh.view): accepted/duplicate/expired/bad_signature/invalid counted', stats.status === 200 && ['accepted', 'duplicate', 'expired', 'bad_signature', 'invalid'].every((k) => stats.json.by_result[k] > 0)
    && stats.json.accepted_by_type.RIDE_REQUEST >= 3 && stats.json.relay_opt_in_users >= 1, JSON.stringify(stats.json));
  const evs = await req('GET', '/admin/mesh/events?result=bad_signature', null, meshStaff);
  check('admin mesh events filter by result, never stores the payload', evs.status === 200 && evs.json.data.length >= 4 && evs.json.data.every((x) => x.result === 'bad_signature' && !('payload' in x)));
  check('accepted message_id is unique in mesh_events', raw.prepare("SELECT COUNT(*) c FROM mesh_events WHERE message_id = ? AND result = 'accepted'").get(rr.message_id).c === 1);
  raw.close();
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
