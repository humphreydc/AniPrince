// Products: everything listed for sale (spec section 5).
import { collection, doc, getDoc, getDocs, query, where } from 'firebase/firestore';
import { h, clear, pageHead, field, select, dataTable, openModal, run, toast, errorText, badge, compressImage, download } from '../ui/dom.js';
import { store, on, farmers, ratingOf } from '../store.js';
import { stars, reviewDetail } from './reviews.js';
import {
  CATEGORIES, UNITS, categoryLabel, unitLabel, peso, units, qtyText, toCentavos, toHundredths, centavosToInput,
  dateTime, manilaDate, daysBetween, toCsv,
} from '../domain/core.js';

export function render(root, ctx, params) {
  const filters = { status: 'ACTIVE', category: '', farmer: '', stock: '' };
  const table = dataTable({
    search: { placeholder: 'Search product or farm', text: (p) => `${p.name} ${p.farmName} ${p.farmerName}` },
    empty: 'No products. Receive stock to create one.',
    onRow: (p) => openProduct(ctx, p.id),
    sort: { key: 'name', dir: 1 },
    columns: [
      { key: 'photo', label: '', render: (p) => (p.photoUrls?.[0] ? h('img', { class: 'thumb', src: p.photoUrls[0], alt: '' }) : h('span', { class: 'thumb' })) },
      { key: 'name', label: 'Product', sort: (p) => p.name.toLowerCase(), render: (p) => [h('b', p.name), h('span', { class: 'sub' }, `${categoryLabel(p.category)} · ${p.packContents ?? ''} per ${unitLabel(p.unit)}`)] },
      { key: 'farm', label: 'Farm', sort: (p) => p.farmName, render: (p) => [p.farmName, h('span', { class: 'sub' }, p.farmerName)] },
      { key: 'price', label: 'Price', num: true, sort: (p) => p.priceCentavos, render: (p) => [peso(p.priceCentavos), p.bulkPriceCentavos ? h('span', { class: 'sub' }, `${peso(p.bulkPriceCentavos)} from ${units(p.bulkMinHundredths)}`) : null] },
      { key: 'avail', label: 'Available', num: true, sort: (p) => p.availableHundredths, render: (p) => stockCell(p) },
      { key: 'res', label: 'Reserved', num: true, sort: (p) => p.reservedHundredths, render: (p) => units(p.reservedHundredths) },
      { key: 'sellby', label: 'Sell by', sort: (p) => p.sellByDate ?? '9999', render: (p) => sellByCell(p) },
      { key: 'rating', label: 'Rating', sort: (p) => ratingOf(p.id).avg, render: (p) => { const r = ratingOf(p.id); return r.count ? [stars(r.avg, 13), h('span', { class: 'sub' }, `${r.avg.toFixed(1)} · ${r.count} review${r.count === 1 ? '' : 's'}`)] : h('span', { class: 'muted small' }, 'No reviews'); } },
      { key: 'status', label: 'Status', render: (p) => (p.status === 'ACTIVE' ? badge('Active', 'b-green') : badge('Archived')) },
    ],
  });
  const filterBar = h('div', { class: 'filters' });
  const card = h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('div', { class: 'row grow' }, table.searchBox, filterBar)), table.el);
  root.append(pageHead('Products', 'Each product is one farmer\'s item in one pack size. Click a row to edit, change the price, adjust stock or add a photo.',
    h('a', { class: 'btn', href: '#/receiving' }, 'Receive stock'),
    h('button', { class: 'secondary', onclick: () => exportCsv() }, 'Export CSV')), card);

  function drawFilters() {
    clear(filterBar,
      select([{ value: 'ACTIVE', label: 'Active' }, { value: 'ARCHIVED', label: 'Archived' }, { value: '', label: 'All statuses' }], filters.status, { onchange: (e) => { filters.status = e.target.value; refresh(); } }),
      select([{ value: '', label: 'All categories' }, ...CATEGORIES.map((c) => ({ value: c.id, label: c.label }))], filters.category, { onchange: (e) => { filters.category = e.target.value; refresh(); } }),
      select([{ value: '', label: 'All farmers' }, ...farmers().map((f) => ({ value: f.id, label: f.fullName }))], filters.farmer, { onchange: (e) => { filters.farmer = e.target.value; refresh(); } }),
      select([{ value: '', label: 'Any stock' }, { value: 'low', label: 'Low stock' }, { value: 'out', label: 'Sold out' }], filters.stock, { onchange: (e) => { filters.stock = e.target.value; refresh(); } }));
  }

  function list() {
    const low = store.settings.lowStockUnits ?? 5;
    return store.products.filter((p) => (!filters.status || p.status === filters.status)
      && (!filters.category || p.category === filters.category)
      && (!filters.farmer || p.farmerId === filters.farmer)
      && (filters.stock !== 'low' || (p.availableHundredths > 0 && units(p.availableHundredths) <= low))
      && (filters.stock !== 'out' || p.availableHundredths === 0));
  }

  function refresh() { table.update(list()); table.reset(); }

  function exportCsv() {
    download(`aniprince-products-${manilaDate()}.csv`, toCsv(table.rows(), [
      { label: 'Product', value: (p) => p.name }, { label: 'Category', value: (p) => categoryLabel(p.category) },
      { label: 'Farm', value: (p) => p.farmName }, { label: 'Unit', value: (p) => unitLabel(p.unit) },
      { label: 'Pack contents', value: (p) => p.packContents }, { label: 'Price', value: (p) => (p.priceCentavos / 100).toFixed(2) },
      { label: 'Bulk price', value: (p) => (p.bulkPriceCentavos ? (p.bulkPriceCentavos / 100).toFixed(2) : '') },
      { label: 'Bulk min', value: (p) => (p.bulkMinHundredths ? units(p.bulkMinHundredths) : '') },
      { label: 'Available', value: (p) => units(p.availableHundredths) }, { label: 'Reserved', value: (p) => units(p.reservedHundredths) },
      { label: 'Sell by', value: (p) => p.sellByDate ?? '' }, { label: 'Status', value: (p) => p.status },
    ]));
  }

  drawFilters();
  table.update(list());
  const offs = [on('products', () => table.update(list())), on('users', drawFilters)];
  if (params[0]) openProduct(ctx, params[0]);
  return () => offs.forEach((o) => o());
}

