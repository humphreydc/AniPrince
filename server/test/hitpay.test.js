import test from 'node:test';
import assert from 'node:assert/strict';
import * as h from '../lib/hitpay.js';

const order = {
  buyerId: 'u1', buyerName: 'Ana', orderNo: 'ORD-20261207-ABC123', status: 'PENDING',
  paymentMethod: 'HITPAY', paymentStatus: 'UNPAID', totalCentavos: 12345, hitpayRequestId: 'pr1',
};
const pr = { id: 'pr1', status: 'completed', reference_number: 'abc123', amount: '123.45', currency: 'php',
  payments: [{ id: 'pay1', status: 'succeeded' }] };

test('signature is HMAC-SHA256 of the raw body with the salt', () => {
  const body = Buffer.from('{"id":"pr1","status":"completed"}');
  const sig = h.sign(body, 'salt');
  assert.equal(h.verifySignature(body, sig, 'salt'), true);
  assert.equal(h.verifySignature(body, sig.toUpperCase(), 'salt'), true);
  assert.equal(h.verifySignature(body, sig, 'other'), false);
  assert.equal(h.verifySignature(Buffer.from('{}'), sig, 'salt'), false);
  assert.equal(h.verifySignature(body, 'abc', 'salt'), false);
  assert.equal(h.verifySignature(body, undefined, 'salt'), false);
  assert.equal(h.verifySignature(body, sig, ''), false);
});

test('amounts convert between centavos and HitPay strings', () => {
  assert.equal(h.toAmount(12345), '123.45');
  assert.equal(h.toAmount(5), '0.05');
  assert.equal(h.toAmount(100000), '1000.00');
  assert.throws(() => h.toAmount(0));
  assert.throws(() => h.toAmount(1.5));
  assert.equal(h.toCentavos('123.45'), 12345);
  assert.equal(h.toCentavos(123.4), 12340);
  assert.equal(h.toCentavos('1000'), 100000);
  assert.equal(h.toCentavos('12.345'), null);
  assert.equal(h.toCentavos('abc'), null);
});

test('receipt numbers follow the app (Philippine day)', () => {
  // 2026-12-06 17:00 UTC is 2026-12-07 01:00 in Manila
  const id = h.counterId('PR', new Date('2026-12-06T17:00:00Z'));
  assert.equal(id, 'PR-20261207');
  assert.equal(h.receiptNo(id, 7), 'PR-20261207-0007');
  assert.equal(h.transactionNo('ORD-20261207-ABC123', 'PY'), 'TXN-20261207-ABC123-PY');
});

test('only the buyer can pay an open, unpaid HitPay order', () => {
  assert.equal(h.payableProblem(order, 'u1'), null);
  assert.match(h.payableProblem(order, 'u2'), /not your order/);
  assert.match(h.payableProblem({ ...order, paymentMethod: 'CASH' }, 'u1'), /not paid through HitPay/);
  assert.match(h.payableProblem({ ...order, paymentStatus: 'PAID' }, 'u1'), /already paid/);
  assert.match(h.payableProblem({ ...order, status: 'CANCELLED' }, 'u1'), /closed/);
  assert.match(h.payableProblem(null, 'u1'), /not found/);
});

test('payment request fields', () => {
  const f = h.paymentRequestFields(order, 'abc123', 'ana@example.com');
  assert.equal(f.amount, '123.45');
  assert.equal(f.currency, 'PHP');
  assert.equal(f.reference_number, 'abc123');
  assert.equal(f.email, 'ana@example.com');
  assert.equal('email' in h.paymentRequestFields(order, 'abc123', undefined), false);
});

test('a completed payment marks the order paid, once', () => {
  assert.deepEqual(h.paymentOutcome(order, 'abc123', pr), { action: 'paid' });
  assert.equal(h.paymentOutcome({ ...order, paymentStatus: 'PAID' }, 'abc123', pr).action, 'ignore');
  assert.equal(h.paymentOutcome({ ...order, status: 'CANCELLED' }, 'abc123', pr).action, 'refund');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, status: 'pending', payments: [] }).action, 'ignore');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, status: 'pending' }).action, 'paid', 'a succeeded payment counts');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, status: 'COMPLETED', payments: [] }).action, 'paid');
  assert.equal(h.isDead({ status: 'expired' }), true);
  assert.equal(h.isDead({ status: 'pending' }), false);
  assert.equal(h.paymentOutcome(order, 'other', pr).action, 'ignore');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, amount: '1.00' }).action, 'ignore');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, currency: 'SGD' }).action, 'ignore');
  assert.equal(h.paymentOutcome(order, 'abc123', { ...pr, id: 'pr2' }).action, 'ignore');
  assert.equal(h.paymentOutcome({ ...order, paymentMethod: 'CASH' }, 'abc123', pr).action, 'ignore');
  assert.equal(h.paymentOutcome(null, 'abc123', pr).action, 'ignore');
  assert.equal(h.paymentIdOf(pr), 'pay1');
});

const donation = { donorId: 'u1', donorName: 'Ana', amountCentavos: 10000, status: 'PENDING', hitpayRequestId: 'pr9' };
const donationPr = { id: 'pr9', status: 'completed', reference_number: 'DON-d1', amount: '100.00', currency: 'PHP',
  payments: [{ id: 'pay9', status: 'succeeded' }] };

