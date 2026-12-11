// Emulator tests for ../firestore.rules.
// Staff writes run the website's own code (web/src/api/api.js). Buyer writes mirror the Android
// app's OrderRepository (checkout, cancel) in buyer.js.
// Run: cd firebase/rules-tests && npm install && npm test   (needs Java for the emulator)
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import * as F from 'firebase/firestore';
import { makeApi } from '../../web/src/api/api.js';
import * as C from './community.js';
import { placeOrder, buyerCancel, collectAtPickup, courierUpdate, courierCashDelivered, courierRetry, courierPickUp, completeRaw } from './buyer.js';

const { doc, getDoc, getDocs, setDoc, updateDoc, writeBatch, serverTimestamp, Timestamp, collection, query, where, limit } = F;

let env;
const COURIER = 'carlo', COURIER2 = 'dina', ADMIN = 'ana', STAFF = 'sam', STAFF2 = 'tess', FARMER = 'ador', OTHER_FARMER = 'nena', BUYER = 'maria',
  BUYER2 = 'jose', GONE = 'gone';

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-aniprince',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => env.cleanup());

const now = () => Timestamp.now();
const farm = (name) => ({ farmName: name, barangay: 'San Jose', municipality: 'Malolos', province: 'Bulacan',
  producedCategories: ['VEGETABLES'], producerAttestation: true });

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const t = now();
    const base = { createdAt: t, updatedAt: t, active: true };
    await setDoc(doc(db, 'users', ADMIN), { ...base, role: 'ADMIN', fullName: 'Ana Admin', email: 'ana@coop.ph', phone: null });
    await setDoc(doc(db, 'users', STAFF), { ...base, role: 'STAFF', fullName: 'Sam Staff', email: 'sam@coop.ph', phone: null });
    await setDoc(doc(db, 'users', STAFF2), { ...base, role: 'STAFF', fullName: 'Tess', email: 'tess@coop.ph', phone: null, active: false });
    await setDoc(doc(db, 'users', FARMER), { ...base, role: 'FARMER', fullName: 'Ador Cruz', phone: '09171234567',
      farmProfile: farm("Dela Cruz Farm"), payoutMethod: 'GCASH', gcashNumber: '09171234567', gcashName: 'Ador Cruz' });
    await setDoc(doc(db, 'users', OTHER_FARMER), { ...base, role: 'FARMER', fullName: 'Nena Reyes', phone: '09171234568',
      farmProfile: farm('Nena Farm'), payoutMethod: 'CASH' });
    await setDoc(doc(db, 'users', BUYER), { ...base, role: 'CUSTOMER', fullName: 'Maria Santos', phone: '09181112222' });
    await setDoc(doc(db, 'users', BUYER2), { ...base, role: 'CUSTOMER', fullName: 'Jose', phone: '09181113333' });
    await setDoc(doc(db, 'users', COURIER), { ...base, role: 'COURIER', fullName: 'Carlo Rider', phone: '09191234567' });
    await setDoc(doc(db, 'users', COURIER2), { ...base, role: 'COURIER', fullName: 'Dina Rider', phone: '09191234568' });
    await setDoc(doc(db, 'users', GONE), { ...base, role: 'CUSTOMER', fullName: 'Gone', phone: '09181114444', active: false });
    await setDoc(doc(db, 'settings', 'main'), {
      shareRateBps: 800, deliveryEnabled: true, deliveryFeeCentavos: 5000, deliveryArea: 'Within Malolos only',
      pickupAddress: 'Co-op hall', pickupHours: '7 AM to 5 PM', pendingLimitHours: 24, nearSellByDays: 2, lowStockUnits: 5, lastAuditId: 'seed', updatedBy: ADMIN, updatedAt: t,
    });
  });
});

const as = (uid) => env.authenticatedContext(uid).firestore();
const profile = async (uid) => {
  let out;
  await env.withSecurityRulesDisabled(async (c) => { out = { id: uid, ...(await getDoc(doc(c.firestore(), 'users', uid))).data() }; });
  return out;
};
const peek = async (path) => {
  let out;
  await env.withSecurityRulesDisabled(async (c) => { out = (await getDoc(doc(c.firestore(), ...path.split('/')))).data(); });
  return out;
};

function api(uid, name = uid, role = 'STAFF') {
  return makeApi(F, as(uid), () => ({ uid, name, role }));
}

// A listing with stock, made through the website's intake.
async function listTomatoes(units = 50, extra = {}) {
  const farmer = await profile(FARMER);
  return api(STAFF, 'Sam Staff').recordIntake({
    farmer, quantityHundredths: units * 100, receivedDate: '2026-12-04', sellByDate: '2026-12-08',
    agreedPriceCentavos: 8000, bulkPriceCentavos: 7200, bulkMinHundredths: 1000, farmerAgreedName: 'Ador Cruz',
    listing: { name: 'Diamante Tomatoes', category: 'VEGETABLES', unit: 'PACK', packContents: '1 kg', packWeightGrams: 1000,
      marketPricePerKgCentavos: 9500 },
    ...extra,
  });
}

async function listMangoes(units = 20) {
  const farmer = await profile(OTHER_FARMER);
  return api(STAFF, 'Sam Staff').recordIntake({
    farmer, quantityHundredths: units * 100, receivedDate: '2026-12-04', sellByDate: '2026-12-10',
    agreedPriceCentavos: 15000, farmerAgreedName: 'Nena Reyes',
    listing: { name: 'Carabao Mango', category: 'FRUITS', unit: 'PACK', packContents: '1 kg' },
  });
}

async function product(id) {
  return peek(`products/${id}`);
}

// ------------------------------------------------------------------------------------------------