function stockCell(p) {
  const low = store.settings.lowStockUnits ?? 5;
  const n = units(p.availableHundredths);
  return [String(n), n === 0 ? h('span', { class: 'sub flag' }, 'Sold out') : n <= low ? h('span', { class: 'sub flag warn' }, 'Low') : null];
}

export function sellByCell(p) {
  if (!p.sellByDate) return '—';
  const d = daysBetween(manilaDate(), p.sellByDate);
  const near = store.settings.nearSellByDays ?? 2;
  return [p.sellByDate, d < 0 ? h('span', { class: 'sub flag' }, `${-d} day(s) past`) : d <= near ? h('span', { class: 'sub flag warn' }, d === 0 ? 'Today' : `In ${d} day(s)`) : null];
}

/** The listing dialog: details, price, stock, photo and history. */
export function openProduct(ctx, productId, startTab = 'details') {
  const body = h('div', { class: 'stack' });
  const tabs = h('div', { class: 'tabs' });
  let tab = startTab;
  const m = openModal({ title: 'Product', wide: true, body: [tabs, body] });
  const off = on('products', () => { if (!body.contains(document.activeElement)) draw(); });
  const origClose = m.close;
  m.close = () => { off(); origClose(); };

  function draw() {
    const p = store.products.find((x) => x.id === productId);
    if (!p) { clear(body, h('p', { class: 'empty' }, 'This product was not found.')); return; }
    m.modal.querySelector('h2').textContent = `${p.name} — ${p.farmName}`;
    clear(tabs, [['details', 'Details'], ['price', 'Price'], ['stock', 'Stock'], ['photo', 'Photo'], ['reviews', 'Reviews'], ['log', 'History']].map(([id, label]) =>
      h('button', { type: 'button', class: tab === id ? 'active' : '', onclick: () => { tab = id; draw(); } }, label)));
    const panel = { details, price, stock, photo, reviews, log }[tab](ctx, p, draw);
    clear(body, panel);
  }
  draw();
  return m;
}