test('references tell orders and donations apart', () => {
  assert.equal(h.donationReference('d1'), 'DON-d1');
  assert.deepEqual(h.parseReference('DON-d1'), { kind: 'donation', id: 'd1' });
  assert.deepEqual(h.parseReference('abc123'), { kind: 'order', id: 'abc123' });
  assert.equal(h.parseReference('DON-'), null);
  assert.equal(h.parseReference('../x'), null);
  assert.equal(h.parseReference(undefined), null);
});

test('donation amounts stay within the limits', () => {
  assert.equal(h.donationAmountProblem(10000), null);
  assert.equal(h.donationAmountProblem(h.DONATION_MIN), null);
  assert.match(h.donationAmountProblem(h.DONATION_MIN - 1), /smallest/);
  assert.match(h.donationAmountProblem(h.DONATION_MAX + 1), /largest/);
  assert.match(h.donationAmountProblem(100.5), /Enter/);
  assert.match(h.donationAmountProblem(undefined), /Enter/);
  assert.equal(h.cleanMessage('  Keep \n going!  '), 'Keep going!');
  assert.equal(h.cleanMessage(42), '');
  assert.equal(h.cleanMessage('x'.repeat(300)).length, 200);
});

test('donation payment request fields', () => {
  const f = h.donationRequestFields(donation, 'd1', 'ana@example.com');
  assert.equal(f.amount, '100.00');
  assert.equal(f.reference_number, 'DON-d1');
  assert.equal(f.currency, 'PHP');
  assert.equal(f.email, 'ana@example.com');
});

test('a completed donation payment is recorded once', () => {
  assert.deepEqual(h.donationOutcome(donation, 'd1', donationPr), { action: 'paid' });
  assert.equal(h.donationOutcome({ ...donation, status: 'PAID' }, 'd1', donationPr).action, 'ignore');
  assert.equal(h.donationOutcome(donation, 'd2', donationPr).action, 'ignore');
  assert.equal(h.donationOutcome(donation, 'd1', { ...donationPr, amount: '1.00' }).action, 'ignore');
  assert.equal(h.donationOutcome(donation, 'd1', { ...donationPr, id: 'other' }).action, 'ignore');
  assert.equal(h.donationOutcome(donation, 'd1', { ...donationPr, status: 'pending', payments: [] }).action, 'ignore');
  assert.equal(h.donationOutcome(null, 'd1', donationPr).action, 'ignore');
  // an order with the same id never matches a donation reference
  assert.equal(h.paymentOutcome(order, 'd1', donationPr).action, 'ignore');
});

test('a succeeded charge counts even while the request still says pending', () => {
  const pr = { id: 'pr1', status: 'pending', amount: '150.00', currency: 'php', reference_number: 'o1', payments: [] };
  assert.equal(h.isPaid(pr), false);
  const paid = h.withCharges(pr, [
    { id: 'c0', payment_request_id: 'other', status: 'succeeded', amount: 150, currency: 'php' },
    { id: 'c1', payment_request_id: 'pr1', status: 'failed', amount: 150, currency: 'php' },
    { id: 'c2', payment_request_id: 'pr1', status: 'succeeded', amount: 150, currency: 'php' },
  ]);
  assert.equal(h.isPaid(paid), true);
  assert.equal(h.paymentIdOf(paid), 'c2');
  assert.deepEqual(h.paymentOutcome({ paymentMethod: 'HITPAY', paymentStatus: 'UNPAID', status: 'PENDING', totalCentavos: 15000, hitpayRequestId: 'pr1' }, 'o1', paid), { action: 'paid' });
  // wrong amount or another request's charge never counts
  assert.equal(h.isPaid(h.withCharges(pr, [{ id: 'c3', payment_request_id: 'pr1', status: 'succeeded', amount: 1.5, currency: 'php' }])), false);
  assert.equal(h.withCharges(pr, undefined), pr);
});

test('amounts with commas or as numbers still match', () => {
  assert.equal(h.toCentavos('1,234.50'), 123450);
  assert.equal(h.toCentavos(70.56), 7056);
  assert.equal(h.toCentavos(1000), 100000);
});

test('HitPay sends the buyer back to the return page, which opens the app', () => {
  assert.equal(h.returnUrl('https://aniprince-server.vercel.app/api/hitpay/create'), 'https://aniprince-server.vercel.app/api/hitpay/return');
  assert.equal(h.returnUrl('http://localhost:3000/api/hitpay/create'), null);
  const order = { totalCentavos: 15000, orderNo: 'ORD-1', buyerName: 'Ana' };
  assert.equal(h.paymentRequestFields(order, 'o1', null, 'https://x.vercel.app/api/hitpay/return').redirect_url, 'https://x.vercel.app/api/hitpay/return');
  assert.equal('redirect_url' in h.paymentRequestFields(order, 'o1', null, null), false);
  assert.equal(h.appLinks('abc123').app, 'aniprince://payment-return?reference=abc123');
  assert.equal(h.appLinks('DON-d1').intent, 'intent://payment-return?reference=DON-d1#Intent;scheme=aniprince;package=com.example.aniprince;end');
  assert.equal(h.appLinks('<script>').app, 'aniprince://payment-return');
});
