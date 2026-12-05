// The web app's Firebase config. Not needed on Firebase Hosting, which serves it at
// /__/firebase/init.json. Needed on GitHub Pages and for `npm run dev` on your computer.
//
// From Firebase console → Project settings → General → Your apps → (Web app) → Config.
// The GitHub repository variables FIREBASE_API_KEY and FIREBASE_APP_ID override them if set.
// These values are not secrets: access is controlled by firebase/firestore.rules.
const env = import.meta.env;

export default {
  apiKey: env.VITE_FIREBASE_API_KEY || 'AIzaSyBYUsfCKkq_ItwkxxNqhR7VkprKidn8J0I',
  authDomain: 'aniprince.firebaseapp.com',
  projectId: 'aniprince',
  storageBucket: 'aniprince.firebasestorage.app',
  messagingSenderId: '113191553425',
  appId: env.VITE_FIREBASE_APP_ID || '1:113191553425:web:ad426ff0138c9d5b87f230',
};
