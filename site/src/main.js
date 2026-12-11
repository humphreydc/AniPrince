// Site shell: header, footer, hash router, sign-in state. Pages live in pages/*.js and export
// render(view, { params, query }) which fills `view` and may return a cleanup function.
import './styles.css';
import { signOut } from 'firebase/auth';
import { initFirebase, auth } from './firebase.js';
import { startStore, state, onChange, isBuyer } from './store.js';
import { h, clear, icon, toast } from './dom.js';
import { t, getLang, setLang } from './i18n.js';
import { CONFIG } from './config.js';
import { initials } from './format.js';
import { go } from './nav.js';

import * as home from './pages/home.js';
import * as shop from './pages/shop.js';
import * as product from './pages/product.js';
import * as cart from './pages/cart.js';
import * as checkout from './pages/checkout.js';
import * as orders from './pages/orders.js';
import * as order from './pages/order.js';
import * as account from './pages/account.js';
import * as notices from './pages/notifications.js';
import * as community from './pages/community.js';
import * as post from './pages/post.js';
import * as donate from './pages/donate.js';
import * as authPages from './pages/auth.js';
import * as getApp from './pages/get-app.js';
import * as paymentReturn from './pages/payment-return.js';
import * as farmers from './pages/farmers.js';
import * as farmer from './pages/farmer.js';

// need: 'buyer' (signed-in customer), 'user' (any signed-in account), or nothing (public).
const ROUTES = [
  ['', home.render],
  ['how', home.render, { anchor: 'how' }],
  ['shop', shop.render],
  ['product/:id', product.render],
  ['farmers', farmers.render],
  ['farmer/:id', farmer.render],
  ['community', community.render],
  ['community/:id', post.render],
  ['app', getApp.render],
  ['login', authPages.login],
  ['register', authPages.register],
  ['forgot', authPages.forgot],
  ['finish-signup', authPages.finish, { need: 'auth' }],
  ['cart', cart.render, { need: 'buyer' }],
  ['checkout', checkout.render, { need: 'buyer' }],
  ['orders', orders.render, { need: 'buyer' }],
  ['orders/:id', order.render, { need: 'buyer' }],
  ['notifications', notices.render, { need: 'user' }],
  ['account', account.render, { need: 'user' }],
  ['donate', donate.render],
  ['payment-return', paymentReturn.render, { need: 'user' }],
];

const appEl = document.getElementById('app');
let headerEl;
let viewEl;
let cleanup = null;
let renderSeq = 0;
let menuOpen = false;

