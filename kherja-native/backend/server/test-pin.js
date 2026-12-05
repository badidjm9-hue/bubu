// Contracts v2 §1 — 6-digit secure delivery PIN + offline signed confirmations (real HTTP + real ECDSA P-256).
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v2.db node test-pin.js
'use strict';
const crypto = require('node:crypto');
const { makeChecker, req, phone, login, adminLogin, makeDriver, rawDb, deviceKey } = require('./test-v2-util');
const { pinVerify } = require('./db');
const { check, done } = makeChecker('PIN TESTS');

(async () => {
  const admin = await adminLogin();
  const sender = await login(phone());
  const stranger = await login(phone());
  const drv = await makeDriver(admin);
  const drv2 = await makeDriver(admin);
  const raw = rawDb();
  const parcelBody = { pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, recipient_name: 'Rec', recipient_phone: '+213555987654', size: 'small', payment_method: 'cash' };
  const newParcel = async () => {
    const p = await req('POST', '/parcels', parcelBody, sender.token);
    await req('POST', '/parcels/' + p.json.id + '/assign', { driver_id: drv.pid }, admin);
    return p.json;
  };
  const events = (type, id) => raw.prepare('SELECT result, source, actor_id FROM delivery_pin_events WHERE order_type = ? AND order_id = ? ORDER BY created_at, rowid').all(type, id);
  const other = (pin) => (pin === '000000' ? '111111' : '000000');

  // ---- creation + visibility
  const p1 = await newParcel();
  check('parcel PIN is 6 digits, returned once at creation', /^\d{6}$/.test(p1.delivery_pin || ''), p1.delivery_pin);
  const row1 = raw.prepare('SELECT * FROM parcels WHERE id = ?').get(p1.id);
  check('stored: scrypt hash, pin_length 6, expiry ~72 h, encrypted copy (no plaintext)', row1.delivery_pin_hash.startsWith('scrypt$v1$') && row1.pin_length === 6
    && Math.abs(Date.parse(row1.pin_expires_at) - Date.now() - 72 * 3600e3) < 120e3 && row1.delivery_pin_enc && !row1.delivery_pin_enc.includes(p1.delivery_pin));
  const sGet = await req('GET', '/parcels/' + p1.id, null, sender.token);
  const dGet = await req('GET', '/parcels/' + p1.id, null, drv.token);
  check('GET parcel (sender and driver) never contains the PIN', !JSON.stringify(sGet.json).includes(p1.delivery_pin) && dGet.status === 200 && !JSON.stringify(dGet.json).includes(p1.delivery_pin));
  const drvList = await req('GET', '/drivers/requests', null, drv.token);
  check('driver request list never contains the PIN', !JSON.stringify(drvList.json || {}).includes('delivery_pin'));
  const own = await req('GET', '/parcels/' + p1.id + '/pin', null, sender.token);
  check('owner GET /parcels/:id/pin → the same PIN', own.status === 200 && own.json.pin === p1.delivery_pin && own.json.pin_length === 6, JSON.stringify(own.json));
  for (const [who, tk] of [['assigned driver', drv.token], ['stranger', stranger.token], ['admin', admin]]) {
    const r = await req('GET', '/parcels/' + p1.id + '/pin', null, tk);
    check('GET pin by ' + who + ' → 403', r.status === 403, 'HTTP ' + r.status);
  }

  // ---- confirm: format / wrong / success / reuse
  const fmt = await req('POST', '/parcels/' + p1.id + '/confirm-delivery', { pin: '1234' }, drv.token);
  check('4-digit PIN on a 6-digit order → 400', fmt.status === 400, 'HTTP ' + fmt.status);
  const wrong = await req('POST', '/parcels/' + p1.id + '/confirm-delivery', { pin: other(p1.delivery_pin) }, drv.token);
  check('wrong PIN → 401 and attempts=1', wrong.status === 401 && raw.prepare('SELECT delivery_pin_attempts a FROM parcels WHERE id = ?').get(p1.id).a === 1);
  const notMine = await req('POST', '/parcels/' + p1.id + '/confirm-delivery', { pin: p1.delivery_pin }, drv2.token);
  check('another driver cannot confirm (403)', notMine.status === 403);
  const ok = await req('POST', '/parcels/' + p1.id + '/confirm-delivery', { pin: p1.delivery_pin }, drv.token);
  const row1b = raw.prepare('SELECT * FROM parcels WHERE id = ?').get(p1.id);
  check('correct PIN → 200 delivered, pin_used_at set, successful attempt not counted', ok.status === 200 && ok.json.status === 'delivered' && !!row1b.pin_used_at && row1b.delivery_pin_attempts === 1);
  const reuse = await req('POST', '/parcels/' + p1.id + '/confirm-delivery', { pin: p1.delivery_pin }, drv.token);
  check('re-using the PIN → 409', reuse.status === 409);
  const ownAfter = await req('GET', '/parcels/' + p1.id + '/pin', null, sender.token);
  check('owner GET pin after delivery → 409', ownAfter.status === 409);
  const ev1 = events('parcel', p1.id).map((e) => e.result);
  check('every attempt logged in delivery_pin_events', ['bad_format', 'wrong_pin', 'verified', 'already_delivered'].every((r) => ev1.includes(r)) && ev1.includes('owner_viewed'), ev1.join(','));

  // ---- lockout (max 5) incl. concurrent guesses
  const p2 = await newParcel();
  const guesses = await Promise.all(Array.from({ length: 10 }, (_, i) => req('POST', '/parcels/' + p2.id + '/confirm-delivery', { pin: String(100000 + i).replace(p2.delivery_pin, '999999') }, drv.token)));
  const c401 = guesses.filter((g) => g.status === 401).length, c409 = guesses.filter((g) => g.status === 409).length;
  check('10 concurrent wrong guesses: exactly 5 counted (401), the rest 409 locked', c401 === 5 && c409 === 5, '401=' + c401 + ' 409=' + c409);
  check('attempts stored = 5', raw.prepare('SELECT delivery_pin_attempts a FROM parcels WHERE id = ?').get(p2.id).a === 5);
  const lockedOk = await req('POST', '/parcels/' + p2.id + '/confirm-delivery', { pin: p2.delivery_pin }, drv.token);
  check('locked: even the correct PIN → 409 PIN_LOCKED', lockedOk.status === 409 && lockedOk.json.code === 'PIN_LOCKED');

  // ---- expiry
  const p3 = await newParcel();
  raw.prepare('UPDATE parcels SET pin_expires_at = ? WHERE id = ?').run(new Date(Date.now() - 1000).toISOString(), p3.id);
  const exp = await req('POST', '/parcels/' + p3.id + '/confirm-delivery', { pin: p3.delivery_pin }, drv.token);
  check('expired PIN → 410 PIN_EXPIRED', exp.status === 410 && exp.json.code === 'PIN_EXPIRED', 'HTTP ' + exp.status);
  const expGet = await req('GET', '/parcels/' + p3.id + '/pin', null, sender.token);
  check('owner GET pin when expired → 410', expGet.status === 410);

  // ---- policy from platform_config
  await req('PATCH', '/admin/config', { delivery_pin_max_attempts: 3, delivery_pin_ttl_hours: 1 }, admin);
  const p4 = await newParcel();
  const r4 = raw.prepare('SELECT pin_expires_at FROM parcels WHERE id = ?').get(p4.id);
  check('delivery_pin_ttl_hours=1 → new PIN expires in ~1 h', Math.abs(Date.parse(r4.pin_expires_at) - Date.now() - 3600e3) < 120e3);
  for (let i = 0; i < 3; i++) await req('POST', '/parcels/' + p4.id + '/confirm-delivery', { pin: other(p4.delivery_pin) }, drv.token);
  const lock3 = await req('POST', '/parcels/' + p4.id + '/confirm-delivery', { pin: p4.delivery_pin }, drv.token);
  check('delivery_pin_max_attempts=3 → locked after 3', lock3.status === 409);
  await req('PATCH', '/admin/config', { delivery_pin_max_attempts: 5, delivery_pin_ttl_hours: 72 }, admin);
  const badPolicy = await req('PATCH', '/admin/config', { delivery_pin_max_attempts: 0 }, admin);
  check('invalid PIN policy (max_attempts 0) → 400', badPolicy.status === 400);

  // ---- legacy 4-digit row keeps verifying (and is upgraded to scrypt)
  const p5 = await newParcel();
  const legacyHash = crypto.createHash('sha256').update('4821|kherja-pin-salt').digest('hex');
  raw.prepare('UPDATE parcels SET delivery_pin_hash = ?, pin_length = 4, pin_expires_at = NULL, delivery_pin_enc = NULL WHERE id = ?').run(legacyHash, p5.id);
  const lgGet = await req('GET', '/parcels/' + p5.id + '/pin', null, sender.token);
  check('legacy row: owner GET pin → 409 PIN_NOT_RECOVERABLE', lgGet.status === 409 && lgGet.json.code === 'PIN_NOT_RECOVERABLE');
  const lg6 = await req('POST', '/parcels/' + p5.id + '/confirm-delivery', { pin: '482100' }, drv.token);
  check('legacy row: 6 digits → 400 (length must equal pin_length 4)', lg6.status === 400);
  const lgOk = await req('POST', '/parcels/' + p5.id + '/confirm-delivery', { pin: '4821' }, drv.token);
  const lgRow = raw.prepare('SELECT delivery_pin_hash h FROM parcels WHERE id = ?').get(p5.id);
  check('legacy 4-digit PIN verifies → delivered, hash upgraded to scrypt', lgOk.status === 200 && lgRow.h.startsWith('scrypt$v1$') && pinVerify('4821', lgRow.h));

  // ---- goods (incl. new category) + food
  const g = await req('POST', '/goods-deliveries', { category: 'grocery', pickup_address: 'Hay Hydra', dropoff_address: 'Grande Poste', description: 'Veg' }, sender.token);
  check('goods (grocery) PIN is 6 digits', g.status === 201 && /^\d{6}$/.test(g.json.delivery_pin) && g.json.category === 'grocery', 'HTTP ' + g.status);
  const gPin = await req('GET', '/goods-deliveries/' + g.json.id + '/pin', null, sender.token);
  check('goods owner GET pin', gPin.status === 200 && gPin.json.pin === g.json.delivery_pin);
  await req('POST', '/goods-deliveries/' + g.json.id + '/assign', { driver_id: drv.pid }, admin);
  const gConf = await req('POST', '/goods-deliveries/' + g.json.id + '/confirm-delivery', { pin: g.json.delivery_pin }, drv.token);
  check('goods confirm with 6-digit PIN → delivered', gConf.status === 200 && gConf.json.status === 'delivered');
  const rest = (await req('GET', '/restaurants', null, sender.token)).json.data[0];
  const menu = (await req('GET', '/restaurants/' + rest.id + '/menu', null, sender.token)).json.data;
  const fo = await req('POST', '/food-orders', { restaurant_id: rest.id, items: [{ menu_item_id: menu[0].id, quantity: 1 }], delivery_address: 'Grande Poste', payment_method: 'cash' }, sender.token);
  check('food order PIN is 6 digits', fo.status === 201 && /^\d{6}$/.test(fo.json.delivery_pin));
  const foPinDrv = await req('GET', '/food-orders/' + fo.json.id + '/pin', null, drv.token);
  const foPin = await req('GET', '/food-orders/' + fo.json.id + '/pin', null, sender.token);
  check('food: customer GET pin 200, courier 403', foPin.status === 200 && foPin.json.pin === fo.json.delivery_pin && foPinDrv.status === 403);
  await req('POST', '/food-orders/' + fo.json.id + '/accept', {}, drv.token);
  const foConf = await req('POST', '/food-orders/' + fo.json.id + '/confirm-delivery', { pin: fo.json.delivery_pin }, drv.token);
  check('food confirm with 6-digit PIN → delivered', foConf.status === 200 && foConf.json.status === 'delivered');

  // ---- admin detail: status, never the PIN
  const p6 = await newParcel();
  await req('POST', '/parcels/' + p6.id + '/confirm-delivery', { pin: other(p6.delivery_pin) }, drv.token);
  const ad = await req('GET', '/admin/parcels/' + p6.id, null, admin);
  const ps = ad.json && ad.json.pin_status;
  check('admin detail: attempts/locked/expired/used_at/max, no PIN anywhere', ad.status === 200 && ps.attempts === 1 && ps.locked === false && ps.expired === false && ps.used_at === null && ps.max_attempts === 5
    && !JSON.stringify(ad.json).includes(p6.delivery_pin) && Array.isArray(ad.json.pin_events), JSON.stringify(ps));

  // ---- offline signed confirmations
  const key = deviceKey();
  const badKey = await req('POST', '/devices/keys', { device_id: 'drv-phone-1', public_key_spki_b64: crypto.generateKeyPairSync('ec', { namedCurve: 'secp384r1' }).publicKey.export({ type: 'spki', format: 'der' }).toString('base64') }, drv.token);
  check('device key: non-P-256 key → 400', badKey.status === 400);
  const reg = await req('POST', '/devices/keys', { device_id: 'drv-phone-1', public_key_spki_b64: key.spki }, drv.token);
  check('device key registered (201)', reg.status === 201 && reg.json.status === 'active');
  const ev = (order, type, pin, k, enc) => {
    const e = { event_id: crypto.randomUUID(), order_type: type, order_id: order, pin, confirmed_at_device: new Date().toISOString(), device_id: 'drv-phone-1' };
    e.signature = (k || key).sign([e.event_id, e.order_type, e.order_id, e.pin, e.confirmed_at_device].join('|'), enc);
    return e;
  };
  const sync = (events, tk) => req('POST', '/sync/delivery-confirmations', { events }, tk || drv.token);
  const o1 = await newParcel(), o2 = await newParcel(), o3 = await newParcel(), o4 = await newParcel(), o5 = await newParcel();
  const good = ev(o1.id, 'parcel', o1.delivery_pin);
  const forged = ev(o2.id, 'parcel', o2.delivery_pin, deviceKey());
  const wrongPin = ev(o3.id, 'parcel', other(o3.delivery_pin));
  raw.prepare('UPDATE parcels SET pin_expires_at = ? WHERE id = ?').run(new Date(Date.now() - 1000).toISOString(), o4.id);
  const expired = ev(o4.id, 'parcel', o4.delivery_pin);
  raw.prepare('UPDATE parcels SET delivery_pin_attempts = 5 WHERE id = ?').run(o5.id);
  const locked = ev(o5.id, 'parcel', o5.delivery_pin);
  const tampered = { ...ev(o2.id, 'parcel', o2.delivery_pin) }; tampered.pin = other(o2.delivery_pin);
  const s1 = await sync([good, forged, wrongPin, expired, locked, tampered, { event_id: 'nope' }]);
  const res = s1.json.results.map((r) => r.result);
  check('batch results: verified, rejected_signature, rejected_pin, expired, locked, rejected_signature, invalid',
    s1.status === 200 && JSON.stringify(res) === JSON.stringify(['verified', 'rejected_signature', 'rejected_pin', 'expired', 'locked', 'rejected_signature', 'invalid']), JSON.stringify(res));
  const o1row = raw.prepare('SELECT * FROM parcels WHERE id = ?').get(o1.id);
  check('verified offline confirmation delivered the parcel (pin_used_at, delivered_at, commission accrued)', o1row.status === 'delivered' && !!o1row.pin_used_at
    && !!raw.prepare("SELECT 1 FROM commission_accruals WHERE source_type = 'parcel' AND source_id = ?").get(o1.id));
  check('offline attempts logged with source offline_sync', events('parcel', o1.id).some((e) => e.result === 'verified' && e.source === 'offline_sync')
    && events('parcel', o3.id).some((e) => e.result === 'wrong_pin' && e.source === 'offline_sync'));
  check('offline wrong PIN counts an attempt', raw.prepare('SELECT delivery_pin_attempts a FROM parcels WHERE id = ?').get(o3.id).a === 1);
  const s2 = await sync([good, ev(o1.id, 'parcel', o1.delivery_pin)]);
  check('replayed event_id → duplicate; new event on a delivered order → duplicate', s2.json.results.every((r) => r.result === 'duplicate'), JSON.stringify(s2.json.results));
  const p1363 = ev(o2.id, 'parcel', o2.delivery_pin, key, 'ieee-p1363');
  const s3 = await sync([p1363]);
  check('IEEE-P1363 (raw r||s, iOS CryptoKit) signature also verifies', s3.json.results[0].result === 'verified', JSON.stringify(s3.json.results));
  const o6 = await newParcel();
  const s4 = await sync([ev(o6.id, 'parcel', o6.delivery_pin)], drv2.token);
  check('a driver without that device key → rejected_signature', s4.json.results[0].result === 'rejected_signature');
  await req('POST', '/devices/keys', { device_id: 'drv-phone-1', public_key_spki_b64: key.spki }, drv2.token);
  const s5 = await sync([ev(o6.id, 'parcel', o6.delivery_pin)], drv2.token);
  check('valid signature but NOT the assigned driver → invalid', s5.json.results[0].result === 'invalid');
  const key2 = deviceKey();
  await req('POST', '/devices/keys', { device_id: 'drv-phone-1', public_key_spki_b64: key2.spki }, drv.token);
  check('one active key per user+device (rotation revokes the old one)', raw.prepare("SELECT COUNT(*) c FROM device_keys WHERE user_id = ? AND device_id = 'drv-phone-1' AND status = 'active'").get(drv.user.id).c === 1);
  const s6 = await sync([ev(o6.id, 'parcel', o6.delivery_pin, key)]);
  check('after rotation the old key is rejected', s6.json.results[0].result === 'rejected_signature');
  const s7 = await sync([ev(o6.id, 'parcel', o6.delivery_pin, key2)]);
  check('new key verifies', s7.json.results[0].result === 'verified');
  const tooMany = await sync(Array.from({ length: 51 }, () => ({})));
  check('more than 50 events → 400', tooMany.status === 400);
  raw.close();
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
