// Donations: gifts to AniPrince farmers that customers pay through HitPay in the app. The payment
// server writes donations/{id} (PENDING, then PAID with a DR- receipt); staff only read them here.
import { collection, onSnapshot } from 'firebase/firestore';
import { h, clear, pageHead, dataTable, openModal, badge, download, errorText } from '../ui/dom.js';
import { dateTime, donationSummary, manilaDate, peso, toCsv, toDate } from '../domain/core.js';

const TABS = [
  ['donors', 'By donor'],
  ['all', 'Every donation'],
];

let tab = 'donors';

export function render(root, ctx) {
  let donations = [];
  let loaded = false;
  let failure = null;

  const tiles = h('div', { class: 'tiles' });
  const tabs = h('div', { class: 'tabs' });
  const help = h('p', { class: 'muted small', style: 'padding:12px 18px 0' });
  const status = h('div');
  const head = h('div', { class: 'card-head' });
  const body = h('div');

  const donorTable = dataTable({
    search: { placeholder: 'Donor name', text: (d) => d.donorName },
    empty: 'No completed donations yet.',
    sort: { key: 'total', dir: -1 },
    onRow: (d) => donorDetail(d, donations),
    columns: [
      { key: 'rank', label: '#', render: (d) => h('span', { class: 'muted' }, summary().donors.indexOf(d) + 1) },
      { key: 'name', label: 'Donor', sort: (d) => d.donorName.toLowerCase(), render: (d) => [h('b', d.donorName || 'Unnamed donor'), h('span', { class: 'sub' }, `Since ${day(d.firstAt)}`)] },
      { key: 'count', label: 'Donations', num: true, sort: (d) => d.count, render: (d) => d.count },
      { key: 'largest', label: 'Largest gift', num: true, sort: (d) => d.largestCentavos, render: (d) => peso(d.largestCentavos) },
      { key: 'last', label: 'Last gave', sort: (d) => d.lastAt, render: (d) => day(d.lastAt) },
      { key: 'total', label: 'Total given', num: true, sort: (d) => d.totalCentavos, render: (d) => h('b', peso(d.totalCentavos)) },
    ],
  });

  const allTable = dataTable({
    search: { placeholder: 'Donor, receipt or message', text: (d) => `${d.donorName ?? ''} ${d.receiptNo ?? ''} ${d.message ?? ''}` },
    empty: 'No donations yet.',
    sort: { key: 'when', dir: -1 },
    columns: [
      { key: 'when', label: 'Date', sort: (d) => when(d), render: (d) => [dateTime(d.paidAt ?? d.createdAt), h('span', { class: 'sub mono' }, d.receiptNo ?? '')] },
      { key: 'name', label: 'Donor', sort: (d) => (d.donorName ?? '').toLowerCase(), render: (d) => h('b', d.donorName || 'Unnamed donor') },
      { key: 'msg', label: 'Message', render: (d) => (d.message ? h('span', { class: 'quote' }, d.message) : h('span', { class: 'muted' }, '—')) },
      { key: 'st', label: 'Status', render: (d) => donationBadge(d.status) },
      { key: 'amt', label: 'Amount', num: true, sort: (d) => d.amountCentavos ?? 0, render: (d) => h('b', peso(d.amountCentavos ?? 0)) },
    ],
  });

  const exportBtn = h('button', { class: 'secondary', onclick: () => exportCsv() }, 'Export CSV');
  root.append(pageHead('Donations', 'Gifts to AniPrince farmers from customers in the app, paid online through HitPay. Totals count completed payments only.', exportBtn),
    status, tiles, h('div', { class: 'card', style: 'margin-top:16px' }, tabs, help, head, body));

  let cached = null;
  function summary() { return cached ?? (cached = donationSummary(donations)); }

  function draw() {
    cached = null;
    const s = summary();
    if (failure) {
      clear(status, h('div', { class: 'banner error' }, `Donations could not load: ${errorText(failure)}. Check that the latest firestore.rules is deployed.`));
    } else {
      clear(status, loaded ? null : h('p', { class: 'muted' }, 'Loading…'));
    }
    const top = s.donors[0];
    clear(tiles,
      tile('Total donated', peso(s.totalCentavos), `${s.paidCount} completed donation${s.paidCount === 1 ? '' : 's'}${s.pendingCount ? ` · ${s.pendingCount} waiting for HitPay` : ''}`),
      tile('Donors', s.donorCount, s.donorCount === 1 ? 'person has given' : 'people have given'),
      tile('Average gift', peso(s.averageCentavos), 'Per completed donation'),
      tile('Top donor', top ? top.donorName || 'Unnamed donor' : '—', top ? `${peso(top.totalCentavos)} in ${top.count} gift${top.count === 1 ? '' : 's'}` : 'No donations yet'));
    clear(tabs, TABS.map(([id, label]) => h('button', { type: 'button', class: tab === id ? 'active' : '', onclick: () => { tab = id; draw(); } },
      label, h('span', { class: 'pill' }, id === 'donors' ? s.donorCount : donations.length))));
    help.textContent = tab === 'donors'
      ? 'Everyone who has given, largest total first. Open a donor to see each of their gifts.'
      : 'Each donation, newest first, including ones still waiting for HitPay to confirm payment.';
    const table = tab === 'donors' ? donorTable : allTable;
    clear(head, table.searchBox);
    clear(body, table.el);
    donorTable.update(s.donors);
    allTable.update(donations);
  }

  function exportCsv() {
    const s = summary();
    const donorCsv = toCsv(s.donors, [
      { label: 'Donor', value: (d) => d.donorName },
      { label: 'Donations', value: (d) => d.count },
      { label: 'Total given (PHP)', value: (d) => (d.totalCentavos / 100).toFixed(2) },
      { label: 'Largest gift (PHP)', value: (d) => (d.largestCentavos / 100).toFixed(2) },
      { label: 'First gave', value: (d) => day(d.firstAt) },
      { label: 'Last gave', value: (d) => day(d.lastAt) },
    ]).replace(/^﻿/, '');
    const paid = donations.filter((d) => d.status === 'PAID').sort((a, b) => when(b) - when(a));
    const listCsv = toCsv(paid, [
      { label: 'Date', value: (d) => dateTime(d.paidAt ?? d.createdAt) },
      { label: 'Receipt', value: (d) => d.receiptNo ?? '' },
      { label: 'Donor', value: (d) => d.donorName ?? '' },
      { label: 'Amount (PHP)', value: (d) => ((d.amountCentavos ?? 0) / 100).toFixed(2) },
      { label: 'Message', value: (d) => d.message ?? '' },
    ]).replace(/^﻿/, '');
    download(`aniprince-donations-${manilaDate()}.csv`,
      `﻿Donations as of ${manilaDate()}\r\nTotal donated (PHP),${(s.totalCentavos / 100).toFixed(2)}\r\nDonors,${s.donorCount}\r\nCompleted donations,${s.paidCount}\r\n\r\nBy donor\r\n${donorCsv}\r\nEvery completed donation\r\n${listCsv}`);
  }

  draw();
  const off = onSnapshot(collection(ctx.db, 'donations'), (snap) => {
    donations = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    loaded = true;
    failure = null;
    draw();
  }, (err) => {
    console.error('donations', err);
    loaded = true;
    failure = err;
    draw();
  });
  return off;
}

