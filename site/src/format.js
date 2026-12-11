// Pure helpers (no Firebase, no DOM): money, quantities, dates in Philippine time, prices, and the
// checks the app makes before an order. Covered by test/format.test.js.
import { LOW_STOCK_HUNDREDTHS, MAX_LINES_PER_ORDER } from './config.js';

export const ZONE_OFFSET_MS = 8 * 60 * 60 * 1000; // Philippine time, UTC+8
export const CATEGORIES = ['VEGETABLES', 'FRUITS', 'GRAINS', 'ROOT_CROPS'];

/** 8000 -> "₱80.00" */
export function peso(centavos) {
  const c = Math.round(Number(centavos ?? 0));
  const sign = c < 0 ? '-' : '';
  const abs = Math.abs(c);
  return `${sign}₱${Math.floor(abs / 100).toLocaleString('en-PH')}.${String(abs % 100).padStart(2, '0')}`;
}

/** "80", "80.5", "1,250" -> centavos, or null when it isn't an amount. */
export function parsePeso(text) {
  const t = String(text ?? '').replace(/[₱,\s]/g, '');
  if (!/^\d{1,9}(\.\d{1,2})?$/.test(t)) return null;
  const [w, f = ''] = t.split('.');
  return Number(w) * 100 + Number((f + '00').slice(0, 2));
}

/** Whole units in stock or ordered (quantities are stored in hundredths). */
export const units = (hundredths) => Math.floor(Number(hundredths ?? 0) / 100);

function p2(n) {
  return String(n).padStart(2, '0');
}

function manila(date) {
  const t = new Date(date.getTime() + ZONE_OFFSET_MS);
  return { y: t.getUTCFullYear(), m: t.getUTCMonth() + 1, d: t.getUTCDate(), hh: t.getUTCHours(), mm: t.getUTCMinutes() };
}

/** "20261204" in Philippine time, used in order and receipt numbers. */
export function manilaDayKey(date = new Date()) {
  const p = manila(date);
  return `${p.y}${p2(p.m)}${p2(p.d)}`;
}

/** "2026-12-04" in Philippine time. */
export function manilaDate(date = new Date()) {
  const p = manila(date);
  return `${p.y}-${p2(p.m)}-${p2(p.d)}`;
}

/** Firestore Timestamp, Date, millis or null -> Date or null. */
export function toDate(v) {
  if (!v) return null;
  if (v instanceof Date) return v;
  if (typeof v.toDate === 'function') return v.toDate();
  if (typeof v === 'number') return new Date(v);
  if (typeof v.seconds === 'number') return new Date(v.seconds * 1000);
  return null;
}

const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

/** "Dec 4, 2026" (Philippine time). */
export function dateText(v) {
  const d = toDate(v);
  if (!d) return '';
  const p = manila(d);
  return `${MONTHS[p.m - 1]} ${p.d}, ${p.y}`;
}

/** "Dec 4, 2026, 3:05 PM" (Philippine time). */
export function dateTimeText(v) {
  const d = toDate(v);
  if (!d) return '';
  const p = manila(d);
  const h12 = p.hh % 12 === 0 ? 12 : p.hh % 12;
  return `${dateText(d)}, ${h12}:${p2(p.mm)} ${p.hh < 12 ? 'AM' : 'PM'}`;
}

/** Days from a "YYYY-MM-DD" day to today (Philippine time); null for a bad date. */
export function daysSince(day, now = new Date()) {
  if (typeof day !== 'string' || !/^\d{4}-\d{2}-\d{2}/.test(day)) return null;
  const a = Date.UTC(+day.slice(0, 4), +day.slice(5, 7) - 1, +day.slice(8, 10));
  const t = manilaDate(now);
  const b = Date.UTC(+t.slice(0, 4), +t.slice(5, 7) - 1, +t.slice(8, 10));
  return Math.round((b - a) / 86400000);
}

/** Price per unit for this quantity: the bulk price once the bulk quantity is reached. */
export function priceFor(p, qHundredths) {
  const bulk = p.bulkPriceCentavos != null && p.bulkMinHundredths != null && qHundredths >= p.bulkMinHundredths;
  return { unitPriceCentavos: bulk ? p.bulkPriceCentavos : p.priceCentavos, tier: bulk ? 'BULK' : 'RETAIL' };
}

/** Line total in centavos; quantities are whole units, so this is exact. */
export function lineTotal(unitPriceCentavos, qHundredths) {
  return Math.round((unitPriceCentavos * qHundredths) / 100);
}

