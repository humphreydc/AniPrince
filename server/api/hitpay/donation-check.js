// POST /api/hitpay/donation-check  { donationId }  (Authorization: Bearer <Firebase ID token>)
// Asks HitPay whether the donation is paid and records it: { status, receiptNo, reason }.
// The app calls this when the donor comes back from HitPay, so the thank-you shows even without the webhook.
import { db } from '../../lib/firebase.js';
import { fetchRequest, handle, HttpError, json, recordDonation, signedIn, preflight } from '../../lib/payments.js';

export const OPTIONS = preflight;

export async function POST(request) {
  return handle(async () => {
    const { user, body } = await signedIn(request);
    const donationId = body && body.donationId;
    if (typeof donationId !== 'string' || !/^[A-Za-z0-9]{1,128}$/.test(donationId)) {
      throw new HttpError(400, 'Unknown donation');
    }
    const snap = await db().collection('donations').doc(donationId).get();
    const d = snap.exists ? snap.data() : null;
    if (!d || d.donorId !== user.uid) {
      throw new HttpError(404, 'Donation not found');
    }
    if (d.status !== 'PENDING' || !d.hitpayRequestId) {
      return json(200, { status: d.status, receiptNo: d.receiptNo ?? null });
    }
    const result = await recordDonation(donationId, await fetchRequest(d.hitpayRequestId));
    return json(200, { status: result.status, receiptNo: result.receiptNo ?? null, reason: result.reason ?? null });
  });
}
