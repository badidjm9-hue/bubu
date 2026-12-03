/* A01 Admin login (phone) + A02 verification (4-digit OTP, existing auth flow) */
import { h, icon, clear, illus, photo, busy, errMsg, banner, field } from '../ui.js';
import { t, LANGS, currentLang, setLang } from '../i18n.js';
import { api, setSession } from '../api.js';
import { setUser } from '../state.js';

export function renderLogin(root, { onSuccess, initial }) {
  clear(root);
  let phone = ''; let step = 'phone'; let demoOtp = null; let notice = initial === 'denied' ? 'denied' : null; let timer = null; let left = 0;
  const mount = h('div', { class: 'login-side' });
  const langs = h('div', { class: 'lang login-lang', role: 'group', 'aria-label': t('settings.language') }, LANGS.map((l) => h('button', { type: 'button', 'aria-pressed': l === currentLang() ? 'true' : 'false', lang: l, onclick: async () => { await setLang(l); renderLogin(root, { onSuccess, initial }); } }, l.toUpperCase())));
  const wm = () => h('div', { class: 'wordmark', style: { justifyContent: 'center' } }, h('span', null, h('span', { class: 'b' }, 'B'), h('span', { class: 'u' }, 'U'), h('span', { class: 'b' }, 'B'), h('span', { class: 'u' }, 'U')), h('span', { class: 'adm' }, 'Admin'));
  root.append(h('div', { class: 'login-wrap' },
    h('section', { class: 'login-hero photo-hero', 'aria-hidden': 'true' }, photo('splash_city', 'art-photo'), h('div', { class: 'wm' }, h('img', { src: 'assets/bubu-logo.webp', alt: '' }), 'BUBU'), h('div', { class: 'hero-copy' }, h('h2', null, t('login.hero_title')), h('p', null, t('login.hero_text')))),
    h('main', { class: 'login-side', id: 'main' }, langs, mount)));
  const main = root.querySelector('.login-side');
  main.replaceChildren(langs, mount);

  function draw() {
    clear(mount);
    const card = h('form', { class: 'glass glass-strong login-card', novalidate: true, 'aria-labelledby': 'login-h' });
    card.append(wm(), h('div', { class: 'step-dots', 'aria-hidden': 'true' }, h('i', { class: 'on' }), h('i', { class: step === 'otp' ? 'on' : '' })));
    if (notice === 'denied') card.append(h('div', { class: 'banner bad', role: 'alert' }, icon('lock', 'sm'), h('div', null, t('login.not_admin'))));
    if (step === 'phone') {
      const inp = h('input', { class: 'input', type: 'tel', inputmode: 'tel', autocomplete: 'tel', dir: 'ltr', placeholder: '+213555000000', value: phone, name: 'phone', 'aria-required': 'true' });
      const f = field(t('login.phone'), inp, { hint: t('login.phone_hint') });
      const btn = h('button', { class: 'btn primary block', type: 'submit', 'data-testid': 'send-otp' }, t('login.send_code'), icon('chevron_right', 'sm white'));
      card.prepend(); card.append(h('div', null, h('h1', { id: 'login-h', style: { fontSize: '24px', lineHeight: '30px' } }, t('login.title')), h('p', { class: 'muted', style: { marginTop: '6px' } }, t('login.sub'))), f, btn);
      card.addEventListener('submit', async (e) => {
        e.preventDefault(); const v = inp.value.replace(/\s+/g, '');
        if (!/^\+213\d{9}$/.test(v)) { f.setError(t('val.phone')); inp.focus(); return; } f.setError('');
        await busy(btn, async () => {
          try { const r = await api('POST', '/auth/phone/send-otp', { body: { phone: v, purpose: 'login' }, noAuth: true }); phone = v; demoOtp = r.demo_otp || null; step = 'otp'; notice = null; startTimer(r.expires_in_seconds ? Math.min(60, r.expires_in_seconds) : 60); draw(); }
          catch (er) { f.setError(er.status === 403 ? t('login.blocked') : er.status === 429 ? t('err.rate') : errMsg(er)); }
        });
      });
      setTimeout(() => inp.focus(), 40);
    } else {
      const boxes = Array.from({ length: 4 }, (_, i) => h('input', { type: 'text', inputmode: 'numeric', maxlength: 1, autocomplete: i === 0 ? 'one-time-code' : 'off', 'aria-label': t('login.digit', { n: i + 1 }), 'data-i': i }));
      const row = h('div', { class: 'otp-row', role: 'group', 'aria-label': t('login.otp') }, boxes);
      const err = h('div', { class: 'field-err', role: 'alert', style: { textAlign: 'center' }, hidden: true });
      const btn = h('button', { class: 'btn primary block', type: 'submit', 'data-testid': 'verify-otp' }, t('login.verify'));
      const resend = h('button', { class: 'btn ghost sm', type: 'button', disabled: left > 0, 'data-testid': 'resend' }, left > 0 ? t('login.resend_in', { s: left }) : t('login.resend'));
      resend.addEventListener('click', async () => { try { const r = await api('POST', '/auth/phone/send-otp', { body: { phone, purpose: 'login' }, noAuth: true }); demoOtp = r.demo_otp || demoOtp; startTimer(60); draw(); } catch (er) { err.hidden = false; err.textContent = errMsg(er); } });
      boxes.forEach((b, i) => {
        b.addEventListener('input', () => { b.value = b.value.replace(/\D/g, '').slice(-1); if (b.value && boxes[i + 1]) boxes[i + 1].focus(); });
        b.addEventListener('keydown', (e) => { if (e.key === 'Backspace' && !b.value && boxes[i - 1]) boxes[i - 1].focus(); });
        b.addEventListener('paste', (e) => { const d = (e.clipboardData.getData('text') || '').replace(/\D/g, '').slice(0, 4); if (!d) return; e.preventDefault(); d.split('').forEach((c, j) => { if (boxes[j]) boxes[j].value = c; }); (boxes[Math.min(d.length, 3)]).focus(); });
      });
      card.append(h('div', null, h('h1', { id: 'login-h', style: { fontSize: '24px', lineHeight: '30px' } }, t('login.verify_title')), h('p', { class: 'muted', style: { marginTop: '6px' } }, t('login.verify_sub', { phone: '⁦' + phone + '⁩' }))),
        demoOtp ? h('div', { class: 'banner warn', role: 'note', 'data-testid': 'demo-otp' }, icon('info', 'sm'), h('div', null, t('login.demo_hint', { code: demoOtp }))) : null,
        row, err, btn, h('div', { class: 'row', style: { justifyContent: 'space-between' } }, h('button', { class: 'btn ghost sm', type: 'button', onclick: () => { step = 'phone'; draw(); } }, icon('back', 'sm'), t('login.change_phone')), resend));
      card.addEventListener('submit', async (e) => {
        e.preventDefault(); const code = boxes.map((b) => b.value).join('');
        if (code.length !== 4) { row.classList.add('err'); err.hidden = false; err.textContent = t('val.otp'); boxes.find((b) => !b.value).focus(); return; }
        row.classList.remove('err'); err.hidden = true;
        await busy(btn, async () => {
          try {
            const r = await api('POST', '/auth/phone/verify-otp', { body: { phone, otp: code, purpose: 'login' }, noAuth: true });
            if (!r.user || (r.user.role !== 'admin' && r.user.role !== 'super_admin')) { notice = 'denied'; step = 'phone'; draw(); return; }
            setSession({ access_token: r.access_token, refresh_token: r.refresh_token, user: r.user });
            const me = await api('GET', '/users/me'); setUser(me); clearInterval(timer); onSuccess();
          } catch (er) { row.classList.add('err'); err.hidden = false; err.textContent = er.status === 410 ? t('login.expired') : er.status === 401 ? t('login.bad_code') : er.status === 403 ? t('login.blocked') : errMsg(er); boxes.forEach((b) => { b.value = ''; }); boxes[0].focus(); }
        });
      });
      setTimeout(() => boxes[0].focus(), 40);
    }
    card.append(h('p', { class: 'muted', style: { textAlign: 'center', fontSize: '13px' } }, t('login.legacy_hint') + ' ', h('a', { href: '/admin-legacy' }, t('login.legacy_link'))));
    mount.append(card);
  }
  function startTimer(s) { left = s; clearInterval(timer); timer = setInterval(() => { left--; const b = document.querySelector('[data-testid="resend"]'); if (b) { b.disabled = left > 0; b.textContent = left > 0 ? t('login.resend_in', { s: left }) : t('login.resend'); } if (left <= 0) clearInterval(timer); }, 1000); }
  draw();
}
