// Order details (spec sections 6 and 7).
import { collection, doc, onSnapshot, query } from 'firebase/firestore';
import { h, clear, pageHead, icon, statusBadge, paymentBadge, methodText, fulfillmentText, run, promptDialog, confirmDialog, openModal, field, select, badge, errorText } from '../ui/dom.js';
import { store } from '../store.js';
import { STATUS, dateTime, peso, qtyText, orderLines, staffMoves, ago, hoursLeft, isOpen, courierLoad } from '../domain/core.js';
import { printOrderReceipt, printPaymentReceipt, printRefundReceipt } from '../ui/receipts.js';
import { flag } from './orders.js';

export function render(root, ctx, [orderId]) {
  const body = h('div', { class: 'stack' }, h('p', { class: 'muted' }, 'Loading order…'));
  root.append(h('a', { href: '#/orders', class: 'btn secondary no-print', style: 'margin-bottom:14px' }, icon('back'), 'All orders'), body);
  let order = null;
  let notes = [];
  const unsub = onSnapshot(doc(ctx.db, 'orders', orderId), (s) => {
    order = s.exists() ? { id: s.id, ...s.data() } : null;
    draw();
  }, (e) => clear(body, h('div', { class: 'banner error' }, errorText(e))));
  const unsubNotes = onSnapshot(query(collection(ctx.db, 'orders', orderId, 'notes')), (s) => {
    notes = s.docs.map((d) => d.data()).sort((a, b) => (a.at?.seconds ?? 0) - (b.at?.seconds ?? 0));
    draw();
  }, () => {});

  function draw() {
    if (!order) { clear(body, h('p', { class: 'empty' }, 'Order not found.')); return; }
    const o = order;
    clear(body,
      pageHead(`Order ${o.orderNo}`, `Placed ${dateTime(o.placedAt)} (${ago(o.placedAt)}) · Receipt ${o.orderReceiptNo ?? '—'}`,
        statusBadge(o.status), paymentBadge(o.paymentStatus)),
      actionsCard(ctx, o),
      h('div', { class: 'grid grid-2' },
        h('div', { class: 'stack' }, itemsCard(o), historyCard(o)),
        h('div', { class: 'stack' }, buyerCard(o), o.fulfillment === 'DELIVERY' ? courierCard(ctx, o) : null,
          paymentCard(ctx, o), notesCard(ctx, o, notes))));
  }

  return () => { unsub(); unsubNotes(); };
}

function actionsCard(ctx, o) {
  const moves = staffMoves(o);
  const buttons = moves.map((m) => {
    const b = h('button', { class: m.danger ? 'danger' : '' }, m.label);
    b.addEventListener('click', () => {
      if (m.reason) {
        promptDialog({
          title: `${m.label}: ${o.orderNo}`, label: 'Reason (the customer sees this)', multiline: true, danger: true, confirm: m.label,
          message: m.to === 'CANCELLED' && o.status !== 'PENDING' ? 'The sold goods go back on sale.' : 'The reserved goods go back on sale.',
          onConfirm: (reason) => ctx.api.changeStatus(o.id, m.to, reason), success: `Order ${STATUS[m.to].toLowerCase()}.`,
        });
      } else if (m.remit) {
        confirmDialog({
          title: `Cash remittance from ${o.courierName ?? 'the courier'}`, confirm: 'Confirm remittance',
          message: `Confirm ${o.courierName ?? 'the courier'} handed you ${peso(o.totalCentavos)} in cash for ${o.orderNo} (receipt ${o.paymentReceiptNo}). This completes the order.`,
          onConfirm: () => ctx.api.changeStatus(o.id, m.to, null, { remit: true }), success: 'Remittance confirmed. The order is complete.',
        });
      } else if (m.needsPaid && o.paymentStatus !== 'PAID') {
        confirmDialog({ title: 'Payment needed first', message: o.paymentMethod === 'CASH' ? 'Mark the cash as received before completing the order.' : 'This order is paid online. It becomes paid once HitPay confirms the payment.', confirm: 'OK' });
      } else {
        run(b, () => ctx.api.changeStatus(o.id, m.to), `Order ${STATUS[m.to].toLowerCase()}.`).catch(() => {});
      }
    });
    return b;
  });
  const pay = paymentActions(ctx, o);
  const left = o.status === 'PENDING' ? hoursLeft(o, store.settings.pendingLimitHours ?? 24) : null;
  return h('div', { class: 'card card-pad no-print' }, h('div', { class: 'spread' },
    h('div', h('h3', isOpen(o) ? 'Next step' : 'This order is closed'),
      h('p', { class: 'muted small' }, left != null ? `Expires in ${Math.max(0, left).toFixed(1)} hours if not confirmed.` : (o.rejectReason || o.cancelReason ? `Reason: ${o.rejectReason ?? o.cancelReason}` : '')), flag(o)),
    h('div', { class: 'row' }, ...buttons, ...pay,
      h('button', { class: 'secondary', onclick: () => printOrderReceipt(o) }, icon('print'), 'Order receipt'),
      o.paymentReceiptNo ? h('button', { class: 'secondary', onclick: () => printPaymentReceipt(o) }, icon('print'), 'Payment receipt') : null,
      o.refundReceiptNo ? h('button', { class: 'secondary', onclick: () => printRefundReceipt(o) }, icon('print'), 'Refund receipt') : null)));
}

