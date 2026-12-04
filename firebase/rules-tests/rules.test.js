// Emulator tests for ../firestore.rules. Each write below mirrors what the Android repositories do.
// Run: cd firebase/rules-tests && npm install && npm test   (needs Java for the emulator)
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  doc, getDoc, getDocs, setDoc, updateDoc, addDoc, writeBatch, serverTimestamp, arrayUnion, Timestamp,
  collection, query, where, orderBy, startAfter, limit,
} from 'firebase/firestore';

let env;
const FARMER = 'ador', OTHER_FARMER = 'nena', BUYER = 'maria', BIZ = 'lito', STRANGER = 'eve';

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
    await setDoc(doc(db, 'users', OTHER_FARMER), {
      role: 'FARMER', fullName: 'Nena Reyes', phone: '09171234568', email: null, photoUrl: null,
      farmProfile: { farmName: 'Nena Farm', municipality: 'Tanay', province: 'Rizal',
        producedCategories: ['FRUITS'], producerAttestation: true },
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
    await setDoc(doc(db, 'products', 'old-squash'), product({ name: 'Squash', status: 'ARCHIVED', inStock: false,
      createdAt: now, updatedAt: now }));
    await setDoc(doc(db, 'products', 'nena-mango'), product({ farmerId: OTHER_FARMER, name: 'Mango', status: 'ARCHIVED',
      inStock: false, createdAt: now, updatedAt: now }));
    await setDoc(doc(db, 'sales', 'order0-tomato'), sale(FARMER));
    await setDoc(doc(db, 'sales', 'order9-mango'), sale(OTHER_FARMER));
    await setDoc(doc(db, 'payouts', 'p1'), payout(FARMER));
    await setDoc(doc(db, 'payouts', 'p2'), payout(OTHER_FARMER));
    await setDoc(doc(db, 'marketPrices', 'tomato'), {
      commodity: 'Tomato', category: 'VEGETABLES', unit: 'KILOGRAM', coopPriceCentavos: 8000,
      referencePriceCentavos: 9000, referenceSource: 'DA Bantay Presyo', asOf: '2026-12-01', updatedAt: now,
    });
    await setDoc(doc(db, 'harvestNotices', 'h-nena'), { ...harvestNotice(OTHER_FARMER), createdAt: now });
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

function sale(farmerId) {
  return {
    farmerId, productId: 'tomato', productName: 'Diamante Tomatoes', category: 'VEGETABLES', unit: 'KILOGRAM',
    quantityHundredths: 250, saleCentavos: 20000, earningCentavos: 18000, soldAt: Timestamp.now(),
  };
}

function payout(farmerId) {
  return { farmerId, amountCentavos: 18000, status: 'PENDING', periodFrom: '2026-11-24', periodTo: '2026-11-30',
    method: 'GCash', reference: null, note: null, createdAt: Timestamp.now(), releasedAt: null };
}

function harvestNotice(farmerId, extra = {}) {
  return {
    farmerId, farmerName: 'Ador Cruz', farmName: "Mang Ador's Farm", productName: 'Tomatoes', category: 'VEGETABLES',
    unit: 'KILOGRAM', quantityHundredths: 5000, availableDate: '2026-12-05', note: 'Ready Friday morning',
    status: 'NEW', createdAt: serverTimestamp(), ...extra,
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

  it('does not let anyone sign themselves up as a farmer or business buyer', async () => {
    // Even a complete, valid farm profile is refused: the co-op creates farmer accounts.
    await assertFails(setDoc(doc(as('selfmade'), 'users', 'selfmade'), {
      role: 'FARMER', fullName: 'R', phone: '09170000001', businessProfile: null,
      farmProfile: { farmName: 'Farm', municipality: 'M', province: 'P', producedCategories: ['FRUITS'], producerAttestation: true },
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
    await assertFails(setDoc(doc(as('selfbiz'), 'users', 'selfbiz'), {
      role: 'BUSINESS_BUYER', fullName: 'B', phone: '09170000002', farmProfile: null,
      businessProfile: { businessName: 'Resto', businessType: 'RESTAURANT' },
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }));
  });

  it('lets a farmer the co-op created edit their own profile but not their role', async () => {
    const db = as(FARMER);
    await assertSucceeds(updateDoc(doc(db, 'users', FARMER), { fullName: 'Ador C. Cruz', updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(db, 'users', FARMER), { role: 'CUSTOMER', updatedAt: serverTimestamp() }));
  });
});

describe('products', () => {
  it('does not let a farmer list a product (co-op staff do)', async () => {
    const db = as(FARMER);
    const fresh = { createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
    await assertFails(setDoc(doc(db, 'products', 'pechay'), product({ ...fresh, name: 'Pechay' })));
  });

  it('does not let a farmer change price, stock or status of their own product', async () => {
    const db = as(FARMER);
    const ref = doc(db, 'products', 'tomato');
    await assertFails(updateDoc(ref, { priceCentavos: 9000, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { availableHundredths: 9000, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(ref, { status: 'ARCHIVED', inStock: false, updatedAt: serverTimestamp() }));
  });

  it('does not let a farmer record a harvest on a product', async () => {
    await assertFails(setDoc(doc(as(FARMER), 'products', 'tomato', 'harvests', 'h1'), {
      recordedBy: FARMER, quantityHundredths: 1000, recordedAt: serverTimestamp() }));
  });

  it('shows a farmer their own archived products but not another farmer\'s', async () => {
    await assertSucceeds(getDoc(doc(as(FARMER), 'products', 'old-squash')));
    await assertFails(getDoc(doc(as(FARMER), 'products', 'nena-mango')));
  });

  it('does not let a buyer change stock or price directly', async () => {
    const db = as(BUYER);
    await assertFails(updateDoc(doc(db, 'products', 'tomato'), { availableHundredths: 999999, updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(doc(db, 'products', 'tomato'), { priceCentavos: 1, updatedAt: serverTimestamp() }));
  });

  // Mirrors ProductRepository.browse(): filter, order by the chosen field, page with startAfter.
  it('pages a sorted browse without repeats', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      const db = ctx.firestore();
      for (let i = 0; i < 7; i++) {
        await setDoc(doc(db, 'products', `p${i}`), product({
          name: `Item ${i}`, nameLower: `item ${i}`, priceCentavos: 1000 * ((i * 3) % 7 + 1),
          createdAt: Timestamp.fromMillis(1_700_000_000_000 + i * 1000), updatedAt: Timestamp.now(),
        }));
      }
      await setDoc(doc(db, 'products', 'old'), product({ name: 'Old', nameLower: 'old', status: 'ARCHIVED',
        createdAt: Timestamp.now(), updatedAt: Timestamp.now() }));
    });
    const db = env.unauthenticatedContext().firestore();
    const sorts = [['nameLower', 'asc'], ['priceCentavos', 'asc'], ['priceCentavos', 'desc'], ['createdAt', 'desc']];
    for (const [field, dir] of sorts) {
      const base = [where('status', '==', 'ACTIVE'), where('inStock', '==', true), orderBy(field, dir)];
      const seen = [];
      let last = null;
      for (;;) {
        const parts = last ? [...base, startAfter(last), limit(3)] : [...base, limit(3)];
        const page = await assertSucceeds(getDocs(query(collection(db, 'products'), ...parts)));
        if (page.empty) break;
        page.docs.forEach((d) => seen.push(d.data()[field]));
        last = page.docs[page.docs.length - 1];
        if (page.size < 3) break;
      }
      if (seen.length !== 8) throw new Error(`${field} ${dir}: expected 8 products, got ${seen.length}`);
      const key = (v) => (v && v.toMillis ? v.toMillis() : v);
      const sorted = [...seen].sort((a, b) => (key(a) < key(b) ? -1 : key(a) > key(b) ? 1 : 0));
      if (dir === 'desc') sorted.reverse();
      if (JSON.stringify(seen.map(key)) !== JSON.stringify(sorted.map(key))) {
        throw new Error(`${field} ${dir}: pages out of order: ${seen.map(key)}`);
      }
    }
    // A browse that doesn't pin status to ACTIVE is refused.
    await assertFails(getDocs(query(collection(db, 'products'), orderBy('priceCentavos'), limit(3))));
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
  function acceptBatch(db, uid) {
    const b = writeBatch(db);
    b.update(doc(db, 'orders', 'order1'), {
      status: 'ACCEPTED', acceptedAt: Timestamp.now(), updatedAt: serverTimestamp(),
      statusHistory: arrayUnion({ from: 'PENDING', to: 'ACCEPTED', at: Timestamp.now(), actorUid: uid, actor: 'FARMER', note: null }),
    });
    b.update(doc(db, 'products', 'tomato'), {
      availableHundredths: 4750, reservedHundredths: 0, inStock: true, lastOrderId: 'order1', updatedAt: serverTimestamp(),
    });
    const o = newOrder(BUYER, line(250));
    b.set(doc(db, 'transactions', 'order1-ORDER_ACCEPTED'), txn(o, 'ORDER_ACCEPTED', uid, 'FARMER', 'ACCEPTED', 'UNPAID'));
    return b;
  }

  it('does not let the farmer accept an order (co-op staff do)', async () => {
    await placeValidOrder();
    await assertFails(acceptBatch(as(FARMER), FARMER).commit());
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

  it('shows an order only to its buyer, never to the farmer', async () => {
    await placeValidOrder();
    await assertSucceeds(getDoc(doc(as(BUYER), 'orders', 'order1')));
    await assertFails(getDoc(doc(as(FARMER), 'orders', 'order1')));
    await assertFails(getDoc(doc(as(STRANGER), 'orders', 'order1')));
  });

  it('hides transaction records and the stock log from farmers', async () => {
    await placeValidOrder();
    await assertSucceeds(getDoc(doc(as(BUYER), 'transactions', 'order1-ORDER_PLACED')));
    await assertFails(getDoc(doc(as(FARMER), 'transactions', 'order1-ORDER_PLACED')));
    await assertFails(getDoc(doc(as(FARMER), 'inventoryMovements', 'm1')));
  });

  it('does not let anyone in the app send a notification', async () => {
    await assertFails(setDoc(doc(as(BUYER), 'notifications', 'n1'), {
      userId: FARMER, senderId: BUYER, type: 'NEW_ORDER', title: 'New order', message: 'Maria ordered tomatoes',
      orderId: null, read: false, createdAt: serverTimestamp() }));
  });

  it('lets a person read their notifications and only mark them read', async () => {
    await env.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), 'notifications', 'n2'), { userId: FARMER, senderId: 'staff', type: 'SOLD_OUT',
        title: 'Your tomatoes sold out', message: 'All 50 kg sold.', orderId: null, read: false, createdAt: Timestamp.now() });
    });
    const ref = doc(as(FARMER), 'notifications', 'n2');
    await assertSucceeds(getDoc(ref));
    await assertFails(getDoc(doc(as(OTHER_FARMER), 'notifications', 'n2')));
    await assertFails(updateDoc(ref, { title: 'Changed' }));
    await assertSucceeds(updateDoc(ref, { read: true }));
  });
});

describe('farmer views', () => {
  it('shows a farmer their own sales lines and payouts only', async () => {
    const db = as(FARMER);
    await assertSucceeds(getDoc(doc(db, 'sales', 'order0-tomato')));
    await assertFails(getDoc(doc(db, 'sales', 'order9-mango')));
    await assertSucceeds(getDoc(doc(db, 'payouts', 'p1')));
    await assertFails(getDoc(doc(db, 'payouts', 'p2')));
  });

  it('keeps sales and payouts away from buyers', async () => {
    await assertFails(getDoc(doc(as(BUYER), 'sales', 'order0-tomato')));
    await assertFails(getDoc(doc(as(BUYER), 'payouts', 'p1')));
  });

  it('does not let a farmer write sales, payouts or market prices', async () => {
    const db = as(FARMER);
    await assertFails(setDoc(doc(db, 'sales', 'fake'), sale(FARMER)));
    await assertFails(updateDoc(doc(db, 'payouts', 'p1'), { status: 'RELEASED' }));
    await assertFails(updateDoc(doc(db, 'marketPrices', 'tomato'), { coopPriceCentavos: 99999 }));
  });

  it('lets any signed-in person read market prices', async () => {
    await assertSucceeds(getDoc(doc(as(FARMER), 'marketPrices', 'tomato')));
    await assertSucceeds(getDoc(doc(as(BUYER), 'marketPrices', 'tomato')));
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'marketPrices', 'tomato')));
  });
});

describe('harvest notices', () => {
  it('lets a farmer send a harvest notice for themselves', async () => {
    await assertSucceeds(addDoc(collection(as(FARMER), 'harvestNotices'), harvestNotice(FARMER)));
  });

  it('rejects a notice for another farmer, from a buyer, or with a bad quantity', async () => {
    await assertFails(addDoc(collection(as(FARMER), 'harvestNotices'), harvestNotice(OTHER_FARMER)));
    await assertFails(addDoc(collection(as(BUYER), 'harvestNotices'), harvestNotice(BUYER)));
    await assertFails(addDoc(collection(as(FARMER), 'harvestNotices'), harvestNotice(FARMER, { quantityHundredths: 0 })));
    await assertFails(addDoc(collection(as(FARMER), 'harvestNotices'),
      harvestNotice(FARMER, { unit: 'SACK', quantityHundredths: 250 })));
    await assertFails(addDoc(collection(as(FARMER), 'harvestNotices'), harvestNotice(FARMER, { status: 'ACCEPTED' })));
  });

  it('shows a farmer only their own notices and never lets them change one', async () => {
    await assertFails(getDoc(doc(as(FARMER), 'harvestNotices', 'h-nena')));
    await assertSucceeds(getDoc(doc(as(OTHER_FARMER), 'harvestNotices', 'h-nena')));
    await assertFails(updateDoc(doc(as(OTHER_FARMER), 'harvestNotices', 'h-nena'), { quantityHundredths: 100 }));
  });
});
