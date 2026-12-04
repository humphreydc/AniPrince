// Shared pieces for the Farmers, Customers and Staff pages: account creation with a temporary
// password (a second Firebase app instance keeps the staff member signed in), and activity lists.
import { collection, getDocs, query, where } from 'firebase/firestore';
import { h, clear, field, select, openModal, dataTable, badge, errorText } from '../ui/dom.js';
import { createAuthAccount } from '../firebase.js';
import { dateTime } from '../domain/core.js';

export function tempPassword() {
  const words = ['Palay', 'Mangga', 'Kalabaw', 'Gulay', 'Sampaguita', 'Niyog', 'Saging', 'Kamote', 'Talong', 'Ampalaya'];
  const a = new Uint32Array(3);
  crypto.getRandomValues(a);
  return `${words[a[0] % words.length]}-${words[a[1] % words.length]}-${1000 + (a[2] % 9000)}`;
}

/**
 * Creates the sign-in account, then the profile. If the profile write fails after the account was
 * created, the dialog says so and shows the uid, so the profile can be retried or made in the Console.
 */
export async function createAccount(ctx, { email, password, profile }) {
  const mail = email.trim().toLowerCase();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(mail)) throw Object.assign(new Error('Enter a valid email address.'), { name: 'UserError' });
  if (password.length < 8) throw Object.assign(new Error('The temporary password needs at least 8 characters.'), { name: 'UserError' });
  const uid = await createAuthAccount(mail, password);
  try {
    await ctx.api.createProfile(uid, { ...profile, email: mail });
  } catch (e) {
    throw Object.assign(new Error(`The sign-in account was created (UID ${uid}) but its profile could not be saved: ${errorText(e)} Create users/${uid} in the Firebase Console, or contact support.`), { name: 'UserError' });
  }
  return uid;
}

export function credentialsNotice(email, password, where) {
  openModal({
    title: 'Account created',
    body: [h('p', `Give these to the person. They will be asked to choose their own password the first time they sign in ${where}.`),
      h('dl', { class: 'kv' }, h('dt', 'Email'), h('dd', { class: 'mono' }, email), h('dt', 'Temporary password'), h('dd', { class: 'mono' }, password)),
      h('p', { class: 'muted small' }, 'A verification email was also sent. The temporary password is not stored anywhere; write it down now.')],
    actions: [{ label: 'Done' }],
  });
}

export function activeBadge(u) {
  return u.active === false ? badge('Deactivated', 'b-red') : badge('Active', 'b-green');
}

/** Recent actions a staff member took (audit log). */
export function activityTable(ctx, uid) {
  const box = h('div', h('p', { class: 'muted' }, 'Loading…'));
  getDocs(query(collection(ctx.db, 'auditLogs'), where('by', '==', uid))).then((s) => {
    const rows = s.docs.map((d) => d.data()).sort((a, b) => (b.at?.seconds ?? 0) - (a.at?.seconds ?? 0));
    const t = dataTable({ rows, pageSize: 15, empty: 'No recorded actions yet.',
      search: { placeholder: 'Search actions', text: (r) => `${r.action} ${r.target} ${r.orderNo ?? ''}` },
      columns: [
        { key: 'at', label: 'When', render: (r) => dateTime(r.at) },
        { key: 'a', label: 'Action', render: (r) => r.action.replaceAll('_', ' ').toLowerCase() },
        { key: 't', label: 'Record', render: (r) => r.orderNo ?? r.target },
        { key: 'd', label: 'Details', render: (r) => h('span', { class: 'small muted' }, summarize(r.after)) },
      ] });
    clear(box, t.searchBox, t.el);
  }).catch((e) => clear(box, h('p', { class: 'banner error' }, errorText(e))));
  return box;
}

function summarize(obj) {
  if (!obj || typeof obj !== 'object') return '';
  return Object.entries(obj).slice(0, 4).map(([k, v]) => `${k}: ${typeof v === 'object' ? JSON.stringify(v) : v}`).join(' · ');
}

export { field, select };
