// KHERJA provider unit tests (Phase 5) — zero dependencies, no server needed.
// Tests sms.js / payments.js / push.js / maps.js directly, with a local fake
// HTTP server standing in for the external providers. Nothing here needs a
// real account or key: every "configured" case points at 127.0.0.1.
// Usage: node test-providers.js
'use strict';
const http = require('node:http');
const crypto = require('node:crypto');
const sms = require('./sms');
const payments = require('./payments');
const push = require('./push');
const maps = require('./maps');

let passes = 0, failures = 0;
const failedNames = [];
function check(name, cond, detail) {
  console.log((cond ? 'PASS' : 'FAIL') + ' ' + name + (detail ? ' — ' + detail : ''));
  if (cond) passes++; else { failures++; failedNames.push(name); }
}
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function setEnv(vars) {
  for (const k of ['SMS_PROVIDER', 'SMS_PROVIDER_KIND', 'SMS_PROVIDER_URL', 'SMS_API_KEY', 'SMS_API_SECRET', 'SMS_SENDER_ID',
    'PAYMENTS_PROVIDER', 'PAYMENTS_PROVIDER_URL', 'PAYMENTS_API_KEY', 'PAYMENTS_WEBHOOK_SECRET',
    'PUSH_PROVIDER', 'FCM_SERVICE_ACCOUNT_PATH', 'FCM_PROJECT_ID', 'FCM_SERVER_KEY',
    'APNS_KEY_ID', 'APNS_TEAM_ID', 'APNS_BUNDLE_ID', 'APNS_KEY_PATH', 'APNS_ENVIRONMENT',
    'MAPS_PROVIDER', 'MAPS_API_KEY', 'MAPS_PROVIDER_URL']) delete process.env[k];
  Object.assign(process.env, vars);
}

// Fake provider server: records every request, answers per path.
const seen = [];
const fake = http.createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    seen.push({ method: req.method, url: req.url, headers: req.headers, body });
    if (req.url === '/sms') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ ok: true })); }
    else if (req.url === '/checkout') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ checkout_url: 'https://pay.example/checkout/abc', provider_reference: 'ord_123' })); }
    else if (req.url === '/checkout-bad') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ nothing: true })); }
    else if (req.url === '/maps-google') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ routes: [{ legs: [{ distance: { value: 5200 }, duration: { value: 840 } }] }] })); }
    else if (req.url === '/maps-mapbox') { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify({ routes: [{ distance: 6100, duration: 900 }] })); }
    else { res.writeHead(404); res.end('not found'); }
  });
});

