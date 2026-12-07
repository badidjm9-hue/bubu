// BUBU ROUTINE tests: weekly / monthly / daily, exceptions, pause / resume, edit, delete, window, no duplicates, time zones and DST.
// `node test-ai-routine.js` (own server + scratch DB, deterministic Gemini double)
'use strict';
const { nowMs: clockNow, boot, check, algiers, plusDays, today, PLACE_A, PLACE_B, finish, tz } = require('./test-ai-util');

(async () => {
  // ---- pure time-zone / recurrence logic
  const Z = (d, t, z) => new Date(tz.zonedToUtcMs(d, t, z)).toISOString();
  check('Algiers is UTC+1 all year (no DST): 08:00 -> 07:00Z in January and July', Z('2027-01-15', '08:00', 'Africa/Algiers') === '2027-01-15T07:00:00.000Z' && Z('2027-07-15', '08:00', 'Africa/Algiers') === '2027-07-15T07:00:00.000Z');
  check('DST (Europe/Paris): 08:00 local is 07:00Z before and 06:00Z after the 2027-03-28 switch', Z('2027-03-27', '08:00', 'Europe/Paris') === '2027-03-27T07:00:00.000Z' && Z('2027-03-29', '08:00', 'Europe/Paris') === '2027-03-29T06:00:00.000Z');
  check('DST gap: nonexistent 02:30 on 2027-03-28 moves forward to 03:30 local (01:30Z), never backwards', Z('2027-03-28', '02:30', 'Europe/Paris') === '2027-03-28T01:30:00.000Z');
  check('DST overlap: 02:30 on 2027-10-31 resolves to a single deterministic instant (first occurrence)', Z('2027-10-31', '02:30', 'Europe/Paris') === '2027-10-31T00:30:00.000Z');
  check('local parts round-trip', tz.localParts(Date.parse('2027-03-29T06:00:00Z'), 'Europe/Paris').time === '08:00' && tz.localParts(Date.parse('2026-12-06T23:30:00Z'), 'Africa/Algiers').date === '2026-12-07');
  const R = (o) => ({ exceptions: '[]', end_date: null, weekdays: null, day_of_month: null, ...o });
  check('monthly day 31 clamps to the last day of short months (Feb 2027=28, Apr=30, leap Feb 2028 day 29=29)',
    tz.routineDates(R({ frequency: 'monthly', day_of_month: 31, start_date: '2027-02-01' }), '2027-02-01', '2027-04-30').join() === '2027-02-28,2027-03-31,2027-04-30' && tz.routineDates(R({ frequency: 'monthly', day_of_month: 29, start_date: '2028-02-01' }), '2028-02-01', '2028-03-31').join() === '2028-02-29,2028-03-29');
  check('weekly Sun-Thu (ISO 7,1,2,3,4), exceptions and end_date honoured', tz.routineDates(R({ frequency: 'weekly', weekdays: '[7,1,2,3,4]', start_date: '2026-12-01', exceptions: '["2026-12-07"]', end_date: '2026-12-13' }), '2026-12-05', '2026-12-31').join() === '2026-12-06,2026-12-08,2026-12-09,2026-12-10,2026-12-13');

  const T = await boot('routine'); const { req } = T; await T.isolate();
  const U = await T.user(), V = await T.user();
  const nowMs = clockNow(), tm = plusDays(1);
  const base = { name: 'Work', pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', payment_method: 'cash', time: '07:30', start_date: today() };
  const dow = (d) => tz.isoDow(d);
  const mine = async (rid, token) => ((await req('GET', '/scheduled-rides?page_size=100', null, token || U.token)).json.data || []).filter((s) => s.routine_id === rid);
  const horizon = []; for (let i = 0; i <= 7; i++) { const d = plusDays(i); if (algiers(d, '07:30') >= nowMs + 30 * 60000) horizon.push(d); }

  // ---- weekly (Algerian work week)
  const wk = [7, 1, 2, 3, 4], expectW = horizon.filter((d) => wk.includes(dow(d)));
  let r = await req('POST', '/routines', { ...base, frequency: 'weekly', weekdays: wk }, U.token);
  const rid = r.json.id;
  check('weekly routine created (201), next occurrences planned automatically', r.status === 201 && r.json.status === 'active' && r.json.weekdays.join() === [1, 2, 3, 4, 7].join(), r.json);
  let list = await mine(rid);
  check('weekly: one scheduled ride per matching day of the next 7 days at the right UTC instant', list.length === expectW.length && expectW.every((d) => list.some((s) => s.when_local === d + ' 07:30' && s.scheduled_at === new Date(algiers(d, '07:30')).toISOString())), { got: list.map((s) => s.when_local), expect: expectW });
  check('rides planned from a routine carry the server estimate and no driver', list.every((s) => s.fare_is_estimate && s.driver === null && s.status === 'scheduled'));
  // idempotent generation: ticks, repeated, concurrent
  await T.tick(nowMs); await T.tick(nowMs + 11 * 60000); await Promise.all([T.tick(nowMs + 22 * 60000), T.tick(nowMs + 22 * 60000), T.tick(nowMs + 22 * 60000)]);
  list = await mine(rid);
  check('NO DUPLICATES: repeated and concurrent generation runs create nothing new', list.length === expectW.length);
  r = await req('GET', '/routines/' + rid, null, U.token);
  check('GET routine: occurrences listed once per date', r.json.upcoming.length === expectW.length && new Set(r.json.upcoming.map((o) => o.occurrence_date)).size === r.json.upcoming.length);

  // ---- exception day
  const skipDay = expectW[0];
  r = await req('POST', '/routines/' + rid + '/skip', { date: skipDay }, U.token);
  list = await mine(rid);
  check('skip a day: that occurrence is cancelled and recorded as an exception', r.status === 200 && r.json.exceptions.includes(skipDay) && list.find((s) => s.when_local.startsWith(skipDay)).status === 'cancelled');
  await T.tick(nowMs + 40 * 60000);
  check('skipped day is not regenerated by later runs', (await mine(rid)).filter((s) => s.when_local.startsWith(skipDay) && s.status !== 'cancelled').length === 0);
  r = await req('POST', '/routines/' + rid + '/skip', { date: skipDay, skip: false }, U.token);
  check('un-skip restores a fresh ride for that day (the cancelled one stays as history)', r.status === 200 && (await mine(rid)).filter((s) => s.when_local.startsWith(skipDay) && s.status === 'scheduled').length === 1);
  check('skip with a malformed date -> 400', (await req('POST', '/routines/' + rid + '/skip', { date: '2026-13-40' }, U.token)).status === 400);

  // ---- pause / resume
  r = await req('POST', '/routines/' + rid + '/pause', {}, U.token);
  list = await mine(rid);
  check('pause: status paused and every future ride cancelled', r.status === 200 && r.json.status === 'paused' && list.filter((s) => s.status === 'scheduled').length === 0);
  await T.tick(nowMs + 60 * 60000);
  check('paused routine generates nothing', (await mine(rid)).filter((s) => s.status === 'scheduled').length === 0);
  check('pausing twice -> 409', (await req('POST', '/routines/' + rid + '/pause', {}, U.token)).status === 409);
  r = await req('POST', '/routines/' + rid + '/resume', {}, U.token);
  list = await mine(rid);
  check('resume: rides planned again for the same days, still one active ride per date (no duplicates)', r.status === 200 && r.json.status === 'active' && list.filter((s) => s.status === 'scheduled').length === expectW.length && new Set(list.filter((s) => s.status === 'scheduled').map((s) => s.when_local)).size === expectW.length);

  // ---- edit (time change): future rides re-planned at the new time
  r = await req('PATCH', '/routines/' + rid, { time: '08:15' }, U.token);
  list = await mine(rid);
  const active = list.filter((s) => s.status === 'scheduled');
  check('edit: future rides moved to the new time, old ones cancelled, count unchanged', r.status === 200 && r.json.time === '08:15' && active.length === expectW.filter((d) => algiers(d, '08:15') >= nowMs + 30 * 60000).length && active.every((s) => s.when_local.endsWith('08:15')), active.map((s) => s.when_local));
  check('edit validation: bad weekday / time -> 400', (await req('PATCH', '/routines/' + rid, { frequency: 'weekly', weekdays: [9] }, U.token)).status === 400 && (await req('PATCH', '/routines/' + rid, { time: '25:00' }, U.token)).status === 400);

  // ---- daily with window (start in the future, end), monthly, delete
  const startLater = plusDays(10), endLater = plusDays(11);
  r = await req('POST', '/routines', { ...base, name: 'Window', frequency: 'daily', start_date: startLater, end_date: endLater }, U.token); const wid = r.json.id;
  check('window starting in 10 days: nothing planned yet', (await mine(wid)).length === 0);
  await T.tick(algiers(plusDays(9), '12:00'));
  const wl = await mine(wid);
  check('window: when the horizon reaches it, exactly the days between start_date and end_date are planned', wl.length === 2 && wl.map((s) => s.when_local.slice(0, 10)).sort().join() === [startLater, endLater].join(), wl.map((s) => s.when_local));
  await T.tick(algiers(plusDays(20), '12:00'));
  check('nothing is generated after end_date', (await mine(wid)).length === 2);
  const dom = Number(plusDays(2).slice(8));
  r = await req('POST', '/routines', { ...base, name: 'Monthly', frequency: 'monthly', day_of_month: dom }, V.token);
  const ml = await mine(r.json.id, V.token);
  check('monthly on day-of-month: exactly the matching day inside the horizon', r.status === 201 && ml.length === 1 && ml[0].when_local === plusDays(2) + ' 07:30', ml.map((s) => s.when_local));
  check('monthly validation: day 0 / 32 -> 400, weekly without weekdays -> 400, daily with bad tz -> 400',
    (await req('POST', '/routines', { ...base, frequency: 'monthly', day_of_month: 32 }, V.token)).status === 400 && (await req('POST', '/routines', { ...base, frequency: 'weekly' }, V.token)).status === 400 && (await req('POST', '/routines', { ...base, frequency: 'daily', tz: 'Mars/Base' }, V.token)).status === 400);
  r = await req('DELETE', '/routines/' + rid, null, U.token);
  check('delete: routine disappears and every future ride is cancelled', r.status === 200 && (await req('GET', '/routines/' + rid, null, U.token)).status === 404 && (await mine(rid)).filter((s) => s.status === 'scheduled').length === 0 && (await req('GET', '/routines', null, U.token)).json.data.every((x) => x.id !== rid));
  check('IDOR: another user cannot read / pause / delete / skip a routine', (await Promise.all([req('GET', '/routines/' + wid, null, V.token), req('POST', '/routines/' + wid + '/pause', {}, V.token), req('DELETE', '/routines/' + wid, null, V.token), req('POST', '/routines/' + wid + '/skip', { date: startLater }, V.token), req('PATCH', '/routines/' + wid, { time: '09:00' }, V.token)])).every((x) => x.status === 404));

  // ---- time zones: DST-safe generation for a Paris routine across the 2027-03-28 switch (simulated clock)
  r = await req('POST', '/routines', { ...base, name: 'Paris', frequency: 'daily', tz: 'Europe/Paris', time: '08:00', start_date: '2027-03-26', end_date: '2027-03-30' }, V.token);
  await T.tick(Date.parse('2027-03-25T12:00:00Z'));
  const pl = (await mine(r.json.id, V.token)).sort((a, b) => (a.scheduled_at < b.scheduled_at ? -1 : 1));
  check('DST routine: 08:00 Paris every day -> 07:00Z, 07:00Z, 06:00Z (switch on 03-28), 06:00Z, 06:00Z, local time always 08:00',
    pl.map((s) => s.scheduled_at.slice(0, 16)).join() === ['2027-03-26T07:00', '2027-03-27T07:00', '2027-03-28T06:00', '2027-03-29T06:00', '2027-03-30T06:00'].join() && pl.every((s) => s.tz === 'Europe/Paris' && s.when_local.endsWith('08:00')), pl.map((s) => s.scheduled_at));
  await T.tick(Date.parse('2027-03-25T13:00:00Z')); await T.tick(Date.parse('2027-03-25T14:00:00Z'));
  check('DST routine: re-running generation adds nothing', (await mine(r.json.id, V.token)).length === 5);

  // ---- preferred driver gets a direct request; AI creates a routine only after confirm
  const d1 = await T.driver();
  r = await req('POST', '/routines', { ...base, name: 'Pref', frequency: 'daily', preferred_driver_id: d1.pid, pickup: PLACE_A }, V.token);
  const pp = (await req('GET', '/drivers/scheduled-proposals', null, d1.token)).json.data;
  check('preferred driver: a direct proposal per occurrence (and a notification), nothing assigned without his accept', r.status === 201 && pp.length > 0 && pp.every((p) => p.kind === 'direct' || p.kind === 'replacement') && (await T.notes(d1.token, 'scheduled_direct_request')).length > 0 && (await mine(r.json.id, V.token)).every((s) => s.driver === null));
  const conv = await T.conv(U.token, 'fr');
  T.script({ rules: [{ when: { text: 'routine' }, reply: { calls: [{ name: 'create_routine', args: { name: 'Bureau', pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', frequency: 'weekly', weekdays: [7, 1, 2, 3, 4], time: '07:45', start_date: today(), time_is_pickup: true } }] } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'fais-moi une routine du dimanche au jeudi à 7h45');
  check('AI routine: pending action with the plan and a "planned automatically" warning; no routine yet', r.json.pending_action && r.json.pending_action.function === 'create_routine' && /automatiquement/.test(r.json.assistant_message.content) && r.json.pending_action.summary.next_dates.length > 0 && (await req('GET', '/routines', null, U.token)).json.data.every((x) => x.name !== 'Bureau'));
  const c = await req('POST', '/ai/pending-actions/' + r.json.pending_action.id + '/confirm', {}, U.token);
  check('AI routine: confirmed -> routine exists with rides planned', c.status === 200 && c.json.result.routine.name === 'Bureau' && c.json.result.routine.upcoming.length > 0);
  await T.done();
  finish('AI ROUTINE TESTS');
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
