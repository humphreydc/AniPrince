import test from 'node:test';
import assert from 'node:assert/strict';
import { phoneLogin, phoneVariants, WRONG } from '../lib/phone-login.js';
import { HttpError } from '../lib/payments.js';

test('mobile numbers in any common form match both stored forms', () => {
  const both = ['09171234567', '+639171234567'];
  for (const s of ['09171234567', '0917 123 4567', '0917-123-4567', '+639171234567', '+63 917 123 4567', '639171234567', '9171234567']) {
    assert.deepEqual(phoneVariants(s), both, s);
  }
  for (const s of ['', null, 'ana@example.com', '0817123456', '0917123456', '091712345678', '+15551234567']) {
    assert.equal(phoneVariants(s), null, String(s));
  }
});

const accounts = {
  u1: { email: 'ana@example.com', password: 'secret123', active: true },
  u2: { email: 'ben@example.com', password: 'other456' },
  u3: { email: 'off@example.com', password: 'secret123', active: false },
};
const deps = (users) => ({
  findUsers: async () => users.map((uid) => ({ uid, active: accounts[uid].active })),
  emailOf: async (uid) => accounts[uid].email,
  checkPassword: async (email, password) => {
    const uid = Object.keys(accounts).find((k) => accounts[k].email === email);
    return accounts[uid].password === password ? { uid } : { error: 'INVALID_LOGIN_CREDENTIALS' };
  },
  createToken: async (uid) => `token-${uid}`,
});
const fails = (status, message) => (e) => e instanceof HttpError && e.status === status && (!message || e.message === message);

test('right number and password gives a token for that account', async () => {
  assert.deepEqual(await phoneLogin({ phone: '0917 123 4567', password: 'secret123' }, deps(['u1'])), { token: 'token-u1' });
});

test('two accounts on one number: the password picks the account', async () => {
  assert.deepEqual(await phoneLogin({ phone: '09171234567', password: 'other456' }, deps(['u1', 'u2'])), { token: 'token-u2' });
});

test('wrong password or unknown number gives the same answer', async () => {
  await assert.rejects(phoneLogin({ phone: '09171234567', password: 'nope' }, deps(['u1'])), fails(401, WRONG));
  await assert.rejects(phoneLogin({ phone: '09171234567', password: 'secret123' }, deps([])), fails(401, WRONG));
});

test('turned-off account is refused', async () => {
  await assert.rejects(phoneLogin({ phone: '09171234567', password: 'secret123' }, deps(['u3'])), fails(403));
});

test('bad input is refused before any lookup', async () => {
  await assert.rejects(phoneLogin({ phone: 'abc', password: 'x' }, deps(['u1'])), fails(400));
  await assert.rejects(phoneLogin({ phone: '09171234567' }, deps(['u1'])), fails(400));
  await assert.rejects(phoneLogin(null, deps(['u1'])), fails(400));
});
