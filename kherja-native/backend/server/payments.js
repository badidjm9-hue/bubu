// BUBU — digital-payments provider interface (Phase 5).
// Zero npm dependencies; uses only Node built-ins (node:crypto, global fetch).
//
// Providers (PAYMENTS_PROVIDER env, default "manual"):
//   manual — current behaviour: a digital payment is recorded as `pending`
//            and completes ONLY via POST /admin/payments/:id/confirm, where a
//            super_admin confirms after verifying the transfer off-system.
//            No real charge ever happens.
//   http   — generic HTTP payment provider, driven by env (all EMPTY by
//            default): PAYMENTS_PROVIDER_URL, PAYMENTS_API_KEY,
//            PAYMENTS_SUCCESS_URL, PAYMENTS_CANCEL_URL. createPaymentIntent()
//            POSTs { amount, currency:"DZD", reference, reference_type,
//            success_url, cancel_url } with `Authorization: Bearer <key>`
//            and expects JSON { checkout_url | redirect_url,
//            provider_reference | id }. The checkout URL is stored on the
//            payment row (payments.checkout_url) so the client can poll
//            GET /payments/:id for it — the POST /payments response itself
//            cannot await the provider (server dispatch is synchronous).
//
// SATIM / CIB / EDAHABIA: there is no direct public REST API a merchant can
// call with just a key. The official route is a web-merchant contract via
// your bank + GIE Monétique/CIBWEB (see backend/server/README.md "Digital
// payments — SATIM / Chargily" for the exact steps). The fastest real route
// for a small merchant is an aggregator such as Chargily Pay, which sits on
// SATIM and exposes a checkout API + HMAC-signed webhooks — the `http`
// provider above fits that shape (set PAYMENTS_PROVIDER_URL to the
// aggregator's checkout endpoint). Do NOT invent SATIM credentials: the
// SATIM test/prod REST URLs in third-party SDKs are unverified here and no
// test card numbers are reproduced — use only the test cards in SATIM's own
// certification pack once your merchant account exists.
//
// Webhooks: verifyWebhookSignature(rawBody, signature, secret) is a
// constant-time HMAC-SHA256 comparison. The server's POST /payments/webhook
// accepts a webhook ONLY when PAYMENTS_WEBHOOK_SECRET is set and the
// signature verifies; otherwise it refuses with 503 (unsigned webhooks are
// never trusted — a redirect to a success URL is never proof of payment).
// Supported signature shapes: raw hex, "sha256=<hex>", or Chargily-style
// "t=<unix>,v1=<hex>" (the v1 value is verified against
// HMAC(secret, t + "." + rawBody), per the aggregator's documented scheme).
'use strict';
const crypto = require('node:crypto');

function paymentsConfig() {
  return {
    provider: (process.env.PAYMENTS_PROVIDER || 'manual').trim().toLowerCase() === 'http' ? 'http' : 'manual',
    url: (process.env.PAYMENTS_PROVIDER_URL || '').trim(),
    apiKey: (process.env.PAYMENTS_API_KEY || '').trim(),
    webhookSecret: (process.env.PAYMENTS_WEBHOOK_SECRET || '').trim(),
    successUrl: (process.env.PAYMENTS_SUCCESS_URL || '').trim(),
    cancelUrl: (process.env.PAYMENTS_CANCEL_URL || '').trim(),
  };
}

// Public status for /health and logs. NEVER includes secrets.
function getPaymentsConfig() {
  const c = paymentsConfig();
  return {
    provider: c.provider,
    configured: c.provider === 'manual' ? true : !!(c.url && c.apiKey),
    webhookConfigured: !!c.webhookSecret,
  };
}

