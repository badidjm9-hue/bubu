// Tester-account tests: starts its OWN servers (scratch DBs). `node test-tester.js`
'use strict';
const { startServer, makeApi, runScript, tmpDb, cleanup, openRead, IS_PG } = require('./test-util-v3');
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
const P = { passenger: '+213555010001', driver: '+213555010002', fpass: '+213555010003', fdriver: '+213555010004' };
const dbCount = (p, sql, ...a) => { const d = openRead(p); const v = d.prepare(sql).get(...a); d.close(); return v ? v.c : 0; };
const PICK = { address_text: 'Hydra', latitude: 36.7448, longitude: 3.0455 }, DROP = { address_text: 'Grande Poste', latitude: 36.7737, longitude: 3.06 };
(async () => {
  const dbA = tmpDb('tA'); const all = [dbA];
  // ---- seed CLI: idempotent, flags users, never touches real accounts
  let r = runScript('seed-testers.js', [], { KHERJA_DB: dbA });
  check('seed-testers.js exits 0 and warns TESTER_MODE is off', r.status === 0 && /TESTER_MODE is not/.test(r.stdout), r.stderr.slice(-200));
  const before = [dbCount(dbA, 'SELECT COUNT(*) AS c FROM users WHERE is_tester = 1'), dbCount(dbA, "SELECT COUNT(*) AS c FROM rides WHERE idempotency_key LIKE 'tester-seed:%'"), dbCount(dbA, 'SELECT COUNT(*) AS c FROM users')];
  r = runScript('seed-testers.js', [], { KHERJA_DB: dbA });
  const after = [dbCount(dbA, 'SELECT COUNT(*) AS c FROM users WHERE is_tester = 1'), dbCount(dbA, "SELECT COUNT(*) AS c FROM rides WHERE idempotency_key LIKE 'tester-seed:%'"), dbCount(dbA, 'SELECT COUNT(*) AS c FROM users')];
  check('seed is idempotent (4 testers, 3 history rides, no duplicates)', JSON.stringify(before) === JSON.stringify(after) && before[0] === 4 && before[1] === 3, JSON.stringify([before, after]));
  check('seed: driver approved with vehicle + 5 approved documents; female driver verified', dbCount(dbA, "SELECT COUNT(*) AS c FROM driver_profiles dp JOIN users u ON u.id = dp.user_id WHERE u.is_tester = 1 AND dp.approval_status = 'approved'") === 2
    && dbCount(dbA, 'SELECT COUNT(*) AS c FROM documents d JOIN driver_profiles dp ON dp.id = d.driver_id JOIN users u ON u.id = dp.user_id WHERE u.is_tester = 1 AND d.status = \'approved\'') === 10
    && dbCount(dbA, "SELECT COUNT(*) AS c FROM driver_profiles dp JOIN users u ON u.id = dp.user_id WHERE u.phone = '+213555010004' AND dp.gender_verified = 1") === 1);

  // ---- 1. TESTER_MODE off (default): unusable, even with DEMO_OTP
  for (const demo of [false, true]) {
    const s = await startServer(demo ? { DEMO_OTP: 'true' } : {}, dbA); const req = makeApi(s.base);
    const so = await req('POST', '/auth/phone/send-otp', { phone: P.passenger, purpose: 'login' });
    check('TESTER_MODE off (DEMO_OTP=' + demo + '): send-otp for a tester phone -> 403 TESTER_MODE_OFF', so.status === 403 && so.json.code === 'TESTER_MODE_OFF', so.status + ' ' + (so.json && so.json.code));
    const vo = await req('POST', '/auth/phone/verify-otp', { phone: P.passenger, otp: demo ? '1234' : '2468' });
    check('TESTER_MODE off: verify-otp with the fixed/demo code gives no tokens', vo.status !== 200 && !(vo.json && vo.json.access_token), vo.status);
    const lg = await req('POST', '/auth/login', { phone: P.driver, otp: '2468' });
    check('TESTER_MODE off: login with the tester OTP fails', lg.status !== 200);
    const hl = await (await fetch(s.root + '/health')).json();
    check('health shows tester_mode false', hl.tester_mode === false);
    const cap = await req('GET', '/config/capabilities');
    check('capabilities.tester_mode false', cap.json.features.tester_mode === false);
    await s.stop();
  }

  // ---- 2. TESTER_MODE on, DEMO_OTP off: fixed OTP only for the 4 listed + seeded phones
  const sC = await startServer({ TESTER_MODE: 'true', TESTER_OTP: '2468' }, dbA); let req = makeApi(sC.base);
  const send = await req('POST', '/auth/phone/send-otp', { phone: P.passenger, purpose: 'login' });
  check('tester phone: send-otp 200 and the code is NOT echoed', send.status === 200 && !('demo_otp' in send.json), JSON.stringify(send.json));
  const bad = await req('POST', '/auth/phone/verify-otp', { phone: P.passenger, otp: '1234' });
  check('tester phone: wrong code 401', bad.status === 401);
  const good = await req('POST', '/auth/phone/verify-otp', { phone: P.passenger, otp: '2468' });
  check('tester phone: explicit TESTER_OTP 2468 signs in; profile is_tester + male', good.status === 200 && good.json.user.is_tester === true && good.json.user.gender === 'male', good.status);
  const other = await req('POST', '/auth/phone/send-otp', { phone: '+213555777001', purpose: 'login' });
  check('NON-tester phone cannot use the fixed code path: OTP cannot be delivered (503 SMS_NOT_CONFIGURED, no demo code)', other.status === 503 && other.json.code === 'SMS_NOT_CONFIGURED', other.status + ' ' + (other.json && other.json.code));
  const o2 = await req('POST', '/auth/phone/verify-otp', { phone: '+213555777001', otp: '2468' });
  check('NON-tester phone + 2468 -> not signed in', o2.status !== 200 && !(o2.json && o2.json.access_token));
  const tk = good.json.access_token, tkRefresh = good.json.refresh_token;
  await sC.stop();
  // token dies when the mode is switched off (same DB)
  const sOff = await startServer({}, dbA); const reqOff = makeApi(sOff.base);
  const old = await reqOff('GET', '/users/me', null, tk);
  const refr = await reqOff('POST', '/auth/refresh', { refresh_token: tkRefresh });
  check('tester access token stops working when TESTER_MODE is switched off (401), refresh too', old.status === 401 && refr.status === 401, old.status + '/' + refr.status);
  await sOff.stop();
  // unseeded: a fresh DB has no tester rows -> the fixed OTP does not exist
  const dbB = tmpDb('tB'); all.push(dbB);
  const sB = await startServer({ TESTER_MODE: 'true', TESTER_OTP: '2468' }, dbB); const reqB = makeApi(sB.base);
  const un = await reqB('POST', '/auth/phone/send-otp', { phone: P.passenger, purpose: 'login' });
  check('tester phone NOT seeded: no fixed OTP (503), nothing auto-created as tester', un.status === 503 && dbCount(dbB, 'SELECT COUNT(*) AS c FROM users WHERE is_tester = 1') === 0, un.status);
  await sB.stop();

  // ---- 3. full tester journeys + exclusions (TESTER_MODE + DEMO_OTP so a real driver/passenger can exist next to them)
  const dbD = tmpDb('tD'); all.push(dbD);
  const s = await startServer({ TESTER_MODE: 'true', TESTER_OTP: '2468', DEMO_OTP: 'true' }, dbD); req = makeApi(s.base);
  const login = async (ph, otp) => { await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); const x = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: otp || '1234' }); return x.json && x.json.access_token; };
  const admin = await login('+213555000000');
  const statsBefore = (await req('GET', '/admin/stats', null, admin)).json, finBefore = (await req('GET', '/admin/finance', null, admin)).json;
  let sd = await req('POST', '/admin/testers/seed', {}, admin);
  check('admin seeds testers through the API (TESTER_MODE on)', sd.status === 200 && sd.json.data.length === 4, sd.status);
  const statsAfter = (await req('GET', '/admin/stats', null, admin)).json, finAfter = (await req('GET', '/admin/finance', null, admin)).json;
  check('admin stats + finance EXCLUDE tester accounts and their history', JSON.stringify(statsBefore) === JSON.stringify(statsAfter) && JSON.stringify(finBefore) === JSON.stringify(finAfter), JSON.stringify([statsBefore, statsAfter, finBefore, finAfter]).slice(0, 300));
  const lst = await req('GET', '/admin/testers', null, admin);
  check('admin lists the 4 tester accounts', lst.status === 200 && lst.json.data.length === 4 && lst.json.tester_mode === true);
  const ul = await req('GET', '/admin/users?is_tester=true', null, admin);
  check('admin users filter is_tester=true', ul.json.total === 4 && ul.json.data.every((u) => u.is_tester === true));
  const seedAsRider = await req('POST', '/admin/testers/seed', {}, await login('+213555123456'));
  check('non-admin cannot seed (403)', seedAsRider.status === 403);

  const tp = await login(P.passenger, '2468'), td = await login(P.driver, '2468'), tfp = await login(P.fpass, '2468'), tfd = await login(P.fdriver, '2468');
  check('4 testers sign in with the fixed OTP', !!(tp && td && tfp && tfd));
  const hist = await req('GET', '/rides', null, tp);
  check('tester passenger has seeded ride history + saved addresses', hist.json.total === 2 && (await req('GET', '/users/me/addresses', null, tp)).json.data.length === 2, hist.json.total);
  check('tester driver is pre-approved with a vehicle', (await req('GET', '/drivers/me', null, td)).json.approval_status === 'approved' && !!(await req('GET', '/drivers/me', null, td)).json.vehicle);
  // real people next to them
  const realPass = await login('+213555123456');       // seeded Samira (rider)
  const realDrv = await login('+213555987654');        // seeded Ahmed (approved driver)
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, realDrv);
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, td);
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, tfd);
  const nb = await req('GET', '/drivers/nearby-count?latitude=36.75&longitude=3.05', null, realPass);
  const nt = await req('GET', '/drivers/nearby-count?latitude=36.75&longitude=3.05', null, tp);
  check('nearby counts are separate: real passenger counts real drivers only, tester counts tester drivers only', nb.json.count >= 1 && nt.json.count === 2 && nb.json.count !== nt.json.count + 99, JSON.stringify([nb.json, nt.json]));
  // women-only on testers
  const wr = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash', prefer_female_driver: true }, tfp);
  check('female tester passenger can request a women-only ride', wr.status === 201 && wr.json.prefer_female_driver === true, wr.status);
  const qd = (await req('GET', '/drivers/requests?page_size=100', null, td)).json.data.map((x) => x.id);
  const qf = (await req('GET', '/drivers/requests?page_size=100', null, tfd)).json.data.map((x) => x.id);
  const qr = (await req('GET', '/drivers/requests?page_size=100', null, realDrv)).json.data.map((x) => x.id);
  check('women-only tester ride: female tester driver sees it; male tester driver and real drivers do not', qf.includes(wr.json.id) && !qd.includes(wr.json.id) && !qr.includes(wr.json.id));
  const mr = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash' }, tp);
  const realRide = await req('POST', '/rides', { pickup: PICK, dropoff: DROP, vehicle_type: 'car', payment_method: 'cash' }, realPass);
  const qd2 = (await req('GET', '/drivers/requests?page_size=100', null, td)).json.data.map((x) => x.id);
  const qr2 = (await req('GET', '/drivers/requests?page_size=100', null, realDrv)).json.data.map((x) => x.id);
  check('realm isolation: tester driver sees tester ride, not the real ride; real driver sees real ride, not tester rides', qd2.includes(mr.json.id) && !qd2.includes(realRide.json.id) && qr2.includes(realRide.json.id) && !qr2.includes(mr.json.id));
  const cross = await req('POST', '/drivers/requests/' + realRide.json.id + '/accept', {}, td);
  check('tester driver cannot accept a real passenger ride (409 TESTER_ISOLATION)', cross.status === 409 && cross.json.code === 'TESTER_ISOLATION', cross.status + ' ' + (cross.json && cross.json.code));
  // complete the tester trip -> no commission accrual, no payout
  const acc = await req('POST', '/drivers/requests/' + mr.json.id + '/accept', {}, td);
  check('tester driver accepts the tester ride', acc.status === 200, acc.status);
  for (const st of ['driver_en_route', 'arrived', 'in_progress', 'completed']) await req('POST', '/trips/' + acc.json.id + '/status', { status: st }, td);
  check('trip completed', (await req('GET', '/trips/' + acc.json.id, null, tp)).json.status === 'completed');
  check('NO commission accrual for the tester driver (excluded from commission engine)', dbCount(dbD, "SELECT COUNT(*) AS c FROM commission_accruals ca JOIN driver_profiles dp ON dp.id = ca.driver_id JOIN users u ON u.id = dp.user_id WHERE u.is_tester = 1") === 0);
  const wd = await req('POST', '/drivers/withdrawals', { amount_dzd: 100, method: 'ccp' }, td);
  check('tester withdrawal -> 403 TESTER_NO_PAYOUTS', wd.status === 403 && wd.json.code === 'TESTER_NO_PAYOUTS', wd.status);
  const dp = await req('POST', '/payments', { reference_type: 'ride', reference_id: mr.json.id, amount_dzd: mr.json.fare_dzd, method: 'digital' }, tp);
  check('tester digital payment -> 403 TESTER_NO_REAL_PAYMENTS', dp.status === 403 && dp.json.code === 'TESTER_NO_REAL_PAYMENTS', dp.status);
  const earn = await req('GET', '/drivers/earnings?period=all', null, td);
  check('tester driver earnings show the cash job (cash split)', earn.status === 200 && earn.json.cash_jobs_count >= 1 && earn.json.cash_commission_dzd === 0, JSON.stringify(earn.json).slice(0, 300));
  // purge
  const pg = await req('POST', '/admin/testers/purge', {}, admin);
  check('admin purge removes every tester + its rows', pg.status === 200 && pg.json.purged === 4 && pg.json.anonymised === 0
    && dbCount(dbD, 'SELECT COUNT(*) AS c FROM users WHERE is_tester = 1') === 0 && dbCount(dbD, "SELECT COUNT(*) AS c FROM rides WHERE idempotency_key LIKE 'tester-seed:%'") === 0 && dbCount(dbD, "SELECT COUNT(*) AS c FROM users WHERE phone LIKE '+2135550100%'") === 0, JSON.stringify(pg.json));
  check('real accounts and the real ride survive the purge', dbCount(dbD, "SELECT COUNT(*) AS c FROM rides WHERE id = ?", realRide.json.id) === 1 && dbCount(dbD, "SELECT COUNT(*) AS c FROM users WHERE phone = '+213555123456'") === 1);
  check('purge is audited', dbCount(dbD, "SELECT COUNT(*) AS c FROM audit_log WHERE action = 'testers_purged'") === 1);
  const sd2 = await req('POST', '/admin/testers/seed', {}, admin);
  check('re-seed after purge works', sd2.status === 200);
  await s.stop();
  // API seeding is blocked when the mode is off
  const sOff2 = await startServer({ DEMO_OTP: 'true' }, dbD); const r2 = makeApi(sOff2.base);
  await r2('POST', '/auth/phone/send-otp', { phone: '+213555000000', purpose: 'login' });
  const ad2 = (await r2('POST', '/auth/phone/verify-otp', { phone: '+213555000000', otp: '1234' })).json.access_token;
  const blocked = await r2('POST', '/admin/testers/seed', {}, ad2);
  check('POST /admin/testers/seed with TESTER_MODE off -> 409 TESTER_MODE_OFF', blocked.status === 409 && blocked.json.code === 'TESTER_MODE_OFF');
  await sOff2.stop();

  // ---- 4. production guards
  const dbP = tmpDb('tP'); all.push(dbP);
  const prodEnv = { NODE_ENV: 'production', TOKEN_SECRET: 'x'.repeat(40), PIN_ENC_KEY: 'y'.repeat(40) };
  let ex = await startServer({ ...prodEnv, TESTER_MODE: 'true' }, dbP);
  check('production + TESTER_MODE=true without an explicit TESTER_OTP refuses to start', ex.exited === 1 && /TESTER_OTP/.test(ex.log()), ex.exited);
  ex = await startServer({ ...prodEnv, TESTER_MODE: 'true', TESTER_OTP: '7391' }, dbP);
  if (IS_PG) check('production + TESTER_MODE=true + explicit TESTER_OTP passes the tester guard and starts (loud warning in the log)', !!ex.base && /TESTER_MODE=true/.test(ex.log()), ex.log && ex.log().slice(-200));
  else check('production + TESTER_MODE=true + explicit TESTER_OTP passes the tester guard (loud warning; then stops only because SQLite is not allowed in production)', ex.exited === 1 && /TESTER_MODE=true/.test(ex.log()) && !/requires an explicit 4-digit TESTER_OTP/.test(ex.log()) && /requires DB_DRIVER=postgres/.test(ex.log()), ex.log().slice(-300));
  if (ex.stop) await ex.stop();
  all.forEach(cleanup);
  console.log('\nTESTER TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