function parseHash() {
  const raw = location.hash.replace(/^#\/?/, '');
  const [path, qs = ''] = raw.split('?');
  return { path: path.replace(/\/+$/, ''), query: new URLSearchParams(qs) };
}

function match(path) {
  for (const [pattern, fn, opts = {}] of ROUTES) {
    const a = pattern.split('/');
    const b = path.split('/');
    if (pattern === '' ? path !== '' : a.length !== b.length) continue;
    const params = {};
    let ok = true;
    a.forEach((seg, i) => {
      if (seg.startsWith(':')) params[seg.slice(1)] = decodeURIComponent(b[i] ?? '');
      else if (seg !== b[i]) ok = false;
    });
    if (ok) return { fn, params, opts };
  }
  return null;
}


async function route() {
  const seq = ++renderSeq;
  menuOpen = false;
  drawHeader();
  if (cleanup) {
    try { cleanup(); } catch (e) { console.error(e); }
    cleanup = null;
  }
  const { path, query } = parseHash();
  const m = match(path);
  window.scrollTo({ top: 0 });
  if (!m) {
    clear(viewEl, notFound());
    document.title = `${t('notFoundTitle')} · AniPrince`;
    return;
  }
  // Signed-in Google users without a profile finish signing up first.
  if (state.user && state.profileMissing && path !== 'finish-signup') {
    go(`finish-signup?next=${encodeURIComponent(path)}`);
    return;
  }
  const need = m.opts.need;
  if (need && !state.user) {
    go(`login?next=${encodeURIComponent(location.hash.replace(/^#\/?/, ''))}`);
    return;
  }
  if (need === 'buyer' && !isBuyer()) {
    clear(viewEl, notForRole());
    return;
  }
  viewEl.setAttribute('aria-busy', 'true');
  try {
    const out = await m.fn(viewEl, { params: m.params, query, anchor: m.opts.anchor });
    if (seq !== renderSeq) {
      if (typeof out === 'function') out();
      return;
    }
    cleanup = typeof out === 'function' ? out : null;
  } catch (e) {
    console.error(e);
    if (seq === renderSeq) clear(viewEl, h('section', { class: 'wrap narrow empty-state' }, h('h1', t('errPageTitle')), h('p', { class: 'muted' }, t('errGeneric')),
      h('button', { class: 'btn primary', onclick: () => route() }, t('tryAgain'))));
  } finally {
    viewEl.removeAttribute('aria-busy');
  }
  if (seq === renderSeq) {
    viewEl.focus({ preventScroll: true });
  }
}

function notFound() {
  return h('section', { class: 'wrap narrow empty-state' },
    h('div', { class: 'empty-ic' }, icon('grass')),
    h('h1', t('notFoundTitle')), h('p', { class: 'muted' }, t('notFoundBody')),
    h('a', { class: 'btn primary', href: '#/' }, t('backHome')));
}

function notForRole() {
  const role = state.profile?.role;
  const msg = state.profile?.active === false ? t('errDeactivated')
    : role === 'FARMER' ? t('roleFarmerNote') : role === 'COURIER' ? t('roleCourierNote')
      : ['STAFF', 'ADMIN'].includes(role) ? t('roleStaffNote') : t('errCustomersOnly');
  return h('section', { class: 'wrap narrow empty-state' },
    h('div', { class: 'empty-ic' }, icon('info')),
    h('h1', t('roleTitle')), h('p', { class: 'muted' }, msg),
    h('div', { class: 'row center' },
      ['STAFF', 'ADMIN'].includes(role) ? h('a', { class: 'btn primary', href: CONFIG.adminUrl }, t('openAdmin')) : h('a', { class: 'btn primary', href: '#/app' }, t('getTheApp')),
      h('a', { class: 'btn ghost', href: '#/community' }, t('navCommunity'))));
}

// ------------------------------------------------------------------ header

function drawHeader() {
  const { path } = parseHash();
  const top = path.split('/')[0] === 'farmer' ? 'farmers' : path.split('/')[0];
  const link = (href, label, key) => h('a', { href, class: top === key ? 'active' : null, 'aria-current': top === key ? 'page' : null }, label);
  const nav = [
    link('#/shop', t('navShop'), 'shop'),
    link('#/how', t('navHow'), 'how'),
    link('#/farmers', t('navFarmers'), 'farmers'),
    link('#/community', t('navCommunity'), 'community'),
    link('#/donate', t('navDonate'), 'donate'),
  ];
  const langBtn = h('button', { type: 'button', class: 'lang', 'aria-label': t('language'), title: t('language'),
    onclick: () => { setLang(getLang() === 'en' ? 'tl' : 'en'); drawHeader(); drawFooter(); route(); } },
  icon('language'), h('span', getLang() === 'en' ? 'Tagalog' : 'English'));

  const right = [];
  if (state.user && state.profile) {
    if (isBuyer()) {
      const n = state.cart.size;
      right.push(h('a', { href: '#/cart', class: 'icon-btn badge-host', 'aria-label': t('cartCount', n), title: t('navCart') },
        icon('cart'), n ? h('span', { class: 'badge' }, String(n)) : null));
    }
    right.push(h('a', { href: '#/notifications', class: 'icon-btn badge-host', 'aria-label': t('unreadCount', state.unread), title: t('navNotifications') },
      icon('bell'), state.unread ? h('span', { class: 'badge' }, state.unread > 99 ? '99+' : String(state.unread)) : null));
    right.push(accountMenu());
  } else if (state.ready) {
    right.push(h('a', { href: '#/login', class: 'btn ghost sm hide-sm' }, t('signIn')));
    right.push(h('a', { href: '#/register', class: 'btn primary sm' }, t('join')));
  }

  clear(headerEl,
    h('div', { class: 'wrap head-row' },
      h('a', { href: '#/', class: 'brand', 'aria-label': t('homeLabel') },
        h('span', { class: 'brand-tile' }, h('img', { src: 'logo.png', alt: '', width: 34, height: 28 })),
        h('span', { class: 'brand-name' }, 'AniPrince')),
      h('nav', { class: 'main-nav', 'aria-label': t('mainNav') }, nav),
      h('div', { class: 'head-right' }, langBtn, right,
        h('button', { type: 'button', class: 'icon-btn menu-btn', 'aria-label': t('menu'), 'aria-expanded': String(menuOpen),
          onclick: () => { menuOpen = !menuOpen; drawHeader(); } }, icon(menuOpen ? 'close' : 'menu')))),
    menuOpen ? h('div', { class: 'drawer' }, h('nav', { class: 'wrap drawer-nav', 'aria-label': t('mainNav') }, nav,
      h('a', { href: '#/app' }, t('getTheApp')),
      state.user ? null : h('a', { href: '#/login' }, t('signIn')))) : null);
}

function accountMenu() {
  const p = state.profile;
  const menu = h('div', { class: 'menu', role: 'menu', hidden: true });
  const btn = h('button', { type: 'button', class: 'avatar-btn', 'aria-haspopup': 'menu', 'aria-expanded': 'false', 'aria-label': t('accountMenu') },
    h('span', { class: 'avatar' }, initials(p.fullName)));
  const close = () => { menu.hidden = true; btn.setAttribute('aria-expanded', 'false'); document.removeEventListener('click', outside); };
  const outside = (e) => { if (!menu.contains(e.target) && !btn.contains(e.target)) close(); };
  btn.addEventListener('click', () => {
    if (menu.hidden) {
      menu.hidden = false;
      btn.setAttribute('aria-expanded', 'true');
      setTimeout(() => document.addEventListener('click', outside), 0);
    } else close();
  });
  const item = (href, ic, label) => h('a', { href, role: 'menuitem', onclick: close }, icon(ic), label);
  menu.append(
    h('div', { class: 'menu-head' }, h('b', p.fullName), h('span', { class: 'muted small' }, state.user.email || p.phone || '')),
    isBuyer() ? item('#/orders', 'receipt', t('navOrders')) : null,
    isBuyer() ? item('#/cart', 'cart', t('navCart')) : null,
    item('#/account', 'person', t('navAccount')),
    ['STAFF', 'ADMIN'].includes(p.role) ? item(CONFIG.adminUrl, 'dashboard', t('openAdmin')) : null,
    h('button', { type: 'button', role: 'menuitem', onclick: async () => { close(); await signOut(auth); toast(t('signedOut')); go(''); } }, icon('logout'), t('signOut')));
  return h('div', { class: 'menu-host' }, btn, menu);
}

// ------------------------------------------------------------------ footer

let footerEl;
function drawFooter() {
  const year = new Date().getFullYear();
  clear(footerEl, h('div', { class: 'wrap foot-grid' },
    h('div', { class: 'foot-brand' },
      h('a', { href: '#/', class: 'brand' }, h('span', { class: 'brand-tile' }, h('img', { src: 'logo.png', alt: '', width: 34, height: 28 })),
        h('span', { class: 'brand-name' }, 'AniPrince')),
      h('p', t('footAbout'))),
    h('div', h('h3', t('footShop')),
      h('a', { href: '#/shop' }, t('navShop')), h('a', { href: '#/orders' }, t('navOrders')), h('a', { href: '#/cart' }, t('navCart')),
      h('a', { href: '#/donate' }, t('navDonate'))),
    h('div', h('h3', t('footCoop')),
      h('a', { href: '#/how' }, t('navHow')), h('a', { href: '#/farmers' }, t('navFarmers')), h('a', { href: '#/community' }, t('navCommunity')),
      h('a', { href: '#/app' }, t('getTheApp'))),
    h('div', h('h3', t('footStaff')),
      h('a', { href: CONFIG.adminUrl, class: 'admin-link' }, icon('lock'), t('adminLink')),
      h('p', { class: 'small' }, t('adminNote')),
      CONFIG.contactPhone ? h('a', { href: `tel:${CONFIG.contactPhone}` }, icon('phone'), CONFIG.contactPhone) : null,
      CONFIG.contactEmail ? h('a', { href: `mailto:${CONFIG.contactEmail}` }, icon('mail'), CONFIG.contactEmail) : null)),
  h('div', { class: 'wrap foot-base' }, h('span', `© ${year} AniPrince`), h('span', t('footMade'))));
}

// ------------------------------------------------------------------ boot

async function boot() {
  setLang(getLang());
  try {
    await initFirebase();
  } catch (e) {
    console.error(e);
    clear(appEl, h('div', { class: 'boot' }, h('img', { src: 'logo.png', alt: '', width: 88, height: 72 }), h('p', t('errSetup'))));
    return;
  }
  headerEl = h('header', { class: 'site-head' });
  viewEl = h('main', { id: 'main', tabindex: '-1' });
  footerEl = h('footer', { class: 'site-foot' });
  clear(appEl, h('a', { href: '#main', class: 'skip', onclick: (e) => { e.preventDefault(); viewEl.focus(); } }, t('skip')), headerEl, viewEl, footerEl);
  drawHeader();
  drawFooter();

  let lastUid;
  let lastRole;
  let lastMissing;
  startStore();
  onChange(() => {
    drawHeader();
    // Sign-up and sign-in pages hold the router while they finish (the account exists a moment
    // before its profile does); they move on themselves.
    if (!state.ready || state.holdRoute) return;
    const uid = state.user?.uid ?? null;
    const role = state.profile?.role ?? null;
    // A sign-in, sign-out or new profile changes what pages show: draw the page again.
    if (uid !== lastUid || role !== lastRole || state.profileMissing !== lastMissing) {
      const first = lastUid === undefined;
      lastUid = uid;
      lastRole = role;
      lastMissing = state.profileMissing;
      if (first || !document.querySelector('[data-keep-on-auth]')) route();
    }
  });
  window.addEventListener('hashchange', route);
  window.addEventListener('reroute', route);
  window.addEventListener('online', () => toast(t('backOnline')));
  window.addEventListener('offline', () => toast(t('offline'), 'error'));
}

boot();