function donorDetail(donor, donations) {
  const mine = donations
    .filter((d) => d.status === 'PAID' && (donor.donorId ? d.donorId === donor.donorId : d.donorName === donor.donorName))
    .sort((a, b) => when(b) - when(a));
  const t = dataTable({ rows: mine, pageSize: 10, empty: 'No completed donations.', columns: [
    { key: 'w', label: 'Date', render: (d) => dateTime(d.paidAt ?? d.createdAt) },
    { key: 'r', label: 'Receipt', render: (d) => h('span', { class: 'mono' }, d.receiptNo ?? '') },
    { key: 'm', label: 'Message', render: (d) => d.message || h('span', { class: 'muted' }, '—') },
    { key: 'a', label: 'Amount', num: true, render: (d) => peso(d.amountCentavos ?? 0) },
  ] });
  openModal({
    title: donor.donorName || 'Unnamed donor',
    subtitle: `${donor.count} donation${donor.count === 1 ? '' : 's'} since ${day(donor.firstAt)}`,
    wide: true,
    body: [h('div', { class: 'tiles' },
      tile('Total given', peso(donor.totalCentavos)),
      tile('Largest gift', peso(donor.largestCentavos)),
      tile('Last gave', day(donor.lastAt))), h('h3', 'Donations'), t.el],
    actions: [{ label: 'Close', class: 'secondary' }],
  });
}

function tile(label, value, sub, kind = '') {
  return h('div', { class: `tile ${kind}` }, h('span', { class: 'label' }, label), h('span', { class: 'value' }, value), sub ? h('span', { class: 'sub' }, sub) : null);
}

function donationBadge(st) {
  if (st === 'PAID') return badge('Paid', 'b-green');
  if (st === 'PENDING') return badge('Waiting for HitPay', 'b-gold');
  return badge(st ?? 'Unknown');
}

function when(d) { return toDate(d.paidAt ?? d.createdAt)?.getTime() ?? 0; }
function day(ms) {
  return ms ? new Date(ms).toLocaleDateString('en-PH', { timeZone: 'Asia/Manila', month: 'short', day: 'numeric', year: 'numeric' }) : '—';
}