/**
 * The badge on a product card, like the app: sold out, freshness within three days of harvest,
 * otherwise "N% below market" when the per-kg price is at least 5% under the market price.
 * Returns { kind, n } or null.
 */
export function badgeFor(p, now = new Date()) {
  if (!isBuyable(p)) return { kind: 'soldOut' };
  const days = daysSince(p.harvestDate, now);
  if (days === 0) return { kind: 'today' };
  if (days === 1) return { kind: 'yesterday' };
  if (days != null && days > 1 && days <= 3) return { kind: 'days', n: days };
  const market = p.marketPricePerKgCentavos;
  const grams = p.packWeightGrams;
  if (market > 0 && grams > 0) {
    const perKg = Math.round((p.priceCentavos * 1000) / grams);
    const pct = Math.round(((market - perKg) * 100) / market);
    if (pct >= 5) return { kind: 'savings', n: pct };
  }
  return null;
}

export function isBuyable(p) {
  return !!p && p.status === 'ACTIVE' && p.inStock === true && Number(p.availableHundredths) >= 100;
}

export function isLowStock(p) {
  return isBuyable(p) && p.availableHundredths <= LOW_STOCK_HUNDREDTHS;
}

/**
 * What is wrong with a cart line before checkout, or null: { kind: 'unavailable' | 'onlyLeft' |
 * 'minimum', ... }. Same checks as the app's cart screen.
 */
export function cartIssue(item, p) {
  if (!p || p.status !== 'ACTIVE' || !(p.availableHundredths >= 100)) return { kind: 'unavailable' };
  const q = item.quantityHundredths;
  if (q > p.availableHundredths) return { kind: 'onlyLeft', available: p.availableHundredths };
  if (q < (p.minOrderHundredths || 100)) return { kind: 'minimum', min: p.minOrderHundredths || 100 };
  return null;
}

/**
 * Prices the chosen cart lines the way the checkout will: [{ product, q, unitPriceCentavos, tier,
 * lineTotalCentavos }], subtotal, fee and total. Throws { code } for something the buyer must fix.
 */
export function planOrder(lines, { fulfillment, settings }) {
  if (!lines.length) throw Object.assign(new Error('empty'), { code: 'empty' });
  if (lines.length > MAX_LINES_PER_ORDER) throw Object.assign(new Error('tooMany'), { code: 'tooMany' });
  const seen = new Set();
  const out = [];
  let subtotal = 0;
  for (const { product: p, quantityHundredths: q } of lines) {
    if (seen.has(p.id)) throw Object.assign(new Error('duplicate'), { code: 'duplicate' });
    seen.add(p.id);
    const issue = cartIssue({ quantityHundredths: q }, p);
    if (issue) throw Object.assign(new Error(issue.kind), { code: issue.kind, product: p, issue });
    if (!Number.isInteger(q) || q % 100 !== 0) throw Object.assign(new Error('quantity'), { code: 'quantity', product: p });
    const { unitPriceCentavos, tier } = priceFor(p, q);
    const total = lineTotal(unitPriceCentavos, q);
    subtotal += total;
    out.push({ product: p, q, unitPriceCentavos, tier, lineTotalCentavos: total });
  }
  if (fulfillment === 'DELIVERY' && !settings?.deliveryEnabled) throw Object.assign(new Error('deliveryOff'), { code: 'deliveryOff' });
  const fee = fulfillment === 'DELIVERY' ? Number(settings.deliveryFeeCentavos || 0) : 0;
  return { lines: out, subtotalCentavos: subtotal, deliveryFeeCentavos: fee, totalCentavos: subtotal + fee };
}

/** "ORD-20261204-K3F9QZ" from the new order's id. */
export function orderNo(orderId, date = new Date()) {
  return `ORD-${manilaDayKey(date)}-${orderId.slice(0, 6).toUpperCase()}`;
}

const TXN_CODES = { ORDER_PLACED: 'PL', ORDER_CANCELLED: 'CN' };
/** "TXN-20261204-K3F9QZ-PL" */
export function txnNo(no, type) {
  return `TXN-${no.slice(4)}-${TXN_CODES[type]}`;
}

export const validPhone = (v) => /^(09\d{9}|\+639\d{9})$/.test(String(v ?? '').trim());