/** What buyers said about this listing. */
function reviews(ctx, p, redraw) {
  const list = store.reviews.filter((r) => r.productId === p.id)
    .sort((a, b) => (b.updatedAt?.seconds ?? 0) - (a.updatedAt?.seconds ?? 0));
  const { avg, count } = ratingOf(p.id);
  if (!count) return h('p', { class: 'empty' }, 'No reviews yet. Customers can rate it after their order is completed.');
  const t = dataTable({ rows: list, pageSize: 10, empty: '', onRow: (r) => reviewDetail(ctx, r, redraw), columns: [
    { key: 'w', label: 'When', render: (r) => dateTime(r.updatedAt) },
    { key: 'r', label: 'Rating', render: (r) => stars(r.rating) },
    { key: 'c', label: 'Comment', render: (r) => r.comment ?? '' },
    { key: 'b', label: 'Customer', render: (r) => r.buyerName ?? '' },
  ] });
  return h('div', { class: 'stack' }, h('div', { class: 'row', style: 'gap:10px;align-items:center' },
    h('span', { style: 'font-size:26px;font-weight:700' }, avg.toFixed(1)), stars(avg, 18), h('span', { class: 'muted' }, `${count} review${count === 1 ? '' : 's'}`)), t.el);
}

function details(ctx, p) {
  const name = h('input', { value: p.name, maxlength: 80 });
  const category = select(CATEGORIES.map((c) => ({ value: c.id, label: c.label })), p.category);
  const unit = select([...UNITS, ...(p.unit === 'KILOGRAM' ? [{ id: 'KILOGRAM', label: 'kg (old product)' }] : [])].map((u) => ({ value: u.id, label: u.label })), p.unit);
  const pack = h('input', { value: p.packContents ?? '', maxlength: 60 });
  const weight = h('input', { type: 'number', min: 1, value: p.packWeightGrams ?? '' });
  const market = h('input', { inputmode: 'decimal', value: centavosToInput(p.marketPricePerKgCentavos) });
  const sellBy = h('input', { type: 'date', value: p.sellByDate ?? '' });
  const desc = h('textarea', { maxlength: 1000 }, p.description ?? '');
  const status = select([{ value: 'ACTIVE', label: 'Active (customers can see it)' }, { value: 'ARCHIVED', label: 'Archived (hidden from customers)' }], p.status);
  const save = h('button', { type: 'button' }, 'Save details');
  save.addEventListener('click', async () => {
    let f;
    try {
      f = { name: name.value, category: category.value, unit: unit.value, packContents: pack.value,
        packWeightGrams: weight.value ? Math.round(Number(weight.value)) : null,
        marketPricePerKgCentavos: market.value.trim() ? toCentavos(market.value, 'Market price') : null,
        sellByDate: sellBy.value || null, description: desc.value, status: status.value };
    } catch (e) { toast(errorText(e), 'error'); return; }
    await run(save, () => ctx.api.editListing(p.id, f), 'Product saved.').catch(() => {});
  });
  return h('div', { class: 'stack' },
    h('dl', { class: 'kv' }, h('dt', 'Farmer'), h('dd', `${p.farmerName} — ${p.farmName}`),
      h('dt', 'In stock'), h('dd', `${qtyText(p.availableHundredths, p.unit)} available, ${units(p.reservedHundredths)} reserved by open orders`)),
    h('div', { class: 'form-grid' },
      field('Product name', name), field('Category', category), field('Sold by (unit)', unit), field('Pack contents', pack),
      field('Pack weight (grams)', weight), field('Market price per kg (₱)', market, 'Shown to customers as savings'),
      field('Sell-by date', sellBy), field('Status', status), h('div', { class: 'full' }, field('Description', desc))),
    h('div', { class: 'form-actions' }, save));
}

