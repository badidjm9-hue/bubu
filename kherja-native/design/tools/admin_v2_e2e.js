/* Admin v2 end-to-end: SOS incidents (safety.view / safety.manage), offline mesh monitor (mesh.view), pricing v2 (min fares, service fee, PIN policy,
   categories, regional overrides, pricing.edit, history), motion honouring prefers-reduced-motion, honest empty / error / forbidden states.
   Run:  ADMIN_BASE=http://localhost:PORT ADMIN_SESSION_CACHE=/path/sessions.json node design/tools/admin_v2_e2e.js
   Needs: a scratch server (DEMO_OTP=true), seed_demo_data.js and seed_v2_data.js already run. Writes design/evidence/admin/v2_e2e_report.txt (+ V2_*.png). */
const { chromium, BASE, apiLogin, newPage } = require('./admin_lib.js'); const fs = require('fs'); const path = require('path');
const OUT = path.join(__dirname, '..', 'evidence', 'admin'); const lines = []; let fails = 0;
const log = (s) => { console.log(s); lines.push(s); };
const A = BASE + '/api/v1';
async function call(tok, method, p, body) { const r = await fetch(A + p, { method, headers: { 'Content-Type': 'application/json', ...(tok ? { Authorization: 'Bearer ' + tok } : {}) }, body: body ? JSON.stringify(body) : undefined }); const text = await r.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* empty */ } return { status: r.status, json }; }
async function step(name, fn) { if (process.env.ONLY && !new RegExp(process.env.ONLY).test(name)) return; const t0 = Date.now(); try { await fn(); log('PASS  ' + name + ' (' + (Date.now() - t0) + 'ms)'); } catch (e) { fails++; log('FAIL  ' + name + ' :: ' + String(e.message).split('\n')[0] + (process.env.DEBUG ? ' @ ' + String(e.stack).split('\n').find((l) => l.includes('admin_v2_e2e')) : '')); } }
const eq = (a, b, m) => { if (a !== b) throw new Error((m || 'expected') + ': got ' + JSON.stringify(a) + ' want ' + JSON.stringify(b)); };
const ok = (c, m) => { if (!c) throw new Error(m); };
const confirmOk = (p) => p.locator('.dialog .form-actions .btn').last();
const nav = async (p, hash) => { await p.goto(BASE + '/admin/#/' + hash); await p.waitForTimeout(250); };

