// Reviews: what buyers said about each product (1 to 5 stars and a comment, after a completed order).
// Staff can read every review and remove one that breaks the rules; the farmer's listing shows the average.
import { h, pageHead, dataTable, select, openModal, confirmDialog, badge, clear, errorText } from '../ui/dom.js';
import { store, on } from '../store.js';
import { dateTime, toDate } from '../domain/core.js';

/** "★★★★☆" in gold, with the number for screen readers. */
export function stars(n, size = 15) {
  const full = Math.round(n ?? 0);
  return h('span', { class: 'stars', style: `font-size:${size}px`, title: `${(n ?? 0).toFixed(1)} of 5`, 'aria-label': `${(n ?? 0).toFixed(1)} of 5 stars` },
    '★'.repeat(full), h('span', { class: 'stars-off' }, '★'.repeat(5 - full)));
}

const product = (r) => store.products.find((p) => p.id === r.productId);

export function render(root, ctx) {
  const filters = { rating: '', product: '' };
  const table = dataTable({
    search: { placeholder: 'Product, farm, customer or comment', text: (r) => `${product(r)?.name ?? ''} ${product(r)?.farmName ?? ''} ${r.buyerName ?? ''} ${r.comment ?? ''}` },
    empty: 'No reviews yet. Customers can rate a product after their order is completed.',
    onRow: (r) => reviewDetail(ctx, r),
    sort: { key: 'when', dir: -1 },
    columns: [
      { key: 'when', label: 'When', sort: (r) => toDate(r.updatedAt)?.getTime() ?? 0, render: (r) => dateTime(r.updatedAt) },
      { key: 'p', label: 'Product', sort: (r) => product(r)?.name ?? '', render: (r) => [h('b', product(r)?.name ?? 'Removed product'), h('span', { class: 'sub' }, product(r)?.farmName ?? '')] },
      { key: 'r', label: 'Rating', sort: (r) => r.rating ?? 0, render: (r) => stars(r.rating) },
      { key: 'c', label: 'Comment', render: (r) => (r.comment ? h('span', { class: 'clamp' }, r.comment) : h('span', { class: 'muted' }, 'No comment')) },
      { key: 'b', label: 'Customer', render: (r) => r.buyerName ?? '' },
    ],
  });
  const summary = h('div', { class: 'row', style: 'gap:24px;flex-wrap:wrap' });
  const filterBar = h('div', { class: 'filters' });
  root.append(pageHead('Reviews', 'What customers say about each product after a completed order. Click a review to read it in full or remove it.'),
    h('div', { class: 'card card-pad', style: 'margin-bottom:18px' }, summary),
    h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('div', { class: 'row grow' }, table.searchBox, filterBar)), table.el));

  function draw() {
    if (store.errors.reviews) {
      clear(summary, h('p', { class: 'banner error' }, `Reviews could not be loaded: ${errorText(store.errors.reviews)} Deploy the latest Firestore rules (firebase deploy --only firestore:rules).`));
      table.update([]);
      return;
    }
    const all = store.reviews;
    const avg = all.length ? all.reduce((s, r) => s + (r.rating ?? 0), 0) / all.length : 0;
    const per = [5, 4, 3, 2, 1].map((n) => [n, all.filter((r) => r.rating === n).length]);
    clear(summary,
      h('div', h('div', { class: 'muted small' }, 'Average rating'), h('div', { class: 'row', style: 'gap:10px;align-items:center' },
        h('span', { style: 'font-size:30px;font-weight:700' }, all.length ? avg.toFixed(1) : '—'), stars(avg, 18))),
      h('div', h('div', { class: 'muted small' }, 'Reviews'), h('div', { style: 'font-size:30px;font-weight:700' }, String(all.length))),
      h('div', { class: 'stack', style: 'gap:2px;min-width:220px' }, per.map(([n, c]) => h('div', { class: 'row small', style: 'gap:8px' },
        h('span', { style: 'width:18px' }, `${n}★`),
        h('span', { class: 'rbar' }, h('span', { style: `width:${all.length ? (c * 100) / all.length : 0}%` })),
        h('span', { class: 'muted' }, String(c))))));
    const products = [...new Set(all.map((r) => r.productId))].map((id) => store.products.find((p) => p.id === id)).filter(Boolean)
      .sort((a, b) => a.name.localeCompare(b.name));
    clear(filterBar,
      select([{ value: '', label: 'All ratings' }, ...[5, 4, 3, 2, 1].map((n) => ({ value: String(n), label: `${n} star${n === 1 ? '' : 's'}` })), { value: 'low', label: '1–2 stars (needs a look)' }],
        filters.rating, { onchange: (e) => { filters.rating = e.target.value; refresh(); } }),
      select([{ value: '', label: 'All products' }, ...products.map((p) => ({ value: p.id, label: `${p.name} · ${p.farmName}` }))],
        filters.product, { onchange: (e) => { filters.product = e.target.value; refresh(); } }));
    table.update(list());
  }
  function list() {
    return store.reviews.filter((r) => (!filters.product || r.productId === filters.product)
      && (!filters.rating || (filters.rating === 'low' ? r.rating <= 2 : r.rating === Number(filters.rating))));
  }
  function refresh() { table.update(list()); table.reset(); }
  draw();
  const offs = [on('reviews', draw), on('products', draw)];
  return () => offs.forEach((o) => o());
}

export function reviewDetail(ctx, r, after) {
  const p = product(r);
  const m = openModal({
    title: `${p?.name ?? 'Product'} review`, subtitle: `${r.buyerName ?? 'Customer'} · ${dateTime(r.updatedAt)}`,
    body: [h('div', { class: 'row', style: 'gap:10px;align-items:center' }, stars(r.rating, 22), badge(`${r.rating} of 5`, r.rating <= 2 ? 'b-red' : 'b-green')),
      h('p', { style: 'white-space:pre-wrap;margin-top:12px' }, r.comment || 'No comment.'),
      h('p', { class: 'muted small' }, `${p?.farmName ?? ''}${r.orderId ? ` · from order ${store.orders.find((o) => o.id === r.orderId)?.orderNo ?? r.orderId}` : ''}`)],
    actions: [{ label: 'Remove review', class: 'danger', closes: false, onClick: () => {
      confirmDialog({ title: 'Remove this review?', danger: true, confirm: 'Remove',
        message: 'Use this for spam, rude words or a review of the wrong product. The customer can write a new one. What it said is kept in the audit log.',
        onConfirm: async () => { await ctx.api.deleteReview(r.productId, r.id); m.close(); after?.(); }, success: 'Review removed.' });
      return false;
    } }, { label: 'Close', class: 'secondary' }],
  });
}