describe('accounts and roles', () => {
  it('lets a person sign up only as an active customer', async () => {
    const db = as('newbie');
    const p = { fullName: 'New', phone: '09170000001', createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
    await assertFails(setDoc(doc(db, 'users', 'newbie'), { ...p, role: 'FARMER', farmProfile: farm('x'), payoutMethod: 'CASH' }));
    await assertFails(setDoc(doc(db, 'users', 'newbie'), { ...p, role: 'STAFF' }));
    await assertFails(setDoc(doc(db, 'users', 'newbie'), { ...p, role: 'ADMIN' }));
    await assertSucceeds(setDoc(doc(db, 'users', 'newbie'), { ...p, role: 'CUSTOMER', active: true }));
  });

  it('never lets a person change their own role or active flag', async () => {
    const db = as(BUYER);
    await assertFails(updateDoc(doc(db, 'users', BUYER), { role: 'ADMIN', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(db, 'users', STAFF), { role: 'ADMIN', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(STAFF), 'users', STAFF), { role: 'ADMIN', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(GONE), 'users', GONE), { active: true, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(db, 'users', BUYER), { isBusiness: true, businessName: 'Kusina ni Maria', updatedAt: serverTimestamp() }));
  });

  it('lets a person add a photo, birthday, gender and bio to their own profile', async () => {
    const me = doc(as(BUYER), 'users', BUYER);
    await assertSucceeds(updateDoc(me, { birthDate: '1990-05-21', gender: 'Female', bio: 'Buys for her carinderia',
      photoUrl: 'https://firebasestorage.googleapis.com/x.jpg', updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(doc(as(FARMER), 'users', FARMER), { gender: 'Male', birthDate: '1968-01-02', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(me, { gender: 'Robot', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(me, { birthDate: 'May 21', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(me, { bio: 'x'.repeat(201), updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(me, { birthDate: null, gender: null, bio: null, photoUrl: null, updatedAt: serverTimestamp() }));
  });

  it('lets staff create farmers but only an admin create staff', async () => {
    const farmerProfile = { role: 'FARMER', fullName: 'Lito', phone: '09175550000', email: 'lito@x.ph',
      farmProfile: farm('Lito Farm'), payoutMethod: 'GCASH', gcashNumber: '09175550000', gcashName: 'Lito' };
    await assertSucceeds(api(STAFF).createProfile('lito', farmerProfile));
    await assertFails(api(STAFF).createProfile('kim', { role: 'STAFF', fullName: 'Kim', email: 'kim@x.ph' }));
    await assertSucceeds(api(ADMIN, 'Ana', 'ADMIN').createProfile('kim', { role: 'STAFF', fullName: 'Kim', email: 'kim@x.ph' }));
    await assertFails(api(STAFF).createProfile('bad', { ...farmerProfile, payoutMethod: 'GCASH', gcashNumber: null }));
  });

  it('lets an admin deactivate staff, never themselves or the last admin', async () => {
    const admin = api(ADMIN, 'Ana', 'ADMIN');
    await assertSucceeds(admin.setActive(STAFF, false, await profile(STAFF)));
    await assert.rejects(admin.setActive(ADMIN, false, await profile(ADMIN)), /your own/);
    await assertFails(api(STAFF).updateProfile(ADMIN, { active: false }));
    await assert.rejects(admin.setStaffRole(ADMIN, 'STAFF'), /own role/);
  });

  it('refuses everything to a deactivated account', async () => {
    await assertFails(getDoc(doc(as(STAFF2), 'users', FARMER)));
    await assertFails(api(STAFF2).saveSettings({}));
    await listTomatoes();
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: (await firstProductId()), units: 1 }]);
    await assertFails(api(STAFF2).changeStatus(orderId, 'ACCEPTED'));
    await assertFails(placeOrder(as(GONE), GONE, [{ productId: await firstProductId(), units: 1 }]));
  });

  it('will not deactivate a farmer who still has stock at the association', async () => {
    await listTomatoes();
    await assert.rejects(api(STAFF).setActive(FARMER, false, await profile(FARMER)), /still has stock/);
    await assertSucceeds(api(STAFF).setActive(OTHER_FARMER, false, await profile(OTHER_FARMER)));
  });
});

async function firstProductId(name = 'Diamante Tomatoes') {
  let id;
  await env.withSecurityRulesDisabled(async (c) => {
    const s = await getDocs(query(collection(c.firestore(), 'products'), where('name', '==', name)));
    id = s.docs[0]?.id;
  });
  return id;
}

describe('farmer photos', () => {
  const pic = 'data:image/jpeg;base64,' + 'A'.repeat(2000);
  it('lets staff set and remove a farmer photo that everyone can read', async () => {
    await assertSucceeds(api(STAFF, 'Sam Staff').saveFarmerPhoto(FARMER, pic));
    assert.equal((await peek(`farmerPhotos/${FARMER}`)).dataUrl, pic);
    await assertSucceeds(getDoc(doc(env.unauthenticatedContext().firestore(), 'farmerPhotos', FARMER)));
    await assertSucceeds(getDoc(doc(as(BUYER), 'farmerPhotos', FARMER)));
    await assertSucceeds(api(STAFF, 'Sam Staff').saveFarmerPhoto(FARMER, null));
    assert.equal(await peek(`farmerPhotos/${FARMER}`), undefined);
  });
  it('refuses photos from non-staff, for non-farmers, and oversized or non-image data', async () => {
    const t = serverTimestamp();
    await assertFails(setDoc(doc(as(FARMER), 'farmerPhotos', FARMER), { dataUrl: pic, updatedBy: FARMER, updatedAt: t }));
    await assertFails(setDoc(doc(as(BUYER), 'farmerPhotos', FARMER), { dataUrl: pic, updatedBy: BUYER, updatedAt: t }));
    await assertFails(setDoc(doc(as(STAFF), 'farmerPhotos', BUYER), { dataUrl: pic, updatedBy: STAFF, updatedAt: t }));
    await assertFails(setDoc(doc(as(STAFF), 'farmerPhotos', FARMER), { dataUrl: 'javascript:alert(1)', updatedBy: STAFF, updatedAt: t }));
    await assertFails(setDoc(doc(as(STAFF), 'farmerPhotos', FARMER), { dataUrl: 'data:image/jpeg;base64,' + 'A'.repeat(210000), updatedBy: STAFF, updatedAt: t }));
    await assertFails(setDoc(doc(as(STAFF), 'farmerPhotos', FARMER), { dataUrl: pic, updatedBy: STAFF, updatedAt: t, extra: 1 }));
    await assertSucceeds(setDoc(doc(as(STAFF), 'farmerPhotos', FARMER), { dataUrl: pic, updatedBy: STAFF, updatedAt: t }));
  });
});

describe('settings', () => {
  it('lets only an admin change settings, always with an audit entry', async () => {
    const values = { shareRateBps: 1000, deliveryEnabled: false, deliveryFeeCentavos: 6000, pendingLimitHours: 12 };
    await assertFails(api(STAFF).saveSettings(values));
    await assertSucceeds(api(ADMIN, 'Ana', 'ADMIN').saveSettings(values));
    const s = await peek('settings/main');
    assert.equal(s.shareRateBps, 1000);
    const log = await peek(`auditLogs/${s.lastAuditId}`);
    assert.equal(log.action, 'SETTINGS_CHANGED');
    assert.equal(log.before.shareRateBps, 800);
    // a settings write without its audit entry is refused
    await assertFails(setDoc(doc(as(ADMIN), 'settings', 'main'), { ...s, shareRateBps: 0, lastAuditId: 'nope',
      updatedBy: ADMIN, updatedAt: serverTimestamp() }));
  });

  it('lets everyone signed in read settings', async () => {
    await assertSucceeds(getDoc(doc(as(BUYER), 'settings', 'main')));
    await assertSucceeds(getDoc(doc(as(FARMER), 'settings', 'main')));
  });
});

describe('intake, listings, prices and stock', () => {
  it('creates a listing from an intake with its stock movement and price record', async () => {
    const id = await listTomatoes(50);
    const p = await product(id);
    assert.equal(p.availableHundredths, 5000);
    assert.equal(p.farmName, 'Dela Cruz Farm');
    const mv = await peek(`stockMovements/${p.lastMovementId}`);
    assert.equal(mv.type, 'INTAKE');
    assert.equal(mv.by, STAFF);
  });

  it('adds a later intake to the same listing', async () => {
    const id = await listTomatoes(50);
    const farmer = await profile(FARMER);
    await assertSucceeds(api(STAFF).recordIntake({ farmer, productId: id, quantityHundredths: 1000, receivedDate: '2026-12-05',
      sellByDate: '2026-12-09', agreedPriceCentavos: 8000, bulkPriceCentavos: 7200, bulkMinHundredths: 1000, farmerAgreedName: 'Ador' }));
    assert.equal((await product(id)).availableHundredths, 6000);
  });

  it('refuses a farmer or buyer writing products, and stock or price changes without their record', async () => {
    const id = await listTomatoes();
    await assertFails(updateDoc(doc(as(FARMER), 'products', id), { priceCentavos: 1, updatedAt: serverTimestamp(), updatedBy: FARMER }));
    await assertFails(updateDoc(doc(as(BUYER), 'products', id), { availableHundredths: 99900, updatedAt: serverTimestamp(), updatedBy: BUYER }));
    await assertFails(updateDoc(doc(as(STAFF), 'products', id), { availableHundredths: 99900, inStock: true, updatedAt: serverTimestamp(), updatedBy: STAFF }));
    await assertFails(updateDoc(doc(as(STAFF), 'products', id), { priceCentavos: 100, updatedAt: serverTimestamp(), updatedBy: STAFF }));
  });

  it('changes a price only with the farmer\'s agreement recorded', async () => {
    const id = await listTomatoes();
    await assert.rejects(api(STAFF).changePrice(id, { priceCentavos: 7000, reason: 'MARKDOWN', farmerAgreedName: '' }), /Farmer agreed/);
    await assertSucceeds(api(STAFF).changePrice(id, { priceCentavos: 7000, reason: 'MARKDOWN', farmerAgreedName: 'Ador Cruz' }));
    const p = await product(id);
    assert.equal(p.priceCentavos, 7000);
    const pc = await peek(`priceChanges/${p.lastPriceChangeId}`);
    assert.deepEqual([pc.oldPrice, pc.newPrice, pc.reason, pc.farmerAgreed], [8000, 7000, 'MARKDOWN', true]);
  });

  it('marks unsold stock returned or spoiled, never stock held by orders', async () => {
    const id = await listTomatoes(5);
    await placeOrder(as(BUYER), BUYER, [{ productId: id, units: 3 }], { fulfillment: 'PICKUP' });
    await assert.rejects(api(STAFF).changeStock(id, { type: 'SPOILED', deltaHundredths: -400, reason: 'rotten' }), /held by open orders/);
    await assertSucceeds(api(STAFF).changeStock(id, { type: 'RETURNED', deltaHundredths: -200, reason: 'Farmer took it back' }));
    const p = await product(id);
    assert.deepEqual([p.availableHundredths, p.reservedHundredths, p.inStock], [0, 300, false]);
  });

  it('shows buyers active listings, farmers their own, staff everything', async () => {
    const id = await listTomatoes();
    await api(STAFF).editListing(id, { ...(await product(id)), status: 'ARCHIVED' });
    await assertFails(getDoc(doc(as(BUYER), 'products', id)));
    await assertSucceeds(getDoc(doc(as(FARMER), 'products', id)));
    await assertFails(getDoc(doc(as(OTHER_FARMER), 'products', id)));
    await assertSucceeds(getDoc(doc(as(STAFF), 'products', id)));
    await assertSucceeds(getDocs(query(collection(as(BUYER), 'products'), where('status', '==', 'ACTIVE'), limit(500))));
  });

  it('keeps intakes, price changes and stock movements away from buyers and other farmers', async () => {
    await listTomatoes();
    await assertFails(getDocs(collection(as(BUYER), 'stockMovements')));
    await assertSucceeds(getDocs(query(collection(as(FARMER), 'stockMovements'), where('farmerId', '==', FARMER))));
    await assertFails(getDocs(query(collection(as(OTHER_FARMER), 'intakes'), where('farmerId', '==', FARMER))));
    await assertSucceeds(getDocs(query(collection(as(FARMER), 'intakes'), where('farmerId', '==', FARMER))));
  });
});

describe('checkout (one order per cart)', () => {
  it('places one order for products from two farmers, priced from the products and settings', async () => {
    const t = await listTomatoes(50);
    const m = await listMangoes(20);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 2 }, { productId: m, units: 1 }]);
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.subtotalCentavos, 2 * 8000 + 15000);
    assert.equal(o.totalCentavos, o.subtotalCentavos + 5000);
    assert.equal(o.shareRateBps, 800);
    assert.match(o.orderReceiptNo, /^OR-\d{8}-0001$/);
    assert.equal(o.items[m].farmerId, OTHER_FARMER);
    assert.deepEqual([(await product(t)).availableHundredths, (await product(t)).reservedHundredths], [4800, 200]);
  });

  it('gives the bulk price to any buyer who reaches the minimum', async () => {
    const t = await listTomatoes(50);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 10 }], { fulfillment: 'PICKUP' });
    assert.equal((await peek(`orders/${orderId}`)).items[t].unitPriceCentavos, 7200);
  });

  it('numbers order receipts one after another', async () => {
    const t = await listTomatoes(50);
    await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 1 }], { fulfillment: 'PICKUP' });
    const { orderId } = await placeOrder(as(BUYER2), BUYER2, [{ productId: t, units: 1 }], { fulfillment: 'PICKUP' });
    assert.match((await peek(`orders/${orderId}`)).orderReceiptNo, /-0002$/);
  });

  it('rejects a tampered price, total, delivery fee, share rate or receipt number', async () => {
    const t = await listTomatoes(50);
    for (const tamper of [
      (o) => { o.items[t].unitPriceCentavos = 100; o.items[t].lineTotalCentavos = 100; o.subtotalCentavos = 100; o.totalCentavos = 5100; },
      (o) => { o.totalCentavos = 1; },
      (o) => { o.deliveryFeeCentavos = 0; o.totalCentavos = o.subtotalCentavos; },
      (o) => { o.shareRateBps = 0; },
      (o) => { o.orderReceiptNo = o.orderReceiptNo.replace(/\d{4}$/, '0099'); },
    ]) {
      await assertFails(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 2 }], { tamper }));
    }
  });

  it('rejects an order that does not reserve its stock, oversells, or has fractional units', async () => {
    const t = await listTomatoes(5);
    await assertFails(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 2 }], { skipReserve: true }));
    await assertFails(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 6 }], { force: true }));
    await assertFails(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 1.5 }], { force: true }));
  });

  it('refuses delivery when the association has turned it off', async () => {
    const t = await listTomatoes(5);
    await api(ADMIN, 'Ana', 'ADMIN').saveSettings({ ...(await peek('settings/main')), deliveryEnabled: false });
    await assertFails(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 1 }], { fulfillment: 'DELIVERY', force: true }));
    await assertSucceeds(placeOrder(as(BUYER), BUYER, [{ productId: t, units: 1 }], { fulfillment: 'PICKUP' }));
  });

  it('accepts 8 different products in one order (the most allowed) and refuses 9', async () => {
    const ids = [];
    for (let i = 0; i < 9; i++) {
      ids.push(await api(STAFF).recordIntake({ farmer: await profile(FARMER), quantityHundredths: 500, receivedDate: '2026-12-04',
        sellByDate: '2026-12-08', agreedPriceCentavos: 1000 + i, farmerAgreedName: 'Ador',
        listing: { name: `Veg ${i}`, category: 'VEGETABLES', unit: 'BUNDLE', packContents: 'bundle' } }));
    }
    await assertFails(placeOrder(as(BUYER), BUYER, ids.map((productId) => ({ productId, units: 1 }))));
    const { orderId } = await placeOrder(as(BUYER), BUYER, ids.slice(0, 8).map((productId) => ({ productId, units: 1 })));
    await assertSucceeds(api(STAFF).changeStatus(orderId, 'ACCEPTED'));
    await assertSucceeds(buyerCancel(as(BUYER), BUYER, orderId, 'Ordered by mistake'));
    assert.equal((await product(ids[7])).availableHundredths, 500);
  });
});

