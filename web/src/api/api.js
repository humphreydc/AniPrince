// Every write the website makes. Each function that touches stock, order status, payment status or
// payouts runs in one Firestore transaction, so two staff members can't double-process the same
// order; firestore.rules re-checks every write.
//
// makeApi takes the Firestore functions as a parameter (F) so the rules tests can run these exact
// functions against the emulator with their own copy of the SDK.

import {
  applyStock, keywords, manilaDate, manilaDayKey, orderLines, payoutSummary, shareOf, stockEffect,
  staffMoves, suggestedSellBy, txnTypeFor, weekStartOf, addDays, STATUS, DEFAULT_SETTINGS, units,
} from '../domain/core.js';

export class UserError extends Error {
  constructor(message) {
    super(message);
    this.name = 'UserError';
  }
}

/** Measured against Firestore's per-request rule limits (rules-tests "large payouts"). */
export const MAX_PAYOUT_LINES = 60;

const fail = (msg) => { throw new UserError(msg); };

export function makeApi(F, db, getMe) {
  const me = () => {
    const m = getMe();
    if (!m) fail('Sign in again.');
    return m;
  };
  const now = () => F.serverTimestamp();
  const ref = (coll, id) => F.doc(db, coll, id);
  const newRef = (coll) => F.doc(F.collection(db, coll));

  // ---------------------------------------------------------------- shared writers

  function audit(w, action, target, before = null, after = null, extra = {}) {
    const r = newRef('auditLogs');
    const m = me();
    w.set(r, { action, target, before, after, by: m.uid, byName: m.name, role: m.role, at: now(), ...extra });
    return r.id;
  }

  function notify(w, userId, type, title, message, orderId = null) {
    if (!userId) return;
    w.set(newRef('notifications'), {
      userId, recipientId: userId, senderId: me().uid, type, title, message, body: message, orderId,
      read: false, createdAt: now(),
    });
  }

  /** Reads the day's counter for a prefix (OR, PR, RF, PS). Call in the read phase of a transaction. */
  async function readCounter(tx, prefix) {
    const key = `${prefix}-${manilaDayKey()}`;
    const r = ref('counters', key);
    const s = await tx.get(r);
    const n = s.exists() ? s.data().next : 1;
    return { r, n, no: `${key}-${String(n).padStart(4, '0')}` };
  }

  function takeCounter(tx, c) {
    tx.set(c.r, { next: c.n + 1, updatedAt: now() });
    return c.no;
  }

  function movement(w, p, productId, type, qty, after, extra = {}) {
    const r = newRef('stockMovements');
    w.set(r, {
      productId, productName: p.name, farmerId: p.farmerId, farmName: p.farmName ?? null, unit: p.unit,
      type, quantityHundredths: qty, availableAfterHundredths: after.available,
      reservedAfterHundredths: after.reserved, orderId: null, orderNo: null, reason: null, direction: null,
      by: me().uid, byName: me().name, at: now(), ...extra,
    });
    return r.id;
  }

  function txnRecord(tx, orderId, o, type, statusAfter, paymentAfter, note = null) {
    const m = me();
    tx.set(ref('transactions', `${orderId}-${type}`), {
      txnNo: `TXN-${(o.orderNo ?? orderId).replace(/^ORD-/, '')}-${type}`, type, orderId, orderNo: o.orderNo,
      buyerId: o.buyerId, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod,
      orderStatusAfter: statusAfter, paymentStatusAfter: paymentAfter,
      by: m.uid, byName: m.name, role: m.role, note, createdAt: now(),
    });
  }

  async function mustGet(tx, r, what) {
    const s = await tx.get(r);
    if (!s.exists()) fail(`${what} not found. It may have been removed.`);
    return s.data();
  }

  // ---------------------------------------------------------------- settings

  async function getSettings() {
    const s = await F.getDoc(ref('settings', 'main'));
    return s.exists() ? { ...DEFAULT_SETTINGS, ...s.data(), saved: true } : { ...DEFAULT_SETTINGS, saved: false };
  }

  async function saveSettings(values) {
    const before = await F.getDoc(ref('settings', 'main'));
    const b = F.writeBatch(db);
    const clean = {};
    for (const k of Object.keys(DEFAULT_SETTINGS)) clean[k] = values[k] ?? DEFAULT_SETTINGS[k];
    const prev = before.exists() ? before.data() : null;
    const changed = prev ? Object.fromEntries(Object.keys(clean).filter((k) => prev[k] !== clean[k]).map((k) => [k, prev[k] ?? null])) : null;
    const after = prev ? Object.fromEntries(Object.keys(changed).map((k) => [k, clean[k]])) : clean;
    const auditId = audit(b, 'SETTINGS_CHANGED', 'settings/main', changed, after);
    b.set(ref('settings', 'main'), { ...clean, lastAuditId: auditId, updatedBy: me().uid, updatedByName: me().name, updatedAt: now() });
    await b.commit();
  }

  // ---------------------------------------------------------------- accounts

  /** Writes the profile of an account whose Firebase Auth user was just created. */
  async function createProfile(uid, profile) {
    const m = me();
    const b = F.writeBatch(db);
    const data = {
      ...profile, active: true, createdBy: m.uid, createdByName: m.name, mustChangePassword: true,
      createdAt: now(), updatedAt: now(), updatedBy: m.uid,
    };
    b.set(ref('users', uid), data);
    audit(b, `${profile.role}_ACCOUNT_CREATED`, `users/${uid}`, null, { fullName: profile.fullName, email: profile.email, role: profile.role });
    await b.commit();
  }

  async function updateProfile(uid, changes, action = 'ACCOUNT_UPDATED') {
    const r = ref('users', uid);
    await F.runTransaction(db, async (tx) => {
      const cur = await mustGet(tx, r, 'Account');
      const before = Object.fromEntries(Object.keys(changes).map((k) => [k, cur[k] ?? null]));
      tx.update(r, { ...changes, updatedAt: now(), updatedBy: me().uid });
      audit(tx, action, `users/${uid}`, before, changes);
    });
  }

  /** A farmer can't be deactivated while they have stock at the association or an unpaid balance. */
  async function farmerBlockers(farmerId) {
    const [prods, unpaid] = await Promise.all([
      F.getDocs(F.query(F.collection(db, 'products'), F.where('farmerId', '==', farmerId))),
      F.getDocs(F.query(F.collection(db, 'farmerSales'), F.where('farmerId', '==', farmerId), F.where('payoutId', '==', null))),
    ]);
    const stock = prods.docs.map((d) => d.data()).filter((p) => p.availableHundredths > 0 || p.reservedHundredths > 0);
    const out = [];
    if (stock.length) out.push(`still has stock at the association (${stock.map((p) => p.name).join(', ')})`);
    if (!unpaid.empty) out.push(`has ${unpaid.size} sold line(s) not yet paid out`);
    return out;
  }

  async function setActive(uid, activeFlag, target) {
    const m = me();
    if (uid === m.uid) fail('You cannot deactivate your own account.');
    if (!activeFlag && target.role === 'FARMER') {
      const why = await farmerBlockers(uid);
      if (why.length) fail(`This farmer ${why.join(' and ')}. Settle those first.`);
    }
    if (!activeFlag && target.role === 'ADMIN') {
      const admins = await F.getDocs(F.query(F.collection(db, 'users'), F.where('role', '==', 'ADMIN')));
      const activeAdmins = admins.docs.filter((d) => d.data().active !== false && d.id !== uid);
      if (activeAdmins.length === 0) fail('This is the last admin. Make someone else an admin first.');
    }
    await updateProfile(uid, { active: activeFlag }, activeFlag ? 'ACCOUNT_REACTIVATED' : 'ACCOUNT_DEACTIVATED');
  }

  async function setStaffRole(uid, role) {
    if (uid === me().uid) fail('Nobody can change their own role.');
    if (!['STAFF', 'ADMIN'].includes(role)) fail('Choose Staff or Admin.');
    if (role === 'STAFF') {
      const admins = await F.getDocs(F.query(F.collection(db, 'users'), F.where('role', '==', 'ADMIN')));
      if (admins.docs.filter((d) => d.data().active !== false && d.id !== uid).length === 0) {
        fail('This is the last admin. Make someone else an admin first.');
      }
    }
    await updateProfile(uid, { role }, 'STAFF_ROLE_CHANGED');
  }

  // ---------------------------------------------------------------- products and intake

  function listingFields(f, farmer) {
    const fp = farmer.farmProfile ?? {};
    return {
      farmerId: farmer.id, farmerName: farmer.fullName, farmName: fp.farmName ?? farmer.fullName,
      farmMunicipality: fp.municipality ?? null, farmProvince: fp.province ?? null,
      name: f.name.trim(), nameLower: f.name.trim().toLowerCase(), searchKeywords: keywords(f.name, f.category),
      description: f.description?.trim() || null, category: f.category, unit: f.unit,
      packContents: f.packContents.trim(), packWeightGrams: f.packWeightGrams ?? null,
      marketPricePerKgCentavos: f.marketPricePerKgCentavos ?? null, sellByDate: f.sellByDate || null,
      minOrderHundredths: 100,
    };
  }

  function checkPrices(price, bulk, bulkMin) {
    if (!(price > 0)) fail('Price must be greater than zero.');
    if ((bulk == null) !== (bulkMin == null)) fail('Give both a bulk price and a bulk minimum, or neither.');
    if (bulk != null && !(bulk < price)) fail('The bulk price must be lower than the price.');
    if (bulkMin != null && (bulkMin < 200 || bulkMin % 100 !== 0)) fail('The bulk minimum must be 2 units or more.');
  }

  /**
   * Intake. Saves the intake record and an INTAKE stock movement with the staff member's name, and
   * either adds the stock to an existing listing of that farmer's product or creates a new listing.
   */
  async function recordIntake({ farmer, productId = null, listing = null, quantityHundredths, receivedDate,
    sellByDate, agreedPriceCentavos, bulkPriceCentavos = null, bulkMinHundredths = null, farmerAgreedName, note = null }) {
    if (!farmer?.id) fail('Choose the farmer.');
    if (!(quantityHundredths > 0) || quantityHundredths % 100 !== 0) fail('Quantity must be a whole number of units.');
    if (!farmerAgreedName?.trim()) fail('Tick "Farmer agreed" and enter the farmer\'s name.');
    checkPrices(agreedPriceCentavos, bulkPriceCentavos, bulkMinHundredths);
    const m = me();
    return F.runTransaction(db, async (tx) => {
      const pRef = productId ? ref('products', productId) : newRef('products');
      const intakeRef = newRef('intakes');
      let p;
      let before;
      if (productId) {
        p = await mustGet(tx, pRef, 'Listing');
        if (p.farmerId !== farmer.id) fail('That listing belongs to another farmer.');
        before = { available: p.availableHundredths, reserved: p.reservedHundredths };
      } else {
        if (!listing?.name?.trim() || listing.name.trim().length < 2) fail('Enter the product name.');
        if (!listing.packContents?.trim()) fail('Enter what is in one unit (for example 1 kg).');
        p = { ...listingFields({ ...listing, sellByDate }, farmer), status: 'ACTIVE', reservedHundredths: 0, availableHundredths: 0, photoUrls: [] };
        before = { available: 0, reserved: 0 };
      }
      const after = { available: before.available + quantityHundredths, reserved: before.reserved };
      const mvId = movement(tx, p, pRef.id, 'INTAKE', quantityHundredths, after, { intakeId: intakeRef.id, reason: note });
      const priceChanged = !productId || p.priceCentavos !== agreedPriceCentavos
        || (p.bulkPriceCentavos ?? null) !== bulkPriceCentavos || (p.bulkMinHundredths ?? null) !== bulkMinHundredths;
      let pcId = p.lastPriceChangeId ?? null;
      if (priceChanged) {
        const pc = newRef('priceChanges');
        pcId = pc.id;
        tx.set(pc, {
          productId: pRef.id, productName: p.name, farmerId: farmer.id,
          oldPrice: productId ? p.priceCentavos : null, newPrice: agreedPriceCentavos,
          oldBulk: productId ? (p.bulkPriceCentavos ?? null) : null, newBulk: bulkPriceCentavos,
          oldBulkMin: productId ? (p.bulkMinHundredths ?? null) : null, newBulkMin: bulkMinHundredths,
          reason: 'SET', farmerAgreed: true, farmerAgreedName: farmerAgreedName.trim(),
          changedBy: m.uid, changedByName: m.name, at: now(),
        });
      }
      tx.set(intakeRef, {
        farmerId: farmer.id, farmerName: farmer.fullName, productId: pRef.id, productName: p.name, unit: p.unit,
        quantityHundredths, receivedDate, sellByDate: sellByDate || null, agreedPriceCentavos,
        bulkPriceCentavos, bulkMinHundredths, farmerAgreedName: farmerAgreedName.trim(), note,
        newListing: !productId, recordedBy: m.uid, recordedByName: m.name, recordedAt: now(),
      });
      const fields = {
        availableHundredths: after.available, reservedHundredths: after.reserved,
        inStock: (productId ? p.status : 'ACTIVE') === 'ACTIVE' && after.available > 0,
        priceCentavos: agreedPriceCentavos, bulkPriceCentavos, bulkMinHundredths,
        sellByDate: sellByDate || p.sellByDate || null, harvestDate: receivedDate,
        lastMovementId: mvId, lastPriceChangeId: pcId, updatedBy: m.uid, updatedAt: now(),
      };
      if (productId) {
        tx.update(pRef, fields);
      } else {
        tx.set(pRef, { ...p, ...fields, lastOrderId: null, createdBy: m.uid, createdAt: now() });
      }
      audit(tx, 'INTAKE_RECORDED', `products/${pRef.id}`, null,
        { product: p.name, farmer: farmer.fullName, quantity: units(quantityHundredths) });
      return pRef.id;
    });
  }

  /** Details that don't touch price or stock. */
  async function editListing(productId, f) {
    const pRef = ref('products', productId);
    await F.runTransaction(db, async (tx) => {
      const p = await mustGet(tx, pRef, 'Listing');
      if (!f.packContents?.trim()) fail('Enter what is in one unit (for example 1 kg).');
      const changes = {
        name: f.name.trim(), nameLower: f.name.trim().toLowerCase(), searchKeywords: keywords(f.name, f.category),
        description: f.description?.trim() || null, category: f.category, unit: f.unit,
        packContents: f.packContents.trim(), packWeightGrams: f.packWeightGrams ?? null,
        marketPricePerKgCentavos: f.marketPricePerKgCentavos ?? null, sellByDate: f.sellByDate || null,
        status: f.status, inStock: f.status === 'ACTIVE' && p.availableHundredths > 0,
        minOrderHundredths: 100, updatedBy: me().uid, updatedAt: now(),
      };
      if (changes.name.length < 2) fail('Enter the product name.');
      tx.update(pRef, changes);
      const before = Object.fromEntries(['name', 'category', 'unit', 'packContents', 'sellByDate', 'status']
        .filter((k) => p[k] !== changes[k]).map((k) => [k, p[k] ?? null]));
      audit(tx, f.status !== p.status ? (f.status === 'ARCHIVED' ? 'LISTING_ARCHIVED' : 'LISTING_RESTORED') : 'LISTING_EDITED',
        `products/${productId}`, before, Object.fromEntries(Object.keys(before).map((k) => [k, changes[k]])));
    });
  }

  /** Price change or markdown. Records old and new price, who, when, and that the farmer agreed. */
  async function changePrice(productId, { priceCentavos, bulkPriceCentavos = null, bulkMinHundredths = null, reason, farmerAgreedName }) {
    if (!['SET', 'MARKDOWN'].includes(reason)) fail('Choose a reason.');
    if (!farmerAgreedName?.trim()) fail('Tick "Farmer agreed" and enter the farmer\'s name.');
    checkPrices(priceCentavos, bulkPriceCentavos, bulkMinHundredths);
    const m = me();
    const pRef = ref('products', productId);
    await F.runTransaction(db, async (tx) => {
      const p = await mustGet(tx, pRef, 'Listing');
      if (p.priceCentavos === priceCentavos && (p.bulkPriceCentavos ?? null) === bulkPriceCentavos
        && (p.bulkMinHundredths ?? null) === bulkMinHundredths) fail('The price is the same as before.');
      const pc = newRef('priceChanges');
      tx.set(pc, {
        productId, productName: p.name, farmerId: p.farmerId, oldPrice: p.priceCentavos, newPrice: priceCentavos,
        oldBulk: p.bulkPriceCentavos ?? null, newBulk: bulkPriceCentavos,
        oldBulkMin: p.bulkMinHundredths ?? null, newBulkMin: bulkMinHundredths,
        reason, farmerAgreed: true, farmerAgreedName: farmerAgreedName.trim(),
        changedBy: m.uid, changedByName: m.name, at: now(),
      });
      tx.update(pRef, { priceCentavos, bulkPriceCentavos, bulkMinHundredths, lastPriceChangeId: pc.id, updatedBy: m.uid, updatedAt: now() });
      audit(tx, reason === 'MARKDOWN' ? 'PRICE_MARKDOWN' : 'PRICE_CHANGED', `products/${productId}`,
        { price: p.priceCentavos, bulk: p.bulkPriceCentavos ?? null }, { price: priceCentavos, bulk: bulkPriceCentavos });
    });
  }

  /**
   * Adjust (counting error, damage), or mark unsold stock Returned / Spoiled. Only available stock
   * can be removed: stock held by open orders is never touched here.
   */
  async function changeStock(productId, { type, deltaHundredths, reason }) {
    if (!['ADJUST', 'RETURNED', 'SPOILED'].includes(type)) fail('Choose what happened.');
    if (!Number.isInteger(deltaHundredths) || deltaHundredths === 0 || deltaHundredths % 100 !== 0) fail('Enter a whole number of units.');
    if (type !== 'ADJUST' && deltaHundredths > 0) fail('Returned and spoiled stock can only be removed.');
    if (!reason?.trim()) fail('Give a reason.');
    const pRef = ref('products', productId);
    await F.runTransaction(db, async (tx) => {
      const p = await mustGet(tx, pRef, 'Listing');
      const available = p.availableHundredths + deltaHundredths;
      if (available < 0) fail(`Only ${units(p.availableHundredths)} unit(s) are available; the rest is held by open orders.`);
      const after = { available, reserved: p.reservedHundredths };
      const mvId = movement(tx, p, productId, type, Math.abs(deltaHundredths), after, {
        reason: reason.trim(), direction: deltaHundredths > 0 ? 'IN' : 'OUT',
      });
      tx.update(pRef, {
        availableHundredths: available, inStock: p.status === 'ACTIVE' && available > 0,
        lastMovementId: mvId, updatedBy: me().uid, updatedAt: now(),
      });
      audit(tx, type === 'ADJUST' ? 'STOCK_ADJUSTED' : `STOCK_${type}`, `products/${productId}`,
        { available: units(p.availableHundredths) }, { available: units(available), reason: reason.trim() });
    });
  }

  /** Photo compressed in the browser; a small thumbnail also goes on the listing for the app's lists. */
  async function savePhoto(productId, dataUrl, thumbDataUrl) {
    const m = me();
    await F.runTransaction(db, async (tx) => {
      const pRef = ref('products', productId);
      await mustGet(tx, pRef, 'Listing');
      if (dataUrl) tx.set(ref('productPhotos', productId), { dataUrl, updatedBy: m.uid, updatedAt: now() });
      else tx.delete(ref('productPhotos', productId));
      tx.update(pRef, { photoUrls: thumbDataUrl ? [thumbDataUrl] : [], hasPhoto: !!dataUrl, updatedBy: m.uid, updatedAt: now() });
      audit(tx, 'PHOTO_CHANGED', `products/${productId}`);
    });
  }

  /** A farmer's profile photo (square, compressed in the browser), or null to remove it. */
  async function saveFarmerPhoto(farmerId, dataUrl) {
    const m = me();
    await F.runTransaction(db, async (tx) => {
      const u = await mustGet(tx, ref('users', farmerId), 'Farmer');
      if (u.role !== 'FARMER') throw Object.assign(new Error('Only farmers have a profile photo.'), { name: 'UserError' });
      if (dataUrl) tx.set(ref('farmerPhotos', farmerId), { dataUrl, updatedBy: m.uid, updatedAt: now() });
      else tx.delete(ref('farmerPhotos', farmerId));
      audit(tx, dataUrl ? 'FARMER_PHOTO_CHANGED' : 'FARMER_PHOTO_REMOVED', `users/${farmerId}`);
    });
  }

  // ---------------------------------------------------------------- orders

  /**
   * The one place staff change an order's status. Moves stock for every line, logs each stock
   * movement, appends the status history, writes the transaction record, writes the farmer sales
   * lines when the order completes, and notifies the buyer.
   */
  async function changeStatus(orderId, to, reason = null, { system = false, remit = false } = {}) {
    const m = me();
    const oRef = ref('orders', orderId);
    return F.runTransaction(db, async (tx) => {
      const o = await mustGet(tx, oRef, 'Order');
      const move = system ? (o.status === 'PENDING' && to === 'CANCELLED' ? {} : null)
        : staffMoves(o).find((x) => x.to === to);
      if (!move) fail(`This order is ${STATUS[o.status]?.toLowerCase()} and can't be moved to ${STATUS[to]?.toLowerCase()}. Someone may have changed it already.`);
      const why = reason?.trim() || null;
      if ((to === 'REJECTED' || to === 'CANCELLED') && !why) fail('Give a reason. The buyer will see it.');
      if (why && why.length > 300) fail('Keep the reason under 300 characters.');
      if (!system && !!move.remit !== !!remit) {
        fail(remit ? 'This order has no courier cash to confirm.' : 'Confirm the cash you received from the courier first.');
      }
      if (to === 'COMPLETED' && o.paymentStatus !== 'PAID') {
        fail(o.paymentMethod === 'CASH' ? 'Mark the cash as received first.'
          : 'The online payment is not confirmed by HitPay yet.');
      }
      const effect = stockEffect(o.status, to);
      const lines = orderLines(o);
      const products = {};
      if (effect !== 'NONE') {
        for (const l of lines) products[l.productId] = await mustGet(tx, ref('products', l.productId), `Product ${l.productName}`);
      }

      // writes
      for (const l of lines) {
        if (effect === 'NONE') break;
        const p = products[l.productId];
        const after = applyStock(effect, p.availableHundredths, p.reservedHundredths, l.quantityHundredths);
        tx.update(ref('products', l.productId), {
          availableHundredths: after.available, reservedHundredths: after.reserved,
          inStock: p.status === 'ACTIVE' && after.available > 0, lastOrderId: orderId,
          updatedBy: m.uid, updatedAt: now(),
        });
        movement(tx, p, l.productId, after.movement, l.quantityHundredths, after, { orderId, orderNo: o.orderNo, reason: why });
      }
      let paymentStatus = o.paymentStatus;
      if ((to === 'REJECTED' || to === 'CANCELLED') && o.paymentStatus === 'PAID') {
        paymentStatus = 'REFUND_PENDING';
      }
      const entry = {
        from: o.status, to, at: F.Timestamp.now(), by: m.uid, byName: system ? 'System' : m.name,
        role: system ? 'SYSTEM' : m.role, reason: why,
      };
      const fields = {
        status: to, statusHistory: [...(o.statusHistory ?? []), entry], paymentStatus,
        updatedBy: m.uid, updatedAt: now(),
      };
      if (to === 'ACCEPTED') fields.acceptedAt = now();
      if (to === 'OUT_FOR_DELIVERY' || to === 'READY_FOR_PICKUP') fields.dispatchedAt = now();
      if (to === 'REJECTED') { fields.rejectReason = why; fields.closedAt = now(); }
      if (to === 'CANCELLED') { fields.cancelReason = why; fields.closedAt = now(); }
      if (remit) {
        fields.cashRemittedAt = now();
        fields.cashRemittedBy = m.uid;
        fields.cashRemittedByName = m.name;
      }
      if (to === 'COMPLETED') {
        fields.completedAt = now();
        fields.closedAt = now();
        const day = manilaDate();
        for (const l of lines) {
          const share = shareOf(l.lineTotalCentavos, o.shareRateBps ?? 0);
          tx.set(ref('farmerSales', `${orderId}_${l.productId}`), {
            orderId, orderNo: o.orderNo, productId: l.productId, farmerId: l.farmerId, farmName: l.farmName ?? null,
            productName: l.productName, category: l.category, unit: l.unit, packContents: l.packContents ?? null,
            quantityHundredths: l.quantityHundredths, unitPriceCentavos: l.unitPriceCentavos,
            lineTotalCentavos: l.lineTotalCentavos, saleCentavos: l.lineTotalCentavos,
            shareRateBps: o.shareRateBps ?? 0, shareCentavos: share, earningCentavos: l.lineTotalCentavos - share,
            completedDay: day, weekStart: weekStartOf(new Date()), completedAt: now(), soldAt: now(), payoutId: null,
          });
        }
      }
      tx.update(oRef, fields);
      txnRecord(tx, orderId, o, txnTypeFor(to), to, paymentStatus, why);
      const msg = {
        ACCEPTED: 'The association accepted your order and is preparing it.',
        REJECTED: `Your order was not accepted: ${why}`,
        CANCELLED: `Your order was cancelled: ${why}`,
        OUT_FOR_DELIVERY: 'Your order is on its way.',
        READY_FOR_PICKUP: 'Your order is ready for pickup at the association.',
        COMPLETED: 'Your order is complete. Thank you!',
      }[to];
      notify(tx, o.buyerId, 'ORDER_STATUS', `Order ${o.orderNo}: ${STATUS[to]}`, msg, orderId);
      audit(tx, `ORDER_${to}`, `orders/${orderId}`, { status: o.status }, { status: to, reason: why }, { orderNo: o.orderNo });
    });
  }

  /** Cancels pending orders past the time limit. Runs when staff open the website (no scheduled jobs). */
  async function expireOverdue(orders, limitHours) {
    let done = 0;
    for (const o of orders) {
      try {
        await changeStatus(o.id, 'CANCELLED', `Not accepted within ${limitHours} hours`, { system: true });
        done++;
      } catch (e) {
        // Someone else moved it first; nothing to do.
      }
    }
    return done;
  }

  async function addNote(orderId, text) {
    const t = text?.trim();
    if (!t) fail('Write a note first.');
    if (t.length > 1000) fail('Keep notes under 1000 characters.');
    const b = F.writeBatch(db);
    b.set(F.doc(F.collection(db, 'orders', orderId, 'notes')), { text: t, by: me().uid, byName: me().name, at: now() });
    await b.commit();
  }

  // ---------------------------------------------------------------- payments

  async function paymentChange(orderId, check, build) {
    const m = me();
    const oRef = ref('orders', orderId);
    return F.runTransaction(db, async (tx) => {
      const o = await mustGet(tx, oRef, 'Order');
      check(o);
      const ctx = { o, counter: null };
      if (build.counter) ctx.counter = await readCounter(tx, build.counter);
      const fields = build.fields(o, ctx.counter ? takeCounter(tx, ctx.counter) : null);
      tx.update(oRef, { ...fields, updatedBy: m.uid, updatedAt: now() });
      if (build.txn) txnRecord(tx, orderId, o, build.txn, o.status, fields.paymentStatus, build.note?.(o, fields) ?? null);
      notify(tx, o.buyerId, 'PAYMENT', build.title(o), build.message(o, fields), orderId);
      audit(tx, build.action, `orders/${orderId}`, { paymentStatus: o.paymentStatus }, { paymentStatus: fields.paymentStatus }, { orderNo: o.orderNo });
      return fields;
    });
  }

  /** Cash handed over at pickup, or handed in by whoever delivered. Issues the payment receipt. */
  function cashReceived(orderId) {
    const m = me();
    return paymentChange(orderId, (o) => {
      if (o.paymentMethod !== 'CASH') fail('This order is paid online, not in cash.');
      if (o.paymentStatus !== 'UNPAID') fail('This order is not waiting for cash.');
      if (['REJECTED', 'CANCELLED', 'PENDING'].includes(o.status)) fail('Accept the order before taking cash.');
    }, {
      counter: 'PR', txn: 'PAYMENT_RECEIVED', action: 'CASH_RECEIVED',
      fields: (o, no) => ({ paymentStatus: 'PAID', paymentReceiptNo: no, paidAt: now(), paidBy: m.uid, paidByName: m.name }),
      note: () => 'Cash',
      title: (o) => `Payment received for ${o.orderNo}`,
      message: (o, f) => `We received your cash payment. Receipt ${f.paymentReceiptNo}.`,
    });
  }

  /** Money returned to the buyer of a cancelled or rejected order. Issues the refund receipt. */
  function recordRefund(orderId, { method, reference }) {
    const m = me();
    if (!['HITPAY', 'CASH'].includes(method)) fail('Choose how the money was returned.');
    const ref_ = method === 'CASH' ? (reference?.trim() || 'cash') : reference?.trim();
    if (!ref_) fail('Enter the HitPay refund reference.');
    if (ref_.length > 60) fail('Keep the reference under 60 characters.');
    return paymentChange(orderId, (o) => {
      if (o.paymentStatus !== 'REFUND_PENDING') fail('This order has no refund waiting.');
    }, {
      counter: 'RF', txn: 'REFUND', action: 'REFUND_RECORDED',
      fields: (o, no) => ({
        paymentStatus: 'REFUNDED', refundReceiptNo: no, refundMethod: method, refundReference: ref_,
        refundedAt: now(), refundedBy: m.uid, refundedByName: m.name,
      }),
      note: () => `${method === 'CASH' ? 'Cash' : 'HitPay'} ${ref_}`,
      title: (o) => `Refund for ${o.orderNo}`,
      message: (o, f) => `We returned your payment ${method === 'CASH' ? 'in cash' : 'through HitPay'}. Refund receipt ${f.refundReceiptNo}.`,
    });
  }

  // ---------------------------------------------------------------- payouts

  /**
   * Releases one farmer's payout. One transaction creates the payout and its slip number, and marks
   * every included sold line (farmerSales row and the order line) with the payout id, so it can never
   * be paid twice.
   */
  async function releasePayout({ farmer, weekStart, saleIds, method, reference, adjustments = [] }) {
    if (!saleIds.length && !adjustments.length) fail('There is nothing to pay.');
    if (saleIds.length > MAX_PAYOUT_LINES) fail(`One payout can include at most ${MAX_PAYOUT_LINES} sold lines. Release the rest as a second payout.`);
    if (!['GCASH', 'CASH'].includes(method)) fail('Choose GCash or cash.');
    if (!reference?.trim()) fail(method === 'GCASH' ? 'Enter the GCash reference.' : 'Enter the name of the person who received the cash.');
    for (const a of adjustments) {
      if (!Number.isInteger(a.amountCentavos) || a.amountCentavos === 0) fail('Each adjustment needs an amount.');
      if (!a.reason?.trim()) fail('Each adjustment needs a reason.');
    }
    const m = me();
    return F.runTransaction(db, async (tx) => {
      const rows = [];
      for (const id of saleIds) {
        const r = await mustGet(tx, ref('farmerSales', id), 'Sale line');
        if (r.farmerId !== farmer.id) fail('A line belongs to another farmer.');
        if (r.payoutId) fail('Some of these lines were just paid by someone else. Refresh the page.');
        rows.push({ id, ...r });
      }
      const counter = await readCounter(tx, 'PS');
      const sum = payoutSummary(rows, adjustments);
      if (sum.earningsCentavos < 0) fail('The adjustments make this payout negative.');
      const pRef = newRef('payouts');
      const slipNo = takeCounter(tx, counter);
      const weekEnd = addDays(weekStart, 6);
      tx.set(pRef, {
        slipNo, farmerId: farmer.id, farmerName: farmer.fullName, farmName: farmer.farmProfile?.farmName ?? null,
        weekStart, weekEnd, periodFrom: weekStart, periodTo: weekEnd,
        lines: sum.lines, saleIds, salesValueCentavos: sum.salesValueCentavos, shareRateBps: sum.shareRateBps,
        shareCentavos: sum.shareCentavos, adjustments: adjustments.map((a) => ({ amountCentavos: a.amountCentavos, reason: a.reason.trim() })),
        adjustmentsCentavos: sum.adjustmentsCentavos, earningsCentavos: sum.earningsCentavos, amountCentavos: sum.earningsCentavos,
        status: 'RELEASED', method, reference: reference.trim(), note: null,
        releasedBy: m.uid, releasedByName: m.name, releasedAt: now(), createdAt: now(),
      });
      for (const r of rows) {
        tx.update(ref('farmerSales', r.id), { payoutId: pRef.id });
        tx.update(ref('orders', r.orderId), new F.FieldPath('items', r.productId, 'payoutId'), pRef.id,
          'updatedBy', m.uid, 'updatedAt', now());
      }
      notify(tx, farmer.id, 'PAYOUT', 'Payout released',
        `Your payout for ${weekStart} to ${weekEnd} was released by ${method === 'GCASH' ? 'GCash' : 'cash'}. Slip ${slipNo}.`);
      audit(tx, 'PAYOUT_RELEASED', `payouts/${pRef.id}`, null, { farmer: farmer.fullName, amount: sum.earningsCentavos, slipNo });
      return { id: pRef.id, slipNo };
    });
  }

  // ---------------------------------------------------------------- couriers

  const OPEN = ['PENDING', 'ACCEPTED', 'OUT_FOR_DELIVERY', 'READY_FOR_PICKUP'];

  /**
   * Hands an accepted delivery order to a courier (or takes it back with courier = null). The courier sees it
   * in the app with the buyer's name, phone and address, and reports picked up / delivered / failed.
   */
  async function assignCourier(orderId, courier) {
    const m = me();
    const oRef = ref('orders', orderId);
    return F.runTransaction(db, async (tx) => {
      const o = await mustGet(tx, oRef, 'Order');
      if (o.fulfillment !== 'DELIVERY') fail('Only delivery orders get a courier.');
      if (!OPEN.includes(o.status)) fail('This order is closed.');
      if (courier && o.status === 'PENDING') fail('Accept the order first. Couriers only get accepted orders.');
      if (courier) {
        const c = await mustGet(tx, ref('users', courier.id), 'Courier');
        if (c.role !== 'COURIER') fail('That account is not a courier.');
        if (c.active === false) fail('That courier account is deactivated.');
        tx.update(oRef, {
          courierId: courier.id, courierName: c.fullName, courierPhone: c.phone ?? null, courierAssignedAt: now(),
          deliveryStatus: 'ASSIGNED', deliveryNote: null, deliveryUpdatedAt: null, updatedAt: now(), updatedBy: m.uid,
        });
        audit(tx, 'COURIER_ASSIGNED', `orders/${orderId}`, { courierId: o.courierId ?? null }, { courierId: courier.id },
          { orderNo: o.orderNo });
        notify(tx, courier.id, 'NEW_ORDER', `Delivery ${o.orderNo}`,
          `Deliver to ${o.deliveryAddress?.recipientName ?? o.buyerName}, ${o.deliveryAddress?.municipality ?? ''}. Open the app for the address and contact number.`);
      } else {
        if (!o.courierId) return;
        tx.update(oRef, {
          courierId: null, courierName: null, courierPhone: null, courierAssignedAt: null,
          deliveryStatus: null, deliveryNote: null, deliveryUpdatedAt: null, updatedAt: now(), updatedBy: m.uid,
        });
        audit(tx, 'COURIER_UNASSIGNED', `orders/${orderId}`, { courierId: o.courierId }, { courierId: null }, { orderNo: o.orderNo });
      }
    });
  }

  // ---------------------------------------------------------------- reviews

  /** Staff remove a review (spam, rude, wrong product), with an audit entry keeping what it said. */
  async function deleteReview(productId, reviewerId) {
    const r = F.doc(db, 'products', productId, 'reviews', reviewerId);
    const cur = await F.getDoc(r);
    if (!cur.exists()) return;
    const d = cur.data();
    const b = F.writeBatch(db);
    b.delete(r);
    audit(b, 'REVIEW_REMOVED', `products/${productId}/reviews/${reviewerId}`,
      { rating: d.rating ?? null, comment: d.comment ?? null, buyerName: d.buyerName ?? null }, null);
    await b.commit();
  }

  // ---------------------------------------------------------------- community board moderation
  // Staff remove posts or comments that break the board's rules and close reports. Each removal
  // closes the reports about it and leaves what it said in the audit log.

  async function reportsAbout(postId, commentId = undefined) {
    const snap = await F.getDocs(F.query(F.collection(db, 'communityReports'), F.where('postId', '==', postId)));
    return snap.docs.filter((d) => commentId === undefined || d.data().commentId === commentId).map((d) => d.ref);
  }

  async function removeCommunityPost(postId) {
    const postRef = ref('communityPosts', postId);
    const cur = await F.getDoc(postRef);
    const reports = await reportsAbout(postId);
    const b = F.writeBatch(db);
    if (cur.exists()) {
      const d = cur.data();
      b.delete(postRef);
      audit(b, 'COMMUNITY_POST_REMOVED', `communityPosts/${postId}`,
        { title: d.title ?? null, body: (d.body ?? '').slice(0, 1000), authorId: d.authorId ?? null, authorName: d.authorName ?? null }, null);
    }
    reports.slice(0, 400).forEach((r) => b.delete(r));
    await b.commit();
    // Its comments go once the post is gone (the rules allow that only then), in batches.
    const comments = await F.getDocs(F.collection(db, 'communityPosts', postId, 'comments'));
    for (let i = 0; i < comments.docs.length; i += 400) {
      const cb = F.writeBatch(db);
      comments.docs.slice(i, i + 400).forEach((c) => cb.delete(c.ref));
      await cb.commit();
    }
  }

  async function removeCommunityComment(postId, commentId) {
    const postRef = ref('communityPosts', postId);
    const cRef = F.doc(db, 'communityPosts', postId, 'comments', commentId);
    const reports = await reportsAbout(postId, commentId);
    await F.runTransaction(db, async (tx) => {
      const post = await tx.get(postRef);
      const c = await tx.get(cRef);
      if (c.exists()) {
        const d = c.data();
        tx.delete(cRef);
        if (post.exists()) tx.update(postRef, { commentCount: Math.max(0, (post.data().commentCount ?? 1) - 1), lastCommentId: commentId });
        audit(tx, 'COMMUNITY_COMMENT_REMOVED', `communityPosts/${postId}/comments/${commentId}`,
          { body: (d.body ?? '').slice(0, 1000), authorId: d.authorId ?? null, authorName: d.authorName ?? null }, null);
      }
      reports.forEach((r) => tx.delete(r));
    });
  }

  async function dismissReport(reportId) {
    const r = ref('communityReports', reportId);
    const cur = await F.getDoc(r);
    if (!cur.exists()) return;
    const d = cur.data();
    const b = F.writeBatch(db);
    b.delete(r);
    audit(b, 'COMMUNITY_REPORT_DISMISSED', `communityReports/${reportId}`,
      { postId: d.postId ?? null, commentId: d.commentId ?? null, reason: d.reason ?? null }, null);
    await b.commit();
  }

  return {
    removeCommunityPost, removeCommunityComment, dismissReport,
    assignCourier, deleteReview,
    getSettings, saveSettings,
    createProfile, updateProfile, saveFarmerPhoto, setActive, setStaffRole, farmerBlockers,
    recordIntake, editListing, changePrice, changeStock, savePhoto,
    changeStatus, expireOverdue, addNote,
    cashReceived, recordRefund,
    releasePayout, suggestedSellBy,
  };
}
