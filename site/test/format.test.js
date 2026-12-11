// Prices, stock checks and order planning: the same results the app and the rules expect.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import * as f from '../src/format.js';

const tomato = { id: 't1', name: 'Tomatoes', status: 'ACTIVE', inStock: true, availableHundredths: 5000, reservedHundredths: 0,
  minOrderHundredths: 100, priceCentavos: 8000, bulkPriceCentavos: 7200, bulkMinHundredths: 1000, farmerId: 'f1', category: 'VEGETABLES', unit: 'PACK' };

test('money', () => {
  assert.equal(f.peso(8000), '₱80.00');
  assert.equal(f.peso(123456789), '₱1,234,567.89');
  assert.equal(f.peso(-150), '-₱1.50');
  assert.equal(f.parsePeso('₱1,250.5'), 125050);
  assert.equal(f.parsePeso('100'), 10000);
  assert.equal(f.parsePeso('1.234'), null);
  assert.equal(f.parsePeso('abc'), null);
});

test('bulk price from the bulk quantity up', () => {
  assert.deepEqual(f.priceFor(tomato, 900), { unitPriceCentavos: 8000, tier: 'RETAIL' });
  assert.deepEqual(f.priceFor(tomato, 1000), { unitPriceCentavos: 7200, tier: 'BULK' });
  assert.equal(f.lineTotal(7200, 1000), 72000);
});

test('order plan: totals, fee, limits', () => {
  const settings = { deliveryEnabled: true, deliveryFeeCentavos: 5000 };
  const plan = f.planOrder([{ product: tomato, quantityHundredths: 300 }], { fulfillment: 'DELIVERY', settings });
  assert.equal(plan.subtotalCentavos, 24000);
  assert.equal(plan.totalCentavos, 29000);
  const pickup = f.planOrder([{ product: tomato, quantityHundredths: 1200 }], { fulfillment: 'PICKUP', settings });
  assert.equal(pickup.totalCentavos, 86400);
  assert.equal(pickup.lines[0].tier, 'BULK');
  assert.throws(() => f.planOrder([], { fulfillment: 'PICKUP', settings }), { code: 'empty' });
  const nine = Array.from({ length: 9 }, (_, i) => ({ product: { ...tomato, id: `p${i}` }, quantityHundredths: 100 }));
  assert.throws(() => f.planOrder(nine, { fulfillment: 'PICKUP', settings }), { code: 'tooMany' });
  assert.throws(() => f.planOrder([{ product: tomato, quantityHundredths: 9900 }], { fulfillment: 'PICKUP', settings }), { code: 'onlyLeft' });
  assert.throws(() => f.planOrder([{ product: tomato, quantityHundredths: 100 }], { fulfillment: 'DELIVERY', settings: { deliveryEnabled: false } }), { code: 'deliveryOff' });
  assert.throws(() => f.planOrder([{ product: { ...tomato, status: 'ARCHIVED' }, quantityHundredths: 100 }], { fulfillment: 'PICKUP', settings }), { code: 'unavailable' });
});

test('cart issues like the app', () => {
  assert.equal(f.cartIssue({ quantityHundredths: 100 }, tomato), null);
  assert.equal(f.cartIssue({ quantityHundredths: 100 }, null).kind, 'unavailable');
  assert.equal(f.cartIssue({ quantityHundredths: 6000 }, tomato).kind, 'onlyLeft');
  assert.equal(f.cartIssue({ quantityHundredths: 100 }, { ...tomato, minOrderHundredths: 200 }).kind, 'minimum');
});

test('badges: sold out, freshness, savings', () => {
  const now = new Date('2026-12-10T04:00:00Z'); // Dec 10, noon in Manila
  assert.equal(f.badgeFor({ ...tomato, inStock: false, availableHundredths: 0 }, now).kind, 'soldOut');
  assert.equal(f.badgeFor({ ...tomato, harvestDate: '2026-12-10' }, now).kind, 'today');
  assert.equal(f.badgeFor({ ...tomato, harvestDate: '2026-12-09' }, now).kind, 'yesterday');
  assert.deepEqual(f.badgeFor({ ...tomato, harvestDate: '2026-12-07' }, now), { kind: 'days', n: 3 });
  assert.deepEqual(f.badgeFor({ ...tomato, packWeightGrams: 1000, marketPricePerKgCentavos: 10000 }, now), { kind: 'savings', n: 20 });
  assert.equal(f.badgeFor({ ...tomato, packWeightGrams: 1000, marketPricePerKgCentavos: 8100 }, now), null);
});

