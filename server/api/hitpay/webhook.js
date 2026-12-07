// POST /api/hitpay/webhook  HitPay's payment_request.completed webhook.
// Checks the Hitpay-Signature (HMAC-SHA256 of the raw body with HITPAY_WEBHOOK_SALT) before reading it.
import * as hitpay from '../../lib/hitpay.js';
import { recordPayment } from '../../lib/payments.js';

export async function POST(request) {
  const raw = Buffer.from(await request.arrayBuffer());
  if (!hitpay.verifySignature(raw, request.headers.get('hitpay-signature'), process.env.HITPAY_WEBHOOK_SALT)) {
    console.warn('HitPay webhook with a bad signature');
    return new Response('bad signature', { status: 401 });
  }
  if (request.headers.get('hitpay-event-object') !== 'payment_request'
      || request.headers.get('hitpay-event-type') !== 'completed') {
    return new Response('ignored', { status: 200 });
  }
  let pr;
  try {
    pr = JSON.parse(raw.toString('utf8'));
  } catch (e) {
    return new Response('bad json', { status: 400 });
  }
  const orderId = typeof pr.reference_number === 'string' ? pr.reference_number : '';
  if (!/^[A-Za-z0-9]{1,128}$/.test(orderId)) {
    return new Response('not an AniPrince order', { status: 200 });
  }
  try {
    const result = await recordPayment(orderId, pr);
    return new Response(result.paymentStatus || 'ok', { status: 200 });
  } catch (e) {
    console.error('Could not record HitPay payment', orderId, e);
    return new Response('retry', { status: 500 });   // HitPay retries failed deliveries
  }
}
