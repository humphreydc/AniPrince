// Pure business rules shared by every page and by the tests. No Firebase imports here.

export const ZONE_OFFSET_MS = 8 * 60 * 60 * 1000; // Philippine time, UTC+8, no daylight saving
export const DAY_MS = 24 * 60 * 60 * 1000;
export const MAX_LINES_PER_ORDER = 8; // firestore.rules allows at most 8 different products per order

export const CATEGORIES = [
  { id: 'VEGETABLES', label: 'Vegetables', sellByDays: 4 },
  { id: 'FRUITS', label: 'Fruits', sellByDays: 7 },
  { id: 'GRAINS', label: 'Grains', sellByDays: 90 },
  { id: 'ROOT_CROPS', label: 'Root Crops', sellByDays: 21 },
];

export const UNITS = [
  { id: 'PACK', label: 'pack' },
  { id: 'BUNDLE', label: 'bundle' },
  { id: 'PIECE', label: 'piece' },
  { id: 'TRAY', label: 'tray' },
  { id: 'SACK', label: 'sack' },
  { id: 'CRATE', label: 'crate' },
  { id: 'DOZEN', label: 'dozen' },
];

export const STATUS = {
  PENDING: 'Pending',
  ACCEPTED: 'Confirmed',
  REJECTED: 'Declined',
  CANCELLED: 'Cancelled',
  OUT_FOR_DELIVERY: 'Out for delivery',
  READY_FOR_PICKUP: 'Ready for pickup',
  COMPLETED: 'Completed',
};

export const PAYMENT_STATUS = {
  UNPAID: 'Unpaid',
  PAID: 'Paid',
  REFUND_PENDING: 'Refund pending',
  REFUNDED: 'Refunded',
};

export const PAYMENT_METHOD = { HITPAY: 'Online (HitPay)', CASH: 'Cash' };
export const FULFILLMENT = { DELIVERY: 'Delivery', PICKUP: 'Pickup' };

export const DEFAULT_SETTINGS = {
  shareRateBps: 800,
  deliveryEnabled: false,
  deliveryFeeCentavos: 5000,
  deliveryArea: '',
  pickupAddress: '',
  pickupHours: '',
  pendingLimitHours: 24,
  nearSellByDays: 2,
  lowStockUnits: 5,
};

export function categoryLabel(id) {
  return CATEGORIES.find((c) => c.id === id)?.label ?? id ?? '';
}

export function unitLabel(id, n = 1) {
  if (id === 'KILOGRAM') return 'kg';
  const u = UNITS.find((x) => x.id === id)?.label ?? String(id ?? '').toLowerCase();
  return n === 1 ? u : (u === 'piece' ? 'pieces' : u + 's');
}

// ------------------------------------------------------------------ money

/** 8000 → "₱80.00" */
export function peso(centavos) {
  const c = Number(centavos ?? 0);
  const sign = c < 0 ? '-' : '';
  const abs = Math.abs(c);
  const whole = Math.floor(abs / 100).toLocaleString('en-PH');
  return `${sign}₱${whole}.${String(abs % 100).padStart(2, '0')}`;
}

/** "80", "80.5", "1,250.00" → centavos. Throws a plain message on bad input. */
export function toCentavos(text, field = 'Amount', { allowZero = false } = {}) {
  const t = String(text ?? '').replace(/[₱,\s]/g, '');
  if (!/^\d+(\.\d{1,2})?$/.test(t)) throw new Error(`${field}: enter an amount like 80 or 80.50`);
  const [w, f = ''] = t.split('.');
  const c = Number(w) * 100 + Number((f + '00').slice(0, 2));
  if (!Number.isSafeInteger(c) || c > 1_000_000_000) throw new Error(`${field} is too large`);
  if (c === 0 && !allowZero) throw new Error(`${field} must be greater than zero`);
  return c;
}

export function centavosToInput(c) {
  if (c == null) return '';
  return `${Math.floor(c / 100)}.${String(c % 100).padStart(2, '0')}`;
}

/** The association's share of one sold line, rounded half up to the centavo. */
export function shareOf(lineTotalCentavos, shareRateBps) {
  return Math.floor((lineTotalCentavos * shareRateBps + 5000) / 10000);
}

export function percent(bps) {
  return `${(bps / 100).toFixed(bps % 100 === 0 ? 0 : 2)}%`;
}