// Create a checkout with the provider. Async (network). Returns:
//   manual: { provider:"manual", status:"manual", checkout_url:null,
//             provider_reference:null }
//   http ok: { provider:"http", status:"created", checkout_url,
//              provider_reference }
//   http not configured: { provider:"http", status:"not_configured",
//                          code:"NOT_CONFIGURED", error }
//   http failure: { provider:"http", status:"failed", error }
// Never throws for a provider failure; throws only on programmer error
// (missing payment id / amount).
async function createPaymentIntent(input) {
  const c = paymentsConfig();
  if (!input || !input.paymentId || !(Number(input.amountDzd) > 0)) {
    throw new Error('createPaymentIntent requires paymentId and amountDzd > 0');
  }
  if (c.provider === 'manual') {
    return { provider: 'manual', status: 'manual', checkout_url: null, provider_reference: null };
  }
  if (!c.url || !c.apiKey) {
    return { provider: 'http', status: 'not_configured', code: 'NOT_CONFIGURED', error: 'PAYMENTS_PROVIDER_URL and PAYMENTS_API_KEY must both be set for PAYMENTS_PROVIDER=http' };
  }
  try {
    const res = await fetch(c.url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + c.apiKey },
      body: JSON.stringify({
        amount: Number(input.amountDzd),
        currency: 'DZD',
        reference: input.paymentId,
        reference_type: input.referenceType || null,
        success_url: c.successUrl || undefined,
        cancel_url: c.cancelUrl || undefined,
      }),
      signal: AbortSignal.timeout(15000),
    });
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch (_) { /* non-JSON provider reply */ }
    if (!res.ok) {
      return { provider: 'http', status: 'failed', error: 'Provider returned HTTP ' + res.status + ': ' + text.slice(0, 300) };
    }
    const checkoutUrl = json && (json.checkout_url || json.redirect_url || json.checkoutUrl || json.url) || null;
    const providerRef = json && (json.provider_reference || json.id || json.order_id || json.checkout_id) || null;
    if (!checkoutUrl && !providerRef) {
      return { provider: 'http', status: 'failed', error: 'Provider reply had no checkout_url or provider reference: ' + text.slice(0, 300) };
    }
    return { provider: 'http', status: 'created', checkout_url: checkoutUrl, provider_reference: providerRef ? String(providerRef) : null };
  } catch (e) {
    return { provider: 'http', status: 'failed', error: 'Payment provider request failed: ' + (e && e.message ? e.message : e) };
  }
}

// Ask the provider for the current status of a checkout/order.
// Returns { provider, status:"paid"|"pending"|"failed"|"unknown"|"not_configured", raw? }.
// The generic provider is queried with GET <PAYMENTS_PROVIDER_URL>/<ref>.
// Aggregators differ here — if the configured provider has no status
// endpoint, this returns "unknown" and the webhook remains authoritative.
async function confirmPayment(providerReference) {
  const c = paymentsConfig();
  if (c.provider === 'manual') return { provider: 'manual', status: 'unknown' };
  if (!c.url || !c.apiKey || !providerReference) {
    return { provider: 'http', status: 'not_configured', code: 'NOT_CONFIGURED' };
  }
  try {
    const base = c.url.replace(/\/$/, '');
    const res = await fetch(base + '/' + encodeURIComponent(String(providerReference)), {
      headers: { Authorization: 'Bearer ' + c.apiKey },
      signal: AbortSignal.timeout(15000),
    });
    if (res.status === 404) return { provider: 'http', status: 'unknown' };
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch (_) { /* non-JSON */ }
    const rawStatus = json && String(json.status || json.state || json.payment_status || '').toLowerCase();
    const status = ['paid', 'success', 'succeeded', 'completed'].includes(rawStatus) ? 'paid'
      : ['failed', 'cancelled', 'canceled', 'refunded'].includes(rawStatus) ? 'failed'
        : rawStatus ? 'pending' : 'unknown';
    return { provider: 'http', status, raw: json || text.slice(0, 300) };
  } catch (e) {
    return { provider: 'http', status: 'unknown', error: e && e.message ? e.message : String(e) };
  }
}

// Constant-time HMAC-SHA256 verification of a webhook signature.
// signature shapes accepted:
//   "<hex>"                       — HMAC(secret, rawBody)
//   "sha256=<hex>"                — same, with prefix
//   "t=<unix>,v1=<hex>"           — HMAC(secret, t + "." + rawBody)
// Returns false for any missing/empty input. Never throws.
function verifyWebhookSignature(rawBody, signature, secret) {
  try {
    if (!rawBody || !signature || !secret) return false;
    const raw = Buffer.isBuffer(rawBody) ? rawBody.toString('utf8') : String(rawBody);
    const sig = String(signature).trim();
    let expectedHex;
    const v1 = sig.match(/(?:^|,)v1=([0-9a-fA-F]+)/);
    if (v1) {
      const t = (sig.match(/(?:^|,)t=(\d+)/) || [])[1];
      if (!t) return false;
      expectedHex = crypto.createHmac('sha256', secret).update(t + '.' + raw).digest('hex');
      return timingSafeHexEqual(v1[1], expectedHex);
    }
    const hex = sig.startsWith('sha256=') ? sig.slice('sha256='.length) : sig;
    if (!/^[0-9a-fA-F]+$/.test(hex)) return false;
    expectedHex = crypto.createHmac('sha256', secret).update(raw).digest('hex');
    return timingSafeHexEqual(hex, expectedHex);
  } catch (_) {
    return false;
  }
}

function timingSafeHexEqual(a, b) {
  const ab = Buffer.from(String(a).toLowerCase(), 'hex');
  const bb = Buffer.from(String(b).toLowerCase(), 'hex');
  if (ab.length !== bb.length || ab.length === 0) return false;
  return crypto.timingSafeEqual(ab, bb);
}

module.exports = { createPaymentIntent, confirmPayment, verifyWebhookSignature, getPaymentsConfig, paymentsConfig };
