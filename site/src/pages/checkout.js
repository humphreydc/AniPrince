// Checkout: delivery or pickup, address, cash or online payment (HitPay), a note, and one order for
// the ticked cart items. Prices and stock are checked again when the order is placed.
import { h, clear, icon, toast, busy, errorText, banner } from '../dom.js';
import { t } from '../i18n.js';
import { state, loadSettings, loadProduct } from '../store.js';
import { go } from '../nav.js';
import { peso, planOrder, cartIssue } from '../format.js';
import { emptyState, pageHead, setTitle, qtyText } from '../ui.js';
import { checkout, addresses } from '../api/shop.js';
import { payOrder } from '../api/server.js';
import { tickedIds } from './cart.js';
import { addressDialog, addressText } from './account.js';

export async function render(view) {
  setTitle(t('checkoutTitle'));
  clear(view, h('div', { class: 'wrap' }, pageHead(t('checkoutTitle')), h('p', { class: 'muted' }, t('loading'))));
  const ids = tickedIds();
  if (!ids.length) {
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('cart', t('checkoutEmpty'), t('tickSome'), h('a', { class: 'btn primary', href: '#/cart' }, t('viewCart')))));
    return;
  }
  let settings;
  let products;
  let addrs;
  try {
    [settings, products, addrs] = await Promise.all([
      loadSettings(true),
      Promise.all(ids.map((id) => loadProduct(id).catch(() => null))),
      addresses(),
    ]);
  } catch (e) {
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('info', t('errGeneric'), errorText(e))));
    return;
  }
  if (!settings) {
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('schedule', t('notReadyTitle'), t('errNotReady'), h('a', { class: 'btn ghost', href: '#/cart' }, t('viewCart')))));
    return;
  }
  const lines = ids.map((id, i) => ({ id, item: state.cart.get(id), product: products[i] }));
  if (lines.some((l) => !l.item || cartIssue(l.item, l.product))) {
    clear(view, h('div', { class: 'wrap narrow' }, emptyState('info', t('fixCartFirst'), t('fixCartBody'), h('a', { class: 'btn primary', href: '#/cart' }, t('viewCart')))));
    return;
  }

  const p = state.profile;
  let fulfillment = settings.deliveryEnabled ? 'DELIVERY' : 'PICKUP';
  let addressId = addrs[0]?.id ?? null;
  let payment = 'CASH';

  const fulfilBox = h('div', { class: 'choices', role: 'radiogroup', 'aria-label': t('howGetIt') });
  const addrBox = h('div', { class: 'stack' });
  const payBox = h('div', { class: 'choices', role: 'radiogroup', 'aria-label': t('payment') });
  const note = h('textarea', { class: 'input', maxlength: 300, placeholder: t('notePlaceholder'), rows: 3 });
  const side = h('div', { class: 'card side' });
  const msg = h('div', { class: 'hidden' });

  function choice(name, value, current, ic, title, sub, disabled, onPick) {
    const input = h('input', { type: 'radio', name, value, checked: value === current, disabled });
    input.addEventListener('change', () => onPick(value));
    return h('label', { class: 'choice' }, input, icon(ic), h('div', h('b', title), h('span', sub)));
  }

  function drawFulfil() {
    const fee = peso(settings.deliveryFeeCentavos ?? 0);
    clear(fulfilBox,
      choice('fulfil', 'DELIVERY', fulfillment, 'truck', t('delivery'),
        settings.deliveryEnabled ? t('deliveryInfo', fee, settings.deliveryArea ? ` · ${settings.deliveryArea}` : '') : t('deliveryOff'),
        !settings.deliveryEnabled, (v) => { fulfillment = v; drawAll(); }),
      choice('fulfil', 'PICKUP', fulfillment, 'store', t('pickup'),
        t('pickupInfo', settings.pickupAddress || t('theCoop'), settings.pickupHours ? ` (${settings.pickupHours})` : ''),
        false, (v) => { fulfillment = v; drawAll(); }));
  }

  function drawAddresses() {
    if (fulfillment !== 'DELIVERY') { clear(addrBox); return; }
    const add = h('button', { type: 'button', class: 'btn ghost sm', onclick: async () => {
      const id = await addressDialog(null, p);
      if (id) {
        addrs = await addresses();
        addressId = id;
        drawAll();
      }
    } }, icon('add'), t('addAddress'));
    clear(addrBox, h('h3', t('deliverTo')),
      addrs.length ? h('div', { class: 'stack', role: 'radiogroup', 'aria-label': t('deliverTo') }, addrs.map((a) => {
        const input = h('input', { type: 'radio', name: 'addr', value: a.id, checked: a.id === addressId });
        input.addEventListener('change', () => { addressId = a.id; drawSide(); });
        return h('label', { class: 'choice' }, input, icon('location'), h('div', h('b', a.label || a.recipientName), h('span', addressText(a))));
      })) : h('div', { class: 'banner gold' }, t('addAddressFirst')),
      h('div', add));
  }

  function drawPay() {
    clear(payBox,
      choice('pay', 'CASH', payment, 'payments', t('cash'), fulfillment === 'DELIVERY' ? t('cashDelivery') : t('cashPickup'), false, (v) => { payment = v; drawSide(); }),
      choice('pay', 'HITPAY', payment, 'shield', t('payOnline'), t('payOnlineSub'), false, (v) => { payment = v; drawSide(); }));
  }

  function plan() {
    return planOrder(lines.map((l) => ({ product: l.product, quantityHundredths: l.item.quantityHundredths })), { fulfillment, settings });
  }

  function drawSide() {
    let pl;
    try {
      pl = plan();
    } catch (e) {
      clear(side, h('div', { class: 'banner error' }, t('fixCartFirst')));
      return;
    }
    const place = h('button', { class: 'btn primary block lg', type: 'button' }, payment === 'HITPAY' ? t('placeAndPay') : t('placeOrder'));
    place.addEventListener('click', () => busy(place, submit));
    clear(side,
      h('h3', { style: 'margin-bottom:10px' }, t('summary')),
      h('div', { class: 'rows' }, pl.lines.map((l) => h('div', { class: 'spread' },
        h('div', { style: 'min-width:0' }, h('b', l.product.name), h('div', { class: 'muted small' },
          `${qtyText(l.q, l.product.unit)} × ${peso(l.unitPriceCentavos)}${l.tier === 'BULK' ? ` (${t('bulkTag')})` : ''}`)),
        h('span', { class: 'amount' }, peso(l.lineTotalCentavos))))),
      h('div', { class: 'sum', style: 'margin-top:10px' },
        h('div', h('span', t('subtotal')), h('span', peso(pl.subtotalCentavos))),
        h('div', h('span', t('deliveryFee')), h('span', fulfillment === 'DELIVERY' ? peso(pl.deliveryFeeCentavos) : t('free'))),
        h('div', { class: 'total' }, h('span', t('total')), h('span', { class: 'amount' }, peso(pl.totalCentavos)))),
      h('div', { style: 'margin-top:14px' }, msg),
      h('div', { style: 'margin-top:12px' }, place),
      h('p', { class: 'muted small', style: 'margin-top:12px' }, payment === 'HITPAY' ? t('hitpayInfo') : t('cashInfo')),
      h('p', { class: 'muted small', style: 'margin-top:6px' }, t('pendingLimitNote', settings.pendingLimitHours ?? 24)));
  }

  async function submit() {
    banner(msg, null, '');
    if (fulfillment === 'DELIVERY' && !addressId) {
      banner(msg, 'error', t('errChooseAddress'));
      return;
    }
    if (!p.phone) {
      banner(msg, 'error', t('errNeedPhone'));
      return;
    }
    let placed;
    try {
      placed = await checkout({ productIds: ids, fulfillment, addressId, paymentMethod: payment, note: note.value });
    } catch (e) {
      banner(msg, 'error', errorText(e));
      return;
    }
    toast(t('orderPlaced', placed.receiptNo));
    if (payment === 'HITPAY') {
      try {
        const { url } = await payOrder(placed.orderId);
        if (url && /^https:\/\//.test(url)) {
          location.href = url;
          return;
        }
      } catch (e) {
        toast(errorText(e), 'error');
      }
    }
    go(`orders/${placed.orderId}?placed=1`);
  }

  function drawAll() {
    drawFulfil();
    drawAddresses();
    drawPay();
    drawSide();
  }

  clear(view, h('div', { class: 'wrap' },
    pageHead(t('checkoutTitle'), t('checkoutSub'), [h('a', { href: '#/cart' }, t('navCart')), icon('chevron_right'), h('span', t('checkoutTitle'))]),
    h('div', { class: 'with-side' },
      h('div', { class: 'stack', style: 'gap:22px' },
        h('section', { class: 'card stack' },
          h('div', { class: 'spread' }, h('h3', t('yourDetails')), h('a', { href: '#/account', class: 'small' }, t('edit'))),
          h('dl', { class: 'kv' },
            h('dt', t('name')), h('dd', p.fullName),
            h('dt', t('mobile')), h('dd', p.phone || h('span', { class: 'muted' }, t('noPhoneYet'))),
            state.user.email ? [h('dt', t('email')), h('dd', state.user.email)] : null)),
        h('section', { class: 'card stack' }, h('h3', t('howGetIt')), fulfilBox, addrBox),
        h('section', { class: 'card stack' }, h('h3', t('payment')), payBox),
        h('section', { class: 'card stack' }, h('h3', t('noteTitle')), note,
          h('p', { class: 'muted small' }, t('lineCount', lines.length, 8)))),
      side)));
  drawAll();

}