// ------------------------------------------------------------------ quantities

/** Stock and order quantities are stored in hundredths of a unit; listings sell whole units. */
export function units(hundredths) {
  return Math.floor(Number(hundredths ?? 0) / 100);
}

export function toHundredths(wholeUnits, field = 'Quantity') {
  const n = Number(wholeUnits);
  if (!Number.isInteger(n) || n <= 0) throw new Error(`${field} must be a whole number greater than zero`);
  if (n > 1_000_000) throw new Error(`${field} is too large`);
  return n * 100;
}

export function qtyText(hundredths, unit) {
  const n = units(hundredths);
  return `${n.toLocaleString('en-PH')} ${unitLabel(unit, n)}`;
}

// ------------------------------------------------------------------ dates (Philippine time)

function manilaParts(date) {
  const t = new Date(date.getTime() + ZONE_OFFSET_MS);
  return { y: t.getUTCFullYear(), m: t.getUTCMonth() + 1, d: t.getUTCDate(), hh: t.getUTCHours(), mm: t.getUTCMinutes(), dow: t.getUTCDay() };
}

const p2 = (n) => String(n).padStart(2, '0');

/** "2026-12-04" */
export function manilaDate(date = new Date()) {
  const p = manilaParts(date);
  return `${p.y}-${p2(p.m)}-${p2(p.d)}`;
}

/** "20261204", used in receipt numbers. */
export function manilaDayKey(date = new Date()) {
  return manilaDate(date).replaceAll('-', '');
}

/** Midnight at the start of a "YYYY-MM-DD" day in Manila, as a Date. */
export function dayStart(day) {
  const [y, m, d] = day.split('-').map(Number);
  return new Date(Date.UTC(y, m - 1, d) - ZONE_OFFSET_MS);
}

export function addDays(day, n) {
  return manilaDate(new Date(dayStart(day).getTime() + n * DAY_MS + 12 * 60 * 60 * 1000));
}

/** Monday of the week that contains the date, Monday to Sunday in Philippine time. */
export function weekStartOf(date = new Date()) {
  const p = manilaParts(date);
  const back = (p.dow + 6) % 7;
  return addDays(manilaDate(date), -back);
}

export function weekLabel(weekStart) {
  return `${shortDay(weekStart)} – ${shortDay(addDays(weekStart, 6))}`;
}

export function shortDay(day) {
  if (!day) return '';
  return dayStart(day).toLocaleDateString('en-PH', { timeZone: 'Asia/Manila', month: 'short', day: 'numeric', year: 'numeric' });
}

export function daysBetween(fromDay, toDay) {
  return Math.round((dayStart(toDay) - dayStart(fromDay)) / DAY_MS);
}

export function toDate(ts) {
  if (!ts) return null;
  if (ts instanceof Date) return ts;
  if (typeof ts.toDate === 'function') return ts.toDate();
  if (typeof ts.seconds === 'number') return new Date(ts.seconds * 1000);
  return new Date(ts);
}

