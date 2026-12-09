import test from 'node:test';
import assert from 'node:assert/strict';
import { requireApp, HttpError } from '../lib/payments.js';

const req = (token) => new Request('https://x/api', { method: 'POST', headers: token ? { 'X-Firebase-AppCheck': token } : {} });
const ok = async () => ({});
const bad = async () => { throw new Error('invalid'); };

test('App Check off: missing or bad tokens still pass', async () => {
  delete process.env.APPCHECK_ENFORCE;
  assert.equal(await requireApp(req(''), ok), false);
  assert.equal(await requireApp(req('t'), bad), false);
  assert.equal(await requireApp(req('t'), ok), true);
});

test('App Check enforced: only a valid token passes', async () => {
  process.env.APPCHECK_ENFORCE = 'true';
  try {
    await assert.rejects(requireApp(req(''), ok), (e) => e instanceof HttpError && e.status === 401);
    await assert.rejects(requireApp(req('t'), bad), (e) => e instanceof HttpError && e.status === 401);
    assert.equal(await requireApp(req('t'), ok), true);
  } finally {
    delete process.env.APPCHECK_ENFORCE;
  }
});
