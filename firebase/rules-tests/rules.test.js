// Emulator tests for ../firestore.rules. Each write below mirrors what the Android repositories do.
// Run: cd firebase/rules-tests && npm install && npm test   (needs Java for the emulator)
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  doc, getDoc, setDoc, updateDoc, writeBatch, serverTimestamp, arrayUnion, Timestamp,
} from 'firebase/firestore';

let env;
const FARMER = 'ador', BUYER = 'maria', BIZ = 'lito', STRANGER = 'eve';

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-aniprince',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = Timestamp.now();
    await setDoc(doc(db, 'users', FARMER), {
      role: 'FARMER', fullName: 'Ador Cruz', phone: '09171234567', email: null, photoUrl: null,
      farmProfile: { farmName: "Mang Ador's Farm", municipality: 'Antipolo', province: 'Rizal',
        producedCategories: ['VEGETABLES'], producerAttestation: true },
      businessProfile: null, createdAt: now, updatedAt: now,
    });
    await setDoc(doc(db, 'users', BUYER), {
      role: 'CUSTOMER', fullName: 'Maria Santos', phone: '09181112222', farmProfile: null,
      businessProfile: null, createdAt: now, updatedAt: now,
    });
    await setDoc(doc(db, 'users', BIZ), {
      role: 'BUSINESS_BUYER', fullName: 'Lito', phone: '09191112222', farmProfile: null,
      businessProfile: { businessName: 'Kusina ni Lito', businessType: 'RESTAURANT' }, createdAt: now, updatedAt: now,
    });
    await setDoc(doc(db, 'products', 'tomato'), product({ createdAt: now, updatedAt: now }));
  });
});

function product(extra) {
  return {
    farmerId: FARMER, farmerName: 'Ador Cruz', farmName: "Mang Ador's Farm", farmMunicipality: 'Antipolo',
    farmProvince: 'Rizal', name: 'Diamante Tomatoes', nameLower: 'diamante tomatoes', searchKeywords: ['d', 'di'],
    description: null, category: 'VEGETABLES', unit: 'KILOGRAM', priceCentavos: 8000, bulkPriceCentavos: 7000,
    bulkMinHundredths: 2000, minOrderHundredths: 50, availableHundredths: 5000, reservedHundredths: 0, inStock: true,
    harvestDate: '2026-12-02', photoUrls: [], status: 'ACTIVE', lastOrderId: null, ...extra,
  };
}

const as = (uid) => env.authenticatedContext(uid).firestore();

function line(q, price = 8000, tier = 'RETAIL') {
  return {
    productId: 'tomato', productName: 'Diamante Tomatoes', category: 'VEGETABLES', unit: 'KILOGRAM',
    quantityHundredths: q, unitPriceCentavos: price, lineTotalCentavos: Math.floor((price * q + 50) / 100), priceTier: tier,
  };
}

function newOrder(buyer, l, over = {}) {
  const fee = 5000;
  return {
    orderNo: 'ORD-20261203-ORDER1', checkoutId: 'chk1', buyerId: buyer, buyerName: 'Buyer',
    buyerRole: buyer === BIZ ? 'BUSINESS_BUYER' : 'CUSTOMER', farmerId: FARMER, farmerName: 'Ador Cruz',
    farmName: "Mang Ador's Farm", participants: [buyer, FARMER], status: 'PENDING', fulfillment: 'DELIVERY',
    deliveryAddress: { street: '12 Rizal St' }, items: { tomato: l }, productIds: ['tomato'], itemCount: 1,
    subtotalCentavos: l.lineTotalCentavos, deliveryFeeCentavos: fee, totalCentavos: l.lineTotalCentavos + fee,
    paymentMethod: 'CASH_ON_DELIVERY', paymentStatus: 'UNPAID', paymentReference: null, buyerNote: null,
    rejectReason: null, cancelReason: null,
    statusHistory: [{ from: null, to: 'PENDING', at: Timestamp.now(), actorUid: buyer, actor: 'BUYER', note: null }],
    placedAt: serverTimestamp(), acceptedAt: null, dispatchedAt: null, completedAt: null, closedAt: null,
    updatedAt: serverTimestamp(), ...over,
  };
}

