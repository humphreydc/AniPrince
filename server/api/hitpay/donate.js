// POST /api/hitpay/donate  { amountCentavos, message?, donationId?, from? }  (Authorization: Bearer <Firebase ID token>)
// Starts a donation to AniPrince farmers and returns { url, donationId, mode }: the HitPay checkout page.
// With donationId it resumes that pending donation (same page while it is still open), so going
// back to HitPay never makes a second payment for one gift.
import { db, FieldValue } from '../../lib/firebase.js';
import * as hitpay from '../../lib/hitpay.js';
import { callHitpay, fetchRequest, handle, HttpError, json, mode, recordDonation, signedIn, preflight } from '../../lib/payments.js';

const BUYER_ROLES = ['CUSTOMER', 'BUSINESS_BUYER'];

export const OPTIONS = preflight;

export async function POST(request) {
  return handle(async () => {
    const { user, body } = await signedIn(request);
    const profileSnap = await db().collection('users').doc(user.uid).get();
    const profile = profileSnap.exists ? profileSnap.data() : {};
    const role = user.role || profile.role;
    if (!BUYER_ROLES.includes(role)) {
      throw new HttpError(403, 'Donations are made from a customer account.');
    }
    const donations = db().collection('donations');

    const resumeId = body && body.donationId;
    if (resumeId !== undefined && resumeId !== null) {
      if (typeof resumeId !== 'string' || !/^[A-Za-z0-9]{1,128}$/.test(resumeId)) {
        throw new HttpError(400, 'Unknown donation');
      }
      const ref = donations.doc(resumeId);
      const snap = await ref.get();
      const d = snap.exists ? snap.data() : null;
      if (!d || d.donorId !== user.uid) {
        throw new HttpError(404, 'Donation not found');
      }
      if (d.status !== 'PENDING') {
        throw new HttpError(409, 'This donation is already received. Thank you!');
      }
      if (d.hitpayRequestId && d.hitpayUrl && d.hitpayMode === mode()) {
        const existing = await fetchRequest(d.hitpayRequestId);
        if (hitpay.isPaid(existing)) {
          await recordDonation(resumeId, existing);
          throw new HttpError(409, 'This donation is already received. Thank you!');
        }
        if (!hitpay.isDead(existing)) {
          return json(200, { url: d.hitpayUrl, donationId: resumeId, mode: mode() });
        }
      }
      return json(200, { ...(await openRequest(ref, d, user.email, hitpay.returnUrl(request.url, body && body.from))), donationId: resumeId });
    }

    const amountCentavos = body && body.amountCentavos;
    const problem = hitpay.donationAmountProblem(amountCentavos);
    if (problem) {
      throw new HttpError(400, problem);
    }
    const ref = donations.doc();
    const donation = {
      donorId: user.uid,
      donorName: String(profile.fullName || user.name || '').slice(0, 100),
      donorEmail: user.email || null,
      amountCentavos,
      message: hitpay.cleanMessage(body.message),
      status: 'PENDING',
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };
    await ref.set(donation);
    return json(200, { ...(await openRequest(ref, donation, user.email, hitpay.returnUrl(request.url, body && body.from))), donationId: ref.id });
  });
}

/** Makes a new HitPay payment request for the donation and saves it on the donation. */
async function openRequest(ref, donation, email, redirectUrl) {
  const pr = await callHitpay('POST', '/payment-requests', hitpay.donationRequestFields(donation, ref.id, email, redirectUrl));
  if (!pr.id || !pr.url) {
    throw new HttpError(502, 'HitPay could not take the payment right now. Please try again.');
  }
  await ref.update({
    hitpayRequestId: pr.id,
    hitpayUrl: pr.url,
    hitpayMode: mode(),
    updatedAt: FieldValue.serverTimestamp(),
  });
  return { url: pr.url, mode: mode() };
}
