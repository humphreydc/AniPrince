// Firebase Admin, signed in with the service account key stored in the Vercel environment
// variable FIREBASE_SERVICE_ACCOUNT (the downloaded JSON file's contents, or the same base64-encoded).
import { cert, getApps, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';

function serviceAccount() {
  const raw = (process.env.FIREBASE_SERVICE_ACCOUNT || '').trim();
  if (!raw) {
    throw new Error('FIREBASE_SERVICE_ACCOUNT is not set');
  }
  const json = raw.startsWith('{') ? raw : Buffer.from(raw, 'base64').toString('utf8');
  return JSON.parse(json);
}

const app = getApps()[0] || initializeApp({ credential: cert(serviceAccount()) });

export const db = getFirestore(app);
export const auth = getAuth(app);
export { FieldValue };
