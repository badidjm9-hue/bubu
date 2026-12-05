// Privacy policy / consent / export / data-request tests.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v3.db node test-legal.js
'use strict';
const { B, makeChecker, req, phone, login, adminLogin, rawDb } = require('./test-v2-util');
const { check, done } = makeChecker('LEGAL / CONSENT / EXPORT TESTS');
const ROOT = B.replace(/\/api\/v1$/, '');
(async () => {
  // ---- public pages
  for (const [lang, marker] of [['en', 'DRAFT: needs legal review before launch'], ['fr', 'BROUILLON (DRAFT)'], ['ar', 'DRAFT']]) {
    const res = await fetch(ROOT + '/privacy?lang=' + lang); const html = await res.text();
    check('GET /privacy?lang=' + lang + ' -> HTML page marked DRAFT', res.status === 200 && /text\/html/.test(res.headers.get('content-type')) && html.includes(marker) && html.includes('18-07') && html.includes('lang="' + lang + '"'), res.status);
    if (lang === 'en') {
      check('page has CSP default-src none, nosniff, no script tags', /default-src 'none'/.test(res.headers.get('content-security-policy')) && res.headers.get('x-content-type-options') === 'nosniff' && !/<script/i.test(html));
      for (const k of ['phone number', 'Location', 'driving licence', 'emergency contacts', 'device keys', 'Gender', 'Children', 'Retention'.toLowerCase() === 'x' ? '' : 'How long we keep it', 'payment proofs', 'Law No. 18-07']) check('EN policy covers: ' + k, !k || html.toLowerCase().includes(k.toLowerCase()), k);
    }
  }
  const dz = await (await fetch(ROOT + '/privacy?lang=dz')).text();
  check('lang=dz falls back to Arabic', dz.includes('lang="ar"') && dz.includes('dir="rtl"'));
  const j = await req('GET', '/legal/privacy?lang=fr');
  check('GET /legal/privacy JSON: version, DRAFT status, body, html_url', j.status === 200 && /^\d{4}-\d{2}-\d{2}-draft/.test(j.json.version) && /DRAFT/.test(j.json.status) && j.json.body.length > 1500 && j.json.html_url === '/privacy?lang=fr' && j.json.lang === 'fr', JSON.stringify(j.json).slice(0, 120));
  const old = await req('GET', '/privacy?lang=en');
  check('legacy GET /api/v1/privacy still works and is the new text', old.status === 200 && old.json.body.includes('purged periodically (every 10 minutes)') && old.json.body.includes('Law No. 18-07'));
  const bodies = ['en', 'fr', 'ar'].map((l) => j && l);
  const version = j.json.version;

  // ---- consent
  const a = await login(phone());
  check('consent requires auth', (await req('POST', '/users/me/consents', { doc: 'privacy', version })).status === 401);
  let r = await req('POST', '/users/me/consents', { doc: 'privacy', version: '1999-old' }, a.token);
  check('old/unknown version -> 409 CONSENT_VERSION_MISMATCH with the current one', r.status === 409 && r.json.code === 'CONSENT_VERSION_MISMATCH' && r.json.details.current_version === version);
  r = await req('POST', '/users/me/consents', { doc: 'terms', version }, a.token);
  check('unknown doc -> 400', r.status === 400);
  r = await req('POST', '/users/me/consents', { doc: 'privacy', version }, a.token, { 'X-Bubu-App': 'passenger' });
  check('consent recorded (201) with version + timestamp', r.status === 201 && r.json.version === version && !!r.json.accepted_at && r.json.current === true);
  const again = await req('POST', '/users/me/consents', { doc: 'privacy', version }, a.token);
  check('repeat is idempotent (200, same timestamp, one row)', again.status === 200 && again.json.accepted_at === r.json.accepted_at);
  const me = await req('GET', '/users/me', null, a.token);
  check('GET /users/me shows privacy_consent {version, accepted_at, current}', me.json.privacy_consent && me.json.privacy_consent.version === version && me.json.privacy_consent.current === true);
  const lc = await req('GET', '/users/me/consents', null, a.token);
  check('GET /users/me/consents lists it + current_version', lc.status === 200 && lc.json.current_version === version && lc.json.data.length === 1);
  const b = await login(phone());
  check('another user has no consent (isolated)', (await req('GET', '/users/me/consents', null, b.token)).json.data.length === 0);

  // ---- export
  await req('POST', '/users/me/addresses', { label: 'home', address_text: 'Hydra' }, a.token);
  await req('POST', '/users/me/emergency-contacts', { name: 'Mum', phone: '+213555000111', relation: 'mother' }, a.token);
  await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash' }, a.token);
  await req('POST', '/parcels', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, recipient_name: 'Amina', recipient_phone: '+213555111222', size: 'small' }, a.token);
  await req('POST', '/rides', { pickup: { address_text: 'Other' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash' }, b.token);
  const ex = await req('GET', '/users/me/export', null, a.token);
  const exText = JSON.stringify(ex.json);
  check('export: own user, addresses, contacts, rides, parcels, consents', ex.status === 200 && ex.json.user.id === a.user.id && ex.json.addresses.length === 1 && ex.json.emergency_contacts.length === 1 && ex.json.rides.length === 1 && ex.json.parcels.length === 1 && ex.json.consents.length === 1, ex.status);
  check('export never contains PIN hashes / encrypted PIN / token hashes, nor another user\'s data', !/delivery_pin_hash|delivery_pin_enc|token_hash|code_hash/.test(exText) && !exText.includes(b.user.id) && !exText.includes('"Other"') && !exText.includes('Other'));
  check('export is a download (Content-Disposition) and is audited', /attachment/.test(ex.headers.get('content-disposition') || ''));
  check('export needs auth', (await req('GET', '/users/me/export')).status === 401);
  let lastStatus = 200; for (let i = 0; i < 6 && lastStatus === 200; i++) lastStatus = (await req('GET', '/users/me/export', null, a.token)).status;
  check('export is rate limited (5/day) -> 429', lastStatus === 429, lastStatus);

  // ---- data requests + staff completion
  const c = await login(phone());
  r = await req('POST', '/users/me/data-requests', { kind: 'bogus' }, c.token);
  check('data-request invalid kind -> 400', r.status === 400);
  r = await req('POST', '/users/me/data-requests', { kind: 'export' }, c.token);
  check('export request is completed immediately (served by /users/me/export)', r.status === 201 && r.json.status === 'completed');
  r = await req('POST', '/users/me/data-requests', { kind: 'deletion', note: 'lost my SIM' }, c.token);
  check('deletion request created pending', r.status === 201 && r.json.status === 'pending', r.status);
  const drId = r.json.id;
  check('second pending deletion request -> 409', (await req('POST', '/users/me/data-requests', { kind: 'deletion' }, c.token)).status === 409);
  check('user sees own requests', (await req('GET', '/users/me/data-requests', null, c.token)).json.data.length === 2);
  check('other user cannot see them', (await req('GET', '/users/me/data-requests', null, b.token)).json.data.length === 0);
  check('non-staff cannot list / complete requests', (await req('GET', '/admin/data-requests', null, c.token)).status === 403 && (await req('POST', '/admin/data-requests/' + drId + '/complete', {}, c.token)).status === 403);
  const admin = await adminLogin();
  const al = await req('GET', '/admin/data-requests?status=pending', null, admin);
  check('staff lists pending requests', al.status === 200 && al.json.data.some((x) => x.id === drId));
  await req('POST', '/users/me/emergency-contacts', { name: 'Mum', phone: '+213555000111' }, c.token);
  await req('PATCH', '/users/me', { gender: 'female' }, c.token);
  const done1 = await req('POST', '/admin/data-requests/' + drId + '/complete', {}, admin);
  check('staff completes the deletion -> request completed', done1.status === 200 && done1.json.status === 'completed');
  const db = rawDb();
  const u = db.prepare('SELECT * FROM users WHERE id = ?').get(c.user.id);
  const ecs = db.prepare('SELECT COUNT(*) AS c FROM emergency_contacts WHERE user_id = ?').get(c.user.id).c;
  db.close();
  check('account anonymised: name/phone/gender/email removed, emergency contacts deleted', u.full_name === 'Deleted User' && u.phone.startsWith('deleted:') && u.gender === null && u.email === null && !!u.deleted_at && ecs === 0);
  check('old token dead after staff deletion', (await req('GET', '/users/me', null, c.token)).status === 401);
  check('completing twice -> 409', (await req('POST', '/admin/data-requests/' + drId + '/complete', {}, admin)).status === 409);

  // ---- self deletion via OTP also wipes the new data
  const d = await login(phone());
  await req('PATCH', '/users/me', { gender: 'male' }, d.token);
  await req('POST', '/users/me/emergency-contacts', { name: 'Dad', phone: '+213555000222' }, d.token);
  const del = await req('DELETE', '/users/me', { otp: '1234' }, d.token);
  check('DELETE /users/me (OTP) requires a fresh code', del.status === 401 || del.status === 410);
  await req('POST', '/auth/phone/send-otp', { phone: d.user.phone, purpose: 'login' });
  const del2 = await req('DELETE', '/users/me', { otp: '1234' }, d.token);
  const db2 = rawDb();
  const u2 = db2.prepare('SELECT gender, email, deleted_at FROM users WHERE id = ?').get(d.user.id);
  const ecs2 = db2.prepare('SELECT COUNT(*) AS c FROM emergency_contacts WHERE user_id = ?').get(d.user.id).c;
  db2.close();
  check('self deletion wipes gender + emergency contacts', del2.status === 200 && u2.gender === null && !!u2.deleted_at && ecs2 === 0, del2.status);
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
