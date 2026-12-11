// The customer's writes, the same ones the Android app makes (OrderRepository, CartRepository,
// ReviewRepository on main), so firestore.rules accept them from either. Keep in step with
// firebase/rules-tests/buyer.js and the app's data/repo/Records.java.
import * as F from 'firebase/firestore';
import { db, auth } from '../firebase.js';
import { state } from '../store.js';
import { MAX_LINES_PER_ORDER } from '../config.js';
import { manilaDayKey, orderNo as makeOrderNo, planOrder, txnNo, clean, toDate } from '../format.js';
import { userError } from '../dom.js';
import { t } from '../i18n.js';

const { doc, collection, runTransaction, serverTimestamp, Timestamp } = F;

function me() {
  const u = auth.currentUser;
  if (!u || !state.profile) throw userError(t('errSignIn'));
  if (!['CUSTOMER', 'BUSINESS_BUYER'].includes(state.profile.role)) throw userError(t('errCustomersOnly'));
  if (state.profile.active === false) throw userError(t('errDeactivated'));
  return { uid: u.uid, profile: state.profile };
}

const cartRef = (uid, productId) => doc(db, 'carts', uid, 'items', productId);

// ------------------------------------------------------------------ cart

/** Adds the product, or sets its quantity, in whole units. */
export async function putInCart(product, unitsWanted) {
  const { uid } = me();
  const q = Math.round(Number(unitsWanted)) * 100;
  if (!Number.isInteger(q) || q < (product.minOrderHundredths || 100)) throw userError(t('errMinQty', Math.floor((product.minOrderHundredths || 100) / 100)));
  if (product.farmerId === uid) throw userError(t('errOwnProduct'));
  const fresh = (await F.getDoc(doc(db, 'products', product.id))).data();
  if (!fresh || fresh.status !== 'ACTIVE') throw userError(t('errNoLongerSold', product.name));
  if (q > fresh.availableHundredths) throw userError(t('errOnlyLeft', Math.floor(fresh.availableHundredths / 100)));
  const existing = state.cart.get(product.id);
  if (!existing && state.cart.size >= MAX_LINES_PER_ORDER) throw userError(t('errCartFull', MAX_LINES_PER_ORDER));
  await F.setDoc(cartRef(uid, product.id), {
    productId: product.id, farmerId: fresh.farmerId, quantityHundredths: q,
    addedAt: existing?.addedAt ?? serverTimestamp(), updatedAt: serverTimestamp(),
  });
}

export async function removeFromCart(productId) {
  const { uid } = me();
  await F.deleteDoc(cartRef(uid, productId));
}

// ------------------------------------------------------------------ checkout

/**
 * Places one order for the chosen cart lines (like the app's checkout): prices, stock and settings
 * are read again inside the transaction, stock is reserved, the OR- receipt number is taken, the
 * order and its ORDER_PLACED record are written together. Then the cart lines are removed.
 * Returns { orderId, orderNo, receiptNo, totalCentavos }.
 */
