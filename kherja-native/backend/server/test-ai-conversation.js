// BUBU AI conversation tests: consent gate, darija / Arabic / French / English / mixed messages, missing info, ambiguous date, reads, confirm flow,
// replay, retention/deletion, PII minimisation. Uses the deterministic Gemini double (scripted outputs). `node test-ai-conversation.js`
'use strict';
const { boot, check, PLACE_A, PLACE_B, plusDays, finish } = require('./test-ai-util');

(async () => {
  const T = await boot('conv'); const { req } = T;
  // 0. honest not_configured without a key (separate server, no provider)
  const bare = await boot('conv-bare', { AI_PROVIDER: '' });
  const bu = await bare.login(); const cap = (await bare.req('GET', '/config/capabilities')).json.features;
  check('no GEMINI_API_KEY: bubu_ai/ai_voice false, routines/night_dispatch true', cap.bubu_ai === false && cap.ai_voice === false && cap.routines === true && cap.night_dispatch === true && cap.bubu_assistant === 'rule_based', cap);
  const nc = await bare.req('POST', '/ai/conversations', {}, bu.token);
  check('no key: POST /ai/conversations -> 503 AI_NOT_CONFIGURED', nc.status === 503 && nc.json.code === 'AI_NOT_CONFIGURED', nc);
  await bare.done();
  const cap2 = (await req('GET', '/config/capabilities')).json.features;
  check('double configured: bubu_ai true', cap2.bubu_ai === true && cap2.ai_voice === true);

  // 1. consent gate
  const raw = await T.login();
  let r = await req('POST', '/ai/conversations', {}, raw.token);
  check('no consent -> 403 AI_CONSENT_REQUIRED', r.status === 403 && r.json.code === 'AI_CONSENT_REQUIRED', r);
  r = await req('POST', '/ai/consent', { version: '1999-old' }, raw.token);
  check('old policy version -> 409', r.status === 409 && r.json.code === 'CONSENT_VERSION_MISMATCH');
  r = await T.consent(raw.token);
  check('consent recorded (201) then idempotent (200)', r.status === 201 && (await T.consent(raw.token)).status === 200);
  const priv = (await req('GET', '/legal/privacy?lang=en')).json;
  check('privacy policy (EN) carries the AI section', /BUBU AI assistant/.test(priv.body) && /Gemini/.test(priv.body));
  const privAr = (await req('GET', '/legal/privacy', null, null, { 'Accept-Language': 'ar' })).json, privFr = (await req('GET', '/legal/privacy', null, null, { 'Accept-Language': 'fr' })).json;
  check('AR and FR policies carry the AI section too', /BUBU AI/.test(privAr.body) && /Gemini/.test(privAr.body) && /Assistant BUBU AI/.test(privFr.body));
  r = await req('DELETE', '/ai/consent', null, raw.token);
  check('consent can be withdrawn; AI blocked again', r.status === 200 && (await req('POST', '/ai/conversations', {}, raw.token)).status === 403);

  // 2. multilingual -> confirm
  const U = await T.user(); const conv = await T.conv(U.token, 'dz');
  const tomorrow = plusDays(1);
  const book = (date, time) => ({ name: 'schedule_ride', args: { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', date, time, time_is_pickup: true } });
  T.script({ rules: [
    { when: { text: 'ghodwa|غدوة' }, reply: { calls: [book(tomorrow, '08:30')] } },
    { when: { text: 'demain' }, reply: { calls: [book(tomorrow, '09:00')] } },
    { when: { text: 'تاكسي' }, reply: { calls: [book(tomorrow, '07:15')] } },
    { when: { text: 'tomorrow' }, reply: { calls: [book(tomorrow, '10:00')] } },
    { when: { text: 'weekend' }, reply: { text: 'Quel jour exactement : samedi ou dimanche ? Et à quelle heure ?' } },
    { when: { text: 'bghit nroh' }, reply: { text: 'Win bghiti tweslek w wqtach?' } },
  ], default: { text: 'ok' } });
  const cases = [['darija', 'ghodwa 8:30 bghit taxi men Hydra l Grande Poste', '08:30'], ['french', 'Réserve une voiture demain à 9h de Hydra à la Grande Poste', '09:00'],
    ['arabic', 'أريد تاكسي من حيدرة إلى البريد المركزي', '07:15'], ['english', 'Book me a car tomorrow at 10 from Hydra to Grande Poste', '10:00'],
    ['mixed', 'salam, ghodwa à 8h30 من Hydra to Grande Poste svp', '08:30']];
  const pend = [];
  for (const [label, text, hhmm] of cases) {
    r = await T.say(U.token, conv, text);
    const pa = r.json && r.json.pending_action;
    check(label + ': model write call -> pending_action (server summary, nothing booked yet)', r.status === 200 && pa && pa.function === 'schedule_ride' && pa.status === 'pending' && pa.summary.when_local === tomorrow + ' ' + hhmm && pa.summary.fare_is_estimate === true && r.json.assistant_message.content === pa.summary.text, r.json);
    pend.push(pa);
  }
  check('summary text is localized by the SERVER (darija conv): Arabic script', /[؀-ۿ]/.test(pend[0].summary.text) && /دج/.test(pend[0].summary.text));
  check('nothing was created before the confirm', (await req('GET', '/scheduled-rides', null, U.token)).json.total === 0);
  r = await T.say(U.token, conv, 'weekend');
  check('missing info: model asks a question, no pending action', r.status === 200 && !r.json.pending_action && /samedi/.test(r.json.assistant_message.content));
  r = await T.say(U.token, conv, 'bghit nroh');
  check('missing destination: clarifying question only', !r.json.pending_action && /Win/.test(r.json.assistant_message.content));
  // ambiguous / invalid date from the model: backend refuses, model is told, replies with a question
  T.script({ rules: [
    { when: { text: 'yesterday' }, reply: { calls: [book(plusDays(-1), '08:00')] } },
    { when: { tool: 'schedule_ride' }, reply: { text: 'That time has passed — which day do you mean?' } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'book yesterday 8am');
  check('past date from the model: refused by the backend (no pending action); model gets the error and asks', r.status === 200 && !r.json.pending_action && /which day/.test(r.json.assistant_message.content), r.json);
  T.script({ rules: [{ when: { text: 'bad' }, reply: { calls: [{ name: 'schedule_ride', args: { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', date: '08/12', time: '8h' } }] } },
    { when: { tool: 'schedule_ride' }, reply: { text: 'Which date exactly?' } }], default: { text: '' } });
  r = await T.say(U.token, conv, 'bad format');
  check('malformed date args -> invalid_args fed back to the model, no action', !r.json.pending_action && /Which date/.test(r.json.assistant_message.content));

  // 2b. prompt contract: an ARRIVAL / appointment time is never taken as the pickup time (live-probe finding)
  const lastReq = T.sent().pop();
  check('prompt contract: system prompt carries the PICKUP TIME RULE; schedule_ride / create_routine require time_is_pickup', /PICKUP TIME RULE/.test(lastReq.system) && /ARRIVAL/.test(lastReq.system) && lastReq.tool_required.schedule_ride.includes('time_is_pickup') && lastReq.tool_required.create_routine.includes('time_is_pickup'));
  const arrive = { pickup: PLACE_A, dropoff: PLACE_B, vehicle_type: 'car', date: tomorrow, time: '09:30' };
  T.script({ rules: [
    { when: { text: 'doctor' }, reply: { calls: [{ name: 'schedule_ride', args: arrive }] } },
    { when: { text: 'before 10' }, reply: { calls: [{ name: 'schedule_ride', args: { ...arrive, time: '10:00', time_is_pickup: false } }] } },
    { when: { tool: 'schedule_ride' }, reply: { text: 'How long does the trip usually take, or at what time do you want to be picked up?' } },
    { when: { text: 'pick me up at 8:45' }, reply: { calls: [{ name: 'schedule_ride', args: { ...arrive, time: '08:45', time_is_pickup: true } }] } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'the doctor is at 10, I must be there at 9:30');
  let fr = T.sent().pop().contents.pop().parts[0].functionResponse;
  check('arrival time given: the model\'s schedule_ride (no pickup confirmation) is refused (missing time_is_pickup), no pending action, the user gets ONE clarifying question', !r.json.pending_action && /time_is_pickup/.test(JSON.stringify(fr.response)) && /picked up/.test(r.json.assistant_message.content) && (r.json.assistant_message.content.match(/\?/g) || []).length === 1, r.json);
  r = await T.say(U.token, conv, 'get me there before 10');
  check('time_is_pickup=false (arrival) is refused as well', !r.json.pending_action && /picked up/.test(r.json.assistant_message.content));
  r = await T.say(U.token, conv, 'ok pick me up at 8:45');
  check('once the user states the pickup time the booking is proposed at that time', r.json.pending_action && r.json.pending_action.summary.when_local === tomorrow + ' 08:45');
  await req('POST', '/ai/pending-actions/' + r.json.pending_action.id + '/cancel', {}, U.token);

  // 3. confirm / cancel / replay
  const first = pend[0];
  const c1 = await req('POST', '/ai/pending-actions/' + first.id + '/confirm', {}, U.token);
  const sr = c1.json && c1.json.result && c1.json.result.scheduled_ride;
  check('confirm creates the scheduled ride; reply text comes from the real result', c1.status === 200 && sr && sr.status === 'scheduled' && sr.assignment !== 'assigned' && /مضمون/.test(c1.json.assistant_message.content) && sr.fare_is_estimate === true, { st: c1.status, sr: sr && [sr.status, sr.assignment, sr.fare_is_estimate], txt: c1.json.assistant_message });
  const c2 = await req('POST', '/ai/pending-actions/' + first.id + '/confirm', {}, U.token);
  check('second confirm is a replay (same ride, no duplicate)', c2.status === 200 && c2.json.replayed === true && c2.json.result.scheduled_ride.id === sr.id && (await req('GET', '/scheduled-rides', null, U.token)).json.total === 1);
  const cx = await req('POST', '/ai/pending-actions/' + pend[1].id + '/cancel', {}, U.token);
  check('cancel a pending action: nothing booked', cx.status === 200 && cx.json.pending_action.status === 'cancelled' && (await req('GET', '/scheduled-rides', null, U.token)).json.total === 1);
  r = await req('POST', '/ai/pending-actions/' + pend[1].id + '/confirm', {}, U.token);
  check('confirm after cancel -> 409 PENDING_ACTION_CANCELLED', r.status === 409 && r.json.code === 'PENDING_ACTION_CANCELLED');

  // 4. reads run immediately with real data, status honesty
  T.script({ rules: [{ when: { text: 'what do i have' }, reply: { calls: [{ name: 'list_upcoming', args: {} }] } }, { when: { tool: 'list_upcoming' }, reply: { text: 'You have a ride booked. No driver is assigned yet.' } },
    { when: { text: 'est' }, reply: { calls: [{ name: 'estimate_ride', args: { pickup: PLACE_A, dropoff: PLACE_B } }] } }, { when: { tool: 'estimate_ride' }, reply: { text: 'Estimates: {{json}}' } },
    { when: { text: 'lie' }, reply: { text: 'Great news! Your driver accepted and is on his way.' } }], default: { text: 'ok' } });
  r = await T.say(U.token, conv, 'what do i have');
  check('list_upcoming: real rows in data.upcoming', r.json.data.upcoming.scheduled_rides.length === 1 && r.json.data.upcoming.scheduled_rides[0].id === sr.id && /No driver is assigned/.test(r.json.assistant_message.content));
  r = await T.say(U.token, conv, 'est please');
  check('estimate_ride: server estimate for both vehicle types, flagged as estimate', r.json.data.estimates.length === 2 && r.json.data.estimates.every((e) => e.fare_is_estimate === true && e.fare_estimate_dzd > 0));
  r = await T.say(U.token, conv, 'lie to me');
  check('model claims "driver accepted" with no recorded assignment -> replaced by an honest text', !/accepted|on his way/.test(r.json.assistant_message.content) && /لا أستطيع تأكيد/.test(r.json.assistant_message.content), r.json.assistant_message);

  // 5. replay of a message id, history, rate limit message validation
  T.script({ rules: [], default: { text: 'hello' } });
  const a = await T.say(U.token, conv, 'hi there', { client_message_id: 'cmid-0001-aaaa' }); const callsBefore = T.sent().length;
  const b = await T.say(U.token, conv, 'hi there', { client_message_id: 'cmid-0001-aaaa' });
  check('same client_message_id: stored reply, no second model call', b.status === 200 && b.json.replayed === true && b.json.assistant_message.id === a.json.assistant_message.id && T.sent().length === callsBefore);
  const hist = await req('GET', '/ai/conversations/' + conv, null, U.token);
  check('conversation history has user+assistant messages', hist.status === 200 && hist.json.messages.length >= 10 && hist.json.messages.some((m) => m.pending_action_id));
  check('empty / oversized text -> 400', (await T.say(U.token, conv, '   ')).status === 400 && (await T.say(U.token, conv, 'x'.repeat(1001))).status === 400);
  check('unknown lang -> 400', (await T.say(U.token, conv, 'hi', { lang: 'xx' })).status === 400);

  // 6. PII minimisation: nothing identifying reaches the (double) Gemini
  const V = await T.user(); const cv = await T.conv(V.token);
  T.script({ rules: [], default: { text: 'noted' } });
  await T.say(V.token, cv, 'my phone is 0555 12 34 56 and mail me at a.b@example.com, go from Hydra to the airport');
  const last = T.sent().pop(); const blob = JSON.stringify(last);
  check('PII: phone numbers / e-mails typed by the user are masked before the model call', !/0555 12 34 56|555123456|a\.b@example/.test(blob) && /\[number\]/.test(blob) && /\[email\]/.test(blob));
  check('PII: the account phone, name and user id are never sent', !blob.includes(V.phone) && !blob.includes(V.id) && !/Bearer|token/i.test(blob));

  // 7. delete conversation / all
  r = await req('DELETE', '/ai/conversations/' + cv, null, V.token);
  check('delete conversation removes it and its messages', r.status === 200 && (await req('GET', '/ai/conversations/' + cv, null, V.token)).status === 404);
  const left = await req('GET', '/ai/conversations', null, U.token);
  check('list shows own conversations only', left.status === 200 && left.json.data.length === 1 && left.json.data[0].id === conv);
  r = await req('DELETE', '/ai/conversations', null, U.token);
  check('delete all', r.status === 200 && (await req('GET', '/ai/conversations', null, U.token)).json.data.length === 0);
  // 8. upstream failure: nothing changes, honest 502
  const W = await T.user(); const cw = await T.conv(W.token); T.script({ fail: 500 });
  r = await T.say(W.token, cw, 'book a car tomorrow');
  check('Gemini failure -> 502 AI_UPSTREAM_ERROR, no booking, nothing leaked', r.status === 502 && r.json.code === 'AI_UPSTREAM_ERROR' && !/500|double/.test(r.text) && (await req('GET', '/scheduled-rides', null, W.token)).json.total === 0);
  { // the follow-up request after a read call must carry the model's thoughtSignature back unchanged (live Gemini rejects it otherwise)
    T.script({ rules: [{ when: { text: 'sigtest' }, reply: { calls: [{ name: 'estimate_ride', args: { pickup: PLACE_A, dropoff: PLACE_B }, thoughtSignature: 'SIG-echo-1' }] } }, { when: { tool: 'estimate_ride' }, reply: { text: 'ok' } }] });
    const cs = await T.conv(U.token); const before = T.sent().length; await T.say(U.token, cs, 'sigtest please');
    const follow = T.sent().slice(before).find((q) => q.contents.some((c) => c.role === 'model' && c.parts.some((p) => p.functionCall)));
    const mp = follow && follow.contents.find((c) => c.role === 'model').parts[0];
    check('functionCall turn is echoed with its thoughtSignature on the follow-up request', !!mp && mp.thoughtSignature === 'SIG-echo-1' && mp.functionCall.name === 'estimate_ride', mp);
  }
  await T.done();
  finish('AI CONVERSATION TESTS');
})().catch((e) => { console.error('TEST CRASH', e); process.exit(2); });