function txn(o, type, actorUid, actor, statusAfter, paymentAfter) {
  return {
    txnNo: 'TXN-x', type, orderId: 'order1', orderNo: o.orderNo, checkoutId: 'chk1', buyerId: o.buyerId,
    farmerId: FARMER, participants: [o.buyerId, FARMER], amountCentavos: o.totalCentavos,
    paymentMethod: o.paymentMethod, paymentStatusAfter: paymentAfter, orderStatusAfter: statusAfter,
    actorUid, actor, note: null, createdAt: serverTimestamp(),
  };
}

function movement(type, q, after, actorUid) {
  return {
    productId: 'tomato', productName: 'Diamante Tomatoes', farmerId: FARMER, category: 'VEGETABLES', unit: 'KILOGRAM',
    type, quantityHundredths: q, availableAfterHundredths: after[0], reservedAfterHundredths: after[1],
    orderId: 'order1', harvestId: null, actorUid, reason: null, createdAt: serverTimestamp(),
  };
}

function note(to, from) {
  return { userId: to, senderId: from, type: 'NEW_ORDER', title: 'New order', message: 'You have an order.',
    orderId: 'order1', read: false, createdAt: serverTimestamp() };
}

// The same writes OrderRepository.placeOrder makes, as one atomic batch.
function checkoutBatch(db, buyer, o, { reserve = o.items.tomato.quantityHundredths, withRecord = true } = {}) {
  const b = writeBatch(db);
  b.update(doc(db, 'products', 'tomato'), {
    availableHundredths: 5000 - reserve, reservedHundredths: reserve, inStock: 5000 - reserve > 0,
    lastOrderId: 'order1', updatedAt: serverTimestamp(),
  });
  b.set(doc(db, 'inventoryMovements', 'm1'), movement('RESERVE', reserve, [5000 - reserve, reserve], buyer));
  b.set(doc(db, 'orders', 'order1'), o);
  if (withRecord) b.set(doc(db, 'transactions', 'order1-ORDER_PLACED'), txn(o, 'ORDER_PLACED', buyer, 'BUYER', 'PENDING', 'UNPAID'));
  b.set(doc(db, 'notifications', 'n1'), note(FARMER, buyer));
  return b;
}

async function placeValidOrder(q = 250) {
  const db = as(BUYER);
  await assertSucceeds(checkoutBatch(db, BUYER, newOrder(BUYER, line(q))).commit());
}

// ------------------------------------------------------------------------------------------

