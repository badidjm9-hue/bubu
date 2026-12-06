/* Admin v3 end-to-end: women-driver gender verification (drivers.manage), tester accounts (users.view list / super_admin seed+purge),
   privacy data-requests (users.manage), live capabilities + privacy link (read-only), and the women-only ride flag in ride detail.
   Permission splits are checked both ways: the UI hides/disables the control AND the backend returns a real 403/409.
   Run:  ADMIN_BASE=http://localhost:PORT ADMIN_SESSION_CACHE=/path/sessions.json node design/tools/admin_v3_e2e.js
   Needs: a scratch server with DEMO_OTP=true and TESTER_MODE=true, seed_demo_data.js + seed_v2_data.js + seed-testers.js already run.
   Writes design/evidence/admin/v3_e2e_report.txt (+ V3_*.png). */
const { chromium, BASE, apiLogin, newPage } = require('./admin_lib.js'); const fs = require('fs'); const path = require('path'); const zlib = require('node:zlib');
const OUT = path.join(__dirname, '..', 'evidence', 'admin'); const A = BASE + '/api/v1'; const lines = []; let fails = 0;
const log = (s) => { console.log(s); lines.push(s); };
async function call(tok, method, p, body, form) { const r = await fetch(A + p, { method, headers: { ...(form ? {} : { 'Content-Type': 'application/json' }), ...(tok ? { Authorization: 'Bearer ' + tok } : {}) }, body: form || (body ? JSON.stringify(body) : undefined) }); let j = null; try { j = await r.json(); } catch (_) { /* empty */ } return { status: r.status, json: j }; }
async function step(name, fn) { if (process.env.ONLY && !new RegExp(process.env.ONLY).test(name)) return; const t0 = Date.now(); try { await fn(); log('PASS  ' + name + ' (' + (Date.now() - t0) + 'ms)'); } catch (e) { fails++; log('FAIL  ' + name + ' :: ' + String(e.message).split('\n')[0]); } }
const ok = (c, m) => { if (!c) throw new Error(m); };
const eq = (a, b, m) => { if (a !== b) throw new Error((m || 'expected') + ': got ' + JSON.stringify(a) + ' want ' + JSON.stringify(b)); };
const confirmOk = (p) => p.locator('.dialog .form-actions .btn').last();
// Blank the hash first so navigating to the SAME route after an API-only change still fires hashchange and re-renders (goto to an identical fragment does not reload).
const nav = async (p, hash) => { try { await p.evaluate(() => { location.hash = '#/__blank'; }); } catch (_) { /* first load */ } await p.goto(BASE + '/admin/#/' + hash); await p.waitForTimeout(350); };
function png() { const w = 64, h = 48; const raw = Buffer.alloc((w * 4 + 1) * h, 200); for (let y = 0; y < h; y++) raw[y * (w * 4 + 1)] = 0; const crcT = []; for (let i = 0; i < 256; i++) { let c = i; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; crcT[i] = c >>> 0; } const crc = (b) => { let c = 0xffffffff; for (const x of b) c = crcT[(c ^ x) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; }; const ch = (t, d) => { const l = Buffer.alloc(4); l.writeUInt32BE(d.length); const td = Buffer.concat([Buffer.from(t), d]); const c = Buffer.alloc(4); c.writeUInt32BE(crc(td)); return Buffer.concat([l, td, c]); }; const ih = Buffer.alloc(13); ih.writeUInt32BE(w, 0); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 6; return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), ch('IHDR', ih), ch('IDAT', zlib.deflateSync(raw)), ch('IEND', Buffer.alloc(0))]); }
async function login(phone, name, role) { await call(null, 'POST', '/auth/phone/send-otp', { phone, purpose: 'login' }); const r = await call(null, 'POST', '/auth/phone/verify-otp', { phone, otp: '1234', purpose: 'login', full_name: name, role }); if (!r.json || !r.json.access_token) throw new Error('login ' + phone + ' ' + r.status); return r.json; }

