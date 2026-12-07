// POST /api/hitpay/create  { orderId }  (Authorization: Bearer <Firebase ID token>)
// Makes (or reuses) the HitPay payment request for one of the buyer's HITPAY orders: { url }.
import * as hitpay from '../../lib/hitpay.js';
import { buyerOrder, callHitpay, handle, HttpError, json, mode } from '../../lib/payments.js';

export async function POST(request) {
  return handle(async () => {
    const { user, orderId, ref, order } = await buyerOrder(request);
    const problem = hitpay.payableProblem(order, user.uid);
    if (problem) {
      throw new HttpError(409, problem);
    }
    // Reuse the open request, so tapping Pay twice can't make two payments for one order.
    if (order.hitpayRequestId && order.hitpayUrl && order.hitpayMode === mode()
        && order.hitpayAmountCentavos === order.totalCentavos) {
      return json(200, { url: order.hitpayUrl, mode: mode() });
    }
    const pr = await callHitpay('POST', '/payment-requests', hitpay.paymentRequestFields(order, orderId, user.email));
    if (!pr.id || !pr.url) {
      throw new HttpError(502, 'HitPay could not take the payment right now. Please try again.');
    }
    await ref.update({
      hitpayRequestId: pr.id,
      hitpayUrl: pr.url,
      hitpayAmountCentavos: order.totalCentavos,
      hitpayMode: mode(),
    });
    return json(200, { url: pr.url, mode: mode() });
  });
}
