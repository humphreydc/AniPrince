// One order: progress, items, money, payment (pay online / check again), delivery or pickup
// details, history, cancel with a reason, reviews after completion, and a printable receipt.
import { h, clear, icon, toast, busy, errorText, dialog, banner } from '../dom.js';
import { t, tList } from '../i18n.js';
import { state, loadSettings, loadProducts } from '../store.js';
import { peso, dateText, dateTimeText, canBuyerCancel } from '../format.js';
import { statusPill, payPill, emptyState, setTitle, qtyText, productImage } from '../ui.js';
import { watchOrder, cancelOrder } from '../api/shop.js';
import { payOrder, checkOrderPayment } from '../api/server.js';
import { track, itemsTitle } from './orders.js';
import { addressText } from './account.js';

export async function render(view, { params, query }) {
  clear(view, h('div', { class: 'wrap mid' }, h('p', { class: 'muted', style: 'padding:40px 0' }, t('loading'))));
  let checked = false;
  loadSettings().catch(() => null);
  await loadProducts().catch(() => null);   // photos for the item list
  const stop = watchOrder(params.id, (o) => {
    if (!o) {
      clear(view, h('div', { class: 'wrap narrow' }, emptyState('receipt', t('errOrderMissing'), null, h('a', { class: 'btn primary', href: '#/orders' }, t('navOrders')))));
      return;
    }
    setTitle(o.orderNo);
    draw(view, o, query);
    // Online orders that still show unpaid: ask the server once whether HitPay took the money.
    if (!checked && o.paymentMethod === 'HITPAY' && o.paymentStatus === 'UNPAID' && o.hitpayRequestId) {
      checked = true;
      checkOrderPayment(o.id).catch(() => null);
    }
  }, (e) => clear(view, h('div', { class: 'wrap narrow' }, emptyState('info', t('errGeneric'), errorText(e)))));
  return stop;
}

function hint(o) {
  const hours = state.settings?.pendingLimitHours ?? 24;
  switch (o.status) {
    case 'PENDING': return t('hintWaiting', hours);
    case 'ACCEPTED': return t('hintAccepted');
    case 'OUT_FOR_DELIVERY': return o.paymentMethod === 'CASH' && o.paymentStatus !== 'PAID' ? t('hintOnTheWayCash') : t('hintOnTheWay');
    case 'READY_FOR_PICKUP': return t('hintPickup');
    case 'COMPLETED': return t('hintDone');
    case 'CANCELLED': return o.paymentStatus === 'REFUND_PENDING' ? t('hintRefund') : null;
    case 'REJECTED': return o.paymentStatus === 'REFUND_PENDING' ? t('hintRefund') : null;
    default: return null;
  }
}