describe('order processing by staff', () => {
  async function pendingOrder(opts = {}) {
    const t = await listTomatoes(50);
    const m = await listMangoes(20);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 3 }, { productId: m, units: 2 }], opts);
    return { t, m, orderId };
  }

  it('accepts: reserved stock becomes sold, with history, record and notification', async () => {
    const { t, orderId } = await pendingOrder();
    await assertSucceeds(api(STAFF, 'Sam Staff').changeStatus(orderId, 'ACCEPTED'));
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.status, 'ACCEPTED');
    assert.equal(o.statusHistory.at(-1).byName, 'Sam Staff');
    assert.deepEqual([(await product(t)).availableHundredths, (await product(t)).reservedHundredths], [4700, 0]);
    assert.ok(await peek(`transactions/${orderId}-ORDER_ACCEPTED`));
  });

  it('lets only one of two staff accept the same order', async () => {
    const { orderId } = await pendingOrder();
    const results = await Promise.allSettled([api(STAFF).changeStatus(orderId, 'ACCEPTED'), api(ADMIN, 'Ana', 'ADMIN').changeStatus(orderId, 'ACCEPTED')]);
    assert.equal(results.filter((r) => r.status === 'fulfilled').length, 1);
    assert.equal((await peek(`orders/${orderId}`)).statusHistory.length, 2);
  });

  it('rejects with a reason and puts the stock back on sale', async () => {
    const { t, orderId } = await pendingOrder();
    await assert.rejects(api(STAFF).changeStatus(orderId, 'REJECTED', ''), /reason/);
    await assertSucceeds(api(STAFF).changeStatus(orderId, 'REJECTED', 'Out of stock'));
    assert.deepEqual([(await product(t)).availableHundredths, (await product(t)).reservedHundredths], [5000, 0]);
  });

  it('refuses a status change that skips the stock update', async () => {
    const { orderId } = await pendingOrder();
    const o = await peek(`orders/${orderId}`);
    const db = as(STAFF);
    const b = writeBatch(db);
    b.update(doc(db, 'orders', orderId), { status: 'ACCEPTED', statusHistory: [...o.statusHistory,
      { from: 'PENDING', to: 'ACCEPTED', at: now(), by: STAFF, byName: 'Sam', role: 'STAFF', reason: null }],
      updatedBy: STAFF, updatedAt: serverTimestamp() });
    b.set(doc(db, 'transactions', `${orderId}-ORDER_ACCEPTED`), { type: 'ORDER_ACCEPTED', orderId, orderNo: o.orderNo,
      buyerId: BUYER, amountCentavos: o.totalCentavos, paymentMethod: o.paymentMethod, orderStatusAfter: 'ACCEPTED',
      paymentStatusAfter: 'UNPAID', by: STAFF, createdAt: serverTimestamp() });
    await assertFails(b.commit());
  });

  it('does not let a buyer or farmer accept, or staff skip a step', async () => {
    const { orderId } = await pendingOrder();
    const o = await peek(`orders/${orderId}`);
    for (const uid of [BUYER, FARMER]) {
      await assertFails(updateDoc(doc(as(uid), 'orders', orderId), { status: 'ACCEPTED', updatedBy: uid, updatedAt: serverTimestamp(),
        statusHistory: [...o.statusHistory, { to: 'ACCEPTED', by: uid }] }));
    }
    await assert.rejects(api(STAFF).changeStatus(orderId, 'COMPLETED'), /can't be moved/);
  });

  it('runs a cash pickup order to the end and writes the farmer sales lines', async () => {
    const { t, m, orderId } = await pendingOrder({ fulfillment: 'PICKUP', paymentMethod: 'CASH' });
    const staff = api(STAFF, 'Sam Staff');
    await staff.changeStatus(orderId, 'ACCEPTED');
    await staff.changeStatus(orderId, 'READY_FOR_PICKUP');
    await assert.rejects(staff.changeStatus(orderId, 'COMPLETED'), /cash/);
    await assertSucceeds(staff.cashReceived(orderId));
    await assertSucceeds(staff.changeStatus(orderId, 'COMPLETED'));
    const o = await peek(`orders/${orderId}`);
    assert.match(o.paymentReceiptNo, /^PR-\d{8}-0001$/);
    const sale = await peek(`farmerSales/${orderId}_${t}`);
    assert.equal(sale.lineTotalCentavos, 24000);
    assert.equal(sale.shareCentavos, 1920);
    assert.equal(sale.earningCentavos, 22080);
    assert.ok(await peek(`farmerSales/${orderId}_${m}`));
  });

  it('lets staff at the app\'s pickup screen take cash and mark collected', async () => {
    const { orderId } = await pendingOrder({ fulfillment: 'PICKUP', paymentMethod: 'CASH' });
    await api(STAFF).changeStatus(orderId, 'ACCEPTED');
    await api(STAFF).changeStatus(orderId, 'READY_FOR_PICKUP');
    await assertSucceeds(collectAtPickup(as(STAFF), STAFF, orderId));
    assert.equal((await peek(`orders/${orderId}`)).status, 'COMPLETED');
  });

  // What the HitPay server does (Admin SDK, no rules) once HitPay confirms the payment.
  async function hitpayPaid(orderId) {
    await env.withSecurityRulesDisabled((ctx) => updateDoc(doc(ctx.firestore(), `orders/${orderId}`), {
      paymentStatus: 'PAID', paymentReceiptNo: 'PR-20261207-0001', paidBy: 'hitpay', paidByName: 'HitPay',
      paidAt: serverTimestamp(), hitpayRequestId: 'pr1', paymentReference: 'pay1' }));
  }

  it('takes HitPay or cash orders only', async () => {
    await assert.rejects(pendingOrder({ paymentMethod: 'MAYA' }));
    const { orderId } = await pendingOrder({ paymentMethod: 'HITPAY' });
    assert.equal((await peek(`orders/${orderId}`)).paymentMethod, 'HITPAY');
  });

  it('lets only the HitPay server mark a HitPay order paid', async () => {
    const { orderId } = await pendingOrder({ paymentMethod: 'HITPAY' });
    await assertFails(updateDoc(doc(as(BUYER), `orders/${orderId}`), { paymentReference: 'x', updatedBy: BUYER, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(BUYER), `orders/${orderId}`), { paymentStatus: 'PAID', updatedBy: BUYER, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(as(BUYER), `orders/${orderId}`), { hitpayRequestId: 'x', updatedBy: BUYER, updatedAt: serverTimestamp() }));
    await assert.rejects(api(STAFF).cashReceived(orderId));
    await hitpayPaid(orderId);
    await api(STAFF).changeStatus(orderId, 'ACCEPTED');
    assert.equal((await peek(`orders/${orderId}`)).paymentStatus, 'PAID');
  });

  it('makes a cancelled paid order refund pending, then refunded with a receipt', async () => {
    const { orderId } = await pendingOrder({ paymentMethod: 'HITPAY' });
    await hitpayPaid(orderId);
    await api(STAFF).changeStatus(orderId, 'ACCEPTED');
    await assertSucceeds(buyerCancel(as(BUYER), BUYER, orderId, 'Changed my mind'));
    assert.equal((await peek(`orders/${orderId}`)).paymentStatus, 'REFUND_PENDING');
    await assertSucceeds(api(STAFF).recordRefund(orderId, { method: 'HITPAY', reference: '5550001112223' }));
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.paymentStatus, 'REFUNDED');
    assert.match(o.refundReceiptNo, /^RF-/);
  });

  it('lets the buyer cancel only while pending or accepted, and puts stock back', async () => {
    const { t, orderId } = await pendingOrder({ fulfillment: 'DELIVERY' });
    await api(STAFF).changeStatus(orderId, 'ACCEPTED');
    await assertSucceeds(buyerCancel(as(BUYER), BUYER, orderId, 'Wrong address'));
    assert.deepEqual([(await product(t)).availableHundredths, (await product(t)).reservedHundredths], [5000, 0]);
    const second = await pendingOrder({ fulfillment: 'DELIVERY' });
    await api(STAFF).changeStatus(second.orderId, 'ACCEPTED');
    await api(STAFF).changeStatus(second.orderId, 'OUT_FOR_DELIVERY');
    await assertFails(buyerCancel(as(BUYER), BUYER, second.orderId, 'Too late'));
    await assertFails(buyerCancel(as(BUYER2), BUYER2, orderId, 'Not mine'));
  });

  it('expires pending orders past the time limit as the system', async () => {
    const { orderId } = await pendingOrder();
    assert.equal(await api(STAFF).expireOverdue([{ id: orderId }], 24), 1);
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.status, 'CANCELLED');
    assert.equal(o.statusHistory.at(-1).role, 'SYSTEM');
  });

  it('keeps internal notes away from the buyer', async () => {
    const { orderId } = await pendingOrder();
    await assertSucceeds(api(STAFF).addNote(orderId, 'Call before delivering'));
    await assertFails(getDocs(collection(as(BUYER), 'orders', orderId, 'notes')));
    await assertSucceeds(getDocs(collection(as(STAFF), 'orders', orderId, 'notes')));
  });

  it('shows an order to its buyer and staff, never to farmers or other buyers', async () => {
    const { orderId } = await pendingOrder();
    await assertSucceeds(getDoc(doc(as(BUYER), 'orders', orderId)));
    await assertSucceeds(getDoc(doc(as(STAFF), 'orders', orderId)));
    await assertFails(getDoc(doc(as(FARMER), 'orders', orderId)));
    await assertFails(getDoc(doc(as(BUYER2), 'orders', orderId)));
    await assertFails(getDocs(query(collection(as(FARMER), 'transactions'), where('buyerId', '==', BUYER))));
  });
});