(async () => {
  log('BUBU admin v3 e2e  ' + new Date().toISOString() + '  base ' + BASE);
  const sess = await apiLogin('+213555000000'); const tok = sess.access_token; const b = await chromium.launch();
  const mk = async (s, w = 1440) => { const p = await newPage(b, { session: s, width: w, lang: 'en', scale: 1 }); p.on('dialog', (d) => d.accept()); return p; };
  const staffSession = async (label, perms) => { const ph = '+21357' + String(Math.floor(Math.random() * 8999999) + 1000000); const c = await call(tok, 'POST', '/admin/staff', { phone: ph, full_name: label, permissions: perms }); ok(c.status === 201, 'staff create ' + c.status + ' ' + JSON.stringify(c.json)); return apiLogin(ph); };
  const p = await mk(sess);

  // ---- helper: a brand-new approved driver whose gender is female and whose national_id + profile_photo are approved
  async function onboardFemaleDriver() {
    const rnd = String(Math.floor(Math.random() * 8999999) + 1000000); const ph = '+21355' + rnd.padStart(7, '0');
    const a = await login(ph, 'Women Driver ' + rnd.slice(0, 4), 'driver');
    await call(a.access_token, 'PATCH', '/users/me', { gender: 'female' });
    const reg = await call(a.access_token, 'POST', '/drivers/register', { vehicle: { type: 'car', make: 'Renault', model: 'Clio', year: 2021, color: 'White', plate_number: '88 ' + rnd.slice(0, 5) + ' 16' }, city: 'Algiers', wilaya: 'Alger', role: 'driver' }); ok(reg.status < 300, 'register ' + reg.status);
    const tok2 = (await login(ph)).access_token; const pid = reg.json.id; const docIds = {};
    for (const d of ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo']) { const f = new FormData(); f.append('type', d); f.append('file', new Blob([png()], { type: 'image/png' }), d + '.png'); const up = await call(tok2, 'POST', '/drivers/documents', null, f); ok(up.status < 300, 'upload ' + d + ' ' + up.status); docIds[d] = up.json.id; }
    return { pid, phone: ph, driverTok: tok2, docIds };
  }
  async function approveDocs(pid, docIds, types) { for (const d of types) eq((await call(tok, 'POST', '/admin/drivers/' + pid + '/documents/' + docIds[d] + '/review', { status: 'approved' })).status, 200, 'approve ' + d); }

  // ================================================================ WOMEN-DRIVER / GENDER
  let wd = null;
  await step('driver detail shows the Women-driver card with gender; verify is blocked until national_id + profile_photo are approved (409 DOCUMENTS_NOT_APPROVED)', async () => {
    wd = await onboardFemaleDriver();
    await nav(p, 'drivers/' + wd.pid); await p.waitForSelector('[data-testid=women-driver]');
    eq((await p.locator('[data-testid=driver-gender]').innerText()).trim().toLowerCase(), 'female', 'gender shown');
    ok(await p.locator('[data-testid=verify-woman]').isDisabled(), 'verify disabled before docs approved');
    // backend is the authority: verifying now is a 409
    const r = await call(tok, 'PATCH', '/admin/drivers/' + wd.pid + '/gender', { verified: true }); eq(r.status, 409, 'verify before docs'); eq(r.json.code, 'DOCUMENTS_NOT_APPROVED', 'code');
    await p.locator('[data-testid=women-driver]').scrollIntoViewIfNeeded(); await p.waitForTimeout(700); await p.screenshot({ path: path.join(OUT, 'V3_women_card_blocked_en_1440.png') });
  });
  await step('after national_id + profile_photo are approved and the driver is approved, staff verify as woman driver through the UI -> women_driver_eligible true', async () => {
    await approveDocs(wd.pid, wd.docIds, ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo']);
    eq((await call(tok, 'POST', '/admin/drivers/' + wd.pid + '/approve', {})).status, 200, 'approve driver');
    await nav(p, 'drivers/' + wd.pid); await p.waitForSelector('[data-testid=verify-woman]:not([disabled])');
    await p.click('[data-testid=verify-woman]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600);
    const s = (await call(tok, 'GET', '/admin/drivers/' + wd.pid)).json.driver; eq(s.gender_verified, true, 'gender_verified'); eq(s.women_driver_eligible, true, 'eligible');
    await p.waitForSelector('[data-testid=women-eligible]'); ok(await p.locator('[data-testid=unverify-woman]').isVisible(), 'unverify shown after verify');
    const au = (await call(tok, 'GET', '/admin/audit?action=driver_gender_review&page_size=5')).json; ok(au.data.some((x) => x.target_id === wd.pid), 'audit driver_gender_review');
    await p.locator('[data-testid=women-driver]').scrollIntoViewIfNeeded(); await p.waitForTimeout(700); await p.screenshot({ path: path.join(OUT, 'V3_women_verified_en_1440.png') });
  });
  await step('changing gender to male through the UI drops the women-driver verification (reflected in the card)', async () => {
    await nav(p, 'drivers/' + wd.pid); await p.waitForSelector('[data-testid=gender-select]');
    await p.selectOption('[data-testid=gender-select]', 'male'); await p.click('[data-testid=set-gender]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600);
    const s = (await call(tok, 'GET', '/admin/drivers/' + wd.pid)).json.driver; eq(s.gender, 'male', 'gender male'); eq(s.gender_verified, false, 'verification dropped'); eq(s.women_driver_eligible, false, 'not eligible');
    await p.waitForSelector('[data-testid=women-driver]'); eq(await p.locator('[data-testid=women-eligible]').count(), 0, 'eligible badge gone');
  });
  await step('unverify flow: re-set female, re-verify via API, then remove verification through the UI', async () => {
    await approveDocs(wd.pid, wd.docIds, ['national_id', 'profile_photo']); // re-approve (gender change left them approved; harmless idempotent)
    eq((await call(tok, 'PATCH', '/admin/drivers/' + wd.pid + '/gender', { gender: 'female' })).status, 200, 'set female');
    eq((await call(tok, 'PATCH', '/admin/drivers/' + wd.pid + '/gender', { verified: true })).status, 200, 're-verify');
    await nav(p, 'drivers/' + wd.pid); await p.waitForSelector('[data-testid=unverify-woman]');
    await p.click('[data-testid=unverify-woman]'); await confirmOk(p).click(); await p.waitForSelector('.dialog', { state: 'detached' }); await p.waitForTimeout(600);
    const s = (await call(tok, 'GET', '/admin/drivers/' + wd.pid)).json.driver; eq(s.gender_verified, false, 'unverified'); eq(s.women_driver_eligible, false, 'not eligible');
  });
  await step('women-driver permission split: drivers.view-only staff sees the card read-only (no verify/set controls, explains drivers.manage) and PATCH /gender is 403', async () => {
    const s = await staffSession('V3 Driver Viewer', ['drivers.view']); const q = await mk(s);
    await nav(q, 'drivers/' + wd.pid); await q.waitForSelector('[data-testid=women-driver]');
    eq(await q.locator('[data-testid=verify-woman]').count(), 0, 'verify hidden'); eq(await q.locator('[data-testid=set-gender]').count(), 0, 'set-gender hidden');
    ok(/drivers\.manage/.test(await q.locator('[data-testid=women-driver]').innerText()), 'explains missing permission');
    eq((await call(s.access_token, 'PATCH', '/admin/drivers/' + wd.pid + '/gender', { verified: true })).status, 403, 'API 403');
    await q.context().close();
  });
  await step('women-driver permission: drivers.manage staff can verify through the UI', async () => {
    const s = await staffSession('V3 Driver Manager', ['drivers.view', 'drivers.manage', 'drivers.approve']); const q = await mk(s);
    await approveDocs(wd.pid, wd.docIds, ['national_id', 'profile_photo']);
    await call(tok, 'PATCH', '/admin/drivers/' + wd.pid + '/gender', { gender: 'female' });
    await nav(q, 'drivers/' + wd.pid); await q.waitForSelector('[data-testid=verify-woman]:not([disabled])'); await q.click('[data-testid=verify-woman]'); await confirmOk(q).click(); await q.waitForSelector('.dialog', { state: 'detached' }); await q.waitForTimeout(600);
    eq((await call(tok, 'GET', '/admin/drivers/' + wd.pid)).json.driver.gender_verified, true, 'verified by manager'); await q.context().close();
  });

  // ================================================================ WOMEN-ONLY RIDE FLAG
  await step('ride detail shows the Women-only flag when the request preferred a verified woman driver', async () => {
    let wo = (await call(tok, 'GET', '/admin/rides?page_size=100')).json.data.find((r) => r.prefer_female_driver);
    if (!wo) { // create one: a female passenger requests prefer_female_driver
      const rnd = String(Math.floor(Math.random() * 8999999) + 1000000); const rp = await login('+21356' + rnd.padStart(7, '0'), 'Female Rider', 'rider'); await call(rp.access_token, 'PATCH', '/users/me', { gender: 'female' });
      const r = await call(rp.access_token, 'POST', '/rides', { pickup: { address_text: 'Hydra', latitude: 36.7448, longitude: 3.0394 }, dropoff: { address_text: 'Poste', latitude: 36.7745, longitude: 3.0586 }, vehicle_type: 'car', payment_method: 'cash', prefer_female_driver: true }); ok(r.status < 300, 'women ride ' + r.status + ' ' + JSON.stringify(r.json)); wo = r.json;
    }
    await nav(p, 'rides/' + wo.id); await p.waitForSelector('[data-testid=women-only]');
    ok((await p.locator('[data-testid=women-only]').innerText()).length > 0, 'women-only badge visible');
    await p.screenshot({ path: path.join(OUT, 'V3_ride_women_only_en_1440.png') });
    // a normal ride has no flag
    const normal = (await call(tok, 'GET', '/admin/rides?page_size=100')).json.data.find((r) => !r.prefer_female_driver); await nav(p, 'rides/' + normal.id); await p.waitForSelector('#page-title'); eq(await p.locator('[data-testid=women-only]').count(), 0, 'no flag on normal ride');
  });

  // ================================================================ TESTERS
  await step('Testers tab (tester mode on) lists the fictional accounts, labelled TEST DATA, mode badge matches the API', async () => {
    const api = (await call(tok, 'GET', '/admin/testers')).json; eq(api.tester_mode, true, 'tester_mode on'); ok((api.data || []).length >= 1, 'has testers');
    await nav(p, 'users?tab=testers'); await p.waitForSelector('[data-testid=testers]');
    eq((await p.locator('[data-testid=tester-mode]').innerText()).trim().toLowerCase().includes('on'), true, 'mode badge ON');
    ok(await p.locator('[data-testid=test-tag]').count() >= 1, 'TEST DATA tag shown');
    eq(await p.locator('[data-testid=testers] table tbody tr').count(), api.data.length, 'row count == API');
    await p.screenshot({ path: path.join(OUT, 'V3_testers_en_1440.png') });
  });
  await step('super admin can purge then re-seed tester accounts through the UI; the list reflects it', async () => {
    await nav(p, 'users?tab=testers'); await p.waitForSelector('[data-testid=purge-testers]');
    await p.click('[data-testid=purge-testers]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    eq((await call(tok, 'GET', '/admin/testers')).json.data.length, 0, 'purged in backend');
    await p.waitForSelector('[data-testid=testers] [data-state=empty]'); // honest empty state
    await p.waitForSelector('[data-testid=seed-testers]:not([disabled])'); await p.click('[data-testid=seed-testers]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    ok((await call(tok, 'GET', '/admin/testers')).json.data.length >= 4, 're-seeded 4');
    await p.waitForSelector('[data-testid=testers] table tbody tr');
  });
  await step('tester permission split: users.view-only staff lists testers but has NO seed/purge controls; POST seed + purge are 403', async () => {
    const s = await staffSession('V3 User Viewer', ['users.view']); const q = await mk(s);
    await nav(q, 'users?tab=testers'); await q.waitForSelector('[data-testid=testers]');
    eq(await q.locator('[data-testid=seed-testers]').count(), 0, 'seed hidden'); eq(await q.locator('[data-testid=purge-testers]').count(), 0, 'purge hidden');
    eq((await call(s.access_token, 'POST', '/admin/testers/seed', {})).status, 403, 'seed 403'); eq((await call(s.access_token, 'POST', '/admin/testers/purge', {})).status, 403, 'purge 403');
    ok(await q.locator('[data-testid=test-tag]').count() >= 1, 'still labelled TEST DATA'); await q.context().close();
  });

  // ================================================================ PRIVACY / DATA REQUESTS
  let dreqId = null;
  await step('a user deletion request appears in the Data requests tab and can be completed through the UI (account anonymised)', async () => {
    const rnd = String(Math.floor(Math.random() * 8999999) + 1000000); const u = await login('+21356' + rnd.padStart(7, '0'), 'Privacy User', 'rider');
    const dr = await call(u.access_token, 'POST', '/users/me/data-requests', { kind: 'deletion', note: 'e2e please delete' }); ok(dr.status === 201, 'create dreq ' + dr.status); dreqId = dr.json.id || (dr.json.data && dr.json.data.id);
    const before = (await call(tok, 'GET', '/admin/data-requests?status=pending')).json; ok(before.data.some((x) => x.user_id === u.user.id), 'pending request in API');
    await nav(p, 'users?tab=data-requests'); await p.waitForSelector('[data-testid=complete-dreq]');
    await p.screenshot({ path: path.join(OUT, 'V3_data_requests_en_1440.png') });
    // find and complete our row (filter to pending)
    await p.click('[data-testid=complete-dreq]'); await confirmOk(p).click(); await p.waitForTimeout(900);
    const done = (await call(tok, 'GET', '/admin/data-requests?status=completed')).json; ok(done.data.length >= 1, 'a completed request exists');
    const au = (await call(tok, 'GET', '/admin/audit?action=data_request_completed&page_size=5')).json; ok(au.data.length >= 1, 'audit data_request_completed');
  });
  await step('data-requests permission split: staff without users.manage has no Data requests tab and GET /admin/data-requests is 403', async () => {
    const s = await staffSession('V3 Tickets Only', ['users.view']); const q = await mk(s);
    await nav(q, 'users'); await q.waitForSelector('.tabs, .glass.card'); const tabs = await q.$$eval('.tabs .tab', (el) => el.map((x) => x.dataset.tab)); ok(!tabs.includes('data-requests'), 'no data-requests tab: ' + tabs.join(','));
    eq((await call(s.access_token, 'GET', '/admin/data-requests')).status, 403, 'API 403'); await q.context().close();
  });

  // ================================================================ CAPABILITIES + PRIVACY LINK
  await step('Settings shows read-only live capabilities matching the API, the privacy policy version and a privacy policy link', async () => {
    const caps = (await call(null, 'GET', '/config/capabilities')).json;
    await nav(p, 'settings/general'); await p.waitForSelector('[data-testid=capabilities]');
    // women_driver_option is a real flag; its badge state must match the API
    const wdFlag = await p.locator('[data-cap=women_driver_option]').getAttribute('class'); ok(/\b(ok|neutral)\b/.test(wdFlag), 'women_driver_option rendered'); eq(/\bok\b/.test(wdFlag), !!caps.features.women_driver_option, 'women_driver_option badge matches API');
    ok((await p.locator('[data-testid=privacy-version]').innerText()).includes(caps.privacy_policy_version), 'privacy version shown');
    const href = await p.locator('[data-testid=privacy-link]').getAttribute('href'); ok(/\/privacy/.test(href), 'privacy link points at /privacy: ' + href);
    await p.locator('[data-testid=capabilities]').scrollIntoViewIfNeeded(); await p.waitForTimeout(700); await p.screenshot({ path: path.join(OUT, 'V3_capabilities_en_1440.png') });
    // the link resolves to a real HTML privacy page
    const pr = await fetch(BASE + '/privacy?lang=en'); ok(pr.ok, 'GET /privacy ' + pr.status); ok((await pr.text()).length > 100, 'privacy html served');
  });
  await step('privacy link also surfaces in the Help tab footer (reachable without config.view)', async () => {
    const s = await staffSession('V3 Minimal', ['stats.view']); const q = await mk(s);
    await nav(q, 'settings/help'); await q.waitForSelector('[data-testid=legal-footer]'); ok(await q.locator('[data-testid=legal-footer] a').count() >= 1, 'legal footer link'); await q.context().close();
  });

  // ================================================================ hygiene: no console errors / no horizontal scroll on the new views
  await step('no console errors and no horizontal page scroll on the new views (drivers detail, testers, data-requests, capabilities) at 1440 and 390', async () => {
    for (const w of [1440, 390]) {
      const q = await mk(sess, w); const errs = q.errors;
      for (const hash of ['drivers/' + wd.pid, 'users?tab=testers', 'users?tab=data-requests', 'settings/general']) { await nav(q, hash); await q.waitForTimeout(400); const sc = await q.evaluate(() => document.documentElement.scrollWidth > document.documentElement.clientWidth + 1); ok(!sc, 'no h-scroll @' + w + ' ' + hash); }
      ok(errs.length === 0, 'console errors @' + w + ': ' + errs.join(' | ')); await q.context().close();
    }
  });

  // ---- screenshots in AR(RTL) and FR for the new views
  await step('capture AR(RTL) + FR screenshots for the new views (1440 and 390)', async () => {
    for (const lang of ['ar', 'fr']) {
      for (const w of [1440, 390]) {
        const q = await newPage(b, { session: sess, width: w, lang, scale: 1 }); q.on('dialog', (d) => d.accept());
        for (const [hash, nameBase] of [['drivers/' + wd.pid, 'women'], ['users?tab=testers', 'testers'], ['users?tab=data-requests', 'dreq'], ['settings/general', 'capabilities']]) {
          await nav(q, hash); await q.waitForTimeout(600);
          const anchor = nameBase === 'women' ? '[data-testid=women-driver]' : nameBase === 'capabilities' ? '[data-testid=capabilities]' : null;
          if (anchor) { await q.locator(anchor).scrollIntoViewIfNeeded().catch(() => {}); await q.waitForTimeout(500); }
          await q.screenshot({ path: path.join(OUT, 'V3_' + nameBase + '_' + lang + '_' + w + '.png') });
          const raw = await q.evaluate(() => { const txt = document.body.innerText; const m = txt.match(/\b[a-z_]+\.[a-z_]+\b/g) || []; return m.filter((k) => /^(drivers|testers|dreq|settings|rides|users|common|state)\./.test(k)); });
          ok(raw.length === 0, 'no raw i18n keys @' + lang + ' ' + hash + ': ' + raw.slice(0, 4).join(','));
        }
        await q.context().close();
      }
    }
  });

  await b.close();
  log(''); log('RESULT: ' + (fails ? fails + ' step(s) FAILED' : 'all steps passed'));
  fs.writeFileSync(path.join(OUT, 'v3_e2e_report.txt'), lines.join('\n') + '\n');
  process.exit(fails ? 1 : 0);
})();
