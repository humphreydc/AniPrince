// Sign in with a mobile number and password, for everyone (customers, farmers, couriers, staff).
//
// Firebase only signs in by email + password (or SMS codes, which need the paid Blaze plan). Every
// account already has its mobile number in users/{uid}.phone, so the server finds the account by that
// number, checks the password against the account's email with Firebase Auth, and hands the app a
// Firebase custom token for that account. The email is never sent back, so a number alone tells a
// stranger nothing.
import { HttpError } from './payments.js';
import { SetupError } from './firebase.js';

// The project's public Firebase API key (also in app/google-services.json). Override with
// FIREBASE_WEB_API_KEY if Google refuses this one from a server.
const DEFAULT_API_KEY = 'AIzaSyB5kXxJ37L5vNHzYgeYoaf8NSyc_ZbLIuk';

export const WRONG = 'Wrong mobile number or password.';

/**
 * "0917 123 4567", "+63 917-123-4567", "639171234567" or "9171234567" -> the two ways the app and the
 * website store it: ["09171234567", "+639171234567"]. Null when it is not a PH mobile number.
 */
export function phoneVariants(raw) {
  const s = String(raw ?? '').replace(/[\s\-().]/g, '');
  const m = s.match(/^(?:\+?63|0)?(9\d{9})$/);
  if (!m) return null;
  return [`0${m[1]}`, `+63${m[1]}`];
}

/** Firebase Auth's own password check (the REST sign-in), returning the account's uid or an error code. */
export async function checkPassword(email, password, fetchImpl = fetch) {
  const key = (process.env.FIREBASE_WEB_API_KEY || '').trim() || DEFAULT_API_KEY;
  const res = await fetchImpl(`https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${encodeURIComponent(key)}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password, returnSecureToken: false }),
  });
  const data = await res.json().catch(() => ({}));
  if (res.ok) return { uid: data.localId };
  const code = String((data.error && data.error.message) || `HTTP ${res.status}`).split(' ')[0].split(':')[0];
  return { error: code };
}

/**
 * Finds the account for the number and checks the password. Returns { token } (a Firebase custom
 * token) or throws HttpError. deps: { findUsers(variants) -> [{ uid, active }], emailOf(uid),
 * checkPassword(email, password), createToken(uid) }.
 */
export async function phoneLogin(body, deps) {
  const variants = phoneVariants(body && body.phone);
  const password = body && typeof body.password === 'string' ? body.password : '';
  if (!variants) throw new HttpError(400, 'Enter a mobile number like 09171234567.');
  if (!password || password.length > 200) throw new HttpError(400, 'Enter your password.');

  const users = await deps.findUsers(variants);
  let disabled = false;
  for (const u of users) {
    const email = await deps.emailOf(u.uid);
    if (!email) continue;   // e.g. an account with no email: can't have a password
    const r = await deps.checkPassword(email, password);
    if (r.uid && r.uid === u.uid) {
      if (u.active === false) {
        disabled = true;
        continue;
      }
      return { token: await deps.createToken(u.uid) };
    }
    if (r.error === 'TOO_MANY_ATTEMPTS_TRY_LATER') {
      throw new HttpError(429, 'Too many tries. Wait a few minutes, then try again.');
    }
    if (r.error === 'USER_DISABLED') {
      disabled = true;
    }
    if (['API_KEY_INVALID', 'API_KEY_HTTP_REFERRER_BLOCKED', 'API_KEY_ANDROID_APP_BLOCKED', 'PERMISSION_DENIED',
      'CONFIGURATION_NOT_FOUND', 'OPERATION_NOT_ALLOWED'].includes(r.error)
      || /^API_KEY|^HTTP 403/.test(r.error || '')) {
      throw new SetupError(`Firebase refused the password check (${r.error}). Set FIREBASE_WEB_API_KEY to the Web API key from Firebase console > Project settings > General`);
    }
  }
  if (disabled) throw new HttpError(403, 'This account is turned off. Contact the association.');
  throw new HttpError(401, WRONG);
}
