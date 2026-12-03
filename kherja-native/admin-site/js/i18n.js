/* i18n: EN / FR / AR, real RTL (dir on <html>), locale number / currency (DZD) / date formatting. */
export const LANGS = ['en', 'fr', 'ar'];
const LOCALES = { en: 'en-GB', fr: 'fr-DZ', ar: 'ar-DZ' };
let lang = 'en', dict = {}, base = {};
const KEY = 'bubu_admin_lang';
export function currentLang() { return lang; }
export function isRtl() { return lang === 'ar'; }
export function initialLang() {
  try { const s = localStorage.getItem(KEY); if (LANGS.includes(s)) return s; } catch (_) { /* ignore */ }
  const q = new URLSearchParams(location.search).get('lang'); if (LANGS.includes(q)) return q;
  const n = (navigator.language || 'en').slice(0, 2); return LANGS.includes(n) ? n : 'en';
}
async function fetchJson(l) { const r = await fetch(new URL('../i18n/' + l + '.json', import.meta.url)); if (!r.ok) throw new Error('i18n ' + l); return r.json(); }
export async function setLang(l) {
  if (!LANGS.includes(l)) l = 'en';
  if (!Object.keys(base).length) base = await fetchJson('en');
  dict = l === 'en' ? base : await fetchJson(l);
  lang = l;
  try { localStorage.setItem(KEY, l); } catch (_) { /* ignore */ }
  document.documentElement.lang = l; document.documentElement.dir = l === 'ar' ? 'rtl' : 'ltr';
}
export function t(key, vars) {
  let s = dict[key]; if (s === undefined) s = base[key]; if (s === undefined) return key;
  if (vars) s = s.replace(/\{(\w+)\}/g, (_, k) => (vars[k] !== undefined ? vars[k] : ''));
  return s;
}
export function has(key) { return dict[key] !== undefined || base[key] !== undefined; }
/** label for an enum value: t('status.<v>') else prettified */
export function enumLabel(ns, v) { if (v === null || v === undefined || v === '') return '-'; const k = ns + '.' + v; return has(k) ? t(k) : String(v).replace(/_/g, ' '); }

const loc = () => LOCALES[lang];
export function fmtNum(n, o) { if (n === null || n === undefined || Number.isNaN(Number(n))) return '-'; return new Intl.NumberFormat(loc(), { maximumFractionDigits: 2, ...(o || {}) }).format(Number(n)); }
export function fmtDzd(n) { if (n === null || n === undefined || Number.isNaN(Number(n))) return '-'; const v = Number(n); const d = Math.abs(v - Math.round(v)) < 0.005 ? 0 : 2; return fmtNum(v, { minimumFractionDigits: d, maximumFractionDigits: 2 }) + ' ' + t('cur.dzd'); }
export function fmtPct(rate, digits = 1) { if (rate === null || rate === undefined) return '-'; return new Intl.NumberFormat(loc(), { style: 'percent', maximumFractionDigits: digits }).format(Number(rate)); }
export function fmtDate(iso, o) { if (!iso) return '-'; const d = new Date(iso); if (Number.isNaN(d.getTime())) return String(iso); return new Intl.DateTimeFormat(loc(), o || { day: '2-digit', month: 'short', year: 'numeric' }).format(d); }
export function fmtDateTime(iso) { return fmtDate(iso, { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }); }
export function fmtTime(iso) { return fmtDate(iso, { hour: '2-digit', minute: '2-digit' }); }
export function fmtRel(iso) {
  if (!iso) return '-'; const diff = (new Date(iso).getTime() - Date.now()) / 1000; const rf = new Intl.RelativeTimeFormat(loc(), { numeric: 'auto' });
  const a = Math.abs(diff);
  if (a < 60) return rf.format(Math.round(diff), 'second'); if (a < 3600) return rf.format(Math.round(diff / 60), 'minute');
  if (a < 86400) return rf.format(Math.round(diff / 3600), 'hour'); if (a < 86400 * 30) return rf.format(Math.round(diff / 86400), 'day');
  return fmtDate(iso);
}
export const isoDay = (d) => { const x = new Date(d); return x.getFullYear() + '-' + String(x.getMonth() + 1).padStart(2, '0') + '-' + String(x.getDate()).padStart(2, '0'); };
