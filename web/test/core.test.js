import { test } from 'node:test';
import assert from 'node:assert/strict';
import { shareOf, peso, toCentavos, manilaDate, manilaDayKey, weekStartOf, addDays, payoutSummary, toCsv, validPhone, stockEffect, units, donationSummary } from '../src/domain/core.js';

test('share rounds half up per line', () => {
  assert.equal(shareOf(12345, 800), 988); // 987.6
  assert.equal(shareOf(6250, 800), 500);
  assert.equal(shareOf(1, 5000), 1); // 0.5 rounds up
});

test('money parsing and display', () => {
  assert.equal(toCentavos('120.50'), 12050);
  assert.equal(toCentavos('0', 'Fee', { allowZero: true }), 0);
  assert.throws(() => toCentavos('abc'));
  assert.match(peso(12050), /120\.50/);
});

test('dates use Philippine time', () => {
  const lateUtc = new Date('2026-12-03T17:30:00Z'); // 1:30 AM on Dec 4 in Manila
  assert.equal(manilaDate(lateUtc), '2026-12-04');
  assert.equal(manilaDayKey(lateUtc), '20261204');
  assert.equal(weekStartOf(new Date('2026-12-06T15:00:00Z')), '2026-11-30'); // Sunday 11 PM → Monday Nov 30
  assert.equal(weekStartOf(new Date('2026-12-06T16:30:00Z')), '2026-12-07'); // Monday 12:30 AM
  assert.equal(addDays('2026-12-31', 1), '2027-01-01');
});

test('payout summary adds lines and subtracts the share', () => {
  const rows = [
    { productId: 'p1', productName: 'Rice', unit: 'SACK', quantityHundredths: 200, lineTotalCentavos: 200000, shareRateBps: 800 },
    { productId: 'p1', productName: 'Rice', unit: 'SACK', quantityHundredths: 100, lineTotalCentavos: 100000, shareRateBps: 800 },
  ];
  const s = payoutSummary(rows);
  assert.equal(s.salesValueCentavos, 300000);
  assert.equal(s.shareCentavos, 24000);
  assert.equal(s.earningsCentavos, 276000);
  assert.equal(s.lines.length, 1);
  assert.equal(units(s.lines[0].quantityHundredths), 3);
});

test('CSV guards against spreadsheet formulas', () => {
  const csv = toCsv([{ a: '=SUM(A1)', b: 'x,y' }], [{ label: 'A', value: (r) => r.a }, { label: 'B', value: (r) => r.b }]);
  assert.ok(csv.includes(`"'=SUM(A1)"`));
  assert.ok(csv.includes('"x,y"'));
});

test('phone numbers', () => {
  assert.ok(validPhone('09171234567'));
  assert.ok(validPhone('+639171234567'));
  assert.ok(!validPhone('9171234567'));
});

test('stock effect of status changes', () => {
  assert.equal(stockEffect('PENDING', 'CANCELLED'), 'RELEASE');
  assert.equal(stockEffect('ACCEPTED', 'CANCELLED'), 'RETURN');
  assert.equal(stockEffect('PENDING', 'ACCEPTED'), 'COMMIT');
});

test('donation summary counts paid donations only, grouped by donor', () => {
  const s = donationSummary([
    { donorId: 'a', donorName: 'Maria', amountCentavos: 10000, status: 'PAID', paidAt: new Date('2026-12-01') },
    { donorId: 'a', donorName: 'Maria Santos', amountCentavos: 5000, status: 'PAID', paidAt: new Date('2026-12-05') },
    { donorId: 'b', donorName: 'Jose', amountCentavos: 20000, status: 'PAID', paidAt: new Date('2026-12-03') },
    { donorId: 'c', donorName: 'Ana', amountCentavos: 99900, status: 'PENDING', createdAt: new Date('2026-12-06') },
  ]);
  assert.equal(s.totalCentavos, 35000);
  assert.equal(s.paidCount, 3);
  assert.equal(s.pendingCount, 1);
  assert.equal(s.donorCount, 2);
  assert.equal(s.averageCentavos, 11667);
  assert.deepEqual(s.donors.map((d) => [d.donorName, d.count, d.totalCentavos]), [['Jose', 1, 20000], ['Maria Santos', 2, 15000]]);
});
