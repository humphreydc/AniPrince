// App shell: sign-in gate, sidebar, hash router, and the checks that run when staff open the site.
import './styles.css';
import * as F from 'firebase/firestore';
import { onAuthStateChanged, signOut, signInWithEmailAndPassword, sendPasswordResetEmail, updatePassword } from 'firebase/auth';
import { initFirebase } from './firebase.js';
import { makeApi } from './api/api.js';
import { startStore, stopStore, store, on } from './store.js';
import { h, clear, icon, toast, errorText, field } from './ui/dom.js';
import { overdue, peso } from './domain/core.js';

import * as dashboard from './pages/dashboard.js';
import * as receiving from './pages/receiving.js';
import * as products from './pages/products.js';
import * as orders from './pages/orders.js';
import * as order from './pages/order.js';
import * as payments from './pages/payments.js';
import * as unsold from './pages/unsold.js';
import * as payouts from './pages/payouts.js';
import * as donations from './pages/donations.js';
import * as farmers from './pages/farmers.js';
import * as customers from './pages/customers.js';
import * as reports from './pages/reports.js';
import * as settings from './pages/settings.js';
import * as staff from './pages/staff.js';
import * as couriers from './pages/couriers.js';
import * as reviews from './pages/reviews.js';
import * as community from './pages/community.js';

// Sections follow the usual commerce admin layout (see docs/TERMINOLOGY.md).
const NAV = [
  { group: 'Overview' },
  { path: 'dashboard', label: 'Dashboard', icon: 'dashboard', page: dashboard },
  { group: 'Sales' },
  { path: 'orders', label: 'Orders', icon: 'orders', page: orders, count: () => store.orders.filter((o) => o.status === 'PENDING').length },
  { path: 'payments', label: 'Payments & refunds', icon: 'payments', page: payments,
    count: () => store.orders.filter((o) => o.paymentStatus === 'REFUND_PENDING').length },
  { group: 'Inventory' },
  { path: 'receiving', label: 'Receiving', icon: 'intake', page: receiving },
  { path: 'products', label: 'Products', icon: 'products', page: products },
  { path: 'unsold', label: 'Expiring stock', icon: 'unsold', page: unsold },
  { group: 'Finance' },
  { path: 'payouts', label: 'Payouts', icon: 'payouts', page: payouts },
  { path: 'donations', label: 'Donations', icon: 'donations', page: donations },
  { group: 'People' },
  { path: 'farmers', label: 'Farmers', icon: 'farmers', page: farmers },
  { path: 'customers', label: 'Customers', icon: 'customers', page: customers },
  { path: 'couriers', label: 'Couriers', icon: 'couriers', page: couriers },
  { group: 'Engagement' },
  { path: 'reviews', label: 'Reviews', icon: 'reviews', page: reviews },
  { path: 'community', label: 'Community', icon: 'community', page: community, count: () => store.communityReports.length },
  { group: 'Analytics' },
  { path: 'reports', label: 'Reports', icon: 'reports', page: reports },
  { group: 'Administration', admin: true },
  { path: 'settings', label: 'Settings', icon: 'settings', page: settings, admin: true },
  { path: 'staff', label: 'Staff accounts', icon: 'staff', page: staff, admin: true },
];

const appEl = document.getElementById('app');
let ctx = null;
let cleanup = null;
let expiryTimer = null;

async function boot() {
  let fb;
  try {
    fb = await initFirebase();
  } catch (e) {
    clear(appEl, h('div', { class: 'boot' }, h('img', { src: 'logo.png', width: 88, height: 72, alt: '' }),
      h('p', { class: 'banner error' }, e.message)));
    return;
  }
  onAuthStateChanged(fb.auth, async (user) => {
    stopStore();
    clearInterval(expiryTimer);
    ctx = null;
    if (!user) { showLogin(fb); return; }
    try {
      const snap = await F.getDoc(F.doc(fb.db, 'users', user.uid));
      const p = snap.exists() ? snap.data() : null;
      if (!p || !['STAFF', 'ADMIN'].includes(p.role)) {
        showLogin(fb, { error: 'This account is not a staff account. Farmers, couriers and customers use the AniPrince app.', uid: user.uid });
        await signOut(fb.auth);
        return;
      }
      if (p.active === false) {
        showLogin(fb, { error: 'This account has been deactivated. Ask the co-op admin.' });
        await signOut(fb.auth);
        return;
      }
      const me = { uid: user.uid, name: p.fullName, role: p.role, email: user.email, mustChangePassword: p.mustChangePassword === true };
      ctx = { ...fb, me, F, api: makeApi(F, fb.db, () => ctx?.me) };
      if (me.mustChangePassword) { showPasswordChange(fb, user); return; }
      startApp();
    } catch (e) {
      console.error(e);
      showLogin(fb, { error: errorText(e), uid: user.uid });
      await signOut(fb.auth);
    }
  });
}

// ------------------------------------------------------------------ sign-in