export function dateTime(ts) {
  const d = toDate(ts);
  if (!d) return '—';
  return d.toLocaleString('en-PH', { timeZone: 'Asia/Manila', month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit' });
}

export function ago(ts, now = Date.now()) {
  const d = toDate(ts);
  if (!d) return '';
  const mins = Math.max(0, Math.round((now - d.getTime()) / 60000));
  if (mins < 1) return 'just now';
  if (mins < 60) return `${mins} min ago`;
  const h = Math.floor(mins / 60);
  if (h < 48) return `${h} h ago`;
  return `${Math.floor(h / 24)} days ago`;
}

/** Suggested sell-by date for an intake, by category (staff can change it). */
export function suggestedSellBy(category, receivedDay) {
  const c = CATEGORIES.find((x) => x.id === category);
  return addDays(receivedDay, c ? c.sellByDays : 4);
}

// ------------------------------------------------------------------ orders

/** Which status changes staff may make, and what each one is called on a button. */
/** A cash order whose money the courier collected on delivery (and still has to remit). */
export function courierHasCash(order) {
  return order.paymentMethod === 'CASH' && !!order.courierId && order.paidBy === order.courierId
    && order.paymentStatus === 'PAID';
}

export function staffMoves(order) {
  const s = order.status;
  const moves = [];
  if (s === 'PENDING') moves.push({ to: 'ACCEPTED', label: 'Confirm order' }, { to: 'REJECTED', label: 'Decline', reason: true, danger: true });
  if (s === 'ACCEPTED') {
    // With a courier, the courier's "I picked it up" in the app sets it out for delivery.
    if (order.fulfillment === 'DELIVERY' && !order.courierId) moves.push({ to: 'OUT_FOR_DELIVERY', label: 'Out for delivery' });
    else if (order.fulfillment !== 'DELIVERY') moves.push({ to: 'READY_FOR_PICKUP', label: 'Ready for pickup' });
  }
  if (s === 'OUT_FOR_DELIVERY' || s === 'READY_FOR_PICKUP') {
    // Cash the courier collected: staff confirm they got it from the courier, which completes the order.
    if (courierHasCash(order) && !order.cashRemittedAt) {
      moves.push({ to: 'COMPLETED', label: 'Confirm cash remittance', needsPaid: true, remit: true });
    } else {
      moves.push({ to: 'COMPLETED', label: s === 'READY_FOR_PICKUP' ? 'Picked up' : 'Delivered', needsPaid: true });
    }
  }
  if (['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(s)) {
    moves.push({ to: 'CANCELLED', label: 'Cancel order', reason: true, danger: true });
  }
  return moves;
}

export function stockEffect(from, to) {
  if (from === 'PENDING' && to === 'ACCEPTED') return 'COMMIT';
  if (from === 'PENDING' && (to === 'REJECTED' || to === 'CANCELLED')) return 'RELEASE';
  if (['ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(from) && to === 'CANCELLED') return 'RETURN';
  return 'NONE';
}

export function applyStock(effect, available, reserved, q) {
  switch (effect) {
    case 'COMMIT':
      if (reserved < q) throw new Error('Reserved stock is lower than the order quantity. Check the stock log.');
      return { available, reserved: reserved - q, movement: 'SALE' };
    case 'RELEASE':
      if (reserved < q) throw new Error('Reserved stock is lower than the order quantity. Check the stock log.');
      return { available: available + q, reserved: reserved - q, movement: 'RELEASE' };
    case 'RETURN':
      return { available: available + q, reserved, movement: 'RETURN_TO_STOCK' };
    default:
      return { available, reserved, movement: null };
  }
}

export function txnTypeFor(status) {
  return {
    ACCEPTED: 'ORDER_ACCEPTED',
    REJECTED: 'ORDER_REJECTED',
    CANCELLED: 'ORDER_CANCELLED',
    OUT_FOR_DELIVERY: 'ORDER_OUT_FOR_DELIVERY',
    READY_FOR_PICKUP: 'ORDER_READY_FOR_PICKUP',
    COMPLETED: 'ORDER_COMPLETED',
  }[status];
}

export function isOpen(order) {
  return !['REJECTED', 'CANCELLED', 'COMPLETED'].includes(order.status);
}

export function orderLines(order) {
  const ids = order.productIds ?? Object.keys(order.items ?? {});
  return ids.map((id) => ({ productId: id, ...(order.items?.[id] ?? {}) }));
}

/** Pending orders older than the limit; the website cancels them when staff open it. */
export function overdue(orders, limitHours, now = Date.now()) {
  return orders.filter((o) => o.status === 'PENDING' && toDate(o.placedAt)
    && now - toDate(o.placedAt).getTime() > limitHours * 3600 * 1000);
}

export function hoursLeft(order, limitHours, now = Date.now()) {
  const placed = toDate(order.placedAt);
  if (!placed) return null;
  return limitHours - (now - placed.getTime()) / 3600000;
}

// ------------------------------------------------------------------ payouts

/**
 * One farmer's payout for one week, from their unpaid farmerSales rows. Delivery fees never reach
 * these rows. Share is computed per line with the rate copied onto the order when it was placed.
 */
export function payoutSummary(rows, adjustments = []) {
  const byProduct = new Map();
  let sales = 0;
  let share = 0;
  for (const r of rows) {
    const lineShare = r.shareCentavos ?? shareOf(r.lineTotalCentavos, r.shareRateBps ?? 0);
    sales += r.lineTotalCentavos;
    share += lineShare;
    const key = `${r.productId}`;
    const cur = byProduct.get(key) ?? { productId: r.productId, productName: r.productName, unit: r.unit,
      quantityHundredths: 0, salesCentavos: 0, shareCentavos: 0 };
    cur.quantityHundredths += r.quantityHundredths;
    cur.salesCentavos += r.lineTotalCentavos;
    cur.shareCentavos += lineShare;
    byProduct.set(key, cur);
  }
  const adj = adjustments.reduce((s, a) => s + a.amountCentavos, 0);
  const rates = [...new Set(rows.map((r) => r.shareRateBps))];
  return {
    lines: [...byProduct.values()].sort((a, b) => a.productName.localeCompare(b.productName)),
    salesValueCentavos: sales,
    shareCentavos: share,
    shareRateBps: rates.length === 1 ? rates[0] : null,
    adjustmentsCentavos: adj,
    earningsCentavos: sales - share + adj,
  };
}

// ------------------------------------------------------------------ search keywords (same as the app)

export function normalize(text) {
  return String(text ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
}

export function keywords(name, category) {
  const out = new Set();
  for (const token of normalize(name).split(' ')) {
    for (let i = 1; i <= Math.min(token.length, 15); i++) out.add(token.slice(0, i));
  }
  for (const token of normalize(categoryLabel(category)).split(' ')) if (token) out.add(token);
  out.delete('');
  return [...out].slice(0, 80);
}

// ------------------------------------------------------------------ export

export function toCsv(rows, columns) {
  const esc = (v) => {
    const s = v == null ? '' : String(v);
    return /[",\n\r]/.test(s) || /^[=+\-@]/.test(s) ? `"${(/^[=+\-@]/.test(s) ? "'" : '') + s.replaceAll('"', '""')}"` : s;
  };
  const head = columns.map((c) => esc(c.label)).join(',');
  const body = rows.map((r) => columns.map((c) => esc(c.value(r))).join(',')).join('\r\n');
  return `﻿${head}\r\n${body}\r\n`;
}

export function validPhone(v) {
  return /^(09\d{9}|\+639\d{9})$/.test(String(v ?? ''));
}

// ------------------------------------------------------------------ donations

/**
 * Totals for donations/{id} records. Only PAID donations count toward the money totals; a PENDING
 * one is a donor who opened HitPay and has not finished paying. Donors are grouped by donorId,
 * largest total first, with the name from their newest donation.
 */
export function donationSummary(donations) {
  const paid = donations.filter((d) => d.status === 'PAID');
  const byDonor = new Map();
  for (const d of paid) {
    const key = d.donorId || `name:${d.donorName ?? ''}`;
    const when = toDate(d.paidAt ?? d.createdAt)?.getTime() ?? 0;
    const row = byDonor.get(key) ?? { donorId: d.donorId ?? null, donorName: d.donorName ?? '', count: 0, totalCentavos: 0, largestCentavos: 0, firstAt: when, lastAt: 0 };
    row.count += 1;
    row.totalCentavos += d.amountCentavos ?? 0;
    row.largestCentavos = Math.max(row.largestCentavos, d.amountCentavos ?? 0);
    row.firstAt = Math.min(row.firstAt, when);
    if (when >= row.lastAt) { row.lastAt = when; if (d.donorName) row.donorName = d.donorName; }
    byDonor.set(key, row);
  }
  const donors = [...byDonor.values()].sort((a, b) => b.totalCentavos - a.totalCentavos || a.donorName.localeCompare(b.donorName));
  const totalCentavos = paid.reduce((s, d) => s + (d.amountCentavos ?? 0), 0);
  return {
    totalCentavos,
    paidCount: paid.length,
    pendingCount: donations.filter((d) => d.status === 'PENDING').length,
    donorCount: donors.length,
    averageCentavos: paid.length ? Math.round(totalCentavos / paid.length) : 0,
    donors,
  };
}

/**
 * A courier's deliveries still in progress: open orders handed to them and not yet delivered
 * (waiting for pickup, on the road, or to be rescheduled after a failed try).
 */
export function ongoingDeliveries(orders, courierId) {
  return orders.filter((o) => o.courierId === courierId
    && ['ACCEPTED', 'OUT_FOR_DELIVERY'].includes(o.status) && o.deliveryStatus !== 'DELIVERED');
}

/** Available, or busy with how many ongoing deliveries (and whether one is on the road now). */
export function courierLoad(orders, courierId) {
  const list = ongoingDeliveries(orders, courierId);
  return { count: list.length, onRoad: list.filter((o) => o.deliveryStatus === 'PICKED_UP').length, busy: list.length > 0 };
}