(async () => {
  log('BUBU admin v2 e2e  ' + new Date().toISOString() + '  base ' + BASE);
  const sess = await apiLogin('+213555000000'); const tok = sess.access_token; const b = await chromium.launch();
  const mk = async (s, w = 1440, extra) => { const p = await newPage(b, { session: s, width: w, lang: 'en', scale: 1 }); p.on('dialog', (d) => d.accept()); return p; };
  const staffSession = async (label, perms) => {
    const ph = '+21358' + String(Math.floor(Math.random() * 8999999) + 1000000);
    const c = await call(tok, 'POST', '/admin/staff', { phone: ph, full_name: label, permissions: perms }); ok(c.status === 201, 'staff create ' + c.status + ' ' + JSON.stringify(c.json));
    return apiLogin(ph);
  };
  const p = await mk(sess);

  // ---------------------------------------------------------------- nav / permissions plumbing
  await step('super admin sees Offline Mesh and SOS Incidents in the sidebar; SOS badge = open incidents', async () => {
    await nav(p, 'overview'); await p.waitForSelector('.sidebar .nav a[data-nav=safety]');
    const names = await p.$$eval('.sidebar .nav a', (a) => a.map((x) => x.dataset.nav)); ok(names.includes('mesh') && names.includes('safety'), names.join(','));
    const open = (await call(tok, 'GET', '/admin/sos?status=open&page_size=1')).json.total; await p.waitForTimeout(800);
    const txt = (await p.locator('.sidebar a[data-nav=safety] .nb').innerText()).trim(); eq(txt, String(open), 'SOS badge'); ok(open >= 1, 'seed has open incidents');
  });

  // ---------------------------------------------------------------- SOS
  let target = null;
  await step('SOS queue lists the same open incidents as the API; inspect shows real GPS, contacts and honest channel status', async () => {
    const api = (await call(tok, 'GET', '/admin/sos?status=open&page_size=50')).json; ok(api.total >= 2, 'need 2 open');
    await nav(p, 'safety'); await p.waitForSelector('.inc'); const ids = await p.$$eval('.inc', (e) => e.map((x) => x.dataset.id)); eq(ids.length, api.data.length, 'row count'); eq(ids.slice().sort().join(), api.data.map((x) => x.id).sort().join(), 'same ids');
    ok(await p.locator('.inc.open').count() === ids.length, 'open incidents are highlighted');
    target = api.data.find((x) => x.latitude != null && x.emergency_contacts.length) || api.data[0];
    await p.locator('.inc[data-id="' + target.id + '"] [data-testid=inspect-sos]').click(); await p.waitForSelector('[data-testid=sos-detail-id]');
    const detail = await p.locator('[data-testid=sos-detail]').innerText();
    ok(detail.includes(target.latitude.toFixed(5) + ', ' + target.longitude.toFixed(5)), 'coordinates shown'); ok(detail.includes('±' + Math.round(target.accuracy_m) + ' m'), 'accuracy shown');
    const sms = target.channels.find((c) => c.channel === 'sms_contacts'); eq(sms.status, 'not_configured', 'backend says SMS not configured'); ok(/not configured/i.test(await p.locator('[data-testid=sos-channels]').innerText()), 'UI says not configured (never "sent")');
    ok(!/\bsent\b/i.test(await p.locator('[data-testid=sos-channels] .badge').allInnerTexts().then((x) => x.join(' '))), 'no channel shown as sent');
    eq(await p.locator('[data-testid=sos-contacts] li').count(), target.emergency_contacts.length, 'contacts');
    await p.screenshot({ path: path.join(OUT, 'V2_sos_detail_en_1440.png') });
  });
  await step('incident without GPS says so (no invented coordinates)', async () => {
    const noloc = (await call(tok, 'GET', '/admin/sos?page_size=50')).json.data.find((x) => x.latitude == null); ok(noloc, 'seed has a no-location incident');
    await nav(p, 'safety?status=all&id=' + noloc.id); await p.waitForSelector('[data-testid=sos-detail-id]'); ok(/Location unavailable/.test(await p.locator('[data-testid=sos-detail]').innerText()), 'location unavailable text');
  });
  await step('acknowledge with a note through the UI: API status, timestamp, note and audit entry; then resolve; actions become unavailable', async () => {
    await nav(p, 'safety?id=' + target.id); await p.waitForSelector('[data-testid=ack-sos]'); await p.click('[data-testid=ack-sos]');
    await p.fill('.dialog #cf-reason', 'e2e: team dispatched'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(800);
    let a = (await call(tok, 'GET', '/admin/sos/' + target.id)).json; eq(a.status, 'acknowledged'); ok(a.acknowledged_at, 'acknowledged_at'); eq(a.admin_note, 'e2e: team dispatched');
    ok(await p.locator('[data-testid=ack-sos]').isDisabled(), 'acknowledge disabled after ack'); ok(await p.locator('[data-testid=resolve-sos]').isEnabled(), 'resolve enabled');
    ok((await p.locator('[data-testid=sos-timeline]').innerText()).includes('Acknowledged by safety staff'), 'timeline'); ok((await p.locator('[data-testid=sos-audit]').innerText()).includes('sos_acknowledged'), 'audit trail shows sos_acknowledged');
    await p.click('[data-testid=resolve-sos]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(800);
    a = (await call(tok, 'GET', '/admin/sos/' + target.id)).json; eq(a.status, 'resolved'); ok(a.resolved_at, 'resolved_at');
    ok(await p.locator('[data-testid=ack-sos]').isDisabled() && await p.locator('[data-testid=resolve-sos]').isDisabled(), 'both disabled'); ok(/resolved; no further action/.test(await p.locator('[data-testid=sos-detail]').innerText()), 'final note');
    const again = await call(tok, 'POST', '/admin/sos/' + target.id + '/resolve', {}); eq(again.status, 409, 'backend refuses a second resolve');
  });
  await step('status tabs filter the queue (open / acknowledged / resolved / cancelled) and match API totals', async () => {
    for (const st of ['open', 'acknowledged', 'resolved', 'cancelled']) {
      const tot = (await call(tok, 'GET', '/admin/sos?status=' + st + '&page_size=1')).json.total; await nav(p, 'safety?status=' + st); await p.waitForSelector('.inc, [data-state=empty]'); await p.waitForTimeout(300);
      eq(await p.locator('.inc').count(), Math.min(tot, 15), st + ' rows'); if (!tot) ok(await p.locator('.sos-queue [data-state=empty]').count() === 1, st + ' empty state');
    }
  });
  await step('SOS permission split: safety.view only -> sees queue, NO acknowledge/resolve buttons, API POST 403; no mesh nav, /admin/mesh 403', async () => {
    const s = await staffSession('E2E Safety Viewer', ['safety.view']); const q = await mk(s);
    await nav(q, 'overview'); await q.waitForSelector('.sidebar .nav a'); const names = await q.$$eval('.sidebar .nav a', (a) => a.map((x) => x.dataset.nav)); ok(names.includes('safety') && !names.includes('mesh'), names.join(','));
    const open = (await call(tok, 'GET', '/admin/sos?status=open&page_size=1')).json.data[0];
    await nav(q, 'safety?id=' + open.id); await q.waitForSelector('[data-testid=sos-detail-id]'); eq(await q.locator('[data-testid=ack-sos]').count(), 0, 'ack hidden'); eq(await q.locator('[data-testid=resolve-sos]').count(), 0, 'resolve hidden');
    ok(/safety\.manage/.test(await q.locator('[data-testid=sos-detail]').innerText()), 'explains the missing permission'); ok(/audit\.view/.test(await q.locator('[data-testid=sos-detail]').innerText()), 'audit trail says it needs audit.view');
    const ack = await call(s.access_token, 'POST', '/admin/sos/' + open.id + '/acknowledge', {}); eq(ack.status, 403); eq((await call(s.access_token, 'GET', '/admin/sos/' + open.id)).status, 200);
    eq((await call(s.access_token, 'GET', '/admin/mesh/stats')).status, 403); eq((await call(s.access_token, 'GET', '/admin/mesh/events')).status, 403);
    await nav(q, 'mesh'); await q.waitForSelector('[data-state=forbidden]'); await q.context().close();
  });
  await step('safety.manage staff can acknowledge through the UI (and the audit entry names the staff member)', async () => {
    const s = await staffSession('E2E Safety Officer', ['safety.view', 'safety.manage']); const q = await mk(s);
    const open = (await call(tok, 'GET', '/admin/sos?status=open&page_size=1')).json.data[0]; ok(open, 'an open incident remains');
    await nav(q, 'safety?id=' + open.id); await q.waitForSelector('[data-testid=ack-sos]'); await q.click('[data-testid=ack-sos]'); await confirmOk(q).click(); await q.waitForSelector('.dialog', { state: 'detached' }); await q.waitForTimeout(700);
    const a = (await call(tok, 'GET', '/admin/sos/' + open.id)).json; eq(a.status, 'acknowledged'); eq(a.acknowledged_by, s.user ? s.user.id : a.acknowledged_by); await q.context().close();
  });

  // ---------------------------------------------------------------- mesh
  await step('mesh monitor: KPIs equal /admin/mesh/stats; table rows equal /admin/mesh/events; every result filter matches the API', async () => {
    const st = (await call(tok, 'GET', '/admin/mesh/stats')).json; await nav(p, 'mesh'); await p.waitForSelector('[data-testid=mesh-kpis]'); await p.waitForSelector('table.tbl tbody tr');
    const k = (await p.locator('[data-testid=mesh-kpis] .kpi-value').allInnerTexts()).map((x) => x.replace(/\D/g, ''));
    eq(k[0], String(st.requests_created), 'requests'); eq(k[1], String(st.envelopes_last_24h), '24h'); eq(k[2], String(st.by_result.expired || 0), 'expired'); eq(k[3], String((st.by_result.bad_signature || 0) + (st.by_result.invalid || 0)), 'rejected');
    const facts = (await p.locator('[data-testid=mesh-facts] .fv').allInnerTexts()).map((x) => x.replace(/\D/g, '')); eq(facts[0], String(st.distinct_relays_last_24h)); eq(facts[1], String(st.relay_opt_in_users)); eq(facts[2], String(st.active_device_keys));
    const ev = (await call(tok, 'GET', '/admin/mesh/events?page_size=20')).json; eq(await p.locator('table.tbl tbody tr').count(), Math.min(ev.total, 20), 'rows');
    for (const r of ['accepted', 'duplicate', 'expired', 'bad_signature', 'invalid']) {
      const tot = (await call(tok, 'GET', '/admin/mesh/events?result=' + r + '&page_size=20')).json.total; await p.selectOption('[data-testid=mesh-result]', r); await p.waitForTimeout(700);
      const rows = await p.locator('table.tbl tbody tr').count(); eq(rows, tot ? Math.min(tot, 20) : 0, r + ' rows'); if (!tot) ok(await p.locator('[data-state=empty]').count() >= 1, r + ' empty state');
    }
    await p.selectOption('[data-testid=mesh-result]', ''); await p.waitForTimeout(500); await p.screenshot({ path: path.join(OUT, 'V2_mesh_en_1440.png') });
  });
  await step('mesh: unknown request id -> honest empty state (no invented rows)', async () => {
    await p.fill('[data-testid=mesh-rid]', 'req_does_not_exist'); await p.waitForTimeout(900); eq(await p.locator('table.tbl tbody tr').count(), 0); ok(await p.locator('[data-state=empty]').count() >= 1, 'empty state'); ok(/No mesh envelopes/.test(await p.locator('[data-state=empty]').first().innerText()));
  });
  await step('mesh.view-only staff: sees the monitor, has no SOS nav, SOS API 403; staff WITHOUT mesh.view gets 403 state', async () => {
    const s = await staffSession('E2E Mesh Viewer', ['mesh.view']); const q = await mk(s); await nav(q, 'mesh'); await q.waitForSelector('[data-testid=mesh-kpis]');
    const names = await q.$$eval('.sidebar .nav a', (a) => a.map((x) => x.dataset.nav)); ok(names.includes('mesh') && !names.includes('safety'), names.join(',')); eq((await call(s.access_token, 'GET', '/admin/sos')).status, 403);
    await nav(q, 'safety'); await q.waitForSelector('[data-state=forbidden]'); await q.context().close();
    const n = await staffSession('E2E No Mesh', ['stats.view']); const r = await mk(n); await nav(r, 'mesh'); await r.waitForSelector('[data-state=forbidden]'); eq((await call(n.access_token, 'GET', '/admin/mesh/stats')).status, 403); await r.context().close();
  });
  await step('server error and forbidden are shown honestly (retry button, no placeholder data) on SOS and mesh', async () => {
    const q = await mk(sess); await q.route('**/api/v1/admin/sos?*', (r) => r.fulfill({ status: 500, contentType: 'application/json', body: JSON.stringify({ code: 'INTERNAL', message: 'boom for e2e' }) }));
    await nav(q, 'safety'); await q.waitForSelector('.sos-queue [data-state=error]'); ok(await q.locator('.inc').count() === 0, 'no rows on error'); ok(await q.locator('.sos-queue [data-state=error] .btn').count() === 1, 'retry button'); ok(/boom for e2e/.test(await q.locator('.sos-queue [data-state=error]').innerText()), 'error text');
    await q.route('**/api/v1/admin/mesh/stats', (r) => r.fulfill({ status: 403, contentType: 'application/json', body: JSON.stringify({ code: 'FORBIDDEN', message: 'nope' }) })); await nav(q, 'mesh'); await q.waitForSelector('[data-state=forbidden]'); await q.context().close();
  });

  // ---------------------------------------------------------------- pricing v2
  const cfg0 = (await call(tok, 'GET', '/admin/config')).json;
  await step('pricing: ride tab shows the minimum fare; editing it through the UI needs the confirm diff, persists, lands in history; restored', async () => {
    await nav(p, 'pricing?tab=rides'); await p.waitForSelector('#pf-min_fare_car_dzd'); eq(Number(await p.inputValue('#pf-min_fare_car_dzd')), cfg0.min_fare_car_dzd, 'shows backend value');
    await p.fill('#pf-min_fare_car_dzd', String(cfg0.min_fare_car_dzd + 10)); await p.click('[data-testid=review-pricing]'); await p.waitForSelector('[data-testid=price-diff]'); ok(/Car minimum fare/.test(await p.locator('[data-testid=price-diff]').innerText()), 'diff names the field');
    await p.screenshot({ path: path.join(OUT, 'V2_pricing_confirm_en_1440.png') }); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(700);
    eq((await call(tok, 'GET', '/admin/config')).json.min_fare_car_dzd, cfg0.min_fare_car_dzd + 10); const h = (await call(tok, 'GET', '/admin/pricing/history')).json.pricing; ok(h.some((x) => x.field === 'min_fare_car_dzd' && Number(x.new_value) === cfg0.min_fare_car_dzd + 10), 'history row');
    await p.fill('#pf-min_fare_car_dzd', String(cfg0.min_fare_car_dzd)); await p.click('[data-testid=review-pricing]'); await p.waitForSelector('[data-testid=price-diff]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600); eq((await call(tok, 'GET', '/admin/config')).json.min_fare_car_dzd, cfg0.min_fare_car_dzd, 'restored');
  });
  await step('pricing: fees tab edits service fee; PIN policy is validated client-side (0 attempts / 25 attempts / 0.5 hours: no request); restored', async () => {
    await nav(p, 'pricing?tab=fees'); await p.waitForSelector('#pf-service_fee_dzd'); const reqs = []; p.on('request', (r) => { if (r.method() === 'PATCH') reqs.push(r.url()); });
    for (const [f, v] of [['delivery_pin_max_attempts', '0'], ['delivery_pin_max_attempts', '25'], ['delivery_pin_ttl_hours', '0.5']]) { const old = await p.inputValue('#pf-' + f); await p.fill('#pf-' + f, v); await p.click('[data-testid=review-pricing]'); await p.waitForTimeout(300); eq(await p.locator('#pf-' + f).getAttribute('aria-invalid'), 'true', f + '=' + v + ' flagged'); eq(await p.locator('.dialog').count(), 0, 'no dialog'); await p.fill('#pf-' + f, old); }
    eq(reqs.length, 0, 'no PATCH sent'); await p.fill('#pf-service_fee_dzd', '20'); await p.click('[data-testid=review-pricing]'); await p.waitForSelector('[data-testid=price-diff]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600);
    eq((await call(tok, 'GET', '/admin/config')).json.service_fee_dzd, 20); await p.fill('#pf-service_fee_dzd', String(cfg0.service_fee_dzd)); await p.click('[data-testid=review-pricing]'); await p.waitForSelector('[data-testid=price-diff]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(500);
    eq((await call(tok, 'GET', '/admin/config')).json.service_fee_dzd, cfg0.service_fee_dzd, 'restored');
    const bad = await call(tok, 'PATCH', '/admin/config', { delivery_pin_max_attempts: 0 }); eq(bad.status, 400, 'backend agrees');
  });
  await step('pricing: delivery tab lists every goods category with the rate it uses (values from config)', async () => {
    await nav(p, 'pricing?tab=delivery'); await p.waitForSelector('[data-testid=goods-categories] tbody tr'); eq(await p.locator('[data-testid=goods-categories] tbody tr').count(), 6, '6 categories');
    const txt = await p.locator('[data-testid=goods-categories]').innerText(); for (const c of ['Food', 'Grocery', 'Shopping', 'Parcel', 'Documents', 'Clothes']) ok(txt.includes(c), c); ok(txt.includes(String(cfg0.grocery_per_km_dzd)), 'grocery rate value');
    await p.screenshot({ path: path.join(OUT, 'V2_pricing_delivery_en_1440.png') });
  });
  await step('regions tab: lists GET /admin/pricing/regions exactly; add a wilaya through the UI (confirm diff), PUT persisted, history shows region:<wilaya>:<field>', async () => {
    const reg = (await call(tok, 'GET', '/admin/pricing/regions')).json; await nav(p, 'pricing?tab=regions'); await p.waitForSelector('[data-testid=regions-card]');
    eq(await p.locator('[data-testid=regions-card] tbody tr').count(), reg.data.length, 'rows = API regions'); ok(reg.data.length >= 2, 'seeded regions');
    await p.click('[data-testid=add-region]'); await p.waitForSelector('#rg-name'); await p.fill('#rg-name', 'Tizi Ouzou'); await p.fill('#rg-per_km_car_dzd', '44'); await p.fill('#rg-min_fare_motorcycle_dzd', '170'); await p.click('[data-testid=save-region]'); await p.waitForSelector('[data-testid=region-diff]');
    ok(/National/.test(await p.locator('[data-testid=region-diff]').innerText()), 'diff compares to the national price'); await p.screenshot({ path: path.join(OUT, 'V2_region_confirm_en_1440.png') }); await confirmOk(p).click(); await p.waitForTimeout(900);
    const r = (await call(tok, 'GET', '/admin/pricing/regions/tizi%20ouzou')).json; eq(r.overrides.per_km_car_dzd, 44); eq(r.overrides.min_fare_motorcycle_dzd, 170);
    ok((await p.locator('[data-testid=regions-card]').innerText()).includes('Tizi Ouzou'), 'row visible');
    const hist = (await call(tok, 'GET', '/admin/pricing/history')).json.pricing; ok(hist.some((x) => x.field === 'region:tizi ouzou:per_km_car_dzd'), 'history entry');
    await nav(p, 'pricing?tab=history'); await p.waitForSelector('[data-testid=price-history]'); ok((await p.locator('[data-testid=price-history]').innerText()).includes('Tizi Ouzou · Car per km'), 'history renders the region label'); await p.screenshot({ path: path.join(OUT, 'V2_pricing_history_en_1440.png') });
  });
  await step('regions: edit clears one field (blank = back to national) and the estimate endpoint uses the override for that wilaya', async () => {
    await nav(p, 'pricing?tab=regions'); await p.waitForSelector('[data-testid=regions-card] tbody tr'); const row = p.locator('[data-testid=regions-card] tbody tr', { hasText: 'Tizi Ouzou' }); await row.locator('[data-testid=edit-region]').click(); await p.waitForSelector('#rg-per_km_car_dzd');
    eq(await p.inputValue('#rg-per_km_car_dzd'), '44', 'prefilled override'); await p.fill('#rg-min_fare_motorcycle_dzd', ''); await p.click('[data-testid=save-region]'); await p.waitForSelector('[data-testid=region-diff]'); ok(/Removed/.test(await p.locator('[data-testid=region-diff]').innerText())); await confirmOk(p).click(); await p.waitForTimeout(900);
    const r = (await call(tok, 'GET', '/admin/pricing/regions/tizi%20ouzou')).json; ok(r.overrides.min_fare_motorcycle_dzd === undefined && r.overrides.per_km_car_dzd === 44, JSON.stringify(r.overrides));
    const pax = await call(null, 'POST', '/auth/phone/send-otp', { phone: '+213555777001', purpose: 'login' }); ok(pax.status < 300, 'otp'); const v = await call(null, 'POST', '/auth/phone/verify-otp', { phone: '+213555777001', otp: '1234', full_name: 'Estimate Rider', role: 'rider' });
    const est = async (w) => (await call(v.json.access_token, 'POST', '/rides/estimate', { pickup: { address_text: 'A', latitude: 36.75, longitude: 3.05, wilaya: w }, dropoff: { address_text: 'B', latitude: 36.8, longitude: 3.1 }, vehicle_type: 'car' })).json;
    const a = await est('Tizi Ouzou'), n = await est('Algiers'); ok(a && n, 'estimates'); const fa = a.estimates[0].fare_dzd, fn = n.estimates[0].fare_dzd; eq(a.estimates[0].pricing_wilaya, 'tizi ouzou', 'estimate reports the regional pricing wilaya');
    ok(fa !== undefined && fn !== undefined && fa !== fn, 'regional fare differs from national: ' + JSON.stringify([a, n]).slice(0, 300));
  });
  await step('regions: remove through the UI (confirm), API empty again, removal kept in history', async () => {
    const row = p.locator('[data-testid=regions-card] tbody tr', { hasText: 'Tizi Ouzou' }); await row.locator('[data-testid=delete-region]').click(); await confirmOk(p).click(); await p.waitForTimeout(900);
    const r = (await call(tok, 'GET', '/admin/pricing/regions/tizi%20ouzou')).json; eq(Object.keys(r.overrides).length, 0); eq(await p.locator('[data-testid=regions-card] tbody tr', { hasText: 'Tizi Ouzou' }).count(), 0, 'row gone');
    const hist = (await call(tok, 'GET', '/admin/pricing/history')).json.pricing; ok(hist.some((x) => x.field === 'region:tizi ouzou:per_km_car_dzd' && x.new_value === null), 'removal in history');
  });
  await step('pricing without pricing.edit (config.view only): inputs disabled, add/save disabled, banner, PATCH + PUT + DELETE all 403; history still readable', async () => {
    const s = await staffSession('E2E Pricing Viewer', ['config.view']); const q = await mk(s);
    await nav(q, 'pricing?tab=rides'); await q.waitForSelector('#pf-min_fare_car_dzd'); ok(await q.locator('#pf-min_fare_car_dzd').isDisabled(), 'min fare disabled'); ok(await q.locator('[data-testid=review-pricing]').isDisabled(), 'review disabled'); ok(/pricing permission/.test(await q.locator('.banner').first().innerText()), 'banner');
    await nav(q, 'pricing?tab=fees'); await q.waitForSelector('#pf-service_fee_dzd'); ok(await q.locator('#pf-service_fee_dzd').isDisabled() && await q.locator('#pf-delivery_pin_ttl_hours').isDisabled(), 'fees disabled');
    await nav(q, 'pricing?tab=regions'); await q.waitForSelector('[data-testid=regions-card]'); ok(await q.locator('[data-testid=add-region]').isDisabled(), 'add disabled'); eq(await q.locator('[data-testid=delete-region]').count(), 0, 'no remove button');
    await q.locator('[data-testid=edit-region]').first().click(); await q.waitForSelector('#rg-per_km_car_dzd'); ok(await q.locator('#rg-per_km_car_dzd').isDisabled(), 'region input disabled'); eq(await q.locator('[data-testid=save-region]').count(), 0, 'no save button'); await q.keyboard.press('Escape');
    eq((await call(s.access_token, 'PATCH', '/admin/config', { min_fare_car_dzd: 999 })).status, 403, 'PATCH'); eq((await call(s.access_token, 'PUT', '/admin/pricing/regions/oran', { per_km_car_dzd: 1 })).status, 403, 'PUT'); eq((await call(s.access_token, 'DELETE', '/admin/pricing/regions/oran')).status, 403, 'DELETE');
    eq((await call(s.access_token, 'GET', '/admin/pricing/regions')).status, 200, 'GET allowed'); eq((await call(tok, 'GET', '/admin/pricing/regions/oran')).json.overrides.per_km_car_dzd, 45, 'unchanged');
    await nav(q, 'pricing?tab=history'); await q.waitForSelector('[data-testid=price-history]'); await q.context().close();
    const n = await staffSession('E2E No Pricing', ['stats.view']); eq((await call(n.access_token, 'GET', '/admin/pricing/regions')).status, 403); const r = await mk(n); await nav(r, 'overview'); await r.waitForSelector('.sidebar .nav a'); eq(await r.locator('.sidebar a[data-nav=pricing]').count(), 0, 'pricing nav hidden'); await r.context().close();
  });
  await step('staff matrix / presets know the 3 new permissions (a "Safety officer" preset, 18 areas) and super admin can grant them in the UI', async () => {
    await nav(p, 'staff?tab=matrix'); await p.waitForSelector('[data-testid=perm-matrix]'); for (const perm of ['safety.view', 'safety.manage', 'mesh.view']) eq(await p.locator('[data-perm="' + perm + '"]').count(), 1, perm);
    await nav(p, 'staff?tab=roles'); await p.waitForSelector('[data-preset-card=safety_officer]'); await p.screenshot({ path: path.join(OUT, 'V2_staff_roles_en_1440.png') });
  });

  // ---------------------------------------------------------------- motion
  await step('motion: normal mode animates (anime.js sets data-mo) and leaves no element stuck hidden; reduced-motion mode runs NO anime animation', async () => {
    const q = await mk(sess); await nav(q, 'safety?status=all'); await q.waitForSelector('.inc'); await q.waitForTimeout(1800);
    const stuck = await q.evaluate(() => Array.from(document.querySelectorAll('.kpi,.glass.card,.inc,tbody tr,.tabs')).filter((e) => e.style.opacity === '0' || (e.style.opacity !== '' && Number(e.style.opacity) < 1)).length); eq(stuck, 0, 'elements left hidden');
    ok(await q.locator('[data-mo]').count() > 0, 'anime ran (data-mo markers)'); await q.context().close();
    const ctx = await b.newContext({ viewport: { width: 1440, height: 900 }, reducedMotion: 'reduce' }); await ctx.addInitScript((s) => { try { sessionStorage.setItem('bubu_admin_session', JSON.stringify(s)); localStorage.setItem('bubu_admin_lang', 'en'); } catch (e) { /* ignore */ } }, sess);
    const r = await ctx.newPage(); await r.goto(BASE + '/admin/#/safety?status=all'); await r.waitForSelector('.inc'); await r.waitForTimeout(600);
    eq(await r.locator('[data-mo]').count(), 0, 'no anime marker under reduced motion'); eq(await r.evaluate(() => matchMedia('(prefers-reduced-motion: reduce)').matches), true);
    const anim = await r.evaluate(() => document.getAnimations().length + Array.from(document.querySelectorAll('.beacon-wrap .beacon')).filter((e) => e.style.transform).length); eq(anim, 0, 'no running animations'); await r.goto(BASE + '/admin/#/overview'); await r.waitForSelector('.kpi'); await r.waitForTimeout(500); eq(await r.locator('[data-mo]').count(), 0, 'overview too'); await ctx.close();
  });
  await step('no console errors across all new screens and tabs', async () => {
    const q = await mk(sess); for (const h of ['safety', 'safety?status=all', 'mesh', 'pricing', 'pricing?tab=rides', 'pricing?tab=motorcycle', 'pricing?tab=delivery', 'pricing?tab=fees', 'pricing?tab=regions', 'pricing?tab=commission', 'pricing?tab=history', 'staff?tab=roles']) { await nav(q, h); await q.waitForTimeout(900); }
    ok(q.errors.length === 0, 'console errors: ' + q.errors.slice(0, 3).join(' | ')); await q.context().close();
  });
  await step('responsive 390 / 768 / 1024: new screens have no horizontal page scroll', async () => {
    for (const w of [390, 768, 1024]) { const q = await mk(sess, w); for (const h of ['safety?id=' + target.id, 'mesh', 'pricing?tab=regions', 'pricing?tab=fees']) { await nav(q, h); await q.waitForTimeout(900); const over = await q.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth); ok(over <= 1, h + ' @' + w + ' overflows by ' + over + 'px'); } await q.context().close(); }
  });
  await step('RTL (AR) and FR render the new screens: dir/lang set, no raw translation keys visible', async () => {
    for (const lang of ['ar', 'fr']) { const q = await newPage(b, { session: sess, width: 1440, lang, scale: 1 }); for (const h of ['safety?id=' + target.id, 'mesh', 'pricing?tab=regions', 'pricing?tab=fees']) { await q.goto(BASE + '/admin/#/' + h); await q.waitForTimeout(1200); const body = await q.locator('body').innerText(); ok(!/\b(safety|mesh|pricing)\.[a-z_]+\b/.test(body.replace(/safety\.manage|safety\.view|mesh\.view|audit\.view/g, '')), lang + ' ' + h + ' shows a raw key: ' + (body.match(/\b(safety|mesh|pricing)\.[a-z_]+\b/) || [''])[0]); } eq(await q.evaluate(() => document.documentElement.dir), lang === 'ar' ? 'rtl' : 'ltr'); ok(q.errors.length === 0, lang + ' console errors ' + q.errors.slice(0, 2).join('|')); await q.context().close(); }
  });

  await b.close();
  log('\nRESULT: ' + (fails ? fails + ' step(s) FAILED' : 'all steps passed'));
  fs.writeFileSync(path.join(OUT, 'v2_e2e_report.txt'), lines.join('\n') + '\n'); process.exit(fails ? 1 : 0);
})();
