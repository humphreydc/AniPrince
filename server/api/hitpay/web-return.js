// GET /api/hitpay/web-return  HitPay's redirect_url for payments started on the customer website
// ({ from: 'web' } in create/donate). Sends the buyer back to the website's payment page, which then
// checks the payment itself. Nothing here marks anything paid: only the check and the webhook do that.
import { webReturnLink } from '../../lib/hitpay.js';

export async function GET(request) {
  const reference = new URL(request.url).searchParams.get('reference');
  return new Response(null, { status: 302, headers: { location: webReturnLink(reference), 'cache-control': 'no-store' } });
}
