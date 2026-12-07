// POST /api/hitpay/check  { orderId }  (Authorization: Bearer <Firebase ID token>)
// Asks HitPay whether the order's payment request is paid and records it: { paymentStatus }.
// The app calls this when the buyer comes back from HitPay, so a payment shows even if the
// webhook is late or not set up yet.
import { buyerOrder, callHitpay, handle, HttpError, json, recordPayment } from '../../lib/payments.js';

export async function POST(request) {
  return handle(async () => {
    const { user, orderId, order } = await buyerOrder(request);
    if (!order || order.buyerId !== user.uid) {
      throw new HttpError(404, 'Order not found');
    }
    if (order.paymentMethod !== 'HITPAY' || !order.hitpayRequestId || order.paymentStatus !== 'UNPAID') {
      return json(200, { paymentStatus: order.paymentStatus });
    }
    const pr = await callHitpay('GET', `/payment-requests/${encodeURIComponent(order.hitpayRequestId)}`);
    const result = await recordPayment(orderId, pr);
    return json(200, { paymentStatus: result.paymentStatus });
  });
}
