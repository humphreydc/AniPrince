# AniPrince association website

Staff and admin tools for the AniPrince co-op market. It runs on the **same Firebase project as
the Android app** (`aniprince`) and talks to Cloud Firestore directly, so it works on the free
Spark plan with no Cloud Functions and no Storage. `firebase/firestore.rules` checks every write
from the website and the app alike.

| Page | What staff do there |
|---|---|
| Dashboard | Today's work: orders to accept, GCash to verify, pickups, refunds, near sell-by, low stock, payouts due |
| Orders, order detail | Accept, reject, ready for pickup, out for delivery, delivered/collected, cancel; notes; print receipts |
| Payments | Verify GCash references, record cash, record refunds |
| Intake | Record goods a farmer brings in, with the agreed price (creates or restocks a listing) |
| Products | Edit listings, photos, price changes (with the farmer's agreement), stock adjustments |
| Unsold goods | Near and past sell-by stock: return to farmer, mark spoiled |
| Payouts | Weekly payouts per farmer (Monday–Sunday, Philippine time), slips PS-YYYYMMDD-0001 |
| Farmers, Customers | Create farmer accounts, edit, deactivate; customer history |
| Reports | Sales, products, farmers, orders, payments, payouts, stock, market prices; CSV and PDF |
| Settings (admin) | Association share %, delivery on/off and fee, pickup address and hours, GCash name, number and QR, limits |
| Staff (admin) | Staff and admin accounts, roles, audit log |

## 1. Put it online (Firebase Hosting)

You need Node.js 20 or newer and the Firebase CLI (`npm install -g firebase-tools`).

1. **Firebase console → Project settings → General → Your apps → Add app → Web (`</>`)**.
   Any nickname, e.g. "AniPrince website". You don't need to copy the config: on Firebase Hosting
   the site reads it from `/__/firebase/init.json` automatically.
2. **Authentication → Sign-in method → Email/Password** must be on (it already is for the app).
3. From the repository root:
   ```bash
   firebase login
   firebase use aniprince
   firebase deploy --only hosting,firestore:rules
   ```
   `hosting` builds the site first (`npm ci` and `npm run build` in `web/`) and uploads `web/dist`.
   The site is then at **https://aniprince.web.app**.
4. Create the first admin (below), sign in, open **Settings** and press **Save settings**.
   Buyers cannot check out until the settings are saved once.

Only deploy these rules together with the matching Android app (main branch). The rules expect
the new order fields, `farmerSales` and `stockMovements`, so an older app build cannot check out
under them.

## 1b. Or put it on GitHub Pages

The workflow `.github/workflows/website-pages.yml` builds `web/` on every push to the `website`
branch and publishes it to the `gh-pages` branch. The site is then at
**https://humphreydc.github.io/AniPrince/**. One-time setup:

1. **Firebase console → Project settings → General → Your apps → Add app → Web (`</>`)** (skip if
   you already did it for Firebase Hosting). Copy `apiKey` and `appId` from its config.
2. **GitHub → repository Settings → Secrets and variables → Actions → Variables → New repository
   variable**: `FIREBASE_API_KEY` and `FIREBASE_APP_ID` with those values. They are not secrets.
3. **GitHub → Actions → Website to GitHub Pages → Run workflow** (branch `website`).
4. **GitHub → Settings → Pages → Source: Deploy from a branch → `gh-pages`, `/ (root)` → Save.**
5. **Firebase console → Authentication → Settings → Authorized domains → Add domain →
   `humphreydc.github.io`**, so sign-in works there.
6. The rules are not deployed by GitHub. Deploy them once with the Firebase CLI from this branch:
   `firebase deploy --only firestore:rules`.

## 2. Create the first admin (one time)

The website refuses accounts that are not staff, so the first admin is made by hand:

1. **Authentication → Users → Add user**: your email and a password (8+ characters).
   Copy the **User UID**. (If you sign in to the website first, it also shows your UID.)
2. **Firestore → Start collection `users` → Add document**. Document ID: that exact UID.
   Fields:

   | Field | Type | Value |
   |---|---|---|
   | `role` | string | `ADMIN` |
   | `fullName` | string | your name |
   | `email` | string | the same email |
   | `active` | boolean | `true` |
   | `createdAt` | timestamp | now |
   | `updatedAt` | timestamp | now |

3. Sign in to the website. From now on, create staff, admins and farmers in the website
   (**Staff** and **Farmers** pages). New accounts get a temporary password and must pick their
   own at first sign-in.

## 3. Run it on your computer

```bash
cd web
npm install
npm run dev          # http://localhost:5173
```

For `npm run dev` against the real project, paste the web app's `apiKey` and `appId` into
`src/firebase-config.js` (Project settings → Your apps → Web app → Config). These values are not
secrets.

To try it without touching real data, use the emulators:

```bash
firebase emulators:start --only auth,firestore --project aniprince   # from the repo root
cd web && VITE_USE_EMULATOR=1 npm run dev
```

Then create the first admin in the Emulator UI (http://localhost:4000) the same way as above.

Tests: `npm test` in `web/` (money, dates, payouts, CSV) and `npm test` in
`firebase/rules-tests/` (41 rules tests that run the website's own write code against the rules).

## 4. Things to know

- **At most 8 different products per order, and 60 sold lines per payout.** Firestore rules can
  only evaluate 1000 expressions per write, and every line is checked. The app splits nothing:
  it stops a cart at 8 products. The website splits a bigger payout into several slips.
- **Overdue orders** (not accepted within the pending time limit in Settings) are cancelled
  when any staff member has the website open; it checks on load and every 5 minutes.
- **Receipt numbers** come from Firestore counters, one per day: `OR-YYYYMMDD-0001` (order),
  `PR-…` (payment), `RF-…` (refund), `PS-…` (payout slip). They never repeat or skip.
- **Photos** are stored in Firestore (`productPhotos/{productId}`, compressed in the browser) with a
  small thumbnail on the product, because the Spark plan has no Storage bucket.
- **Field names follow the app**: quantities are hundredths of a unit (`availableHundredths`,
  `reservedHundredths`, `quantityHundredths`; listings sell whole units, so always multiples of
  100) and money is centavos. The spec's `availableQty` is `availableHundredths / 100`.
- **Every action is logged** in `auditLogs` with who did it and when (Staff page → Audit log).
- Composite indexes are not needed: every query uses one equality filter or one sort.
