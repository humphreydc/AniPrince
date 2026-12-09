// GET /api/hitpay/status  Open it in a browser to check the setup. Shows which settings are present
// (never their values) and whether Firebase and HitPay accept them. It loads everything inside the
// handler, so even a broken install or setting shows up here as text instead of a crash page.
export async function GET() {
  const has = (k) => Boolean((process.env[k] || '').trim());
  const out = {
    node: process.version,
    mode: (process.env.HITPAY_MODE || 'sandbox').trim().toLowerCase(),
    HITPAY_API_KEY: has('HITPAY_API_KEY') ? 'set' : 'MISSING',
    HITPAY_WEBHOOK_SALT: has('HITPAY_WEBHOOK_SALT') ? 'set' : 'missing (only the webhook needs it)',
    FIREBASE_SERVICE_ACCOUNT: has('FIREBASE_SERVICE_ACCOUNT') ? 'set' : 'MISSING',
    APPCHECK_ENFORCE: (process.env.APPCHECK_ENFORCE || '').trim().toLowerCase() === 'true'
      ? 'on (only the real app may call)' : 'off (App Check tokens checked but not required)',
  };
  try {
    const { db } = await import('../../lib/firebase.js');
    await db().collection('settings').doc('main').get();
    out.firebase = 'ok';
  } catch (e) {
    out.firebase = `error: ${e && e.message ? e.message : String(e)}`;
  }
  try {
    const hitpay = await import('../../lib/hitpay.js');
    const res = await fetch(`${hitpay.baseUrl(out.mode)}/payment-requests?per_page=1`, {
      headers: { 'X-BUSINESS-API-KEY': process.env.HITPAY_API_KEY || '', 'X-Requested-With': 'XMLHttpRequest' },
    });
    out.hitpay = res.status === 401 || res.status === 403
      ? `HTTP ${res.status}: key refused (wrong key, or HITPAY_MODE does not match it)` : 'ok';
  } catch (e) {
    out.hitpay = `error: ${e && e.message ? e.message : String(e)}`;
  }
  out.ready = out.firebase === 'ok' && out.hitpay === 'ok';
  return new Response(JSON.stringify(out, null, 2), { headers: { 'content-type': 'application/json' } });
}