function showLogin(fb, { error, uid } = {}) {
  const email = h('input', { type: 'email', autocomplete: 'username', required: true });
  const password = h('input', { type: 'password', autocomplete: 'current-password', required: true });
  const msg = h('div', error ? { class: 'banner error' } : { class: 'hidden' }, error ?? '',
    uid ? h('div', { class: 'small', style: 'margin-top:6px' }, 'Account UID: ', h('span', { class: 'mono' }, uid)) : null);
  const submit = h('button', { type: 'submit' }, 'Sign in');
  const form = h('form', {
    onsubmit: async (e) => {
      e.preventDefault();
      submit.disabled = true;
      submit.textContent = 'Signing in…';
      try {
        await signInWithEmailAndPassword(fb.auth, email.value.trim(), password.value);
      } catch (err) {
        msg.className = 'banner error';
        msg.textContent = errorText(err);
        submit.disabled = false;
        submit.textContent = 'Sign in';
      }
    },
  },
  h('div', { class: 'login-head' }, h('h1', 'Staff sign-in'), h('p', { class: 'muted' }, 'For co-op staff and admins.')),
  msg, field('Email', email), field('Password', password), submit,
  h('button', { type: 'button', class: 'link', onclick: async () => {
    if (!email.value.trim()) { msg.className = 'banner info'; msg.textContent = 'Type your email first, then tap Forgot password.'; return; }
    try { await sendPasswordResetEmail(fb.auth, email.value.trim()); } catch { /* same message either way */ }
    msg.className = 'banner ok';
    msg.textContent = 'If that email has an account, a password reset link is on its way.';
  } }, 'Forgot password?'));
  clear(appEl, h('div', { class: 'login' },
    h('div', { class: 'hero' }, h('div', h('img', { src: 'logo.png', alt: 'AniPrince' }),
      h('h1', 'AniPrince Cooperative'), h('p', 'Receiving, products, orders, payments and farmer payouts, in one place. Everything you do here shows up in the AniPrince app right away.'))),
    h('div', { class: 'panel' }, form)));
  setTimeout(() => email.focus(), 30);
}

function showPasswordChange(fb, user) {
  const p1 = h('input', { type: 'password', autocomplete: 'new-password', minlength: 8 });
  const p2 = h('input', { type: 'password', autocomplete: 'new-password', minlength: 8 });
  const msg = h('div', { class: 'banner info' }, 'You signed in with a temporary password. Choose your own to continue.');
  const submit = h('button', { type: 'submit' }, 'Save password');
  clear(appEl, h('div', { class: 'login' },
    h('div', { class: 'hero' }, h('div', h('img', { src: 'logo.png', alt: 'AniPrince' }), h('h1', `Welcome, ${ctx.me.name}`))),
    h('div', { class: 'panel' }, h('form', {
      onsubmit: async (e) => {
        e.preventDefault();
        if (p1.value.length < 8) { msg.className = 'banner error'; msg.textContent = 'Use at least 8 characters.'; return; }
        if (p1.value !== p2.value) { msg.className = 'banner error'; msg.textContent = 'The two passwords are different.'; return; }
        submit.disabled = true;
        try {
          await updatePassword(user, p1.value);
          await F.updateDoc(F.doc(fb.db, 'users', user.uid), { mustChangePassword: false, updatedAt: F.serverTimestamp() });
          ctx.me.mustChangePassword = false;
          toast('Password saved.');
          startApp();
        } catch (err) {
          msg.className = 'banner error';
          msg.textContent = errorText(err);
          submit.disabled = false;
        }
      },
    }, h('h1', 'Set your password'), msg, field('New password', p1, 'At least 8 characters'), field('Repeat it', p2), submit,
    h('button', { type: 'button', class: 'link', onclick: () => signOut(fb.auth) }, 'Sign out')))));
}

// ------------------------------------------------------------------ shell and routing

let navEl;
let contentEl;
let shellEl;

function startApp() {
  startStore(ctx.db);
  watchCourierUpdates();
  const isAdmin = ctx.me.role === 'ADMIN';
  navEl = h('nav', { class: 'nav' });
  contentEl = h('main', { class: 'content', id: 'content' });
  shellEl = h('div', { class: 'shell' },
    h('aside', { class: 'sidebar' },
      h('div', { class: 'brand' }, h('img', { src: 'logo.png', alt: '' }), h('div', h('b', 'AniPrince'), h('span', 'Staff website'))),
      navEl,
      h('div', { class: 'me' }, h('b', ctx.me.name), h('span', `${isAdmin ? 'Admin' : 'Staff'} · ${ctx.me.email ?? ''}`),
        h('button', { class: 'secondary small', onclick: () => signOut(ctx.auth) }, 'Sign out'))),
    h('div', { class: 'main' },
      h('div', { class: 'topbar' }, h('button', { class: 'ghost', style: 'color:#fff', 'aria-label': 'Menu', onclick: () => shellEl.classList.toggle('nav-open') }, icon('menu')),
        h('img', { src: 'logo.png', alt: '' }), h('b', 'AniPrince')),
      contentEl));
  clear(appEl, shellEl);
  drawNav();
  on('orders', drawNav);
  on('communityReports', drawNav);
  route();
  runOpeningChecks();
  expiryTimer = setInterval(runOpeningChecks, 5 * 60 * 1000);
}

