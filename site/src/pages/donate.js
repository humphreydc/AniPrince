// Donate to AniPrince farmers through HitPay (GCash, QR Ph, cards), like the app's Donate screen.
import { h, clear, icon, busy, errorText, banner } from '../dom.js';
import { t } from '../i18n.js';
import { state, isBuyer } from '../store.js';
import { go } from '../nav.js';
import { DONATION_MIN, DONATION_MAX, DONATION_PRESETS } from '../config.js';
import { peso, parsePeso } from '../format.js';
import { setTitle } from '../ui.js';
import { donate } from '../api/server.js';

export async function render(view) {
  setTitle(t('navDonate'));
  let amount = DONATION_PRESETS[1];
  const chips = h('div', { class: 'chips', role: 'radiogroup', 'aria-label': t('donationAmount') });
  const own = h('input', { class: 'input', inputmode: 'decimal', placeholder: t('ownAmount'), 'aria-label': t('ownAmount') });
  const message = h('textarea', { class: 'input', maxlength: 200, rows: 3, placeholder: t('donationMsgHint') });
  const msg = h('div', { class: 'hidden' });
  const give = h('button', { class: 'btn gold lg block', type: 'submit' });

  function drawChips() {
    clear(chips, DONATION_PRESETS.map((c) => h('button', { type: 'button', class: 'chip', role: 'radio', 'aria-checked': String(amount === c && !own.value), 'aria-pressed': String(amount === c && !own.value),
      onclick: () => { amount = c; own.value = ''; drawChips(); drawGive(); } }, peso(c).replace('.00', ''))));
  }
  function drawGive() {
    clear(give, icon('favorite'), t('donateAmount', peso(amount)));
  }
  own.addEventListener('input', () => {
    const c = parsePeso(own.value);
    amount = c ?? DONATION_PRESETS[0];
    drawChips();
    drawGive();
  });

  const form = h('form', { class: 'card pad-lg stack', onsubmit: (e) => {
    e.preventDefault();
    busy(give, async () => {
      banner(msg, null, '');
      if (!state.user) { go('login?next=donate'); return; }
      if (!isBuyer()) { banner(msg, 'error', t('donateCustomersOnly')); return; }
      if (own.value && parsePeso(own.value) == null) { banner(msg, 'error', t('errAmount')); return; }
      if (amount < DONATION_MIN || amount > DONATION_MAX) { banner(msg, 'error', t('donationRange', peso(DONATION_MIN), peso(DONATION_MAX))); return; }
      try {
        const r = await donate({ amountCentavos: amount, message: message.value.trim() });
        try { sessionStorage.setItem('aniprince.donation', r.donationId); } catch { /* ignore */ }
        if (r.url && /^https:\/\//.test(r.url)) location.href = r.url;
      } catch (err) {
        banner(msg, 'error', errorText(err));
      }
    });
  } },
  h('h2', { style: 'font-size:24px' }, t('donateFormTitle')),
  h('p', { class: 'muted' }, t('donateFormSub')),
  chips, field2(t('ownAmount'), own), field2(t('donationMsg'), message), msg, give,
  h('div', { class: 'notice muted small' }, icon('shield'), h('span', t('donateSafe'))));

  clear(view, h('div',
    h('section', { class: 'hero' },
      h('div', { class: 'hero-bg', style: 'background-image:url(img/farmer.jpg);background-position:center 30%' }),
      h('div', { class: 'wrap', style: 'position:relative;padding-top:72px;padding-bottom:72px' },
        h('span', { class: 'hero-pill' }, icon('favorite'), t('donateEyebrow')),
        h('h1', { style: 'max-width:16ch' }, t('donateHeroTitle')),
        h('p', { class: 'lead' }, t('donateHeroSub')))),
    h('section', { class: 'section' }, h('div', { class: 'wrap split', style: 'align-items:start' },
      h('div',
        h('h2', t('whereGoes')),
        h('ul', { class: 'checks' }, ['don1', 'don2', 'don3'].map((k) => h('li', icon('check'), h('div', h('b', t(`${k}Title`)), h('span', t(`${k}Body`))))))),
      form))));
  drawChips();
  drawGive();
}

function field2(label, control) {
  const id = `d${Math.random().toString(36).slice(2, 8)}`;
  control.id = id;
  return h('div', { class: 'field' }, h('label', { for: id }, label), control);
}