describe('payouts', () => {
  async function completedOrder() {
    const t = await listTomatoes(50);
    const m = await listMangoes(20);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 3 }, { productId: m, units: 2 }],
      { fulfillment: 'PICKUP', paymentMethod: 'CASH' });
    const staff = api(STAFF, 'Sam Staff');
    await staff.changeStatus(orderId, 'ACCEPTED');
    await staff.changeStatus(orderId, 'READY_FOR_PICKUP');
    await staff.cashReceived(orderId);
    await staff.changeStatus(orderId, 'COMPLETED');
    return { t, m, orderId };
  }

  it('releases a farmer\'s payout once, marking every line it paid', async () => {
    const { t, orderId } = await completedOrder();
    const farmer = await profile(FARMER);
    const sale = await peek(`farmerSales/${orderId}_${t}`);
    const input = { farmer, weekStart: sale.weekStart, saleIds: [`${orderId}_${t}`], method: 'GCASH', reference: '1112223334445',
      adjustments: [{ amountCentavos: 500, reason: 'Short last week' }] };
    const { id, slipNo } = await api(STAFF, 'Sam Staff').releasePayout(input);
    assert.match(slipNo, /^PS-\d{8}-0001$/);
    const p = await peek(`payouts/${id}`);
    assert.deepEqual([p.salesValueCentavos, p.shareCentavos, p.earningsCentavos], [24000, 1920, 22580]);
    assert.equal((await peek(`farmerSales/${orderId}_${t}`)).payoutId, id);
    assert.equal((await peek(`orders/${orderId}`)).items[t].payoutId, id);
    await assert.rejects(api(STAFF).releasePayout(input), /just paid/);
  });

  it('never lets a released payout change', async () => {
    const { t, orderId } = await completedOrder();
    const sale = await peek(`farmerSales/${orderId}_${t}`);
    const { id } = await api(STAFF).releasePayout({ farmer: await profile(FARMER), weekStart: sale.weekStart,
      saleIds: [`${orderId}_${t}`], method: 'CASH', reference: 'Ador Cruz' });
    await assertFails(updateDoc(doc(as(ADMIN), 'payouts', id), { earningsCentavos: 1 }));
    await assertFails(updateDoc(doc(as(STAFF), 'farmerSales', `${orderId}_${t}`), { payoutId: null }));
  });

  it('shows a farmer their own sales lines and payouts only, with no buyer details', async () => {
    const { t, m, orderId } = await completedOrder();
    await assertSucceeds(getDocs(query(collection(as(FARMER), 'farmerSales'), where('farmerId', '==', FARMER))));
    await assertFails(getDoc(doc(as(FARMER), 'farmerSales', `${orderId}_${m}`)));
    await assertFails(getDocs(query(collection(as(BUYER), 'farmerSales'), where('farmerId', '==', FARMER))));
    const row = await peek(`farmerSales/${orderId}_${t}`);
    assert.ok(!('buyerId' in row) && !('buyerName' in row));
    await assertFails(setDoc(doc(as(FARMER), 'farmerSales', 'x'), { farmerId: FARMER }));
    await assertFails(setDoc(doc(as(FARMER), 'payouts', 'x'), { farmerId: FARMER }));
  });
});

