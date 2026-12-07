// Today's work queue (spec section 12).
import { h, clear, pageHead } from '../ui/dom.js';
import { store, on } from '../store.js';
import { ago, daysBetween, hoursLeft, manilaDate, peso, toDate, units, weekStartOf, ZONE_OFFSET_MS } from '../domain/core.js';

export function render(root, ctx) {
  const body = h('div', { class: 'stack' });
  root.append(pageHead(`Good ${greeting()}, ${ctx.me.name.split(' ')[0]}`, 'Today at the association. Everything here updates live.'), body);
  const draw = () => clear(body, ...content(ctx));
  const offs = ['orders', 'products', 'unpaidSales', 'settings', 'users'].map((k) => on(k, draw));
  draw();
  const timer = setInterval(draw, 60 * 1000);
  return () => { offs.forEach((o) => o()); clearInterval(timer); };
}

function greeting() {
  const hour = new Date(Date.now() + ZONE_OFFSET_MS).getUTCHours();
  return hour < 12 ? 'morning' : hour < 18 ? 'afternoon' : 'evening';
}

function tile({ label, value, sub, href, kind = '' }) {
  return h(href ? 'a' : 'div', { class: `tile ${kind}`, href }, h('span', { class: 'label' }, label), h('span', { class: 'value' }, value), sub ? h('span', { class: 'sub' }, sub) : null);
}

function content(ctx) {
  const s = store.settings;
  const today = manilaDate();
  const orders = store.orders;
  const pending = orders.filter((o) => o.status === 'PENDING');
  const oldest = pending.reduce((a, o) => (!a || toDate(o.placedAt) < toDate(a.placedAt) ? o : a), null);
  const verify = orders.filter((o) => o.paymentStatus === 'FOR_VERIFICATION');
  const pickups = orders.filter((o) => o.status === 'READY_FOR_PICKUP');
  const cashOut = orders.filter((o) => o.status === 'OUT_FOR_DELIVERY' && o.paymentMethod === 'CASH' && o.paymentStatus === 'UNPAID');
  const refunds = orders.filter((o) => o.paymentStatus === 'REFUND_PENDING');
  const active = store.products.filter((p) => p.status === 'ACTIVE');
  const nearSellBy = active.filter((p) => p.availableHundredths > 0 && p.sellByDate && daysBetween(today, p.sellByDate) <= (s.nearSellByDays ?? 2));
  const low = active.filter((p) => p.availableHundredths > 0 && units(p.availableHundredths) <= (s.lowStockUnits ?? 5));
  const thisWeek = weekStartOf(new Date());
  const dueFarmers = new Set(store.unpaidSales.filter((r) => r.weekStart < thisWeek).map((r) => r.farmerId));
  const todays = orders.filter((o) => o.status === 'COMPLETED' && o.completedAt && manilaDate(toDate(o.completedAt)) === today);
  const salesToday = todays.reduce((sum, o) => sum + o.subtotalCentavos, 0);

  const banners = [];
  if (!s.saved && store.ready.has('settings')) {
    banners.push(h('div', { class: 'banner warn' }, h('div', h('b', 'Settings have not been saved yet. '),
      'Buyers cannot check out until an admin saves the share rate, delivery and pickup details. ',
      ctx.me.role === 'ADMIN' ? h('a', { href: '#/settings' }, 'Open Settings') : 'Ask an admin to open Settings.')));
  }
  if (Object.keys(store.errors).length) {
    banners.push(h('div', { class: 'banner error' }, `Some live data could not load (${Object.keys(store.errors).join(', ')}). Check the connection and that firestore.rules is deployed.`));
  }
  if (!store.ready.has('orders')) banners.push(h('p', { class: 'muted' }, 'Loading…'));

  const pickupsLate = pickups.filter((o) => toDate(o.dispatchedAt) && Date.now() - toDate(o.dispatchedAt).getTime() > 24 * 3600 * 1000);
  const oldestLeft = oldest ? hoursLeft(oldest, s.pendingLimitHours ?? 24) : null;

  return [
    ...banners,
    h('div', { class: 'tiles' },
      tile({ label: 'Orders to accept', value: pending.length, href: '#/orders', kind: pending.length ? 'warn' : 'quiet',
        sub: oldest ? `Oldest ${ago(oldest.placedAt)}${oldestLeft != null && oldestLeft < 4 ? ` · ${Math.max(0, oldestLeft).toFixed(1)} h left` : ''}` : 'All caught up' }),
      verify.length ? tile({ label: 'Old GCash references to verify', value: verify.length, href: '#/payments', kind: 'warn' }) : null,
      tile({ label: 'Pickups ready, not collected', value: pickups.length, href: '#/orders', kind: pickupsLate.length ? 'alert' : (pickups.length ? '' : 'quiet'),
        sub: pickupsLate.length ? `${pickupsLate.length} waiting more than a day` : null }),
      tile({ label: 'Cash deliveries not handed in', value: cashOut.length, href: '#/payments', kind: cashOut.length ? 'warn' : 'quiet' }),
      tile({ label: 'Refunds pending', value: refunds.length, href: '#/payments', kind: refunds.length ? 'alert' : 'quiet' }),
      tile({ label: 'Stock near sell-by', value: nearSellBy.length, href: '#/unsold', kind: nearSellBy.length ? 'warn' : 'quiet', sub: `Within ${s.nearSellByDays ?? 2} days` }),
      tile({ label: 'Low stock', value: low.length, href: '#/products', kind: low.length ? 'warn' : 'quiet', sub: `${s.lowStockUnits ?? 5} units or fewer` }),
      tile({ label: 'Farmers with a payout due', value: dueFarmers.size, href: '#/payouts', kind: dueFarmers.size ? 'warn' : 'quiet', sub: 'From earlier weeks' }),
      tile({ label: 'Sales today', value: peso(salesToday), sub: `${todays.length} completed order${todays.length === 1 ? '' : 's'}`, href: '#/reports' })),
    h('div', { class: 'grid grid-2' },
      listCard('Waiting to be accepted', pending.slice(-8).reverse(), (o) => [h('b', o.orderNo), h('span', { class: 'sub' }, `${o.buyerName} · ${peso(o.totalCentavos)} · ${ago(o.placedAt)}`)], (o) => `#/order/${o.id}`, 'No orders waiting.'),
      listCard('Near sell-by date', nearSellBy.sort((a, b) => a.sellByDate.localeCompare(b.sellByDate)).slice(0, 8),
        (p) => [h('b', p.name), h('span', { class: 'sub' }, `${p.farmName} · ${units(p.availableHundredths)} left · sell by ${p.sellByDate}`)], () => '#/unsold', 'Nothing close to its sell-by date.')),
  ];
}

function listCard(title, items, line, href, empty) {
  return h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('h2', title)),
    items.length ? h('div', items.map((it) => h('a', { href: href(it), style: 'display:block;padding:10px 18px;border-bottom:1px solid var(--line-soft);text-decoration:none;color:inherit' }, ...line(it))))
      : h('p', { class: 'empty' }, empty));
}