export async function checkout({ productIds, fulfillment, addressId, paymentMethod, note }) {
  const { uid } = me();
  if (!['DELIVERY', 'PICKUP'].includes(fulfillment)) throw userError(t('errChooseFulfillment'));
  if (!['CASH', 'HITPAY'].includes(paymentMethod)) throw userError(t('errChoosePayment'));
  const buyerNote = clean(note, 300);
  const lines = productIds.map((id) => state.cart.get(id)).filter(Boolean)
    .map((c) => ({ productId: c.productId || c.id, q: c.quantityHundredths }));
  if (!lines.length) throw userError(t('errEmptyCart'));
  if (lines.length > MAX_LINES_PER_ORDER) throw userError(t('errTooManyLines', MAX_LINES_PER_ORDER));

  let deliveryAddress = null;
  if (fulfillment === 'DELIVERY') {
    if (!addressId) throw userError(t('errChooseAddress'));
    const a = (await F.getDoc(doc(db, 'users', uid, 'addresses', addressId))).data();
    if (!a) throw userError(t('errChooseAddress'));
    deliveryAddress = {
      label: a.label ?? null, recipientName: a.recipientName, phone: a.phone, street: a.street,
      barangay: a.barangay ?? null, municipality: a.municipality, province: a.province,
      postalCode: a.postalCode ?? null, notes: a.notes ?? null,
    };
  }
  // Products that are no longer for sale can't be read inside the transaction, so find them first.
  for (const l of lines) {
    let p = null;
    try {
      p = (await F.getDoc(doc(db, 'products', l.productId))).data();
    } catch {
      p = null;
    }
    if (!p || p.status !== 'ACTIVE') throw userError(t('errNoLongerSold', p?.name ?? t('aProduct')));
  }

  const now = new Date();
  const orderRef = doc(collection(db, 'orders'));
  const orderId = orderRef.id;
  const placed = await runTransaction(db, async (tx) => {
    const profile = (await tx.get(doc(db, 'users', uid))).data();
    if (!profile) throw userError(t('errSignIn'));
    if (profile.active === false) throw userError(t('errDeactivated'));
    const sSnap = await tx.get(doc(db, 'settings', 'main'));
    if (!sSnap.exists()) throw userError(t('errNotReady'));
    const s = sSnap.data();
    const products = [];
    for (const l of lines) {
      const snap = await tx.get(doc(db, 'products', l.productId));
      products.push({ id: snap.id, ...snap.data() });
    }
    const counterRef = doc(db, 'counters', `OR-${manilaDayKey(now)}`);
    const counter = await tx.get(counterRef);
    const n = counter.exists() ? counter.data().next : 1;

    let plan;
    try {
      plan = planOrder(lines.map((l, i) => ({ product: products[i], quantityHundredths: l.q })), { fulfillment, settings: s });
    } catch (e) {
      throw userError(planError(e));
    }
    for (const l of plan.lines) {
      if (l.product.farmerId === uid) throw userError(t('errOwnProduct'));
    }
    const no = makeOrderNo(orderId, now);
    const receiptNo = `OR-${manilaDayKey(now)}-${String(n).padStart(4, '0')}`;
    const items = {};
    for (const l of plan.lines) {
      const p = l.product;
      items[p.id] = {
        productId: p.id, farmerId: p.farmerId, farmName: p.farmName ?? null, productName: p.name,
        category: p.category ?? null, unit: p.unit, packContents: p.packContents ?? null,
        quantityHundredths: l.q, unitPriceCentavos: l.unitPriceCentavos, lineTotalCentavos: l.lineTotalCentavos,
        priceTier: l.tier, payoutId: null,
      };
    }
    const business = profile.isBusiness === true || profile.role === 'BUSINESS_BUYER';
    const o = {
      orderNo: no, orderReceiptNo: receiptNo,
      buyerId: uid, buyerName: profile.fullName, buyerPhone: profile.phone ?? null, buyerRole: profile.role,
      isBusiness: business, businessName: business ? (profile.businessName ?? null) : null,
      status: 'PENDING', fulfillment, deliveryAddress, pickupAddress: s.pickupAddress ?? null,
      items, productIds: plan.lines.map((l) => l.product.id), itemCount: plan.lines.length,
      subtotalCentavos: plan.subtotalCentavos, deliveryFeeCentavos: plan.deliveryFeeCentavos,
      totalCentavos: plan.totalCentavos, shareRateBps: s.shareRateBps,
      paymentMethod, paymentStatus: 'UNPAID', buyerNote,
      statusHistory: [{ from: null, to: 'PENDING', at: Timestamp.now(), by: uid, byName: profile.fullName, role: 'BUYER', reason: null }],
      placedAt: serverTimestamp(), updatedAt: serverTimestamp(), updatedBy: uid,
    };
    tx.set(counterRef, { next: n + 1, updatedAt: serverTimestamp() });
    for (const l of plan.lines) {
      const p = l.product;
      const available = p.availableHundredths - l.q;
      tx.update(doc(db, 'products', p.id), {
        availableHundredths: available, reservedHundredths: p.reservedHundredths + l.q, inStock: available > 0,
        lastOrderId: orderId, updatedBy: uid, updatedAt: serverTimestamp(),
      });
    }
    tx.set(orderRef, o);
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_PLACED`), record(orderId, no, uid, o.totalCentavos, paymentMethod,
      'PENDING', 'UNPAID', 'ORDER_PLACED', uid, profile.fullName, 'BUYER', null));
    return { orderId, orderNo: no, receiptNo, totalCentavos: o.totalCentavos, paymentMethod };
  });

  // The cart is emptied in its own batch: the checkout commit has to stay under Firestore's limit
  // of 1000 rule checks per request. A failure here only leaves the lines in the cart.
  try {
    const b = F.writeBatch(db);
    for (const l of lines) b.delete(cartRef(uid, l.productId));
    await b.commit();
  } catch (e) {
    console.warn('Cart not cleared', e);
  }
  return placed;
}

function planError(e) {
  switch (e.code) {
    case 'tooMany': return t('errTooManyLines', MAX_LINES_PER_ORDER);
    case 'empty': return t('errEmptyCart');
    case 'deliveryOff': return t('errDeliveryOff');
    case 'unavailable': return t('errNoLongerSold', e.product?.name ?? t('aProduct'));
    case 'onlyLeft': return t('errOnlyLeftNamed', e.product?.name ?? '', Math.floor(e.issue.available / 100));
    case 'minimum': return t('errMinQty', Math.floor(e.issue.min / 100));
    default: return t('errGeneric');
  }
}

function record(orderId, no, buyerId, amount, paymentMethod, statusAfter, payAfter, type, by, byName, role, note) {
  return {
    txnNo: txnNo(no, type), type, orderId, orderNo: no, buyerId, amountCentavos: amount, paymentMethod,
    orderStatusAfter: statusAfter, paymentStatusAfter: payAfter, by, byName, role, note, createdAt: serverTimestamp(),
  };
}

// ------------------------------------------------------------------ cancel

/**
 * The buyer cancels while the order is PENDING or ACCEPTED; the stock goes back on sale.
 * overdueLimitMs is set for the automatic cancel of a pending order past the co-op's time limit.
 */
export async function cancelOrder(orderId, reason, overdueLimitMs = null) {
  const { uid } = me();
  const why = clean(reason, 300);
  if (!why) throw userError(t('errReason'));
  return runTransaction(db, async (tx) => {
    const ref = doc(db, 'orders', orderId);
    const snap = await tx.get(ref);
    if (!snap.exists()) throw userError(t('errOrderMissing'));
    const o = snap.data();
    if (o.buyerId !== uid) throw userError(t('errDenied'));
    if (overdueLimitMs != null && (o.status !== 'PENDING' || !o.placedAt || Date.now() - toDate(o.placedAt).getTime() <= overdueLimitMs)) {
      return null;
    }
    if (o.status !== 'PENDING' && o.status !== 'ACCEPTED') {
      throw userError(['OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'].includes(o.status) ? t('errCancelTooLate') : t('errOrderClosed'));
    }
    const release = o.status === 'PENDING';
    const products = [];
    for (const id of o.productIds) {
      const p = await tx.get(doc(db, 'products', id));
      if (!p.exists()) throw userError(t('errStockMismatch'));
      products.push({ id, ...p.data() });
    }
    for (const p of products) {
      const line = o.items[p.id];
      const q = line.quantityHundredths;
      const available = p.availableHundredths + q;
      const reserved = release ? p.reservedHundredths - q : p.reservedHundredths;
      if (reserved < 0) throw userError(t('errStockMismatch'));
      tx.update(doc(db, 'products', p.id), {
        availableHundredths: available, reservedHundredths: reserved, inStock: p.status === 'ACTIVE' && available > 0,
        lastOrderId: orderId, updatedBy: uid, updatedAt: serverTimestamp(),
      });
      tx.set(doc(collection(db, 'stockMovements')), {
        productId: p.id, productName: p.name, farmerId: line.farmerId ?? p.farmerId, type: release ? 'RELEASE' : 'RETURN_TO_STOCK',
        quantityHundredths: q, orderId, orderNo: o.orderNo, reason: why, by: uid, at: serverTimestamp(),
      });
    }
    const pay = o.paymentStatus === 'PAID' ? 'REFUND_PENDING' : o.paymentStatus;
    const role = overdueLimitMs == null ? 'BUYER' : 'SYSTEM';
    tx.update(ref, {
      status: 'CANCELLED', cancelReason: why, closedAt: serverTimestamp(), paymentStatus: pay,
      statusHistory: [...o.statusHistory, { from: o.status, to: 'CANCELLED', at: Timestamp.now(), by: uid, byName: o.buyerName, role, reason: why }],
      updatedBy: uid, updatedAt: serverTimestamp(),
    });
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_CANCELLED`), record(orderId, o.orderNo, o.buyerId, o.totalCentavos,
      o.paymentMethod, 'CANCELLED', pay, 'ORDER_CANCELLED', uid, o.buyerName, role, why));
    return { status: 'CANCELLED', paymentStatus: pay };
  });
}

