// Addresses the website needs besides Firebase. Each can be overridden at build time with a
// VITE_ variable (GitHub repository variables, see README.md); the defaults are the live ones.
const env = import.meta.env ?? {};   // empty under plain Node (unit tests)
const trim = (s) => String(s || '').replace(/\/+$/, '');

export const CONFIG = {
  /** The small payment and sign-in server (server/ on main, deployed on Vercel). */
  serverUrl: trim(env.VITE_SERVER_URL || 'https://aniprince-server.vercel.app'),
  /** Where "Download the app" goes: the APK on the repository's app release. */
  appDownloadUrl: env.VITE_APP_DOWNLOAD_URL
    || 'https://github.com/humphreydc/AniPrince/releases/download/app-latest/AniPrince.apk',
  /** The release page, for people who want to see the version and notes first. */
  appReleasePage: env.VITE_APP_RELEASE_PAGE || 'https://github.com/humphreydc/AniPrince/releases/tag/app-latest',
  /** The co-op staff website (admin). On GitHub Pages it sits under /admin/ of this site. */
  adminUrl: env.VITE_ADMIN_URL || 'admin/',
  /** Shown on the Contact part of the footer. */
  contactPhone: env.VITE_CONTACT_PHONE || '',
  contactEmail: env.VITE_CONTACT_EMAIL || '',
};

/** Orders can hold at most this many different products (firestore.rules budget). */
export const MAX_LINES_PER_ORDER = 8;
/** "Only N left" below this much stock, like the app. */
export const LOW_STOCK_HUNDREDTHS = 500;
export const DONATION_MIN = 2000;        // PHP 20, same as the server
export const DONATION_MAX = 5000000;     // PHP 50,000
export const DONATION_PRESETS = [2000, 5000, 10000, 25000, 50000, 100000];
