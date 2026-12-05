// BUBU — SMS provider interface (Phase 5).
// Zero npm dependencies; uses only Node built-ins (global fetch).
//
// Providers (SMS_PROVIDER env, default "log"):
//   log  — development behaviour: nothing is sent; the message is written
//          to the server console. OTP codes are NEVER logged (see `sensitive`).
//   http — generic HTTP SMS provider, driven by env (all EMPTY by default):
//          SMS_PROVIDER_URL, SMS_API_KEY, SMS_API_SECRET, SMS_SENDER_ID,
//          SMS_PROVIDER_KIND ("generic" | "twilio" | "vonage").
//          The HTTP call is fire-and-forget: sendSms() returns synchronously
//          ({ status: "queued" }) because the server's dispatch is
//          synchronous and cannot await delivery. A failed delivery is logged
//          to the console (never thrown to the caller); the OTP row already
//          exists, so the user can request a new code. Delivery confirmation
//          / retry is future work (see backend/PRODUCTION.md).
//
// sendSms() NEVER throws for a delivery failure. It returns
// { ok:false, code:"NOT_CONFIGURED", ... } when SMS_PROVIDER=http but the
// credentials for the chosen kind are missing — callers that MUST deliver
// (OTP) turn that into a 503; callers where SMS is best-effort (offline
// confirmations) log it and continue.
//
// NO fake keys: every credential field is empty unless the user sets it.
// See backend/server/.env.example and backend/PRODUCTION.md for where each
// credential comes from.
'use strict';

const DEFAULT_TWILIO_URL = 'https://api.twilio.com/2010-04-01/Accounts';
const DEFAULT_VONAGE_URL = 'https://rest.nexmo.com/sms/json';

function smsConfig() {
  const provider = (process.env.SMS_PROVIDER || 'log').trim().toLowerCase();
  const kind = (process.env.SMS_PROVIDER_KIND || 'generic').trim().toLowerCase();
  return {
    provider: provider === 'http' ? 'http' : 'log',
    kind: ['generic', 'twilio', 'vonage'].includes(kind) ? kind : 'generic',
    url: (process.env.SMS_PROVIDER_URL || '').trim(),
    apiKey: (process.env.SMS_API_KEY || '').trim(),
    apiSecret: (process.env.SMS_API_SECRET || '').trim(),
    senderId: (process.env.SMS_SENDER_ID || '').trim(),
    // Test/dev override: a full base URL for the provider endpoint. Only
    // used when explicitly set (test-providers.js points it at a local
    // fake server). Never set in production.
    baseUrlOverride: (process.env.SMS_PROVIDER_URL || '').trim(),
  };
}

// Public status for /health and logs. NEVER includes secrets.
function getSmsConfig() {
  const c = smsConfig();
  const configured = c.provider === 'log'
    ? true
    : c.kind === 'generic' ? !!(c.url && c.apiKey)
      : c.kind === 'twilio' ? !!(c.apiKey && c.apiSecret && c.senderId)
        : !!(c.apiKey && c.apiSecret && c.senderId);
  return { provider: c.provider, kind: c.kind, configured, senderIdSet: !!c.senderId };
}

function postJson(url, body, headers) {
  return fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(headers || {}) },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(10000),
  });
}
function postForm(url, params, headers) {
  return fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded', ...(headers || {}) },
    body: new URLSearchParams(params).toString(),
    signal: AbortSignal.timeout(10000),
  });
}
// Log redaction (security v3 N5): phone numbers are masked in every log line (+213 55 *** 789).
function maskPhone(p) { const t = String(p || ''); return t.length > 8 ? t.slice(0, 6) + '***' + t.slice(-3) : '***'; }
function basicAuth(user, pass) {
  return 'Basic ' + Buffer.from(String(user) + ':' + String(pass)).toString('base64');
}

