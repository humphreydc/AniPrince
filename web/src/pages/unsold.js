// Expiring stock: stock at or near its sell-by date (spec section 8).
import { collection, getDocs, query, where } from 'firebase/firestore';
import { h, clear, pageHead, dataTable, openModal, field, select, badge, errorText } from '../ui/dom.js';
import { store, on } from '../store.js';
import { daysBetween, manilaDate, peso, units, qtyText, toHundredths, dateTime, unitLabel } from '../domain/core.js';
import { openProduct, sellByCell } from './products.js';

export function render(root, ctx) {
  const table = dataTable({
    search: { placeholder: 'Search product or farm', text: (p) => `${p.name} ${p.farmName}` },
    empty: 'Nothing is near its sell-by date.',
    sort: { key: 'sellby', dir: 1 },
    columns: [
      { key: 'name', label: 'Product', render: (p) => [h('b', p.name), h('span', { class: 'sub' }, `${p.farmName} · ${p.farmerName}`)] },
      { key: 'sellby', label: 'Sell by', sort: (p) => p.sellByDate, render: (p) => sellByCell(p) },
      { key: 'avail', label: 'Stock left', num: true, render: (p) => [qtyText(p.availableHundredths, p.unit), p.reservedHundredths ? h('span', { class: 'sub' }, `${units(p.reservedHundredths)} held by orders`) : null] },
      { key: 'price', label: 'Price', num: true, render: (p) => peso(p.priceCentavos) },
      { key: 'act', label: '', render: (p) => h('div', { class: 'row' },
        daysBetween(manilaDate(), p.sellByDate) >= 0 ? h('button', { class: 'secondary small', onclick: () => openProduct(ctx, p.id, 'price') }, 'Mark down') : null,
        h('button', { class: 'small', onclick: () => unsoldDialog(ctx, p, 'RETURNED') }, 'Return to farmer'),
        h('button', { class: 'danger small', onclick: () => unsoldDialog(ctx, p, 'SPOILED') }, 'Mark spoiled')) },
    ],
  });
  const logBox = h('div', { class: 'card' });
  root.append(pageHead('Expiring stock', `Stock within ${store.settings.nearSellByDays ?? 2} days of its sell-by date. Mark it down with the farmer's agreement, or once it is due, contact the farmer and mark it Returned or Spoiled. The farmer is not paid for returned or spoiled goods.`),
    h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('h2', 'Near or past sell-by'), table.searchBox), table.el),
    h('div', { style: 'height:18px' }), logBox);

  const list = () => {
    const today = manilaDate();
    const near = store.settings.nearSellByDays ?? 2;
    return store.products.filter((p) => p.availableHundredths > 0 && p.sellByDate && daysBetween(today, p.sellByDate) <= near);
  };
  table.update(list());
  const off = on('products', () => { table.update(list()); loadLog(); });
  loadLog();

  async function loadLog() {
    try {
      const [r, s] = await Promise.all(['RETURNED', 'SPOILED'].map((t) => getDocs(query(collection(ctx.db, 'stockMovements'), where('type', '==', t)))));
      const rows = [...r.docs, ...s.docs].map((d) => d.data()).sort((a, b) => (b.at?.seconds ?? 0) - (a.at?.seconds ?? 0));
      const t = dataTable({ rows, pageSize: 10, empty: 'Nothing returned or spoiled yet.', columns: [
        { key: 'at', label: 'When', render: (m) => dateTime(m.at) },
        { key: 'p', label: 'Product', render: (m) => [m.productName, h('span', { class: 'sub' }, m.farmName ?? '')] },
        { key: 't', label: 'Outcome', render: (m) => (m.type === 'RETURNED' ? badge('Returned', 'b-blue') : badge('Spoiled', 'b-red')) },
        { key: 'q', label: 'Qty', num: true, render: (m) => `${units(m.quantityHundredths)} ${unitLabel(m.unit, units(m.quantityHundredths))}` },
        { key: 'r', label: 'Note', render: (m) => m.reason ?? '' },
        { key: 'b', label: 'By', render: (m) => m.byName ?? '' },
      ] });
      clear(logBox, h('div', { class: 'card-head' }, h('h2', 'Returned and spoiled')), t.el);
    } catch (e) {
      clear(logBox, h('p', { class: 'empty' }, errorText(e)));
    }
  }
  return off;
}

function unsoldDialog(ctx, p, type) {
  const qty = h('input', { type: 'number', min: 1, step: 1, value: units(p.availableHundredths) });
  const note = h('input', { maxlength: 200, value: type === 'RETURNED' ? 'Farmer took it back' : 'Discarded with the farmer\'s permission' });
  openModal({
    title: `${type === 'RETURNED' ? 'Returned to farmer' : 'Spoiled'}: ${p.name}`,
    body: [h('p', { class: 'muted' }, `${units(p.availableHundredths)} unsold ${unitLabel(p.unit, 2)} from ${p.farmName}. ${p.reservedHundredths ? `${units(p.reservedHundredths)} held by open orders stay untouched.` : ''}`),
      field('Quantity', qty), field('Note', note)],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: type === 'RETURNED' ? 'Mark returned' : 'Mark spoiled', class: type === 'SPOILED' ? 'danger' : '',
      onClick: () => ctx.api.changeStock(p.id, { type, deltaHundredths: -toHundredths(qty.value), reason: note.value }),
      success: 'Saved. The farmer sees it in the app.',
    }],
  });
}
