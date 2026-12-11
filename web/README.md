# AniPrince staff website

Staff and admin tools for the AniPrince co-op market. It runs on the **same Firebase project as
the Android app** (`aniprince`) and talks to Cloud Firestore directly, so it works on the free
Spark plan with no Cloud Functions and no Storage. `firebase/firestore.rules` checks every write
from the website and the app alike.

| Page | What staff do there |
|---|---|
Pages are grouped like a standard commerce admin panel. Words follow
[docs/TERMINOLOGY.md](../docs/TERMINOLOGY.md).

| Group | Page | What staff do there |
|---|---|---|
| Overview | Dashboard | Today's work: orders to confirm, pickups, refunds, near sell-by, low stock, payouts due |
| Sales | Orders, order detail | Confirm, decline, ready for pickup, out for delivery, delivered/picked up, cancel; assign a courier; confirm cash remittance; print receipts |
| Sales | Payments & refunds | Online (HitPay) orders waiting for payment, record cash, record refunds |
| Inventory | Receiving | Record goods a farmer delivers, with the agreed price (creates or restocks a product) |
| Inventory | Products | Edit products, photos, price changes (with the farmer's agreement), stock adjustments |
| Inventory | Expiring stock | Near and past sell-by stock: markdown, return to farmer, mark spoiled |
| Finance | Payouts | Weekly payouts per farmer (Monday–Sunday, Philippine time), payout statements PS-YYYYMMDD-0001 |
| Finance | Donations | Donations to the farmer support fund |
| People | Farmers, Customers, Couriers | Create and edit farmer and courier accounts, deactivate; customer history |
| Engagement | Reviews, Community | Remove reviews or posts that break the rules; post co-op news |
| Analytics | Reports | Sales, products, farmers, orders, payments, payouts, stock, market prices; CSV and PDF |
| Administration (admin) | Settings | Co-op commission %, delivery on/off and fee, pickup address and hours, limits |
| Administration (admin) | Staff accounts | Staff and admin accounts, roles, audit log |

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
   Customers cannot check out until the settings are saved once.

Only deploy these rules together with the matching Android app (main branch). The rules expect
the new order fields, `farmerSales` and `stockMovements`, so an older app build cannot check out
under them.

## 1b. Or put it on GitHub Pages

The workflow `.github/workflows/website-pages.yml` builds `web/` on every push to the `website`
branch and publishes it to the `admin/` folder of the `gh-pages` branch. The staff site is then at
**https://humphreydc.github.io/AniPrince/admin/**. The customer website (`customer-website` branch,
`site/`) is published to the rest of `gh-pages`, at https://humphreydc.github.io/AniPrince/, and its
footer links here as "Admin". One-time setup:

1. **GitHub → Settings → Pages → Source: Deploy from a branch → `gh-pages`, `/ (root)` → Save.**
2. **Firebase console → Authentication → Settings → Authorized domains → Add domain →
   `humphreydc.github.io`**, so sign-in works there.
3. The rules are not deployed by GitHub. Deploy them once with the Firebase CLI from this branch:
   `firebase deploy --only firestore:rules`.

The Firebase web app config (`apiKey`, `appId`) is in `web/src/firebase-config.js`. The repository
variables `FIREBASE_API_KEY` and `FIREBASE_APP_ID` override it if set. To republish by hand:
**Actions → Website to GitHub Pages → Run workflow**.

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

`npm run dev` uses the real project with the config in `src/firebase-config.js`.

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
  it stops a cart at 8 products. The website splits a bigger payout into several payout statements.
- **Overdue orders** (not confirmed within the pending time limit in Settings) are cancelled
  when any staff member has the website open; it checks on load and every 5 minutes.
- **Receipt numbers** come from Firestore counters, one per day: `OR-YYYYMMDD-0001` (order),
  `PR-…` (payment), `RF-…` (refund), `PS-…` (payout statement). They never repeat or skip.
- **Photos** are stored in Firestore (`productPhotos/{productId}`, compressed in the browser) with a
  small thumbnail on the product, because the Spark plan has no Storage bucket.
- **Field names follow the app**: quantities are hundredths of a unit (`availableHundredths`,
  `reservedHundredths`, `quantityHundredths`; products sell whole units, so always multiples of
  100) and money is centavos. The spec's `availableQty` is `availableHundredths / 100`.
- **Every action is logged** in `auditLogs` with who did it and when (Staff page → Audit log).
- Composite indexes are not needed: every query uses one equality filter or one sort.
