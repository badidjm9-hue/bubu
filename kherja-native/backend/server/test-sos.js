// Contracts v2 §2 — SOS + emergency contacts + admin SOS queue (real HTTP).
// Run against a server with SMS_PROVIDER unset/log (the default): the SMS channel MUST report not_configured.
//   KHERJA_BASE=http://localhost:8097/api/v1 KHERJA_DB=/tmp/be-v2.db node test-sos.js
'use strict';
const crypto = require('node:crypto');
const { makeChecker, req, phone, login, adminLogin, makeStaff, rawDb } = require('./test-v2-util');
const { check, done } = makeChecker('SOS TESTS');

(async () => {
  const health = await fetch(require('./test-v2-util').B.replace('/api/v1', '') + '/health').then((r) => r.json());
  const smsIsLog = health.providers.sms.provider === 'log';
  const admin = await adminLogin();
  const user = await login(phone());
  const friend = await login(phone());          // a contact who has the BUBU app
  const stranger = await login(phone());
  const raw = rawDb();
  const now = () => new Date().toISOString();

  // ---- emergency contacts
  const none = await req('GET', '/users/me/emergency-contacts', null, user.token);
  check('GET contacts: empty list, max 5', none.status === 200 && none.json.data.length === 0 && none.json.max === 5);
  const c1 = await req('POST', '/users/me/emergency-contacts', { name: 'Friend', phone: friend.user.phone, relation: 'brother' }, user.token);
  check('POST contact → 201 {id,name,phone,relation}', c1.status === 201 && c1.json.id && c1.json.phone === friend.user.phone && c1.json.relation === 'brother');
  const badPhone = await req('POST', '/users/me/emergency-contacts', { name: 'X', phone: '0555' }, user.token);
  check('invalid phone → 400', badPhone.status === 400);
  const noName = await req('POST', '/users/me/emergency-contacts', { phone: '+33612345678' }, user.token);
  check('missing name → 400', noName.status === 400);
  const dup = await req('POST', '/users/me/emergency-contacts', { name: 'Again', phone: friend.user.phone }, user.token);
  check('duplicate phone → 409', dup.status === 409);
  const ids = [];
  for (let i = 0; i < 4; i++) ids.push((await req('POST', '/users/me/emergency-contacts', { name: 'C' + i, phone: '+3361234567' + i }, user.token)).json.id);
  const sixth = await req('POST', '/users/me/emergency-contacts', { name: 'Six', phone: '+33612345699' }, user.token);
  check('6th contact → 409 (max 5)', sixth.status === 409);
  const foreignDel = await req('DELETE', '/users/me/emergency-contacts/' + ids[0], null, stranger.token);
  check("deleting someone else's contact → 404", foreignDel.status === 404);
  const del1 = await req('DELETE', '/users/me/emergency-contacts/' + ids[0], null, user.token);
  const del2 = await req('DELETE', '/users/me/emergency-contacts', { id: ids[1] }, user.token);
  const list = await req('GET', '/users/me/emergency-contacts', null, user.token);
  check('DELETE by /:id and collection form {id} → 204; 3 contacts left', del1.status === 204 && del2.status === 204 && list.json.data.length === 3);

  // ---- POST /sos
  const evId = crypto.randomUUID();
  const sos = await req('POST', '/sos', { latitude: 36.75, longitude: 3.05, accuracy_m: 12, captured_at: now(), source: 'online', client_event_id: evId }, user.token);
  const ch = Object.fromEntries(((sos.json && sos.json.channels) || []).map((c) => [c.channel, c]));
  check('POST /sos → 201 {id,status:open,channels[3]}', sos.status === 201 && sos.json.status === 'open' && sos.json.channels.length === 3, JSON.stringify(sos.json));
  check('push_contacts queued for the contact who uses BUBU', ch.push_contacts && ch.push_contacts.status === 'queued' && /1 of 3/.test(ch.push_contacts.detail), ch.push_contacts && ch.push_contacts.detail);
  if (smsIsLog) check('SMS_PROVIDER=log → sms_contacts not_configured (never "sent")', ch.sms_contacts && ch.sms_contacts.status === 'not_configured', JSON.stringify(ch.sms_contacts));
  else check('SMS provider configured → sms_contacts queued/failed, never "sent"', ch.sms_contacts && ch.sms_contacts.status !== 'sent');
  check('no channel ever claims "sent"', sos.json.channels.every((c) => c.status !== 'sent'));
  check('admin_queue queued', ch.admin_queue && ch.admin_queue.status === 'queued');
  const fN = await req('GET', '/notifications', null, friend.token);
  check('contact with the app received an in-app SOS notification', (fN.json.data || []).some((n) => n.type === 'sos_contact_alert'));
  const aN = await req('GET', '/notifications', null, admin);
  check('safety staff (super_admin) notified', (aN.json.data || []).some((n) => n.type === 'sos_alert'));
  const replay = await req('POST', '/sos', { captured_at: now(), source: 'online', client_event_id: evId }, user.token);
  check('idempotent on client_event_id: same id, replayed=true, one row', replay.status === 201 && replay.json.id === sos.json.id && replay.json.replayed === true
    && raw.prepare('SELECT COUNT(*) c FROM sos_alerts WHERE client_event_id = ?').get(evId).c === 1);
  check('SOS audit row written', !!raw.prepare("SELECT 1 FROM audit_log WHERE action = 'sos_created' AND target_id = ?").get(sos.json.id));
  for (const [name, body] of [['bad source', { source: 'pigeon' }], ['missing captured_at', { captured_at: undefined }], ['latitude 200', { latitude: 200 }], ['missing client_event_id', { client_event_id: '' }]]) {
    const r = await req('POST', '/sos', { captured_at: now(), source: 'online', client_event_id: crypto.randomUUID(), ...body }, user.token);
    check('validation: ' + name + ' → 400', r.status === 400, 'HTTP ' + r.status);
  }
  const otherRide = await req('POST', '/rides', { pickup: { address_text: 'A' }, dropoff: { address_text: 'B' }, vehicle_type: 'car', payment_method: 'cash' }, stranger.token);
  const foreignRide = await req('POST', '/sos', { captured_at: now(), source: 'online', client_event_id: crypto.randomUUID(), ride_id: otherRide.json.id }, user.token);
  check("ride_id of someone else's ride → 403", foreignRide.status === 403);
  const noContacts = await req('POST', '/sos', { captured_at: now(), source: 'sms_fallback', client_event_id: crypto.randomUUID() }, stranger.token);
  check('user without contacts: contact channels not_configured, admin queue still queued', noContacts.status === 201
    && noContacts.json.channels.find((c) => c.channel === 'push_contacts').status === 'not_configured' && noContacts.json.channels.find((c) => c.channel === 'admin_queue').status === 'queued');

  // ---- owner read / cancel
  const g1 = await req('GET', '/sos/' + sos.json.id, null, user.token);
  const g2 = await req('GET', '/sos/' + sos.json.id, null, stranger.token);
  check('GET /sos/:id owner 200, others 403', g1.status === 200 && g1.json.id === sos.json.id && g2.status === 403);
  const cn = await req('POST', '/sos/' + noContacts.json.id + '/cancel', {}, stranger.token);
  const cn2 = await req('POST', '/sos/' + noContacts.json.id + '/cancel', {}, stranger.token);
  const cnForeign = await req('POST', '/sos/' + sos.json.id + '/cancel', {}, stranger.token);
  check('owner cancel → cancelled; again → 409; non-owner → 403', cn.status === 200 && cn.json.status === 'cancelled' && cn2.status === 409 && cnForeign.status === 403);

  // ---- admin queue + permissions
  const noPerm = await makeStaff(admin, ['stats.view']);
  const viewOnly = await makeStaff(admin, ['safety.view']);
  const manager = await makeStaff(admin, ['safety.view', 'safety.manage']);
  const l0 = await req('GET', '/admin/sos', null, noPerm);
  check('staff without safety.view → 403 on GET /admin/sos', l0.status === 403);
  const l1 = await req('GET', '/admin/sos?status=open', null, viewOnly);
  check('safety.view lists open alerts with user + contacts', l1.status === 200 && l1.json.data.some((a) => a.id === sos.json.id && a.user && a.emergency_contacts.length === 3) && l1.json.data.every((a) => a.status === 'open'));
  const d1 = await req('GET', '/admin/sos/' + sos.json.id, null, viewOnly);
  check('GET /admin/sos/:id with safety.view', d1.status === 200 && d1.json.latitude === 36.75);
  const ack0 = await req('POST', '/admin/sos/' + sos.json.id + '/acknowledge', { note: 'x' }, viewOnly);
  check('safety.view alone cannot acknowledge (403)', ack0.status === 403);
  const ack = await req('POST', '/admin/sos/' + sos.json.id + '/acknowledge', { note: 'calling the user' }, manager);
  check('safety.manage acknowledges → acknowledged (+note)', ack.status === 200 && ack.json.status === 'acknowledged' && ack.json.admin_note === 'calling the user');
  const ackAgain = await req('POST', '/admin/sos/' + sos.json.id + '/acknowledge', {}, manager);
  check('acknowledge twice → 409', ackAgain.status === 409);
  const res = await req('POST', '/admin/sos/' + sos.json.id + '/resolve', { note: 'user safe' }, admin);
  check('resolve → resolved (super_admin)', res.status === 200 && res.json.status === 'resolved' && !!res.json.resolved_at);
  const res2 = await req('POST', '/admin/sos/' + sos.json.id + '/resolve', {}, admin);
  check('resolve twice → 409', res2.status === 409);
  check('admin transitions audited', !!raw.prepare("SELECT 1 FROM audit_log WHERE action = 'sos_acknowledged' AND target_id = ?").get(sos.json.id)
    && !!raw.prepare("SELECT 1 FROM audit_log WHERE action = 'sos_resolved' AND target_id = ?").get(sos.json.id));
  const uN = await req('GET', '/notifications', null, user.token);
  check('user notified of acknowledge + resolve', ['sos_acknowledged', 'sos_resolved'].every((t) => (uN.json.data || []).some((n) => n.type === t)));
  const riderAdmin = await req('GET', '/admin/sos', null, user.token);
  check('a rider cannot read the admin queue (403)', riderAdmin.status === 403);

  // ---- rate limit (10 new alerts / 10 min per user)
  const spam = await login(phone());
  const codes = [];
  for (let i = 0; i < 11; i++) codes.push((await req('POST', '/sos', { captured_at: now(), source: 'online', client_event_id: crypto.randomUUID() }, spam.token)).status);
  check('11th new SOS within 10 min → 429 (first 10 → 201)', codes.slice(0, 10).every((c) => c === 201) && codes[10] === 429, codes.join(','));
  raw.close();
  done();
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
