// The writes the Android app makes, in JavaScript, for the rules tests. Keep in step with
// app/src/main/java/com/example/aniprince/data/repo/OrderRepository.java.
import * as F from 'firebase/firestore';

const { doc, collection, runTransaction, serverTimestamp, Timestamp, updateDoc } = F;

function manilaDayKey(d = new Date()) {
  const t = new Date(d.getTime() + 8 * 3600 * 1000);
  return `${t.getUTCFullYear()}${String(t.getUTCMonth() + 1).padStart(2, '0')}${String(t.getUTCDate()).padStart(2, '0')}`;
}

/**
 * Checkout: one order for the whole cart. Options let a test tamper with the order (tamper),
 * skip the stock reservation (skipReserve) or skip the app's own checks (force).
 */
export async function placeOrder(db, uid, cart, { fulfillment = 'DELIVERY', paymentMethod = 'CASH', tamper, skipReserve, force } = {}) {
  return runTransaction(db, async (tx) => {
    const me = (await tx.get(doc(db, 'users', uid))).data();
    const s = (await tx.get(doc(db, 'settings', 'main'))).data();
    const products = {};
    for (const c of cart) products[c.productId] = (await tx.get(doc(db, 'products', c.productId))).data();
    const counterRef = doc(db, 'counters', `OR-${manilaDayKey()}`);
    const counter = await tx.get(counterRef);
    const n = counter.exists() ? counter.data().next : 1;

    const orderRef = doc(collection(db, 'orders'));
    const orderId = orderRef.id;
    const items = {};
    let subtotal = 0;
    for (const c of cart) {
      const p = products[c.productId];
      const q = Math.round(c.units * 100);
      if (!force && q > p.availableHundredths) throw new Error('not enough stock');
      const bulk = p.bulkPriceCentavos != null && q >= p.bulkMinHundredths;
      const price = bulk ? p.bulkPriceCentavos : p.priceCentavos;
      const total = Math.round((price * q) / 100);
      subtotal += total;
      items[c.productId] = {
        productId: c.productId, farmerId: p.farmerId, farmName: p.farmName, productName: p.name, category: p.category,
        unit: p.unit, packContents: p.packContents, quantityHundredths: q, unitPriceCentavos: price,
        lineTotalCentavos: total, priceTier: bulk ? 'BULK' : 'RETAIL', payoutId: null,
      };
    }
    if (!force && fulfillment === 'DELIVERY' && !s.deliveryEnabled) throw new Error('delivery off');
    const fee = fulfillment === 'DELIVERY' ? s.deliveryFeeCentavos : 0;
    const o = {
      orderNo: `ORD-${manilaDayKey()}-${orderId.slice(0, 6).toUpperCase()}`,
      orderReceiptNo: `OR-${manilaDayKey()}-${String(n).padStart(4, '0')}`,
      buyerId: uid, buyerName: me.fullName, buyerPhone: me.phone, buyerRole: me.role,
      isBusiness: me.isBusiness ?? false, businessName: me.businessName ?? null,
      status: 'PENDING', fulfillment, deliveryAddress: fulfillment === 'DELIVERY' ? { street: '12 Rizal St', municipality: 'Malolos' } : null,
      pickupAddress: s.pickupAddress, items, productIds: cart.map((c) => c.productId), itemCount: cart.length,
      subtotalCentavos: subtotal, deliveryFeeCentavos: fee, totalCentavos: subtotal + fee, shareRateBps: s.shareRateBps,
      paymentMethod, paymentStatus: 'UNPAID', buyerNote: null,
      statusHistory: [{ from: null, to: 'PENDING', at: Timestamp.now(), by: uid, byName: me.fullName, role: 'BUYER', reason: null }],
      placedAt: serverTimestamp(), updatedAt: serverTimestamp(), updatedBy: uid,
    };
    if (tamper) tamper(o);

    tx.set(counterRef, { next: n + 1, updatedAt: serverTimestamp() });
    for (const c of cart) {
      const p = products[c.productId];
      const q = o.items[c.productId].quantityHundredths;
      if (!skipReserve) {
        tx.update(doc(db, 'products', c.productId), {
          availableHundredths: p.availableHundredths - q, reservedHundredths: p.reservedHundredths + q,
          inStock: p.availableHundredths - q > 0, lastOrderId: orderId, updatedBy: uid, updatedAt: serverTimestamp(),
        });
      }
    }
    tx.set(orderRef, o);
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_PLACED`), {
      type: 'ORDER_PLACED', orderId, orderNo: o.orderNo, buyerId: uid, amountCentavos: o.totalCentavos,
      paymentMethod, orderStatusAfter: 'PENDING', paymentStatusAfter: 'UNPAID', by: uid, byName: me.fullName,
      role: 'BUYER', note: null, createdAt: serverTimestamp(),
    });
    return { orderId };
  }).then(async (r) => {
    // The cart is emptied after the order is placed, in its own batch: the checkout commit has to
    // stay under Firestore's limit of 1000 rule expressions per request.
    const b = F.writeBatch(db);
    for (const c of cart) b.delete(doc(db, 'carts', uid, 'items', c.productId));
    await b.commit();
    return r;
  });
}

const EFFECT = { PENDING: 'RELEASE', ACCEPTED: 'RETURN' };

/** The buyer cancels while PENDING or ACCEPTED, with a reason; the stock goes back on sale. */
export async function buyerCancel(db, uid, orderId, reason) {
  return runTransaction(db, async (tx) => {
    const oRef = doc(db, 'orders', orderId);
    const o = (await tx.get(oRef)).data();
    const effect = EFFECT[o.status];
    const products = {};
    for (const id of o.productIds) products[id] = (await tx.get(doc(db, 'products', id))).data();
    for (const id of o.productIds) {
      const p = products[id];
      const q = o.items[id].quantityHundredths;
      const available = p.availableHundredths + q;
      const reserved = effect === 'RELEASE' ? p.reservedHundredths - q : p.reservedHundredths;
      tx.update(doc(db, 'products', id), { availableHundredths: available, reservedHundredths: reserved,
        inStock: p.status === 'ACTIVE' && available > 0, lastOrderId: orderId, updatedBy: uid, updatedAt: serverTimestamp() });
      tx.set(doc(collection(db, 'stockMovements')), { productId: id, productName: p.name, farmerId: p.farmerId,
        type: effect === 'RELEASE' ? 'RELEASE' : 'RETURN_TO_STOCK', quantityHundredths: q, orderId, reason,
        by: uid, at: serverTimestamp() });
    }
    const paymentStatus = o.paymentStatus === 'PAID' ? 'REFUND_PENDING' : o.paymentStatus;
    tx.update(oRef, { status: 'CANCELLED', cancelReason: reason, closedAt: serverTimestamp(), paymentStatus,
      statusHistory: [...o.statusHistory, { from: o.status, to: 'CANCELLED', at: Timestamp.now(), by: uid, byName: o.buyerName, role: 'BUYER', reason }],
      updatedBy: uid, updatedAt: serverTimestamp() });
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_CANCELLED`), { type: 'ORDER_CANCELLED', orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: 'CANCELLED',
      paymentStatusAfter: paymentStatus, by: uid, role: 'BUYER', note: reason, createdAt: serverTimestamp() });
  });
}

