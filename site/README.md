# AniPrince customer website

The public website for AniPrince: a landing page that explains the co-op and how it helps farmers,
the shop (browse, cart, checkout, orders, cancel, reviews), account, notices, donations, a
community board, and a page to download the Android app. It uses the same Firebase project, the
same Firestore data and rules as the app, so an account, cart or order is the same in both.

- Vite + plain JavaScript, Firebase JS SDK 12. Hash routes (`#/shop`, `#/orders/…`), so any static
  host works.
- English and Tagalog: every shown string is in `src/strings/en.js` and `src/strings/tl.js`
  (`npm test` checks they match).
- Same look as the app: Figtree + Fraunces, the app's colours and vector icons, flat white cards.
- Staff work stays on the association website (`web/` on the `website` branch, published at
  `admin/`). The footer and the staff account menu link there as "Admin".

## Run it locally

```
cd site
npm ci
npm run dev          # http://localhost:5174, against the live Firebase project
npm test             # strings and money/date helpers
npm run build        # dist/
```

Against the emulators instead (from the repo root, `firebase emulators:start --only auth,firestore
--project demo-aniprince`):

```
VITE_USE_EMULATOR=1 VITE_PROJECT_ID=demo-aniprince npm run dev
```

## Publish on GitHub Pages

`.github/workflows/customer-site-pages.yml` builds `site/` on every push to the `customer-website`
branch and publishes it to the root of the `gh-pages` branch, keeping the staff website in
`admin/`:

- Customer website: https://humphreydc.github.io/AniPrince/
- Staff website: https://humphreydc.github.io/AniPrince/admin/

One-time setup:

1. GitHub → Settings → Pages → Source: Deploy from a branch → `gh-pages`, `/ (root)`.
2. Firebase console → Authentication → Settings → Authorized domains: `humphreydc.github.io`
   (already needed by the staff website). For "Continue with Google", the Google provider must be on.
3. Deploy the Firestore rules (they add the community board): from this branch or `website`,
   `firebase deploy --only firestore:rules`. The rules file is identical on `main`, `website` and
   `customer-website`.
4. Payment server (Vercel, `server/` on `main`): redeploy it so the website can call it (CORS) and
   come back after paying. Optional env var `WEBSITE_URL` if the site moves
   (default `https://humphreydc.github.io/AniPrince/`).

Optional repository variables (Settings → Secrets and variables → Actions → Variables):
`SERVER_URL`, `CONTACT_PHONE`, `CONTACT_EMAIL`, `FIREBASE_API_KEY`, `FIREBASE_APP_ID`.

## The app download

The "Download for Android" button points to
`https://github.com/humphreydc/AniPrince/releases/download/app-latest/AniPrince.apk`. The
`Android APK` workflow on `main` (`.github/workflows/android-apk.yml`) builds the app on every
push that changes it and updates that release. Run it once by hand (Actions → Android APK → Run
workflow) to create the first release.

## Community board

`communityPosts/{id}` with `likes/{uid}` and `comments/{id}`, plus `communityReports/{id}`.
Anyone can read; customers, farmers and staff can post (co-op news is staff only), like, comment
and report. Like and comment counts move by exactly one in the same write as the like or comment,
so they can't be faked. Staff remove posts and comments and close reports on the staff website
(Community page). Writes are in `src/api/community-core.js`, identical to
`firebase/rules-tests/community.js` and `web/src/api/community-core.js`.
