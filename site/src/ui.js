// Shared pieces of the pages: product cards and tiles, status pills, stars, quantity steppers.
import { h, icon } from './dom.js';
import { t } from './i18n.js';
import { peso, badgeFor, isBuyable, isLowStock, units, initials } from './format.js';
import { productPhoto, farmerPhoto } from './api/shop.js';

export const CAT_ICON = { VEGETABLES: 'cat_vegetables', FRUITS: 'cat_fruits', GRAINS: 'cat_grains', ROOT_CROPS: 'cat_root_crops' };
export const catIcon = (c) => icon(CAT_ICON[c] ?? 'cat_basket');
export const catLabel = (c) => (c ? t(`cat_${c}`) : '');

/** "pack", "packs", "kg"... in the shown language. */
export function unitLabel(unit, n = 1) {
  if (!unit) return '';
  return t(n === 1 ? `unit_${unit}` : `units_${unit}`);
}

export const qtyText = (hundredths, unit) => `${units(hundredths).toLocaleString('en-PH')} ${unitLabel(unit, units(hundredths))}`;

/**
 * The product's picture: its small thumbnail (photoUrls[0]) right away, the full photo when asked,
 * otherwise the category icon on its coloured tile, like the app.
 */
export function productImage(p, { full = false, cls = '' } = {}) {
  const tile = h('div', { class: `${cls} cat-${p.category ?? 'VEGETABLES'}` });
  const thumb = Array.isArray(p.photoUrls) ? p.photoUrls[0] : null;
  if (thumb) tile.append(h('img', { src: thumb, alt: p.name ?? '', loading: 'lazy', decoding: 'async' }));
  else tile.append(catIcon(p.category));
  if (full && p.hasPhoto) {
    productPhoto(p.id).then((url) => {
      if (url) tile.replaceChildren(h('img', { src: url, alt: p.name ?? '' }));
    });
  }
  return tile;
}

export function badgeText(b) {
  if (!b) return null;
  switch (b.kind) {
    case 'soldOut': return t('badgeSoldOut');
    case 'today': return t('badgeToday');
    case 'yesterday': return t('badgeYesterday');
    case 'days': return t('badgeDays', b.n);
    case 'savings': return t('badgeSavings', b.n);
    default: return null;
  }
}

export function productCard(p) {
  const b = badgeFor(p);
  const sold = !isBuyable(p);
  const low = isLowStock(p);
  const where = [p.farmName, p.farmMunicipality].filter(Boolean).join(', ');
  const img = productImage(p, { cls: 'pimg' });
  if (b) img.append(h('span', { class: `pbadge ${b.kind === 'soldOut' ? 'sold' : b.kind === 'savings' ? 'gold' : ''}` }, badgeText(b)));
  return h('a', { class: `pcard${sold ? ' sold' : ''}`, href: `#/product/${encodeURIComponent(p.id)}` },
    img,
    h('div', { class: 'pbody' },
      h('b', p.name),
      h('span', { class: 'pfarm' }, where),
      h('div', { class: 'pprice' }, h('span', { class: 'amount' }, peso(p.priceCentavos)), h('span', `/ ${unitLabel(p.unit)}`)),
      h('span', { class: `pstock${low ? ' low' : ''}` }, sold ? t('stockOut') : t(low ? 'stockOnly' : 'stockLeft', qtyText(p.availableHundredths, p.unit)))));
}

export function skeletons(n = 8) {
  return Array.from({ length: n }, () => h('div', { class: 'skeleton', 'aria-hidden': 'true' }));
}

export function stars(rating, cls = '') {
  const r = Math.round(rating);
  return h('span', { class: `stars ${cls}`, role: 'img', 'aria-label': t('starsLabel', Number(rating).toFixed(1)) },
    [1, 2, 3, 4, 5].map((i) => icon(i <= r ? 'star' : 'star_outline')));
}

