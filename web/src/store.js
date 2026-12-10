// Live data shared by every page. Each collection is watched with a real-time listener once staff
// sign in, so a new order from the app shows up on every open page within a second or two.
// Queries use at most one equality filter or one orderBy, so no composite indexes are needed.
import { collection, collectionGroup, doc, limit, onSnapshot, orderBy, query, where } from 'firebase/firestore';
import { DEFAULT_SETTINGS } from './domain/core.js';

const ORDER_WINDOW = 1000; // newest orders kept live; older ones are loaded on the Reports page

export const store = {
  settings: { ...DEFAULT_SETTINGS, saved: false },
  products: [],
  orders: [],
  users: [],
  reviews: [],
  communityPosts: [],
  communityReports: [],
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
  watch('products', collection(db, 'products'), rows);
  watch('orders', query(collection(db, 'orders'), orderBy('placedAt', 'desc'), limit(ORDER_WINDOW)), rows);
  watch('users', collection(db, 'users'), rows);
  // Product reviews (products/{id}/reviews/{buyerUid}); productId comes from the path.
  watch('reviews', collectionGroup(db, 'reviews'),
    (snap) => snap.docs.map((d) => ({ id: d.id, productId: d.ref.parent.parent?.id, ...d.data() })));
  // Community board (public website): newest posts and open reports.
  watch('communityPosts', query(collection(db, 'communityPosts'), orderBy('createdAt', 'desc'), limit(300)), rows);
  watch('communityReports', query(collection(db, 'communityReports'), orderBy('createdAt', 'desc'), limit(300)), rows);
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

/** Average rating and count for one product, from store.reviews. */
export function ratingOf(productId) {
  const list = store.reviews.filter((r) => r.productId === productId);
  const avg = list.length ? list.reduce((s, r) => s + (r.rating ?? 0), 0) / list.length : 0;
  return { avg, count: list.length };
}
