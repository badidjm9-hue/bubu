// BUBU scheduling: future rides, routines, driver pre-assignment, night dispatch, proactive notifications, memory (prefs).
// Installed by server.js with install(deps) so it reuses the server's helpers (route(), notify(), createRideCore(), estimateFare() ...).
// No model call happens here: Gemini only reaches this code through the registry in ai.js.
'use strict';
const crypto = require('node:crypto');

// Single clock for everything time-dependent in the AI/scheduling code. Only with AI_TEST_CLOCK=true, AI_TEST_NOW (ISO) pins the starting instant
// (then it advances in real time), so test suites are independent of the wall-clock hour. Never set in production.
const CLOCK_START = Date.now();
const clock = () => (process.env.AI_TEST_CLOCK === 'true' && process.env.AI_TEST_NOW && Number.isFinite(Date.parse(process.env.AI_TEST_NOW)) ? Date.parse(process.env.AI_TEST_NOW) + (Date.now() - CLOCK_START) : Date.now());

// ------------------------------------------------------------------ time zones (pure, no deps; any IANA zone, DST-safe)
const TZ_DEFAULT = 'Africa/Algiers';
const dtfCache = new Map();
function dtf(tz) {
  let f = dtfCache.get(tz);
  if (!f) { f = new Intl.DateTimeFormat('en-US', { timeZone: tz, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', weekday: 'short' }); dtfCache.set(tz, f); }
  return f;
}
function validTz(tz) { try { return typeof tz === 'string' && tz.length < 64 && !!dtf(tz); } catch (_) { return false; } }
function partsAt(ms, tz) { const o = {}; for (const p of dtf(tz).formatToParts(new Date(ms))) o[p.type] = p.value; return o; }
function tzOffsetMs(tz, ms) { const o = partsAt(ms, tz); return Date.UTC(+o.year, +o.month - 1, +o.day, +o.hour % 24, +o.minute, +o.second) - Math.floor(ms / 1000) * 1000; }
const DOW = { Mon: 1, Tue: 2, Wed: 3, Thu: 4, Fri: 5, Sat: 6, Sun: 7 };
function localParts(ms, tz) { const o = partsAt(ms, tz); return { date: o.year + '-' + o.month + '-' + o.day, time: o.hour.replace('24', '00') + ':' + o.minute, hour: +o.hour % 24, dow: DOW[o.weekday] }; }
const isDateStr = (s) => typeof s === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(s) && (() => { const [y, m, d] = s.split('-').map(Number); const t = new Date(Date.UTC(y, m - 1, d)); return t.getUTCFullYear() === y && t.getUTCMonth() === m - 1 && t.getUTCDate() === d; })();
const isTimeStr = (s) => typeof s === 'string' && /^([01]\d|2[0-3]):[0-5]\d$/.test(s);
// Local wall-clock -> UTC ms. In a DST gap (nonexistent time) the result moves forward by the gap; in an overlap the FIRST occurrence is used.
function zonedToUtcMs(date, time, tz) {
  const [y, m, d] = date.split('-').map(Number), [H, M] = time.split(':').map(Number);
  const guess = Date.UTC(y, m - 1, d, H, M);
  const offA = tzOffsetMs(tz, guess - 86400000), offB = tzOffsetMs(tz, guess + 86400000); // offsets just before / after any transition that day
  const ok = (off) => { const u = guess - off; return tzOffsetMs(tz, u) === off ? u : null; };
  const a = ok(offA), b = ok(offB);
  if (a !== null && b !== null) return Math.min(a, b);
  if (a !== null) return a;
  if (b !== null) return b;
  return guess - offA; // gap
}
function addDays(date, n) { const [y, m, d] = date.split('-').map(Number); return new Date(Date.UTC(y, m - 1, d + n)).toISOString().slice(0, 10); }
function isoDow(date) { const [y, m, d] = date.split('-').map(Number); return new Date(Date.UTC(y, m - 1, d)).getUTCDay() || 7; }
function daysInMonth(date) { const [y, m] = date.split('-').map(Number); return new Date(Date.UTC(y, m, 0)).getUTCDate(); }
// Dates (YYYY-MM-DD) of a routine between from..to inclusive, exceptions removed. Monthly day 29-31 on a shorter month = last day of that month.
function routineDates(r, from, to) {
  const out = []; const ex = new Set(JSON.parse(r.exceptions || '[]')); const wd = r.weekdays ? JSON.parse(r.weekdays) : [];
  for (let d = from, n = 0; d <= to && n < 400; d = addDays(d, 1), n++) {
    if (d < r.start_date || (r.end_date && d > r.end_date) || ex.has(d)) continue;
    const ok = r.frequency === 'daily' ? true : r.frequency === 'weekly' ? wd.includes(isoDow(d)) : Math.min(r.day_of_month, daysInMonth(d)) === +d.slice(8);
    if (ok) out.push(d);
  }
  return out;
}

// ------------------------------------------------------------------ localized notification texts (server-composed; the model never writes these)
const T = (en, fr, ar) => ({ en, fr, ar });
const TPL = {
  ai_booking_confirmed: T(['Booking confirmed', 'Your ride on {when} is booked. No driver is assigned yet; you will be told when one accepts.'], ['Réservation confirmée', 'Votre course du {when} est réservée. Aucun chauffeur n’est encore assigné ; vous serez prévenu dès qu’un chauffeur accepte.'], ['تم تسجيل الحجز', 'تم تسجيل رحلتك بتاريخ {when}. لم يُعيَّن سائق بعد وسنخبرك عند قبول أحدهم.']),
  scheduled_driver_assigned: T(['Driver assigned', 'A driver accepted your ride on {when}. Estimated fare {fare} DA.'], ['Chauffeur assigné', 'Un chauffeur a accepté votre course du {when}. Tarif estimé {fare} DA.'], ['تم تعيين سائق', 'قبل سائق رحلتك بتاريخ {when}. السعر التقديري {fare} دج.']),
  scheduled_driver_lost: T(['Your driver cancelled', 'Your driver for {when} cancelled. We are looking for a replacement; this is not guaranteed.'], ['Votre chauffeur a annulé', 'Votre chauffeur pour le {when} a annulé. Nous cherchons un remplaçant ; ce n’est pas garanti.'], ['ألغى سائقك', 'ألغى سائق رحلتك بتاريخ {when}. نبحث عن بديل وهذا غير مضمون.']),
  scheduled_no_replacement: T(['No replacement yet', 'No other driver is available yet for {when}. We keep trying and will search live drivers shortly before pickup. Consider another time.'], ['Pas de remplaçant', 'Aucun autre chauffeur n’est disponible pour le {when}. Nous continuons et chercherons en direct peu avant le départ. Pensez à un autre horaire.'], ['لا يوجد بديل بعد', 'لا يوجد سائق آخر متاح لرحلة {when}. سنواصل المحاولة ونبحث بين السائقين المتصلين قبل الانطلاق بقليل. يمكنك اختيار وقت آخر.']),
  scheduled_searching: T(['No driver yet', 'No driver has accepted your ride on {when} yet. We search live drivers at pickup time; this is not guaranteed.'], ['Pas encore de chauffeur', 'Aucun chauffeur n’a encore accepté votre course du {when}. Nous chercherons en direct à l’heure du départ ; ce n’est pas garanti.'], ['لا سائق بعد', 'لم يقبل أي سائق رحلتك بتاريخ {when} بعد. سنبحث بين السائقين المتصلين وقت الانطلاق وهذا غير مضمون.']),
  scheduled_no_driver: T(['No driver found', 'We could not find a driver for your ride on {when}. Nothing was charged.'], ['Aucun chauffeur trouvé', 'Nous n’avons pas trouvé de chauffeur pour votre course du {when}. Rien n’a été facturé.'], ['لم يُعثر على سائق', 'لم نجد سائقاً لرحلتك بتاريخ {when}. لم يتم خصم أي مبلغ.']),
  scheduled_ride_reminder: T(['Ride reminder', 'Your ride is on {when}.'], ['Rappel de course', 'Votre course est prévue le {when}.'], ['تذكير بالرحلة', 'رحلتك مقررة بتاريخ {when}.']),
  routine_generated: T(['Routine rides planned', '{n} ride(s) of your routine were planned. You can pause or skip a day anytime.'], ['Trajets de routine planifiés', '{n} trajet(s) de votre routine ont été planifiés. Vous pouvez mettre en pause ou sauter un jour.'], ['تم تخطيط رحلات الروتين', 'تم تخطيط {n} رحلة من روتينك. يمكنك الإيقاف أو تخطي يوم في أي وقت.']),
  night_dispatch_available: T(['Rides available tomorrow', '{n} ride(s) are available for {date}. Accept one or several; fares shown are estimates, nothing is guaranteed until you accept.'], ['Courses disponibles demain', '{n} course(s) disponible(s) le {date}. Acceptez-en une ou plusieurs ; les tarifs sont des estimations, rien n’est garanti avant votre acceptation.'], ['رحلات متاحة غداً', '{n} رحلة متاحة بتاريخ {date}. اقبل رحلة أو أكثر؛ الأسعار تقديرية ولا شيء مضمون قبل قبولك.']),
  scheduled_programme_accepted: T(['Programme confirmed', 'You accepted {n} ride(s): {list}.'], ['Programme confirmé', 'Vous avez accepté {n} course(s) : {list}.'], ['تم تأكيد برنامجك', 'قبلت {n} رحلة: {list}.']),
  scheduled_ready_check: T(['Are you ready?', 'Your ride at {when} starts soon. Please confirm you are ready.'], ['Êtes-vous prêt ?', 'Votre course de {when} commence bientôt. Merci de confirmer que vous êtes prêt.'], ['هل أنت جاهز؟', 'رحلتك في {when} ستبدأ قريباً. يرجى تأكيد جاهزيتك.']),
  scheduled_passenger_cancelled: T(['Ride cancelled', 'The passenger cancelled the ride planned for {when}.'], ['Course annulée', 'Le passager a annulé la course prévue le {when}.'], ['أُلغيت الرحلة', 'ألغى الراكب الرحلة المقررة بتاريخ {when}.']),
  scheduled_rescheduled: T(['Ride rescheduled', 'The ride is now planned for {when}. You can cancel it if it no longer suits you.'], ['Course reprogrammée', 'La course est maintenant prévue le {when}. Vous pouvez l’annuler si cela ne vous convient plus.'], ['تغيّر موعد الرحلة', 'أصبحت الرحلة مقررة بتاريخ {when}. يمكنك إلغاؤها إن لم يناسبك الموعد.']),
  scheduled_assignment_lost: T(['Assignment released', 'The ride planned for {when} is no longer assigned to you.'], ['Affectation retirée', 'La course prévue le {when} ne vous est plus assignée.'], ['أُلغي التعيين', 'لم تعد الرحلة المقررة بتاريخ {when} مسندة إليك.']),
  scheduled_replacement_needed: T(['Ride needs a driver', 'A ride on {when} lost its driver and needs a replacement. Estimated fare {fare} DA.'], ['Course sans chauffeur', 'Une course du {when} a perdu son chauffeur et en cherche un autre. Tarif estimé {fare} DA.'], ['رحلة تحتاج سائقاً', 'رحلة بتاريخ {when} فقدت سائقها وتحتاج بديلاً. السعر التقديري {fare} دج.']),
  scheduled_direct_request: T(['Ride request for you', 'A passenger asked for you on {when}. Estimated fare {fare} DA.'], ['Demande pour vous', 'Un passager vous demande le {when}. Tarif estimé {fare} DA.'], ['طلب موجّه إليك', 'طلب منك راكب رحلة بتاريخ {when}. السعر التقديري {fare} دج.']),
  scheduled_proposal_lost: T(['Ride taken', 'The ride on {when} was taken by another driver.'], ['Course prise', 'La course du {when} a été prise par un autre chauffeur.'], ['أُخذت الرحلة', 'أخذ سائق آخر رحلة {when}.']),
};
Object.assign(TPL, require('./wallet').NOTIFY_TPL); // driver wallet V3 notifications (top-up approved / rejected / needs info, balance low / empty)
Object.assign(TPL, require('./commission-payments').NOTIFY_TPL); // commission payment notifications (V2) share this service: dedupe, quiet hours, languages
function fmt(s, v) { return s.replace(/\{(\w+)\}/g, (_, k) => (v && v[k] != null ? String(v[k]) : '')); }
const PRIORITY = { ai_booking_confirmed: 'high', scheduled_driver_assigned: 'high', scheduled_driver_lost: 'high', scheduled_no_replacement: 'high', scheduled_no_driver: 'high',
  scheduled_passenger_cancelled: 'high', scheduled_rescheduled: 'high', scheduled_assignment_lost: 'high', scheduled_ready_check: 'high', scheduled_replacement_needed: 'high',
  scheduled_searching: 'normal', scheduled_ride_reminder: 'high', night_dispatch_available: 'normal', scheduled_programme_accepted: 'normal', scheduled_direct_request: 'normal',
  scheduled_proposal_lost: 'low', routine_generated: 'low', ...require('./commission-payments').NOTIFY_PRIORITY, ...require('./wallet').NOTIFY_PRIORITY };

// ------------------------------------------------------------------ install
function install(D) {
  const { db, route, ApiError, badRequest, forbidden, notFound, conflict, notify, audit, getUser, getDriverProfile, getDriverProfileByUser, requireDriverProfile, estimateFare, maps,
    placeIn, pickupWilaya, normWilaya, round2, haversineKm, isUuid, parsePagination, pageWrap, createRideCore, callRoute, driverOut, vehicleOut, isWomenDriver, assertSameRealm,
    commissionBlocked, withTransaction, uuid, rlTake, readClientEventId, readFemalePreference, commissionTick } = D;
  const LEAD_MIN = Number(process.env.AI_MIN_LEAD_MIN || 30), MAX_DAYS = 60, ACTIVATE_LEAD_MIN = 15, HORIZON_DAYS = 7, PROPOSALS_PER_RIDE = Number(process.env.AI_PROPOSALS_PER_RIDE || 5);
  const BUFFER_MIN = 15, SPEED_KMH = 25, DEFAULT_TRAVEL_MIN = 20, PROACTIVE_DAILY_CAP = Number(process.env.AI_PROACTIVE_DAILY_CAP || 12);
  const NIGHT_HOUR = Number(process.env.AI_NIGHT_DISPATCH_HOUR || 20), URGENT_HOURS = Number(process.env.AI_URGENT_HOURS || 6);
  const iso = (ms) => new Date(ms).toISOString();
  // `simNow` is set only while tick(nowMs) runs, so work done inside a tick (notifications, quiet hours, timestamps) uses the tick's instant (the admin tick can simulate one)
  let simNow = null; const cur = () => (simNow !== null ? simNow : clock()); const nowIso = () => iso(cur());
  const when = (sr) => { const p = localParts(Date.parse(sr.scheduled_at), sr.tz || TZ_DEFAULT); return p.date + ' ' + p.time; };
  const ev = (srId, type, actor, data) => db.prepare('INSERT INTO scheduled_ride_events (id, scheduled_ride_id, type, actor, data, created_at) VALUES (?,?,?,?,?,?)').run(uuid(), srId, type, actor || null, data ? JSON.stringify(data) : null, nowIso());
  const getSr = (id) => db.prepare('SELECT * FROM scheduled_rides WHERE id = ?').get(id);

  // ---------------------------------------------------------------- prefs (consented memory + notification settings)
  const PREF_KEYS = {
    memory_enabled: (v) => typeof v === 'boolean',
    home: isPlaceVal, work: isPlaceVal,
    preferred_vehicle: (v) => ['car', 'motorcycle'].includes(v),
    preferred_payment: (v) => ['cash', 'digital'].includes(v),
    preferred_language: (v) => ['ar', 'dz', 'fr', 'en'].includes(v),
    usual_destinations: (v) => Array.isArray(v) && v.length <= 5 && v.every((x) => x && typeof x === 'object' && typeof x.label === 'string' && x.label.length <= 40 && typeof x.address_text === 'string' && x.address_text.length <= 300),
    proactive_notifications: (v) => typeof v === 'boolean',
    quiet_hours: (v) => v && typeof v === 'object' && isTimeStr(v.start) && isTimeStr(v.end),
  };
  const SETTING_KEYS = ['memory_enabled', 'proactive_notifications', 'quiet_hours']; // direct user settings, not "memory"
  function isPlaceVal(v) { return v && typeof v === 'object' && typeof v.address_text === 'string' && v.address_text.length >= 2 && v.address_text.length <= 300 && (v.latitude == null || Math.abs(v.latitude) <= 90) && (v.longitude == null || Math.abs(v.longitude) <= 180); }
  function getPref(userId, key) { const r = db.prepare('SELECT value_json FROM user_mobility_prefs WHERE user_id = ? AND pref_key = ?').get(userId, key); return r ? JSON.parse(r.value_json) : undefined; }
  function allPrefs(userId) { const o = {}; for (const r of db.prepare('SELECT pref_key, value_json FROM user_mobility_prefs WHERE user_id = ? ORDER BY pref_key').all(userId)) o[r.pref_key] = JSON.parse(r.value_json); return o; }
  function setPref(user, key, value, source) {
    if (!Object.prototype.hasOwnProperty.call(PREF_KEYS, key)) throw new ApiError(400, 'PREF_KEY_NOT_ALLOWED', 'Preference key not allowed', { allowed_keys: Object.keys(PREF_KEYS) });
    if (!PREF_KEYS[key](value)) throw badRequest('Invalid value for ' + key, { field: 'value' });
    if (!SETTING_KEYS.includes(key) && getPref(user.id, 'memory_enabled') !== true) throw new ApiError(409, 'MEMORY_DISABLED', 'Turn memory on first (memory_enabled)');
    db.prepare(`INSERT INTO user_mobility_prefs (user_id, pref_key, value_json, source, updated_at) VALUES (?,?,?,?,?)
      ON CONFLICT(user_id, pref_key) DO UPDATE SET value_json = excluded.value_json, source = excluded.source, updated_at = excluded.updated_at`).run(user.id, key, JSON.stringify(value), source || 'user', nowIso());
    return value;
  }
  function deletePref(userId, key) {
    const r = db.prepare('DELETE FROM user_mobility_prefs WHERE user_id = ? AND pref_key = ?').run(userId, key);
    // turning memory off wipes the remembered items (only the two settings survive): consented memory means no memory without the switch
    if (key === 'memory_enabled') db.prepare('DELETE FROM user_mobility_prefs WHERE user_id = ? AND pref_key NOT IN (?, ?)').run(userId, 'proactive_notifications', 'quiet_hours');
    return r.changes;
  }
  route('GET', '/ai/prefs', 'required', (ctx) => ({ status: 200, body: { memory_enabled: getPref(ctx.user.id, 'memory_enabled') === true, data: allPrefs(ctx.user.id), allowed_keys: Object.keys(PREF_KEYS) } }));
  route('PUT', '/ai/prefs/:key', 'required', (ctx) => {
    const b = ctx.body;
    if (!b || typeof b !== 'object' || !('value' in b)) throw badRequest('value is required', { field: 'value' });
    if (ctx.params.key === 'memory_enabled' && b.value === false) { deletePref(ctx.user.id, 'memory_enabled'); return { status: 200, body: { key: 'memory_enabled', value: false } }; }
    setPref(ctx.user, ctx.params.key, b.value, 'user');
    return { status: 200, body: { key: ctx.params.key, value: b.value } };
  });
  route('DELETE', '/ai/prefs/:key', 'required', (ctx) => { deletePref(ctx.user.id, ctx.params.key); return { status: 200, body: { deleted: true } }; });
  route('DELETE', '/ai/prefs', 'required', (ctx) => { db.prepare('DELETE FROM user_mobility_prefs WHERE user_id = ?').run(ctx.user.id); return { status: 200, body: { deleted: true } }; });

  // ---------------------------------------------------------------- proactive notifications (types, priority, dedupe, quiet hours, prefs, rate cap)
  function render(type, lang, vars) { const t = (TPL[type] || {})[lang] || (TPL[type] || {}).en; return t ? [fmt(t[0], vars), fmt(t[1], vars)] : [type, '']; }
  // Returns one of: sent | deferred | suppressed | duplicate | skipped
  function sendProactive(userId, type, vars, opts) {
    const o = opts || {}; const u = getUser(userId);
    if (!u || u.deleted_at) return 'skipped';
    const priority = o.priority || PRIORITY[type] || 'normal';
    const [title, body] = render(type, u.language, vars);
    const id = uuid(), t = nowIso(), nowMs = o.now || cur();
    const key = o.dedupe || (type + ':' + id);
    const data = { ...(o.data || {}), proactive: true, priority };
    const ins = (status, sendAfter) => db.prepare(`INSERT INTO proactive_notifications (id, user_id, type, dedupe_key, priority, status, title, body, data, send_after, sent_at, created_at)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(user_id, dedupe_key) DO NOTHING`).run(id, userId, type, key, priority, status, title, body, JSON.stringify(data), sendAfter || null, status === 'sent' ? t : null, t).changes;
    if (priority !== 'high') {
      if (getPref(userId, 'proactive_notifications') === false) return ins('suppressed') ? 'suppressed' : 'duplicate';
      const q = getPref(userId, 'quiet_hours') || { start: '22:00', end: '07:00' };
      const lp = localParts(nowMs, TZ_DEFAULT);
      const inQuiet = q.start <= q.end ? (lp.time >= q.start && lp.time < q.end) : (lp.time >= q.start || lp.time < q.end);
      if (inQuiet) {
        const endDate = (q.start > q.end && lp.time >= q.start) ? addDays(lp.date, 1) : lp.date;
        return ins('deferred', iso(zonedToUtcMs(endDate, q.end, TZ_DEFAULT))) ? 'deferred' : 'duplicate';
      }
      if (rlTake('proactive:' + userId, 24 * 3600 * 1000).hits > PROACTIVE_DAILY_CAP) return ins('suppressed') ? 'suppressed' : 'duplicate';
    }
    if (!ins('sent')) return 'duplicate';
    notify(userId, type, title, body, data);
    return 'sent';
  }
  function flushDeferred(nowMs) {
    let n = 0;
    for (const r of db.prepare("SELECT * FROM proactive_notifications WHERE status = 'deferred' AND send_after <= ?").all(iso(nowMs))) {
      if (db.prepare("UPDATE proactive_notifications SET status = 'sent', sent_at = ? WHERE id = ? AND status = 'deferred'").run(nowIso(), r.id).changes === 1) { notify(r.user_id, r.type, r.title, r.body, r.data ? JSON.parse(r.data) : null); n++; }
    }
    return n;
  }
  const notifyDriver = (profileId, type, vars, opts) => { const p = getDriverProfile(profileId); return p ? sendProactive(p.user_id, type, vars, opts) : 'skipped'; };

  // ---------------------------------------------------------------- estimates and validation
  async function estimate(p, d, vehicleType, wilaya) {
    const routed = await maps.routeDistanceForFare(p, d);
    const km = round2(routed.distance_km ?? 5.2);
    return { distance_km: km, distance_unknown: routed.distance_km == null, duration_minutes: routed.duration_minutes ?? Math.max(5, Math.round(km / 22 * 60)), fare: estimateFare(vehicleType, km, wilaya) };
  }
  function readPlace(v, field) {
    const p = placeIn(v);
    if (!p.address_text || p.address_text.trim().length < 2 || p.address_text.length > 500) throw badRequest(field + '.address_text is required (2..500 chars)', { field });
    return p;
  }
  function readTz(b) { const tz = b.tz === undefined || b.tz === null ? TZ_DEFAULT : b.tz; if (!validTz(tz)) throw badRequest('tz must be a valid IANA time zone', { field: 'tz' }); return tz; }
  // scheduled_at (ISO with offset) | local {date,time} | date + time (local, tz). Returns UTC ms.
  function readWhen(b, tz) {
    let ms;
    const l = b.local && typeof b.local === 'object' ? b.local : (b.date !== undefined || b.time !== undefined ? b : null);
    if (b.scheduled_at !== undefined && b.scheduled_at !== null) {
      if (typeof b.scheduled_at !== 'string' || !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:\d{2})$/.test(b.scheduled_at)) throw badRequest('scheduled_at must be ISO-8601 with an offset (e.g. 2026-12-08T08:30:00+01:00) or use local {date,time}', { field: 'scheduled_at' });
      ms = Date.parse(b.scheduled_at);
    } else if (l) {
      if (!isDateStr(l.date) || !isTimeStr(l.time)) throw badRequest('date must be YYYY-MM-DD and time HH:MM', { field: 'date' });
      ms = zonedToUtcMs(l.date, l.time, tz);
    } else throw badRequest('scheduled_at or local {date,time} is required', { field: 'scheduled_at' });
    if (!Number.isFinite(ms)) throw badRequest('invalid date', { field: 'scheduled_at' });
    return ms;
  }
  function checkLead(ms, nowMs, skipLead) {
    if (!skipLead && ms < nowMs + LEAD_MIN * 60000) throw new ApiError(409, 'SCHEDULE_IN_PAST', 'The ride must be at least ' + LEAD_MIN + ' minutes in the future');
    if (ms > nowMs + MAX_DAYS * 86400000) throw new ApiError(409, 'SCHEDULE_TOO_FAR', 'Rides can be booked at most ' + MAX_DAYS + ' days ahead');
  }
  const readVehicle = (v) => { if (!['car', 'motorcycle'].includes(v)) throw badRequest('vehicle_type must be car or motorcycle', { field: 'vehicle_type' }); return v; };
  const readPayment = (v) => { if (v === undefined || v === null) return 'cash'; if (!['cash', 'digital'].includes(v)) throw badRequest('payment_method must be cash or digital', { field: 'payment_method' }); return v; };

  // ---------------------------------------------------------------- matching
  const msOf = (sr) => Date.parse(sr.scheduled_at);
  function travelMs(a, b) { // dropoff of a -> pickup of b
    if (a.dropoff_lat == null || b.pickup_lat == null) return DEFAULT_TRAVEL_MIN * 60000;
    const km = haversineKm({ latitude: a.dropoff_lat, longitude: a.dropoff_lng }, { latitude: b.pickup_lat, longitude: b.pickup_lng });
    return km == null ? DEFAULT_TRAVEL_MIN * 60000 : Math.round(km / SPEED_KMH * 3600000);
  }
  // true when a driver can do both rides: the second starts after the first ends + travel + buffer
  function gapOk(a, b) {
    const [f, s] = msOf(a) <= msOf(b) ? [a, b] : [b, a];
    return msOf(s) >= msOf(f) + (f.duration_minutes || 30) * 60000 + travelMs(f, s) + BUFFER_MIN * 60000;
  }
  function driverConflicts(driverId, sr) {
    const t = msOf(sr);
    return db.prepare("SELECT * FROM scheduled_rides WHERE driver_id = ? AND status IN ('assigned','active') AND id != ? AND scheduled_at >= ? AND scheduled_at <= ?")
      .all(driverId, sr.id, iso(t - 12 * 3600000), iso(t + 12 * 3600000)).filter((o) => !gapOk(o, sr));
  }
  // null when the driver may take this future ride, else a reason code
  function driverBlockReason(profile, sr) {
    if (!profile || profile.approval_status !== 'approved') return 'not_approved';
    const u = getUser(profile.user_id);
    if (!u || u.status !== 'active' || u.deleted_at) return 'account';
    if (u.role === 'courier') return 'courier';
    const rider = getUser(sr.rider_id);
    if (rider && !!rider.is_tester !== !!u.is_tester) return 'tester_isolation';
    if (sr.prefer_female_driver && !isWomenDriver(profile)) return 'women_only';
    if (commissionBlocked(profile)) return 'commission_overdue';
    const v = vehicleOut(profile.id);
    if (!v || v.type !== sr.vehicle_type) return 'vehicle';
    if (profile.wilaya && sr.pickup_wilaya && normWilaya(profile.wilaya) !== sr.pickup_wilaya) return 'zone';
    if (driverConflicts(profile.id, sr).length) return 'time_conflict';
    return null;
  }
  function eligibleDrivers(sr) {
    const rows = db.prepare("SELECT * FROM driver_profiles WHERE approval_status = 'approved'").all();
    const out = [];
    for (const p of rows) {
      if (driverBlockReason(p, sr)) continue;
      const km = (p.current_latitude != null && sr.pickup_lat != null) ? haversineKm({ latitude: p.current_latitude, longitude: p.current_longitude }, { latitude: sr.pickup_lat, longitude: sr.pickup_lng }) : null;
      out.push({ p, km: km == null ? 1e9 : km });
    }
    return out.sort((a, b) => (a.km - b.km) || (b.p.average_rating - a.p.average_rating) || (a.p.id < b.p.id ? -1 : 1)).map((x) => x.p);
  }
  // Creates up to `limit` NEW proposals (one per driver and ride, ever). Returns the created rows.
  function createProposals(sr, kind, nowMs, runId, only) {
    const exp = msOf(sr) - 30 * 60000;
    if (exp <= nowMs || sr.status !== 'scheduled' || sr.driver_id) return [];
    const seen = new Set(db.prepare('SELECT driver_id FROM scheduled_proposals WHERE scheduled_ride_id = ?').all(sr.id).map((r) => r.driver_id));
    const cands = (only ? [getDriverProfile(only)].filter((p) => p && !driverBlockReason(p, sr)) : eligibleDrivers(sr)).filter((p) => !seen.has(p.id));
    const out = [];
    for (const p of cands.slice(0, only ? 1 : PROPOSALS_PER_RIDE)) {
      const id = uuid();
      const r = db.prepare(`INSERT INTO scheduled_proposals (id, scheduled_ride_id, driver_id, run_id, kind, status, fare_estimate_dzd, created_at, expires_at)
        VALUES (?,?,?,?,?,'proposed',?,?,?) ON CONFLICT(scheduled_ride_id, driver_id) DO NOTHING`).run(id, sr.id, p.id, runId || null, kind, sr.fare_estimate_dzd, nowIso(), iso(exp));
      if (r.changes === 1) out.push({ id, driver_id: p.id, kind });
    }
    return out;
  }
  function notifyNewProposals(sr, created, kind) {
    for (const c of created) {
      if (kind === 'night') continue; // grouped by the night run
      notifyDriver(c.driver_id, kind === 'direct' ? 'scheduled_direct_request' : 'scheduled_replacement_needed', { when: when(sr), fare: sr.fare_estimate_dzd },
        { dedupe: 'prop:' + sr.id + ':' + c.driver_id, data: { scheduled_ride_id: sr.id, proposal_id: c.id } });
    }
  }
  function nightRunExistsFor(sr) { return !!db.prepare('SELECT 1 FROM night_dispatch_runs WHERE service_date = ?').get(localParts(msOf(sr), TZ_DEFAULT).date); }
  // After a change leaving a ride without a driver: direct request to the routine's preferred driver; open the pool when the night run for that date already happened or the ride is < URGENT_HOURS away (otherwise the night run batches it).
  function ensureProposals(sr, nowMs, kind) {
    if (sr.status !== 'scheduled' || sr.driver_id) return [];
    const all = [];
    if (sr.routine_id) {
      const r = db.prepare('SELECT preferred_driver_id FROM routines WHERE id = ?').get(sr.routine_id);
      if (r && r.preferred_driver_id) { const c = createProposals(sr, 'direct', nowMs, null, r.preferred_driver_id); notifyNewProposals(sr, c, 'direct'); all.push(...c); }
    }
    if (nightRunExistsFor(sr) || msOf(sr) - nowMs < URGENT_HOURS * 3600000) { const c = createProposals(sr, kind || 'replacement', nowMs, null); notifyNewProposals(sr, c, kind || 'replacement'); all.push(...c); }
    return all;
  }

  // ---------------------------------------------------------------- scheduled rides
  function insertScheduled(user, s) { // sync: caller already computed the estimate
    const id = uuid(), t = nowIso();
    db.prepare(`INSERT INTO scheduled_rides (id, rider_id, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng, vehicle_type, payment_method, scheduled_at, tz, status,
      fare_estimate_dzd, distance_km, duration_minutes, pickup_wilaya, prefer_female_driver, routine_id, occurrence_date, client_event_id, created_via, created_at, updated_at)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,'scheduled',?,?,?,?,?,?,?,?,?,?,?)`).run(id, user.id, s.pickup.address_text, s.pickup.latitude, s.pickup.longitude, s.dropoff.address_text, s.dropoff.latitude, s.dropoff.longitude,
      s.vehicle_type, s.payment_method, iso(s.ms), s.tz, s.est.fare, s.est.distance_km, s.est.duration_minutes, s.wilaya ? normWilaya(s.wilaya) : null, s.prefer_female ? 1 : 0,
      s.routine_id || null, s.occurrence_date || null, s.client_event_id || null, s.via || 'api', t, t);
    ev(id, 'created', 'rider', { via: s.via || 'api' });
    return getSr(id);
  }
  async function createScheduled(user, b, opts) {
    const o = opts || {}; const nowMs = o.now || clock();
    const prefer = readFemalePreference(user, b);
    const ceid = readClientEventId(b) || o.client_event_id || null;
    if (ceid) { const dup = db.prepare('SELECT * FROM scheduled_rides WHERE rider_id = ? AND client_event_id = ?').get(user.id, ceid); if (dup) return { row: dup, replayed: true }; }
    const pickup = readPlace(b.pickup, 'pickup'), dropoff = readPlace(b.dropoff, 'dropoff');
    const vt = readVehicle(b.vehicle_type), pay = readPayment(b.payment_method), tz = readTz(b), ms = readWhen(b, tz);
    checkLead(ms, nowMs);
    const wilaya = pickupWilaya(pickup, b);
    const est = await estimate(pickup, dropoff, vt, wilaya);
    const row = withTransaction(db, () => insertScheduled(user, { pickup, dropoff, vehicle_type: vt, payment_method: pay, ms, tz, est, wilaya, prefer_female: prefer, client_event_id: ceid, via: o.via }));
    ensureProposals(row, nowMs);
    return { row, replayed: false };
  }
  function scheduledOut(sr) {
    const prof = sr.driver_id ? getDriverProfile(sr.driver_id) : null;
    const open = !sr.driver_id && db.prepare("SELECT 1 FROM scheduled_proposals WHERE scheduled_ride_id = ? AND status = 'proposed'").get(sr.id);
    const p = localParts(msOf(sr), sr.tz || TZ_DEFAULT);
    return { id: sr.id, status: sr.status, pickup: { address_text: sr.pickup_text, latitude: sr.pickup_lat, longitude: sr.pickup_lng }, dropoff: { address_text: sr.dropoff_text, latitude: sr.dropoff_lat, longitude: sr.dropoff_lng },
      vehicle_type: sr.vehicle_type, payment_method: sr.payment_method, scheduled_at: sr.scheduled_at, when_local: p.date + ' ' + p.time, tz: sr.tz, fare_estimate_dzd: sr.fare_estimate_dzd, fare_is_estimate: true,
      distance_km: sr.distance_km, driver: prof ? driverOut(prof) : null, assignment: sr.driver_id ? 'assigned' : (open ? 'proposed' : 'none'), driver_ready: !!sr.ready_at,
      routine_id: sr.routine_id || null, ride_id: sr.ride_id || null, prefer_female_driver: !!sr.prefer_female_driver, cancel_reason: sr.cancel_reason || null, created_at: sr.created_at, updated_at: sr.updated_at };
  }
  const ownScheduled = (user, id) => { const r = isUuid(id) ? getSr(id) : null; if (!r || r.rider_id !== user.id) throw notFound('Scheduled ride'); return r; };

  // Frees the driver (assignment lost) and closes his proposal. Returns true if a driver was released.
  function releaseDriver(sr, reason) {
    const r = withTransaction(db, () => {
      const c = db.prepare("UPDATE scheduled_rides SET driver_id = NULL, status = 'scheduled', ready_at = NULL, updated_at = ? WHERE id = ? AND status = 'assigned' AND driver_id = ?").run(nowIso(), sr.id, sr.driver_id);
      if (c.changes !== 1) return false;
      db.prepare("UPDATE scheduled_proposals SET status = 'cancelled', resolved_at = ? WHERE scheduled_ride_id = ? AND driver_id = ? AND status = 'accepted'").run(nowIso(), sr.id, sr.driver_id);
      ev(sr.id, 'driver_released', reason, { driver_id: sr.driver_id });
      return true;
    });
    return r;
  }
  // A driver left: drivers who lost the race earlier get the ride back (their proposal reopens), plus new candidates. Returns the proposals now open.
  function replacementSearch(sr, nowMs) {
    const n = db.prepare("SELECT COUNT(*) AS c FROM scheduled_ride_events WHERE scheduled_ride_id = ? AND type = 'driver_released'").get(sr.id).c;
    const reopened = [];
    for (const p of db.prepare("SELECT id, driver_id FROM scheduled_proposals WHERE scheduled_ride_id = ? AND status = 'lost' AND expires_at > ?").all(sr.id, iso(nowMs)))
      if (db.prepare("UPDATE scheduled_proposals SET status = 'proposed', resolved_at = NULL, kind = 'replacement' WHERE id = ? AND status = 'lost'").run(p.id).changes === 1 && !driverBlockReason(getDriverProfile(p.driver_id), sr)) reopened.push({ id: p.id, driver_id: p.driver_id });
      else db.prepare("UPDATE scheduled_proposals SET status = 'closed', resolved_at = ? WHERE id = ? AND status = 'proposed'").run(nowIso(), p.id);
    const fresh = createProposals(sr, 'replacement', nowMs, null);
    const all = [...reopened, ...fresh];
    for (const c of all) notifyDriver(c.driver_id, 'scheduled_replacement_needed', { when: when(sr), fare: sr.fare_estimate_dzd }, { dedupe: 'prop:' + sr.id + ':' + c.driver_id + ':' + n, data: { scheduled_ride_id: sr.id, proposal_id: c.id } });
    return all;
  }
  // Passenger/system cancels a not-yet-active scheduled ride. Returns false if it was no longer cancellable.
  function cancelScheduledRow(sr, reason, actor, inTx) {
    const changed = (inTx ? (f) => f() : (f) => withTransaction(db, f))(() => {
      const c = db.prepare("UPDATE scheduled_rides SET status = 'cancelled', cancel_reason = ?, updated_at = ? WHERE id = ? AND status IN ('scheduled','assigned')").run(reason || 'cancelled', nowIso(), sr.id);
      if (c.changes !== 1) return false;
      db.prepare("UPDATE scheduled_proposals SET status = 'closed', resolved_at = ? WHERE scheduled_ride_id = ? AND status = 'proposed'").run(nowIso(), sr.id);
      if (sr.routine_id) db.prepare("UPDATE routine_occurrences SET status = ? WHERE scheduled_ride_id = ? AND status = 'generated'").run(actor === 'system' ? 'paused' : 'cancelled', sr.id);
      ev(sr.id, 'cancelled', actor, { reason });
      return true;
    });
    if (changed && sr.driver_id) notifyDriver(sr.driver_id, 'scheduled_passenger_cancelled', { when: when(sr) }, { dedupe: 'cancel:' + sr.id, data: { scheduled_ride_id: sr.id } });
    return changed;
  }
  async function cancelBooking(user, id, reason) {
    const sr = ownScheduled(user, id);
    if (sr.status === 'cancelled') return sr;
    if (sr.status === 'active' && sr.ride_id) {
      await callRoute(user, 'POST', '/rides/' + sr.ride_id + '/cancel', { reason: 'changed_plans' });
      db.prepare("UPDATE scheduled_rides SET status = 'cancelled', cancel_reason = ?, updated_at = ? WHERE id = ?").run(reason || 'cancelled', nowIso(), sr.id);
      ev(sr.id, 'cancelled', 'rider', { live: true });
      return getSr(sr.id);
    }
    if (!['scheduled', 'assigned'].includes(sr.status)) throw conflict('Ride is already ' + sr.status);
    if (!cancelScheduledRow(sr, reason || 'cancelled', 'rider')) throw conflict('Ride is already ' + getSr(sr.id).status);
    audit(user.id, user.role, 'scheduled_ride_cancelled', 'scheduled_ride', sr.id, { was: sr.status });
    return getSr(sr.id);
  }
  async function modifyScheduled(user, id, b, opts) {
    const nowMs = (opts && opts.now) || clock();
    const sr = ownScheduled(user, id);
    if (!['scheduled', 'assigned'].includes(sr.status)) throw conflict('Ride is ' + sr.status + ' and can no longer be changed');
    const tz = b.tz !== undefined ? readTz(b) : sr.tz;
    const timeGiven = b.scheduled_at !== undefined || b.local !== undefined || b.date !== undefined || b.time !== undefined;
    let ms = msOf(sr);
    if (timeGiven) {
      if ((b.date !== undefined) !== (b.time !== undefined) && b.scheduled_at === undefined && b.local === undefined) { // only one of date/time: keep the other from the current local value
        const cur = localParts(ms, tz); b = { ...b, date: b.date ?? cur.date, time: b.time ?? cur.time };
      }
      ms = readWhen(b, tz); checkLead(ms, nowMs);
    }
    const pickup = b.pickup !== undefined ? readPlace(b.pickup, 'pickup') : { address_text: sr.pickup_text, latitude: sr.pickup_lat, longitude: sr.pickup_lng };
    const dropoff = b.dropoff !== undefined ? readPlace(b.dropoff, 'dropoff') : { address_text: sr.dropoff_text, latitude: sr.dropoff_lat, longitude: sr.dropoff_lng };
    const vt = b.vehicle_type !== undefined ? readVehicle(b.vehicle_type) : sr.vehicle_type;
    if (!timeGiven && b.pickup === undefined && b.dropoff === undefined && b.vehicle_type === undefined) throw badRequest('nothing to change');
    const wilaya = b.pickup !== undefined ? pickupWilaya(pickup, b) : sr.pickup_wilaya;
    const est = await estimate(pickup, dropoff, vt, wilaya);
    const upd = withTransaction(db, () => {
      const c = db.prepare(`UPDATE scheduled_rides SET pickup_text=?, pickup_lat=?, pickup_lng=?, dropoff_text=?, dropoff_lat=?, dropoff_lng=?, vehicle_type=?, scheduled_at=?, tz=?, fare_estimate_dzd=?, distance_km=?, duration_minutes=?, pickup_wilaya=?, ready_at=NULL, updated_at=?
        WHERE id = ? AND status IN ('scheduled','assigned')`).run(pickup.address_text, pickup.latitude, pickup.longitude, dropoff.address_text, dropoff.latitude, dropoff.longitude, vt, iso(ms), tz, est.fare, est.distance_km, est.duration_minutes, wilaya ? normWilaya(wilaya) : null, nowIso(), sr.id);
      if (c.changes !== 1) throw conflict('Ride can no longer be changed');
      db.prepare("UPDATE scheduled_proposals SET status = 'closed', resolved_at = ? WHERE scheduled_ride_id = ? AND status = 'proposed'").run(nowIso(), sr.id);
      ev(sr.id, 'modified', 'rider', { time: timeGiven });
      return getSr(sr.id);
    });
    if (upd.driver_id) {
      const prof = getDriverProfile(upd.driver_id); const reason = driverBlockReason(prof, upd);
      if (reason && releaseDriver(upd, 'reschedule_' + reason)) {
        notifyDriver(prof.id, 'scheduled_assignment_lost', { when: when(upd) }, { dedupe: 'lost:' + upd.id + ':' + nowMs, data: { scheduled_ride_id: upd.id } });
        const fresh = getSr(upd.id); const created = replacementSearch(fresh, nowMs);
        sendProactive(upd.rider_id, created.length ? 'scheduled_driver_lost' : 'scheduled_no_replacement', { when: when(fresh) }, { dedupe: 'driverlost:' + upd.id + ':' + nowMs, data: { scheduled_ride_id: upd.id } });
      } else if (!reason) notifyDriver(upd.driver_id, 'scheduled_rescheduled', { when: when(upd) }, { dedupe: 'resched:' + upd.id + ':' + upd.updated_at, data: { scheduled_ride_id: upd.id } });
    } else ensureProposals(getSr(upd.id), nowMs);
    audit(user.id, user.role, 'scheduled_ride_modified', 'scheduled_ride', sr.id, null);
    return getSr(sr.id);
  }
  function listUpcoming(user) {
    const rows = db.prepare("SELECT * FROM scheduled_rides WHERE rider_id = ? AND status IN ('scheduled','assigned','active') ORDER BY scheduled_at LIMIT 30").all(user.id);
    const routines = db.prepare("SELECT * FROM routines WHERE user_id = ? AND status IN ('active','paused') ORDER BY created_at LIMIT 20").all(user.id);
    const live = db.prepare("SELECT id, status, pickup_text, dropoff_text, fare_dzd FROM rides WHERE rider_id = ? AND status IN ('searching','offered','counter_offered','accepted','matched','driver_en_route','arrived','in_progress') ORDER BY created_at DESC LIMIT 5").all(user.id);
    return { scheduled_rides: rows.map(scheduledOut), routines: routines.map((r) => routineOut(r)), live_rides: live.map((r) => ({ id: r.id, status: r.status, pickup: r.pickup_text, dropoff: r.dropoff_text, fare_dzd: r.fare_dzd })) };
  }
  // Honest status facts for explain_status / the model: only what the database says.
  function explainStatus(user, id) {
    const sr = isUuid(id) ? getSr(id) : null;
    if (sr && sr.rider_id === user.id) return { kind: 'scheduled_ride', ...scheduledOut(sr), driver_assigned_recorded: !!sr.driver_id && ['assigned', 'active', 'completed'].includes(sr.status) };
    const r = isUuid(id) ? db.prepare('SELECT * FROM rides WHERE id = ? AND rider_id = ?').get(id, user.id) : null;
    if (r) return { kind: 'ride', id: r.id, status: r.status, driver_assigned_recorded: !!r.driver_id, fare_dzd: r.fare_dzd };
    throw notFound('Booking');
  }

  // ---------------------------------------------------------------- assignment (driver side)
  function assignInTx(profile, sr, proposal, nowIsoStr, lost) {
    const c = db.prepare("UPDATE scheduled_rides SET driver_id = ?, status = 'assigned', updated_at = ? WHERE id = ? AND driver_id IS NULL AND status = 'scheduled'").run(profile.id, nowIsoStr, sr.id);
    if (c.changes !== 1) return false;
    db.prepare("UPDATE scheduled_proposals SET status = 'accepted', resolved_at = ? WHERE id = ?").run(nowIsoStr, proposal.id);
    for (const o of db.prepare("SELECT id, driver_id FROM scheduled_proposals WHERE scheduled_ride_id = ? AND id != ? AND status = 'proposed'").all(sr.id, proposal.id)) {
      db.prepare("UPDATE scheduled_proposals SET status = 'lost', resolved_at = ? WHERE id = ?").run(nowIsoStr, o.id); lost.push({ driver_id: o.driver_id, sr });
    }
    ev(sr.id, 'driver_assigned', 'driver', { driver_id: profile.id, proposal_id: proposal.id });
    return true;
  }
  function loadOwnProposals(profile, ids) {
    if (!Array.isArray(ids) || !ids.length || ids.length > 20 || ids.some((x) => !isUuid(x)) || new Set(ids).size !== ids.length) throw badRequest('proposal_ids must be 1..20 distinct UUIDs', { field: 'proposal_ids' });
    return ids.map((id) => { const p = db.prepare('SELECT * FROM scheduled_proposals WHERE id = ?').get(id); if (!p || p.driver_id !== profile.id) throw notFound('Proposal'); return p; });
  }
  // All-or-nothing by default. Conflicts inside the set and with the programme already accepted are refused with the ids that clash.
  function acceptProposals(profile, ids, allowPartial, nowMs) {
    const props = loadOwnProposals(profile, ids);
    const accepted = [], rejected = [], lost = [];
    const stamp = nowIso();
    withTransaction(db, () => {
      const srs = props.map((p) => ({ p, sr: getSr(p.scheduled_ride_id) })).sort((a, b) => (a.sr.scheduled_at < b.sr.scheduled_at ? -1 : 1));
      const took = [];
      for (const { p, sr } of srs) {
        let reason = null;
        if (p.status !== 'proposed') reason = p.status === 'lost' || p.status === 'closed' ? 'taken' : p.status;
        else if (p.expires_at <= iso(nowMs)) reason = 'expired';
        else if (sr.status !== 'scheduled' || sr.driver_id) reason = 'taken';
        else { reason = driverBlockReason(profile, sr); if (!reason && took.some((o) => !gapOk(o, sr))) reason = 'time_conflict'; }
        if (!reason && !assignInTx(profile, sr, p, stamp, lost)) reason = 'taken';
        if (reason) rejected.push({ proposal_id: p.id, scheduled_ride_id: sr.id, reason }); else { accepted.push(sr.id); took.push(sr); }
      }
      if (rejected.length && !allowPartial) {
        const code = rejected.some((r) => r.reason === 'time_conflict') ? 'SCHEDULE_CONFLICT' : rejected.some((r) => r.reason === 'taken') ? 'SCHEDULED_RIDE_TAKEN' : rejected.some((r) => r.reason === 'commission_overdue') ? 'COMMISSION_OVERDUE' : 'PROPOSAL_NOT_AVAILABLE';
        throw new ApiError(409, code, 'None of the rides was assigned: ' + rejected.map((r) => r.reason).join(', '), { rejected });
      }
    });
    const fresh = accepted.map(getSr);
    for (const sr of fresh) sendProactive(sr.rider_id, 'scheduled_driver_assigned', { when: when(sr), fare: sr.fare_estimate_dzd }, { dedupe: 'assigned:' + sr.id + ':' + profile.id, data: { scheduled_ride_id: sr.id } });
    if (fresh.length) sendProactive(profile.user_id, 'scheduled_programme_accepted', { n: fresh.length, list: fresh.map((s) => localParts(msOf(s), s.tz).time).join(', ') }, { dedupe: 'prog:' + fresh.map((s) => s.id).sort().join(','), data: { scheduled_ride_ids: fresh.map((s) => s.id) } });
    for (const l of lost) notifyDriver(l.driver_id, 'scheduled_proposal_lost', { when: when(l.sr) }, { dedupe: 'plost:' + l.sr.id + ':' + l.driver_id, data: { scheduled_ride_id: l.sr.id } });
    return { accepted: fresh, rejected };
  }
  function driverView(sr, profile) {
    const p = localParts(msOf(sr), sr.tz);
    return { id: sr.id, pickup: { address_text: sr.pickup_text, latitude: sr.pickup_lat, longitude: sr.pickup_lng }, dropoff: { address_text: sr.dropoff_text, latitude: sr.dropoff_lat, longitude: sr.dropoff_lng },
      vehicle_type: sr.vehicle_type, scheduled_at: sr.scheduled_at, when_local: p.date + ' ' + p.time, tz: sr.tz, fare_estimate_dzd: sr.fare_estimate_dzd, fare_is_estimate: true, distance_km: sr.distance_km,
      prefer_female_driver: !!sr.prefer_female_driver, status: sr.status, ready: !!sr.ready_at, ride_id: sr.ride_id || null };
  }
  route('GET', '/drivers/scheduled-proposals', 'required', (ctx) => {
    const { profile } = requireDriverProfile(ctx);
    const nowI = nowIso();
    db.prepare("UPDATE scheduled_proposals SET status = 'expired', resolved_at = ? WHERE driver_id = ? AND status = 'proposed' AND expires_at <= ?").run(nowI, profile.id, nowI);
    const rows = db.prepare("SELECT * FROM scheduled_proposals WHERE driver_id = ? AND status = 'proposed' ORDER BY created_at DESC LIMIT 100").all(profile.id);
    const data = rows.map((p) => { const sr = getSr(p.scheduled_ride_id); return { id: p.id, kind: p.kind, status: p.status, expires_at: p.expires_at, scheduled_ride: driverView(sr, profile), conflicts: driverConflicts(profile.id, sr).map((c) => c.id) }; })
      .sort((a, b) => (a.scheduled_ride.scheduled_at < b.scheduled_ride.scheduled_at ? -1 : 1));
    return { status: 200, body: { data, guaranteed: false } };
  });
  function respondAccept(ctx, ids, partial) {
    const { profile } = requireDriverProfile(ctx);
    const r = acceptProposals(profile, ids, partial, clock());
    return { status: 200, body: { accepted: r.accepted.map((s) => driverView(s, profile)), rejected: r.rejected, confirmed_by_backend: true } };
  }
  route('POST', '/drivers/scheduled-proposals/accept-bundle', 'required', (ctx) => respondAccept(ctx, ctx.body.proposal_ids, ctx.body.allow_partial === true), { idem: true });
  route('POST', '/drivers/scheduled-proposals/:id/accept', 'required', (ctx) => { if (!isUuid(ctx.params.id)) throw notFound('Proposal'); return respondAccept(ctx, [ctx.params.id], false); }, { idem: true });
  route('POST', '/drivers/scheduled-proposals/:id/decline', 'required', (ctx) => {
    const { profile } = requireDriverProfile(ctx);
    const p = isUuid(ctx.params.id) ? db.prepare('SELECT * FROM scheduled_proposals WHERE id = ?').get(ctx.params.id) : null;
    if (!p || p.driver_id !== profile.id) throw notFound('Proposal');
    if (p.status !== 'proposed') throw conflict('Proposal is already ' + p.status);
    db.prepare("UPDATE scheduled_proposals SET status = 'declined', resolved_at = ? WHERE id = ? AND status = 'proposed'").run(nowIso(), p.id);
    return { status: 200, body: { id: p.id, status: 'declined' } };
  });
  route('GET', '/drivers/scheduled-rides', 'required', (ctx) => {
    const { profile } = requireDriverProfile(ctx);
    const from = typeof ctx.query.from === 'string' && !Number.isNaN(Date.parse(ctx.query.from)) ? new Date(Date.parse(ctx.query.from)).toISOString() : new Date(clock() - 3600000).toISOString();
    const rows = db.prepare("SELECT * FROM scheduled_rides WHERE driver_id = ? AND status IN ('assigned','active') AND scheduled_at >= ? ORDER BY scheduled_at LIMIT 100").all(profile.id, from);
    return { status: 200, body: { data: rows.map((s) => driverView(s, profile)) } };
  });
  function ownDriverRide(ctx) {
    const { profile } = requireDriverProfile(ctx);
    const sr = isUuid(ctx.params.id) ? getSr(ctx.params.id) : null;
    if (!sr || sr.driver_id !== profile.id) throw notFound('Scheduled ride');
    return { profile, sr };
  }
  route('POST', '/drivers/scheduled-rides/:id/cancel', 'required', async (ctx) => {
    const { profile, sr } = ownDriverRide(ctx);
    if (sr.status !== 'assigned') throw conflict('Ride is ' + sr.status + '; only a not-yet-started assignment can be cancelled here');
    if (!releaseDriver(sr, 'driver_cancel')) throw conflict('Ride is no longer assigned to you');
    audit(ctx.user.id, ctx.user.role, 'scheduled_driver_cancelled', 'scheduled_ride', sr.id, { reason: typeof ctx.body.reason === 'string' ? ctx.body.reason.slice(0, 200) : null });
    const fresh = getSr(sr.id), created = replacementSearch(fresh, clock());
    sendProactive(sr.rider_id, created.length ? 'scheduled_driver_lost' : 'scheduled_no_replacement', { when: when(fresh) }, { dedupe: 'driverlost:' + sr.id + ':' + profile.id, data: { scheduled_ride_id: sr.id } });
    return { status: 200, body: { id: sr.id, status: 'released', replacement_proposals: created.length } };
  }, { idem: true });
  route('POST', '/drivers/scheduled-rides/:id/ready', 'required', (ctx) => {
    const { sr } = ownDriverRide(ctx);
    if (sr.status !== 'assigned') throw conflict('Ride is ' + sr.status);
    db.prepare('UPDATE scheduled_rides SET ready_at = ?, updated_at = ? WHERE id = ?').run(nowIso(), nowIso(), sr.id); ev(sr.id, 'driver_ready', 'driver', null);
    return { status: 200, body: { id: sr.id, ready: true } };
  });

  // ---------------------------------------------------------------- night dispatch
  function runNightDispatch(serviceDate, nowMs) {
    const start = iso(zonedToUtcMs(serviceDate, '00:00', TZ_DEFAULT)), end = iso(zonedToUtcMs(addDays(serviceDate, 1), '00:00', TZ_DEFAULT));
    db.prepare('INSERT INTO night_dispatch_runs (id, service_date, started_at) VALUES (?,?,?) ON CONFLICT(service_date) DO NOTHING').run(uuid(), serviceDate, nowIso());
    const run = db.prepare('SELECT * FROM night_dispatch_runs WHERE service_date = ?').get(serviceDate);
    const rides = db.prepare("SELECT * FROM scheduled_rides WHERE status = 'scheduled' AND driver_id IS NULL AND scheduled_at >= ? AND scheduled_at < ? ORDER BY scheduled_at").all(start, end);
    const perDriver = new Map(); let created = 0;
    for (const sr of rides) for (const c of createProposals(sr, 'night', nowMs, run.id)) { created++; perDriver.set(c.driver_id, (perDriver.get(c.driver_id) || 0) + 1); }
    for (const [driverId, n] of perDriver) notifyDriver(driverId, 'night_dispatch_available', { n, date: serviceDate }, { dedupe: 'night:' + serviceDate + ':' + n, data: { service_date: serviceDate, count: n }, now: nowMs });
    db.prepare('UPDATE night_dispatch_runs SET finished_at = ?, rides_considered = rides_considered + ?, proposals_created = proposals_created + ?, drivers_notified = drivers_notified + ? WHERE id = ?').run(nowIso(), rides.length, created, perDriver.size, run.id);
    return { service_date: serviceDate, rides_considered: rides.length, proposals_created: created, drivers_notified: perDriver.size };
  }
  function maybeNightDispatch(nowMs) {
    const lp = localParts(nowMs, TZ_DEFAULT);
    // catch-up: if the run for TODAY's rides never happened (server down at 20:00, rides booked after midnight for the same morning), run it now, silently
    if (!db.prepare('SELECT 1 FROM night_dispatch_runs WHERE service_date = ?').get(lp.date)) runNightDispatch(lp.date, nowMs);
    if (lp.hour < NIGHT_HOUR) return null;
    const d = addDays(lp.date, 1);
    if (db.prepare('SELECT 1 FROM night_dispatch_runs WHERE service_date = ?').get(d)) return null;
    return runNightDispatch(d, nowMs);
  }
  route('POST', '/admin/scheduling/night-dispatch/run', 'perm:rides.manage', (ctx) => {
    const d = ctx.body.service_date;
    if (d !== undefined && !isDateStr(d)) throw badRequest('service_date must be YYYY-MM-DD', { field: 'service_date' });
    const nowMs = clock();
    const out = runNightDispatch(d || addDays(localParts(nowMs, TZ_DEFAULT).date, 1), nowMs);
    audit(ctx.user.id, ctx.user.role, 'night_dispatch_run', 'night_dispatch', out.service_date, out);
    return { status: 200, body: out };
  });
  route('POST', '/admin/scheduling/tick', 'perm:rides.manage', async (ctx) => {
    let nowMs = clock();
    if (ctx.body.now !== undefined) {
      if (process.env.AI_TEST_CLOCK !== 'true') throw forbidden('Clock override is disabled');
      nowMs = Date.parse(ctx.body.now); if (!Number.isFinite(nowMs)) throw badRequest('now must be an ISO time', { field: 'now' });
    }
    return { status: 200, body: await tick(nowMs) };
  });

  // ---------------------------------------------------------------- routines
  function routineOut(r, detail) {
    const o = { id: r.id, name: r.name, status: r.status, frequency: r.frequency, weekdays: r.weekdays ? JSON.parse(r.weekdays) : null, day_of_month: r.day_of_month, time: r.time_local, tz: r.tz,
      pickup: { address_text: r.pickup_text, latitude: r.pickup_lat, longitude: r.pickup_lng }, dropoff: { address_text: r.dropoff_text, latitude: r.dropoff_lat, longitude: r.dropoff_lng },
      vehicle_type: r.vehicle_type, payment_method: r.payment_method, prefer_female_driver: !!r.prefer_female_driver, preferred_driver_id: r.preferred_driver_id || null,
      start_date: r.start_date, end_date: r.end_date || null, exceptions: JSON.parse(r.exceptions || '[]'), created_at: r.created_at, updated_at: r.updated_at };
    if (detail) o.upcoming = db.prepare("SELECT o.occurrence_date, o.status, o.scheduled_ride_id FROM routine_occurrences o WHERE o.routine_id = ? AND o.occurrence_date >= ? ORDER BY o.occurrence_date LIMIT 20").all(r.id, localParts(clock(), r.tz).date);
    return o;
  }
  function readRoutine(b, cur) {
    const g = (k, d) => (b[k] !== undefined ? b[k] : d);
    const frequency = g('frequency', cur && cur.frequency);
    if (!['daily', 'weekly', 'monthly'].includes(frequency)) throw badRequest('frequency must be daily, weekly or monthly', { field: 'frequency' });
    let weekdays = b.weekdays !== undefined ? b.weekdays : (cur && cur.weekdays ? JSON.parse(cur.weekdays) : null);
    let dom = b.day_of_month !== undefined ? b.day_of_month : (cur && cur.day_of_month);
    if (frequency === 'weekly') { if (!Array.isArray(weekdays) || !weekdays.length || weekdays.length > 7 || !weekdays.every((x) => Number.isInteger(x) && x >= 1 && x <= 7)) throw badRequest('weekdays must be a non-empty array of 1..7 (1=Monday)', { field: 'weekdays' }); weekdays = [...new Set(weekdays)].sort(); } else weekdays = null;
    if (frequency === 'monthly') { if (!Number.isInteger(dom) || dom < 1 || dom > 31) throw badRequest('day_of_month must be 1..31', { field: 'day_of_month' }); } else dom = null;
    const time = g('time', cur && cur.time_local); if (!isTimeStr(time)) throw badRequest('time must be HH:MM', { field: 'time' });
    const start = g('start_date', cur && cur.start_date); if (!isDateStr(start)) throw badRequest('start_date must be YYYY-MM-DD', { field: 'start_date' });
    const end = b.end_date !== undefined ? b.end_date : (cur && cur.end_date); if (end !== null && end !== undefined && (!isDateStr(end) || end < start)) throw badRequest('end_date must be YYYY-MM-DD and not before start_date', { field: 'end_date' });
    const name = b.name !== undefined ? b.name : (cur && cur.name); if (name != null && (typeof name !== 'string' || name.length > 80)) throw badRequest('name must be a string of at most 80 chars', { field: 'name' });
    return { frequency, weekdays, dom, time, start, end: end || null, name: name || null, tz: b.tz !== undefined || !cur ? readTz(b) : cur.tz,
      pickup: b.pickup !== undefined || !cur ? readPlace(b.pickup, 'pickup') : { address_text: cur.pickup_text, latitude: cur.pickup_lat, longitude: cur.pickup_lng },
      dropoff: b.dropoff !== undefined || !cur ? readPlace(b.dropoff, 'dropoff') : { address_text: cur.dropoff_text, latitude: cur.dropoff_lat, longitude: cur.dropoff_lng },
      vt: b.vehicle_type !== undefined || !cur ? readVehicle(b.vehicle_type) : cur.vehicle_type, pay: b.payment_method !== undefined || !cur ? readPayment(b.payment_method) : cur.payment_method };
  }
  function readPreferredDriver(b, cur) {
    if (b.preferred_driver_id === undefined) return cur ? cur.preferred_driver_id : null;
    if (b.preferred_driver_id === null) return null;
    if (!isUuid(b.preferred_driver_id) || !getDriverProfile(b.preferred_driver_id)) throw badRequest('preferred_driver_id is not a known driver', { field: 'preferred_driver_id' });
    return b.preferred_driver_id;
  }
  const ownRoutine = (user, id) => { const r = isUuid(id) ? db.prepare('SELECT * FROM routines WHERE id = ?').get(id) : null; if (!r || r.user_id !== user.id || r.status === 'deleted') throw notFound('Routine'); return r; };
  async function createRoutine(user, b, via, nowMs) {
    const x = readRoutine(b, null); const prefer = readFemalePreference(user, b); const pd = readPreferredDriver(b, null);
    const id = uuid(), t = nowIso();
    db.prepare(`INSERT INTO routines (id, user_id, name, frequency, weekdays, day_of_month, time_local, tz, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng, vehicle_type, payment_method,
      prefer_female_driver, preferred_driver_id, start_date, end_date, status, exceptions, approved_at, created_via, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'active','[]',?,?,?,?)`)
      .run(id, user.id, x.name, x.frequency, x.weekdays ? JSON.stringify(x.weekdays) : null, x.dom, x.time, x.tz, x.pickup.address_text, x.pickup.latitude, x.pickup.longitude, x.dropoff.address_text, x.dropoff.latitude, x.dropoff.longitude,
        x.vt, x.pay, prefer, pd, x.start, x.end, t, via || 'api', t, t);
    audit(user.id, user.role, 'routine_created', 'routine', id, { via: via || 'api', frequency: x.frequency });
    await generateRoutines({ only: id, now: nowMs || clock() });
    return db.prepare('SELECT * FROM routines WHERE id = ?').get(id);
  }
  // Cancels future generated occurrences that can still be cancelled; they become 'paused' (regenerated on resume/edit) or 'deleted'.
  function retireOccurrences(r, fromDate, newStatus, nowMs) {
    let n = 0;
    for (const o of db.prepare("SELECT * FROM routine_occurrences WHERE routine_id = ? AND occurrence_date >= ? AND status = 'generated'").all(r.id, fromDate)) {
      const sr = o.scheduled_ride_id ? getSr(o.scheduled_ride_id) : null;
      if (sr && ['scheduled', 'assigned'].includes(sr.status)) { if (cancelScheduledRow(sr, 'routine_' + newStatus, 'system')) n++; }
      if (newStatus === 'deleted') db.prepare("UPDATE routine_occurrences SET status = 'cancelled' WHERE id = ? AND status IN ('generated','paused')").run(o.id);
    }
    return n;
  }
  async function modifyRoutine(user, id, b, nowMs) {
    const cur = ownRoutine(user, id); const x = readRoutine(b, cur); const prefer = b.prefer_female_driver !== undefined ? readFemalePreference(user, b) : cur.prefer_female_driver; const pd = readPreferredDriver(b, cur);
    const today = localParts(nowMs, x.tz).date;
    retireOccurrences(cur, today, 'paused', nowMs);
    db.prepare(`UPDATE routines SET name=?, frequency=?, weekdays=?, day_of_month=?, time_local=?, tz=?, pickup_text=?, pickup_lat=?, pickup_lng=?, dropoff_text=?, dropoff_lat=?, dropoff_lng=?, vehicle_type=?, payment_method=?,
      prefer_female_driver=?, preferred_driver_id=?, start_date=?, end_date=?, updated_at=? WHERE id=?`).run(x.name, x.frequency, x.weekdays ? JSON.stringify(x.weekdays) : null, x.dom, x.time, x.tz, x.pickup.address_text, x.pickup.latitude, x.pickup.longitude,
        x.dropoff.address_text, x.dropoff.latitude, x.dropoff.longitude, x.vt, x.pay, prefer, pd, x.start, x.end, nowIso(), cur.id);
    audit(user.id, user.role, 'routine_modified', 'routine', cur.id, null);
    if (cur.status === 'active') await generateRoutines({ only: cur.id, now: nowMs });
    return db.prepare('SELECT * FROM routines WHERE id = ?').get(cur.id);
  }
  async function setRoutineStatus(user, id, to, nowMs) {
    const r = ownRoutine(user, id);
    if (to === 'paused') { if (r.status !== 'active') throw conflict('Routine is ' + r.status); retireOccurrences(r, localParts(nowMs, r.tz).date, 'paused', nowMs); }
    if (to === 'active' && r.status !== 'paused') throw conflict('Routine is ' + r.status);
    db.prepare('UPDATE routines SET status = ?, updated_at = ? WHERE id = ?').run(to, nowIso(), r.id);
    audit(user.id, user.role, 'routine_' + (to === 'paused' ? 'paused' : 'resumed'), 'routine', r.id, null);
    if (to === 'active') await generateRoutines({ only: r.id, now: nowMs });
    return db.prepare('SELECT * FROM routines WHERE id = ?').get(r.id);
  }
  async function deleteRoutine(user, id, nowMs) {
    const r = ownRoutine(user, id);
    retireOccurrences(r, localParts(nowMs, r.tz).date, 'deleted', nowMs);
    db.prepare("UPDATE routines SET status = 'deleted', updated_at = ? WHERE id = ?").run(nowIso(), r.id);
    audit(user.id, user.role, 'routine_deleted', 'routine', r.id, null);
    return { deleted: true };
  }
  async function skipRoutineDay(user, id, date, skip, nowMs) {
    const r = ownRoutine(user, id);
    if (!isDateStr(date)) throw badRequest('date must be YYYY-MM-DD', { field: 'date' });
    const ex = new Set(JSON.parse(r.exceptions || '[]'));
    if (skip) {
      ex.add(date);
      db.prepare('UPDATE routines SET exceptions = ?, updated_at = ? WHERE id = ?').run(JSON.stringify([...ex].sort()), nowIso(), r.id);
      const o = db.prepare("SELECT * FROM routine_occurrences WHERE routine_id = ? AND occurrence_date = ? AND status = 'generated'").get(r.id, date);
      if (o) { const sr = getSr(o.scheduled_ride_id); if (sr && ['scheduled', 'assigned'].includes(sr.status)) cancelScheduledRow(sr, 'routine_skipped', 'system'); db.prepare("UPDATE routine_occurrences SET status = 'skipped' WHERE id = ?").run(o.id); }
      else db.prepare('INSERT INTO routine_occurrences (id, routine_id, user_id, occurrence_date, status, created_at) VALUES (?,?,?,?,?,?) ON CONFLICT(routine_id, occurrence_date) DO NOTHING').run(uuid(), r.id, user.id, date, 'skipped', nowIso());
    } else {
      ex.delete(date);
      db.prepare('UPDATE routines SET exceptions = ?, updated_at = ? WHERE id = ?').run(JSON.stringify([...ex].sort()), nowIso(), r.id);
      db.prepare("UPDATE routine_occurrences SET status = 'paused' WHERE routine_id = ? AND occurrence_date = ? AND status = 'skipped'").run(r.id, date);
      if (r.status === 'active') await generateRoutines({ only: r.id, now: nowMs });
    }
    audit(user.id, user.role, skip ? 'routine_day_skipped' : 'routine_day_restored', 'routine', r.id, { date });
    return db.prepare('SELECT * FROM routines WHERE id = ?').get(r.id);
  }
  // Dry validation for the AI confirm step: nothing is written.
  async function previewRoutine(user, b, nowMs) {
    const x = readRoutine(b, null); readFemalePreference(user, b);
    const est = await estimate(x.pickup, x.dropoff, x.vt, pickupWilaya(x.pickup, b));
    const today = localParts(nowMs, x.tz).date;
    return { x, est, next_dates: routineDates({ frequency: x.frequency, weekdays: x.weekdays ? JSON.stringify(x.weekdays) : null, day_of_month: x.dom, start_date: x.start, end_date: x.end, exceptions: '[]' }, today > x.start ? today : x.start, addDays(today, HORIZON_DAYS)) };
  }
  const validateRoutineChange = (user, id, b) => { const cur = ownRoutine(user, id); readRoutine(b, cur); return cur; };
  // Idempotent: the (routine, date) row is claimed first (UNIQUE), the ride is created in the same transaction. Re-running creates nothing new.
  async function generateRoutines(o) {
    const nowMs = (o && o.now) || clock(); let made = 0;
    const list = o && o.only ? db.prepare("SELECT * FROM routines WHERE id = ? AND status = 'active'").all(o.only) : db.prepare("SELECT * FROM routines WHERE status = 'active'").all();
    for (const r of list) {
      const user = getUser(r.user_id); if (!user || user.deleted_at) continue;
      const today = localParts(nowMs, r.tz).date; const from = today > r.start_date ? today : r.start_date;
      let to = addDays(today, HORIZON_DAYS); if (r.end_date && r.end_date < to) to = r.end_date;
      const todo = routineDates(r, from, to).filter((d) => {
        if (zonedToUtcMs(d, r.time_local, r.tz) < nowMs + LEAD_MIN * 60000) return false;
        const oc = db.prepare('SELECT status FROM routine_occurrences WHERE routine_id = ? AND occurrence_date = ?').get(r.id, d);
        return !oc || oc.status === 'paused';
      });
      if (!todo.length) continue;
      const pickup = { address_text: r.pickup_text, latitude: r.pickup_lat, longitude: r.pickup_lng }, dropoff = { address_text: r.dropoff_text, latitude: r.dropoff_lat, longitude: r.dropoff_lng };
      const wilaya = pickupWilaya(placeIn({ ...pickup, wilaya: null }), {}) || null;
      const est = await estimate(pickup, dropoff, r.vehicle_type, wilaya);
      const created = [];
      for (const d of todo) {
        const ms = zonedToUtcMs(d, r.time_local, r.tz);
        const row = withTransaction(db, () => {
          const oc = db.prepare('SELECT * FROM routine_occurrences WHERE routine_id = ? AND occurrence_date = ?').get(r.id, d);
          let ocId;
          if (!oc) { if (db.prepare('INSERT INTO routine_occurrences (id, routine_id, user_id, occurrence_date, status, created_at) VALUES (?,?,?,?,?,?) ON CONFLICT(routine_id, occurrence_date) DO NOTHING').run(ocId = uuid(), r.id, r.user_id, d, 'generated', nowIso()).changes !== 1) return null; }
          else { ocId = oc.id; if (db.prepare("UPDATE routine_occurrences SET status = 'generated' WHERE id = ? AND status = 'paused'").run(oc.id).changes !== 1) return null; }
          const sr = insertScheduled(user, { pickup, dropoff, vehicle_type: r.vehicle_type, payment_method: r.payment_method, ms, tz: r.tz, est, wilaya, prefer_female: r.prefer_female_driver, routine_id: r.id, occurrence_date: d, via: 'routine' });
          db.prepare('UPDATE routine_occurrences SET scheduled_ride_id = ? WHERE id = ?').run(sr.id, ocId);
          return sr;
        });
        if (row) { created.push(row); made++; }
      }
      for (const sr of created) ensureProposals(sr, nowMs);
      if (created.length && o && o.notify) sendProactive(r.user_id, 'routine_generated', { n: created.length }, { dedupe: 'rgen:' + r.id + ':' + created[0].occurrence_date, data: { routine_id: r.id }, now: nowMs });
    }
    return made;
  }

  // ---------------------------------------------------------------- activation: scheduled -> live ride
  async function activate(sr, nowMs) {
    const prev = sr.status;
    if (db.prepare("UPDATE scheduled_rides SET status = 'activating', updated_at = ? WHERE id = ? AND status = ?").run(nowIso(), sr.id, prev).changes !== 1) return false;
    const user = getUser(sr.rider_id);
    let driver = sr.driver_id ? getDriverProfile(sr.driver_id) : null;
    const fail = (why) => { db.prepare("UPDATE scheduled_rides SET status = 'no_driver', cancel_reason = ?, updated_at = ? WHERE id = ?").run(why, nowIso(), sr.id); ev(sr.id, 'activation_failed', 'system', { why }); sendProactive(sr.rider_id, 'scheduled_no_driver', { when: when(sr) }, { dedupe: 'nodrv:' + sr.id, data: { scheduled_ride_id: sr.id } }); return true; };
    if (!user || user.deleted_at || user.status !== 'active') return fail('rider_unavailable');
    if (driver) { const why = driverBlockReason(driver, { ...sr, driver_id: null }); if (why && why !== 'time_conflict') { driver = null; ev(sr.id, 'driver_released', 'system', { why }); notifyDriver(sr.driver_id, 'scheduled_assignment_lost', { when: when(sr) }, { dedupe: 'lost:' + sr.id + ':act', data: { scheduled_ride_id: sr.id } }); } }
    let ride;
    try {
      const res = await createRideCore(user, { pickup: { address_text: sr.pickup_text, latitude: sr.pickup_lat, longitude: sr.pickup_lng, wilaya: sr.pickup_wilaya }, dropoff: { address_text: sr.dropoff_text, latitude: sr.dropoff_lat, longitude: sr.dropoff_lng },
        vehicle_type: sr.vehicle_type, payment_method: sr.payment_method, prefer_female_driver: !!sr.prefer_female_driver, scheduled_for: sr.scheduled_at, client_event_id: 'sr-' + sr.id });
      ride = res.ride;
    } catch (e) { if (driver) notifyDriver(driver.id, 'scheduled_assignment_lost', { when: when(sr) }, { dedupe: 'lost:' + sr.id + ':act', data: { scheduled_ride_id: sr.id } }); return fail('ride_create_failed'); }
    const t = nowIso();
    withTransaction(db, () => {
      if (driver) {
        db.prepare("UPDATE rides SET status = 'accepted', driver_id = ?, updated_at = ? WHERE id = ?").run(driver.id, t, ride.id);
        const tripId = uuid();
        db.prepare('INSERT INTO trips (id, ride_id, rider_id, driver_id, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?)').run(tripId, ride.id, sr.rider_id, driver.id, 'matched', t, t);
        db.prepare('INSERT INTO trip_status_events (id, trip_id, from_status, to_status, actor, created_at) VALUES (?,?,?,?,?,?)').run(uuid(), tripId, null, 'matched', 'driver', t);
      } else db.prepare('UPDATE rides SET expires_at = ? WHERE id = ?').run(iso(nowMs + 10 * 60000), ride.id);
      db.prepare("UPDATE scheduled_rides SET status = 'active', ride_id = ?, driver_id = ?, updated_at = ? WHERE id = ?").run(ride.id, driver ? driver.id : null, t, sr.id);
      ev(sr.id, 'activated', 'system', { ride_id: ride.id, with_driver: !!driver });
    });
    if (driver) {
      notify(sr.rider_id, 'ride_matched', 'Your scheduled ride is starting', 'Your driver is assigned for the ride on ' + when(sr) + '.', { ride_id: ride.id, scheduled_ride_id: sr.id });
      notifyDriver(driver.id, 'scheduled_ride_reminder', { when: when(sr) }, { priority: 'high', dedupe: 'start:' + sr.id, data: { ride_id: ride.id, scheduled_ride_id: sr.id } });
    } else sendProactive(sr.rider_id, 'scheduled_searching', { when: when(sr) }, { dedupe: 'search:' + sr.id, data: { ride_id: ride.id, scheduled_ride_id: sr.id } });
    return true;
  }
  async function activateDue(nowMs) {
    let n = 0;
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status IN ('scheduled','assigned') AND scheduled_at <= ? AND scheduled_at >= ? ORDER BY scheduled_at").all(iso(nowMs + ACTIVATE_LEAD_MIN * 60000), iso(nowMs - 30 * 60000)))
      if (await activate(sr, nowMs)) n++;
    // missed: nobody activated it within 30 minutes of its time (e.g. server down)
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status IN ('scheduled','assigned') AND scheduled_at < ?").all(iso(nowMs - 30 * 60000))) {
      db.prepare("UPDATE scheduled_rides SET status = 'no_driver', cancel_reason = 'missed', updated_at = ? WHERE id = ? AND status IN ('scheduled','assigned')").run(nowIso(), sr.id);
      sendProactive(sr.rider_id, 'scheduled_no_driver', { when: when(sr) }, { dedupe: 'nodrv:' + sr.id, data: { scheduled_ride_id: sr.id } });
    }
    // crash recovery for an activation that died half-way
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status = 'activating' AND updated_at < ?").all(iso(nowMs - 5 * 60000)))
      db.prepare("UPDATE scheduled_rides SET status = ?, updated_at = ? WHERE id = ? AND status = 'activating'").run(sr.ride_id ? 'active' : (sr.driver_id ? 'assigned' : 'scheduled'), nowIso(), sr.id);
    return n;
  }
  function syncActive(nowMs) {
    // same lazy expiry GET /drivers/requests applies, for the live rides this module opened (also driven by the simulated clock in tests)
    db.prepare("UPDATE rides SET status = 'no_driver_found', updated_at = ? WHERE status IN ('searching','offered','counter_offered') AND driver_id IS NULL AND expires_at IS NOT NULL AND expires_at <= ? AND id IN (SELECT ride_id FROM scheduled_rides WHERE status = 'active')").run(nowIso(), iso(nowMs));
    for (const sr of db.prepare("SELECT s.*, r.status AS ride_status FROM scheduled_rides s JOIN rides r ON r.id = s.ride_id WHERE s.status = 'active'").all()) {
      const to = sr.ride_status === 'completed' ? 'completed' : sr.ride_status === 'cancelled' ? 'cancelled' : sr.ride_status === 'no_driver_found' ? 'no_driver' : null;
      if (!to) continue;
      db.prepare("UPDATE scheduled_rides SET status = ?, updated_at = ? WHERE id = ? AND status = 'active'").run(to, nowIso(), sr.id);
      if (to === 'no_driver') sendProactive(sr.rider_id, 'scheduled_no_driver', { when: when(sr) }, { dedupe: 'nodrv:' + sr.id, data: { scheduled_ride_id: sr.id } });
    }
  }
  function reminders(nowMs) {
    const h = (m) => iso(nowMs + m * 60000);
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status = 'assigned' AND scheduled_at > ? AND scheduled_at <= ?").all(iso(nowMs), h(120))) {
      const left = (msOf(sr) - nowMs) / 60000;
      notifyDriver(sr.driver_id, 'scheduled_ride_reminder', { when: when(sr) }, { dedupe: 'rem2h:' + sr.id, data: { scheduled_ride_id: sr.id }, now: nowMs });
      if (left <= 60) sendProactive(sr.rider_id, 'scheduled_ride_reminder', { when: when(sr) }, { dedupe: 'rem1h:' + sr.id, data: { scheduled_ride_id: sr.id }, now: nowMs });
      if (left <= 45 && !sr.ready_at) notifyDriver(sr.driver_id, 'scheduled_ready_check', { when: when(sr) }, { dedupe: 'rc:' + sr.id, data: { scheduled_ride_id: sr.id }, now: nowMs });
      if (left <= 30 && !sr.ready_at) notifyDriver(sr.driver_id, 'scheduled_ready_check', { when: when(sr) }, { dedupe: 'rc2:' + sr.id, data: { scheduled_ride_id: sr.id }, now: nowMs });
    }
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status = 'scheduled' AND driver_id IS NULL AND scheduled_at > ? AND scheduled_at <= ?").all(iso(nowMs), h(60)))
      sendProactive(sr.rider_id, 'scheduled_searching', { when: when(sr) }, { dedupe: 'unassigned60:' + sr.id, data: { scheduled_ride_id: sr.id }, now: nowMs });
  }
  function expireProposals(nowMs) { return db.prepare("UPDATE scheduled_proposals SET status = 'expired', resolved_at = ? WHERE status = 'proposed' AND expires_at <= ?").run(nowIso(), iso(nowMs)).changes; }
  let lastSweep = 0, lastGen = 0, lastRetention = 0, ticking = false;
  function retention(nowMs) {
    const days = Number(process.env.AI_RETENTION_DAYS || 30), cut = iso(nowMs - days * 86400000), cut90 = iso(nowMs - Number(process.env.RETENTION_DAYS || 90) * 86400000);
    db.prepare('DELETE FROM ai_messages WHERE created_at < ?').run(cut);
    db.prepare('DELETE FROM ai_pending_actions WHERE created_at < ?').run(cut);
    db.prepare('DELETE FROM ai_conversations WHERE updated_at < ? AND id NOT IN (SELECT conversation_id FROM ai_messages)').run(cut);
    db.prepare('DELETE FROM ai_function_calls WHERE created_at < ?').run(cut90);
    db.prepare("DELETE FROM proactive_notifications WHERE created_at < ? AND status != 'deferred'").run(cut90);
  }
  async function tick(nowMs) {
    if (ticking) return { skipped: true };
    ticking = true; simNow = nowMs;
    try {
      const out = {};
      out.flushed = flushDeferred(nowMs);
      if (nowMs - lastGen >= 10 * 60000 || nowMs < lastGen) { lastGen = nowMs; out.routine_rides = await generateRoutines({ now: nowMs, notify: true }); }
      out.night = maybeNightDispatch(nowMs);
      out.expired = expireProposals(nowMs);
      out.activated = await activateDue(nowMs);
      syncActive(nowMs); reminders(nowMs);
      if (commissionTick) { try { out.commission = commissionTick(nowMs); } catch (e) { console.error('[commission] tick failed: ' + (e && e.message ? e.message : e)); } }
      if (nowMs - lastSweep >= 15 * 60000 || nowMs < lastSweep) { lastSweep = nowMs; // urgent rides that have no open proposal get fresh candidates
        for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE status = 'scheduled' AND driver_id IS NULL AND scheduled_at > ? AND scheduled_at <= ?").all(iso(nowMs), iso(nowMs + URGENT_HOURS * 3600000)))
          if (!db.prepare("SELECT 1 FROM scheduled_proposals WHERE scheduled_ride_id = ? AND status = 'proposed'").get(sr.id)) ensureProposals(sr, nowMs); }
      if (nowMs - lastRetention >= 3600000 || nowMs < lastRetention) { lastRetention = nowMs; retention(nowMs); }
      return out;
    } finally { ticking = false; simNow = null; }
  }
  setInterval(() => { tick(clock()).catch((e) => console.error('[sched] tick failed: ' + (e && e.message ? e.message : e))); }, 60 * 1000).unref();

  // ---------------------------------------------------------------- passenger HTTP API
  route('POST', '/scheduled-rides', 'required', async (ctx) => {
    const { row, replayed } = await createScheduled(ctx.user, ctx.body, { via: 'api' });
    if (!replayed) sendProactive(ctx.user.id, 'ai_booking_confirmed', { when: when(row) }, { dedupe: 'booked:' + row.id, data: { scheduled_ride_id: row.id } });
    return { status: replayed ? 200 : 201, body: scheduledOut(row), resourceId: row.id };
  }, { idem: true });
  route('GET', '/scheduled-rides', 'required', (ctx) => {
    const p = parsePagination(ctx.query); const where = ['rider_id = ?']; const vals = [ctx.user.id];
    if (typeof ctx.query.status === 'string') { where.push('status = ?'); vals.push(ctx.query.status); }
    if (typeof ctx.query.from === 'string' && !Number.isNaN(Date.parse(ctx.query.from))) { where.push('scheduled_at >= ?'); vals.push(new Date(Date.parse(ctx.query.from)).toISOString()); }
    if (typeof ctx.query.to === 'string' && !Number.isNaN(Date.parse(ctx.query.to))) { where.push('scheduled_at <= ?'); vals.push(new Date(Date.parse(ctx.query.to)).toISOString()); }
    const total = db.prepare('SELECT COUNT(*) AS c FROM scheduled_rides WHERE ' + where.join(' AND ')).get(...vals).c;
    const rows = db.prepare('SELECT * FROM scheduled_rides WHERE ' + where.join(' AND ') + ' ORDER BY scheduled_at LIMIT ? OFFSET ?').all(...vals, p.page_size, p.offset);
    return { status: 200, body: pageWrap(rows.map(scheduledOut), total, p) };
  });
  route('GET', '/scheduled-rides/:id', 'required', (ctx) => ({ status: 200, body: scheduledOut(ownScheduled(ctx.user, ctx.params.id)) }));
  route('PATCH', '/scheduled-rides/:id', 'required', async (ctx) => ({ status: 200, body: scheduledOut(await modifyScheduled(ctx.user, ctx.params.id, ctx.body)) }));
  route('POST', '/scheduled-rides/:id/cancel', 'required', async (ctx) => ({ status: 200, body: scheduledOut(await cancelBooking(ctx.user, ctx.params.id, typeof ctx.body.reason === 'string' ? ctx.body.reason.slice(0, 100) : 'changed_plans')) }), { idem: true });

  route('POST', '/routines', 'required', async (ctx) => { const r = await createRoutine(ctx.user, ctx.body, 'api', clock()); return { status: 201, body: routineOut(r, true), resourceId: r.id }; }, { idem: true });
  route('GET', '/routines', 'required', (ctx) => ({ status: 200, body: { data: db.prepare("SELECT * FROM routines WHERE user_id = ? AND status != 'deleted' ORDER BY created_at DESC LIMIT 50").all(ctx.user.id).map((r) => routineOut(r)) } }));
  route('GET', '/routines/:id', 'required', (ctx) => ({ status: 200, body: routineOut(ownRoutine(ctx.user, ctx.params.id), true) }));
  route('PATCH', '/routines/:id', 'required', async (ctx) => ({ status: 200, body: routineOut(await modifyRoutine(ctx.user, ctx.params.id, ctx.body, clock()), true) }));
  route('DELETE', '/routines/:id', 'required', async (ctx) => ({ status: 200, body: await deleteRoutine(ctx.user, ctx.params.id, clock()) }));
  route('POST', '/routines/:id/pause', 'required', async (ctx) => ({ status: 200, body: routineOut(await setRoutineStatus(ctx.user, ctx.params.id, 'paused', clock()), true) }));
  route('POST', '/routines/:id/resume', 'required', async (ctx) => ({ status: 200, body: routineOut(await setRoutineStatus(ctx.user, ctx.params.id, 'active', clock()), true) }));
  route('POST', '/routines/:id/skip', 'required', async (ctx) => ({ status: 200, body: routineOut(await skipRoutineDay(ctx.user, ctx.params.id, ctx.body.date, ctx.body.skip !== false, clock()), true) }));

  // ---------------------------------------------------------------- account deletion: AI data goes, future rides are cancelled
  function purgeUser(userId) {
    for (const t of ['ai_pending_actions', 'ai_messages', 'ai_conversations', 'ai_function_calls', 'user_mobility_prefs', 'proactive_notifications']) db.prepare('DELETE FROM ' + t + ' WHERE user_id = ?').run(userId);
    db.prepare("UPDATE routines SET status = 'deleted', updated_at = ? WHERE user_id = ? AND status != 'deleted'").run(nowIso(), userId);
    for (const sr of db.prepare("SELECT * FROM scheduled_rides WHERE rider_id = ? AND status IN ('scheduled','assigned')").all(userId)) cancelScheduledRow(sr, 'account_deleted', 'system', true); // already inside anonymiseAccount's transaction
    db.prepare("DELETE FROM user_consents WHERE user_id = ? AND doc = 'ai'").run(userId);
  }
  return { createScheduled, modifyScheduled, cancelBooking, listUpcoming, explainStatus, scheduledOut, createRoutine, modifyRoutine, setRoutineStatus, deleteRoutine, skipRoutineDay, routineOut,
    getPref, allPrefs, setPref, deletePref, sendProactive, previewRoutine, validateRoutineChange, ownRoutine, tick, purgeUser, when, estimate, readPlace, generateRoutines, runNightDispatch, ownScheduled, PREF_KEYS };
}
module.exports = { install, clock, tz: { zonedToUtcMs, localParts, validTz, addDays, isoDow, routineDates, isDateStr, isTimeStr, TZ_DEFAULT } };