/** The app's staff Pickup screen: Cash received, then Collected (two transactions). */
export async function collectAtPickup(db, uid, orderId) {
  const key = `PR-${manilaDayKey()}`;
  await runTransaction(db, async (tx) => {
    const oRef = doc(db, 'orders', orderId);
    const o = (await tx.get(oRef)).data();
    const c = await tx.get(doc(db, 'counters', key));
    const n = c.exists() ? c.data().next : 1;
    tx.set(doc(db, 'counters', key), { next: n + 1, updatedAt: serverTimestamp() });
    tx.update(oRef, { paymentStatus: 'PAID', paymentReceiptNo: `${key}-${String(n).padStart(4, '0')}`, paidAt: serverTimestamp(),
      paidBy: uid, paidByName: 'Staff', updatedBy: uid, updatedAt: serverTimestamp() });
    tx.set(doc(db, 'transactions', `${orderId}-PAYMENT_RECEIVED`), { type: 'PAYMENT_RECEIVED', orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: o.status,
      paymentStatusAfter: 'PAID', by: uid, role: 'STAFF', note: 'Cash', createdAt: serverTimestamp() });
  });
  await completeRaw(db, uid, orderId);
}

/** Staff complete a paid order directly (farmerSales rows, history, record), with no extra fields. */
export async function completeRaw(db, uid, orderId) {
  await runTransaction(db, async (tx) => {
    const oRef = doc(db, 'orders', orderId);
    const o = (await tx.get(oRef)).data();
    for (const id of o.productIds) {
      const l = o.items[id];
      const share = Math.floor((l.lineTotalCentavos * o.shareRateBps + 5000) / 10000);
      tx.set(doc(db, 'farmerSales', `${orderId}_${id}`), { orderId, orderNo: o.orderNo, productId: id, farmerId: l.farmerId,
        productName: l.productName, category: l.category, unit: l.unit, quantityHundredths: l.quantityHundredths,
        unitPriceCentavos: l.unitPriceCentavos, lineTotalCentavos: l.lineTotalCentavos, saleCentavos: l.lineTotalCentavos,
        shareRateBps: o.shareRateBps, shareCentavos: share, earningCentavos: l.lineTotalCentavos - share,
        completedDay: '2026-12-04', weekStart: '2026-11-30', completedAt: serverTimestamp(), soldAt: serverTimestamp(), payoutId: null });
    }
    tx.update(oRef, { status: 'COMPLETED', completedAt: serverTimestamp(), closedAt: serverTimestamp(),
      statusHistory: [...o.statusHistory, { from: o.status, to: 'COMPLETED', at: Timestamp.now(), by: uid, byName: 'Staff', role: 'STAFF', reason: null }],
      updatedBy: uid, updatedAt: serverTimestamp() });
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_COMPLETED`), { type: 'ORDER_COMPLETED', orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: 'COMPLETED',
      paymentStatusAfter: o.paymentStatus, by: uid, role: 'STAFF', note: null, createdAt: serverTimestamp() });
  });
}

// The courier's report from the app (OrderRepository.courierUpdate): picked up, delivered or failed.
export async function courierUpdate(db, uid, orderId, deliveryStatus, note = null) {
  return updateDoc(doc(db, 'orders', orderId), {
    deliveryStatus, deliveryNote: note, deliveryUpdatedAt: serverTimestamp(),
    updatedAt: serverTimestamp(), updatedBy: uid,
  });
}

/** The app's courier "Delivered, cash received": delivered + paid with a PR- receipt, one transaction. */
export async function courierCashDelivered(db, uid, name, orderId) {
  const key = `PR-${manilaDayKey()}`;
  await runTransaction(db, async (tx) => {
    const oRef = doc(db, 'orders', orderId);
    const o = (await tx.get(oRef)).data();
    const c = await tx.get(doc(db, 'counters', key));
    const n = c.exists() ? c.data().next : 1;
    const receiptNo = `${key}-${String(n).padStart(4, '0')}`;
    tx.set(doc(db, 'counters', key), { next: n + 1, updatedAt: serverTimestamp() });
    tx.update(oRef, { deliveryStatus: 'DELIVERED', deliveryNote: null, deliveryUpdatedAt: serverTimestamp(),
      paymentStatus: 'PAID', paymentReceiptNo: receiptNo, paidAt: serverTimestamp(), paidBy: uid, paidByName: name,
      updatedBy: uid, updatedAt: serverTimestamp() });
    tx.set(doc(db, 'transactions', `${orderId}-PAYMENT_RECEIVED`), { type: 'PAYMENT_RECEIVED', orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: o.status,
      paymentStatusAfter: 'PAID', by: uid, byName: name, role: 'COURIER', note: 'Cash on delivery', createdAt: serverTimestamp() });
    tx.set(doc(collection(db, 'notifications')), { userId: o.buyerId, recipientId: o.buyerId, senderId: uid, type: 'PAYMENT',
      title: 'Payment received', message: `Cash received for order ${o.orderNo}. Receipt ${receiptNo}.`, orderId,
      read: false, createdAt: serverTimestamp() });
  });
}

/** The app's courier "Try again" after a failed delivery: on the way again, next attempt number. */
export async function courierRetry(db, uid, orderId, attempt) {
  return updateDoc(doc(db, 'orders', orderId), {
    deliveryStatus: 'PICKED_UP', deliveryAttempt: attempt, deliveryUpdatedAt: serverTimestamp(),
    updatedAt: serverTimestamp(), updatedBy: uid,
  });
}

/** The app's courier "I picked it up" on an ACCEPTED order: on its way, buyer notified. */
export async function courierPickUp(db, uid, name, orderId) {
  await runTransaction(db, async (tx) => {
    const oRef = doc(db, 'orders', orderId);
    const o = (await tx.get(oRef)).data();
    const entry = { from: o.status, to: 'OUT_FOR_DELIVERY', at: Timestamp.now(), by: uid, byName: name, role: 'COURIER', reason: null };
    tx.update(oRef, { status: 'OUT_FOR_DELIVERY', statusHistory: [...o.statusHistory, entry], dispatchedAt: serverTimestamp(),
      deliveryStatus: 'PICKED_UP', deliveryNote: null, deliveryUpdatedAt: serverTimestamp(), updatedBy: uid, updatedAt: serverTimestamp() });
    tx.set(doc(db, 'transactions', `${orderId}-ORDER_OUT_FOR_DELIVERY`), { type: 'ORDER_OUT_FOR_DELIVERY', orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: 'OUT_FOR_DELIVERY',
      paymentStatusAfter: o.paymentStatus, by: uid, byName: name, role: 'COURIER', note: null, createdAt: serverTimestamp() });
    tx.set(doc(collection(db, 'notifications')), { userId: o.buyerId, recipientId: o.buyerId, senderId: uid, type: 'ORDER_STATUS',
      title: `Order ${o.orderNo}: Out for delivery`, message: 'Your order is on its way.', orderId, read: false, createdAt: serverTimestamp() });
  });
}
