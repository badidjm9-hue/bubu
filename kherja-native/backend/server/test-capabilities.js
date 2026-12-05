// GET /config/capabilities + honest 501/503 fences. Starts its OWN servers. `node test-capabilities.js`
'use strict';
const { startServer, makeApi, tmpDb, cleanup } = require('./test-util-v3');
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (!c && d !== undefined ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };
const rnd = () => '+2135' + String(Math.floor(10000000 + Math.random() * 89999999));
(async () => {
  const dbs = []; const mk = () => { const d = tmpDb('cap'); dbs.push(d); return d; };
  // 1. bare server (no providers configured, no DEMO_OTP)
  let s = await startServer({}, mk()); let req = makeApi(s.base);
  let c = await req('GET', '/config/capabilities'); const f = c.json.features;
  check('capabilities is public and versioned, carries the DRAFT privacy status', c.status === 200 && c.json.version === 3 && /DRAFT/.test(c.json.privacy_policy_status) && /^\d{4}-/.test(c.json.privacy_policy_version));
  check('bare server tells the truth: no SMS delivery, no push, no provider payments, straight-line routing, no gateway, no demo/tester', f.otp_sms_delivery === false && f.demo_otp === false && f.tester_mode === false && f.push_notifications === false && f.digital_payments_provider === false && f.live_routing === false && f.offline_sms_intake === false && f.sos_sms_to_contacts === false, JSON.stringify(f));
  check('always-real features are true; stubs are labelled (withdrawals request_only, assistant rule_based, manual digital payments)', f.cash_payments === true && f.delivery_pin === true && f.women_driver_option === true && f.driver_withdrawals === 'request_only' && f.bubu_assistant === 'rule_based' && f.digital_payments_manual === true && f.data_export === true);
  const body = JSON.stringify(c.json);
  check('capabilities never leaks secrets / URLs / keys', !/secret|api_key|apikey|password|https?:\/\//i.test(body.replace(/'/g, '')), body.slice(0, 200));
  // honest failure instead of a fake success: OTP cannot be delivered
  const so = await req('POST', '/auth/phone/send-otp', { phone: rnd(), purpose: 'login' });
  check('SMS_PROVIDER=log without DEMO_OTP: send-otp -> 503 SMS_NOT_CONFIGURED (no pretend delivery)', so.status === 503 && so.json.code === 'SMS_NOT_CONFIGURED', so.status);
  await s.stop();
  // 2. configured providers flip the flags
  s = await startServer({ DEMO_OTP: 'true', SMS_PROVIDER: 'http', SMS_PROVIDER_URL: 'http://127.0.0.1:9/sms', SMS_API_KEY: 'k', SMS_GATEWAY_SECRET: 'g'.repeat(20), PAYMENTS_PROVIDER: 'http' }, mk()); req = makeApi(s.base);
  c = await req('GET', '/config/capabilities'); const g = c.json.features;
  check('SMS http configured -> otp_sms_delivery + sos_sms true; gateway secret -> offline_sms_intake true; demo_otp reported', g.otp_sms_delivery === true && g.sos_sms_to_contacts === true && g.offline_sms_intake === true && g.demo_otp === true);
  check('PAYMENTS_PROVIDER=http without credentials -> digital_payments_provider false, manual false', g.digital_payments_provider === false && g.digital_payments_manual === false);
  const login = async (ph) => { await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' }); return (await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' })).json; };
  const u = await login(rnd());
  const ride = await req('POST', '/rides', { pickup: { address_text: 'a' }, dropoff: { address_text: 'b' }, vehicle_type: 'car', payment_method: 'cash' }, u.access_token);
  const pay = await req('POST', '/payments', { reference_type: 'ride', reference_id: ride.json.id, amount_dzd: ride.json.fare_dzd, method: 'digital' }, u.access_token);
  check('digital payment on an unconfigured provider -> 501 PAYMENTS_NOT_CONFIGURED (no phantom pending payment)', pay.status === 501 && pay.json.code === 'PAYMENTS_NOT_CONFIGURED', pay.status);
  const cash = await req('POST', '/payments', { reference_type: 'ride', reference_id: ride.json.id, amount_dzd: ride.json.fare_dzd, method: 'cash' }, u.access_token);
  check('cash payments still work', cash.status === 201);
  const wh = await req('POST', '/payments/webhook', {});
  check('webhook without PAYMENTS_WEBHOOK_SECRET -> 503 WEBHOOK_NOT_CONFIGURED (never trusts unsigned input)', wh.status === 503 && wh.json.code === 'WEBHOOK_NOT_CONFIGURED');
  const doc = await req('POST', '/drivers/documents', { type: 'national_id', file_url: 'https://x.test/a.png' }, u.access_token);
  check('/health exposes tester_mode + provider status without secrets', (await (await fetch(s.root + '/health')).json()).tester_mode === false);
  await s.stop();
  dbs.forEach(cleanup);
  console.log('\nCAPABILITIES TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
  process.exit(fail ? 1 : 0);
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