describe('logs and notifications', () => {
  it('never lets a log change', async () => {
    const id = await listTomatoes();
    const p = await product(id);
    for (const path of [`stockMovements/${p.lastMovementId}`, `priceChanges/${p.lastPriceChangeId}`]) {
      await assertFails(updateDoc(doc(as(ADMIN), ...path.split('/')), { by: 'x' }));
    }
    await assertFails(setDoc(doc(as(STAFF), 'auditLogs', 'fake'), { action: 'X', by: ADMIN, at: serverTimestamp() }));
  });

  it('lets a person read their notifications and only mark them read', async () => {
    const id = await listTomatoes();
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: id, units: 1 }]);
    await api(STAFF).changeStatus(orderId, 'ACCEPTED');
    const mine = await getDocs(query(collection(as(BUYER), 'notifications'), where('userId', '==', BUYER)));
    assert.equal(mine.size, 1);
    const n = mine.docs[0];
    await assertFails(updateDoc(n.ref, { title: 'x' }));
    await assertSucceeds(updateDoc(n.ref, { read: true }));
    await assertFails(setDoc(doc(as(BUYER), 'notifications', 'x'), { userId: BUYER, title: 'x', message: 'x', read: false, createdAt: serverTimestamp() }));
  });
});

describe('donations', () => {
  beforeEach(async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      await setDoc(doc(db, 'donations', 'd1'), { donorId: BUYER, donorName: 'Maria Santos', amountCentavos: 10000,
        message: '', status: 'PAID', receiptNo: 'DR-20261209-0001', createdAt: now() });
      await setDoc(doc(db, 'donations', 'd2'), { donorId: BUYER2, donorName: 'Jose', amountCentavos: 5000,
        message: '', status: 'PENDING', createdAt: now() });
    });
  });

  it('shows donors their own donations and staff all of them', async () => {
    const mine = await assertSucceeds(getDocs(query(collection(as(BUYER), 'donations'), where('donorId', '==', BUYER), limit(200))));
    assert.equal(mine.size, 1);
    await assertFails(getDoc(doc(as(BUYER), 'donations', 'd2')));
    await assertFails(getDocs(collection(as(BUYER), 'donations')));
    await assertFails(getDoc(doc(as(FARMER), 'donations', 'd1')));
    await assertSucceeds(getDocs(collection(as(STAFF), 'donations')));
  });

  it('lets only the payment server write donations', async () => {
    await assertFails(setDoc(doc(as(BUYER), 'donations', 'd3'), { donorId: BUYER, amountCentavos: 10000, status: 'PAID' }));
    await assertFails(updateDoc(doc(as(BUYER2), 'donations', 'd2'), { status: 'PAID' }));
    await assertFails(updateDoc(doc(as(ADMIN), 'donations', 'd2'), { status: 'PAID' }));
  });
});

