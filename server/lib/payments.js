// Shared by the endpoints in api/hitpay: HitPay API calls, the signed-in buyer, and recording a payment.
//
// Writes go through the Admin SDK, so firestore.rules do not apply here. This code makes the same
// checks and the same records the app makes when staff take cash: a payment receipt (PR-...) from the
// day's counter, a transaction record and a notification for the buyer.
import { appCheck, auth, db, FieldValue, SetupError } from './firebase.js';
import * as hitpay from './hitpay.js';

export class HttpError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

export function mode() {
  return (process.env.HITPAY_MODE || 'sandbox').trim().toLowerCase();
}

// The customer website (another origin) calls the server from the browser. Callers prove who they
// are with a Firebase ID token in the Authorization header, never with cookies, so any origin may call.
export const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type, X-Firebase-AppCheck',
  'Access-Control-Max-Age': '86400',
};

export function json(status, body) {
  return Response.json(body, { status, headers: CORS_HEADERS });
}

/** The browser's CORS preflight (OPTIONS) for the website's calls. */
export function preflight() {
  return new Response(null, { status: 204, headers: CORS_HEADERS });
}

/** Runs an endpoint, turning thrown errors into { error } JSON the app shows. */
export async function handle(fn) {
  try {
    return await fn();
  } catch (e) {
    if (e instanceof HttpError) {
      return json(e.status, { error: e.message });
    }
    if (e instanceof SetupError) {
      console.error(e.message);
      return json(503, { error: `Online payment isn't set up yet: ${e.message}.` });
    }
    console.error(e);
    return json(500, { error: 'Something went wrong. Please try again.' });
  }
}

export async function callHitpay(method, path, form) {
  const key = process.env.HITPAY_API_KEY;
  if (!key) {
    throw new SetupError('HITPAY_API_KEY is not set on the server');
  }
  const res = await fetch(hitpay.baseUrl(mode()) + path, {
    method,
    headers: {
      'X-BUSINESS-API-KEY': key,
      'X-Requested-With': 'XMLHttpRequest',
      ...(form ? { 'Content-Type': 'application/x-www-form-urlencoded' } : {}),
    },
    body: form ? new URLSearchParams(form).toString() : undefined,
  });
  const text = await res.text();
  if (!res.ok) {
    console.error('HitPay API error', path, res.status, text.slice(0, 500));
    if (res.status === 401 || res.status === 403) {
      throw new SetupError(`HitPay refused the API key (HTTP ${res.status}). Check HITPAY_API_KEY and that HITPAY_MODE matches the key (sandbox key: sandbox)`);
    }
    throw new HttpError(502, `HitPay could not take the payment right now (HTTP ${res.status}). Please try again.`);
  }
  return JSON.parse(text);
}

/** The payment request as HitPay has it now (never trust a webhook body for money). */
export async function fetchRequest(requestId) {
  const pr = await callHitpay('GET', `/payment-requests/${encodeURIComponent(requestId)}`);
  if (hitpay.isPaid(pr) || hitpay.isDead(pr)) {
    return pr;
  }
  // HitPay can take the money (a succeeded charge) while the request itself still says "pending"
  // and lists no payments, so a buyer who paid was told HitPay hadn't confirmed it. Look at the
  // request's charges too. A failure here only means we fall back to the request as it was.
  try {
    const charges = await callHitpay('GET', `/charges?payment_request_id=${encodeURIComponent(requestId)}&per_page=50`);
    const merged = hitpay.withCharges(pr, charges && charges.data);
    if (hitpay.isPaid(merged)) {
      console.log('HitPay request', requestId, 'is', pr.status, 'but has a succeeded charge');
    }
    return merged;
  } catch (e) {
    console.error('Could not list HitPay charges for', requestId, e.message);
    return pr;
  }
}

/** True when APPCHECK_ENFORCE is "true": only the real app (valid App Check token) may call. */
export function appCheckEnforced() {
  return (process.env.APPCHECK_ENFORCE || '').trim().toLowerCase() === 'true';
}

/**
 * Checks the Firebase App Check token in "X-Firebase-AppCheck" (sent by the app). Always checked
 * when present; a missing or bad token is refused only when APPCHECK_ENFORCE is on, so the server
 * keeps working while App Check is being set up.
 */
export async function requireApp(request, verify = (t) => appCheck().verifyToken(t)) {
  const token = request.headers.get('x-firebase-appcheck') || '';
  if (!token) {
    if (appCheckEnforced()) throw new HttpError(401, 'Please update the AniPrince app and try again.');
    return false;
  }
  try {
    await verify(token);
    return true;
  } catch (e) {
    console.error('App Check token rejected:', e.message);
    if (appCheckEnforced()) throw new HttpError(401, 'Please update the AniPrince app and try again.');
    return false;
  }
}

/** The signed-in user (Firebase ID token in "Authorization: Bearer ...") and the JSON body. */
export async function signedIn(request) {
  if (request.method !== 'POST') {
    throw new HttpError(405, 'POST only');
  }
  await requireApp(request);
  const header = request.headers.get('authorization') || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : '';
  const firebaseAuth = auth();   // a setup problem shows as itself, not as "sign in again"
  let user;
  try {
    user = await firebaseAuth.verifyIdToken(token);
  } catch (e) {
    console.error('ID token rejected:', e.message);   // e.g. service account from another Firebase project
    throw new HttpError(401, 'Please sign in again.');
  }
  let body;
  try {
    body = await request.json();
  } catch (e) {
    body = null;
  }
  return { user, body };
}

