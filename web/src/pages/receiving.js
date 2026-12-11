// Receiving: goods received from farmers (spec section 5).
import { collection, getDocs, limit, orderBy, query, where } from 'firebase/firestore';
import { h, clear, pageHead, field, select, dataTable, run, toast, errorText } from '../ui/dom.js';
import { store, on, farmers } from '../store.js';
import { CATEGORIES, UNITS, manilaDate, suggestedSellBy, toCentavos, toHundredths, peso, qtyText, dateTime, centavosToInput, units } from '../domain/core.js';

export function render(root, ctx) {
  const form = h('div', { class: 'card card-pad' });
  const history = h('div', { class: 'card' });
  root.append(pageHead('Receiving', 'Record goods a farmer delivers to the co-op. The stock goes on sale in the app as soon as you save.'), form, h('div', { style: 'height:18px' }), history);

  const state = { farmerId: '', productId: 'NEW' };
  const offs = [on('users', () => { if (!form.dataset.dirty) drawForm(); }), on('products', () => { if (!form.dataset.dirty) drawForm(); })];
  drawForm();
  loadHistory();

  function drawForm() {
    const fs = farmers().filter((f) => f.active !== false);
    const farmer = fs.find((f) => f.id === state.farmerId);
    const listings = farmer ? store.products.filter((p) => p.farmerId === farmer.id).sort((a, b) => a.name.localeCompare(b.name)) : [];
    const current = listings.find((p) => p.id === state.productId);

    const farmerSel = select([{ value: '', label: fs.length ? 'Choose a farmer…' : 'No farmer accounts yet' },
      ...fs.map((f) => ({ value: f.id, label: `${f.fullName} — ${f.farmProfile?.farmName ?? ''}` }))], state.farmerId,
    { onchange: (e) => { state.farmerId = e.target.value; state.productId = 'NEW'; delete form.dataset.dirty; drawForm(); loadHistory(); } });
    const listingSel = select([{ value: 'NEW', label: '+ New product' }, ...listings.map((p) => ({ value: p.id,
      label: `${p.name} (${p.packContents ?? p.unit}) · ${units(p.availableHundredths)} in stock${p.status === 'ARCHIVED' ? ' · archived' : ''}` }))],
    state.productId, { onchange: (e) => { state.productId = e.target.value; delete form.dataset.dirty; drawForm(); } });

    const name = h('input', { maxlength: 80, placeholder: 'Diamante Tomatoes' });
    const category = select(CATEGORIES.map((c) => ({ value: c.id, label: c.label })), 'VEGETABLES');
    const unit = select(UNITS.map((u) => ({ value: u.id, label: u.label })), 'PACK');
    const pack = h('input', { maxlength: 60, placeholder: '1 kg, 25 kg sack, bundle (about 300 g)' });
    const weight = h('input', { type: 'number', min: 1, step: 1, placeholder: '1000' });
    const market = h('input', { inputmode: 'decimal', placeholder: '95.00' });
    const qty = h('input', { type: 'number', min: 1, step: 1, placeholder: '20' });
    const received = h('input', { type: 'date', value: manilaDate() });
    const sellBy = h('input', { type: 'date', value: current?.sellByDate && current.sellByDate >= manilaDate() ? current.sellByDate : suggestedSellBy(current?.category ?? 'VEGETABLES', manilaDate()) });
    const price = h('input', { inputmode: 'decimal', placeholder: '80.00', value: current ? centavosToInput(current.priceCentavos) : '' });
    const bulk = h('input', { inputmode: 'decimal', placeholder: 'optional', value: current?.bulkPriceCentavos ? centavosToInput(current.bulkPriceCentavos) : '' });
    const bulkMin = h('input', { type: 'number', min: 2, step: 1, placeholder: 'e.g. 10', value: current?.bulkMinHundredths ? units(current.bulkMinHundredths) : '' });
    const agreedName = h('input', { maxlength: 100, value: farmer?.fullName ?? '' });
    const agreed = h('input', { type: 'checkbox' });
    const note = h('input', { maxlength: 200, placeholder: 'optional' });
    const save = h('button', { type: 'submit', disabled: true }, 'Receive stock');
    const syncSave = () => { save.disabled = !(agreed.checked && agreedName.value.trim() && farmer); };
    agreed.addEventListener('change', syncSave);
    agreedName.addEventListener('input', syncSave);
    category.addEventListener('change', () => { sellBy.value = suggestedSellBy(category.value, received.value || manilaDate()); });
    received.addEventListener('change', () => { if (!current) sellBy.value = suggestedSellBy(category.value, received.value); });

    const isNew = state.productId === 'NEW';
    clear(form, h('form', {
      class: 'stack',
      oninput: () => { form.dataset.dirty = '1'; },
      onsubmit: async (e) => {
        e.preventDefault();
        let input;
        try {
          input = {
            farmer,
            productId: isNew ? null : state.productId,
            listing: isNew ? {
              name: name.value, category: category.value, unit: unit.value, packContents: pack.value,
              packWeightGrams: weight.value ? Number(weight.value) : null,
              marketPricePerKgCentavos: market.value.trim() ? toCentavos(market.value, 'Market price') : null,
            } : null,
            quantityHundredths: toHundredths(qty.value, 'Quantity received'),
            receivedDate: received.value || manilaDate(),
            sellByDate: sellBy.value || null,
            agreedPriceCentavos: toCentavos(price.value, 'Agreed price'),
            bulkPriceCentavos: bulk.value.trim() ? toCentavos(bulk.value, 'Bulk price') : null,
            bulkMinHundredths: bulkMin.value.trim() ? toHundredths(bulkMin.value, 'Bulk minimum') : null,
            farmerAgreedName: agreedName.value,
            note: note.value.trim() || null,
          };
          if ((input.bulkPriceCentavos == null) !== (input.bulkMinHundredths == null)) throw new Error('Give both the bulk price and the bulk minimum, or neither.');
        } catch (err) {
          toast(errorText(err), 'error');
          return;
        }
        try {
          await run(save, () => ctx.api.recordIntake(input), 'Stock received. It is on sale in the app.');
        } catch {
          return; // run() showed the error
        }
        delete form.dataset.dirty;
        state.productId = 'NEW';
        drawForm();
        loadHistory();
      },
    },
    h('div', { class: 'form-grid' },
      field('Farmer', farmerSel),
      field('Add to', listingSel, farmer ? 'Add to an existing product of this farmer, or create a new one.' : 'Choose the farmer first.')),
    isNew ? h('fieldset', { style: 'border:1px solid var(--line-soft);border-radius:12px;padding:14px' }, h('legend', { class: 'small muted' }, 'New product'),
      h('div', { class: 'form-grid' },
        field('Product name', name), field('Category', category),
        field('Sold by (unit)', unit, 'Customers order whole units only'), field('Pack contents', pack, 'What one unit holds'),
        field('Pack weight in grams', weight, 'Optional; used for the per-kg comparison'), field('Market price per kg (₱)', market, 'Optional; the app shows customers the savings')))
      : h('div', { class: 'banner info' }, `Adding stock to ${current?.name}. Current price ${peso(current?.priceCentavos ?? 0)}, ${units(current?.availableHundredths ?? 0)} in stock.`),
    h('div', { class: 'form-grid' },
      field('Quantity received (units)', qty, 'Count of packed units, after packing'),
      field('Date received', received),
      field('Sell-by date', sellBy, 'Suggested from the category; change it if needed'),
      field('Agreed price per unit (₱)', price),
      field('Bulk price per unit (₱)', bulk, 'Optional; must be lower than the price'),
      field('Bulk minimum (units)', bulkMin, 'Any customer ordering at least this many gets the bulk price'),
      field('Note', note)),
    h('div', { class: 'banner warn' }, h('label', { class: 'check' }, agreed,
      h('span', h('b', 'Farmer agreed'), ' to this price. The farmer\'s name is saved with the price record.')),
    h('div', { style: 'min-width:220px' }, field('Farmer\'s name', agreedName))),
    h('div', { class: 'form-actions' }, save)));
    syncSave();
  }

  async function loadHistory() {
    clear(history, h('div', { class: 'card-head' }, h('h2', 'Receiving history'), h('span', { class: 'muted small' }, 'Loading…')));
    try {
      const q = state.farmerId
        ? query(collection(ctx.db, 'intakes'), where('farmerId', '==', state.farmerId))
        : query(collection(ctx.db, 'intakes'), orderBy('recordedAt', 'desc'), limit(300));
      const list = (await getDocs(q)).docs.map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.recordedAt?.seconds ?? 0) - (a.recordedAt?.seconds ?? 0));
      const table = dataTable({
        rows: list,
        search: { placeholder: 'Search product or farmer', text: (r) => `${r.productName} ${r.farmerName} ${r.recordedByName}` },
        empty: 'No stock received yet.',
        columns: [
          { key: 'date', label: 'Received', render: (r) => [r.receivedDate, h('span', { class: 'sub' }, dateTime(r.recordedAt))], sort: (r) => r.receivedDate },
          { key: 'farmer', label: 'Farmer', render: (r) => r.farmerName, sort: (r) => r.farmerName },
          { key: 'product', label: 'Product', render: (r) => [r.productName, r.newListing ? h('span', { class: 'sub' }, 'New product') : null] },
          { key: 'qty', label: 'Quantity', num: true, render: (r) => qtyText(r.quantityHundredths, r.unit), sort: (r) => r.quantityHundredths },
          { key: 'price', label: 'Agreed price', num: true, render: (r) => peso(r.agreedPriceCentavos) },
          { key: 'sellby', label: 'Sell by', render: (r) => r.sellByDate ?? '—' },
          { key: 'by', label: 'Recorded by', render: (r) => r.recordedByName },
        ],
      });
      clear(history, h('div', { class: 'card-head' }, h('h2', state.farmerId ? `Receiving history — ${farmers().find((f) => f.id === state.farmerId)?.fullName ?? ''}` : 'Recently received'), table.searchBox), table.el);
    } catch (e) {
      clear(history, h('div', { class: 'card-head' }, h('h2', 'Receiving history')), h('p', { class: 'empty' }, errorText(e)));
    }
  }

  return () => offs.forEach((o) => o());
}
