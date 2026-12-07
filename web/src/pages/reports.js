// Reports: sales, stock and money summaries for any period, computed in the browser (spec section 12).
import { collection, getDocs, orderBy, query, where, Timestamp } from 'firebase/firestore';
import { h, clear, pageHead, select, field, download, toast, errorText } from '../ui/dom.js';
import { store } from '../store.js';
import {
  addDays, categoryLabel, dayStart, manilaDate, peso, percent, toCsv, toDate, units, unitLabel, STATUS, weekLabel, DAY_MS,
} from '../domain/core.js';

const REPORTS = [
  ['sales', 'Sales summary'], ['products', 'Sales by product and category'], ['farmers', 'Sales by farmer'],
  ['orders', 'Orders'], ['payments', 'Payments'], ['payouts', 'Payouts'], ['stock', 'Stock and spoilage'], ['market', 'Market price comparison'],
];

let state = { report: 'sales', period: '30', from: '', to: '' };

export function render(root, ctx) {
  const controls = h('div', { class: 'card card-pad' });
  const out = h('div', { class: 'stack', style: 'margin-top:18px' });
  root.append(pageHead('Reports', 'Choose a report and a period. Everything is computed in your browser from the live database.'), controls, out);
  let current = null;

  function range() {
    const today = manilaDate();
    if (state.period === 'custom' && state.from && state.to) return [state.from, state.to];
    if (state.period === '7') return [addDays(today, -6), today];
    if (state.period === '30') return [addDays(today, -29), today];
    if (state.period === 'month') return [`${today.slice(0, 7)}-01`, today];
    if (state.period === 'year') return [`${today.slice(0, 4)}-01-01`, today];
    return [addDays(today, -29), today];
  }

  function drawControls() {
    const from = h('input', { type: 'date', value: state.from, onchange: (e) => { state.from = e.target.value; } });
    const to = h('input', { type: 'date', value: state.to, onchange: (e) => { state.to = e.target.value; } });
    const custom = h('div', { class: `row ${state.period === 'custom' ? '' : 'hidden'}` }, field('From', from), field('To', to));
    const period = select([{ value: '7', label: 'Last 7 days' }, { value: '30', label: 'Last 30 days' }, { value: 'month', label: 'This month' }, { value: 'year', label: 'This year' }, { value: 'custom', label: 'Custom range' }], state.period,
      { onchange: (e) => { state.period = e.target.value; custom.classList.toggle('hidden', state.period !== 'custom'); } });
    const report = select(REPORTS.map(([value, label]) => ({ value, label })), state.report, { onchange: (e) => { state.report = e.target.value; } });
    const go = h('button', { type: 'button', onclick: () => load() }, 'View report');
    clear(controls, h('div', { class: 'row', style: 'align-items:flex-end' }, field('Report', report), field('Period', period), custom, go,
      h('div', { class: 'grow' }),
      h('button', { class: 'secondary', type: 'button', onclick: () => current && exportCsv(current) }, 'Export CSV'),
      h('button', { class: 'secondary', type: 'button', onclick: () => current && exportPdf(current) }, 'Export PDF')));
  }

  async function load() {
    const [from, to] = range();
    if (from > to) { toast('The start date is after the end date.', 'error'); return; }
    clear(out, h('p', { class: 'muted' }, 'Loading…'));
    try {
      const start = Timestamp.fromDate(dayStart(from));
      const end = Timestamp.fromDate(new Date(dayStart(to).getTime() + DAY_MS));
      const get = async (coll, f) => (await getDocs(query(collection(ctx.db, coll), where(f, '>=', start), where(f, '<', end), orderBy(f)))).docs.map((d) => ({ id: d.id, ...d.data() }));
      const need = {
        sales: ['orders'], products: ['sales'], farmers: ['sales'], orders: ['orders'], payments: ['orders'],
        payouts: ['payouts'], stock: ['moves'], market: [],
      }[state.report];
      const data = { from, to };
      if (need.includes('orders')) data.orders = await get('orders', 'placedAt');
      if (need.includes('sales')) data.sales = await get('farmerSales', 'completedAt');
      if (need.includes('payouts')) data.payouts = await get('payouts', 'releasedAt');
      if (need.includes('moves')) data.moves = await get('stockMovements', 'at');
      current = { ...BUILD[state.report](data), title: REPORTS.find((r) => r[0] === state.report)[1], from, to };
      drawReport(current);
    } catch (e) {
      console.error(e);
      clear(out, h('div', { class: 'banner error' }, errorText(e)));
    }
  }

  function drawReport(r) {
    clear(out,
      h('div', { class: 'spread' }, h('h2', `${r.title}`), h('span', { class: 'muted' }, `${r.from} to ${r.to}`)),
      r.summary?.length ? h('div', { class: 'tiles' }, r.summary.map(([label, value]) => h('div', { class: 'tile' }, h('span', { class: 'label' }, label), h('span', { class: 'value', style: 'font-size:20px' }, value)))) : null,
      r.chart ? chart(r.chart) : null,
      ...r.tables.map((t) => h('div', { class: 'card' }, h('div', { class: 'card-head' }, h('h3', t.title)),
        h('div', { class: 'table-wrap' }, h('table', h('thead', h('tr', t.columns.map((c) => h('th', { class: c.num ? 'num' : '' }, c.label)))),
          h('tbody', t.rows.length ? t.rows.map((row) => h('tr', t.columns.map((c) => h('td', { class: c.num ? 'num' : '' }, c.value(row))))) : h('tr', h('td', { class: 'empty', colspan: t.columns.length }, 'No data for this period.'))))))));
  }

  function exportCsv(r) {
    const parts = r.tables.map((t) => `${t.title}\r\n${toCsv(t.rows, t.columns).replace(/^﻿/, '')}`);
    download(`aniprince-${state.report}-${r.from}-to-${r.to}.csv`, `﻿${r.title} ${r.from} to ${r.to}\r\n${(r.summary ?? []).map(([a, b]) => `${a},${String(b).replaceAll(',', '')}`).join('\r\n')}\r\n\r\n${parts.join('\r\n')}`);
  }

  async function exportPdf(r) {
    try {
      const { jsPDF } = await import('jspdf');
      const { autoTable } = await import('jspdf-autotable');
      const pdf = new jsPDF({ unit: 'pt', format: 'a4' });
      const logo = await fetch('logo.png').then((x) => x.blob()).then((b) => new Promise((res) => { const fr = new FileReader(); fr.onload = () => res(fr.result); fr.readAsDataURL(b); })).catch(() => null);
      if (logo) pdf.addImage(logo, 'PNG', 40, 30, 44, 36);
      pdf.setFontSize(16); pdf.setTextColor(21, 77, 42);
      pdf.text('AniPrince Farmers\' Association', 92, 46);
      pdf.setFontSize(11); pdf.setTextColor(31, 42, 34);
      pdf.text(`${r.title} · ${r.from} to ${r.to}`, 92, 62);
      let y = 90;
      const plain = (s) => String(s).replaceAll('₱', 'PHP ');
      if (r.summary?.length) {
        autoTable(pdf, { startY: y, body: r.summary.map(([a, b]) => [a, plain(b)]), theme: 'plain', styles: { fontSize: 10 }, columnStyles: { 1: { fontStyle: 'bold' } } });
        y = pdf.lastAutoTable.finalY + 16;
      }
      for (const t of r.tables) {
        pdf.setFontSize(12); pdf.text(t.title, 40, y); y += 6;
        autoTable(pdf, { startY: y, head: [t.columns.map((c) => c.label)], body: t.rows.map((row) => t.columns.map((c) => plain(c.value(row)))),
          headStyles: { fillColor: [31, 107, 58] }, styles: { fontSize: 9 }, columnStyles: Object.fromEntries(t.columns.map((c, i) => [i, { halign: c.num ? 'right' : 'left' }])) });
        y = pdf.lastAutoTable.finalY + 22;
        if (y > 760) { pdf.addPage(); y = 50; }
      }
      pdf.setFontSize(8); pdf.setTextColor(120);
      pdf.text(`Generated ${new Date().toLocaleString('en-PH', { timeZone: 'Asia/Manila' })}`, 40, 820);
      pdf.save(`aniprince-${state.report}-${r.from}-to-${r.to}.pdf`);
    } catch (e) {
      console.error(e);
      toast(errorText(e), 'error');
    }
  }

  drawControls();
  load();
}