function price(ctx, p) {
  const priceIn = h('input', { inputmode: 'decimal', value: centavosToInput(p.priceCentavos) });
  const bulk = h('input', { inputmode: 'decimal', value: centavosToInput(p.bulkPriceCentavos), placeholder: 'none' });
  const bulkMin = h('input', { type: 'number', min: 2, value: p.bulkMinHundredths ? units(p.bulkMinHundredths) : '', placeholder: 'none' });
  const reason = select([{ value: 'SET', label: 'Price change' }, { value: 'MARKDOWN', label: 'Markdown before sell-by' }], 'SET');
  const agreed = h('input', { type: 'checkbox' });
  const agreedName = h('input', { value: p.farmerName ?? '', maxlength: 100 });
  const save = h('button', { type: 'button', disabled: true }, 'Save price');
  const sync = () => { save.disabled = !(agreed.checked && agreedName.value.trim()); };
  agreed.addEventListener('change', sync);
  agreedName.addEventListener('input', sync);
  save.addEventListener('click', async () => {
    let input;
    try {
      input = { priceCentavos: toCentavos(priceIn.value, 'Price'),
        bulkPriceCentavos: bulk.value.trim() ? toCentavos(bulk.value, 'Bulk price') : null,
        bulkMinHundredths: bulkMin.value.trim() ? toHundredths(bulkMin.value, 'Bulk minimum') : null,
        reason: reason.value, farmerAgreedName: agreedName.value };
    } catch (e) { toast(errorText(e), 'error'); return; }
    await run(save, () => ctx.api.changePrice(p.id, input), 'Price saved. New orders use it; placed orders keep their price.').catch(() => {});
  });
  return h('div', { class: 'stack' },
    h('p', { class: 'muted' }, 'Orders already placed keep the price they were placed at. Every change records the old and new price, who changed it, and the farmer\'s agreement.'),
    h('div', { class: 'form-grid' }, field('Price per unit (₱)', priceIn), field('Reason', reason),
      field('Bulk price per unit (₱)', bulk, 'Leave both bulk fields empty for no bulk price'), field('Bulk minimum (units)', bulkMin)),
    h('div', { class: 'banner warn' }, h('label', { class: 'check' }, agreed, h('span', h('b', 'Farmer agreed'), ' to this price.')),
      h('div', { style: 'min-width:220px' }, field('Farmer\'s name', agreedName))),
    h('div', { class: 'form-actions' }, save));
}

function stock(ctx, p) {
  const type = select([{ value: 'ADJUST', label: 'Adjust (counting error, damage)' }, { value: 'RETURNED', label: 'Returned to the farmer' }, { value: 'SPOILED', label: 'Spoiled (discarded with the farmer\'s permission)' }], 'ADJUST');
  const dir = select([{ value: '-1', label: 'Remove' }, { value: '1', label: 'Add' }], '-1');
  const qty = h('input', { type: 'number', min: 1, step: 1 });
  const reason = h('input', { maxlength: 200, placeholder: 'What happened' });
  type.addEventListener('change', () => { dir.disabled = type.value !== 'ADJUST'; if (dir.disabled) dir.value = '-1'; });
  const save = h('button', { type: 'button' }, 'Save stock change');
  save.addEventListener('click', async () => {
    let delta;
    try { delta = toHundredths(qty.value, 'Quantity') * Number(dir.value); } catch (e) { toast(errorText(e), 'error'); return; }
    await run(save, () => ctx.api.changeStock(p.id, { type: type.value, deltaHundredths: delta, reason: reason.value }), 'Stock updated.').catch(() => {});
  });
  return h('div', { class: 'stack' },
    h('div', { class: 'tiles' },
      h('div', { class: 'tile' }, h('span', { class: 'label' }, 'Available'), h('span', { class: 'value' }, units(p.availableHundredths)), h('span', { class: 'sub' }, 'Can be ordered')),
      h('div', { class: 'tile warn' }, h('span', { class: 'label' }, 'Reserved'), h('span', { class: 'value' }, units(p.reservedHundredths)), h('span', { class: 'sub' }, 'Held for pending orders'))),
    h('p', { class: 'muted' }, 'Stock held by open orders is never removed here; complete or cancel those orders first. Every change is logged with your name.'),
    h('div', { class: 'form-grid' }, field('What happened', type), field('Add or remove', dir), field('Quantity (units)', qty), field('Reason', reason)),
    h('div', { class: 'form-actions' }, save));
}

