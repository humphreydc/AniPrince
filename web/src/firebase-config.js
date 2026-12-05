// The web app's Firebase config. Not needed on Firebase Hosting, which serves it at
// /__/firebase/init.json. Needed on GitHub Pages and for `npm run dev` on your computer.
//
// Firebase console → Project settings → General → Your apps → (Web app) → SDK setup and
// configuration → Config. Copy apiKey and appId here, or set them as the GitHub repository
// variables FIREBASE_API_KEY and FIREBASE_APP_ID, which the GitHub Pages build passes in.
// These values are not secrets: access is controlled by firebase/firestore.rules.
const env = import.meta.env;

export default {
  apiKey: env.VITE_FIREBASE_API_KEY || '',
  authDomain: 'aniprince.firebaseapp.com',
  projectId: 'aniprince',
  storageBucket: 'aniprince.firebasestorage.app',
  messagingSenderId: '113191553425',
  appId: env.VITE_FIREBASE_APP_ID || '',
};