function chart({ labels, values, format }) {
  const max = Math.max(1, ...values);
  return h('div', { class: 'card card-pad' },
    h('div', { class: 'chart' }, values.map((v, i) => h('div', { class: 'bar', style: `height:${Math.max(1, (v / max) * 100)}%`, title: `${labels[i]}: ${format(v)}` }))),
    h('div', { class: 'chart-labels' }, labels.map((l, i) => h('span', i % Math.ceil(labels.length / 12) === 0 ? l.slice(5) : ''))));
}

const pesoText = (c) => peso(c);
const sum = (arr, f) => arr.reduce((s, x) => s + f(x), 0);

function days(from, to) {
  const out = [];
  for (let d = from; d <= to; d = addDays(d, 1)) out.push(d);
  return out;
}

const BUILD = {
  sales({ orders, from, to }) {
    const done = orders.filter((o) => o.status === 'COMPLETED');
    const byDay = new Map(days(from, to).map((d) => [d, { day: d, orders: 0, sales: 0, fees: 0, share: 0 }]));
    for (const o of done) {
      const d = byDay.get(manilaDate(toDate(o.placedAt)));
      if (!d) continue;
      d.orders++; d.sales += o.subtotalCentavos; d.fees += o.deliveryFeeCentavos;
      d.share += Object.values(o.items ?? {}).reduce((s, l) => s + Math.floor((l.lineTotalCentavos * (o.shareRateBps ?? 0) + 5000) / 10000), 0);
    }
    const rows = [...byDay.values()];
    const sales = sum(done, (o) => o.subtotalCentavos);
    return {
      summary: [['Sales value', peso(sales)], ['Delivery fees', peso(sum(done, (o) => o.deliveryFeeCentavos))], ['Association share', peso(sum(rows, (r) => r.share))],
        ['Completed orders', done.length], ['Average order', peso(done.length ? Math.round(sum(done, (o) => o.totalCentavos) / done.length) : 0)]],
      chart: { labels: rows.map((r) => r.day), values: rows.map((r) => r.sales), format: pesoText },
      tables: [{ title: 'By day (completed orders, by date placed)', rows: rows.filter((r) => r.orders).reverse(), columns: [
        { label: 'Day', value: (r) => r.day }, { label: 'Orders', num: true, value: (r) => r.orders }, { label: 'Sales value', num: true, value: (r) => peso(r.sales) },
        { label: 'Delivery fees', num: true, value: (r) => peso(r.fees) }, { label: 'Share', num: true, value: (r) => peso(r.share) }] }],
    };
  },

  products({ sales }) {
    const byProduct = new Map();
    const byCat = new Map();
    for (const r of sales) {
      const k = `${r.productId}`;
      const p = byProduct.get(k) ?? { name: r.productName, farm: r.farmName ?? '', category: r.category, unit: r.unit, q: 0, s: 0 };
      p.q += r.quantityHundredths; p.s += r.lineTotalCentavos;
      byProduct.set(k, p);
      const c = byCat.get(r.category) ?? { category: r.category, q: 0, s: 0 };
      c.q += r.quantityHundredths; c.s += r.lineTotalCentavos;
      byCat.set(r.category, c);
    }
    const prods = [...byProduct.values()].sort((a, b) => b.s - a.s);
    const soldIds = new Set(sales.map((r) => r.productId));
    const slow = store.products.filter((p) => p.status === 'ACTIVE' && !soldIds.has(p.id) && p.availableHundredths > 0);
    const cols = [{ label: 'Product', value: (p) => p.name }, { label: 'Farm', value: (p) => p.farm }, { label: 'Category', value: (p) => categoryLabel(p.category) },
      { label: 'Qty sold', num: true, value: (p) => `${units(p.q)} ${unitLabel(p.unit, units(p.q))}` }, { label: 'Sales value', num: true, value: (p) => peso(p.s) }];
    return {
      summary: [['Sales value', peso(sum(sales, (r) => r.lineTotalCentavos))], ['Products sold', prods.length], ['Listings with no sale', slow.length]],
      tables: [
        { title: 'By category', rows: [...byCat.values()].sort((a, b) => b.s - a.s), columns: [{ label: 'Category', value: (c) => categoryLabel(c.category) }, { label: 'Units sold', num: true, value: (c) => units(c.q) }, { label: 'Sales value', num: true, value: (c) => peso(c.s) }] },
        { title: 'Best sellers', rows: prods.slice(0, 15), columns: cols },
        { title: 'Slowest sellers', rows: prods.slice(-10).reverse(), columns: cols },
        { title: 'In stock, no sale in this period', rows: slow, columns: [{ label: 'Product', value: (p) => p.name }, { label: 'Farm', value: (p) => p.farmName }, { label: 'Available', num: true, value: (p) => units(p.availableHundredths) }, { label: 'Sell by', value: (p) => p.sellByDate ?? '' }] },
      ],
    };
  },

  farmers({ sales }) {
    const by = new Map();
    for (const r of sales) {
      const f = by.get(r.farmerId) ?? { name: store.users.find((u) => u.id === r.farmerId)?.fullName ?? r.farmName ?? r.farmerId, s: 0, sh: 0, e: 0, paid: 0 };
      f.s += r.lineTotalCentavos; f.sh += r.shareCentavos ?? 0; f.e += r.earningCentavos;
      if (r.payoutId) f.paid += r.earningCentavos;
      by.set(r.farmerId, f);
    }
    const rows = [...by.values()].sort((a, b) => b.s - a.s);
    return {
      summary: [['Sales value', peso(sum(rows, (r) => r.s))], ['Association share', peso(sum(rows, (r) => r.sh))], ['Farmer earnings', peso(sum(rows, (r) => r.e))]],
      tables: [{ title: 'By farmer', rows, columns: [{ label: 'Farmer', value: (r) => r.name }, { label: 'Sales value', num: true, value: (r) => peso(r.s) },
        { label: 'Share', num: true, value: (r) => peso(r.sh) }, { label: 'Earnings', num: true, value: (r) => peso(r.e) }, { label: 'Paid out', num: true, value: (r) => peso(r.paid) }] }],
    };
  },

  orders({ orders }) {
    const counts = Object.keys(STATUS).map((s) => ({ s, n: orders.filter((o) => o.status === s).length }));
    const reasons = new Map();
    for (const o of orders) {
      const why = o.rejectReason ?? o.cancelReason;
      if (!why) continue;
      const k = `${STATUS[o.status]}: ${why}`;
      reasons.set(k, (reasons.get(k) ?? 0) + 1);
    }
    const accepted = orders.filter((o) => o.acceptedAt && o.placedAt);
    const avgMin = accepted.length ? Math.round(sum(accepted, (o) => toDate(o.acceptedAt) - toDate(o.placedAt)) / accepted.length / 60000) : 0;
    return {
      summary: [['Orders placed', orders.length], ['Completed', counts.find((c) => c.s === 'COMPLETED').n], ['Average time to accept', accepted.length ? `${Math.floor(avgMin / 60)} h ${avgMin % 60} min` : '—']],
      tables: [
        { title: 'By status', rows: counts, columns: [{ label: 'Status', value: (c) => STATUS[c.s] }, { label: 'Orders', num: true, value: (c) => c.n }] },
        { title: 'Rejection and cancellation reasons', rows: [...reasons.entries()].sort((a, b) => b[1] - a[1]), columns: [{ label: 'Reason', value: (r) => r[0] }, { label: 'Times', num: true, value: (r) => r[1] }] },
      ],
    };
  },

  payments({ orders }) {
    const paid = orders.filter((o) => ['PAID', 'REFUND_PENDING', 'REFUNDED'].includes(o.paymentStatus) && o.paymentReceiptNo);
    const g = paid.filter((o) => o.paymentMethod === 'HITPAY');
    const c = paid.filter((o) => o.paymentMethod === 'CASH');
    const pend = orders.filter((o) => o.paymentMethod === 'HITPAY' && o.paymentStatus === 'UNPAID' && !['REJECTED', 'CANCELLED', 'COMPLETED'].includes(o.status));
    const ref = orders.filter((o) => ['REFUND_PENDING', 'REFUNDED'].includes(o.paymentStatus));
    return {
      summary: [['Paid online (HitPay)', `${peso(sum(g, (o) => o.totalCentavos))} (${g.length})`], ['Paid in cash', `${peso(sum(c, (o) => o.totalCentavos))} (${c.length})`],
        ['Online, not paid yet', pend.length], ['Refunds', `${peso(sum(ref, (o) => o.totalCentavos))} (${ref.length})`]],
      tables: [{ title: 'Refunds', rows: ref, columns: [{ label: 'Order', value: (o) => o.orderNo }, { label: 'Amount', num: true, value: (o) => peso(o.totalCentavos) },
        { label: 'Status', value: (o) => (o.paymentStatus === 'REFUNDED' ? `Refunded ${o.refundReceiptNo ?? ''}` : 'Pending') }, { label: 'Reason', value: (o) => o.cancelReason ?? o.rejectReason ?? '' }] }],
    };
  },

  payouts({ payouts }) {
    const byWeek = new Map();
    for (const p of payouts) {
      const w = byWeek.get(p.weekStart) ?? { week: p.weekStart, n: 0, e: 0, g: 0, c: 0 };
      w.n++; w.e += p.earningsCentavos; if (p.method === 'GCASH') w.g += p.earningsCentavos; else w.c += p.earningsCentavos;
      byWeek.set(p.weekStart, w);
    }
    return {
      summary: [['Paid to farmers', peso(sum(payouts, (p) => p.earningsCentavos))], ['Payouts', payouts.length],
        ['By GCash', peso(sum(payouts.filter((p) => p.method === 'GCASH'), (p) => p.earningsCentavos))], ['In cash', peso(sum(payouts.filter((p) => p.method === 'CASH'), (p) => p.earningsCentavos))]],
      tables: [
        { title: 'Per week', rows: [...byWeek.values()].sort((a, b) => b.week.localeCompare(a.week)), columns: [{ label: 'Week', value: (w) => weekLabel(w.week) }, { label: 'Payouts', num: true, value: (w) => w.n },
          { label: 'GCash', num: true, value: (w) => peso(w.g) }, { label: 'Cash', num: true, value: (w) => peso(w.c) }, { label: 'Total', num: true, value: (w) => peso(w.e) }] },
        { title: 'Per farmer', rows: payouts, columns: [{ label: 'Slip', value: (p) => p.slipNo }, { label: 'Farmer', value: (p) => p.farmerName }, { label: 'Week', value: (p) => p.weekStart },
          { label: 'Method', value: (p) => (p.method === 'GCASH' ? 'GCash' : 'Cash') }, { label: 'Earnings', num: true, value: (p) => peso(p.earningsCentavos) }] },
      ],
    };
  },

  stock({ moves }) {
    const by = new Map();
    for (const m of moves) {
      const k = m.productId;
      const r = by.get(k) ?? { name: m.productName, farm: m.farmName ?? '', intake: 0, sold: 0, returned: 0, spoiled: 0 };
      if (m.type === 'INTAKE') r.intake += m.quantityHundredths;
      if (m.type === 'SALE') r.sold += m.quantityHundredths;
      if (m.type === 'RETURN_TO_STOCK') r.sold -= m.quantityHundredths;
      if (m.type === 'RETURNED') r.returned += m.quantityHundredths;
      if (m.type === 'SPOILED') r.spoiled += m.quantityHundredths;
      by.set(k, r);
    }
    const rows = [...by.values()].sort((a, b) => b.spoiled - a.spoiled || a.name.localeCompare(b.name));
    const onHand = new Map();
    for (const p of store.products) {
      const f = onHand.get(p.farmerId) ?? { name: p.farmerName, units: 0, listings: 0 };
      f.units += units(p.availableHundredths + p.reservedHundredths); f.listings += p.status === 'ACTIVE' ? 1 : 0;
      onHand.set(p.farmerId, f);
    }
    return {
      summary: [['Received', `${units(sum(rows, (r) => r.intake))} units`], ['Sold', `${units(sum(rows, (r) => r.sold))} units`],
        ['Returned', `${units(sum(rows, (r) => r.returned))} units`], ['Spoiled', `${units(sum(rows, (r) => r.spoiled))} units`]],
      tables: [
        { title: 'Intake vs sold vs returned vs spoiled (spoilage first)', rows, columns: [{ label: 'Product', value: (r) => r.name }, { label: 'Farm', value: (r) => r.farm },
          { label: 'Received', num: true, value: (r) => units(r.intake) }, { label: 'Sold', num: true, value: (r) => units(r.sold) },
          { label: 'Returned', num: true, value: (r) => units(r.returned) }, { label: 'Spoiled', num: true, value: (r) => units(r.spoiled) }] },
        { title: 'Stock on hand now, per farmer', rows: [...onHand.values()].sort((a, b) => b.units - a.units), columns: [{ label: 'Farmer', value: (f) => f.name },
          { label: 'Active listings', num: true, value: (f) => f.listings }, { label: 'Units at the association', num: true, value: (f) => f.units }] },
      ],
    };
  },

  market() {
    const rows = store.products.filter((p) => p.status === 'ACTIVE' && p.marketPricePerKgCentavos && p.packWeightGrams)
      .map((p) => {
        const perKg = Math.round(p.priceCentavos * 1000 / p.packWeightGrams);
        return { ...p, perKg, saving: p.marketPricePerKgCentavos - perKg };
      }).sort((a, b) => b.saving - a.saving);
    return {
      summary: [['Products compared', rows.length], ['Average saving per kg', peso(rows.length ? Math.round(sum(rows, (r) => r.saving) / rows.length) : 0)]],
      tables: [{ title: 'AniPrince price vs typed market price (listings with a pack weight and market price)', rows, columns: [
        { label: 'Product', value: (r) => r.name }, { label: 'Farm', value: (r) => r.farmName }, { label: 'Pack', value: (r) => r.packContents },
        { label: 'AniPrince per kg', num: true, value: (r) => peso(r.perKg) }, { label: 'Market per kg', num: true, value: (r) => peso(r.marketPricePerKgCentavos) },
        { label: 'Saving per kg', num: true, value: (r) => `${peso(r.saving)} (${r.marketPricePerKgCentavos ? percent(Math.round(r.saving * 10000 / r.marketPricePerKgCentavos)) : ''})` }] }],
    };
  },
};
