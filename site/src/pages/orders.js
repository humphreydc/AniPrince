// My orders: live list, newest first, with a progress track like the app's order cards.
import { h, clear, errorText } from '../dom.js';
import { t } from '../i18n.js';
import { loadSettings } from '../store.js';
import { peso, dateText, trackStep } from '../format.js';
import { statusPill, payPill, emptyState, pageHead, setTitle } from '../ui.js';
import { watchOrders, cancelOverdue } from '../api/shop.js';

const TABS = {
  active: (o) => ['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status),
  done: (o) => o.status === 'COMPLETED',
  closed: (o) => ['CANCELLED', 'REJECTED'].includes(o.status),
};

export function itemsTitle(o) {
  const names = (o.productIds ?? []).map((id) => o.items?.[id]?.productName).filter(Boolean);
  if (names.length <= 1) return names[0] ?? t('orderLabel', o.orderNo);
  if (names.length === 2) return t('orderTitleTwo', names[0], names[1]);
  return t('orderTitleMore', names[0], names[1], names.length - 2);
}

export function track(o) {
  const step = trackStep(o);
  if (step < 0) return null;
  const labels = [t('trackPlaced'), t('trackAccepted'), o.fulfillment === 'PICKUP' ? t('trackReady') : t('trackOnTheWay'), t('trackDone')];
  return h('div', { role: 'img', 'aria-label': t('trackAria', labels[step]) },
    h('div', { class: 'track' }, [0, 1, 2, 3].map((i) => h('span', { class: i <= step ? 'on' : '' }))),
    h('div', { class: 'track-labels' }, labels.map((l, i) => h('span', { class: i === step ? 'on' : '' }, l))));
}

export async function render(view, { query }) {
  setTitle(t('navOrders'));
  let tab = TABS[query.get('tab')] ? query.get('tab') : 'active';
  let orders = null;
  let swept = false;
  const tabs = h('div', { class: 'tabs', role: 'tablist', style: 'max-width:520px;margin-bottom:18px' });
  const list = h('div', { class: 'stack' }, h('p', { class: 'muted' }, t('loading')));

  function drawTabs() {
    clear(tabs, Object.keys(TABS).map((k) => h('button', { role: 'tab', 'aria-selected': String(k === tab), onclick: () => { tab = k; drawTabs(); draw(); } },
      t(`ordersTab_${k}`), orders ? ` (${orders.filter(TABS[k]).length})` : '')));
  }

  function draw() {
    if (!orders) return;
    const shown = orders.filter(TABS[tab]);
    if (!shown.length) {
      clear(list, h('div', { class: 'card' }, emptyState('receipt', t(`ordersEmpty_${tab}`), t('ordersEmptyBody'), h('a', { class: 'btn primary', href: '#/shop' }, t('heroShop')))));
      return;
    }
    clear(list, shown.map((o) => h('a', { class: 'card order-card', href: `#/orders/${o.id}` },
      h('div', { class: 'spread' },
        h('div', { style: 'min-width:0' }, h('b', { style: 'font-size:17px' }, itemsTitle(o)),
          h('div', { class: 'muted small' }, `${o.orderNo} · ${dateText(o.placedAt)} · ${t('itemsN', o.itemCount ?? 0)} · ${o.fulfillment === 'PICKUP' ? t('pickup') : t('delivery')}`)),
        h('div', { class: 'row' }, statusPill(o), o.status !== 'CANCELLED' && o.status !== 'REJECTED' ? payPill(o) : null)),
      track(o),
      h('div', { class: 'spread', style: 'margin-top:10px' },
        h('span', { class: 'muted' }, t('total')), h('span', { class: 'amount', style: 'font-size:19px' }, peso(o.totalCentavos))))));
  }

  clear(view, h('div', { class: 'wrap mid' }, pageHead(t('ordersTitle'), t('ordersSub')), tabs, list));
  drawTabs();

  const stop = watchOrders(async (next) => {
    orders = next;
    drawTabs();
    draw();
    if (!swept) {
      swept = true;
      try {
        await loadSettings();
        await cancelOverdue(next);
      } catch (e) {
        console.warn(e);
      }
    }
  }, (e) => clear(list, h('div', { class: 'card' }, emptyState('info', t('errGeneric'), errorText(e)))));

  return stop;
}
