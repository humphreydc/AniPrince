// Calls to the small AniPrince server (server/ on main, on Vercel): HitPay online payments,
// donations, and sign-in with a mobile number. The website sends the same requests as the app,
// plus { from: 'web' } so HitPay brings the buyer back to this website instead of the app.
import { auth } from '../firebase.js';
import { CONFIG } from '../config.js';
import { userError } from '../dom.js';
import { t } from '../i18n.js';

async function call(path, body, { signedIn = true } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (signedIn) {
    const u = auth.currentUser;
    if (!u) throw userError(t('errSignIn'));
    headers.Authorization = `Bearer ${await u.getIdToken()}`;
  }
  let res;
  try {
    res = await fetch(`${CONFIG.serverUrl}${path}`, { method: 'POST', headers, body: JSON.stringify(body ?? {}) });
  } catch {
    throw userError(t('errServerDown'));
  }
  let data = {};
  try {
    data = await res.json();
  } catch {
    data = {};
  }
  if (!res.ok) throw Object.assign(userError(data.error || t('errServerDown')), { status: res.status });
  return data;
}

/** { url } of the order's HitPay checkout page. */
export const payOrder = (orderId) => call('/api/hitpay/create', { orderId, from: 'web' });

/** Asks HitPay about the order's payment and records it: { paymentStatus }. */
export const checkOrderPayment = (orderId) => call('/api/hitpay/check', { orderId });

/** Starts (or resumes) a donation: { url, donationId }. */
export const donate = ({ amountCentavos, message, donationId }) =>
  call('/api/hitpay/donate', donationId ? { donationId, from: 'web' } : { amountCentavos, message: message || null, from: 'web' });

/** { status, receiptNo } of a donation. */
export const checkDonation = (donationId) => call('/api/hitpay/donation-check', { donationId });

/** Mobile number + password -> { token } (a Firebase custom token). */
export const phoneLogin = (phone, password) => call('/api/auth/phone-login', { phone, password }, { signedIn: false });
