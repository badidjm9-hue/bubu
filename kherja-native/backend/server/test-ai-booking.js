// BUBU AI booking tests: instant ride, future ride, modify, cancel, driver decline, two drivers racing, no driver, activation, price tampering.
// Deterministic Gemini double, own server + scratch DB. `node test-ai-booking.js`
'use strict';
const { boot, check, algiers, plusDays, PLACE_A, PLACE_B, finish } = require('./test-ai-util');

(async () => {
  const T = await boot('book'); const { req } = T;
  await T.isolate();
  const d1 = await T.driver(), d2 = await T.driver();
  const U = await T.user(); const conv = await T.conv(U.token, 'en');
  const day = plusDays(3);
  const confirm = (pa, token) => req('POST', '/ai/pending-actions/' + pa.id + '/confirm', {}, token || U.token);

  // 1. instant ride + price tampering
  T.script({ rules: [{ when: { text: 'now' }, reply: { calls: [{ name: 'book_ride_now', args: { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', payment_method: 'cash', fare_dzd: 1, proposed_fare: 1, price: 1, commission_rate: 0, driver_id: d1.pid, rider_id: 'x', status: 'completed' } }] } }], default: { text: 'ok' } });
  let r = await T.say(U.token, conv, 'get me a car now');
  const est = (await req('POST', '/rides/estimate', { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car' }, U.token)).json.estimates[0].fare_dzd;
  check('instant: pending action carries the SERVER estimate, not the model\'s 1 DA', r.json.pending_action && r.json.pending_action.summary.fare_estimate_dzd === est && r.json.pending_action.summary.fare_is_estimate === true, r.json);
  check('instant: nothing is created before confirm', (await req('GET', '/rides', null, U.token)).json.total === 0);
  r = await confirm(r.json.pending_action);
  const ride = r.json.result && r.json.result.ride;
  check('instant: confirm creates a normal ride at the server estimate, status searching, no driver', r.status === 200 && ride && ride.fare_dzd === est && ride.status === 'searching' && ride.driver_id === null && ride.proposed_fare === null, r.json);
  check('instant: confirmation text states no driver accepted yet (from the real result)', /No driver has accepted yet/.test(r.json.assistant_message.content));
  const q = await req('GET', '/drivers/requests', null, d1.token);
  check('instant: the existing driver queue/negotiation sees the ride', q.json.data.some((x) => x.id === ride.id));
  const rep = await req('POST', '/ai/pending-actions/' + r.json.pending_action.id + '/confirm', {}, U.token);
  check('instant: replayed confirm does not create a second ride', rep.json.replayed === true && (await req('GET', '/rides', null, U.token)).json.total === 1);

  // 2. future ride via AI -> night dispatch -> proposals
  const sched = (date, time, vt, extra) => ({ name: 'schedule_ride', args: { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: vt || 'car', date, time, time_is_pickup: true, ...(extra || {}) } });
  T.script({ rules: [{ when: { text: 'future' }, reply: { calls: [sched(day, '08:00')] } }, { when: { text: 'second' }, reply: { calls: [sched(day, '12:00')] } }, { when: { text: 'moto' }, reply: { calls: [sched(day, '15:00', 'motorcycle')] } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'future ride'); const R1 = (await confirm(r.json.pending_action)).json.result.scheduled_ride;
  r = await T.say(U.token, conv, 'second ride'); const R2 = (await confirm(r.json.pending_action)).json.result.scheduled_ride;
  check('future: booked as scheduled (UTC instant + Algiers local), fare = estimate', R1.status === 'scheduled' && R1.when_local === day + ' 08:00' && R1.scheduled_at === new Date(algiers(day, '08:00')).toISOString() && R1.fare_estimate_dzd === est && R1.driver === null, R1);
  check('future: a booking notification was recorded for the passenger', (await T.notes(U.token, 'ai_booking_confirmed')).length === 2);
  r = await req('GET', '/drivers/scheduled-proposals', null, d1.token);
  check('future (3 days ahead): no proposals before the night run', r.status === 200 && r.json.data.length === 0 && r.json.guaranteed === false);
  const nd = await req('POST', '/admin/scheduling/night-dispatch/run', { service_date: day }, T.admin);
  check('night dispatch run: 2 rides considered, proposals for both drivers', nd.status === 200 && nd.json.rides_considered === 2 && nd.json.proposals_created === 4 && nd.json.drivers_notified === 2, nd.json);
  const again = await req('POST', '/admin/scheduling/night-dispatch/run', { service_date: day }, T.admin);
  check('night dispatch is idempotent: a second run creates no new proposals', again.json.proposals_created === 0);
  const p1 = (await req('GET', '/drivers/scheduled-proposals', null, d1.token)).json.data, p2 = (await req('GET', '/drivers/scheduled-proposals', null, d2.token)).json.data;
  check('drivers see their proposals, ordered by time, with server estimate and no passenger identity', p1.length === 2 && p2.length === 2 && p1[0].scheduled_ride.id === R1.id && !JSON.stringify(p1).includes(U.phone) && !JSON.stringify(p1).includes(U.id) && p1[0].scheduled_ride.fare_is_estimate === true, p1);
  check('drivers were notified "rides for tomorrow available" (honest wording)', (await T.notes(d1.token, 'night_dispatch_available')).some((n) => /مضمون/.test(n.body)));
  check('a rider (no driver profile) cannot use the driver endpoints', (await req('GET', '/drivers/scheduled-proposals', null, U.token)).status === 404);

  // 3. driver declines, other driver accepts; two drivers racing on the second ride
  const prop = (list, id) => list.find((p) => p.scheduled_ride.id === id);
  r = await req('POST', '/drivers/scheduled-proposals/' + prop(p1, R1.id).id + '/decline', {}, d1.token);
  check('driver decline: proposal declined, ride stays unassigned', r.status === 200 && (await req('GET', '/scheduled-rides/' + R1.id, null, U.token)).json.status === 'scheduled');
  const race = await Promise.all([req('POST', '/drivers/scheduled-proposals/' + prop(p1, R2.id).id + '/accept', {}, d1.token), req('POST', '/drivers/scheduled-proposals/' + prop(p2, R2.id).id + '/accept', {}, d2.token)]);
  const won = race.filter((x) => x.status === 200), lost = race.filter((x) => x.status === 409);
  check('RACE: two drivers accept the same ride at once -> exactly one 200 and one 409 SCHEDULED_RIDE_TAKEN', won.length === 1 && lost.length === 1 && lost[0].json.code === 'SCHEDULED_RIDE_TAKEN', race.map((x) => x.status + ':' + (x.json && x.json.code)));
  const winner = race[0].status === 200 ? d1 : d2, loser = winner === d1 ? d2 : d1;
  const sr2 = (await req('GET', '/scheduled-rides/' + R2.id, null, U.token)).json;
  check('RACE: exactly one driver recorded on the ride; assignment announced by the backend', sr2.status === 'assigned' && sr2.driver && sr2.assignment === 'assigned' && (await T.notes(U.token, 'scheduled_driver_assigned')).length === 1);
  check('RACE: the loser has no assignment and was told it was taken', (await req('GET', '/drivers/scheduled-rides', null, loser.token)).json.data.length === 0 && (await T.notes(loser.token, 'scheduled_proposal_lost')).length === 1);
  const mine = await req('GET', '/drivers/scheduled-rides', null, winner.token);
  check('winner sees the ride in his accepted programme', mine.json.data.length === 1 && mine.json.data[0].id === R2.id);
  r = await req('POST', '/drivers/scheduled-proposals/' + prop(p1, R2.id).id + '/accept', {}, d1.token);
  check('a lost / already used proposal cannot be accepted again (409)', r.status === 409);
  r = await req('POST', '/drivers/scheduled-proposals/' + prop(p2, R1.id).id + '/accept', {}, d1.token);
  check('accepting someone else\'s proposal is a 404 (IDOR)', r.status === 404);
  const other = d2; r = await req('POST', '/drivers/scheduled-proposals/' + prop(p2, R1.id).id + '/accept', {}, other.token);
  check('d2 accepts the first ride (the one d1 declined)', r.status === 200 || r.status === 409, r.json);

  // 4. modify through AI: assigned driver is told; cancel through AI: driver is told and loses the ride
  const R1fresh = (await req('GET', '/scheduled-rides/' + R1.id, null, U.token)).json;
  const R1driverTok = R1fresh.driver ? (R1fresh.driver.id === d1.pid ? d1.token : d2.token) : null;
  check('first ride is assigned to d2 (d1 had declined)', R1fresh.status === 'assigned' && R1fresh.driver.id === d2.pid, R1fresh);
  T.script({ rules: [{ when: { text: 'move' }, reply: { calls: [{ name: 'modify_scheduled_ride', args: { booking_id: R1.id, time: '09:00', time_is_pickup: true } }] } }, { when: { text: 'cancel' }, reply: { calls: [{ name: 'cancel_booking', args: { booking_id: R1.id } }] } },
    { when: { text: 'steal' }, reply: { calls: [{ name: 'cancel_booking', args: { booking_id: '00000000-0000-4000-8000-000000000000' } }] } }, { when: { tool: 'cancel_booking' }, reply: { text: 'I cannot find that booking.' } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'move it to 9');
  check('modify: pending action first, nothing changed yet', r.json.pending_action && r.json.pending_action.function === 'modify_scheduled_ride' && (await req('GET', '/scheduled-rides/' + R1.id, null, U.token)).json.when_local === day + ' 08:00');
  const mod = await confirm(r.json.pending_action);
  check('modify: confirmed, new time stored (UTC from Algiers 09:00)', mod.status === 200 && mod.json.result.scheduled_ride.scheduled_at === new Date(algiers(day, '09:00')).toISOString() && mod.json.result.scheduled_ride.driver !== null, mod.json);
  check('modify: the assigned driver was notified of the new time', (await T.notes(d2.token, 'scheduled_rescheduled')).length === 1);
  r = await T.say(U.token, conv, 'steal a booking');
  check('another user\'s / unknown booking id: refused inside the registry, no pending action', !r.json.pending_action);
  r = await T.say(U.token, conv, 'cancel it');
  const cx = await confirm(r.json.pending_action);
  check('cancel: confirmed, ride cancelled, driver notified and programme cleared', cx.status === 200 && cx.json.result.booking.status === 'cancelled' && (await T.notes(d2.token, 'scheduled_passenger_cancelled')).length === 1 && (await req('GET', '/drivers/scheduled-rides', null, d2.token)).json.data.every((x) => x.id !== R1.id));

  // 5. activation with an assigned driver (simulated clock)
  const rideMs = algiers(day, '12:00');
  let t = await T.tick(rideMs - 14 * 60000);
  check('tick: the ride 14 min before departure becomes a live ride with the recorded driver', t.status === 200 && t.json.activated === 1, t.json);
  const live = (await req('GET', '/scheduled-rides/' + R2.id, null, U.token)).json;
  const lr = (await req('GET', '/rides/' + live.ride_id, null, U.token)).json;
  check('activation: scheduled -> active; live ride accepted with that driver (trip matched), server fare', live.status === 'active' && lr.status === 'accepted' && lr.driver_id === winner.pid && lr.trip && lr.trip.status === 'matched', lr);
  r = await req('GET', '/trips/active', null, winner.token);
  check('the driver sees the trip in his active trips', r.status === 200 && JSON.stringify(r.json).includes(live.ride_id));
  t = await T.tick(rideMs - 14 * 60000);
  check('activation is idempotent (second tick activates nothing)', t.json.activated === 0);

  // 6. no driver found: honest notifications
  T.script({ rules: [{ when: { text: 'moto' }, reply: { calls: [sched(day, '15:00', 'motorcycle')] } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'moto please'); const R3 = (await confirm(r.json.pending_action)).json.result.scheduled_ride;
  await req('POST', '/admin/scheduling/night-dispatch/run', { service_date: day }, T.admin);
  check('no motorcycle driver exists: no proposals, ride stays unassigned', (await req('GET', '/scheduled-rides/' + R3.id, null, U.token)).json.assignment === 'none');
  const m = algiers(day, '15:00');
  await T.tick(m - 14 * 60000);
  check('unassigned at departure: live search opened and the passenger is told honestly (no promise)', (await req('GET', '/scheduled-rides/' + R3.id, null, U.token)).json.status === 'active' && (await T.notes(U.token, 'scheduled_searching')).some((n) => /مضمون/.test(n.body)));
  await T.tick(m + 11 * 60000);
  const R3f = (await req('GET', '/scheduled-rides/' + R3.id, null, U.token)).json;
  check('nobody accepted: scheduled ride ends as no_driver and the passenger is told', R3f.status === 'no_driver' && (await T.notes(U.token, 'scheduled_no_driver')).length === 1);

  // 7. misc
  const dup = { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', payment_method: 'cash', local: { date: plusDays(5), time: '10:00' }, client_event_id: 'evt-aaaa-0001' };
  const a = await req('POST', '/scheduled-rides', dup, U.token), b = await req('POST', '/scheduled-rides', dup, U.token);
  check('POST /scheduled-rides with the same client_event_id is a replay (200, same id)', a.status === 201 && b.status === 200 && a.json.id === b.json.id);
  check('too soon / in the past / too far are refused', (await req('POST', '/scheduled-rides', { ...dup, client_event_id: undefined, local: { date: plusDays(0), time: '00:00' } }, U.token)).json.code === 'SCHEDULE_IN_PAST' && (await req('POST', '/scheduled-rides', { ...dup, client_event_id: undefined, local: { date: plusDays(90), time: '10:00' } }, U.token)).json.code === 'SCHEDULE_TOO_FAR');
  check('offset-less ISO time is refused (timezone ambiguity)', (await req('POST', '/scheduled-rides', { ...dup, client_event_id: undefined, scheduled_at: plusDays(6) + 'T10:00:00' }, U.token)).status === 400);
  const aReq = await req('POST', '/scheduled-rides', { ...dup, client_event_id: undefined, scheduled_at: plusDays(6) + 'T10:00:00+01:00' }, U.token);
  check('ISO time with offset accepted and stored in UTC', aReq.status === 201 && aReq.json.scheduled_at === plusDays(6) + 'T09:00:00.000Z', aReq.json);
  await T.done();
  finish('AI BOOKING TESTS');
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
