// Admin authorization matrix + legacy-console CSP. Ported from the remote's test-admin.js (ca43c43) and adapted to the v5 engine
// (the remote's flat commission-settlement / per-driver commission / stats-overview assertions are superseded: see test-commission*.js).
// Starts its OWN server (scratch DB, own port). Usage: node test-admin-authz.js
'use strict';
const fs = require('node:fs');
const path = require('node:path');
const { startServer, makeApi, tmpDb, cleanup } = require('./test-util-v3');
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' - ' + d : '')); c ? pass++ : fail++; return !!c; };
const rnd = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));

(async () => {
  const db = tmpDb('adminauthz');
  const s = await startServer({ DEMO_OTP: 'true' }, db);
  if (!s.base) { console.log('FAIL server did not start: ' + (s.log && s.log().slice(-300))); process.exit(1); }
  const req = makeApi(s.base);
  const login = async (phone) => {
    await req('POST', '/auth/phone/send-otp', { phone, purpose: 'login' });
    const r = await req('POST', '/auth/phone/verify-otp', { phone, otp: '1234' });
    if (!r.json || !r.json.access_token) throw new Error('login failed ' + phone + ' HTTP ' + r.status);
    return r.json.access_token;
  };
  try {
    const admin = await login('+213555000000'), samira = await login('+213555123456'), ahmed = await login('+213555987654');

    // ---- legacy console (/admin-legacy): inline script allowed by a per-response nonce, never by 'unsafe-inline' script-src
    const page = await fetch(s.root + '/admin-legacy'), csp = page.headers.get('content-security-policy') || '', html = await page.text();
    const nonce = (csp.match(/'nonce-([^']+)'/) || [])[1];
    check('legacy admin page: CSP carries a nonce and every <script> uses it', page.status === 200 && !!nonce && /<script nonce="/.test(html) && !/<script>/.test(html) && html.includes('nonce="' + nonce + '"'), csp.slice(0, 90));
    check('legacy admin page: no unsafe-inline for script elements', !/script-src [^;]*'unsafe-inline'/.test(csp));
    const page2 = await fetch(s.root + '/admin-legacy');
    check('legacy admin page: nonce changes per response', ((page2.headers.get('content-security-policy') || '').match(/'nonce-([^']+)'/) || [])[1] !== nonce);

    // ---- staff with limited permissions (backend enforcement)
    const mkStaff = async (perms) => {
      const phone = rnd();
      const c = await req('POST', '/admin/staff', { phone, full_name: 'Staff ' + perms.slice(0, 2).join(','), permissions: perms }, admin);
      return { token: c.status === 201 ? await login(phone) : null, id: c.json && c.json.id, status: c.status };
    };
    const src = fs.readFileSync(path.join(__dirname, 'server.js'), 'utf8');
    const routes = [...src.matchAll(/^route\('([A-Z]+)', '(\/[^']*)', '([^']*)'/gm)].map((m) => ({ method: m[1], pattern: m[2], auth: m[3] }))
      .filter((r) => r.pattern.startsWith('/admin') || r.auth.startsWith('perm:'));
    check('route table parsed (>= 60 admin/perm routes)', routes.length >= 60, 'n=' + routes.length);
    const allPerms = [...new Set(routes.filter((r) => r.auth.startsWith('perm:')).map((r) => r.auth.slice(5)))];
    const permStaff = {};
    const staffFor = async (perm) => permStaff[perm] || (permStaff[perm] = (await mkStaff([perm])).token);
    const otherStaff = (await mkStaff(['audit.view'])).token;   // holds a permission, but never the one under test
    const otherStaff2 = (await mkStaff(['stats.view'])).token;  // for routes that need audit.view
    check('staff accounts created with limited permissions', !!otherStaff && !!otherStaff2);
    const fill = (p) => p.replace(/:[A-Za-z]+/g, 'x');
    const call = (r, tok) => req(r.method, fill(r.pattern), r.method === 'GET' ? undefined : {}, tok);
    const bad = []; let rows = 0;
    for (const r of routes) {
      const need = r.auth.startsWith('perm:') ? r.auth.slice(5) : null;
      const out = { anon: (await call(r, null)).status, rider: (await call(r, samira)).status, driver: (await call(r, ahmed)).status,
        wrongStaff: (await call(r, need === 'audit.view' ? otherStaff2 : otherStaff)).status, superAdmin: (await call(r, admin)).status };
      if (need) out.rightStaff = (await call(r, await staffFor(need))).status;
      rows++;
      let ok = out.anon === 401 && out.rider === 403 && out.driver === 403 && ![401, 403].includes(out.superAdmin);
      if (need) ok = ok && out.wrongStaff === 403 && ![401, 403].includes(out.rightStaff);
      else if (r.auth === 'super_admin' || r.auth === 'admin') ok = ok && out.wrongStaff === 403;
      if (!ok) bad.push(r.method + ' ' + r.pattern + ' [' + r.auth + '] => ' + JSON.stringify(out));
    }
    check('authz matrix: ' + rows + ' routes x (anon/rider/driver/wrong-staff/right-staff/super_admin) all correct', bad.length === 0, bad.join(' || ').slice(0, 900));

    // staff can never use super_admin-only routes, even holding every other permission
    const full = await mkStaff(allPerms.filter((p) => p !== 'staff.manage'));
    const superOnly = routes.filter((r) => r.auth === 'super_admin'); // PATCH /admin/config is 'admin': pricing fields inside it are gated by pricing.edit (grantable by design)
    const leaks = []; for (const r of superOnly) { const st = (await call(r, full.token)).status; if (st !== 403) leaks.push(r.method + ' ' + r.pattern + ' -> ' + st); }
    check('staff holding EVERY permission still gets 403 on all ' + superOnly.length + ' super_admin-only routes', full.status === 201 && leaks.length === 0, leaks.join(', ') || 'create HTTP ' + full.status);
    check('staff cannot grant themselves permissions', (await req('PATCH', '/admin/staff/' + full.id + '/permissions', { permissions: allPerms }, full.token)).status === 403);
    const susp = await mkStaff(['finance.view']);
    await req('PATCH', '/admin/staff/' + susp.id + '/suspend', {}, admin);
    check('suspended staff token is rejected on admin routes', [401, 403].includes((await req('GET', '/admin/finance', null, susp.token)).status));

    // ---- pricing stays super_admin-only
    const fin = await mkStaff(['finance.view', 'config.view', 'config.edit']);
    const cfg = (await req('GET', '/admin/config', null, admin)).json;
    check('per-km price change by staff (config.edit only) -> 403', (await req('PATCH', '/admin/config', { per_km_car_dzd: 99 }, fin.token)).status === 403);
    check('per-km price change by super_admin -> 200', (await req('PATCH', '/admin/config', { per_km_car_dzd: cfg.per_km_car_dzd }, admin)).status === 200);
  } catch (e) {
    console.log('FAIL harness error - ' + e.message); fail++;
  } finally {
    await s.stop(); cleanup(db);
  }
  console.log('\n' + pass + ' passed, ' + fail + ' failed');
  process.exit(fail ? 1 : 0);
})();