(async () => {
  await new Promise((r) => fake.listen(0, '127.0.0.1', r));
  const base = 'http://127.0.0.1:' + fake.address().port;

  // ---- SMS ---------------------------------------------------------------
  setEnv({});
  const logRes = sms.sendSms('+213555123456', 'hello', { sensitive: false });
  check('sms log provider returns logged', logRes.ok === true && logRes.provider === 'log' && logRes.status === 'logged');
  const logSens = sms.sendSms('+213555123456', 'SECRET-CODE-123456', { sensitive: true });
  check('sms log provider accepts sensitive messages', logSens.ok === true && logSens.status === 'logged');

  setEnv({ SMS_PROVIDER: 'http', SMS_PROVIDER_KIND: 'generic' });
  const nc = sms.sendSms('+213555123456', 'hi');
  check('sms http generic without URL/key -> NOT_CONFIGURED (no crash)', nc.ok === false && nc.code === 'NOT_CONFIGURED', JSON.stringify(nc));
  check('sms getSmsConfig reports unconfigured', sms.getSmsConfig().configured === false);

  setEnv({ SMS_PROVIDER: 'http', SMS_PROVIDER_KIND: 'generic', SMS_PROVIDER_URL: base + '/sms', SMS_API_KEY: 'test-key', SMS_SENDER_ID: 'KHERJA' });
  seen.length = 0;
  const q = sms.sendSms('+213555123456', 'Your code is 123456');
  check('sms http generic returns queued synchronously', q.ok === true && q.status === 'queued');
  await sleep(400);
  const smsReq = seen.find((s) => s.url === '/sms');
  check('sms http generic actually POSTed JSON to the provider URL', !!smsReq, 'seen: ' + seen.length);
  if (smsReq) {
    const b = JSON.parse(smsReq.body);
    check('sms http generic body has to/from/text', b.to === '+213555123456' && b.from === 'KHERJA' && b.text === 'Your code is 123456', smsReq.body);
    check('sms http generic uses Bearer auth', smsReq.headers.authorization === 'Bearer test-key');
  }

  setEnv({ SMS_PROVIDER: 'http', SMS_PROVIDER_KIND: 'twilio', SMS_API_KEY: 'ACxxxx' });
  const twNc = sms.sendSms('+213555123456', 'hi');
  check('sms twilio without secret/sender -> NOT_CONFIGURED', twNc.ok === false && twNc.code === 'NOT_CONFIGURED');
  setEnv({ SMS_PROVIDER: 'http', SMS_PROVIDER_KIND: 'vonage', SMS_API_KEY: 'k', SMS_API_SECRET: 's', SMS_SENDER_ID: 'KHERJA', SMS_PROVIDER_URL: base + '/sms' });
  seen.length = 0;
  const vq = sms.sendSms('+213555123456', 'vonage hello');
  check('sms vonage returns queued', vq.ok === true && vq.status === 'queued');
  await sleep(400);
  const vReq = seen.find((s) => s.url === '/sms' && s.body.includes('api_key'));
  check('sms vonage POSTed form-encoded with api_key', !!vReq, 'seen: ' + seen.length);

  // ---- Payments ----------------------------------------------------------
  setEnv({});
  const manual = await payments.createPaymentIntent({ paymentId: 'pay-1', amountDzd: 850 });
  check('payments manual intent returns manual/no checkout', manual.provider === 'manual' && manual.status === 'manual' && manual.checkout_url === null);
  const secret = 'whsec-test-secret';
  const rawBody = JSON.stringify({ provider_reference: 'ord_123', status: 'paid' });
  const hex = crypto.createHmac('sha256', secret).update(rawBody).digest('hex');
  check('payments webhook signature verifies (raw hex)', payments.verifyWebhookSignature(rawBody, hex, secret) === true);
  check('payments webhook signature verifies (sha256= prefix)', payments.verifyWebhookSignature(rawBody, 'sha256=' + hex, secret) === true);
  check('payments webhook signature rejects wrong secret', payments.verifyWebhookSignature(rawBody, hex, 'wrong-secret') === false);
  check('payments webhook signature rejects tampered body', payments.verifyWebhookSignature(rawBody + 'x', hex, secret) === false);
  check('payments webhook signature rejects empty inputs', payments.verifyWebhookSignature('', '', '') === false);
  const t = String(Math.floor(Date.now() / 1000));
  const v1 = crypto.createHmac('sha256', secret).update(t + '.' + rawBody).digest('hex');
  check('payments webhook signature verifies (t,v1 form)', payments.verifyWebhookSignature(rawBody, 't=' + t + ',v1=' + v1, secret) === true);

  setEnv({ PAYMENTS_PROVIDER: 'http' });
  const pnc = await payments.createPaymentIntent({ paymentId: 'pay-2', amountDzd: 850 });
  check('payments http without URL/key -> NOT_CONFIGURED', pnc.status === 'not_configured' && pnc.code === 'NOT_CONFIGURED');
  setEnv({ PAYMENTS_PROVIDER: 'http', PAYMENTS_PROVIDER_URL: base + '/checkout', PAYMENTS_API_KEY: 'pay-key' });
  const created = await payments.createPaymentIntent({ paymentId: 'pay-3', amountDzd: 850, referenceType: 'ride' });
  check('payments http intent returns checkout_url + provider_reference', created.status === 'created' && created.checkout_url === 'https://pay.example/checkout/abc' && created.provider_reference === 'ord_123', JSON.stringify(created));
  setEnv({ PAYMENTS_PROVIDER: 'http', PAYMENTS_PROVIDER_URL: base + '/checkout-bad', PAYMENTS_API_KEY: 'pay-key' });
  const bad = await payments.createPaymentIntent({ paymentId: 'pay-4', amountDzd: 850 });
  check('payments http intent without checkout data -> failed (not crash)', bad.status === 'failed', JSON.stringify(bad));
  setEnv({ PAYMENTS_PROVIDER: 'http' });
  const confirmNc = await payments.confirmPayment('ord_123');
  check('payments confirmPayment unconfigured -> NOT_CONFIGURED', confirmNc.status === 'not_configured');

  // ---- Push --------------------------------------------------------------
  setEnv({});
  const pushLog = await push.sendPush('tok_abc', 'android', { title: 'Hi', body: 'Hello' });
  check('push log provider returns logged', pushLog.ok === true && pushLog.provider === 'log' && pushLog.status === 'logged');
  setEnv({ PUSH_PROVIDER: 'fcm' });
  const fcmNc = await push.sendPush('tok_abc', 'android', { title: 'Hi', body: 'Hello' });
  check('push fcm without service account -> NOT_CONFIGURED', fcmNc.ok === false && fcmNc.code === 'NOT_CONFIGURED', JSON.stringify(fcmNc));
  setEnv({ PUSH_PROVIDER: 'fcm', FCM_SERVER_KEY: 'legacy-key-only' });
  const fcmLegacy = await push.sendPush('tok_abc', 'android', { title: 'Hi', body: 'Hello' });
  check('push fcm with only a legacy server key -> NOT_SUPPORTED (legacy API retired)', fcmLegacy.ok === false && fcmLegacy.code === 'NOT_SUPPORTED', JSON.stringify(fcmLegacy));
  setEnv({ PUSH_PROVIDER: 'fcm', FCM_SERVICE_ACCOUNT_PATH: '/tmp/does-not-exist-kherja-sa.json' });
  const fcmMissing = await push.sendPush('tok_abc', 'android', { title: 'Hi', body: 'Hello' });
  check('push fcm with missing service-account file -> NOT_CONFIGURED', fcmMissing.ok === false && fcmMissing.code === 'NOT_CONFIGURED');
  setEnv({ PUSH_PROVIDER: 'apns' });
  const apnsNc = await push.sendPush('tok_abc', 'ios', { title: 'Hi', body: 'Hello' });
  check('push apns without key/team/bundle -> NOT_CONFIGURED', apnsNc.ok === false && apnsNc.code === 'NOT_CONFIGURED', JSON.stringify(apnsNc));
  const pushBad = await push.sendPush('', 'ios', { title: 'Hi', body: 'Hello' });
  check('push rejects empty token without throwing', pushBad.ok === false && pushBad.code === 'VALIDATION_ERROR');

  // ---- Maps --------------------------------------------------------------
  setEnv({});
  const hydra = { latitude: 36.745, longitude: 3.05 };
  const poste = { latitude: 36.771, longitude: 3.059 };
  const km = maps.haversineKm(hydra, poste);
  check('maps haversine Hay Hydra -> Grande Poste ~2.9-3.1 km', km !== null && km > 2.9 && km < 3.1, 'km=' + km);
  check('maps haversine null coords -> null', maps.haversineKm(hydra, { latitude: null, longitude: null }) === null);
  const routed = maps.routeDistance(hydra, poste);
  check('maps routeDistance default is haversine with duration', routed.source === 'haversine' && routed.distance_km === Math.round(km * 100) / 100 && routed.duration_minutes >= 5, JSON.stringify(routed));
  const noCoords = maps.routeDistance({ address_text: 'x' }, { address_text: 'y' });
  check('maps routeDistance without coords -> null distance', noCoords.distance_km === null && noCoords.duration_minutes === null);
  const asyncHav = await maps.routeDistanceAsync(hydra, poste);
  check('maps routeDistanceAsync default is haversine', asyncHav.source === 'haversine' && asyncHav.distance_km === routed.distance_km);

  setEnv({ MAPS_PROVIDER: 'google', MAPS_API_KEY: 'g-key', MAPS_PROVIDER_URL: base + '/maps-google' });
  const g = await maps.routeDistanceAsync(hydra, poste);
  check('maps google async parses road distance/duration', g.source === 'google' && g.distance_km === 5.2 && g.duration_minutes === 14, JSON.stringify(g));
  const gSync = maps.routeDistance(hydra, poste);
  check('maps google sync path falls back to haversine (never blocks)', gSync.source === 'haversine-fallback' && gSync.distance_km === routed.distance_km, JSON.stringify(gSync));
  setEnv({ MAPS_PROVIDER: 'mapbox', MAPS_API_KEY: 'mb-key', MAPS_PROVIDER_URL: base + '/maps-mapbox' });
  const m = await maps.routeDistanceAsync(hydra, poste);
  check('maps mapbox async parses road distance/duration', m.source === 'mapbox' && m.distance_km === 6.1 && m.duration_minutes === 15, JSON.stringify(m));
  setEnv({ MAPS_PROVIDER: 'google' });
  const gNc = await maps.routeDistanceAsync(hydra, poste);
  check('maps google without API key -> haversine fallback (not crash)', gNc.source === 'haversine-fallback' && gNc.distance_km === routed.distance_km, JSON.stringify(gNc));

  fake.close();
  console.log('\nPROVIDER TESTS: ' + passes + ' passed, ' + failures + ' failed' + (failures ? ' — ' + failedNames.join('; ') : ' — ALL PASS'));
  process.exit(failures ? 1 : 0);
})().catch((e) => { console.error('PROVIDER TESTS CRASHED:', e); process.exit(1); });