describe('product reviews', () => {
  const review = (extra = {}) => ({ buyerId: BUYER, buyerName: 'Maria Santos', rating: 5, comment: 'Very fresh',
    orderId: 'o1', createdAt: serverTimestamp(), updatedAt: serverTimestamp(), ...extra });
  const seed = async (status) => env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await setDoc(doc(db, 'products', 'p1'), { name: 'Pechay', status: 'ACTIVE', farmerId: FARMER });
    await setDoc(doc(db, 'products', 'p2'), { name: 'Kangkong', status: 'ACTIVE', farmerId: FARMER });
    await setDoc(doc(db, 'orders', 'o1'), { buyerId: BUYER, status, productIds: ['p1'] });
  });

  it('lets a buyer review a product from their completed order, and edit or delete it', async () => {
    await seed('COMPLETED');
    const ref = doc(as(BUYER), 'products', 'p1', 'reviews', BUYER);
    await assertSucceeds(setDoc(ref, review()));
    const created = (await peek(`products/p1/reviews/${BUYER}`)).createdAt;
    await assertSucceeds(updateDoc(ref, { rating: 4, comment: 'Good', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
    assert.deepEqual((await peek(`products/p1/reviews/${BUYER}`)).createdAt, created);
    await assertSucceeds(getDocs(collection(env.unauthenticatedContext().firestore(), 'products', 'p1', 'reviews')));
    await assertSucceeds(F.deleteDoc(ref));
  });

  it('refuses a review before the order is completed, for another product, or as someone else', async () => {
    await seed('ACCEPTED');
    await assertFails(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review()));
    await seed('COMPLETED');
    await assertFails(setDoc(doc(as(BUYER), 'products', 'p2', 'reviews', BUYER), review()));
    await assertFails(setDoc(doc(as(BUYER2), 'products', 'p1', 'reviews', BUYER2), review({ buyerId: BUYER2 })));
    await assertFails(setDoc(doc(as(BUYER2), 'products', 'p1', 'reviews', BUYER), review()));
    await assertFails(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review({ rating: 6 })));
    await assertFails(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review({ comment: 'x'.repeat(301) })));
    await assertFails(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review({ helpful: 99 })));
  });

  it('lets staff list every review across products, never a buyer', async () => {
    await seed('COMPLETED');
    await assertSucceeds(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review()));
    const all = await assertSucceeds(getDocs(F.collectionGroup(as(STAFF), 'reviews')));
    assert.equal(all.size, 1);
    await assertFails(getDocs(F.collectionGroup(as(BUYER), 'reviews')));
  });

  it('lets staff remove a review, never another buyer', async () => {
    await seed('COMPLETED');
    await assertSucceeds(setDoc(doc(as(BUYER), 'products', 'p1', 'reviews', BUYER), review()));
    await assertFails(F.deleteDoc(doc(as(BUYER2), 'products', 'p1', 'reviews', BUYER)));
    await assertSucceeds(F.deleteDoc(doc(as(STAFF), 'products', 'p1', 'reviews', BUYER)));
  });
});

