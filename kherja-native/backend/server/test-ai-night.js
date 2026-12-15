// BUBU NIGHT DISPATCH + pre-assignment tests: many rides, many drivers, matching rules (vehicle, zone, women-only, commission, time conflicts),
// single / bundle accept (all-or-nothing, partial), races, driver cancel -> replacement, ready-check, scheduler-triggered run.
// `node test-ai-night.js` (own server + scratch DB)
'use strict';
const { boot, check, algiers, plusDays, PLACE_A, PLACE_B, finish } = require('./test-ai-util');

(async () => {
  const T = await boot('night'); const { req } = T; await T.isolate();
  const day = plusDays(2);
  const A = await T.driver({ lat: 36.745, lng: 3.041 }), B = await T.driver(), C = await T.driver({ type: 'motorcycle' }), Z = await T.driver({ wilaya: 'Oran' }), K = await T.driver(), F = await T.driver({ online: false });
  const P1 = await T.user(), P2 = await T.user();
  // women-driver option: passenger P2 and driver F are female; F is verified by staff
  await req('PATCH', '/users/me', { gender: 'female' }, P2.token); await req('PATCH', '/users/me', { gender: 'female' }, F.token);
  check('staff verifies the woman driver (documents already approved)', (await req('PATCH', '/admin/drivers/' + F.pid + '/gender', { verified: true }, T.admin)).status === 200);
  // K: commission overdue -> must never receive work
  const raw = T.open(); const t0 = new Date().toISOString();
  raw.prepare("INSERT INTO commission_settlements (id, driver_id, week_start, week_end, due_dzd, paid_dzd, status, due_date, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)").run('00000000-0000-4000-8000-0000000000aa', K.pid, '2026-10-05', '2026-10-11', 900, 0, 'overdue', '2026-10-14', t0, t0); raw.close();
  // wallet V3: the block that matters now is an empty prepaid wallet (the overdue weekly settlement above no longer blocks rides, K is drained below)
  check('K is funded at first: an old overdue weekly settlement does NOT block him', (await req('GET', '/drivers/requests', null, K.token)).json.commission_blocked === false);
  await T.fund(K.pid, -3125);
  check('driver K is wallet-blocked (balance 0)', (await req('GET', '/drivers/requests', null, K.token)).json.commission_blocked === true);

  const mk = async (token, time, o) => { const r = await req('POST', '/scheduled-rides', { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', payment_method: 'cash', local: { date: day, time }, ...(o || {}) }, token); if (r.status !== 201) throw new Error('create ' + JSON.stringify(r.json)); return r.json; };
  const r1 = await mk(P1.token, '07:00'), r2 = await mk(P1.token, '09:00'), r3 = await mk(P1.token, '09:20'), r4 = await mk(P1.token, '12:00');
  const r5 = await mk(P1.token, '10:00', { vehicle_type: 'motorcycle' }), r6 = await mk(P1.token, '11:00', { pickup: { ...PLACE_A, wilaya: 'Oran' } }), r7 = await mk(P2.token, '13:00', { prefer_female_driver: true });
  const r8 = await mk(P1.token, '14:00'), r9 = await mk(P1.token, '16:00');
  check('rides 2 days ahead: no proposals before the night run', (await req('GET', '/drivers/scheduled-proposals', null, A.token)).json.data.length === 0);

  // ---- the scheduler (not the admin button) triggers the night run at the configured hour of the evening before
  let t = await T.tick(algiers(plusDays(1), '19:30'));
  check('before the dispatch hour (20:00 Algiers) nothing runs', t.json.night === null);
  t = await T.tick(algiers(plusDays(1), '20:05'));
  check('at 20:05 the scheduler runs night dispatch for tomorrow\'s rides (9 rides)', t.json.night && t.json.night.service_date === day && t.json.night.rides_considered === 9 && t.json.night.proposals_created > 9, t.json);
  t = await T.tick(algiers(plusDays(1), '20:20'));
  check('it runs once per service date', t.json.night === null);

  const props = async (d) => (await req('GET', '/drivers/scheduled-proposals', null, d.token)).json.data;
  const ids = (list) => list.map((p) => p.scheduled_ride.id);
  const pA = await props(A), pB = await props(B), pC = await props(C), pZ = await props(Z), pK = await props(K), pF = await props(F);
  check('matching: motorcycle driver only gets the motorcycle ride', ids(pC).join() === r5.id);
  check('matching: zone — only the Oran driver gets the Oran pickup, car drivers in Alger do not', ids(pZ).includes(r6.id) && !ids(pA).includes(r6.id) && !ids(pB).includes(r6.id));
  check('matching: women-only ride goes to the verified woman driver only', ids(pF).includes(r7.id) && !ids(pA).includes(r7.id) && !ids(pB).includes(r7.id) && !ids(pZ).includes(r7.id));
  check('matching: a wallet-blocked driver gets nothing', pK.length === 0);
  check('matching: car drivers in Alger A and B both get the ordinary car rides', [r1, r2, r3, r4, r8, r9].every((r) => ids(pA).includes(r.id) && ids(pB).includes(r.id)));
  check('proposals carry the server estimate, never a guarantee', pA.every((p) => p.scheduled_ride.fare_is_estimate === true && typeof p.scheduled_ride.fare_estimate_dzd === 'number') && (await req('GET', '/drivers/scheduled-proposals', null, A.token)).json.guaranteed === false);
  check('drivers got ONE "rides available tomorrow" notification each (grouped)', (await T.notes(A.token, 'night_dispatch_available')).length === 1 && (await T.notes(C.token, 'night_dispatch_available')).length === 1 && (await T.notes(K.token, 'night_dispatch_available')).length === 0);
  const pid = (list, r) => list.find((p) => p.scheduled_ride.id === r.id).id;

  // ---- bundles: all-or-nothing, conflicts inside the set
  let r = await req('POST', '/drivers/scheduled-proposals/accept-bundle', { proposal_ids: [pid(pB, r2), pid(pB, r3)] }, B.token);
  check('bundle with two overlapping rides -> 409 SCHEDULE_CONFLICT and NOTHING assigned', r.status === 409 && r.json.code === 'SCHEDULE_CONFLICT' && (await req('GET', '/scheduled-rides/' + r2.id, null, P1.token)).json.status === 'scheduled' && (await req('GET', '/scheduled-rides/' + r3.id, null, P1.token)).json.status === 'scheduled', r.json);
  r = await req('POST', '/drivers/scheduled-proposals/accept-bundle', { proposal_ids: [pid(pB, r2), pid(pB, r3)], allow_partial: true }, B.token);
  check('allow_partial: the earliest is kept, the clashing one is reported', r.status === 200 && r.json.accepted.length === 1 && r.json.accepted[0].id === r2.id && r.json.rejected[0].reason === 'time_conflict', r.json);
  check('passenger told by the backend that a driver is assigned', (await T.notes(P1.token, 'scheduled_driver_assigned')).length === 1);
  check('the driver is told which of his proposals clash with his programme (r3 vs r2)', ((await props(B)).find((p) => p.scheduled_ride.id === r3.id) || {}).conflicts.join() === r2.id);
  r = await req('POST', '/drivers/scheduled-proposals/' + pid(pB, r3) + '/accept', {}, B.token);
  check('single accept that clashes with the driver\'s accepted programme -> 409 SCHEDULE_CONFLICT', r.status === 409 && r.json.code === 'SCHEDULE_CONFLICT', r.json);
  r = await req('POST', '/drivers/scheduled-proposals/accept-bundle', { proposal_ids: [pid(pA, r1), pid(pA, r2), pid(pA, r4)] }, A.token);
  check('bundle containing a ride B already took -> 409 and the free ones stay free (atomic rollback)', r.status === 409 && r.json.code === 'SCHEDULED_RIDE_TAKEN' && (await req('GET', '/scheduled-rides/' + r1.id, null, P1.token)).json.status === 'scheduled' && (await req('GET', '/scheduled-rides/' + r4.id, null, P1.token)).json.status === 'scheduled', r.json);
  r = await req('POST', '/drivers/scheduled-proposals/accept-bundle', { proposal_ids: [pid(pA, r1), pid(pA, r4), pid(pA, r3)] }, A.token);
  check('bundle of three compatible rides accepted in one atomic step', r.status === 200 && r.json.accepted.length === 3 && r.json.confirmed_by_backend === true, r.json);
  check('driver gets ONE programme summary (backend-confirmed)', (await T.notes(A.token, 'scheduled_programme_accepted')).length === 1 && /3/.test((await T.notes(A.token, 'scheduled_programme_accepted'))[0].body));
  const prog = (await req('GET', '/drivers/scheduled-rides', null, A.token)).json.data;
  check('accepted programme lists the 3 rides in time order', prog.length === 3 && prog.map((x) => x.id).join() === [r1, r3, r4].map((x) => x.id).join());
  check('the losers of the accepted rides were told "ride taken"', (await T.notes(B.token, 'scheduled_proposal_lost')).length >= 2);

  // ---- race: three drivers accept the same two-ride bundle at once
  const pB2 = await props(B), pF2 = await props(F), pA2 = await props(A);
  const race = await Promise.all([A, B, F].map((d, i) => req('POST', '/drivers/scheduled-proposals/accept-bundle', { proposal_ids: [pid([pA2, pB2, pF2][i], r8), pid([pA2, pB2, pF2][i], r9)] }, d.token)));
  check('RACE: three drivers accept the same bundle at once -> exactly one 200, the rest 409', race.filter((x) => x.status === 200).length === 1 && race.filter((x) => x.status === 409).length === 2, race.map((x) => x.status));
  const s8 = (await req('GET', '/scheduled-rides/' + r8.id, null, P1.token)).json, s9 = (await req('GET', '/scheduled-rides/' + r9.id, null, P1.token)).json;
  check('RACE: both rides have the same single driver (no double assignment, no split bundle)', s8.driver && s9.driver && s8.driver.id === s9.driver.id);

  // ---- driver cancels -> replacement search, honest notifications
  r = await req('POST', '/drivers/scheduled-rides/' + r1.id + '/cancel', { reason: 'sick' }, A.token);
  check('driver cancel: ride released, replacement proposals sent', r.status === 200 && r.json.status === 'released' && r.json.replacement_proposals >= 1, r.json);
  const s1 = (await req('GET', '/scheduled-rides/' + r1.id, null, P1.token)).json;
  check('after the cancel the ride is unassigned again and the passenger was told honestly (not guaranteed)', s1.status === 'scheduled' && s1.driver === null && (await T.notes(P1.token, 'scheduled_driver_lost')).some((n) => /مضمون/.test(n.body)));
  check('replacement candidates were notified; the cancelling driver is never re-proposed', (await T.notes(B.token, 'scheduled_replacement_needed')).length + (await T.notes(F.token, 'scheduled_replacement_needed')).length >= 1 && !(await props(A)).some((p) => p.scheduled_ride.id === r1.id));
  const pBr = await props(B); const rep = pBr.find((p) => p.scheduled_ride.id === r1.id);
  r = await req('POST', '/drivers/scheduled-proposals/' + rep.id + '/accept', {}, B.token);
  check('replacement driver accepts -> ride assigned to him again, passenger notified', r.status === 200 && (await req('GET', '/scheduled-rides/' + r1.id, null, P1.token)).json.driver !== null && (await T.notes(P1.token, 'scheduled_driver_assigned')).length >= 2);
  // no replacement possible: the only motorcycle driver cancels
  r = await req('POST', '/drivers/scheduled-proposals/' + pid(pC, r5) + '/accept', {}, C.token);
  r = await req('POST', '/drivers/scheduled-rides/' + r5.id + '/cancel', {}, C.token);
  check('no replacement available: passenger gets an honest "no replacement yet" (and no driver is claimed)', r.status === 200 && r.json.replacement_proposals === 0 && (await T.notes(P1.token, 'scheduled_no_replacement')).length === 1 && (await req('GET', '/scheduled-rides/' + r5.id, null, P1.token)).json.driver === null);
  check('cancelling a ride that is not yours -> 404; cancelling twice -> 404', (await req('POST', '/drivers/scheduled-rides/' + r2.id + '/cancel', {}, A.token)).status === 404 && (await req('POST', '/drivers/scheduled-rides/' + r1.id + '/cancel', {}, A.token)).status === 404);

  // ---- passenger reschedules a ride whose driver then conflicts -> released with notices
  r = await req('PATCH', '/scheduled-rides/' + r4.id, { local: { date: day, time: '09:05' } }, P1.token);
  const s4 = r.json;
  check('reschedule onto a time that clashes with the driver\'s other ride: driver released, passenger told, driver told', r.status === 200 && s4.status === 'scheduled' && s4.driver === null && (await T.notes(A.token, 'scheduled_assignment_lost')).length >= 1);

  // ---- reminders and ready-check on the simulated clock
  const r2ms = algiers(day, '09:00');
  const forR2 = async (tok, type) => (await T.notes(tok, type)).filter((n) => JSON.stringify(n.data || '').includes(r2.id));
  await T.tick(r2ms - 100 * 60000);
  check('T-100 min: driver reminder for that ride sent once', (await forR2(B.token, 'scheduled_ride_reminder')).length === 1);
  await T.tick(r2ms - 44 * 60000);
  check('T-44 min: ready-check sent to the driver, passenger reminder at T-60 window', (await forR2(B.token, 'scheduled_ready_check')).length === 1 && (await T.notes(P1.token, 'scheduled_ride_reminder')).length >= 1);
  r = await req('POST', '/drivers/scheduled-rides/' + r2.id + '/ready', {}, B.token);
  await T.tick(r2ms - 29 * 60000); await T.tick(r2ms - 29 * 60000);
  check('driver confirms ready; no second ready-check; reminders are deduplicated on repeated ticks', r.status === 200 && (await forR2(B.token, 'scheduled_ready_check')).length === 1 && (await forR2(B.token, 'scheduled_ride_reminder')).length === 1 && (await req('GET', '/scheduled-rides/' + r2.id, null, P1.token)).json.driver_ready === true);
  check('ready on a ride that is not yours -> 404', (await req('POST', '/drivers/scheduled-rides/' + r2.id + '/ready', {}, A.token)).status === 404);
  await T.done();
  finish('AI NIGHT DISPATCH TESTS');
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