const PILL = {
  PENDING: 'pending', ACCEPTED: 'active', OUT_FOR_DELIVERY: 'active', READY_FOR_PICKUP: 'active',
  COMPLETED: 'done', REJECTED: 'bad', CANCELLED: 'bad',
};
export function statusPill(o) {
  let label = t(`status_${o.status}`);
  if (o.status === 'OUT_FOR_DELIVERY' && (o.deliveryAttempt ?? 1) > 1) label = t('statusAttempt', o.deliveryAttempt);
  return h('span', { class: `pill ${PILL[o.status] ?? 'neutral'}` }, label);
}

export function payPill(o) {
  const cls = { PAID: 'done', UNPAID: 'pending', REFUND_PENDING: 'pending', REFUNDED: 'neutral' }[o.paymentStatus] ?? 'neutral';
  return h('span', { class: `pill ${cls}` }, t(`pay_${o.paymentStatus}`));
}

/**
 * A − n + stepper. onChange(n) is called with the new whole number (already clamped to min..max).
 * Returns { el, get(), set(n) }.
 */
export function stepper(value, { min = 1, max = 9999, small = false, label, onChange } = {}) {
  const input = h('input', { type: 'number', inputmode: 'numeric', min, max, value, 'aria-label': label ?? t('quantity') });
  const less = h('button', { type: 'button', 'aria-label': t('oneLess') }, icon('remove'));
  const more = h('button', { type: 'button', 'aria-label': t('oneMore') }, icon('add'));
  let n = value;
  const set = (v, fire = true) => {
    const c = Math.max(min, Math.min(max, Math.round(Number(v) || min)));
    const changed = c !== n;
    n = c;
    input.value = String(c);
    less.disabled = c <= min;
    more.disabled = c >= max;
    if (changed && fire) onChange?.(c);
  };
  less.addEventListener('click', () => set(n - 1));
  more.addEventListener('click', () => set(n + 1));
  input.addEventListener('change', () => set(input.value));
  set(value, false);
  return { el: h('div', { class: `stepper${small ? ' sm' : ''}` }, less, input, more), get: () => n, set, setMax: (m) => { max = m; set(n, false); } };
}

/**
 * Farmer profile photos. Staff set them on the admin website (farmerPhotos/{uid}, also read by the
 * app). These five, chosen by the user before that existed, are bundled in public/img/farmers/<uid>.jpg
 * and show until staff upload one; a photo from the admin website always wins.
 */
const FARMER_PHOTOS = new Set([
  'kAmZCTSRz3NYUh3q93BIA0X1ns13', // prince
  'NjsPsfxqgac5y8sOmfo98kUXlrz1', // Raziel
  'KB12RqCRwnQ9jVHP2pTu6gd2vw52', // Louise
  '0b3GdrCpy9PdGpilrP7ArX9KM5v2', // Emman (Washee washee)
  'rTpuSFdDxRVaF8i43xmyLmNxJKt2', // Hezran (HERANTYFARM)
]);

/** A farmer's round avatar: their photo from the admin website, else a bundled one, else their initials. */
export function farmerAvatar(farmerId, name, cls = 'lg') {
  const photo = (src) => h('img', { class: `avatar ${cls} photo`, src, alt: name ?? '', loading: 'lazy', width: 96, height: 96 });
  const el = FARMER_PHOTOS.has(farmerId) ? photo(`img/farmers/${farmerId}.jpg`)
    : h('span', { class: `avatar ${cls} gold`, 'aria-hidden': 'true' }, initials(name));
  if (farmerId) {
    farmerPhoto(farmerId).then((url) => {
      if (!url) return;
      if (el.tagName === 'IMG') el.src = url;
      else el.replaceWith(photo(url));
    });
  }
  return el;
}

export function emptyState(ic, title, body, ...actions) {
  return h('div', { class: 'empty-state' }, h('div', { class: 'empty-ic' }, icon(ic)), h('h2', title),
    body ? h('p', { class: 'muted' }, body) : null, actions.length ? h('div', { class: 'row center' }, actions) : null);
}

export function pageHead(title, sub, crumbs) {
  return h('div', { class: 'page-head' },
    crumbs ? h('nav', { class: 'crumbs', 'aria-label': t('breadcrumb') }, crumbs) : null,
    h('h1', title), sub ? h('p', sub) : null);
}

export function setTitle(s) {
  document.title = s ? `${s} · AniPrince` : `AniPrince · ${t('tagline')}`;
}
