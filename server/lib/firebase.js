// Firebase Admin, signed in with the service account key stored in the Vercel environment
// variable FIREBASE_SERVICE_ACCOUNT (the downloaded JSON file's contents, or the same base64-encoded).
// Started on first use, so a missing or broken key comes back as a clear error, not a crash.
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getAppCheck } from 'firebase-admin/app-check';
import { getAuth } from 'firebase-admin/auth';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';

export class SetupError extends Error {}

function serviceAccount() {
  const raw = (process.env.FIREBASE_SERVICE_ACCOUNT || '').trim();
  if (!raw) {
    throw new SetupError('FIREBASE_SERVICE_ACCOUNT is not set on the server');
  }
  try {
    const json = raw.startsWith('{') ? raw : Buffer.from(raw, 'base64').toString('utf8');
    const account = JSON.parse(json);
    if (!account.private_key || !account.client_email) throw new Error('missing fields');
    return account;
  } catch (e) {
    throw new SetupError('FIREBASE_SERVICE_ACCOUNT is not the service account JSON file (paste the whole file)');
  }
}

let app;
function firebase() {
  if (!app) {
    app = getApps()[0] || initializeApp({ credential: cert(serviceAccount()) });
  }
  return app;
}

export const db = () => getFirestore(firebase());
export const auth = () => getAuth(firebase());
export const appCheck = () => getAppCheck(firebase());
export { FieldValue };
