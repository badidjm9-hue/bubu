/* Shared helpers for admin screenshot + e2e scripts (Playwright). */
const { chromium } = require('playwright');
const BASE = process.env.ADMIN_BASE || 'http://localhost:8095';
const fs = require('fs'); const CACHE = process.env.ADMIN_SESSION_CACHE || '/tmp/admin-agent-sessions.json'; // set ADMIN_SESSION_CACHE to keep sessions of your own server separate
async function apiLogin(phone) {
  // OTP is rate-limited (5/h/phone): reuse + refresh a cached dev session instead of logging in every run.
  let c = {}; try { c = JSON.parse(fs.readFileSync(CACHE, 'utf8')); } catch (e) {}
  if (c[phone]) { const r = await fetch(BASE + '/api/v1/auth/refresh', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refresh_token: c[phone].refresh_token }) }); if (r.ok) { const j = await r.json(); const s = { ...c[phone], ...j }; c[phone] = s; fs.writeFileSync(CACHE, JSON.stringify(c)); return s; } }
  const s = await rawLogin(phone); c[phone] = s; fs.writeFileSync(CACHE, JSON.stringify(c)); return s;
}
async function rawLogin(phone) {
  await fetch(BASE + '/api/v1/auth/phone/send-otp', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ phone, purpose: 'login' }) });
  const r = await fetch(BASE + '/api/v1/auth/phone/verify-otp', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ phone, otp: '1234', purpose: 'login' }) });
  return r.json();
}
async function newPage(browser, { width = 1440, height = 900, lang = 'en', session, scale = 2 } = {}) {
  const ctx = await browser.newContext({ viewport: { width, height }, deviceScaleFactor: scale, locale: lang === 'ar' ? 'ar-DZ' : lang === 'fr' ? 'fr-DZ' : 'en-GB' });
  await ctx.addInitScript(([s, l]) => { try { localStorage.setItem('bubu_admin_lang', l); if (s) sessionStorage.setItem('bubu_admin_session', JSON.stringify(s)); } catch (e) {} }, [session, lang]);
  const page = await ctx.newPage(); const errors = [];
  page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); }); page.on('pageerror', (e) => errors.push('pageerror: ' + e.message));
  page.errors = errors; return page;
}
module.exports = { chromium, BASE, apiLogin, newPage };
