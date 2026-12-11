// Couriers: delivery riders. Staff create their accounts here; couriers sign in to the AniPrince app,
// where they see only the deliveries handed to them (Orders > order > Courier).
import { h, pageHead, dataTable, openModal, confirmDialog, statusBadge, field, badge } from '../ui/dom.js';
import { store, on } from '../store.js';
import { dateTime, peso, toDate, courierLoad } from '../domain/core.js';
import { tempPassword, createAccount, credentialsNotice, activeBadge } from './accounts.js';
import { deliveryBadge } from './order.js';

const OPEN = ['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'];

export function render(root, ctx) {
  const mine = (id) => store.orders.filter((o) => o.courierId === id);
  const open = (id) => mine(id).filter((o) => OPEN.includes(o.status)).length;
  const load = (u) => courierLoad(store.orders, u.id);
  const table = dataTable({
    search: { placeholder: 'Name, email or phone', text: (u) => `${u.fullName} ${u.email ?? ''} ${u.phone ?? ''}` },
    empty: 'No couriers yet. Create one so you can hand delivery orders to them.',
    onRow: (u) => courierDetail(ctx, u),
    sort: { key: 'name', dir: 1 },
    columns: [
      { key: 'name', label: 'Courier', sort: (u) => u.fullName ?? '', render: (u) => h('b', u.fullName) },
      { key: 'contact', label: 'Contact', render: (u) => [u.phone ? h('a', { href: `tel:${u.phone}` }, u.phone) : '', h('span', { class: 'sub' }, u.email ?? '')] },
      { key: 'avail', label: 'Availability', sort: (u) => (u.active === false ? 99 : load(u).count), render: (u) => availability(u, load(u)) },
      { key: 'open', label: 'Ongoing', num: true, sort: (u) => load(u).count, render: (u) => load(u).count },
      { key: 'done', label: 'Delivered', num: true, render: (u) => mine(u.id).filter((o) => o.deliveryStatus === 'DELIVERED').length },
      { key: 'since', label: 'Created', sort: (u) => toDate(u.createdAt)?.getTime() ?? 0, render: (u) => dateTime(u.createdAt) },
      { key: 'st', label: 'Status', render: activeBadge },
    ],
  });
  const summary = h('div', { class: 'row', style: 'gap:8px;margin-bottom:12px' });
  root.append(pageHead('Couriers', 'Couriers deliver orders. They sign in to the AniPrince app and see the customer, contact number and address of each delivery you give them.',
    h('button', { onclick: () => newCourier(ctx) }, 'Create courier account')),
  summary, h('div', { class: 'card' }, h('div', { class: 'card-head' }, table.searchBox), table.el));
  const draw = () => {
    const all = store.users.filter((u) => u.role === 'COURIER');
    const active = all.filter((u) => u.active !== false);
    const busy = active.filter((u) => load(u).busy).length;
    summary.replaceChildren(badge(`${active.length - busy} available`, 'b-green'), badge(`${busy} on a delivery`, busy ? 'b-blue' : 'b-gray'));
    table.update(all);
  };
  draw();
  const offs = [on('users', draw), on('orders', draw)];
  return () => offs.forEach((o) => o());
}

function newCourier(ctx) {
  const name = h('input', { maxlength: 100 });
  const phone = h('input', { placeholder: '09171234567', maxlength: 13 });
  const email = h('input', { type: 'email' });
  const pass = h('input', { value: tempPassword() });
  openModal({
    title: 'Create courier account',
    body: [field('Full name', name), field('Mobile number', phone, 'Customers see it when their order is on the way'),
      field('Email (sign-in)', email), field('Temporary password', pass, 'They choose their own at first sign-in')],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: 'Create account',
      onClick: async () => {
        const err = (m) => Object.assign(new Error(m), { name: 'UserError' });
        if (!name.value.trim()) throw err('Enter the name.');
        const p = phone.value.replace(/[\s-]/g, '');
        if (!/^(09\d{9}|\+639\d{9})$/.test(p)) throw err('Enter a mobile number like 09171234567.');
        await createAccount(ctx, { email: email.value, password: pass.value, profile: { role: 'COURIER', fullName: name.value.trim(), phone: p } });
        credentialsNotice(email.value.trim().toLowerCase(), pass.value, 'to the AniPrince app');
      },
    }],
  });
}

function courierDetail(ctx, u) {
  const rows = store.orders.filter((o) => o.courierId === u.id);
  const list = dataTable({ rows, pageSize: 10, empty: 'No deliveries yet.', sort: { key: 'a', dir: -1 },
    onRow: (o) => { m.close(); location.hash = `#/order/${o.id}`; },
    columns: [
      { key: 'n', label: 'Order', render: (o) => [h('b', o.orderNo), h('span', { class: 'sub' }, o.deliveryAddress?.municipality ?? '')] },
      { key: 'a', label: 'Assigned', sort: (o) => toDate(o.courierAssignedAt)?.getTime() ?? 0, render: (o) => dateTime(o.courierAssignedAt) },
      { key: 't', label: 'Total', num: true, render: (o) => peso(o.totalCentavos) },
      { key: 's', label: 'Status', render: (o) => [statusBadge(o.status), ' ', deliveryBadge(o)] },
    ] });
  const toggle = h('button', { class: u.active === false ? '' : 'danger' }, u.active === false ? 'Reactivate' : 'Deactivate');
  const m = openModal({
    title: u.fullName, subtitle: `${u.email ?? ''} · ${u.phone ?? ''}`, wide: true,
    body: [h('div', { class: 'row' }, activeBadge(u)), h('h3', 'Deliveries'), list.el],
    actions: [{ label: 'Close', class: 'secondary' }],
  });
  m.modal.querySelector('footer').prepend(toggle);
  const openCount = rows.filter((o) => OPEN.includes(o.status)).length;
  toggle.addEventListener('click', () => confirmDialog({
    title: u.active === false ? 'Reactivate courier' : 'Deactivate courier', danger: u.active !== false,
    message: u.active === false ? `${u.fullName} will be able to sign in again.`
      : `${u.fullName} will no longer be able to sign in.${openCount ? ` They still have ${openCount} open deliver${openCount === 1 ? 'y' : 'ies'}; hand those to someone else.` : ''}`,
    confirm: u.active === false ? 'Reactivate' : 'Deactivate',
    onConfirm: async () => { await ctx.api.setActive(u.id, u.active === false, u); m.close(); }, success: 'Saved.',
  }));
}

/** Available (nothing ongoing), or busy: on the road now, or with deliveries waiting for pickup. */
export function availability(u, load) {
  if (u.active === false) return badge('Deactivated', 'b-gray');
  if (!load.busy) return badge('Available', 'b-green');
  const n = load.count === 1 ? '1 delivery' : `${load.count} deliveries`;
  return badge(load.onRoad ? `On the road · ${n}` : `Busy · ${n} to pick up`, load.onRoad ? 'b-blue' : 'b-gold');
}
