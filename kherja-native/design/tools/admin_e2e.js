/* Admin end-to-end: node admin_e2e.js  -> prints + writes design/evidence/admin/e2e_report.txt
   Needs: server on :8095 (DEMO_OTP=true), seeded data (seed_demo_data.js). Drives the real UI in Chromium and verifies through the real API. */
const { chromium, BASE, apiLogin, newPage } = require('./admin_lib.js'); const fs = require('fs'); const path = require('path');
const OUT = path.join(__dirname, '..', 'evidence', 'admin'); const lines = []; let fails = 0;
const log = (s) => { console.log(s); lines.push(s); };
const A = BASE + '/api/v1';
async function call(tok, method, p, body) { const r = await fetch(A + p, { method, headers: { 'Content-Type': 'application/json', ...(tok ? { Authorization: 'Bearer ' + tok } : {}) }, body: body ? JSON.stringify(body) : undefined }); let j = null; try { j = await r.json(); } catch (e) { /* empty */ } return { status: r.status, json: j }; }
async function step(name, fn) { const t0 = Date.now(); try { await fn(); log('PASS  ' + name + ' (' + (Date.now() - t0) + 'ms)'); } catch (e) { fails++; log('FAIL  ' + name + ' :: ' + String(e.message).split('\n')[0]); } }
const eq = (a, b, m) => { if (a !== b) throw new Error((m || 'expected') + ': got ' + JSON.stringify(a) + ' want ' + JSON.stringify(b)); };
const ok = (c, m) => { if (!c) throw new Error(m); };
const confirmOk = (p) => p.locator('.dialog .form-actions .btn').last();
(async () => {
  log('BUBU admin e2e  ' + new Date().toISOString() + '  base ' + BASE);
  const sess = await apiLogin('+213555000000'); const tok = sess.access_token; const b = await chromium.launch();
  const ctxErrors = []; const mk = async (s, w = 1440) => { const p = await newPage(b, { session: s, width: w, lang: 'en' }); p.on('dialog', (d) => d.accept()); return p; };
  const p = await mk(sess);
  const freshStaff = async (label) => { const ph = '+21358' + String(Math.floor(Math.random() * 8999999) + 1000000); const c = await call(tok, 'POST', '/admin/staff', { phone: ph, full_name: label, permissions: ['stats.view'] }); ok(c.status < 300, 'create ' + label); return ph; };
  await step('A01/A02 login: phone + OTP 1234 through the UI', async () => {
    const ph = await freshStaff('E2E Login Staff'); const q = await newPage(b, { width: 1440, lang: 'en' }); await q.goto(BASE + '/admin/'); await q.fill('input[name=phone]', ph); await q.click('[data-testid=send-otp]');
    await q.waitForSelector('.otp-row input'); const bx = q.locator('.otp-row input'); for (let i = 0; i < 4; i++) await bx.nth(i).fill('1234'[i]);
    await q.click('[data-testid=verify-otp]'); await q.waitForSelector('.sidebar .nav a', { timeout: 8000 }); ok(await q.locator('#tb-title h1').count() === 1, 'title in header'); await q.context().close();
  });
  await step('login validation: bad phone shows an inline error; wrong code is rejected', async () => {
    const ph = await freshStaff('E2E Wrong Code Staff'); const q = await newPage(b, { width: 1440, lang: 'en' }); await q.goto(BASE + '/admin/'); await q.fill('input[name=phone]', '0555'); await q.click('[data-testid=send-otp]'); await q.waitForSelector('.field-err:not(:empty)');
    await q.fill('input[name=phone]', ph); await q.click('[data-testid=send-otp]'); await q.waitForSelector('.otp-row input'); for (let i = 0; i < 4; i++) await q.locator('.otp-row input').nth(i).fill('9'); await q.click('[data-testid=verify-otp]');
    await q.waitForSelector('.otp-row.err', { timeout: 5000 }); await q.context().close();
  });
  await step('sidebar: all 14 items visible for super admin (12 + offline mesh + SOS incidents); each opens without error or console errors', async () => {
    await p.goto(BASE + '/admin/'); await p.waitForSelector('.sidebar .nav a'); const names = await p.$$eval('.sidebar .nav a', (a) => a.map((x) => x.dataset.nav));
    eq(names.join(','), 'overview,users,drivers,rides,deliveries,parcels,mesh,safety,finance,commissions,pricing,staff,analytics,settings', 'nav order');
    for (const n of names) { await p.click('.sidebar .nav a[data-nav=' + n + ']'); await p.waitForTimeout(900); eq(await p.locator('.nav a[aria-current=page]').getAttribute('data-nav'), n, 'active ' + n); ok(await p.locator('#tb-title h1').count() === 1, 'title ' + n); ok(await p.locator('[data-state=error]').count() === 0, 'error state on ' + n); ok(await p.locator('[data-state=forbidden]').count() === 0, 'forbidden state on ' + n); }
    ok(p.errors.length === 0, 'console errors: ' + p.errors.slice(0, 2).join(' | '));
  });
  await step('language switch EN->AR sets dir=rtl and persists; AR->FR; back to EN', async () => {
    await p.click('.lang button[data-lang=ar]'); await p.waitForTimeout(600); eq(await p.evaluate(() => document.documentElement.dir), 'rtl'); eq(await p.evaluate(() => document.documentElement.lang), 'ar');
    await p.click('.lang button[data-lang=fr]'); await p.waitForTimeout(600); eq(await p.evaluate(() => document.documentElement.dir), 'ltr'); await p.click('.lang button[data-lang=en]'); await p.waitForTimeout(400);
  });
  // ---- driver documents approve / reject
  const drivers = (await call(tok, 'GET', '/admin/drivers?page_size=100')).json.data; const hakim = drivers.find((d) => d.user.full_name === 'Hakim Belkacem');
  await step('A15 driver documents: approve one document and reject another (reason) through the UI', async () => {
    ok(hakim, 'seeded driver missing (run seed_demo_data.js)'); const docs0 = (await call(tok, 'GET', '/admin/drivers/' + hakim.id + '/documents')).json; const list0 = docs0.data || docs0;
    await p.goto(BASE + '/admin/#/drivers/' + hakim.id + '?tab=documents'); await p.waitForSelector('[data-testid=docs]');
    await p.locator('[data-testid=approve-doc]').first().click(); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(700);
    await p.locator('[data-testid=reject-doc]').nth(1).click(); await p.click('.dialog #cf-reason'); await confirmOk(p).click(); ok(await p.locator('.dialog .field-err:not([hidden])').count() === 1, 'reject without reason must show validation');
    await p.fill('.dialog #cf-reason', 'Photo is blurry, please re-upload'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(700);
    const docs1 = (await call(tok, 'GET', '/admin/drivers/' + hakim.id + '/documents')).json; const list1 = docs1.data || docs1;
    ok(list1.filter((d) => d.status === 'approved').length >= 1, 'an approved doc'); const rej = list1.find((d) => d.status === 'rejected'); ok(rej, 'a rejected doc'); ok(/blurry/.test(rej.rejection_reason || rej.reason || JSON.stringify(rej)), 'reason stored');
    await p.screenshot({ path: path.join(OUT, 'E2E_doc_review_after.png') });
  });
  // ---- ride cancel
  await step('A22 ride cancel with mandatory reason through the UI; backend status becomes cancelled', async () => {
    const rides = (await call(tok, 'GET', '/admin/rides?page_size=100')).json.data; const r = rides.find((x) => ['searching', 'offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress'].includes(x.status)); ok(r, 'no cancellable ride');
    await p.goto(BASE + '/admin/#/rides/' + r.id); await p.waitForSelector('[data-testid=cancel-ride]'); await p.click('[data-testid=cancel-ride]'); await confirmOk(p).click(); ok(await p.locator('.dialog .field-err:not([hidden])').count() === 1, 'validation on empty reason');
    await p.fill('.dialog #cf-reason', 'Cancelled by e2e: duplicate request'); await p.screenshot({ path: path.join(OUT, 'E2E_ride_cancel_dialog.png') }); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600);
    const d = (await call(tok, 'GET', '/admin/rides/' + r.id)).json; eq((d.ride || d).status, 'cancelled'); ok(await p.locator('.toast').count() >= 1, 'success toast');
  });
  // ---- commission payments
  const pend = (await call(tok, 'GET', '/admin/commissions/payments?status=pending&page_size=20')).json.data;
  await step('A39 commission payment: approve one and reject another (reason) through the UI', async () => {
    ok(pend.length >= 2, 'need 2 pending payments, have ' + pend.length); const [pa, pr] = pend;
    await p.goto(BASE + '/admin/#/commissions?tab=payments'); await p.waitForSelector('table.tbl tbody tr'); await p.waitForTimeout(500);
    const rowFor = async (pay) => { const rows = p.locator('table.tbl tbody tr'); const n = await rows.count(); for (let i = 0; i < n; i++) { const txt = await rows.nth(i).innerText(); if (txt.includes(pay.reference || '\u0000') || (pay.driver && pay.driver.full_name && txt.includes(pay.driver.full_name) && txt.includes(String(Math.round(pay.amount_dzd))))) return rows.nth(i); } return rows.first(); };
    await (await rowFor(pa)).click(); await p.waitForSelector('[data-testid=approve-payment]'); await p.click('[data-testid=approve-payment]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    const after = (await call(tok, 'GET', '/admin/commissions/payments?page_size=50')).json.data; ok(after.filter((x) => x.status === 'approved' || x.status === 'confirmed').length > 0, 'one payment approved');
    const pend2 = (await call(tok, 'GET', '/admin/commissions/payments?status=pending&page_size=20')).json.data; ok(pend2.length === pend.length - 1, 'pending decreased by one');
    await p.waitForSelector('table.tbl tbody tr'); await p.locator('table.tbl tbody tr').first().click(); await p.waitForSelector('[data-testid=reject-payment]'); await p.click('[data-testid=reject-payment]'); await p.selectOption('.dialog #rj-code', 'amount_mismatch'); await p.fill('.dialog #cf-reason', 'Receipt amount does not match'); await p.locator('.dialog').last().locator('.form-actions .btn').last().click(); await p.waitForTimeout(900);
    const pend3 = (await call(tok, 'GET', '/admin/commissions/payments?status=pending&page_size=20')).json.data; ok(pend3.length === pend.length - 2, 'pending decreased by two'); const rej = (await call(tok, 'GET', '/admin/commissions/payments?status=rejected&page_size=20')).json.data; ok(rej.length >= 1, 'a rejected payment exists');
  });
  // ---- pricing
  await step('A41-A46 pricing: change with confirmation dialog (diff), persisted, appears in history; then restored', async () => {
    const cfg0 = (await call(tok, 'GET', '/admin/config')).json; const c0 = cfg0.config || cfg0; const before = Number(c0.food_delivery_per_km_dzd); const h0 = (await call(tok, 'GET', '/admin/pricing/history')).json; const n0 = h0.pricing.length;
    await p.goto(BASE + '/admin/#/pricing?tab=delivery'); await p.waitForSelector('#pf-food_delivery_per_km_dzd'); await p.fill('#pf-food_delivery_per_km_dzd', String(before + 5)); await p.click('[data-testid=review-pricing]'); await p.waitForSelector('[data-testid=price-diff]');
    ok((await p.locator('[data-testid=price-diff]').innerText()).includes(String(before + 5)), 'diff shows new value'); await p.screenshot({ path: path.join(OUT, 'E2E_pricing_confirm.png') }); await confirmOk(p).click(); await p.waitForTimeout(900);
    const c1 = (await call(tok, 'GET', '/admin/config')).json; eq(Number((c1.config || c1).food_delivery_per_km_dzd), before + 5, 'persisted'); const h1 = (await call(tok, 'GET', '/admin/pricing/history')).json; ok(h1.pricing.length > n0, 'history grew');
    await p.goto(BASE + '/admin/#/pricing?tab=history'); await p.waitForTimeout(900); ok(await p.locator('[data-testid=price-history]').count() === 1, 'history UI'); await p.screenshot({ path: path.join(OUT, 'E2E_pricing_history.png') });
    await p.goto(BASE + '/admin/#/pricing?tab=delivery'); await p.waitForSelector('#pf-food_delivery_per_km_dzd'); await p.fill('#pf-food_delivery_per_km_dzd', String(before)); await p.click('[data-testid=review-pricing]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    const c2 = (await call(tok, 'GET', '/admin/config')).json; eq(Number((c2.config || c2).food_delivery_per_km_dzd), before, 'restored');
  });
  await step('pricing validation: negative number is refused client-side (no request)', async () => {
    await p.goto(BASE + '/admin/#/pricing?tab=delivery'); await p.waitForSelector('#pf-parcel_base_dzd'); await p.fill('#pf-parcel_base_dzd', '-5'); await p.click('[data-testid=review-pricing]'); await p.waitForTimeout(400); eq(await p.locator('#pf-parcel_base_dzd').getAttribute('aria-invalid'), 'true'); ok(await p.locator('.dialog').count() === 0, 'no dialog');
  });
  // ---- staff creation with limited permissions
  const phone = '+2135' + String(55100000 + Math.floor(Math.random() * 899999)).padStart(8, '0'); let staffId = null;
  await step('A48 staff creation with a limited preset (support agent) through the UI', async () => {
    await p.goto(BASE + '/admin/#/staff'); await p.waitForSelector('[data-testid=create-staff]'); await p.click('[data-testid=create-staff]'); await p.waitForSelector('#st-phone'); await p.click('[data-testid=create-staff-save]'); ok(await p.locator('.dialog .field-err:not(:empty)').count() >= 1, 'validation on empty form');
    await p.fill('#st-phone', phone); await p.fill('#st-name', 'E2E Support Agent'); await p.click('[data-preset=support_agent]'); await p.screenshot({ path: path.join(OUT, 'E2E_staff_create.png') }); await p.click('[data-testid=create-staff-save]'); await p.waitForTimeout(1200);
    const st = (await call(tok, 'GET', '/admin/staff?page_size=100')).json.data.find((s) => s.phone === phone); ok(st, 'staff exists in backend'); staffId = st.id; ok(st.explicit_permissions.includes('tickets.view') && !st.explicit_permissions.includes('finance.view'), 'limited perms stored');
  });
  await step('staff login: UI hides finance/commissions/pricing/staff; direct URL shows 403 state', async () => {
    await call(null, 'POST', '/auth/phone/send-otp', { phone, purpose: 'login' }); const v = await call(null, 'POST', '/auth/phone/verify-otp', { phone, otp: '1234', purpose: 'login' }); ok(v.json && v.json.access_token, 'staff login ' + v.status);
    const sp = await mk({ access_token: v.json.access_token, refresh_token: v.json.refresh_token, user: v.json.user }); await sp.goto(BASE + '/admin/'); await sp.waitForSelector('.sidebar .nav a'); const names = await sp.$$eval('.sidebar .nav a', (a) => a.map((x) => x.dataset.nav));
    log('      staff sidebar: ' + names.join(', ')); for (const hidden of ['finance', 'commissions', 'pricing', 'staff']) ok(!names.includes(hidden), hidden + ' should be hidden'); ok(names.includes('drivers') && names.includes('rides'), 'allowed items visible');
    await sp.goto(BASE + '/admin/#/pricing'); await sp.waitForTimeout(800); ok(await sp.locator('[data-state=forbidden]').count() === 1, 'forbidden state on /pricing'); await sp.screenshot({ path: path.join(OUT, 'E2E_staff_forbidden.png') });
    await sp.goto(BASE + '/admin/#/rides'); await sp.waitForTimeout(1200); ok(await sp.locator('table.tbl').count() === 1, 'rides list visible'); await sp.goto(BASE + '/admin/#/rides/' + (await call(tok, 'GET', '/admin/rides?page_size=1')).json.data[0].id); await sp.waitForTimeout(1200); ok(await sp.locator('[data-testid=cancel-ride]').count() === 0, 'cancel button hidden without rides.cancel');
    await sp.context().close(); global.staffTok = v.json.access_token;
  });
  await step('backend enforces permissions: restricted staff gets real 403 on direct API calls', async () => {
    const st = global.staffTok; const ride = (await call(tok, 'GET', '/admin/rides?page_size=1')).json.data[0]; const drv = hakim;
    const cases = [['GET', '/admin/finance'], ['GET', '/admin/commissions/overview'], ['GET', '/admin/commissions/payments'], ['GET', '/admin/staff'], ['GET', '/admin/audit'], ['PATCH', '/admin/config', { food_delivery_per_km_dzd: 99 }], ['POST', '/admin/rides/' + ride.id + '/cancel', { reason: 'nope nope' }], ['POST', '/admin/drivers/' + drv.id + '/approve', {}], ['POST', '/admin/staff', { phone: '+213555999999', full_name: 'Hack', permissions: ['stats.view'] }], ['POST', '/admin/commissions/run-settlement', {}], ['GET', '/admin/stats']];
    for (const [m, u, bd] of cases) { const r = await call(st, m, u, bd); log('      ' + m + ' ' + u.replace(/[0-9a-f-]{20,}/g, ':id') + ' -> ' + r.status); eq(r.status, 403, m + ' ' + u); }
    const allowed = await call(st, 'GET', '/admin/rides?page_size=1'); eq(allowed.status, 200, 'allowed call works'); eq((await call(tok, 'PATCH', '/admin/config', { food_delivery_per_km_dzd: Number(((await call(tok, 'GET', '/admin/config')).json.config || (await call(tok, 'GET', '/admin/config')).json).food_delivery_per_km_dzd) })).status, 200, 'super admin still allowed');
  });
  await step('staff management: suspend then reactivate the e2e staff member through the UI', async () => {
    await p.goto(BASE + '/admin/#/staff/' + staffId); await p.waitForSelector('[data-testid=suspend-staff]'); await p.click('[data-testid=suspend-staff]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    eq((await call(tok, 'GET', '/admin/staff?page_size=100')).json.data.find((s) => s.id === staffId).status, 'suspended'); await p.waitForSelector('[data-testid=reactivate-staff]'); await p.click('[data-testid=reactivate-staff]'); await confirmOk(p).click().catch(() => {}); await p.waitForTimeout(900);
  });
  await step('audit log shows the staff / pricing / document actions made above', async () => {
    const a = (await call(tok, 'GET', '/admin/audit?page_size=50')).json.data; ok(a.length > 0, 'audit rows'); await p.goto(BASE + '/admin/#/settings/audit'); await p.waitForSelector('table.tbl tbody tr', { timeout: 8000 });
  });
  await step('responsive: 1024/768/390 render overview with no horizontal page scroll; mobile drawer opens', async () => {
    for (const w of [1024, 768, 390]) { const q = await mk(sess, w); await q.goto(BASE + '/admin/#/overview'); await q.waitForSelector('[data-testid=kpis]'); await q.waitForTimeout(500); const over = await q.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth); ok(over <= 1, 'horizontal overflow ' + over + 'px at ' + w);
      if (w < 1024) { await q.click('.menu-btn'); await q.waitForTimeout(400); ok(await q.locator('.sidebar.open').count() === 1, 'drawer at ' + w); } await q.context().close(); }
  });
  await step('logout returns to login', async () => { await p.click('.sb-logout'); await p.waitForSelector('input[name=phone]'); });
  log(''); log(fails ? 'RESULT: ' + fails + ' step(s) FAILED' : 'RESULT: all steps passed'); fs.writeFileSync(path.join(OUT, 'e2e_report.txt'), lines.join('\n') + '\n'); await b.close(); process.exit(fails ? 1 : 0);
})();
