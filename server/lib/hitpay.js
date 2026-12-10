// Plain helpers for the HitPay checkout, kept free of Firebase so they can be unit tested.

import crypto from 'node:crypto';

const BASE_URLS = {
  sandbox: 'https://api.sandbox.hit-pay.com/v1',
  live: 'https://api.hit-pay.com/v1',
};

const ZONE = 'Asia/Manila';

export function baseUrl(mode) {
  const url = BASE_URLS[mode];
  if (!url) {
    throw new Error(`HITPAY_MODE must be "sandbox" or "live", not "${mode}"`);
  }
  return url;
}

/**
 * HitPay signs each webhook with HMAC-SHA256 of the raw JSON body, keyed with the webhook
 * endpoint's salt, sent hex-encoded in the Hitpay-Signature header.
 */
export function verifySignature(rawBody, signature, salt) {
  if (!salt || typeof signature !== 'string' || !/^[0-9a-fA-F]{64}$/.test(signature) || !rawBody) {
    return false;
  }
  const expected = crypto.createHmac('sha256', salt).update(rawBody).digest();
  return crypto.timingSafeEqual(expected, Buffer.from(signature, 'hex'));
}

export function sign(rawBody, salt) {
  return crypto.createHmac('sha256', salt).update(rawBody).digest('hex');
}

/** 12345 centavos -> "123.45", the amount HitPay expects. */
export function toAmount(centavos) {
  if (!Number.isInteger(centavos) || centavos <= 0) {
    throw new Error('Order total must be a positive whole number of centavos');
  }
  return `${Math.floor(centavos / 100)}.${String(centavos % 100).padStart(2, '0')}`;
}

/** "123.45", 123.45, "1,234.50" or "123.4" -> centavos; null when it is not an amount. */
export function toCentavos(amount) {
  const s = (typeof amount === 'number' && Number.isFinite(amount) ? amount.toFixed(2) : String(amount ?? ''))
    .trim().replace(/,/g, '');
  const m = s.match(/^(\d+)(?:\.(\d{1,2}))?$/);
  if (!m) {
    return null;
  }
  return Number(m[1]) * 100 + Number((m[2] ?? '0').padEnd(2, '0'));
}

export function dayKey(at) {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: ZONE, year: 'numeric', month: '2-digit', day: '2-digit' })
    .formatToParts(at);
  const get = (t) => parts.find((p) => p.type === t).value;
  return `${get('year')}${get('month')}${get('day')}`;
}

/** Same numbering as the app's DocumentNumbers: counter PR-20261207, receipt PR-20261207-0003. */
export function counterId(prefix, at) {
  return `${prefix}-${dayKey(at)}`;
}

export function receiptNo(counter, n) {
  return `${counter}-${String(n).padStart(4, '0')}`;
}

export function transactionNo(orderNo, code) {
  return `TXN-${orderNo.substring('ORD-'.length)}-${code}`;
}

const FINAL = ['REJECTED', 'CANCELLED', 'COMPLETED'];

/** Can this buyer start (or resume) a HitPay payment for this order? Returns an error message or null. */
export function payableProblem(order, uid) {
  if (!order) return 'Order not found';
  if (order.buyerId !== uid) return 'This is not your order';
  if (order.paymentMethod !== 'HITPAY') return 'This order is not paid through HitPay';
  if (order.paymentStatus !== 'UNPAID') return 'This order is already paid';
  if (FINAL.includes(order.status)) return 'This order is already closed';
  return null;
}

/** The form fields for POST /payment-requests. */
export function paymentRequestFields(order, orderId, email, redirectUrl) {
  const fields = {
    amount: toAmount(order.totalCentavos),
    currency: 'PHP',
    reference_number: orderId,
    purpose: `AniPrince order ${order.orderNo || orderId}`,
    name: (order.buyerName || '').slice(0, 100),
    allow_repeated_payments: 'false',
  };
  if (email) fields.email = email;
  if (redirectUrl) fields.redirect_url = redirectUrl;
  return fields;
}