/** The signed-in buyer and their order. */
export async function buyerOrder(request) {
  const { user, body } = await signedIn(request);
  const orderId = body && body.orderId;
  if (typeof orderId !== 'string' || !/^[A-Za-z0-9]{1,128}$/.test(orderId)) {
    throw new HttpError(400, 'Missing order');
  }
  const ref = db().collection('orders').doc(orderId);
  const snap = await ref.get();
  return { user, orderId, ref, order: snap.exists ? snap.data() : null, body };
}

/**
 * Records a completed payment request on the order, once. Money that arrives after the order was
 * cancelled or rejected is marked REFUND_PENDING, so staff return it from the website.
 */
export async function recordPayment(orderId, pr) {
  const ref = db().collection('orders').doc(orderId);
  return db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const order = snap.exists ? snap.data() : null;
    const outcome = hitpay.paymentOutcome(order, orderId, pr);
    if (outcome.action === 'ignore') {
      console.log('HitPay payment not recorded', orderId, outcome.reason);
      return { paymentStatus: order ? order.paymentStatus : null, reason: outcome.reason };
    }
    const paymentId = hitpay.paymentIdOf(pr);
    const status = outcome.action === 'paid' ? 'PAID' : 'REFUND_PENDING';
    const fields = {
      paymentStatus: status,
      hitpayPaymentId: paymentId,
      paymentReference: paymentId || pr.id,
      updatedBy: 'hitpay',
      updatedAt: FieldValue.serverTimestamp(),
    };
    let receipt = null;
    if (status === 'PAID') {
      const counterRef = db().collection('counters').doc(hitpay.counterId('PR', new Date()));
      const counter = await tx.get(counterRef);
      const next = counter.exists ? counter.get('next') : null;
      const n = Number.isInteger(next) ? next : 1;
      receipt = hitpay.receiptNo(counterRef.id, n);
      tx.set(counterRef, { next: n + 1, updatedAt: FieldValue.serverTimestamp() });
      Object.assign(fields, {
        paymentReceiptNo: receipt,
        paidAt: FieldValue.serverTimestamp(),
        paidBy: 'hitpay',
        paidByName: 'HitPay',
      });
    } else {
      fields.paymentNote = 'Paid through HitPay after the order was closed. Refund the customer.';
    }
    tx.update(ref, fields);
    tx.set(db().collection('transactions').doc(`${orderId}-PAYMENT_RECEIVED`), {
      txnNo: hitpay.transactionNo(order.orderNo, 'PY'),
      type: 'PAYMENT_RECEIVED',
      orderId,
      orderNo: order.orderNo,
      buyerId: order.buyerId,
      amountCentavos: order.totalCentavos,
      paymentMethod: order.paymentMethod,
      orderStatusAfter: order.status,
      paymentStatusAfter: status,
      by: 'hitpay',
      byName: 'HitPay',
      role: 'SYSTEM',
      note: `HitPay ${paymentId || pr.id}`,
      createdAt: FieldValue.serverTimestamp(),
    });
    const message = status === 'PAID'
      ? `We received your HitPay payment for order ${order.orderNo}. Receipt ${receipt}.`
      : `We received your HitPay payment for order ${order.orderNo}, but the order was already closed. We'll refund you.`;
    tx.set(db().collection('notifications').doc(), {
      userId: order.buyerId,
      recipientId: order.buyerId,
      senderId: 'hitpay',
      type: 'PAYMENT',
      title: status === 'PAID' ? 'Payment received' : 'Payment to refund',
      message,
      body: message,
      orderId,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { paymentStatus: status };
  });
}

/**
 * Records a completed donation payment, once: a DR- receipt from the day's counter and a thank-you
 * notification. Donations have no order, so no transactions/ record is written.
 */
export async function recordDonation(donationId, pr) {
  const ref = db().collection('donations').doc(donationId);
  return db().runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const donation = snap.exists ? snap.data() : null;
    const outcome = hitpay.donationOutcome(donation, donationId, pr);
    if (outcome.action === 'ignore') {
      console.log('HitPay donation not recorded', donationId, outcome.reason);
      return { status: donation ? donation.status : null, reason: outcome.reason };
    }
    const paymentId = hitpay.paymentIdOf(pr);
    const counterRef = db().collection('counters').doc(hitpay.counterId('DR', new Date()));
    const counter = await tx.get(counterRef);
    const next = counter.exists ? counter.get('next') : null;
    const n = Number.isInteger(next) ? next : 1;
    const receipt = hitpay.receiptNo(counterRef.id, n);
    tx.set(counterRef, { next: n + 1, updatedAt: FieldValue.serverTimestamp() });
    tx.update(ref, {
      status: 'PAID',
      receiptNo: receipt,
      hitpayPaymentId: paymentId,
      paidAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    const message = `Thank you for your donation of PHP ${hitpay.toAmount(donation.amountCentavos)} to AniPrince farmers. Receipt ${receipt}.`;
    tx.set(db().collection('notifications').doc(), {
      userId: donation.donorId,
      recipientId: donation.donorId,
      senderId: 'hitpay',
      type: 'PAYMENT',
      title: 'Thank you for your donation',
      message,
      body: message,
      donationId,
      read: false,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { status: 'PAID', receiptNo: receipt };
  });
}