/**
 * There is no server for this, so like the app, opening My orders cancels the buyer's own pending
 * orders that the co-op didn't accept within its time limit (stock goes back on sale).
 */
export async function cancelOverdue(orders) {
  const s = state.settings;
  const hours = Number(s?.pendingLimitHours || 0);
  if (!hours) return 0;
  const limit = hours * 3600_000;
  let n = 0;
  for (const o of orders) {
    const placed = toDate(o.placedAt);
    if (o.status !== 'PENDING' || !placed || Date.now() - placed.getTime() <= limit) continue;
    try {
      if (await cancelOrder(o.id, t('overdueReason', hours), limit)) n += 1;
    } catch (e) {
      console.warn('Overdue cancel skipped', o.id, e);
    }
  }
  return n;
}

// ------------------------------------------------------------------ reviews

export async function reviews(productId) {
  const snap = await F.getDocs(F.query(collection(db, 'products', productId, 'reviews'), F.limit(500)));
  const list = snap.docs.map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (toDate(b.updatedAt)?.getTime() ?? 0) - (toDate(a.updatedAt)?.getTime() ?? 0));
  const avg = list.length ? list.reduce((s, r) => s + (r.rating || 0), 0) / list.length : 0;
  return { list, avg, count: list.length };
}

/** The completed order that lets this buyer review the product, or null. */
export async function reviewableOrder(productId) {
  if (!state.user || !['CUSTOMER', 'BUSINESS_BUYER'].includes(state.profile?.role)) return null;
  const snap = await F.getDocs(F.query(collection(db, 'orders'), F.where('buyerId', '==', state.user.uid)));
  const o = snap.docs.find((d) => d.data().status === 'COMPLETED' && (d.data().productIds ?? []).includes(productId));
  return o ? o.id : null;
}

