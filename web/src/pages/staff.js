// Staff accounts (ADMIN only, spec section 10) and each person's recent actions.
import { collection, getDocs, limit, orderBy, query } from 'firebase/firestore';
import { h, clear, pageHead, dataTable, openModal, field, select, confirmDialog, badge, errorText } from '../ui/dom.js';
import { store, on } from '../store.js';
import { dateTime } from '../domain/core.js';
import { tempPassword, createAccount, credentialsNotice, activeBadge, activityTable } from './accounts.js';

export function render(root, ctx) {
  const table = dataTable({
    search: { placeholder: 'Name or email', text: (u) => `${u.fullName} ${u.email}` },
    empty: 'No staff accounts.',
    onRow: (u) => staffDetail(ctx, u),
    columns: [
      { key: 'n', label: 'Name', render: (u) => [h('b', u.fullName), u.id === ctx.me.uid ? h('span', { class: 'sub' }, 'You') : null] },
      { key: 'e', label: 'Email', render: (u) => u.email ?? '' },
      { key: 'r', label: 'Role', render: (u) => (u.role === 'ADMIN' ? badge('Admin', 'b-gold') : badge('Staff', 'b-green')) },
      { key: 'c', label: 'Created', render: (u) => dateTime(u.createdAt) },
      { key: 's', label: 'Status', render: activeBadge },
    ],
  });
  const audit = h('div', { class: 'card' });
  root.append(pageHead('Staff accounts', 'Every staff member has their own login, and every action records who did it and when.',
    h('button', { onclick: () => newStaff(ctx) }, 'Create staff account')),
  h('div', { class: 'card' }, h('div', { class: 'card-head' }, table.searchBox), table.el), h('div', { style: 'height:18px' }), audit);
  const draw = () => table.update(store.users.filter((u) => u.role === 'STAFF' || u.role === 'ADMIN'));
  draw();
  loadAudit();
  async function loadAudit() {
    try {
      const rows = (await getDocs(query(collection(ctx.db, 'auditLogs'), orderBy('at', 'desc'), limit(500)))).docs.map((d) => d.data());
      const t = dataTable({ rows, empty: 'Nothing recorded yet.',
        search: { placeholder: 'Search the audit log', text: (r) => `${r.byName} ${r.action} ${r.target} ${r.orderNo ?? ''}` },
        columns: [
          { key: 'at', label: 'When', render: (r) => dateTime(r.at) },
          { key: 'by', label: 'Who', render: (r) => r.byName },
          { key: 'a', label: 'Action', render: (r) => r.action.replaceAll('_', ' ').toLowerCase() },
          { key: 't', label: 'Record', render: (r) => r.orderNo ?? r.target },
        ] });
      clear(audit, h('div', { class: 'card-head' }, h('h2', 'Audit log (latest 500)'), t.searchBox), t.el);
    } catch (e) {
      clear(audit, h('p', { class: 'empty' }, errorText(e)));
    }
  }
  return on('users', draw);
}

function newStaff(ctx) {
  const email = h('input', { type: 'email' });
  const name = h('input', { maxlength: 100 });
  const role = select([{ value: 'STAFF', label: 'Staff' }, { value: 'ADMIN', label: 'Admin (also settings and staff accounts)' }], 'STAFF');
  const pass = h('input', { value: tempPassword() });
  openModal({
    title: 'Create staff account',
    body: [field('Full name', name), field('Email (sign-in)', email), field('Role', role), field('Temporary password', pass, 'They choose their own at first sign-in')],
    actions: [{ label: 'Back', class: 'secondary' }, {
      label: 'Create account',
      onClick: async () => {
        if (!name.value.trim()) throw Object.assign(new Error('Enter the name.'), { name: 'UserError' });
        await createAccount(ctx, { email: email.value, password: pass.value, profile: { role: role.value, fullName: name.value.trim(), phone: null } });
        credentialsNotice(email.value.trim().toLowerCase(), pass.value, 'to this website');
      },
    }],
  });
}

function staffDetail(ctx, u) {
  const self = u.id === ctx.me.uid;
  const m = openModal({
    title: u.fullName, subtitle: `${u.email ?? ''} · ${u.role === 'ADMIN' ? 'Admin' : 'Staff'}`, wide: true,
    body: [h('div', { class: 'row' }, activeBadge(u), self ? h('span', { class: 'muted small' }, 'Nobody can change their own role or deactivate themselves.') : null),
      h('h3', 'Recent actions'), activityTable(ctx, u.id)],
    actions: self ? [{ label: 'Close', class: 'secondary' }] : [
      { label: u.role === 'ADMIN' ? 'Make staff' : 'Make admin', class: 'secondary', onClick: () => ctx.api.setStaffRole(u.id, u.role === 'ADMIN' ? 'STAFF' : 'ADMIN'), success: 'Role changed.' },
      { label: u.active === false ? 'Reactivate' : 'Deactivate', class: u.active === false ? '' : 'danger', closes: false,
        onClick: () => { confirmDialog({ title: u.active === false ? 'Reactivate' : 'Deactivate', danger: u.active !== false,
          message: u.active === false ? `${u.fullName} will be able to sign in again.` : `${u.fullName} will no longer be able to sign in. Their history stays.`,
          confirm: u.active === false ? 'Reactivate' : 'Deactivate', onConfirm: async () => { await ctx.api.setActive(u.id, u.active === false, u); m.close(); }, success: 'Saved.' }); return false; } },
      { label: 'Close', class: 'secondary' }],
  });
}
