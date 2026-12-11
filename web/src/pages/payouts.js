// Payouts: money to farmers, weekly (spec section 9).
import { collection, getDocs, limit, orderBy, query } from 'firebase/firestore';
import { h, clear, pageHead, dataTable, openModal, field, select, run, toast, errorText, icon, badge, download } from '../ui/dom.js';
import { store, on, userById } from '../store.js';
import { MAX_PAYOUT_LINES } from '../api/api.js';
import { payoutSummary, peso, percent, weekLabel, weekStartOf, addDays, units, unitLabel, toCentavos, dateTime, toCsv, manilaDate } from '../domain/core.js';
import { printPayoutSlip } from '../ui/receipts.js';

let view = { tab: 'due', week: '' };

export function render(root, ctx) {
  const tabs = h('div', { class: 'tabs' });
  const body = h('div');
  root.append(pageHead('Payouts', 'Each week, every farmer is paid their sales from completed, paid orders, minus the co-op\'s commission. Returned and spoiled goods earn nothing; delivery fees stay with the co-op.'),
    h('div', { class: 'card' }, tabs, body));

  function draw() {
    clear(tabs, [['due', 'To pay'], ['history', 'History']].map(([id, label]) =>
      h('button', { type: 'button', class: view.tab === id ? 'active' : '', onclick: () => { view.tab = id; draw(); } }, label)));
    if (view.tab === 'due') drawDue(); else drawHistory();
  }

  function drawDue() {
    const thisWeek = weekStartOf(new Date());
    const weeks = [...new Set([...store.unpaidSales.map((r) => r.weekStart), addDays(thisWeek, -7), thisWeek])].sort().reverse();
    if (!view.week || !weeks.includes(view.week)) view.week = weeks.find((w) => w < thisWeek && store.unpaidSales.some((r) => r.weekStart === w)) ?? addDays(thisWeek, -7);
    const rows = store.unpaidSales.filter((r) => r.weekStart === view.week);
    const byFarmer = new Map();
    for (const r of rows) {
      if (!byFarmer.has(r.farmerId)) byFarmer.set(r.farmerId, []);
      byFarmer.get(r.farmerId).push(r);
    }
    const list = [...byFarmer.entries()].map(([farmerId, lines]) => ({ farmerId, farmer: userById(farmerId), lines, sum: payoutSummary(lines) }));
    const weekSel = select(weeks.map((w) => ({ value: w, label: `${weekLabel(w)}${w === thisWeek ? ' (this week, still open)' : ''} · ${store.unpaidSales.filter((r) => r.weekStart === w).length} unpaid line(s)` })), view.week,
      { onchange: (e) => { view.week = e.target.value; draw(); } });
    const table = dataTable({
      rows: list, empty: 'No unpaid sales for this week.',
      columns: [
        { key: 'f', label: 'Farmer', render: (x) => [h('b', x.farmer?.fullName ?? x.farmerId), h('span', { class: 'sub' }, x.farmer?.farmProfile?.farmName ?? '')] },
        { key: 'm', label: 'Paid by', render: (x) => prefText(x.farmer) },
        { key: 'n', label: 'Lines', num: true, render: (x) => x.lines.length },
        { key: 's', label: 'Gross sales', num: true, render: (x) => peso(x.sum.salesValueCentavos) },
        { key: 'sh', label: 'Share', num: true, render: (x) => peso(x.sum.shareCentavos) },
        { key: 'e', label: 'Earnings', num: true, render: (x) => h('b', peso(x.sum.earningsCentavos)) },
        { key: 'a', label: '', render: (x) => h('button', { class: 'small', onclick: () => releaseDialog(ctx, x.farmer ?? { id: x.farmerId, fullName: x.farmerId }, view.week, x.lines) }, 'Release') },
      ],
    });
    const total = list.reduce((s, x) => s + x.sum.earningsCentavos, 0);
    clear(body, h('div', { class: 'card-head' }, h('div', { class: 'row' }, h('b', 'Week'), weekSel),
      h('span', { class: 'muted' }, `${list.length} farmer(s) · ${peso(total)} to pay`)),
    view.week === thisWeek ? h('div', { class: 'banner info', style: 'margin:12px 18px' }, 'This week is not over yet. Orders completed later this week will be added to the next payout for this week.') : null,
    table.el);
  }

  async function drawHistory() {
    clear(body, h('p', { class: 'empty' }, 'Loading…'));
    try {
      const list = (await getDocs(query(collection(ctx.db, 'payouts'), orderBy('releasedAt', 'desc'), limit(500)))).docs.map((d) => ({ id: d.id, ...d.data() }));
      const table = dataTable({
        rows: list, empty: 'No payouts released yet.',
        search: { placeholder: 'Farmer, statement no. or reference', text: (p) => `${p.farmerName} ${p.slipNo} ${p.reference}` },
        columns: [
          { key: 'slip', label: 'Statement', render: (p) => [h('b', p.slipNo), h('span', { class: 'sub' }, dateTime(p.releasedAt))] },
          { key: 'f', label: 'Farmer', render: (p) => p.farmerName },
          { key: 'w', label: 'Week', render: (p) => weekLabel(p.weekStart) },
          { key: 'm', label: 'Method', render: (p) => [p.method === 'GCASH' ? 'GCash' : 'Cash', h('span', { class: 'sub' }, p.reference)] },
          { key: 'e', label: 'Earnings', num: true, render: (p) => peso(p.earningsCentavos) },
          { key: 'b', label: 'Released by', render: (p) => p.releasedByName },
          { key: 'p', label: '', render: (p) => h('button', { class: 'secondary small', onclick: () => printPayoutSlip(p) }, icon('print'), 'Statement') },
        ],
      });
      clear(body, h('div', { class: 'card-head' }, table.searchBox, h('button', { class: 'secondary small', onclick: () => download(`aniprince-payouts-${manilaDate()}.csv`, toCsv(table.rows(), [
        { label: 'Statement', value: (p) => p.slipNo }, { label: 'Released', value: (p) => dateTime(p.releasedAt) }, { label: 'Farmer', value: (p) => p.farmerName },
        { label: 'Week start', value: (p) => p.weekStart }, { label: 'Method', value: (p) => p.method }, { label: 'Reference', value: (p) => p.reference },
        { label: 'Sales', value: (p) => (p.salesValueCentavos / 100).toFixed(2) }, { label: 'Share', value: (p) => (p.shareCentavos / 100).toFixed(2) },
        { label: 'Adjustments', value: (p) => ((p.adjustmentsCentavos ?? 0) / 100).toFixed(2) }, { label: 'Earnings', value: (p) => (p.earningsCentavos / 100).toFixed(2) },
      ])) }, 'Export CSV')), table.el);
    } catch (e) {
      clear(body, h('p', { class: 'empty' }, errorText(e)));
    }
  }

  draw();
  const off = on('unpaidSales', () => { if (view.tab === 'due') draw(); });
  return off;
}

