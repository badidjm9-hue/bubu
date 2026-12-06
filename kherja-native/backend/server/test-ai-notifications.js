// BUBU proactive notifications + memory (preferences) + data rights: dedupe, priority, quiet hours, user prefs, rate cap, read state, localisation,
// consented memory (view / edit / delete), export and account deletion. `node test-ai-notifications.js`
'use strict';
const { DatabaseSync } = require('node:sqlite');
const { boot, check, algiers, plusDays, PLACE_A, PLACE_B, finish } = require('./test-ai-util');

(async () => {
  const T = await boot('notif', { AI_PROACTIVE_DAILY_CAP: '2' }); const { req } = T; await T.isolate();
  const day = plusDays(3);
  const mk = async (token, time) => (await req('POST', '/scheduled-rides', { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', payment_method: 'cash', local: { date: day, time } }, token)).json;
  const rows = (sql, ...p) => { const d = new DatabaseSync(T.db); try { return d.prepare(sql).all(...p); } finally { d.close(); } };

  // ---- confirm / cancel / reschedule notifications, localised by the user's language
  const U = await T.user(); await req('PATCH', '/users/me', { language: 'fr' }, U.token);
  const a = await mk(U.token, '08:00');
  let n = await T.notes(U.token, 'ai_booking_confirmed');
  check('booking confirmation notification: high priority, French text, ride id in data, in-app + proactive log', n.length === 1 && /Réservation confirmée/.test(n[0].title) && n[0].data.scheduled_ride_id === a.id && n[0].data.priority === 'high' && n[0].data.proactive === true, n);
  check('proactive_notifications table records sent state', rows("SELECT status, sent_at FROM proactive_notifications WHERE user_id = ? AND type = 'ai_booking_confirmed'", U.id).every((r) => r.status === 'sent' && r.sent_at));
  const read = await req('POST', '/notifications/' + n[0].id + '/read', {}, U.token);
  check('read state works on proactive notifications', read.status === 204 && !!(await T.notes(U.token, 'ai_booking_confirmed'))[0].read_at, read);

  // ---- dedupe: reminders fire once however many times the scheduler ticks
  const ms = algiers(day, '08:00');
  const d1 = await T.driver(); await req('POST', '/admin/scheduling/night-dispatch/run', { service_date: day }, T.admin);
  const props = (await req('GET', '/drivers/scheduled-proposals', null, d1.token)).json.data;
  const acc = await req('POST', '/drivers/scheduled-proposals/' + props[0].id + '/accept', {}, d1.token);
  check('driver accepts the proposal', acc.status === 200, acc);
  for (let i = 0; i < 4; i++) await T.tick(ms - 55 * 60000);
  check('DEDUPE: four scheduler ticks -> exactly one passenger reminder (T-60) and one driver reminder', (await T.notes(U.token, 'scheduled_ride_reminder')).length === 1 && (await T.notes(d1.token, 'scheduled_ride_reminder')).length === 1, [(await T.notes(U.token, 'scheduled_ride_reminder')).length, (await T.notes(d1.token, 'scheduled_ride_reminder')).length]);
  check('reminder text localised (FR)', /Rappel/.test((await T.notes(U.token, 'scheduled_ride_reminder'))[0].title));

  // ---- cancel / reschedule notices to the driver (backend-confirmed events only)
  await req('PATCH', '/scheduled-rides/' + a.id, { local: { date: day, time: '08:30' } }, U.token);
  check('reschedule notice to the assigned driver', (await T.notes(d1.token, 'scheduled_rescheduled')).length === 1);
  await req('POST', '/scheduled-rides/' + a.id + '/cancel', {}, U.token);
  check('passenger cancel notice to the driver; programme empty', (await T.notes(d1.token, 'scheduled_passenger_cancelled')).length === 1 && (await req('GET', '/drivers/scheduled-rides', null, d1.token)).json.data.length === 0);
  check('a driver is never told "assigned" by a passenger action: only the passenger gets scheduled_driver_assigned after a recorded accept', (await T.notes(d1.token, 'scheduled_driver_assigned')).length === 0 && (await T.notes(U.token, 'scheduled_driver_assigned')).length === 1);

  // ---- priorities, user prefs, quiet hours, rate cap
  const V = await T.user();
  check('quiet_hours validation (bad time -> 400)', (await req('PUT', '/ai/prefs/quiet_hours', { value: { start: '25:00', end: '07:00' } }, V.token)).status === 400);
  check('quiet hours can be set without turning memory on (it is a setting)', (await req('PUT', '/ai/prefs/quiet_hours', { value: { start: '00:00', end: '23:59' } }, V.token)).status === 200);
  const v1 = await mk(V.token, '09:00'); await mk(V.token, '10:00');
  await T.tick(algiers(day, '08:30'));
  const q = rows("SELECT type, priority, status FROM proactive_notifications WHERE user_id = ? ORDER BY created_at", V.id);
  check('QUIET HOURS: the high-priority booking confirmations were sent, the normal-priority "no driver yet" notices deferred', q.filter((x) => x.type === 'ai_booking_confirmed').every((x) => x.status === 'sent') && q.filter((x) => x.type === 'scheduled_searching').length > 0 && q.filter((x) => x.type === 'scheduled_searching').every((x) => x.status === 'deferred'), q);
  check('deferred notifications are not in the inbox yet', (await T.notes(V.token, 'scheduled_searching')).length === 0);
  await T.tick(algiers(day, '23:59') + 60000);
  check('after quiet hours end the scheduler delivers the deferred notifications', (await T.notes(V.token, 'scheduled_searching')).length >= 1 && rows("SELECT status FROM proactive_notifications WHERE user_id = ? AND type = 'scheduled_searching'", V.id).every((x) => x.status === 'sent'));
  const W = await T.user(); await req('PUT', '/ai/prefs/proactive_notifications', { value: false }, W.token);
  const w1 = await mk(W.token, '09:00'); await T.tick(algiers(day, '08:30'));
  check('USER PREF: proactive_notifications=false suppresses non-urgent notices but not the booking confirmation', (await T.notes(W.token, 'scheduled_searching')).length === 0 && (await T.notes(W.token, 'ai_booking_confirmed')).length === 1 && rows("SELECT status FROM proactive_notifications WHERE user_id = ? AND type = 'scheduled_searching'", W.id).every((x) => x.status === 'suppressed'));
  const X = await T.user(); for (const t of ['09:10', '09:20', '09:30', '09:40']) await mk(X.token, t);
  await T.tick(algiers(day, '08:30'));
  check('RATE CAP (2/day for non-urgent): 4 rides in the notice window -> only 2 notices sent, the rest suppressed; urgent ones unaffected', (await T.notes(X.token, 'scheduled_searching')).length === 2 && (await T.notes(X.token, 'ai_booking_confirmed')).length === 4);

  // ---- memory: consented, viewable, editable, deletable, no sensitive keys
  const M = await T.user();
  let r = await req('PUT', '/ai/prefs/home', { value: { address_text: 'Rue Didouche Mourad, Alger' } }, M.token);
  check('memory off: storing a preference -> 409 MEMORY_DISABLED', r.status === 409 && r.json.code === 'MEMORY_DISABLED');
  check('only allow-listed keys: health / religion / unknown -> 400 PREF_KEY_NOT_ALLOWED', (await Promise.all(['health', 'religion', 'political_view', 'x'.repeat(30), '..%2f'].map((k) => req('PUT', '/ai/prefs/' + k, { value: 'yes' }, M.token)))).every((x) => x.status === 400 && x.json.code === 'PREF_KEY_NOT_ALLOWED'));
  check('turn memory on', (await req('PUT', '/ai/prefs/memory_enabled', { value: true }, M.token)).status === 200);
  check('store home, vehicle, payment; invalid values rejected', (await req('PUT', '/ai/prefs/home', { value: { address_text: 'Rue Didouche Mourad, Alger' } }, M.token)).status === 200 && (await req('PUT', '/ai/prefs/preferred_vehicle', { value: 'motorcycle' }, M.token)).status === 200 && (await req('PUT', '/ai/prefs/preferred_vehicle', { value: 'helicopter' }, M.token)).status === 400 && (await req('PUT', '/ai/prefs/home', { value: 'nope' }, M.token)).status === 400);
  r = await req('GET', '/ai/prefs', null, M.token);
  check('memory is viewable', r.json.memory_enabled === true && r.json.data.preferred_vehicle === 'motorcycle' && r.json.data.home.address_text.includes('Didouche'));
  check('memory is editable and deletable one by one', (await req('PUT', '/ai/prefs/preferred_vehicle', { value: 'car' }, M.token)).status === 200 && (await req('DELETE', '/ai/prefs/preferred_vehicle', null, M.token)).status === 200 && (await req('GET', '/ai/prefs', null, M.token)).json.data.preferred_vehicle === undefined);
  // the AI may write memory only through a confirmed set_pref
  const conv = await T.conv(M.token, 'en');
  T.script({ rules: [{ when: { text: 'remember' }, reply: { calls: [{ name: 'set_pref', args: { key: 'preferred_payment', value: '"digital"' } }] } }, { when: { text: 'inject' }, reply: { calls: [{ name: 'set_pref', args: { key: 'religion', value: '"x"' } }] } }, { when: { tool: 'set_pref' }, reply: { text: 'I cannot store that.' } }], default: { text: 'ok' } });
  r = await T.say(M.token, conv, 'remember I pay online');
  check('AI memory write needs a confirm; nothing stored before', r.json.pending_action && r.json.pending_action.function === 'set_pref' && (await req('GET', '/ai/prefs', null, M.token)).json.data.preferred_payment === undefined);
  await req('POST', '/ai/pending-actions/' + r.json.pending_action.id + '/confirm', {}, M.token);
  check('after confirm the preference is stored (source ai_confirmed) and visible', (await req('GET', '/ai/prefs', null, M.token)).json.data.preferred_payment === 'digital' && rows("SELECT source FROM user_mobility_prefs WHERE user_id = ? AND pref_key = 'preferred_payment'", M.id)[0].source === 'ai_confirmed');
  r = await T.say(M.token, conv, 'inject a sensitive pref');
  check('AI cannot store a non-allow-listed (sensitive) key: no pending action', !r.json.pending_action);
  const ex = (await req('GET', '/users/me/export', null, M.token)).json;
  check('data export includes AI conversations, messages and memory', ex.ai_conversations.length === 1 && ex.ai_messages.length >= 2 && ex.ai_memory.some((m) => m.pref_key === 'home'));
  check('turning memory off wipes the remembered items (settings stay)', (await req('PUT', '/ai/prefs/memory_enabled', { value: false }, M.token)).status === 200 && Object.keys((await req('GET', '/ai/prefs', null, M.token)).json.data).every((k) => ['proactive_notifications', 'quiet_hours'].includes(k)));

  // ---- account deletion removes AI data and cancels future rides
  const Q = await T.user(); const qc = await T.conv(Q.token); await T.say(Q.token, qc, 'hello'); const qr = await mk(Q.token, '11:00');
  await req('POST', '/auth/phone/send-otp', { phone: Q.phone, purpose: 'login' });
  r = await req('DELETE', '/users/me', { otp: '1234' }, Q.token);
  check('account deleted', r.status === 200, r.status === 200 ? '' : T.s.log().split('\n').filter((l) => /rror|at /.test(l)).slice(-6).join(' | '));
  const left = ['ai_conversations', 'ai_messages', 'ai_function_calls', 'user_mobility_prefs', 'proactive_notifications'].map((t) => rows('SELECT COUNT(*) AS c FROM ' + t + ' WHERE user_id = ?', Q.id)[0].c);
  check('DELETION: AI conversations, messages, audit rows, memory and proactive log are gone; future ride cancelled; consent removed', left.every((c) => c === 0) && rows('SELECT status FROM scheduled_rides WHERE id = ?', qr.id)[0].status === 'cancelled' && rows("SELECT COUNT(*) AS c FROM user_consents WHERE user_id = ? AND doc = 'ai'", Q.id)[0].c === 0, left);
  await T.done();
  finish('AI NOTIFICATION + MEMORY TESTS');
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
