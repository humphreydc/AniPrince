// Orders: every order, live (spec section 6).
import { h, clear, pageHead, select, dataTable, statusBadge, paymentBadge, methodText, fulfillmentText, download } from '../ui/dom.js';
import { store, on } from '../store.js';
import { deliveryBadge } from './order.js';
import { STATUS, PAYMENT_STATUS, ago, dateTime, hoursLeft, manilaDate, peso, toCsv, toDate, orderLines, units } from '../domain/core.js';

const TABS = [
  ['ALL', 'All'], ['PENDING', 'Pending'], ['ACCEPTED', 'Confirmed'], ['OUT_FOR_DELIVERY', 'Out for delivery'],
  ['READY_FOR_PICKUP', 'Ready for pickup'], ['COMPLETED', 'Completed'], ['REJECTED', 'Declined'], ['CANCELLED', 'Cancelled'],
];

let saved = { tab: 'PENDING', payment: '', method: '', fulfillment: '', from: '', to: '' };

export function render(root) {
  const f = saved;
  const tabs = h('div', { class: 'tabs' });
  const filterBar = h('div', { class: 'filters' });
  const table = dataTable({
    search: { placeholder: 'Order no., customer, courier or payment ref.', text: (o) => `${o.orderNo} ${o.orderReceiptNo ?? ''} ${o.buyerName} ${o.businessName ?? ''} ${o.paymentReference ?? ''} ${o.buyerPhone ?? ''} ${o.courierName ?? ''}` },
    empty: 'No orders here.',
    onRow: (o) => { location.hash = `#/order/${o.id}`; },
    sort: { key: 'placed', dir: -1 },
    columns: [
      { key: 'no', label: 'Order', sort: (o) => o.orderNo, render: (o) => [h('b', o.orderNo), h('span', { class: 'sub' }, `${o.itemCount ?? orderLines(o).length} item(s)`)] },
      { key: 'placed', label: 'Placed', sort: (o) => toDate(o.placedAt)?.getTime() ?? 0, render: (o) => [dateTime(o.placedAt), h('span', { class: 'sub' }, ago(o.placedAt))] },
      { key: 'buyer', label: 'Customer', sort: (o) => o.buyerName, render: (o) => [o.buyerName, o.isBusiness && o.businessName ? h('span', { class: 'sub' }, o.businessName) : null] },
      { key: 'ful', label: 'Fulfillment', render: (o) => fulfillmentText(o.fulfillment) },
      { key: 'total', label: 'Total', num: true, sort: (o) => o.totalCentavos, render: (o) => peso(o.totalCentavos) },
      { key: 'pay', label: 'Payment', render: (o) => [paymentBadge(o.paymentStatus), h('span', { class: 'sub' }, methodText(o.paymentMethod))] },
      { key: 'status', label: 'Status', render: (o) => [statusBadge(o.status), flag(o), o.courierId ? [' ', deliveryBadge(o)] : null] },
    ],
  });
  const card = h('div', { class: 'card' }, tabs, h('div', { class: 'card-head' }, h('div', { class: 'row grow' }, table.searchBox, filterBar)), table.el);
  root.append(pageHead('Orders', `New orders from the app appear here instantly. Showing the newest ${store.orders.length >= 1000 ? '1000' : 'orders'}; use Reports for older periods.`,
    h('button', { class: 'secondary', onclick: exportCsv }, 'Export CSV')), card);

  function base() {
    const from = f.from ? new Date(`${f.from}T00:00:00+08:00`) : null;
    const to = f.to ? new Date(`${f.to}T23:59:59+08:00`) : null;
    return store.orders.filter((o) => (!f.payment || o.paymentStatus === f.payment)
      && (!f.method || o.paymentMethod === f.method)
      && (!f.fulfillment || o.fulfillment === f.fulfillment)
      && (!from || toDate(o.placedAt) >= from) && (!to || toDate(o.placedAt) <= to));
  }

  function draw() {
    const rows = base();
    const counts = Object.fromEntries(TABS.map(([id]) => [id, id === 'ALL' ? rows.length : rows.filter((o) => o.status === id).length]));
    clear(tabs, TABS.map(([id, label]) => h('button', { type: 'button', class: f.tab === id ? 'active' : '', onclick: () => { f.tab = id; draw(); table.reset(); } },
      label, h('span', { class: 'pill' }, counts[id]))));
    table.update(f.tab === 'ALL' ? rows : rows.filter((o) => o.status === f.tab));
  }

  const dateIn = (key) => h('input', { type: 'date', value: f[key], 'aria-label': key === 'from' ? 'From date' : 'To date', onchange: (e) => { f[key] = e.target.value; draw(); } });
  clear(filterBar,
    select([{ value: '', label: 'Any payment status' }, ...Object.entries(PAYMENT_STATUS).map(([value, label]) => ({ value, label }))], f.payment, { onchange: (e) => { f.payment = e.target.value; draw(); } }),
    select([{ value: '', label: 'Any payment' }, { value: 'HITPAY', label: 'Online (HitPay)' }, { value: 'CASH', label: 'Cash' }], f.method, { onchange: (e) => { f.method = e.target.value; draw(); } }),
    select([{ value: '', label: 'Delivery or pickup' }, { value: 'DELIVERY', label: 'Delivery' }, { value: 'PICKUP', label: 'Pickup' }], f.fulfillment, { onchange: (e) => { f.fulfillment = e.target.value; draw(); } }),
    dateIn('from'), h('span', { class: 'muted' }, 'to'), dateIn('to'));

  function exportCsv() {
    const rows = table.rows();
    download(`aniprince-orders-${manilaDate()}.csv`, toCsv(rows, [
      { label: 'Order no.', value: (o) => o.orderNo }, { label: 'Order receipt', value: (o) => o.orderReceiptNo ?? '' },
      { label: 'Placed', value: (o) => dateTime(o.placedAt) }, { label: 'Customer', value: (o) => o.buyerName },
      { label: 'Business', value: (o) => o.businessName ?? '' }, { label: 'Phone', value: (o) => o.buyerPhone ?? '' },
      { label: 'Fulfillment', value: (o) => fulfillmentText(o.fulfillment) }, { label: 'Status', value: (o) => STATUS[o.status] },
      { label: 'Payment method', value: (o) => methodText(o.paymentMethod) }, { label: 'Payment status', value: (o) => PAYMENT_STATUS[o.paymentStatus] },
      { label: 'Payment ref.', value: (o) => o.paymentReference ?? '' },
      { label: 'Items', value: (o) => orderLines(o).map((l) => `${units(l.quantityHundredths)} x ${l.productName}`).join('; ') },
      { label: 'Subtotal', value: (o) => (o.subtotalCentavos / 100).toFixed(2) }, { label: 'Delivery fee', value: (o) => (o.deliveryFeeCentavos / 100).toFixed(2) },
      { label: 'Total', value: (o) => (o.totalCentavos / 100).toFixed(2) },
      { label: 'Reason', value: (o) => o.rejectReason ?? o.cancelReason ?? '' },
    ]));
  }

  draw();
  const off = on('orders', draw);
  const timer = setInterval(draw, 60 * 1000);
  return () => { off(); clearInterval(timer); saved = f; };
}

export function flag(o) {
  if (o.status === 'PENDING') {
    const left = hoursLeft(o, store.settings.pendingLimitHours ?? 24);
    if (left != null && left < 3) return h('span', { class: 'sub flag' }, left <= 0 ? 'Past the time limit' : `${left.toFixed(1)} h left to confirm`);
  }
  if (o.status === 'READY_FOR_PICKUP' && toDate(o.dispatchedAt) && Date.now() - toDate(o.dispatchedAt).getTime() > 24 * 3600 * 1000) {
    return h('span', { class: 'sub flag warn' }, `Waiting ${ago(o.dispatchedAt).replace(' ago', '')}`);
  }
  return null;
}