export function paymentActions(ctx, o) {
  const out = [];
  const cashDue = o.paymentMethod === 'CASH' && o.paymentStatus === 'UNPAID' && ['ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status);
  // A delivery with a courier: the courier records the cash in the app when they hand it over.
  // Online (HitPay) orders are marked paid by the payment server on their own.
  if (cashDue && o.fulfillment === 'DELIVERY' && o.courierId) {
    out.push(h('span', { class: 'muted small' }, `${o.courierName ?? 'The courier'} marks the cash in the app`));
  } else if (cashDue) {
    const cash = h('button', { class: 'gold' }, 'Cash received');
    cash.addEventListener('click', () => confirmDialog({
      title: 'Cash received', confirm: 'Cash received',
      message: `Confirm you have ${peso(o.totalCentavos)} in cash for ${o.orderNo}${o.fulfillment === 'DELIVERY' ? ' (no courier is assigned, so staff record it)' : ''}.`,
      onConfirm: () => ctx.api.cashReceived(o.id), success: 'Cash recorded. A payment receipt was issued.',
    }));
    out.push(cash);
  }
  if (o.paymentStatus === 'REFUND_PENDING') {
    const b = h('button', { class: 'gold' }, 'Record refund');
    b.addEventListener('click', () => refundDialog(ctx, o));
    out.push(b);
  }
  return out;
}

export function refundDialog(ctx, o) {
  const method = select([{ value: 'HITPAY', label: 'HitPay (refund in the HitPay dashboard)' }, { value: 'CASH', label: 'Cash' }], o.paymentMethod === 'CASH' ? 'CASH' : 'HITPAY');
  const hitpayHint = 'HitPay refund reference';
  const ref = h('input', { maxlength: 60, placeholder: o.paymentMethod === 'CASH' ? 'Name of the person who received the cash (or "cash")' : hitpayHint });
  method.addEventListener('change', () => { ref.placeholder = method.value === 'CASH' ? 'Name of the person who received the cash (or "cash")' : hitpayHint; });
  openModal({
    title: `Record refund for ${o.orderNo}`,
    body: [h('p', { class: 'muted' }, `Return ${peso(o.totalCentavos)} to ${o.buyerName}, then record it here. A refund receipt is issued.`),
      field('How the money was returned', method), field('Reference', ref)],
    actions: [{ label: 'Back', class: 'secondary' }, { label: 'Save refund', onClick: () => ctx.api.recordRefund(o.id, { method: method.value, reference: ref.value }), success: 'Refund recorded.' }],
  });
}

function itemsCard(o) {
  const lines = orderLines(o);
  return h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('h2', 'Items'), h('span', { class: 'muted small' }, `Prices fixed when ordered · share rate ${((o.shareRateBps ?? 0) / 100).toFixed(2)}%`)),
    h('div', { class: 'table-wrap' }, h('table',
      h('thead', h('tr', h('th', 'Product'), h('th', { class: 'num' }, 'Qty'), h('th', { class: 'num' }, 'Unit price'), h('th', { class: 'num' }, 'Line total'))),
      h('tbody', lines.map((l) => h('tr',
        h('td', h('b', l.productName), h('span', { class: 'sub' }, `${l.farmName ?? ''}${l.packContents ? ` · ${l.packContents}` : ''}${l.payoutId ? ' · paid out' : ''}`)),
        h('td', { class: 'num' }, qtyText(l.quantityHundredths, l.unit)),
        h('td', { class: 'num' }, peso(l.unitPriceCentavos), l.priceTier === 'BULK' ? h('span', { class: 'sub' }, 'bulk') : null),
        h('td', { class: 'num' }, peso(l.lineTotalCentavos))))))),
    h('div', { class: 'card-pad' }, h('div', { class: 'totals' },
      h('div', h('span', 'Subtotal'), h('span', peso(o.subtotalCentavos))),
      h('div', h('span', 'Delivery fee'), h('span', peso(o.deliveryFeeCentavos))),
      h('div', { class: 'grand' }, h('span', 'Total'), h('span', peso(o.totalCentavos))))));
}

