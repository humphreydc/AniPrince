// Connects to the same Firebase project as the Android app and the staff website.
//
// The shop uses its own named Firebase app ("shop"), so a customer's sign-in here and a staff
// member's sign-in on the admin website (same domain, different page) never replace each other.
// Set VITE_USE_EMULATOR=1 to use the local emulators (see README.md).
import { initializeApp } from 'firebase/app';
import { getAuth, connectAuthEmulator, setPersistence, browserLocalPersistence } from 'firebase/auth';
import { initializeFirestore, connectFirestoreEmulator, persistentLocalCache, persistentMultipleTabManager } from 'firebase/firestore';

const env = import.meta.env;
export const useEmulator = env.VITE_USE_EMULATOR === '1';

// The web app's config (not secret: access is controlled by firebase/firestore.rules). The
// repository variables FIREBASE_API_KEY and FIREBASE_APP_ID override it, like on the staff website.
const config = {
  apiKey: env.VITE_FIREBASE_API_KEY || 'AIzaSyBYUsfCKkq_ItwkxxNqhR7VkprKidn8J0I',
  authDomain: 'aniprince.firebaseapp.com',
  projectId: 'aniprince',
  storageBucket: 'aniprince.firebasestorage.app',
  messagingSenderId: '113191553425',
  appId: env.VITE_FIREBASE_APP_ID || '1:113191553425:web:ad426ff0138c9d5b87f230',
};

export let app;
export let auth;
export let db;

export async function initFirebase() {
  const cfg = useEmulator ? { apiKey: 'demo-key', authDomain: 'localhost', projectId: env.VITE_PROJECT_ID || 'aniprince', appId: 'demo' } : config;
  app = initializeApp(cfg, 'shop');
  auth = getAuth(app);
  await setPersistence(auth, browserLocalPersistence);
  let cache;
  try {
    cache = useEmulator ? undefined : persistentLocalCache({ tabManager: persistentMultipleTabManager() });
  } catch {
    cache = undefined;   // private windows and old browsers: memory cache only
  }
  db = initializeFirestore(app, cache ? { localCache: cache } : {});
  if (useEmulator) {
    connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
    connectFirestoreEmulator(db, '127.0.0.1', 8080);
  }
  return { app, auth, db };
}