describe('couriers', () => {
  async function deliveryOrder(opts = {}) {
    const t = await listTomatoes(50);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 2 }], { fulfillment: 'DELIVERY', ...opts });
    await api(STAFF, 'Sam Staff').changeStatus(orderId, 'ACCEPTED');
    return orderId;
  }
  const courier = (id) => ({ id });

  it('lets staff create a courier account, never the courier themselves', async () => {
    const p = { role: 'COURIER', fullName: 'New Rider', phone: '09191230000', email: 'r@x.ph' };
    await assertSucceeds(api(STAFF, 'Sam Staff').createProfile('newrider', p));
    await assertFails(setDoc(doc(as('selfrider'), 'users', 'selfrider'), { ...p, active: true, createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  });

  it('assigns a delivery order to a courier, who sees it with the buyer contact and reports progress', async () => {
    const orderId = await deliveryOrder();
    await assertSucceeds(api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER)));
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.courierName, 'Carlo Rider');
    assert.equal(o.deliveryStatus, 'ASSIGNED');
    const mine = await assertSucceeds(getDocs(query(collection(as(COURIER), 'orders'), where('courierId', '==', COURIER))));
    assert.equal(mine.size, 1);
    assert.equal(mine.docs[0].data().buyerPhone, '09181112222');
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'PICKED_UP'));
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'DELIVERED', 'Left with the guard'));
    assert.equal((await peek(`orders/${orderId}`)).deliveryStatus, 'DELIVERED');
  });

  it('keeps other orders away from couriers and limits what they can change', async () => {
    const orderId = await deliveryOrder();
    await api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER));
    await assertFails(getDoc(doc(as(COURIER2), 'orders', orderId)));
    await assertFails(getDocs(query(collection(as(COURIER), 'orders'), where('status', '==', 'ACCEPTED'))));
    await assertFails(courierUpdate(as(COURIER2), COURIER2, orderId, 'DELIVERED'));
    await assertFails(courierUpdate(as(COURIER), COURIER, orderId, 'FAILED'));            // needs a reason
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'FAILED', 'Nobody home'));
    await assertFails(courierUpdate(as(COURIER), COURIER, orderId, 'COMPLETED'));
    await assertFails(updateDoc(doc(as(COURIER), 'orders', orderId), { status: 'COMPLETED', updatedAt: serverTimestamp(), updatedBy: COURIER }));
    await assertFails(updateDoc(doc(as(COURIER), 'orders', orderId), { paymentStatus: 'PAID', updatedAt: serverTimestamp(), updatedBy: COURIER }));
  });

  it('lets the courier mark cash received on delivery, then staff complete the order', async () => {
    const orderId = await deliveryOrder();
    await api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER));
    await assertFails(courierCashDelivered(as(COURIER2), COURIER2, 'Dina', orderId));  // not their delivery
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'PICKED_UP'));
    await assertSucceeds(courierCashDelivered(as(COURIER), COURIER, 'Carlo Rider', orderId));
    const o = await peek(`orders/${orderId}`);
    assert.equal(o.paymentStatus, 'PAID');
    assert.equal(o.deliveryStatus, 'DELIVERED');
    assert.equal(o.paidBy, COURIER);
    assert.match(o.paymentReceiptNo, /^PR-/);
    assert.equal((await peek(`transactions/${orderId}-PAYMENT_RECEIVED`)).role, 'COURIER');
    await assertFails(courierCashDelivered(as(COURIER), COURIER, 'Carlo Rider', orderId));    // only once
  });

  it('flows: accept, courier picks up (on its way), delivered & paid, staff confirm the cash and complete', async () => {
    const t = await listTomatoes(50);
    const { orderId } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 2 }], { fulfillment: 'DELIVERY' });
    await assert.rejects(api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER)), /Accept the order first/);
    const sdb = as(STAFF);
    await assertFails(updateDoc(doc(sdb, 'orders', orderId), { courierId: COURIER, courierName: 'Carlo Rider', courierAssignedAt: serverTimestamp(),
      deliveryStatus: 'ASSIGNED', updatedAt: serverTimestamp(), updatedBy: STAFF }));
    await api(STAFF, 'Sam Staff').changeStatus(orderId, 'ACCEPTED');
    await assertSucceeds(api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER)));
    await assert.rejects(api(STAFF, 'Sam Staff').changeStatus(orderId, 'OUT_FOR_DELIVERY'), /can't be moved/);
    await assertFails(courierPickUp(as(COURIER2), COURIER2, 'Dina', orderId));
    await assertSucceeds(courierPickUp(as(COURIER), COURIER, 'Carlo Rider', orderId));
    let o = await peek(`orders/${orderId}`);
    assert.equal(o.status, 'OUT_FOR_DELIVERY');
    assert.equal(o.deliveryStatus, 'PICKED_UP');
    await assertSucceeds(courierCashDelivered(as(COURIER), COURIER, 'Carlo Rider', orderId));
    // completing without confirming the courier's cash is refused, by the website and by the rules
    await assert.rejects(api(STAFF, 'Sam Staff').changeStatus(orderId, 'COMPLETED'), /Confirm the cash/);
    await assertFails(completeRaw(as(STAFF), STAFF, orderId));
    await assertSucceeds(api(STAFF, 'Sam Staff').changeStatus(orderId, 'COMPLETED', null, { remit: true }));
    o = await peek(`orders/${orderId}`);
    assert.equal(o.status, 'COMPLETED');
    assert.equal(o.cashRemittedBy, STAFF);
  });

  it('lets the courier try again after a failed delivery, counting attempts', async () => {
    const orderId = await deliveryOrder();
    await api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER));
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'PICKED_UP'));
    await assertFails(courierRetry(as(COURIER), COURIER, orderId, 2));                     // not failed yet
    await assertSucceeds(courierUpdate(as(COURIER), COURIER, orderId, 'FAILED', 'Nobody home'));
    await assertFails(courierRetry(as(COURIER), COURIER, orderId, 5));                     // skips a number
    await assertFails(courierRetry(as(COURIER2), COURIER2, orderId, 2));
    await assertSucceeds(courierRetry(as(COURIER), COURIER, orderId, 2));
    assert.equal((await peek(`orders/${orderId}`)).deliveryAttempt, 2);
    await assertSucceeds(courierCashDelivered(as(COURIER), COURIER, 'Carlo Rider', orderId));
  });

  it('never lets a courier mark an online (HitPay) order paid', async () => {
    const orderId = await deliveryOrder({ paymentMethod: 'HITPAY' });
    await api(STAFF, 'Sam Staff').assignCourier(orderId, courier(COURIER));
    await assertFails(courierCashDelivered(as(COURIER), COURIER, 'Carlo Rider', orderId));
    await assertFails(F.addDoc(collection(as(COURIER), 'notifications'), { userId: BUYER2, type: 'PAYMENT',
      title: 'x', message: 'x', orderId, read: false, createdAt: serverTimestamp() }));
  });

  it('assigns only active couriers, only on open delivery orders, and lets staff take it back', async () => {
    const orderId = await deliveryOrder();
    await assert.rejects(api(STAFF).assignCourier(orderId, courier(FARMER)), /not a courier/);
    const sdb = as(STAFF);
    const b = writeBatch(sdb);
    b.update(doc(sdb, 'orders', orderId), { courierId: FARMER, courierName: 'Ador', courierAssignedAt: serverTimestamp(),
      deliveryStatus: 'ASSIGNED', updatedAt: serverTimestamp(), updatedBy: STAFF });
    await assertFails(b.commit());
    await assertSucceeds(api(STAFF).assignCourier(orderId, courier(COURIER)));
    await assertSucceeds(api(STAFF).assignCourier(orderId, null));
    assert.equal((await peek(`orders/${orderId}`)).courierId, null);
    await assertFails(courierUpdate(as(COURIER), COURIER, orderId, 'DELIVERED'));
    const t = await listMangoes(10);
    const { orderId: pickup } = await placeOrder(as(BUYER), BUYER, [{ productId: t, units: 1 }], { fulfillment: 'PICKUP' });
    await assert.rejects(api(STAFF).assignCourier(pickup, courier(COURIER)), /Only delivery/);
  });
});

describe('large payouts', () => {
  it('releases a payout covering 56 sold lines (the website allows 60)', async () => {
    const ids = [];
    for (let i = 0; i < 8; i++) {
      ids.push(await api(STAFF).recordIntake({ farmer: await profile(FARMER), quantityHundredths: 1000, receivedDate: '2026-12-04',
        sellByDate: '2026-12-08', agreedPriceCentavos: 1000 + i, farmerAgreedName: 'Ador',
        listing: { name: `Veg ${i}`, category: 'VEGETABLES', unit: 'BUNDLE', packContents: 'bundle' } }));
    }
    const saleIds = [];
    for (let k = 0; k < Number(process.env.PAYOUT_ORDERS ?? 7); k++) {
      const { orderId } = await placeOrder(as(BUYER), BUYER, ids.map((productId) => ({ productId, units: 1 })), { fulfillment: 'PICKUP' });
      const staff = api(STAFF, 'Sam');
      await staff.changeStatus(orderId, 'ACCEPTED');
      await staff.changeStatus(orderId, 'READY_FOR_PICKUP');
      await staff.cashReceived(orderId);
      await staff.changeStatus(orderId, 'COMPLETED');
      saleIds.push(...ids.map((p) => `${orderId}_${p}`));
    }
    const sale = await peek(`farmerSales/${saleIds[0]}`);
    await assertSucceeds(api(STAFF).releasePayout({ farmer: await profile(FARMER), weekStart: sale.weekStart, saleIds,
      method: 'CASH', reference: 'Ador Cruz' }));
  });
});

