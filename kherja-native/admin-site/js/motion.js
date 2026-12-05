/* Admin motion — the ONLY place anime.js is used (vendored: ../vendor/anime.esm.min.js, v4.2.2; the admin CSP is script-src 'self').
   Tokens follow bubu-motion.css / design tokens: state 150 ms, surface-in 280 ms, easing cubic-bezier(.2,0,0,1).
   Everything is a no-op under prefers-reduced-motion: reduce (checked live, so toggling the OS setting applies immediately).
   Only opacity / transform / stroke-dashoffset are animated. Elements are never left hidden: every animation clears its inline styles. */
import { animate, stagger, cubicBezier } from '../vendor/anime.esm.min.js';
import { fmtNum } from './i18n.js';

const mq = typeof matchMedia === 'function' ? matchMedia('(prefers-reduced-motion: reduce)') : { matches: false };
export const reduced = () => !!mq.matches;
const EASE = cubicBezier(0.2, 0, 0, 1);
const done = (els, props) => () => els.forEach((e) => { props.forEach((p) => { e.style[p] = ''; }); });

/** Page / card entrance: staggered fade + 14 px rise (bubuEnter). Runs once per element. */
export function enter(root) {
  if (reduced() || !root || !root.querySelectorAll) return;
  const sel = '.kpi, .glass.card, .banner, .tabs, .inc, .page-head:not([hidden])';
  const els = Array.from(root.querySelectorAll(sel)).filter((e) => !e.dataset.mo && !e.closest('[data-mo]')).slice(0, 14);
  if (els.length) {
    els.forEach((e) => { e.dataset.mo = '1'; });
    animate(els, { opacity: [0, 1], y: [14, 0], delay: stagger(55), duration: 420, ease: EASE, onComplete: done(els, ['opacity', 'transform']) });
  }
  counters(root); charts(root); rows(root);
}

/** Table rows: short fade (first 12 only, so long tables do not feel slow). */
export function rows(root) {
  if (reduced() || !root || !root.querySelectorAll) return;
  const trs = Array.from(root.querySelectorAll('tbody tr')).filter((e) => !e.dataset.mo).slice(0, 12);
  if (!trs.length) return;
  trs.forEach((e) => { e.dataset.mo = '1'; });
  animate(trs, { opacity: [0, 1], delay: stagger(30, { start: 120 }), duration: 260, ease: EASE, onComplete: done(trs, ['opacity']) });
}

/** KPI count-up for plain integers only (e.g. "12,540"); decimals / currency with fractions just fade in. */
export function counters(root) {
  if (reduced() || !root || !root.querySelectorAll) return;
  root.querySelectorAll('.kpi-value').forEach((el) => {
    if (el.dataset.moc) return; el.dataset.moc = '1';
    const first = el.firstChild; if (!first || first.nodeType !== 3) return;
    const raw = first.nodeValue.trim();
    if (!/^[\d,  ٬.]+$/.test(raw) || /[.,]\d{1,2}$/.test(raw) && !/[.,]\d{3}$/.test(raw)) return;
    const n = Number(raw.replace(/[,  ٬.]/g, '')); if (!Number.isFinite(n) || n < 10 || n > 1e9) return;
    const o = { v: 0 }; first.nodeValue = fmtNum(0);
    animate(o, { v: n, duration: 900, ease: EASE, onUpdate: () => { first.nodeValue = fmtNum(Math.round(o.v)); }, onComplete: () => { first.nodeValue = fmtNum(n); } });
  });
}

/** SVG charts: line draws itself, area fades in, dots pop, bars grow. */
export function charts(root) {
  if (reduced() || !root || !root.querySelectorAll) return;
  root.querySelectorAll('svg.chart').forEach((s) => {
    if (s.dataset.mo) return; s.dataset.mo = '1';
    s.querySelectorAll('.mo-line').forEach((p) => {
      let len = 0; try { len = p.getTotalLength(); } catch (_) { len = 0; } if (!len) return;
      p.style.strokeDasharray = String(len); p.style.strokeDashoffset = String(len);
      animate(p, { strokeDashoffset: [len, 0], duration: 1000, ease: EASE, onComplete: () => { p.style.strokeDasharray = ''; p.style.strokeDashoffset = ''; } });
    });
    const area = Array.from(s.querySelectorAll('.mo-area')); if (area.length) animate(area, { opacity: [0, 1], duration: 900, delay: 250, ease: EASE, onComplete: done(area, ['opacity']) });
    const dots = Array.from(s.querySelectorAll('.mo-dot')); if (dots.length) animate(dots, { opacity: [0, 1], delay: stagger(60, { start: 500 }), duration: 260, ease: EASE, onComplete: done(dots, ['opacity']) });
    const bars = Array.from(s.querySelectorAll('.mo-bar')); if (bars.length) { bars.forEach((b) => { b.style.transformBox = 'fill-box'; b.style.transformOrigin = 'center bottom'; }); animate(bars, { scaleY: [0, 1], delay: stagger(40), duration: 520, ease: EASE, onComplete: done(bars, ['transform', 'transformBox', 'transformOrigin']) }); }
  });
}

/** Dialog / drawer surface-in (bubuPopIn feel, 280 ms) and scrim fade. */
export function dialogIn(scrim, dlg, drawer) {
  if (reduced() || !scrim || !dlg) return;
  animate(scrim, { opacity: [0, 1], duration: 180, ease: 'linear', onComplete: done([scrim], ['opacity']) });
  animate(dlg, drawer ? { opacity: [0, 1], x: [24, 0], duration: 280, ease: EASE, onComplete: done([dlg], ['opacity', 'transform']) }
    : { opacity: [0, 1], y: [18, 0], scale: [0.97, 1], duration: 280, ease: EASE, onComplete: done([dlg], ['opacity', 'transform']) });
}

/** Toast slide-in. */
export function toastIn(el) {
  if (reduced() || !el) return;
  animate(el, { opacity: [0, 1], y: [12, 0], duration: 280, ease: EASE, onComplete: done([el], ['opacity', 'transform']) });
}

/** Live "open incident" beacon: looping soft ring. Returns a stop function. Not started under reduced motion. */
export function beacon(el) {
  if (reduced() || !el) return () => {};
  const a = animate(el, { opacity: [0.55, 0], scale: [1, 2.4], duration: 1600, ease: 'out(2)', loop: true });
  return () => { try { a.pause(); } catch (_) { /* gone */ } };
}

/** Subtle flash on a row/card whose content just changed (live refresh). */
export function flash(el) {
  if (reduced() || !el) return;
  animate(el, { opacity: [0.35, 1], duration: 420, ease: EASE, onComplete: done([el], ['opacity']) });
}