// Fire-and-forget delivery attempt. Logs success/failure; never throws.
function attemptDelivery(promise, phone, kind) {
  promise.then(async (res) => {
    let detail = '';
    try { detail = (await res.text() || '').slice(0, 300); } catch (_) { /* body unreadable */ }
    if (res.ok) console.log('[sms] delivered via ' + kind + ' to ' + maskPhone(phone) + ' (HTTP ' + res.status + ')');
    else console.error('[sms] FAILED via ' + kind + ' to ' + maskPhone(phone) + ' (HTTP ' + res.status + '): ' + detail);
  }).catch((e) => {
    console.error('[sms] FAILED via ' + kind + ' to ' + maskPhone(phone) + ': ' + (e && e.message ? e.message : e));
  });
}

// Send an SMS. Returns synchronously:
//   log:    { ok:true, provider:"log", status:"logged" }
//   http:   { ok:true, provider:"http", status:"queued" }  (delivery async)
//   missing config: { ok:false, provider:"http", status:"not_configured",
//                     code:"NOT_CONFIGURED", error:"..." }
// opts.sensitive=true (OTP codes): the log provider records only the
// length, never the text, so the code never appears in logs.
function sendSms(phone, text, opts) {
  const options = opts || {};
  const c = smsConfig();
  if (c.provider === 'log') {
    if (options.sensitive) {
      console.log('[sms-log] SMS to ' + maskPhone(phone) + ' (' + String(text).length + ' chars, content redacted — sensitive message, not logged)');
    } else {
      console.log('[sms-log] SMS to ' + maskPhone(phone) + ': ' + text);
    }
    return { ok: true, provider: 'log', status: 'logged' };
  }
  // --- http provider: validate the credentials the chosen kind needs.
  if (c.kind === 'generic') {
    if (!c.url || !c.apiKey) {
      return { ok: false, provider: 'http', status: 'not_configured', code: 'NOT_CONFIGURED', error: 'SMS_PROVIDER_URL and SMS_API_KEY must both be set for SMS_PROVIDER=http (kind=generic)' };
    }
    attemptDelivery(postJson(c.url, { to: phone, from: c.senderId || undefined, text }, { Authorization: 'Bearer ' + c.apiKey }), phone, 'http/generic');
    return { ok: true, provider: 'http', status: 'queued' };
  }
  if (c.kind === 'twilio') {
    // Twilio: SMS_API_KEY = Account SID, SMS_API_SECRET = Auth Token,
    // SMS_SENDER_ID = a Twilio phone number (the From number).
    if (!c.apiKey || !c.apiSecret || !c.senderId) {
      return { ok: false, provider: 'http', status: 'not_configured', code: 'NOT_CONFIGURED', error: 'Twilio needs SMS_API_KEY (Account SID), SMS_API_SECRET (Auth Token) and SMS_SENDER_ID (Twilio number)' };
    }
    const url = c.url || (DEFAULT_TWILIO_URL + '/' + encodeURIComponent(c.apiKey) + '/Messages.json');
    attemptDelivery(postForm(url, { To: phone, From: c.senderId, Body: text }, { Authorization: basicAuth(c.apiKey, c.apiSecret) }), phone, 'http/twilio');
    return { ok: true, provider: 'http', status: 'queued' };
  }
  // vonage
  if (!c.apiKey || !c.apiSecret || !c.senderId) {
    return { ok: false, provider: 'http', status: 'not_configured', code: 'NOT_CONFIGURED', error: 'Vonage needs SMS_API_KEY (API key), SMS_API_SECRET (API secret) and SMS_SENDER_ID (sender ID / number)' };
  }
  const url = c.url || DEFAULT_VONAGE_URL;
  attemptDelivery(postForm(url, { api_key: c.apiKey, api_secret: c.apiSecret, from: c.senderId, to: phone, text }), phone, 'http/vonage');
  return { ok: true, provider: 'http', status: 'queued' };
}

module.exports = { sendSms, getSmsConfig, smsConfig, maskPhone };
