// Customers: buyer accounts (spec section 10). Customers sign themselves up in the app.
import { collection, getDocs, query, where } from 'firebase/firestore';
import { h, pageHead, dataTable, openModal, confirmDialog, statusBadge, paymentBadge, badge, clear, errorText } from '../ui/dom.js';
import { store, on } from '../store.js';
import { dateTime, peso, toDate } from '../domain/core.js';
import { activeBadge } from './accounts.js';

export function render(root, ctx) {
  const table = dataTable({
    search: { placeholder: 'Name, business, email or phone', text: (u) => `${u.fullName} ${u.businessName ?? ''} ${u.email ?? ''} ${u.phone ?? ''}` },
    empty: 'No customers yet. Customers sign up in the AniPrince app.',
    onRow: (u) => customerDetail(ctx, u),
    sort: { key: 'name', dir: 1 },
    columns: [
      { key: 'name', label: 'Customer', sort: (u) => u.fullName ?? '', render: (u) => [h('b', u.fullName), u.isBusiness || u.role === 'BUSINESS_BUYER' ? [' ', badge('Business', 'b-blue')] : null, h('span', { class: 'sub' }, u.businessName ?? u.businessProfile?.businessName ?? '')] },
      { key: 'contact', label: 'Contact', render: (u) => [u.phone ?? '', h('span', { class: 'sub' }, u.email ?? '')] },
      { key: 'orders', label: 'Orders', num: true, sort: (u) => count(u.id), render: (u) => count(u.id) },
      { key: 'spent', label: 'Completed sales', num: true, render: (u) => peso(store.orders.filter((o) => o.buyerId === u.id && o.status === 'COMPLETED').reduce((s, o) => s + o.totalCentavos, 0)) },
      { key: 'since', label: 'Joined', sort: (u) => toDate(u.createdAt)?.getTime() ?? 0, render: (u) => dateTime(u.createdAt) },
      { key: 'st', label: 'Status', render: activeBadge },
    ],
  });
  const count = (id) => store.orders.filter((o) => o.buyerId === id).length;
  root.append(pageHead('Customers', 'Customers who signed up in the app. Deactivated accounts cannot sign in or order; their history stays.'),
    h('div', { class: 'card' }, h('div', { class: 'card-head' }, table.searchBox), table.el));
  const draw = () => table.update(store.users.filter((u) => u.role === 'CUSTOMER' || u.role === 'BUSINESS_BUYER'));
  draw();
  const offs = [on('users', draw), on('orders', draw)];
  return () => offs.forEach((o) => o());
}

function customerDetail(ctx, u) {
  const list = h('div', h('p', { class: 'muted' }, 'Loading orders…'));
  const toggle = h('button', { class: u.active === false ? '' : 'danger' }, u.active === false ? 'Reactivate' : 'Deactivate');
  const m = openModal({
    title: u.fullName, subtitle: `${u.email ?? ''} · ${u.phone ?? ''}`, wide: true,
    body: [h('div', { class: 'row' }, activeBadge(u), u.businessName ? badge(u.businessName, 'b-blue') : null), h('h3', 'Order history'), list],
    actions: [{ label: 'Close', class: 'secondary' }],
  });
  m.modal.querySelector('footer').prepend(toggle);
  toggle.addEventListener('click', () => confirmDialog({
    title: u.active === false ? 'Reactivate customer' : 'Deactivate customer', danger: u.active !== false,
    message: u.active === false ? `${u.fullName} will be able to sign in and order again.` : `${u.fullName} will not be able to sign in or order. Open orders stay as they are.`,
    confirm: u.active === false ? 'Reactivate' : 'Deactivate',
    onConfirm: async () => { await ctx.api.setActive(u.id, u.active === false, u); m.close(); }, success: 'Saved.',
  }));
  getDocs(query(collection(ctx.db, 'orders'), where('buyerId', '==', u.id))).then((s) => {
    const rows = s.docs.map((d) => ({ id: d.id, ...d.data() }));
    const t = dataTable({ rows, pageSize: 10, empty: 'No orders yet.', sort: { key: 'p', dir: -1 },
      onRow: (o) => { m.close(); location.hash = `#/order/${o.id}`; },
      columns: [
        { key: 'n', label: 'Order', render: (o) => o.orderNo },
        { key: 'p', label: 'Placed', sort: (o) => toDate(o.placedAt)?.getTime() ?? 0, render: (o) => dateTime(o.placedAt) },
        { key: 't', label: 'Total', num: true, render: (o) => peso(o.totalCentavos) },
        { key: 's', label: 'Status', render: (o) => [statusBadge(o.status), ' ', paymentBadge(o.paymentStatus)] },
      ] });
    clear(list, t.el);
  }).catch((e) => clear(list, h('p', { class: 'banner error' }, errorText(e))));
}