export async function saveReview(productId, orderId, rating, comment) {
  const { uid, profile } = me();
  if (!(rating >= 1 && rating <= 5)) throw userError(t('errStars'));
  if (!orderId) throw userError(t('errReviewAfter'));
  const ref = doc(db, 'products', productId, 'reviews', uid);
  const exists = (await F.getDoc(ref)).exists();
  const data = {
    buyerId: uid, buyerName: String(profile.fullName || 'Customer').slice(0, 80), rating: Math.round(rating),
    comment: clean(comment, 300), orderId, updatedAt: serverTimestamp(),
  };
  if (exists) await F.updateDoc(ref, data);
  else await F.setDoc(ref, { ...data, createdAt: serverTimestamp() });
}

export async function deleteReview(productId) {
  const { uid } = me();
  await F.deleteDoc(doc(db, 'products', productId, 'reviews', uid));
}

// ------------------------------------------------------------------ photos

const photoCache = new Map();
/** The full-size product photo (productPhotos/{id}), or null. Cached per visit. */
export async function productPhoto(productId) {
  if (photoCache.has(productId)) return photoCache.get(productId);
  const pr = F.getDoc(doc(db, 'productPhotos', productId)).then((s) => (s.exists() ? s.data().dataUrl : null)).catch(() => null);
  photoCache.set(productId, pr);
  return pr;
}

