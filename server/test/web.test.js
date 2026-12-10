// The customer website: CORS on the JSON answers and the return trip from HitPay to the website.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { returnUrl, webReturnLink, websiteUrl } from '../lib/hitpay.js';
import { json, preflight } from '../lib/payments.js';

test('the app and the website get their own HitPay return page', () => {
  assert.equal(returnUrl('https://srv.example/api/hitpay/create'), 'https://srv.example/api/hitpay/return');
  assert.equal(returnUrl('https://srv.example/api/hitpay/create', 'web'), 'https://srv.example/api/hitpay/web-return');
  assert.equal(returnUrl('https://srv.example/api/hitpay/create', 'anything'), 'https://srv.example/api/hitpay/return');
  assert.equal(returnUrl('http://localhost:3000/api/hitpay/create', 'web'), null);
});

test('web buyers go back to the website payment page, never to a caller-chosen address', () => {
  delete process.env.WEBSITE_URL;
  assert.equal(websiteUrl(), 'https://humphreydc.github.io/AniPrince/');
  assert.equal(webReturnLink('abc123'), 'https://humphreydc.github.io/AniPrince/#/payment-return?reference=abc123');
  assert.equal(webReturnLink('DON-xyz9'), 'https://humphreydc.github.io/AniPrince/#/payment-return?reference=DON-xyz9');
  assert.equal(webReturnLink('"><script>'), 'https://humphreydc.github.io/AniPrince/#/payment-return');
  process.env.WEBSITE_URL = 'https://shop.example.ph/?x=1#y';
  assert.equal(websiteUrl(), 'https://shop.example.ph/');
  process.env.WEBSITE_URL = 'javascript:alert(1)';
  assert.equal(websiteUrl(), 'https://humphreydc.github.io/AniPrince/');
  delete process.env.WEBSITE_URL;
});

test('answers carry CORS headers so the website can read them', async () => {
  const r = json(400, { error: 'x' });
  assert.equal(r.status, 400);
  assert.equal(r.headers.get('access-control-allow-origin'), '*');
  assert.deepEqual(await r.json(), { error: 'x' });
  const p = preflight();
  assert.equal(p.status, 204);
  assert.match(p.headers.get('access-control-allow-headers'), /Authorization/);
  assert.match(p.headers.get('access-control-allow-methods'), /POST/);
});