function buyerCard(o) {
  const a = o.deliveryAddress;
  return h('div', { class: 'card card-pad' }, h('h2', { style: 'margin-bottom:10px' }, 'Customer and fulfillment'),
    h('dl', { class: 'kv' },
      h('dt', 'Customer'), h('dd', o.buyerName, o.isBusiness ? [' ', badge('Business', 'b-blue')] : null),
      o.businessName ? [h('dt', 'Business name'), h('dd', o.businessName)] : null,
      h('dt', 'Phone'), h('dd', o.buyerPhone ? h('a', { href: `tel:${o.buyerPhone}` }, o.buyerPhone) : '—'),
      h('dt', 'Fulfillment'), h('dd', fulfillmentText(o.fulfillment)),
      o.fulfillment === 'DELIVERY' && a ? [h('dt', 'Deliver to'), h('dd', [a.recipientName, a.phone, a.street, a.barangay, a.municipality, a.province].filter(Boolean).join(', '), a.notes ? h('span', { class: 'sub' }, a.notes) : null)]
        : [h('dt', 'Pickup at'), h('dd', o.pickupAddress || store.settings.pickupAddress || 'The co-op')],
      o.buyerNote ? [h('dt', 'Customer note'), h('dd', o.buyerNote)] : null));
}

const DELIVERY = {
  ASSIGNED: ['Assigned to courier', 'b-gray'],
  PICKED_UP: ['Picked up by courier', 'b-blue'],
  DELIVERED: ['Delivered by courier', 'b-green'],
  FAILED: ['Delivery failed', 'b-red'],
};

/** The courier's progress on a delivery order, as a badge (nothing when no courier). */
export function deliveryBadge(o) {
  const d = DELIVERY[o.deliveryStatus];
  if (!d) return null;
  const tries = o.deliveryAttempt ?? 1;
  // After a failed try the courier can go again: "Courier has it, attempt 2".
  return badge(tries > 1 && ['PICKED_UP', 'DELIVERED', 'FAILED'].includes(o.deliveryStatus) ? `${d[0]}, attempt ${tries}` : d[0], d[1]);
}