test('numbers in Philippine time', () => {
  const d = new Date('2026-12-03T17:30:00Z'); // Dec 4, 1:30 AM in Manila
  assert.equal(f.manilaDayKey(d), '20261204');
  assert.equal(f.orderNo('k3f9qzXYZ', d), 'ORD-20261204-K3F9QZ');
  assert.equal(f.txnNo('ORD-20261204-K3F9QZ', 'ORDER_PLACED'), 'TXN-20261204-K3F9QZ-PL');
  assert.equal(f.dateTimeText(d), 'Dec 4, 2026, 1:30 AM');
});

test('phones and search', () => {
  assert.equal(f.validPhone('09171234567'), true);
  assert.equal(f.validPhone('+639171234567'), true);
  assert.equal(f.validPhone('0917123456'), false);
  assert.equal(f.cleanPhone('0917 123 4567'), '09171234567');
  assert.equal(f.cleanPhone('639171234567'), '+639171234567');
  const list = [tomato, { ...tomato, id: 'm', name: 'Mangga', category: 'FRUITS', priceCentavos: 12000 }, { ...tomato, id: 'x', status: 'ARCHIVED' }];
  assert.deepEqual(f.filterProducts(list, { q: 'mang' }).map((p) => p.id), ['m']);
  assert.deepEqual(f.filterProducts(list, { category: 'VEGETABLES' }).map((p) => p.id), ['t1']);
  assert.deepEqual(f.filterProducts(list, { sort: 'PRICE_HIGH' }).map((p) => p.id), ['m', 't1']);
});

test('farmers from listings', () => {
  const fs = f.farmersFrom([tomato, { ...tomato, id: 't2', category: 'FRUITS' }, { ...tomato, id: 't3', farmerId: 'f2', farmName: 'B' }]);
  assert.equal(fs.length, 2);
  assert.equal(fs[0].id, 'f1');
  assert.deepEqual([...fs[0].categories].sort(), ['FRUITS', 'VEGETABLES']);
});

test('farmer profile: details and every listed product, in stock first', () => {
  const list = [
    { ...tomato, id: 'a', name: 'Tomato', farmerId: 'f1', farmerName: 'Ana Reyes', farmName: 'Bukid ni Ana', farmMunicipality: 'Lipa', farmProvince: 'Batangas' },
    { ...tomato, id: 'b', name: 'Ampalaya', farmerId: 'f1', farmerName: 'Ana Reyes', inStock: false, category: 'VEGETABLES' },
    { ...tomato, id: 'c', name: 'Mango', farmerId: 'f1', farmerName: 'Ana Reyes', category: 'FRUITS' },
    { ...tomato, id: 'd', name: 'Rice', farmerId: 'f1', status: 'ARCHIVED' },
    { ...tomato, id: 'e', name: 'Pechay', farmerId: 'f2', farmerName: '', farmName: 'Zeny Farm' },
  ];
  const p = f.farmerProfile(list, 'f1');
  assert.equal(p.name, 'Ana Reyes');
  assert.equal(p.farm, 'Bukid ni Ana');
  assert.equal(p.town, 'Lipa, Batangas');
  assert.equal(p.onSale, 2);
  assert.deepEqual(p.products.map((x) => x.id), ['c', 'a', 'b']);
  assert.deepEqual([...p.categories].sort(), ['FRUITS', 'VEGETABLES']);
  const z = f.farmerProfile(list, 'f2');
  assert.equal(z.name, 'Zeny Farm');
  assert.equal(z.farm, null);
  assert.equal(f.farmerProfile(list, 'nobody'), null);
});