function photo(ctx, p) {
  const img = h('img', { class: 'photo-preview', alt: '' });
  const status = h('p', { class: 'muted small' }, 'Loading photo…');
  getDoc(doc(ctx.db, 'productPhotos', p.id)).then((s) => {
    if (s.exists() && s.data().dataUrl) { img.src = s.data().dataUrl; status.textContent = `${Math.round(s.data().dataUrl.length / 1024)} KB stored`; } else { status.textContent = 'No photo yet.'; }
  }).catch((e) => { status.textContent = errorText(e); });
  const input = h('input', { type: 'file', accept: 'image/*' });
  const save = h('button', { type: 'button' }, 'Upload photo');
  const remove = h('button', { type: 'button', class: 'danger' }, 'Remove photo');
  save.addEventListener('click', async () => {
    const file = input.files?.[0];
    if (!file) { toast('Choose a photo first.', 'error'); return; }
    await run(save, async () => {
      const full = await compressImage(file, { maxSide: 900, maxChars: 270000 });
      const thumb = await compressImage(file, { maxSide: 160, maxChars: 14000 });
      await ctx.api.savePhoto(p.id, full, thumb);
      img.src = full;
      status.textContent = `${Math.round(full.length / 1024)} KB stored`;
    }, 'Photo saved. Customers see it in the app.').catch(() => {});
  });
  remove.addEventListener('click', () => run(remove, async () => { await ctx.api.savePhoto(p.id, null, null); img.removeAttribute('src'); status.textContent = 'No photo yet.'; }, 'Photo removed.').catch(() => {}));
  return h('div', { class: 'grid grid-2' }, h('div', img, status),
    h('div', { class: 'stack' }, h('p', { class: 'muted' }, 'The photo is compressed in your browser (about 100 to 200 KB) and stored in the database, because file storage needs a paid plan.'),
      field('Photo', input), h('div', { class: 'row' }, save, remove)));
}

function log(ctx, p) {
  const box = h('div', { class: 'stack' }, h('p', { class: 'muted' }, 'Loading…'));
  Promise.all([
    getDocs(query(collection(ctx.db, 'stockMovements'), where('productId', '==', p.id))),
    getDocs(query(collection(ctx.db, 'priceChanges'), where('productId', '==', p.id))),
  ]).then(([mv, pc]) => {
    const moves = mv.docs.map((d) => d.data()).sort((a, b) => (b.at?.seconds ?? 0) - (a.at?.seconds ?? 0));
    const prices = pc.docs.map((d) => d.data()).sort((a, b) => (b.at?.seconds ?? 0) - (a.at?.seconds ?? 0));
    const typeText = { INTAKE: 'Received', RESERVE: 'Reserved', RELEASE: 'Released', SALE: 'Sold', RETURN_TO_STOCK: 'Back on sale', RETURNED: 'Returned to farmer', SPOILED: 'Spoiled', ADJUST: 'Adjusted' };
    const mt = dataTable({ rows: moves, pageSize: 10, empty: 'No stock movements.', columns: [
      { key: 'at', label: 'When', render: (m) => dateTime(m.at) },
      { key: 'type', label: 'Movement', render: (m) => [typeText[m.type] ?? m.type, m.orderNo ? h('span', { class: 'sub' }, m.orderNo) : null] },
      { key: 'q', label: 'Qty', num: true, render: (m) => `${m.direction === 'IN' || ['INTAKE', 'RELEASE', 'RETURN_TO_STOCK'].includes(m.type) ? '+' : '−'}${units(m.quantityHundredths)}` },
      { key: 'after', label: 'Available after', num: true, render: (m) => (m.availableAfterHundredths != null ? units(m.availableAfterHundredths) : '') },
      { key: 'why', label: 'Reason', render: (m) => m.reason ?? '' },
      { key: 'by', label: 'By', render: (m) => m.byName ?? '' },
    ] });
    const pt = dataTable({ rows: prices, pageSize: 10, empty: 'No price changes.', columns: [
      { key: 'at', label: 'When', render: (c) => dateTime(c.at) },
      { key: 'p', label: 'Price', render: (c) => `${c.oldPrice != null ? peso(c.oldPrice) : '—'} → ${peso(c.newPrice)}` },
      { key: 'b', label: 'Bulk', render: (c) => `${c.oldBulk != null ? peso(c.oldBulk) : '—'} → ${c.newBulk != null ? peso(c.newBulk) : '—'}` },
      { key: 'r', label: 'Reason', render: (c) => (c.reason === 'MARKDOWN' ? badge('Markdown', 'b-gold') : 'Set') },
      { key: 'f', label: 'Farmer agreed', render: (c) => c.farmerAgreedName },
      { key: 'by', label: 'Changed by', render: (c) => c.changedByName },
    ] });
    clear(box, h('h3', 'Stock log'), h('div', { class: 'card' }, mt.el), h('h3', 'Price history'), h('div', { class: 'card' }, pt.el));
  }).catch((e) => clear(box, h('p', { class: 'banner error' }, errorText(e))));
  return box;
}