function draw(view, o, query) {
  const payBox = h('div');
  if (o.paymentMethod === 'HITPAY' && o.paymentStatus === 'UNPAID' && ['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status)) {
    const pay = h('button', { class: 'btn gold' }, icon('shield'), t('payNow', peso(o.totalCentavos)));
    pay.addEventListener('click', () => busy(pay, async () => {
      try {
        const { url } = await payOrder(o.id);
        if (url && /^https:\/\//.test(url)) location.href = url;
      } catch (e) {
        toast(errorText(e), 'error');
      }
    }));
    const again = h('button', { class: 'btn ghost' }, t('checkAgain'));
    again.addEventListener('click', () => busy(again, async () => {
      try {
        const r = await checkOrderPayment(o.id);
        toast(r.paymentStatus === 'PAID' ? t('paymentConfirmed') : t('paymentNotYet'), r.paymentStatus === 'PAID' ? 'ok' : 'error');
      } catch (e) {
        toast(errorText(e), 'error');
      }
    }));
    clear(payBox, h('div', { class: 'card stack', style: 'border-color:var(--gold)' },
      h('div', { class: 'notice' }, icon('info'), h('span', t('payOnlineNote', peso(o.totalCentavos)))),
      h('div', { class: 'row' }, pay, again)));
  }

  const cancel = canBuyerCancel(o) ? h('button', { class: 'btn danger-ghost', onclick: () => cancelDialog(o) }, icon('close'), t('cancelOrder')) : null;
  const h1 = o.statusHistory ?? [];
  const closedBy = (entry) => (entry?.role === 'SYSTEM' ? t('bySystem') : entry?.role === 'BUYER' ? t('byYou') : t('byCoop'));
  const lastEntry = h1[h1.length - 1];
  const hintText = hint(o);

  clear(view, h('div', { class: 'wrap mid', style: 'padding-top:28px' },
    h('nav', { class: 'crumbs no-print', 'aria-label': t('breadcrumb') }, h('a', { href: '#/orders' }, t('navOrders')), icon('chevron_right'), h('span', o.orderNo)),
    query.get('placed') && o.status === 'PENDING' ? h('div', { class: 'banner ok notice no-print', style: 'margin-bottom:16px' }, icon('check'), h('span', t('placedBanner', o.orderReceiptNo))) : null,
    h('div', { class: 'spread', style: 'margin-bottom:6px' },
      h('div', h('h1', { style: 'font-size:30px' }, itemsTitle(o)), h('p', { class: 'muted' }, `${t('orderLabel', o.orderNo)} · ${t('placedOn', dateTimeText(o.placedAt))}`)),
      h('div', { class: 'row' }, statusPill(o), payPill(o))),
    h('div', { class: 'stack', style: 'gap:18px;margin-top:16px' },
      track(o) ? h('div', { class: 'card' }, track(o), hintText ? h('p', { class: 'muted', style: 'margin-top:12px' }, hintText) : null) : (hintText ? h('div', { class: 'banner gold' }, hintText) : null),
      o.status === 'CANCELLED' && o.cancelReason ? h('div', { class: 'banner error' }, t('cancelledBecause', o.cancelReason, closedBy(lastEntry))) : null,
      o.status === 'REJECTED' && o.rejectReason ? h('div', { class: 'banner error' }, t('rejectedBecause', o.rejectReason)) : null,
      payBox,
      h('section', { class: 'card' },
        h('h3', { style: 'margin-bottom:12px' }, t('items')),
        h('div', { class: 'rows' }, (o.productIds ?? []).map((id) => {
          const l = o.items[id];
          return h('div', { class: 'line' },
            productImage({ id, category: l.category, name: l.productName, photoUrls: state.products.find((x) => x.id === id)?.photoUrls }, { cls: 'thumb' }),
            h('div', { class: 'grow' },
              h('a', { class: 'name', href: `#/product/${id}`, style: 'color:inherit' }, l.productName),
              h('div', { class: 'sub' }, `${qtyText(l.quantityHundredths, l.unit)} × ${peso(l.unitPriceCentavos)}${l.priceTier === 'BULK' ? ` (${t('bulkTag')})` : ''}${l.farmName ? ` · ${l.farmName}` : ''}`),
              o.status === 'COMPLETED' ? h('a', { href: `#/product/${id}`, class: 'small' }, t('rateThis')) : null),
            h('span', { class: 'amount' }, peso(l.lineTotalCentavos)));
        })),
        h('div', { class: 'sum', style: 'margin-top:12px;border-top:1px solid var(--line-soft);padding-top:10px' },
          h('div', h('span', t('subtotal')), h('span', peso(o.subtotalCentavos))),
          h('div', h('span', t('deliveryFee')), h('span', o.fulfillment === 'DELIVERY' ? peso(o.deliveryFeeCentavos) : t('free'))),
          h('div', { class: 'total' }, h('span', t('total')), h('span', { class: 'amount' }, peso(o.totalCentavos))))),
      h('div', { class: 'grid-2' },
        h('section', { class: 'card stack' },
          h('h3', o.fulfillment === 'DELIVERY' ? t('delivery') : t('pickup')),
          o.fulfillment === 'DELIVERY' && o.deliveryAddress
            ? h('p', h('b', o.deliveryAddress.recipientName), h('br'), addressText(o.deliveryAddress), h('br'), h('span', { class: 'muted' }, o.deliveryAddress.phone))
            : h('p', t('pickupAt', o.pickupAddress || t('theCoop'))),
          o.courierName ? h('div', { class: 'notice' }, icon('truck'), h('span', t('courierIs', o.courierName), o.courierPhone ? [' · ', h('a', { href: `tel:${o.courierPhone}` }, o.courierPhone)] : null)) : null,
          o.buyerNote ? h('p', { class: 'muted small' }, t('yourNote', o.buyerNote)) : null),
        h('section', { class: 'card stack' },
          h('h3', t('payment')),
          h('dl', { class: 'kv' },
            h('dt', t('method')), h('dd', o.paymentMethod === 'HITPAY' ? t('payOnline') : t('cash')),
            h('dt', t('status')), h('dd', t(`pay_${o.paymentStatus}`)),
            h('dt', t('orderReceipt')), h('dd', o.orderReceiptNo ?? '—'),
            o.paymentReceiptNo ? [h('dt', t('paymentReceipt')), h('dd', o.paymentReceiptNo)] : null,
            o.paidAt ? [h('dt', t('paidOn')), h('dd', dateText(o.paidAt))] : null,
            o.refundReceiptNo ? [h('dt', t('refundReceipt')), h('dd', o.refundReceiptNo)] : null))),
      h('section', { class: 'card' },
        h('h3', { style: 'margin-bottom:14px' }, t('history')),
        h('ol', { class: 'timeline' }, [...h1].reverse().map((e) => h('li',
          h('b', t(`status_${e.to}`)), h('span', `${dateTimeText(e.at)} · ${e.role === 'BUYER' ? t('byYou') : e.role === 'SYSTEM' ? t('bySystem') : e.role === 'COURIER' ? t('byCourier') : t('byCoop')}`),
          e.reason ? h('div', { class: 'small muted' }, e.reason) : null)))),
      h('div', { class: 'row no-print' }, cancel,
        h('button', { class: 'btn ghost', onclick: () => window.print() }, icon('receipt'), t('printReceipt')),
        o.status === 'COMPLETED' ? h('a', { class: 'btn ghost', href: '#/donate' }, icon('favorite'), t('thankFarmers')) : null))));
}

function cancelDialog(o) {
  return dialog(t('cancelOrderQ'), (close) => {
    const reasons = tList('cancelReasons');
    let picked = null;
    const other = h('textarea', { maxlength: 300, rows: 3, placeholder: t('typeReason'), class: 'input hidden' });
    const msg = h('div', { class: 'hidden' });
    const list = h('div', { class: 'stack', role: 'radiogroup', 'aria-label': t('whyCancel') }, reasons.map((r, i) => {
      const input = h('input', { type: 'radio', name: 'why', value: String(i) });
      input.addEventListener('change', () => {
        picked = i;
        other.classList.toggle('hidden', i !== reasons.length - 1);
        if (i === reasons.length - 1) other.focus();
      });
      return h('label', { class: 'choice', style: 'padding:12px 14px' }, input, h('div', h('b', { style: 'font-weight:600' }, r)));
    }));
    const yes = h('button', { type: 'submit', class: 'btn danger' }, t('cancelOrder'));
    return h('form', { class: 'stack', onsubmit: (e) => {
      e.preventDefault();
      busy(yes, async () => {
        if (picked == null) { banner(msg, 'error', t('errReason')); return; }
        const reason = picked === reasons.length - 1 ? other.value.trim() : reasons[picked];
        if (!reason) { banner(msg, 'error', t('errReason')); return; }
        try {
          const r = await cancelOrder(o.id, reason);
          toast(r.paymentStatus === 'REFUND_PENDING' ? t('cancelledRefund') : t('cancelled'));
          close(true);
        } catch (err) {
          banner(msg, 'error', errorText(err));
        }
      });
    } }, h('p', { class: 'muted' }, t('whyCancel')), list, other, msg,
    h('div', { class: 'actions' }, h('button', { type: 'button', class: 'btn ghost', onclick: () => close(false) }, t('keepOrder')), yes));
  });
}
