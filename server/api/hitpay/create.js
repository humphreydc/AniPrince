// POST /api/hitpay/create  { orderId }  (Authorization: Bearer <Firebase ID token>)
// Returns { url } of the order's HitPay checkout page. One payment request per order: if one is
// open it is reused, and if HitPay already took the money the order is marked paid and no page is
// given, so a buyer can never pay twice.
import * as hitpay from '../../lib/hitpay.js';
import { buyerOrder, callHitpay, fetchRequest, handle, HttpError, json, mode, recordPayment } from '../../lib/payments.js';

export async function POST(request) {
  return handle(async () => {
    const { user, orderId, ref, order } = await buyerOrder(request);
    const problem = hitpay.payableProblem(order, user.uid);
    if (problem) {
      throw new HttpError(409, problem);
    }
    if (order.hitpayRequestId && order.hitpayUrl && order.hitpayMode === mode()
        && order.hitpayAmountCentavos === order.totalCentavos) {
      const existing = await fetchRequest(order.hitpayRequestId);
      if (hitpay.isPaid(existing)) {
        await recordPayment(orderId, existing);
        throw new HttpError(409, 'This order is already paid.');
      }
      if (!hitpay.isDead(existing)) {
        return json(200, { url: order.hitpayUrl, mode: mode() });
      }
    }
    const pr = await callHitpay('POST', '/payment-requests', hitpay.paymentRequestFields(order, orderId, user.email, hitpay.returnUrl(request.url)));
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
