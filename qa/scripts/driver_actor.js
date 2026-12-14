#!/usr/bin/env node
// QA "driver actor": plays the tester DRIVER through the real backend API while Maestro drives the passenger UI.
// It signs in as the seeded fictional tester driver (+213555010002), goes online, waits for a ride request, then either
//   MODE=counter : sends a counter-offer (the passenger then accepts it in the UI)   -> negotiation test
//   MODE=accept  : accepts the request at the passenger's price                      -> acceptance test
// Writes a JSON result to RESULT_FILE (default driver_actor_result.json). Exit 0 = did what it was asked, 1 = did not.
// No dependencies (Node 18+ fetch). Everything it sends goes to the local QA backend only.
'use strict';
const fs = require('node:fs');
const BASE = process.env.QA_API || 'http://127.0.0.1:8080/api/v1';
const PHONE = process.env.QA_DRIVER_PHONE || '+213555010002';
const OTP = process.env.TESTER_OTP || '2468';
const MODE = process.env.MODE || 'counter';
const TIMEOUT_S = Number(process.env.TIMEOUT_S || 240);
const RESULT = process.env.RESULT_FILE || 'driver_actor_result.json';
const result = { mode: MODE, started_at: new Date().toISOString(), steps: [], ok: false };
const step = (name, data) => { result.steps.push({ at: new Date().toISOString(), name, ...data }); console.log('[driver_actor]', name, data ? JSON.stringify(data) : ''); };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function api(method, path, body, token) {
  const res = await fetch(BASE + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text(); let json = null; try { json = text ? JSON.parse(text) : null; } catch { /* not json */ }
  return { status: res.status, json, text };
}
(async () => {
  try {
    let r = await api('POST', '/auth/phone/send-otp', { phone: PHONE, purpose: 'login' });
    step('send-otp', { status: r.status });
    r = await api('POST', '/auth/login', { phone: PHONE, otp: OTP });
    if (r.status !== 200 || !r.json?.access_token) throw new Error('driver login failed: HTTP ' + r.status + ' ' + r.text.slice(0, 120));
    const token = r.json.access_token; step('login', { status: r.status, role: r.json.user?.role });
    r = await api('POST', '/drivers/online', { latitude: 36.7538, longitude: 3.0588 }, token);
    if (r.status !== 200) throw new Error('go online failed: HTTP ' + r.status + ' ' + r.text.slice(0, 160));
    step('online', { status: r.status });
    const deadline = Date.now() + TIMEOUT_S * 1000; let ride = null;
    while (Date.now() < deadline && !ride) {
      await api('POST', '/drivers/location', { latitude: 36.7538, longitude: 3.0588 }, token); // keep the location fresh
      r = await api('GET', '/drivers/requests', null, token);
      const items = r.json?.data || r.json?.items || (Array.isArray(r.json) ? r.json : []);
      ride = items.find((i) => (i.kind || 'ride') === 'ride' && (i.ride || i)) || null;
      if (!ride) await sleep(2000);
    }
    if (!ride) throw new Error('no ride request appeared within ' + TIMEOUT_S + ' s');
    const rideObj = ride.ride || ride; const rideId = ride.id || rideObj.id;
    const fare = Number(rideObj.proposed_fare || rideObj.fare_dzd || 0);
    step('ride-seen', { ride_id: rideId, fare });
    if (MODE === 'counter') {
      const counter = Math.round((fare || 400) + 50);
      r = await api('POST', `/rides/${rideId}/counter-offer`, { counter_fare: counter }, token);
      if (r.status !== 201) throw new Error('counter-offer failed: HTTP ' + r.status + ' ' + r.text.slice(0, 160));
      step('counter-offer', { status: r.status, counter_fare: counter }); result.counter_fare = counter;
    } else {
      r = await api('POST', `/drivers/requests/${rideId}/accept`, {}, token);
      if (r.status !== 200 && r.status !== 201) throw new Error('accept failed: HTTP ' + r.status + ' ' + r.text.slice(0, 160));
      step('accepted', { status: r.status });
    }
    result.ok = true;
  } catch (e) { result.error = String(e.message || e); console.error('[driver_actor] FAILED:', result.error); }
  result.finished_at = new Date().toISOString();
  fs.writeFileSync(RESULT, JSON.stringify(result, null, 2));
  process.exit(result.ok ? 0 : 1);
})();