/** Delivery orders: who delivers it, and how it is going. Staff hand it to a courier here. */
function courierCard(ctx, o) {
  const open = ['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status);
  // Available couriers first, then by how many deliveries they already have.
  const loadOf = (u) => courierLoad(store.orders.filter((x) => x.id !== o.id), u.id);
  const couriers = store.users.filter((u) => u.role === 'COURIER' && u.active !== false)
    .sort((a, b) => loadOf(a).count - loadOf(b).count || (a.fullName ?? '').localeCompare(b.fullName ?? ''));
  const busyText = (u) => {
    const l = loadOf(u);
    if (!l.busy) return 'available';
    return `${l.onRoad ? 'on the road' : 'busy'}, ${l.count} ongoing`;
  };
  const head = h('h2', { style: 'margin-bottom:10px' }, 'Courier');
  const info = o.courierId ? h('dl', { class: 'kv' },
    h('dt', 'Courier'), h('dd', o.courierName ?? '', o.courierPhone ? [' · ', h('a', { href: `tel:${o.courierPhone}` }, o.courierPhone)] : null),
    h('dt', 'Assigned'), h('dd', dateTime(o.courierAssignedAt)),
    h('dt', 'Progress'), h('dd', deliveryBadge(o), o.deliveryUpdatedAt ? h('span', { class: 'sub' }, dateTime(o.deliveryUpdatedAt)) : null),
    o.deliveryNote ? [h('dt', o.deliveryStatus === 'FAILED' ? 'Courier note' : 'Last failed attempt'), h('dd', o.deliveryNote)] : null)
    : h('p', { class: 'muted small' }, open ? 'No courier yet. Pick one so they get the address and contact number in the app.' : 'No courier was assigned.');
  if (!open) return h('div', { class: 'card card-pad' }, head, info);
  if (o.status === 'PENDING') {
    return h('div', { class: 'card card-pad' }, head,
      h('p', { class: 'muted small' }, 'Confirm the order first. Then pick a courier and they get the delivery in the app.'));
  }
  if (!couriers.length) {
    return h('div', { class: 'card card-pad' }, head, info,
      h('p', { class: 'muted small' }, 'No courier accounts yet. ', h('a', { href: '#/couriers' }, 'Create one'), '.'));
  }
  const pick = select([{ value: '', label: 'Choose a courier' }, ...couriers.map((c) => ({ value: c.id, label: `${c.fullName} (${busyText(c)})${c.phone ? ` · ${c.phone}` : ''}` }))], o.courierId ?? '');
  const assign = h('button', { class: 'small' }, o.courierId ? 'Change courier' : 'Assign courier');
  assign.addEventListener('click', () => {
    if (!pick.value) return;
    run(assign, () => ctx.api.assignCourier(o.id, { id: pick.value }), 'Courier assigned. They can see it in the app now.').catch(() => {});
  });
  const remove = o.courierId ? h('button', { class: 'secondary small' }, 'Remove courier') : null;
  remove?.addEventListener('click', () => run(remove, () => ctx.api.assignCourier(o.id, null), 'Courier removed.').catch(() => {}));
  const hint = o.deliveryStatus === 'DELIVERED'
    ? h('p', { class: 'small', style: 'margin-top:10px' }, o.paymentStatus === 'PAID' ? 'Delivered. You can complete the order now.'
      : 'Delivered, but the cash is not recorded yet. The courier taps Delivered & paid in the app.') : null;
  const remitted = o.cashRemittedAt
    ? h('p', { class: 'small muted' }, `Cash handed in, confirmed by ${o.cashRemittedByName ?? 'staff'} ${dateTime(o.cashRemittedAt)}.`)
    : (o.paymentMethod === 'CASH' && o.paidBy && o.paidBy === o.courierId
      ? h('p', { class: 'small', style: 'margin-top:6px' }, `${o.courierName ?? 'The courier'} has the cash. When they remit it, press Confirm cash remittance above.`) : null);
  return h('div', { class: 'card card-pad no-print' }, head, info, hint, remitted,
    h('div', { class: 'row', style: 'margin-top:12px' }, pick, assign, remove));
}

function paymentCard(ctx, o) {
  return h('div', { class: 'card card-pad' }, h('h2', { style: 'margin-bottom:10px' }, 'Payment'),
    h('dl', { class: 'kv' },
      h('dt', 'Method'), h('dd', methodText(o.paymentMethod)),
      h('dt', 'Status'), h('dd', paymentBadge(o.paymentStatus)),
      o.paymentMethod === 'HITPAY' && o.paymentReference ? [h('dt', 'HitPay payment'), h('dd', { class: 'mono' }, o.paymentReference)] : null,
      o.paymentNote ? [h('dt', 'Note'), h('dd', o.paymentNote)] : null,
      o.paymentReceiptNo ? [h('dt', 'Payment receipt'), h('dd', `${o.paymentReceiptNo} · ${dateTime(o.paidAt)} · ${o.paidByName ?? ''}`)] : null,
      o.refundReceiptNo ? [h('dt', 'Refund'), h('dd', `${o.refundReceiptNo} · ${methodText(o.refundMethod)} ${o.refundReference} · ${dateTime(o.refundedAt)} · ${o.refundedByName ?? ''}`)] : null));
}

function historyCard(o) {
  return h('div', { class: 'card card-pad' }, h('h2', { style: 'margin-bottom:12px' }, 'Status history'),
    h('ul', { class: 'timeline' }, [...(o.statusHistory ?? [])].reverse().map((e) => h('li',
      h('b', STATUS[e.to] ?? e.to), h('span', { class: 'muted small' }, ` · ${dateTime(e.at)} · ${e.byName ?? e.role ?? ''}${e.role && e.role !== 'STAFF' && e.role !== 'ADMIN' ? ` (${e.role.toLowerCase()})` : ''}`),
      e.reason ? h('div', { class: 'small' }, e.reason) : null))));
}

function notesCard(ctx, o, notes) {
  const text = h('textarea', { placeholder: 'Only staff see these notes', maxlength: 1000 });
  const add = h('button', { class: 'secondary small' }, 'Add note');
  add.addEventListener('click', () => run(add, async () => { await ctx.api.addNote(o.id, text.value); text.value = ''; }, 'Note added.').catch(() => {}));
  return h('div', { class: 'card card-pad no-print' }, h('h2', { style: 'margin-bottom:10px' }, 'Staff notes'),
    notes.length ? h('ul', { class: 'timeline' }, notes.map((n) => h('li', h('div', n.text), h('span', { class: 'muted small' }, `${n.byName} · ${dateTime(n.at)}`)))) : h('p', { class: 'muted small' }, 'No notes yet.'),
    h('div', { class: 'stack', style: 'margin-top:10px' }, text, h('div', add)));
}
