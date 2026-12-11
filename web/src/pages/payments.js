// Payments: money from buyers (spec section 7).
import { h, clear, pageHead, dataTable, statusBadge, paymentBadge, methodText, fulfillmentText } from '../ui/dom.js';
import { store, on } from '../store.js';
import { ago, dateTime, peso, toDate } from '../domain/core.js';
import { paymentActions } from './order.js';

const TABS = [
  ['online', 'Online, waiting for HitPay', (o) => o.paymentMethod === 'HITPAY' && o.paymentStatus === 'UNPAID' && !['REJECTED', 'CANCELLED', 'COMPLETED'].includes(o.status)],
  ['cash', 'Cash to confirm', (o) => o.paymentMethod === 'CASH' && o.paymentStatus === 'UNPAID' && ['ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status)],
  ['refund', 'Refunds to record', (o) => o.paymentStatus === 'REFUND_PENDING'],
  ['paid', 'Paid', (o) => o.paymentStatus === 'PAID' || o.paymentStatus === 'REFUNDED'],
];

let tab = 'online';

export function render(root, ctx) {
  const tabs = h('div', { class: 'tabs' });
  const help = h('p', { class: 'muted small', style: 'padding:12px 18px 0' });
  const table = dataTable({
    search: { placeholder: 'Order no., customer or reference', text: (o) => `${o.orderNo} ${o.buyerName} ${o.paymentReference ?? ''} ${o.paymentReceiptNo ?? ''}` },
    empty: 'Nothing waiting here.',
    onRow: (o) => { location.hash = `#/order/${o.id}`; },
    columns: [
      { key: 'no', label: 'Order', render: (o) => [h('b', o.orderNo), h('span', { class: 'sub' }, `${dateTime(o.placedAt)} · ${o.buyerName}`)] },
      { key: 'amt', label: 'Amount', num: true, sort: (o) => o.totalCentavos, render: (o) => peso(o.totalCentavos) },
      { key: 'how', label: 'Method', render: (o) => [methodText(o.paymentMethod), o.paymentReference ? h('span', { class: 'sub mono' }, o.paymentReference) : h('span', { class: 'sub' }, fulfillmentText(o.fulfillment))] },
      { key: 'st', label: 'Status', render: (o) => [paymentBadge(o.paymentStatus), ' ', statusBadge(o.status)] },
      { key: 'when', label: 'Updated', sort: (o) => toDate(o.updatedAt)?.getTime() ?? 0, render: (o) => ago(o.updatedAt) },
      { key: 'act', label: '', render: (o) => h('div', { class: 'row' }, paymentActions(ctx, o)) },
    ],
  });
  root.append(pageHead('Payments', 'Online payments (HitPay) are confirmed by HitPay automatically. Here you confirm cash and record refunds.'),
    h('div', { class: 'card' }, tabs, help, h('div', { class: 'card-head' }, table.searchBox), table.el));

  function draw() {
    clear(tabs, TABS.map(([id, label, test]) => h('button', { type: 'button', class: tab === id ? 'active' : '', onclick: () => { tab = id; draw(); table.reset(); } },
      label, h('span', { class: 'pill' }, store.orders.filter(test).length))));
    help.textContent = {
      online: 'Customers who chose to pay online and have not finished paying yet. Nothing to do: the order becomes Paid by itself once HitPay confirms.',
      cash: 'Pickup: mark cash received when the customer pays at the counter. Delivery: when the courier or staff who delivered remits the cash.',
      refund: 'Cancelled or rejected orders that were paid. Return the money (online orders: refund in the HitPay dashboard), then record the reference or "cash".',
      paid: 'Paid and refunded orders from the live window.',
    }[tab];
    table.update(store.orders.filter(TABS.find((t) => t[0] === tab)[2]));
  }
  draw();
  const off = on('orders', draw);
  return off;
}
