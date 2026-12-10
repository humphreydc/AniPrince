// Where HitPay sends the buyer back after paying from the website (through the server's
// /api/hitpay/web-return). The page asks the server whether the payment went through.
import { h, clear, icon, busy, errorText } from '../dom.js';
import { t } from '../i18n.js';
import { setTitle } from '../ui.js';
import { checkOrderPayment, checkDonation } from '../api/server.js';
import { go } from '../nav.js';

export async function render(view, { query }) {
  setTitle(t('paymentTitle'));
  const ref = query.get('reference') ?? '';
  let stored = null;
  try { stored = sessionStorage.getItem('aniprince.donation'); } catch { /* ignore */ }
  const isDonation = ref.startsWith('DON-') || (!ref && stored);
  const id = ref.startsWith('DON-') ? ref.slice(4) : (ref || stored || '');
  if (!/^[A-Za-z0-9]{1,128}$/.test(id)) {
    go('orders');
    return;
  }
  const box = h('div', { class: 'card pad-lg stack', style: 'text-align:center;align-items:center' });
  clear(view, h('div', { class: 'wrap narrow', style: 'padding-top:56px' }, box));

  async function check(attempt = 1) {
    clear(box, h('div', { class: 'empty-ic' }, icon('schedule')), h('h1', { style: 'font-size:28px' }, t('checkingPayment')), h('p', { class: 'muted' }, t('checkingPaymentSub')));
    try {
      if (isDonation) {
        const r = await checkDonation(id);
        if (r.status === 'PAID') {
          try { sessionStorage.removeItem('aniprince.donation'); } catch { /* ignore */ }
          return done(t('donationThanks'), r.receiptNo ? t('donationReceipt', r.receiptNo) : t('donationThanksSub'), h('a', { class: 'btn primary', href: '#/' }, t('backHome')));
        }
      } else {
        const r = await checkOrderPayment(id);
        if (r.paymentStatus === 'PAID') return done(t('paymentConfirmed'), t('paymentConfirmedSub'), h('a', { class: 'btn primary', href: `#/orders/${id}` }, t('viewOrder')));
        if (r.paymentStatus === 'REFUND_PENDING') return done(t('paidAfterClose'), t('hintRefund'), h('a', { class: 'btn primary', href: `#/orders/${id}` }, t('viewOrder')));
      }
      if (attempt < 3) {
        setTimeout(() => check(attempt + 1), 2500 * attempt);
        return null;
      }
      notYet();
    } catch (e) {
      notYet(errorText(e));
    }
    return null;
  }
  function done(title, sub, action) {
    clear(box, h('div', { class: 'empty-ic' }, icon('check')), h('h1', { style: 'font-size:28px' }, title), h('p', { class: 'muted' }, sub), action);
  }
  function notYet(extra) {
    const again = h('button', { class: 'btn primary' }, t('checkAgain'));
    again.addEventListener('click', () => busy(again, () => check(3)));
    clear(box, h('div', { class: 'empty-ic' }, icon('info')), h('h1', { style: 'font-size:28px' }, t('paymentNotYet')),
      h('p', { class: 'muted' }, extra ?? t('paymentNotYetSub')),
      h('div', { class: 'row center' }, again, isDonation ? h('a', { class: 'btn ghost', href: '#/donate' }, t('navDonate')) : h('a', { class: 'btn ghost', href: `#/orders/${id}` }, t('viewOrder'))));
  }
  check();

}
