// POST /api/hitpay/webhook  HitPay webhooks (payment_request.completed, charge.created, ...).
// Checks the Hitpay-Signature (HMAC-SHA256 of the raw body with HITPAY_WEBHOOK_SALT), then reads the
// payment request from HitPay's API and records it. The body is only used to find which request;
// the money facts always come from the API.
import * as hitpay from '../../lib/hitpay.js';
import { fetchRequest, recordPayment } from '../../lib/payments.js';

export async function POST(request) {
  const raw = Buffer.from(await request.arrayBuffer());
  if (!hitpay.verifySignature(raw, request.headers.get('hitpay-signature'), process.env.HITPAY_WEBHOOK_SALT)) {
    console.warn('HitPay webhook with a bad signature', request.headers.get('hitpay-event-object'), request.headers.get('hitpay-event-type'));
    return new Response('bad signature', { status: 401 });
  }
  let body;
  try {
    body = JSON.parse(raw.toString('utf8'));
  } catch (e) {
    return new Response('bad json', { status: 400 });
  }
  const object = request.headers.get('hitpay-event-object');
  const requestId = body.payment_request_id || (object === 'payment_request' || body.reference_number !== undefined ? body.id : null);
  console.log('HitPay webhook', object, request.headers.get('hitpay-event-type'), requestId);
  if (typeof requestId !== 'string' || !requestId) {
    return new Response('ignored', { status: 200 });
  }
  try {
    const pr = await fetchRequest(requestId);
    const orderId = typeof pr.reference_number === 'string' ? pr.reference_number : '';
    if (!/^[A-Za-z0-9]{1,128}$/.test(orderId)) {
      return new Response('not an AniPrince order', { status: 200 });
    }
    const result = await recordPayment(orderId, pr);
    return new Response(result.paymentStatus || 'ok', { status: 200 });
  } catch (e) {
    console.error('Could not record HitPay payment', requestId, e);
    return new Response('retry', { status: 500 });   // HitPay retries failed deliveries
  }
}