function drawNav() {
  if (!ctx || !navEl) return;
  const current = location.hash.replace(/^#\/?/, '').split('/')[0] || 'dashboard';
  const isAdmin = ctx.me.role === 'ADMIN';
  clear(navEl, NAV.filter((n) => !n.admin || isAdmin).map((n) => {
    if (n.group) return h('div', { class: 'nav-group' }, n.group);
    const c = n.count?.() ?? 0;
    return h('a', { href: `#/${n.path}`, class: current === n.path || (current === 'order' && n.path === 'orders') ? 'active' : '' },
      icon(n.icon), n.label, c ? h('span', { class: 'count' }, c) : null);
  }));
}

function route() {
  if (!ctx) return;
  const [path, ...params] = (location.hash.replace(/^#\/?/, '') || 'dashboard').split('/');
  const isAdmin = ctx.me.role === 'ADMIN';
  let entry = path === 'order' ? { page: order } : NAV.find((n) => n.path === path && n.page);
  if (!entry || (entry.admin && !isAdmin)) entry = NAV.find((n) => n.path === 'dashboard');
  try { cleanup?.(); } catch { /* ignore */ }
  cleanup = null;
  shellEl?.classList.remove('nav-open');
  clear(contentEl);
  window.scrollTo(0, 0);
  try {
    cleanup = entry.page.render(contentEl, ctx, params.map(decodeURIComponent)) ?? null;
  } catch (e) {
    console.error(e);
    clear(contentEl, h('div', { class: 'banner error' }, `This page could not open: ${errorText(e)}`));
  }
  drawNav();
}

window.addEventListener('hashchange', route);

// Time-based checks run when staff open the website, because the free plan has no scheduled jobs:
// pending orders past the time limit are cancelled and their stock goes back on sale.
let checking = false;
async function runOpeningChecks() {
  if (!ctx || checking) return;
  checking = true;
  try {
    await waitFor(['orders', 'settings']);
    const late = overdue(store.orders, store.settings.pendingLimitHours ?? 24);
    if (late.length) {
      const n = await ctx.api.expireOverdue(late, store.settings.pendingLimitHours ?? 24);
      if (n) toast(`${n} pending order${n === 1 ? ' was' : 's were'} past the ${store.settings.pendingLimitHours}-hour limit and cancelled.`, 'ok');
    }
  } catch (e) {
    console.error(e);
  } finally {
    checking = false;
  }
}

export function waitFor(keys) {
  return new Promise((resolve) => {
    const check = () => keys.every((k) => store.ready.has(k));
    if (check()) { resolve(); return; }
    const off = on('*', () => { if (check()) { off(); resolve(); } });
  });
}

boot();

// Staff hear about courier progress as it happens: a short note whenever a courier picks up,
// delivers (and collects cash), or can't deliver an order. Nothing for staff to do until the end.
let courierSeen = null;
let courierOff = null;
function watchCourierUpdates() {
  courierOff?.();
  courierSeen = null;
  courierOff = on('orders', (orders) => {
    const now = new Map(orders.filter((o) => o.courierId).map((o) => [o.id, `${o.deliveryStatus}|${o.paymentStatus}|${o.deliveryAttempt ?? 1}`]));
    if (courierSeen) {
      for (const o of orders) {
        if (!o.courierId || !courierSeen.has(o.id) || courierSeen.get(o.id) === now.get(o.id)) continue;
        const who = o.courierName ?? 'The courier';
        const before = courierSeen.get(o.id).split('|');
        const text = o.deliveryStatus === 'PICKED_UP' && (before[0] !== 'PICKED_UP' || before[2] !== String(o.deliveryAttempt ?? 1))
          ? `${who} picked up ${o.orderNo}. It is on its way${(o.deliveryAttempt ?? 1) > 1 ? ` (attempt ${o.deliveryAttempt})` : ''}.`
          : o.deliveryStatus === 'DELIVERED' && o.paymentMethod === 'CASH' && o.paymentStatus === 'PAID' && before[1] !== 'PAID'
            ? `${who} delivered ${o.orderNo} and collected ${peso(o.totalCentavos)} cash on delivery.`
            : o.deliveryStatus === 'DELIVERED' && before[0] !== 'DELIVERED' ? `${who} delivered ${o.orderNo}.`
              : o.deliveryStatus === 'FAILED' && before[0] !== 'FAILED' ? `${who} couldn't deliver ${o.orderNo}: ${o.deliveryNote ?? ''}` : null;
        if (text) toast(text, o.deliveryStatus === 'FAILED' ? 'error' : 'ok');
      }
    }
    courierSeen = now;
  });
}