/**
 * Decides what a completed HitPay payment request means for the order.
 *   { action: 'ignore', reason }   nothing to do (already recorded, or not this order's payment)
 *   { action: 'paid' }             mark the order paid
 *   { action: 'refund' }           money came in for an order that was already closed: refund it
 */
const SUCCEEDED = ['succeeded', 'succeeded_manually'];

/** HitPay took the money: the request is completed, or one of its payments succeeded. */
export function isPaid(pr) {
  return Boolean(pr) && (String(pr.status).toLowerCase() === 'completed'
    || (pr.payments || []).some((p) => p && SUCCEEDED.includes(String(p.status).toLowerCase())));
}

/** A request that can no longer be paid, so a new one is needed. */
export function isDead(pr) {
  return Boolean(pr) && ['expired', 'canceled', 'cancelled', 'failed', 'inactive'].includes(String(pr.status).toLowerCase());
}

/**
 * The payment request with its succeeded charges (from GET /charges?payment_request_id=) added as
 * payments, so isPaid sees money HitPay took even while the request still reads "pending". Only
 * charges of this request, in its currency and for its full amount, count.
 */
export function withCharges(pr, charges) {
  if (!pr || !Array.isArray(charges)) return pr;
  const want = toCentavos(pr.amount);
  const currency = String(pr.currency || '').toUpperCase();
  const known = new Set((pr.payments || []).map((p) => p && p.id));
  const extra = charges
    .filter((c) => c && c.payment_request_id === pr.id
      && SUCCEEDED.includes(String(c.status).toLowerCase())
      && String(c.currency || '').toUpperCase() === currency
      && want !== null && toCentavos(c.amount) === want
      && !known.has(c.id))
    .map((c) => ({ id: c.id, status: String(c.status).toLowerCase(), amount: c.amount, currency: c.currency }));
  return extra.length ? { ...pr, payments: [...(pr.payments || []), ...extra] } : pr;
}

export function paymentOutcome(order, orderId, pr) {
  if (!order) return { action: 'ignore', reason: 'no such order' };
  if (!isPaid(pr)) return { action: 'ignore', reason: `HitPay says the payment is ${pr && pr.status}` };
  if (pr.reference_number !== orderId) return { action: 'ignore', reason: 'reference does not match the order' };
  if (order.paymentMethod !== 'HITPAY') return { action: 'ignore', reason: 'order is not a HitPay order' };
  if (order.hitpayRequestId && pr.id !== order.hitpayRequestId) {
    return { action: 'ignore', reason: 'not the payment request saved on the order' };
  }
  if (String(pr.currency || '').toUpperCase() !== 'PHP' || toCentavos(pr.amount) !== order.totalCentavos) {
    return { action: 'ignore', reason: 'amount or currency does not match the order' };
  }
  if (order.paymentStatus !== 'UNPAID') return { action: 'ignore', reason: `already ${order.paymentStatus}` };
  return FINAL.includes(order.status) ? { action: 'refund' } : { action: 'paid' };
}

export function paymentIdOf(pr) {
  const done = (pr.payments || []).find((p) => p && SUCCEEDED.includes(String(p.status).toLowerCase())) || (pr.payments || [])[0];
  return done && done.id ? String(done.id) : null;
}


// ------------------------------------------------------------------------------ donations

/** Smallest and largest gift the app accepts, in centavos (PHP 20 to PHP 50,000). */
export const DONATION_MIN = 2000;
export const DONATION_MAX = 5000000;

/** HitPay reference for a donation. The dash keeps it apart from order ids, which are letters and digits only. */
export function donationReference(donationId) {
  return `DON-${donationId}`;
}

/** What a HitPay reference_number points at: { kind: 'order' | 'donation', id } or null. */
export function parseReference(ref) {
  if (typeof ref !== 'string') return null;
  const don = ref.match(/^DON-([A-Za-z0-9]{1,128})$/);
  if (don) return { kind: 'donation', id: don[1] };
  if (/^[A-Za-z0-9]{1,128}$/.test(ref)) return { kind: 'order', id: ref };
  return null;
}

