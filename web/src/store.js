// Live data shared by every page. Each collection is watched with a real-time listener once staff
// sign in, so a new order from the app shows up on every open page within a second or two.
// Queries use at most one equality filter or one orderBy, so no composite indexes are needed.
import { collection, doc, limit, onSnapshot, orderBy, query, where } from 'firebase/firestore';
import { DEFAULT_SETTINGS } from './domain/core.js';

const ORDER_WINDOW = 1000; // newest orders kept live; older ones are loaded on the Reports page

export const store = {
  settings: { ...DEFAULT_SETTINGS, saved: false },
  gcashQr: null,
  products: [],
  orders: [],
  users: [],
  unpaidSales: [],
  ready: new Set(),
  errors: {},
};

const listeners = new Map();
const unsubs = [];

export function on(key, fn) {
  if (!listeners.has(key)) listeners.set(key, new Set());
  listeners.get(key).add(fn);
  return () => listeners.get(key)?.delete(fn);
}

function emit(key) {
  store.ready.add(key);
  for (const fn of listeners.get(key) ?? []) {
    try { fn(store[key]); } catch (e) { console.error(e); }
  }
  for (const fn of listeners.get('*') ?? []) {
    try { fn(key); } catch (e) { console.error(e); }
  }
}

const rows = (snap) => snap.docs.map((d) => ({ id: d.id, ...d.data() }));

function watch(key, ref, map) {
  unsubs.push(onSnapshot(ref, (snap) => {
    store[key] = map(snap);
    delete store.errors[key];
    emit(key);
  }, (err) => {
    console.error(`listener ${key}`, err);
    store.errors[key] = err;
    emit(key);
  }));
}

export function startStore(db) {
  stopStore();
  watch('settings', doc(db, 'settings', 'main'),
    (s) => (s.exists() ? { ...DEFAULT_SETTINGS, ...s.data(), saved: true } : { ...DEFAULT_SETTINGS, saved: false }));
  watch('gcashQr', doc(db, 'settings', 'gcashQr'), (s) => (s.exists() ? s.data() : null));
  watch('products', collection(db, 'products'), rows);
  watch('orders', query(collection(db, 'orders'), orderBy('placedAt', 'desc'), limit(ORDER_WINDOW)), rows);
  watch('users', collection(db, 'users'), rows);
  watch('unpaidSales', query(collection(db, 'farmerSales'), where('payoutId', '==', null)), rows);
}

export function stopStore() {
  while (unsubs.length) unsubs.pop()();
  store.ready.clear();
}

export function farmers() {
  return store.users.filter((u) => u.role === 'FARMER').sort((a, b) => (a.fullName ?? '').localeCompare(b.fullName ?? ''));
}

export function userById(id) {
  return store.users.find((u) => u.id === id);
}

export function productById(id) {
  return store.products.find((p) => p.id === id);
}
