# AniPrince HitPay server (Vercel)

Online payment for the app. When a buyer picks **Pay online** at checkout, the app asks this
server for a HitPay checkout page, the buyer pays there (GCash, QR Ph, card and more), and HitPay
tells this server, which marks the order **PAID** with a payment receipt (`PR-…`).

The HitPay API key, the webhook salt and the Firebase service account key live only in Vercel's
environment variables. Never put them in the app, in this repo, or in a chat.

| Endpoint | Who calls it | What it does |
| --- | --- | --- |
| `POST /api/hitpay/create` | the app (buyer's Firebase ID token) | makes or reuses the order's HitPay payment request, returns `{ url }` |
| `POST /api/hitpay/check` | the app, when the buyer returns | asks HitPay if it is paid and records it |
| `POST /api/hitpay/donate` | the app (customer's Firebase ID token) | starts (or resumes) a donation to the farmers, returns `{ url, donationId }` |
| `POST /api/hitpay/donation-check` | the app, when the donor returns | asks HitPay if the donation is paid and records it |
| `POST /api/hitpay/webhook` | HitPay | `payment_request.completed`, signature checked with the salt |
| `POST /api/auth/phone-login` | the app's login screen (no sign-in yet) | `{ phone, password }`: finds the account with that mobile number, checks the password with Firebase, returns `{ token }` (a Firebase custom token). Never returns the email. |
| `GET /api/prices/sync` | Vercel cron, every Monday 6 AM (PH) | copies the latest PSA market and farmgate prices into `marketPrices` (farmers see them under **Market prices**). Needs `Authorization: Bearer <CRON_SECRET>`. |

Donations are saved in `donations/{id}` (status `PENDING` then `PAID`, receipt `DR-YYYYMMDD-0001`) and
use the HitPay reference `DON-<id>`, so the same webhook handles both. Donors can give PHP 20 to PHP 50,000.
Deploy the updated `firebase/firestore.rules` so donors can see their own donations in the app.

## Set up (sandbox, one time)

1. **HitPay sandbox account.** Sign up at HitPay's sandbox dashboard (`https://dashboard.sandbox.hit-pay.com`).
   Copy the API key from **Settings > API Keys**.
2. **Firebase service account.** Firebase console > Project settings > **Service accounts** >
   **Generate new private key**. A JSON file downloads. Keep it private and do not commit it.
3. **Vercel project.** On vercel.com: **Add New > Project**, import `humphreydc/AniPrince`, pick
   branch `main`, set **Root Directory** to `server`, and add these **Environment Variables**:
   - `HITPAY_API_KEY`: the sandbox API key
   - `HITPAY_MODE`: `sandbox`
   - `FIREBASE_SERVICE_ACCOUNT`: the whole contents of the JSON file from step 2
   - `HITPAY_WEBHOOK_SALT`: leave for step 4

   Deploy, and note the address, e.g. `https://aniprince-server.vercel.app`.
4. **Webhook.** In the HitPay sandbox dashboard: **Developers > Webhook Endpoints > New Webhook**,
   URL `https://<your-vercel-address>/api/hitpay/webhook`, event `payment_request.completed`.
   Copy the endpoint's **salt** into Vercel as `HITPAY_WEBHOOK_SALT`, then **Redeploy** on Vercel.
5. **App.** If your Vercel address is not `https://aniprince-server.vercel.app`, change
   `hitpay_server_url` at the bottom of `app/src/main/res/values/strings.xml`, then rebuild the app.
6. **Rules.** Deploy the Firestore rules (they accept `HITPAY` and `CASH` orders):
   from the `website` branch, `firebase deploy --only firestore:rules`.

**App Check (optional, recommended).** The app sends a Firebase App Check token with every call.
The server checks it and logs bad ones; set `APPCHECK_ENFORCE` to `true` on Vercel (and redeploy) to
refuse any caller that is not the real app. Turn it on only after App Check is set up in the Firebase
console and the app build with App Check is installed (FIREBASE_SETUP.md, section 8).

**Mobile number login.** Anyone can log in with their mobile number (the `phone` saved on their
account) instead of their email, with the same password. No SMS, so no Blaze plan. It uses the
same `FIREBASE_SERVICE_ACCOUNT`, and checks passwords with the project's public API key. If the
app says "Mobile number login isn't set up yet", add `FIREBASE_WEB_API_KEY` on Vercel with the
**Web API key** from Firebase console > Project settings > General, then redeploy. Accounts that
share a number: the password decides which one opens. Accounts with only Google sign-in (no
password) can't use it.

**Check the setup:** open `https://<your-vercel-address>/api/hitpay/status` in a browser. It shows
which settings are present (never their values) and `"ready": true` when Firebase and HitPay both
accept them. After changing any environment variable on Vercel, **Redeploy**, or the old values stay.

Test by placing an order with **Pay online**, paying with HitPay's sandbox test methods, and coming
back to the app. The order shows **Paid** with a receipt. Even without the webhook, the app's
"check my payment" asks HitPay directly, so step 4 can come later.

## Market prices (free, from the PSA)

Farmers see public market prices in the app under **Market prices**. They come from the Philippine
Statistics Authority's OpenSTAT API (free, no key, CC BY 4.0): monthly average **retail** prices
(what buyers pay at public markets) and **farmgate** prices (what traders pay farmers), for cereals,
root crops, beans, condiments, vegetables and fruits.

1. On Vercel, add `CRON_SECRET`: any long random text (for example from a password generator).
2. Optional: add `PSA_LOCATION` with the place to show, such as `Central Luzon` or `Nueva Ecija`.
   Leave it out for the whole Philippines.
3. **Redeploy.** `vercel.json` schedules `/api/prices/sync` every Monday at 6 AM Philippine time.
4. To fill the prices now, open Vercel > the project > **Settings > Cron Jobs** and press **Run**.
   The answer lists how many prices were saved and any PSA table that failed.

The sync only writes prices that changed, and keeps a table's old prices if the PSA is down.
Prices staff type into `marketPrices` by hand (no `kind` field) are never touched.

## Going live later

Use a live HitPay account's API key and webhook salt, set `HITPAY_MODE` to `live`, and redeploy.

## Tests

```
cd server && npm install && npm test
```