const farmerPhotoCache = new Map();
/** A farmer's profile photo set by staff on the admin website (farmerPhotos/{uid}), or null. Cached per visit. */
export async function farmerPhoto(farmerId) {
  if (farmerPhotoCache.has(farmerId)) return farmerPhotoCache.get(farmerId);
  const pr = F.getDoc(doc(db, 'farmerPhotos', farmerId)).then((s) => (s.exists() ? s.data().dataUrl : null)).catch(() => null);
  farmerPhotoCache.set(farmerId, pr);
  return pr;
}

// ------------------------------------------------------------------ addresses and profile

export async function addresses() {
  const { uid } = me();
  const snap = await F.getDocs(collection(db, 'users', uid, 'addresses'));
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (toDate(a.createdAt)?.getTime() ?? 0) - (toDate(b.createdAt)?.getTime() ?? 0));
}

export async function saveAddress(id, a) {
  const { uid } = me();
  const data = {
    label: clean(a.label, 40), recipientName: clean(a.recipientName, 100), phone: a.phone, street: clean(a.street, 150),
    barangay: clean(a.barangay, 80), municipality: clean(a.municipality, 80), province: clean(a.province, 80),
    postalCode: clean(a.postalCode, 10), notes: clean(a.notes, 200),
  };
  if (id) {
    const old = (await F.getDoc(doc(db, 'users', uid, 'addresses', id))).data();
    await F.setDoc(doc(db, 'users', uid, 'addresses', id), { ...data, createdAt: old?.createdAt ?? Timestamp.now() });
    return id;
  }
  const ref = doc(collection(db, 'users', uid, 'addresses'));
  await F.setDoc(ref, { ...data, createdAt: Timestamp.now() });
  return ref.id;
}

export async function deleteAddress(id) {
  const { uid } = me();
  await F.deleteDoc(doc(db, 'users', uid, 'addresses', id));
}

/** Saves the editable profile fields (the same ones the app's Edit profile saves). */
export async function saveProfile(fields) {
  const u = auth.currentUser;
  if (!u) throw userError(t('errSignIn'));
  await F.updateDoc(doc(db, 'users', u.uid), { ...fields, updatedAt: serverTimestamp() });
}

// ------------------------------------------------------------------ notifications

export async function notifications() {
  const u = auth.currentUser;
  if (!u) return [];
  const snap = await F.getDocs(F.query(collection(db, 'notifications'), F.where('userId', '==', u.uid), F.limit(100)));
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }))
    .sort((a, b) => (toDate(b.createdAt)?.getTime() ?? 0) - (toDate(a.createdAt)?.getTime() ?? 0));
}

export async function markRead(ids) {
  for (let i = 0; i < ids.length; i += 400) {
    const b = F.writeBatch(db);
    for (const id of ids.slice(i, i + 400)) b.update(doc(db, 'notifications', id), { read: true });
    await b.commit();
  }
}

// ------------------------------------------------------------------ orders

/** Live list of the buyer's orders, newest first. Returns the unsubscribe function. */
export function watchOrders(cb, onError) {
  const { uid } = me();
  return F.onSnapshot(F.query(collection(db, 'orders'), F.where('buyerId', '==', uid)), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))
      .sort((a, b) => (toDate(b.placedAt)?.getTime() ?? Date.now()) - (toDate(a.placedAt)?.getTime() ?? Date.now())));
  }, onError);
}

export function watchOrder(orderId, cb, onError) {
  return F.onSnapshot(doc(db, 'orders', orderId), (snap) => cb(snap.exists() ? { id: snap.id, ...snap.data() } : null), onError);
}