/** "0917 123 4567" style input -> "09171234567"; +63 numbers keep their form. */
export function cleanPhone(v) {
  const s = String(v ?? '').replace(/[\s()-]/g, '');
  if (/^639\d{9}$/.test(s)) return `+${s}`;
  return s;
}

export const validEmail = (v) => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(v ?? '').trim());

/** Trims and limits free text; empty becomes null. */
export function clean(text, max) {
  const t = String(text ?? '').replace(/\s+\n/g, '\n').trim();
  if (!t) return null;
  return t.length > max ? t.slice(0, max) : t;
}

/** Search words: lower-case, no accents. */
export function norm(s) {
  return String(s ?? '').toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '');
}

/** Products shown in the shop: search, category and sort, on the page (no composite indexes). */
export function filterProducts(list, { q = '', category = 'ALL', sort = 'NEWEST' } = {}) {
  const words = norm(q).split(/\s+/).filter(Boolean);
  let out = list.filter((p) => isBuyable(p)
    && (category === 'ALL' || p.category === category)
    && words.every((w) => norm(`${p.name} ${p.farmName} ${p.farmerName} ${p.description ?? ''} ${p.farmMunicipality ?? ''}`).includes(w)));
  const by = {
    NEWEST: (a, b) => (toDate(b.createdAt)?.getTime() ?? 0) - (toDate(a.createdAt)?.getTime() ?? 0),
    PRICE_LOW: (a, b) => a.priceCentavos - b.priceCentavos,
    PRICE_HIGH: (a, b) => b.priceCentavos - a.priceCentavos,
    NAME: (a, b) => String(a.name).localeCompare(String(b.name)),
  }[sort] ?? (() => 0);
  out = [...out].sort((a, b) => by(a, b) || String(a.id).localeCompare(String(b.id)));
  return out;
}

/** Farmers behind the products on sale, for "Meet our farmers". */
export function farmersFrom(products) {
  const m = new Map();
  for (const p of products) {
    if (!p.farmerId || p.status !== 'ACTIVE') continue;
    const f = m.get(p.farmerId) ?? { id: p.farmerId, name: p.farmerName, farm: p.farmName, town: p.farmMunicipality,
      province: p.farmProvince, categories: new Set(), products: 0 };
    f.categories.add(p.category);
    f.products += 1;
    m.set(p.farmerId, f);
  }
  return [...m.values()].sort((a, b) => b.products - a.products || String(a.farm).localeCompare(String(b.farm)));
}

/**
 * A farmer's public profile from the active products (farmer accounts are private): their name,
 * farm, town, what they grow, and every product they list, in stock first, each group A to Z.
 * Null when they have nothing listed. Same as the app's FarmerProfile.
 */
export function farmerProfile(products, farmerId) {
  if (!farmerId) return null;
  const mine = products.filter((p) => p.farmerId === farmerId && p.status === 'ACTIVE');
  if (!mine.length) return null;
  mine.sort((a, b) => Number(isBuyable(b)) - Number(isBuyable(a))
    || String(a.name).localeCompare(String(b.name)) || String(a.id).localeCompare(String(b.id)));
  const first = (k) => mine.map((p) => String(p[k] ?? '').trim()).find(Boolean) || null;
  const withTown = mine.find((p) => p.farmMunicipality || p.farmProvince) ?? {};
  const name = first('farmerName');
  const farm = first('farmName');
  return {
    id: farmerId,
    name: name ?? farm ?? '',
    farm: farm && farm !== (name ?? farm) ? farm : null,
    town: [withTown.farmMunicipality, withTown.farmProvince].filter(Boolean).join(', '),
    categories: [...new Set(mine.map((p) => p.category).filter(Boolean))],
    onSale: mine.filter(isBuyable).length,
    products: mine,
  };
}

/** Where an order is, for the four-step progress track: 0 placed, 1 accepted, 2 on the way/ready, 3 done. */
export function trackStep(o) {
  switch (o.status) {
    case 'PENDING': return 0;
    case 'ACCEPTED': return 1;
    case 'OUT_FOR_DELIVERY': case 'READY_FOR_PICKUP': return 2;
    case 'COMPLETED': return 3;
    default: return -1;
  }
}

export const canBuyerCancel = (o) => o.status === 'PENDING' || o.status === 'ACCEPTED';

/** Initials for an avatar: "Maria dela Cruz" -> "MD". */
export function initials(name) {
  const parts = String(name ?? '').trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return '?';
  return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
}