describe('community board', () => {
  const maria = { uid: BUYER, name: 'Maria Santos', role: 'CUSTOMER' };
  const ador = { uid: FARMER, name: 'Ador Cruz', role: 'FARMER' };
  const sam = { uid: STAFF, name: 'Sam Staff', role: 'STAFF' };
  const story = { topic: 'RECIPE', title: 'Pinakbet with Ador\'s squash', body: 'Saute garlic, onion and tomatoes...' };
  const anon = () => env.unauthenticatedContext().firestore();

  it('lets customers, farmers and staff post; anyone can read, even signed out', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    await assertSucceeds(C.createPost(as(FARMER), ador, { topic: 'STORY', title: 'Harvest week', body: 'Tomatoes are in.' }));
    await assertSucceeds(C.createPost(as(STAFF), sam, { topic: 'NEWS', title: 'Pickup hours', body: 'Open 7 AM to 5 PM.' }));
    await assertSucceeds(getDoc(doc(anon(), 'communityPosts', id)));
    await assertSucceeds(getDocs(query(collection(anon(), 'communityPosts'), F.orderBy('createdAt', 'desc'), limit(20))));
  });

  it('refuses fake names, fake roles, news from non-staff, couriers, deactivated and signed-out people', async () => {
    await assertFails(C.createPost(as(BUYER), { ...maria, name: 'Co-op Admin' }, story));
    await assertFails(C.createPost(as(BUYER), { ...maria, role: 'STAFF' }, story));
    await assertFails(C.createPost(as(BUYER), maria, { ...story, topic: 'NEWS' }));
    await assertFails(C.createPost(as(COURIER), { uid: COURIER, name: 'Carlo Rider', role: 'CUSTOMER' }, story));
    await assertFails(C.createPost(as(GONE), { uid: GONE, name: 'Gone', role: 'CUSTOMER' }, story));
    await assertFails(setDoc(doc(anon(), 'communityPosts', 'x'), { ...story, authorId: 'x', authorName: 'x', authorRole: 'CUSTOMER',
      likeCount: 0, commentCount: 0, createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
    // counts start at zero
    await assertFails(setDoc(doc(as(BUYER), 'communityPosts', 'y'), { ...story, authorId: BUYER, authorName: 'Maria Santos',
      authorRole: 'CUSTOMER', likeCount: 99, commentCount: 0, createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  });

  it('lets only the author edit; author or staff delete', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    await assertSucceeds(C.editPost(as(BUYER), id, { ...story, title: 'Pinakbet, my way' }));
    await assertFails(C.editPost(as(BUYER2), id, { ...story, title: 'Hacked' }));
    await assertFails(C.editPost(as(STAFF), id, { ...story, title: 'Staff edit' }));
    await assertFails(updateDoc(doc(as(BUYER), 'communityPosts', id), { authorName: 'Someone else', updatedAt: serverTimestamp() }));
    await assertFails(C.deletePost(as(BUYER2), id));
    await assertSucceeds(C.deletePost(as(STAFF), id));
    const id2 = await C.createPost(as(BUYER), maria, story);
    await assertSucceeds(C.deletePost(as(BUYER), id2));
  });

  it('counts likes exactly once per person', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    assert.equal(await C.toggleLike(as(BUYER2), BUYER2, id), true);
    assert.equal(await C.toggleLike(as(FARMER), FARMER, id), true);
    assert.equal((await peek(`communityPosts/${id}`)).likeCount, 2);
    assert.equal(await C.toggleLike(as(BUYER2), BUYER2, id), false);
    assert.equal((await peek(`communityPosts/${id}`)).likeCount, 1);
    // bumping the count without a like, or liking for someone else, is refused
    await assertFails(updateDoc(doc(as(BUYER2), 'communityPosts', id), { likeCount: 50 }));
    await assertFails(updateDoc(doc(as(BUYER2), 'communityPosts', id), { likeCount: 2 }));
    const db2 = as(BUYER2);
    const b = writeBatch(db2);
    b.set(doc(db2, 'communityPosts', id, 'likes', BUYER), { createdAt: serverTimestamp() });
    b.update(doc(db2, 'communityPosts', id), { likeCount: 2 });
    await assertFails(b.commit());
  });

  it('keeps the comment count with the comments; author or staff remove a comment', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    const c1 = await C.addComment(as(FARMER), ador, id, 'Salamat po!');
    const c2 = await C.addComment(as(BUYER2), { uid: BUYER2, name: 'Jose', role: 'CUSTOMER' }, id, 'Will try this');
    assert.equal((await peek(`communityPosts/${id}`)).commentCount, 2);
    await assertFails(C.addComment(as(BUYER2), { uid: BUYER2, name: 'Maria Santos', role: 'CUSTOMER' }, id, 'pretending'));
    await assertFails(C.deleteComment(as(BUYER2), id, c1));
    await assertSucceeds(C.deleteComment(as(FARMER), id, c1));
    await assertSucceeds(C.deleteComment(as(STAFF), id, c2));
    assert.equal((await peek(`communityPosts/${id}`)).commentCount, 0);
    await assertFails(updateDoc(doc(as(BUYER2), 'communityPosts', id), { commentCount: 5, lastCommentId: 'nope' }));
    // leftover comments of a deleted post can still be cleared
    const c3 = await C.addComment(as(BUYER2), { uid: BUYER2, name: 'Jose', role: 'CUSTOMER' }, id, 'again');
    await C.deletePost(as(STAFF), id);
    await assertSucceeds(C.deleteComment(as(BUYER2), id, c3));
  });

  it('takes reports from members, shows them to staff only', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    await assertSucceeds(C.report(as(BUYER2), { uid: BUYER2, name: 'Jose' }, { postId: id, postTitle: story.title, reason: 'SPAM', details: 'ads' }));
    await assertFails(C.report(as(BUYER2), { uid: BUYER, name: 'Jose' }, { postId: id, reason: 'SPAM' }));
    await assertFails(C.report(as(BUYER2), { uid: BUYER2, name: 'Jose' }, { postId: 'missing', reason: 'SPAM' }));
    await assertFails(getDocs(collection(as(BUYER2), 'communityReports')));
    const all = await getDocs(collection(as(STAFF), 'communityReports'));
    assert.equal(all.size, 1);
    await assertSucceeds(F.deleteDoc(doc(as(STAFF), 'communityReports', all.docs[0].id)));
  });

  it('lets the staff website remove reported posts and comments, closing their reports', async () => {
    const id = await C.createPost(as(BUYER), maria, story);
    const c1 = await C.addComment(as(FARMER), ador, id, 'Buy from me directly, cheaper');
    await C.addComment(as(BUYER2), { uid: BUYER2, name: 'Jose', role: 'CUSTOMER' }, id, 'Nice');
    await C.report(as(BUYER2), { uid: BUYER2, name: 'Jose' }, { postId: id, commentId: c1, reason: 'SELLING' });
    await C.report(as(BUYER2), { uid: BUYER2, name: 'Jose' }, { postId: id, reason: 'SPAM' });
    const staffApi = api(STAFF, 'Sam Staff');
    await assertFails(api(BUYER2, 'Jose', 'CUSTOMER').removeCommunityComment(id, c1));
    await staffApi.removeCommunityComment(id, c1);
    assert.equal((await peek(`communityPosts/${id}`)).commentCount, 1);
    let open = await getDocs(collection(as(STAFF), 'communityReports'));
    assert.deepEqual(open.docs.map((d) => d.data().reason), ['SPAM']);
    await staffApi.dismissReport(open.docs[0].id);
    assert.equal((await getDocs(collection(as(STAFF), 'communityReports'))).size, 0);
    await C.report(as(BUYER2), { uid: BUYER2, name: 'Jose' }, { postId: id, reason: 'RUDE' });
    await staffApi.removeCommunityPost(id);
    assert.equal(await peek(`communityPosts/${id}`), undefined);
    assert.equal((await getDocs(collection(as(STAFF), 'communityPosts', id, 'comments'))).size, 0);
    assert.equal((await getDocs(collection(as(STAFF), 'communityReports'))).size, 0);
    const logs = await getDocs(collection(as(STAFF), 'auditLogs'));
    assert.ok(['COMMUNITY_COMMENT_REMOVED', 'COMMUNITY_REPORT_DISMISSED', 'COMMUNITY_POST_REMOVED']
      .every((a) => logs.docs.some((d) => d.data().action === a)));
  });
});