/** Returns an error message for a donation amount, or null when it is fine. */
export function donationAmountProblem(centavos) {
  if (!Number.isInteger(centavos)) return 'Enter a donation amount.';
  if (centavos < DONATION_MIN) return `The smallest donation is PHP ${DONATION_MIN / 100}.`;
  if (centavos > DONATION_MAX) return `The largest donation in the app is PHP ${(DONATION_MAX / 100).toLocaleString('en-US')}.`;
  return null;
}

/** Trims the donor's optional message to one tidy line of at most 200 characters. */
export function cleanMessage(text) {
  if (typeof text !== 'string') return '';
  return text.replace(/\s+/g, ' ').trim().slice(0, 200);
}

/** The form fields for POST /payment-requests for a donation. */
export function donationRequestFields(donation, donationId, email, redirectUrl) {
  const fields = {
    amount: toAmount(donation.amountCentavos),
    currency: 'PHP',
    reference_number: donationReference(donationId),
    purpose: 'Donation to AniPrince farmers',
    name: (donation.donorName || '').slice(0, 100),
    allow_repeated_payments: 'false',
  };
  if (email) fields.email = email;
  if (redirectUrl) fields.redirect_url = redirectUrl;
  return fields;
}

/**
 * Decides what a HitPay payment request means for a donation:
 *   { action: 'ignore', reason }   nothing to do
 *   { action: 'paid' }             mark the donation received
 */
export function donationOutcome(donation, donationId, pr) {
  if (!donation) return { action: 'ignore', reason: 'no such donation' };
  if (!isPaid(pr)) return { action: 'ignore', reason: `HitPay says the payment is ${pr && pr.status}` };
  if (pr.reference_number !== donationReference(donationId)) return { action: 'ignore', reason: 'reference does not match the donation' };
  if (donation.hitpayRequestId && pr.id !== donation.hitpayRequestId) {
    return { action: 'ignore', reason: 'not the payment request saved on the donation' };
  }
  if (String(pr.currency || '').toUpperCase() !== 'PHP' || toCentavos(pr.amount) !== donation.amountCentavos) {
    return { action: 'ignore', reason: 'amount or currency does not match the donation' };
  }
  if (donation.status !== 'PENDING') return { action: 'ignore', reason: `already ${donation.status}` };
  return { action: 'paid' };
}


/** Where HitPay sends the buyer after paying: this server's return page, which opens the app again. */
export function returnUrl(requestUrl, from = 'app') {
  try {
    const u = new URL(requestUrl);
    if (u.protocol !== 'https:') return null;
    return `${u.origin}/api/hitpay/${from === 'web' ? 'web-return' : 'return'}`;
  } catch (e) {
    return null;
  }
}

/** Where a buyer who paid from the website goes back to: WEBSITE_URL (set on Vercel) or the GitHub Pages site. */
export function websiteUrl() {
  const raw = (process.env.WEBSITE_URL || '').trim() || 'https://humphreydc.github.io/AniPrince/';
  try {
    const u = new URL(raw);
    if (u.protocol !== 'https:' && u.hostname !== 'localhost' && u.hostname !== '127.0.0.1') throw new Error('not https');
    u.hash = '';
    u.search = '';
    return u.toString();
  } catch (e) {
    return 'https://humphreydc.github.io/AniPrince/';
  }
}

/** The website page a returning web buyer lands on; the page checks the payment itself. */
export function webReturnLink(reference) {
  const ref = typeof reference === 'string' && /^(DON-)?[A-Za-z0-9]{1,128}$/.test(reference) ? reference : '';
  return `${websiteUrl()}#/payment-return${ref ? `?reference=${ref}` : ''}`;
}

/** The app link the return page opens: aniprince://payment-return?reference=... (Android intent form too). */
export function appLinks(reference) {
  const ref = typeof reference === 'string' && /^(DON-)?[A-Za-z0-9]{1,128}$/.test(reference) ? reference : '';
  const query = ref ? `?reference=${ref}` : '';
  return {
    app: `aniprince://payment-return${query}`,
    intent: `intent://payment-return${query}#Intent;scheme=aniprince;package=com.example.aniprince;end`,
  };
}