describe('accounts', () => {
  it('lets a person create their own profile once and never change the role', async () => {
    const db = as('newbie');
    const profile = { role: 'CUSTOMER', fullName: 'Newbie', phone: '09170000000', farmProfile: null,
      businessProfile: null, createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
    await assertSucceeds(setDoc(doc(db, 'users', 'newbie'), profile));
    await assertFails(updateDoc(doc(db, 'users', 'newbie'), { role: 'FARMER', updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as(STRANGER), 'users', 'newbie'), profile));
  });

  it('requires farmers to confirm they grow what they sell', async () => {
    await assertFails(setDoc(doc(as('reseller'), 'users', 'reseller'), {
      role: 'FARMER', fullName: 'R', phone: '09170000001', businessProfile: null,
      farmProfile: { farmName: 'Shop', municipality: 'M', province: 'P', producedCategories: ['FRUITS'], producerAttestation: false },
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });
});

describe('products', () => {
  it('lets a farmer list only in a declared category', async () => {
    const db = as(FARMER);
    const fresh = { createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
    await assertSucceeds(setDoc(doc(db, 'products', 'pechay'), product({ ...fresh, name: 'Pechay' })));
    await assertFails(setDoc(doc(db, 'products', 'rice'), product({ ...fresh, name: 'Rice', category: 'GRAINS' })));
  });

  it('does not let a buyer change stock or price directly', async () => {
    const db = as(BUYER);
    await assertFails(updateDoc(doc(db, 'products', 'tomato'), { availableHundredths: 999999, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(db, 'products', 'tomato'), { priceCentavos: 1, updatedAt: serverTimestamp() }));
  });
});

describe('checkout', () => {
  it('accepts an order priced from the product with stock reserved in the same commit', async () => {
    await placeValidOrder();
  });

  it('rejects a tampered price', async () => {
    const db = as(BUYER);
    await assertFails(checkoutBatch(db, BUYER, newOrder(BUYER, line(250, 100))).commit());
  });

  it('rejects a tampered total', async () => {
    const db = as(BUYER);
    const o = newOrder(BUYER, line(250));
    await assertFails(checkoutBatch(db, BUYER, { ...o, totalCentavos: 100 }).commit());
  });

  it('rejects an order that does not reserve its stock', async () => {
    const db = as(BUYER);
    await assertFails(checkoutBatch(db, BUYER, newOrder(BUYER, line(250)), { reserve: 0 }).commit());
  });

  it('rejects ordering more than is available', async () => {
    const db = as(BUYER);
    await assertFails(checkoutBatch(db, BUYER, newOrder(BUYER, line(6000))).commit());
  });

  it('rejects an order without its ORDER_PLACED transaction record', async () => {
    const db = as(BUYER);
    await assertFails(checkoutBatch(db, BUYER, newOrder(BUYER, line(250)), { withRecord: false }).commit());
  });

  it('gives the bulk price only to business buyers at the bulk minimum', async () => {
    await assertSucceeds(checkoutBatch(as(BIZ), BIZ, newOrder(BIZ, line(3000, 7000, 'BULK'))).commit());
  });

  it('refuses the bulk price to a customer', async () => {
    await assertFails(checkoutBatch(as(BUYER), BUYER, newOrder(BUYER, line(3000, 7000, 'BULK'))).commit());
  });
});

describe('order status changes', () => {
  function acceptBatch(db, uid, { commitStock = true } = {}) {
    const b = writeBatch(db);
    b.update(doc(db, 'orders', 'order1'), {
      status: 'ACCEPTED', acceptedAt: Timestamp.now(), updatedAt: serverTimestamp(),
      statusHistory: arrayUnion({ from: 'PENDING', to: 'ACCEPTED', at: Timestamp.now(), actorUid: uid, actor: 'FARMER', note: null }),
    });
    if (commitStock) {
      b.update(doc(db, 'products', 'tomato'), {
        availableHundredths: 4750, reservedHundredths: 0, inStock: true, lastOrderId: 'order1', updatedAt: serverTimestamp(),
      });
    }
    const o = newOrder(BUYER, line(250));
    b.set(doc(db, 'transactions', 'order1-ORDER_ACCEPTED'), txn(o, 'ORDER_ACCEPTED', uid, 'FARMER', 'ACCEPTED', 'UNPAID'));
    return b;
  }

  it('lets the farmer accept, turning the reservation into a sale', async () => {
    await placeValidOrder();
    await assertSucceeds(acceptBatch(as(FARMER), FARMER).commit());
  });

  it('does not let the farmer accept without moving the stock', async () => {
    await placeValidOrder();
    await assertFails(acceptBatch(as(FARMER), FARMER, { commitStock: false }).commit());
  });

  it('does not let the buyer accept their own order', async () => {
    await placeValidOrder();
    await assertFails(acceptBatch(as(BUYER), BUYER).commit());
  });

  it('lets the buyer cancel a pending order only if the stock comes back', async () => {
    await placeValidOrder();
    const db = as(BUYER);
    const cancel = (stockBack) => {
      const b = writeBatch(db);
      b.update(doc(db, 'orders', 'order1'), {
        status: 'CANCELLED', cancelReason: 'Changed my mind', closedAt: Timestamp.now(), updatedAt: serverTimestamp(),
        statusHistory: arrayUnion({ from: 'PENDING', to: 'CANCELLED', at: Timestamp.now(), actorUid: BUYER, actor: 'BUYER', note: 'Changed my mind' }),
      });
      b.update(doc(db, 'products', 'tomato'), {
        availableHundredths: stockBack ? 5000 : 4750, reservedHundredths: 0, inStock: true, lastOrderId: 'order1',
        updatedAt: serverTimestamp(),
      });
      b.set(doc(db, 'transactions', 'order1-ORDER_CANCELLED'),
        txn(newOrder(BUYER, line(250)), 'ORDER_CANCELLED', BUYER, 'BUYER', 'CANCELLED', 'UNPAID'));
      return b.commit();
    };
    await assertFails(cancel(false));
    await assertSucceeds(cancel(true));
  });
});

describe('records and privacy', () => {
  it('never lets a transaction record change', async () => {
    await placeValidOrder();
    await assertFails(updateDoc(doc(as(BUYER), 'transactions', 'order1-ORDER_PLACED'), { amountCentavos: 1 }));
  });

  it('hides orders from people who are not part of them', async () => {
    await placeValidOrder();
    await assertSucceeds(getDoc(doc(as(FARMER), 'orders', 'order1')));
    await assertFails(getDoc(doc(as(STRANGER), 'orders', 'order1')));
  });
});
