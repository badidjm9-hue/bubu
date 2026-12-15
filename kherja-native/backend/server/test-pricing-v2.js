// Contracts v2 §4 — pricing fields, goods categories, regional (wilaya) overrides, min fare + service fee.
// Existing behaviour must be unchanged with the defaults (90 food / 60 parcel per km, base + per_km for rides).
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v2.db node test-pricing-v2.js
'use strict';
const { makeChecker, req, phone, login, adminLogin, makeDriver, makeStaff, rawDb } = require('./test-v2-util');
const { check, done } = makeChecker('PRICING V2 TESTS');
const r2 = (n) => Math.round(n * 100) / 100;

(async () => {
  const admin = await adminLogin();
  const rider = await login(phone());
  const raw = rawDb();
  const P = { address_text: 'Hay Hydra', latitude: 36.745, longitude: 3.05 }, D = { address_text: 'Grande Poste', latitude: 36.771, longitude: 3.059 };
  const est = async (extra, vt) => (await req('POST', '/rides/estimate', { pickup: { ...P, ...(extra && extra.pickup) }, dropoff: D, vehicle_type: vt || 'car', ...(extra && extra.body) }, rider.token)).json.estimates[0];

  // ---- defaults + unchanged behaviour
  const cfg = (await req('GET', '/admin/config', null, admin)).json;
  check('new config fields present with contract defaults', cfg.min_fare_car_dzd === 250 && cfg.min_fare_motorcycle_dzd === 150 && cfg.service_fee_dzd === 0
    && cfg.grocery_per_km_dzd === 90 && cfg.shopping_per_km_dzd === 60 && cfg.delivery_pin_ttl_hours === 72 && cfg.delivery_pin_max_attempts === 5, JSON.stringify(cfg));
  check('existing defaults kept: food 90/km, parcel 60/km', cfg.food_delivery_per_km_dzd === 90 && cfg.parcel_per_km_dzd === 60);
  const e0 = await est();
  const km = e0.distance_km;
  check('car estimate unchanged = base 250 + 100.75·km (wallet V3 rate)', e0.fare_dzd === r2(250 + 100.75 * km) && e0.pricing_wilaya === null, e0.fare_dzd + ' km=' + km);
  const m0 = await est(null, 'motorcycle');
  check('motorcycle estimate = 150 + 85.75·km (wallet V3 rate)', m0.fare_dzd === r2(150 + 85.75 * km));
  const pe = (await req('POST', '/parcels/estimate', { pickup: P, dropoff: D }, rider.token)).json;
  check('parcel estimate unchanged = 60·km', pe.price_dzd === r2(60 * pe.distance_km));
  const rest = (await req('GET', '/restaurants', null, rider.token)).json.data[0];
  const fe = (await req('POST', '/food-orders/estimate', { restaurant_id: rest.id, delivery_latitude: D.latitude, delivery_longitude: D.longitude }, rider.token)).json;
  check('food delivery estimate unchanged = 0 + 90·km', fe.per_km_dzd === 90 && fe.delivery_fee_dzd === r2(90 * fe.distance_km));

  // ---- min fare + service fee
  const staffCfg = await makeStaff(admin, ['config.view', 'config.edit']);
  const denied = await req('PATCH', '/admin/config', { min_fare_car_dzd: 1000 }, staffCfg);
  check('min fare change without pricing.edit → 403', denied.status === 403);
  const up = await req('PATCH', '/admin/config', { min_fare_car_dzd: 1000, service_fee_dzd: 50 }, admin);
  check('PATCH min_fare_car_dzd + service_fee_dzd (pricing.edit)', up.status === 200 && up.json.min_fare_car_dzd === 1000 && up.json.service_fee_dzd === 50);
  const e1 = await est();
  check('fare = max(min_fare, base + per_km·km) + service_fee', e1.fare_dzd === r2(Math.max(1000, 250 + 100.75 * km) + 50), String(e1.fare_dzd));
  const m1 = await est(null, 'motorcycle');
  check('motorcycle uses its own min fare (150) + service fee', m1.fare_dzd === r2(Math.max(150, 150 + 85.75 * km) + 50));
  const hist = (await req('GET', '/admin/pricing/history', null, admin)).json.pricing;
  check('pricing_history records min_fare_car_dzd and service_fee_dzd', hist.some((h) => h.field === 'min_fare_car_dzd' && h.old_value === '250' && h.new_value === '1000') && hist.some((h) => h.field === 'service_fee_dzd'));
  await req('PATCH', '/admin/config', { min_fare_car_dzd: 250, service_fee_dzd: 0 }, admin);
  check('restored → estimate back to base + per_km', (await est()).fare_dzd === e0.fare_dzd);
  for (const [f, v] of [['delivery_pin_ttl_hours', 0], ['delivery_pin_max_attempts', 2.5], ['grocery_per_km_dzd', -1], ['service_fee_dzd', 'abc']]) {
    const r = await req('PATCH', '/admin/config', { [f]: v }, admin);
    check('validation: ' + f + '=' + v + ' → 400', r.status === 400, 'HTTP ' + r.status);
  }

  // ---- goods categories
  const goods = async (category) => (await req('POST', '/goods-deliveries', { category, pickup: P, dropoff: D, description: 'x' }, rider.token)).json;
  const g = {};
  for (const c of ['food', 'grocery', 'shopping', 'parcel', 'documents', 'clothes']) g[c] = await goods(c);
  const gkm = pe.distance_km;
  check('food → food rate (90/km)', g.food.fare_dzd === r2(90 * gkm), g.food.fare_dzd);
  check('grocery → grocery rate (90/km)', g.grocery.fare_dzd === r2(90 * gkm) && g.grocery.category === 'grocery');
  check('shopping → shopping rate (60/km)', g.shopping.fare_dzd === r2(60 * gkm) && g.shopping.category === 'shopping');
  check('parcel / documents / clothes → parcel rate (60/km)', ['parcel', 'documents', 'clothes'].every((c) => g[c].fare_dzd === r2(60 * gkm) && g[c].category === c));
  await req('PATCH', '/admin/config', { grocery_per_km_dzd: 100, shopping_per_km_dzd: 70 }, admin);
  const g2 = await goods('grocery'), s2 = await goods('shopping');
  check('grocery/shopping follow their own admin rates', g2.fare_dzd === r2(100 * gkm) && s2.fare_dzd === r2(70 * gkm));
  await req('PATCH', '/admin/config', { grocery_per_km_dzd: 90, shopping_per_km_dzd: 60 }, admin);
  const badCat = await req('POST', '/goods-deliveries', { category: 'weapons', pickup: P, dropoff: D }, rider.token);
  check('unknown category → 400', badCat.status === 400);
  const filtered = await req('GET', '/goods-deliveries?category=grocery', null, rider.token);
  check('list filter by new category', filtered.status === 200 && filtered.json.data.length === 2 && filtered.json.data.every((x) => x.category === 'grocery'));
  const legacyCol = raw.prepare('SELECT category, category_ext FROM goods_deliveries WHERE id = ?').get(g.grocery.id);
  check('storage: legacy CHECK column keeps a legal value, category_ext holds the real category', legacyCol.category === 'parcel' && legacyCol.category_ext === 'grocery');

  // ---- regional overrides
  const cfgView = await makeStaff(admin, ['config.view']);
  const putDenied = await req('PUT', '/admin/pricing/regions/Oran', { per_km_car_dzd: 200 }, cfgView);
  check('PUT region without pricing.edit → 403', putDenied.status === 403);
  const put = await req('PUT', '/admin/pricing/regions/Oran', { per_km_car_dzd: 200, parcel_per_km_dzd: 70 }, admin);
  check('PUT /admin/pricing/regions/Oran → overrides stored (wilaya normalised)', put.status === 200 && put.json.wilaya === 'oran' && put.json.overrides.per_km_car_dzd === 200 && put.json.overrides.parcel_per_km_dzd === 70);
  const getR = await req('GET', '/admin/pricing/regions/ORAN', null, cfgView);
  const listR = await req('GET', '/admin/pricing/regions', null, cfgView);
  check('GET region / list with config.view', getR.status === 200 && getR.json.overrides.per_km_car_dzd === 200 && listR.json.data.some((x) => x.wilaya === 'oran'));
  for (const [name, body] of [['unknown field', { commission_rate: 0.5 }], ['negative', { per_km_car_dzd: -5 }], ['string', { per_km_car_dzd: '200' }], ['empty', {}]]) {
    const r = await req('PUT', '/admin/pricing/regions/Oran', body, admin);
    check('PUT region validation (' + name + ') → 400', r.status === 400, 'HTTP ' + r.status);
  }
  const eO = await est({ pickup: { wilaya: 'Oran' } });
  check('estimate with pickup.wilaya=Oran uses the regional per-km', eO.fare_dzd === r2(250 + 200 * km) && eO.pricing_wilaya === 'oran', JSON.stringify(eO));
  const eO2 = await est({ body: { pickup_wilaya: 'ORAN' } });
  check('top-level pickup_wilaya works, case-insensitive', eO2.fare_dzd === eO.fare_dzd);
  check('other wilaya / unknown wilaya → national price', (await est({ pickup: { wilaya: 'Alger' } })).fare_dzd === e0.fare_dzd);
  const peO = (await req('POST', '/parcels/estimate', { pickup: { ...P, wilaya: 'Oran' }, dropoff: D }, rider.token)).json;
  check('parcel estimate uses regional parcel_per_km_dzd', peO.price_dzd === r2(70 * peO.distance_km));
  // Negotiation bounds follow the ride's pickup wilaya: 3x national is too high nationally but fine in Oran.
  const fare = Math.round(3 * e0.fare_dzd + 10);
  const natl = await req('POST', '/rides', { pickup: P, dropoff: D, vehicle_type: 'car', payment_method: 'cash', proposed_fare: fare }, rider.token);
  const oran = await req('POST', '/rides', { pickup: { ...P, wilaya: 'Oran' }, dropoff: D, vehicle_type: 'car', payment_method: 'cash', proposed_fare: fare }, rider.token);
  check('fare bounds: ' + fare + ' DZD refused nationally (400), accepted in Oran (201)', natl.status === 400 && oran.status === 201, natl.status + '/' + oran.status);
  const drv = await makeDriver(admin);
  const off = await req('POST', '/rides/' + oran.json.id + '/driver-offers', { fare_dzd: fare }, drv.token);
  check('driver offer bounds use the ride\'s stored wilaya', off.status === 201, 'HTTP ' + off.status);
  const nul = await req('PUT', '/admin/pricing/regions/Oran', { parcel_per_km_dzd: null }, admin);
  check('null removes one override', nul.status === 200 && !('parcel_per_km_dzd' in nul.json.overrides) && nul.json.overrides.per_km_car_dzd === 200);
  const histR = (await req('GET', '/admin/pricing/history', null, admin)).json.pricing;
  check('pricing_history keeps regional changes (region:oran:<field>)', histR.some((h) => h.field === 'region:oran:per_km_car_dzd' && h.new_value === '200') && histR.some((h) => h.field === 'region:oran:parcel_per_km_dzd' && h.new_value === null));
  const delDenied = await req('DELETE', '/admin/pricing/regions/Oran', null, cfgView);
  const del = await req('DELETE', '/admin/pricing/regions/Oran', null, admin);
  check('DELETE region: 403 without pricing.edit; 200 with it, removes all overrides', delDenied.status === 403 && del.status === 200 && del.json.removed === 1 && Object.keys(del.json.overrides).length === 0);
  check('after DELETE, Oran estimate = national', (await est({ pickup: { wilaya: 'Oran' } })).fare_dzd === e0.fare_dzd);
  check('regional changes audited', !!raw.prepare("SELECT 1 FROM audit_log WHERE action = 'pricing_region_updated'").get() && !!raw.prepare("SELECT 1 FROM audit_log WHERE action = 'pricing_region_deleted'").get());
  raw.close();
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