function prefText(f) {
  if (!f) return '—';
  if (f.payoutMethod === 'GCASH') return [badge('GCash', 'b-blue'), h('span', { class: 'sub' }, `${f.gcashNumber ?? ''} ${f.gcashName ?? ''}`)];
  return [badge('Cash'), h('span', { class: 'sub' }, 'Collect at the co-op')];
}

function releaseDialog(ctx, farmer, weekStart, allLines) {
  const lines = [...allLines].sort((a, b) => (a.completedAt?.seconds ?? 0) - (b.completedAt?.seconds ?? 0)).slice(0, MAX_PAYOUT_LINES);
  const adjustments = [];
  const method = select([{ value: 'GCASH', label: 'GCash' }, { value: 'CASH', label: 'Cash' }], farmer.payoutMethod === 'CASH' ? 'CASH' : 'GCASH');
  const reference = h('input', { maxlength: 120 });
  const refLabel = h('span');
  const syncRef = () => {
    refLabel.textContent = method.value === 'GCASH' ? 'GCash reference of the transfer' : 'Name of the person who received the cash';
    reference.placeholder = method.value === 'GCASH' ? '13-digit reference' : farmer.fullName;
  };
  method.addEventListener('change', syncRef);
  syncRef();
  const summaryBox = h('div');
  const adjBox = h('div', { class: 'stack' });
  const adjAmt = h('input', { inputmode: 'decimal', placeholder: '-50.00 or 50.00' });
  const adjWhy = h('input', { placeholder: 'Reason, e.g. correction for statement PS-…', maxlength: 200 });
  const addAdj = h('button', { type: 'button', class: 'secondary small' }, 'Add adjustment');
  addAdj.addEventListener('click', () => {
    try {
      const raw = adjAmt.value.trim();
      const neg = raw.startsWith('-');
      const c = toCentavos(raw.replace(/^[-+]/, ''), 'Adjustment');
      if (!adjWhy.value.trim()) throw new Error('Give a reason for the adjustment.');
      adjustments.push({ amountCentavos: neg ? -c : c, reason: adjWhy.value.trim() });
      adjAmt.value = ''; adjWhy.value = '';
      drawSummary();
    } catch (e) { toast(errorText(e), 'error'); }
  });

  function drawSummary() {
    const s = payoutSummary(lines, adjustments);
    clear(summaryBox, h('div', { class: 'table-wrap' }, h('table',
      h('thead', h('tr', h('th', 'Product'), h('th', { class: 'num' }, 'Qty sold'), h('th', { class: 'num' }, 'Sales'), h('th', { class: 'num' }, 'Share'), h('th', { class: 'num' }, 'Earnings'))),
      h('tbody', s.lines.map((l) => h('tr', h('td', l.productName), h('td', { class: 'num' }, `${units(l.quantityHundredths)} ${unitLabel(l.unit, units(l.quantityHundredths))}`),
        h('td', { class: 'num' }, peso(l.salesCentavos)), h('td', { class: 'num' }, peso(l.shareCentavos)), h('td', { class: 'num' }, peso(l.salesCentavos - l.shareCentavos)))),
      adjustments.map((a, i) => h('tr', h('td', { colspan: 4 }, `Adjustment: ${a.reason} `, h('button', { type: 'button', class: 'link small', onclick: () => { adjustments.splice(i, 1); drawSummary(); } }, 'remove')), h('td', { class: 'num' }, peso(a.amountCentavos))))))),
    h('div', { class: 'totals', style: 'margin-top:10px' },
      h('div', h('span', 'Gross sales'), h('span', peso(s.salesValueCentavos))),
      h('div', h('span', `Co-op commission${s.shareRateBps != null ? ` (${percent(s.shareRateBps)})` : ''}`), h('span', `-${peso(s.shareCentavos)}`)),
      adjustments.length ? h('div', h('span', 'Adjustments'), h('span', peso(s.adjustmentsCentavos))) : null,
      h('div', { class: 'grand' }, h('span', 'Pay the farmer'), h('span', peso(s.earningsCentavos)))));
  }
  drawSummary();

  openModal({
    title: `Release payout: ${farmer.fullName}`, subtitle: `${weekLabel(weekStart)} · ${lines.length} sold line(s)`, wide: true,
    body: [
      allLines.length > lines.length ? h('div', { class: 'banner warn' }, `This farmer has ${allLines.length} lines this week; one payout holds ${MAX_PAYOUT_LINES}. Release this one, then release the rest as a second payout.`) : null,
      h('div', { class: 'banner info' }, farmer.payoutMethod === 'GCASH' ? `Farmer prefers GCash: ${farmer.gcashNumber ?? ''} (${farmer.gcashName ?? ''}).` : 'Farmer prefers cash, collected at the co-op.'),
      summaryBox,
      h('details', h('summary', { class: 'small', style: 'cursor:pointer' }, 'Add an adjustment (correction from an earlier payout)'),
        h('div', { class: 'form-grid', style: 'margin-top:10px' }, field('Amount (₱, minus to deduct)', adjAmt), field('Reason', adjWhy), h('div', addAdj)), adjBox),
      h('p', { class: 'muted small' }, 'Pay the farmer first, then save. A released payout cannot be edited; fix mistakes with an adjustment next week.'),
      h('div', { class: 'form-grid' }, field('Method', method), h('label', { class: 'field' }, refLabel, reference))],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: 'Save payout and print statement', class: 'gold',
      onClick: async () => {
        const out = await ctx.api.releasePayout({ farmer, weekStart, saleIds: lines.map((l) => l.id), method: method.value, reference: reference.value, adjustments });
        const s = payoutSummary(lines, adjustments);
        printPayoutSlip({ ...s, slipNo: out.slipNo, farmerName: farmer.fullName, farmName: farmer.farmProfile?.farmName, weekStart, weekEnd: addDays(weekStart, 6),
          method: method.value, reference: reference.value.trim(), releasedAt: new Date(), releasedByName: ctx.me.name, adjustments });
        return out;
      },
      success: (out) => `Payout ${out.slipNo} released.`,
    }],
  });
}
