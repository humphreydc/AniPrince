// What the whole site shares: the signed-in person, their cart, unread notices, the product
// list and the co-op settings. Pages read `state` and call `onChange` to redraw.
import * as F from 'firebase/firestore';
import { onAuthStateChanged } from 'firebase/auth';
import { auth, db } from './firebase.js';

export const state = {
  ready: false,          // first auth answer arrived
  user: null,            // Firebase user
  profile: null,         // users/{uid}
  profileMissing: false, // signed in (e.g. Google) but no users/{uid} yet
  cart: new Map(),       // productId -> cart item
  cartReady: false,
  unread: 0,
  products: [],
  productsAt: 0,
  settings: null,
  holdRoute: false,      // set by sign-up/sign-in while they finish
};

const listeners = new Set();
export function onChange(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}
let pending = false;
function emit() {
  if (pending) return;
  pending = true;
  queueMicrotask(() => {
    pending = false;
    for (const fn of [...listeners]) {
      try {
        fn(state);
      } catch (e) {
        console.error(e);
      }
    }
  });
}

export const isBuyer = () => ['CUSTOMER', 'BUSINESS_BUYER'].includes(state.profile?.role) && state.profile?.active !== false;
export const isMember = () => !!state.profile && state.profile.active !== false
  && ['CUSTOMER', 'BUSINESS_BUYER', 'FARMER', 'STAFF', 'ADMIN'].includes(state.profile.role);
export const signedIn = () => !!state.user;

let unsubs = [];
function stopSession() {
  unsubs.forEach((u) => u());
  unsubs = [];
  state.profile = null;
  state.profileMissing = false;
  state.cart = new Map();
  state.cartReady = false;
  state.unread = 0;
  state.settings = null;
}

export function startStore() {
  onAuthStateChanged(auth, (user) => {
    stopSession();
    state.user = user;
    if (!user) {
      state.ready = true;
      emit();
      return;
    }
    let buyerListening = false;
    unsubs.push(F.onSnapshot(F.doc(db, 'users', user.uid), { includeMetadataChanges: true }, (snap) => {
      state.profile = snap.exists() ? { id: snap.id, ...snap.data() } : null;
      state.profileMissing = !snap.exists();
      // A new account's profile arrives a moment after the sign-in. The rules read it from the
      // server, so the cart and notices listen only once it is saved there.
      if (!buyerListening && isBuyer() && !snap.metadata.hasPendingWrites) {
        buyerListening = true;
        listenBuyer(user.uid);
      }
      state.ready = true;
      emit();
    }, (e) => {
      console.error(e);
      state.ready = true;
      emit();
    }));
  });
}

/** A listener that starts again (after 2, 4, 8… up to 60 seconds) when it fails, e.g. offline. */
function lasting(target, onNext) {
  let unsub = () => {};
  let timer = null;
  let wait = 2000;
  let stopped = false;
  const start = () => {
    unsub = F.onSnapshot(target, (snap) => {
      wait = 2000;
      onNext(snap);
    }, (e) => {
      console.warn('listener stopped, retrying', e?.code ?? e);
      if (stopped) return;
      timer = setTimeout(start, wait);
      wait = Math.min(wait * 2, 60_000);
    });
  };
  start();
  return () => {
    stopped = true;
    clearTimeout(timer);
    unsub();
  };
}

function listenBuyer(uid) {
  unsubs.push(lasting(F.collection(db, 'carts', uid, 'items'), (snap) => {
    state.cart = new Map(snap.docs.map((d) => [d.id, { id: d.id, ...d.data() }]));
    state.cartReady = true;
    emit();
  }));
  unsubs.push(lasting(F.query(F.collection(db, 'notifications'), F.where('userId', '==', uid), F.where('read', '==', false), F.limit(100)),
    (snap) => {
      state.unread = snap.size;
      emit();
    }));
}

/** Products on sale (status ACTIVE), read at most once a minute unless forced. */
export async function loadProducts(force = false) {
  if (!force && state.products.length && Date.now() - state.productsAt < 60_000) return state.products;
  const snap = await F.getDocs(F.query(F.collection(db, 'products'), F.where('status', '==', 'ACTIVE'), F.limit(500)));
  state.products = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
  state.productsAt = Date.now();
  emit();
  return state.products;
}

export async function loadProduct(id) {
  let snap;
  try {
    snap = await F.getDoc(F.doc(db, 'products', id));
  } catch (e) {
    if (e?.code === 'permission-denied') return null;   // archived: not for sale any more
    throw e;
  }
  if (!snap.exists()) return null;
  const p = { id: snap.id, ...snap.data() };
  const i = state.products.findIndex((x) => x.id === id);
  if (i >= 0) state.products[i] = p;
  return p;
}

/** settings/main (signed-in only). null when the co-op hasn't saved its settings yet. */
export async function loadSettings(force = false) {
  if (!state.user) return null;
  if (state.settings && !force) return state.settings;
  const snap = await F.getDoc(F.doc(db, 'settings', 'main'));
  state.settings = snap.exists() ? snap.data() : null;
  return state.settings;
}

export const touch = emit;
