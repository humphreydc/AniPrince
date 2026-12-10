// POST /api/hitpay/check  { orderId }  (Authorization: Bearer <Firebase ID token>)
// Asks HitPay whether the order's payment request is paid and records it:
// { paymentStatus, hitpayStatus, reason }. The app calls this when the buyer comes back from
// HitPay and whenever it shows an unpaid online order, so a payment shows even without the webhook.
import { buyerOrder, fetchRequest, handle, HttpError, json, recordPayment, preflight } from '../../lib/payments.js';

export const OPTIONS = preflight;

export async function POST(request) {
  return handle(async () => {
    const { user, orderId, order } = await buyerOrder(request);
    if (!order || order.buyerId !== user.uid) {
      throw new HttpError(404, 'Order not found');
    }
    if (order.paymentMethod !== 'HITPAY' || !order.hitpayRequestId || order.paymentStatus !== 'UNPAID') {
      return json(200, { paymentStatus: order.paymentStatus });
    }
    const pr = await fetchRequest(order.hitpayRequestId);
    const result = await recordPayment(orderId, pr);
    return json(200, { paymentStatus: result.paymentStatus, hitpayStatus: pr.status ?? null, reason: result.reason ?? null });
  });
}
