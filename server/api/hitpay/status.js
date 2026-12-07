// GET /api/hitpay/status  Open it in a browser to check the setup. Shows which settings are present
// (never their values) and whether Firebase and HitPay accept them.
import { db } from '../../lib/firebase.js';
import * as hitpay from '../../lib/hitpay.js';
import { mode } from '../../lib/payments.js';

export async function GET() {
  const has = (k) => Boolean((process.env[k] || '').trim());
  const out = {
    mode: mode(),
    HITPAY_API_KEY: has('HITPAY_API_KEY') ? 'set' : 'MISSING',
    HITPAY_WEBHOOK_SALT: has('HITPAY_WEBHOOK_SALT') ? 'set' : 'missing (only the webhook needs it)',
    FIREBASE_SERVICE_ACCOUNT: has('FIREBASE_SERVICE_ACCOUNT') ? 'set' : 'MISSING',
  };
  try {
    await db().collection('settings').doc('main').get();
    out.firebase = 'ok';
  } catch (e) {
    out.firebase = `error: ${e.message}`;
  }
  try {
    const res = await fetch(`${hitpay.baseUrl(mode())}/payment-requests?per_page=1`, {
      headers: { 'X-BUSINESS-API-KEY': process.env.HITPAY_API_KEY || '', 'X-Requested-With': 'XMLHttpRequest' },
    });
    out.hitpay = res.status === 401 || res.status === 403 ? `HTTP ${res.status}: key refused (wrong key, or HITPAY_MODE does not match it)` : 'ok';
  } catch (e) {
    out.hitpay = `error: ${e.message}`;
  }
  out.ready = out.firebase === 'ok' && out.hitpay === 'ok';
  return Response.json(out);
}
