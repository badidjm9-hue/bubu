/* ============================================================================
   UI Moments — behaviour helpers for BUBU Admin.
   Attribution: inspired by UI Moments (https://guanmo-ai.github.io/ui-moments/,
   repo github.com/guanmo-ai/ui-moments, MIT License, (c) guanmo-ai).
   Original implementation (see moments.css header for the honest note):
   the gallery source could not be fetched verbatim here, so these helpers
   recreate the NAMED moments with the same timing (300ms ease-out / 180ms).
   ========================================================================== */
'use strict';

/* Toast moment — slides up, auto-dismisses after 3.5s. */
function toast(msg, isErr) {
  const box = document.getElementById('toasts');
  if (!box) return;
  const el = document.createElement('div');
  el.className = 'toast' + (isErr ? ' err' : '');
  el.textContent = msg;
  box.appendChild(el);
  setTimeout(() => { el.classList.add('out'); setTimeout(() => el.remove(), 320); }, 3500);
}

/* Like Burst moment — dots burst out of a button on success. */
function likeBurst(btn) {
  if (!btn) return;
  btn.classList.remove('burst-wrap');
  void btn.offsetWidth; // restart
  btn.classList.add('burst-wrap');
  const spots = [[-34, -30], [30, -34], [-30, 26], [34, 22]];
  spots.forEach(([x, y], i) => {
    const d = document.createElement('span');
    d.className = 'burst-dot';
    d.style.setProperty('--bx', x + 'px');
    d.style.setProperty('--by', y + 'px');
    d.style.animationDelay = (i * 25) + 'ms';
    btn.appendChild(d);
    setTimeout(() => d.remove(), 450);
  });
}

/* Domino Row moment — buttons tip in sequence on press. */
function dominoTip(row) {
  if (!row) return;
  row.classList.remove('tipping');
  void row.offsetWidth;
  row.classList.add('tipping');
  setTimeout(() => row.classList.remove('tipping'), 500);
}

/* Paper Plane Send moment — the plane flies off on submit. */
function planeFly(btn, done) {
  if (!btn) { if (done) done(); return; }
  btn.classList.add('flying');
  setTimeout(() => { btn.classList.remove('flying'); if (done) done(); }, 320);
}

/* Bell Toggle moment — the bell swings once when new items arrive. */
function bellRing(btn) {
  if (!btn) return;
  btn.classList.remove('ringing');
  void btn.offsetWidth;
  btn.classList.add('ringing');
}

/* Pebble Rating moment — returns star HTML (filled pebbles + numeric). */
function pebbleStars(rating) {
  const full = Math.round(Number(rating) || 0);
  let s = '<span class="pebbles" title="' + (Number(rating) || 0).toFixed(1) + ' / 5">';
  for (let i = 1; i <= 5; i++) s += '<span class="pebble' + (i <= full ? ' on' : '') + '">●</span>';
  return s + '</span> <span class="muted small">' + (Number(rating) || 0).toFixed(1) + '</span>';
}

/* Step Track moment — builds a stage stepper; current = index of `now`. */
function stepTrack(stages, nowStage) {
  const nowIdx = stages.indexOf(nowStage);
  let h = '<div class="step-track">';
  stages.forEach((s, i) => {
    const cls = i < nowIdx ? 'done' : (i === nowIdx ? 'now' : '');
    h += '<div class="step ' + cls + '">' + s.replace(/_/g, ' ') + '</div>';
  });
  return h + '</div>';
}

/* Tide Progress moment — sets a wave-fill bar to pct (0-100). */
function tideSet(el, pct) {
  if (!el) return;
  const fill = el.querySelector('.fill');
  if (!fill) return;
  requestAnimationFrame(() => { fill.style.width = Math.max(0, Math.min(100, pct)) + '%'; });
}
