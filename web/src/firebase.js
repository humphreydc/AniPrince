// Connects to the same Firebase project as the Android app.
//
// On Firebase Hosting the config comes from the reserved URL /__/firebase/init.json, so nothing has
// to be pasted. On GitHub Pages and for `npm run dev`, it comes from src/firebase-config.js.
// Set VITE_USE_EMULATOR=1 to use the local emulators instead (see web/README.md).
import { initializeApp, deleteApp } from 'firebase/app';
import {
  getAuth, connectAuthEmulator, createUserWithEmailAndPassword, signOut, sendEmailVerification,
  setPersistence, browserLocalPersistence, inMemoryPersistence,
} from 'firebase/auth';
import { initializeFirestore, connectFirestoreEmulator, persistentLocalCache, persistentMultipleTabManager } from 'firebase/firestore';
import localConfig from './firebase-config.js';

const useEmulator = import.meta.env.VITE_USE_EMULATOR === '1';

async function loadConfig() {
  if (useEmulator) return { apiKey: 'demo-key', authDomain: 'localhost', projectId: localConfig.projectId || 'aniprince', appId: 'demo' };
  if (localConfig.apiKey && localConfig.appId) return localConfig;
  try {
    const res = await fetch('/__/firebase/init.json', { cache: 'no-store' });
    if (res.ok) return await res.json();
  } catch {
    // Not on Firebase Hosting.
  }
  if (!localConfig.apiKey || !localConfig.appId) {
    throw new Error('Firebase is not configured. Set the FIREBASE_API_KEY and FIREBASE_APP_ID repository variables (GitHub Pages), deploy to Firebase Hosting, or fill in web/src/firebase-config.js.');
  }
  return localConfig;
}

export let app;
export let auth;
export let db;
let config;

export async function initFirebase() {
  config = await loadConfig();
  app = initializeApp(config);
  auth = getAuth(app);
  await setPersistence(auth, browserLocalPersistence);
  let cache;
  try {
    cache = persistentLocalCache({ tabManager: persistentMultipleTabManager() });
  } catch {
    cache = undefined;
  }
  db = initializeFirestore(app, cache && !useEmulator ? { localCache: cache } : {});
  if (useEmulator) {
    connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
    connectFirestoreEmulator(db, '127.0.0.1', 8080);
  }
  return { app, auth, db, projectId: config.projectId };
}

/**
 * Creates a Firebase Auth account for someone else (a farmer or a staff member) without signing the
 * current staff member out: it uses a second, throw-away Firebase app instance.
 * Returns the new account's uid.
 */
export async function createAuthAccount(email, password, { verify = true } = {}) {
  const second = initializeApp(config, `create-${Date.now()}`);
  try {
    const secondAuth = getAuth(second);
    await setPersistence(secondAuth, inMemoryPersistence);
    if (useEmulator) connectAuthEmulator(secondAuth, 'http://127.0.0.1:9099', { disableWarnings: true });
    const cred = await createUserWithEmailAndPassword(secondAuth, email, password);
    if (verify) {
      try {
        await sendEmailVerification(cred.user);
      } catch {
        // Not fatal: the person can still sign in with the temporary password.
      }
    }
    await signOut(secondAuth);
    return cred.user.uid;
  } finally {
    await deleteApp(second);
  }
}
