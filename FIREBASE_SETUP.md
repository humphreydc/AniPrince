# AniPrince + Firebase

AniPrince is a centralized co-op market. Farmers deliver their goods to the co-op, staff receive
them at the agreed price, customers order in the Android app, and staff release the goods and pay
the farmers every week.

- **Customers** use the Android app: browse, cart, checkout, pay online through HitPay (GCash, QR Ph, card) or cash,
  track the order, see receipts, cancel while it is pending or accepted.
- **Farmers** use the Android app read-only: products, sales, returns & spoilage, payouts with payout statements,
  market prices, notifications. They never see customers' details.
- **Staff** use the staff website for everything else. In the app, a staff account opens
  a single **Pickup** screen: orders ready for pickup, search, **Cash received** and **Collected**.
- **Admins** are staff who can also change Settings and manage staff accounts on the website.

The website lives on the `website` branch (folder `web/`); its README covers putting it online and
creating the first admin. The app and the website share one Firebase project and one
`firebase/firestore.rules`, which checks every write from both. There is no server, so it runs on
the free Spark plan.

Words used in the app and websites: see [docs/TERMINOLOGY.md](docs/TERMINOLOGY.md).

## 1. Connect the project (one time)

1. In the [Firebase console](https://console.firebase.google.com), create a project and add an
   Android app with package name `com.example.aniprince`.
2. Download `google-services.json` and put it in `app/`.
3. Turn on **Authentication → Sign-in method → Email/Password**.
4. Create a **Firestore** database (choose a Southeast Asia location).
5. Put the website online and deploy the rules together, from the `website` branch:
   ```bash
   npm install -g firebase-tools
   firebase login
   firebase use aniprince
   git checkout website
   firebase deploy --only hosting,firestore:rules
   ```
   Deploy these rules only once this app version is installed: older app builds cannot check out
   under them (they expect `farmerSales`, `stockMovements`, `settings/main` and the new order
   fields).
6. Create the first admin and save **Settings** once on the website (see `web/README.md` on the
   `website` branch). **Customers cannot check out until Settings are saved**, because checkout reads
   the delivery fee, the co-op commission and the pickup address from `settings/main`.
7. Sync Gradle in Android Studio and run the app.
8. Optional, but needed for **Continue with Google** and nice for **Forgot password**: see below.

### Firebase web app (the staff website)

The website uses this registered web app. The same values are in `web/src/firebase-config.js` on
the `website` branch. They are not secrets: `firebase/firestore.rules` controls access.

```js
apiKey: "AIzaSyBYUsfCKkq_ItwkxxNqhR7VkprKidn8J0I",
authDomain: "aniprince.firebaseapp.com",
projectId: "aniprince",
storageBucket: "aniprince.firebasestorage.app",
messagingSenderId: "113191553425",
appId: "1:113191553425:web:ad426ff0138c9d5b87f230"
```

The website is published at https://humphreydc.github.io/AniPrince/ (GitHub Pages, from the
`website` branch) and can also go on Firebase Hosting (https://aniprince.web.app). For GitHub
Pages, add `humphreydc.github.io` under **Authentication → Settings → Authorized domains**.

### Google sign-in and password reset

**Continue with Google** (login and register screens). Until these steps are done the button
shows "Google sign-in isn't set up for this app yet" and everything else works as before.

1. **Authentication → Sign-in method → Add new provider → Google → Enable.** Pick a project
   support email and save.
2. Get your debug SHA-1. In Android Studio's terminal: `./gradlew signingReport` (look for
   `Variant: debug`, line `SHA1`). On Windows you can also run
   `keytool -list -v -alias androiddebugkey -keystore %USERPROFILE%\.android\debug.keystore -storepass android`.
   Do the same for your release keystore when you publish (and, on Google Play, add the
   **App signing key** SHA-1 from Play Console too).
3. **Project settings → Your apps → the Android app → Add fingerprint**, paste the SHA-1.
4. Download the new **google-services.json** from the same page and replace `app/google-services.json`.
   It now has an `oauth_client` entry; the build turns that into `default_web_client_id`, which
   the app uses. Rebuild.
5. Test on a phone or emulator **with Google Play** and a Google account added.

What happens on sign-in:
- A new Google account goes to "Finish setting up" (name prefilled, add mobile number) and becomes
  a **customer**. firestore.rules refuse any other role from the app.
- Anyone who already has an account with that email (including a farmer or staff member the
  co-op created) lands on that same account and keeps its role.
- Gmail addresses: Google sign-in takes over an account whose email is **not verified**, and the
  old password stops working (Forgot password sets a new one). To avoid that for farmers, mark their
  email as verified when you create them (Admin SDK `emailVerified: true`), or just tell farmers to
  pick one way to log in.
- Other addresses that already have a password: the app asks the person to log in with the password
  once, then links Google to the account so both work afterwards.

**Forgot password** (login screen). Uses Email/Password, which is already on, so it works now.
The app sends Firebase's reset email; the link opens a Firebase page where the person picks a new
password, then they log in in the app. The message never says whether an email has an account.

- To change the email's wording, sender name or reply-to: **Authentication → Templates → Password
  reset** (edit the subject and message, e.g. sign it "AniPrince Co-op").
- The email is sent in the phone's language when Firebase has a translation for it.
- If emails go to spam, set up a custom domain under **Templates → Customize domain**.

## 2. Test

- App rules (checkout planning, receipts, payout weeks, pricing, transitions, sales report):
  `./gradlew test`. No Firebase needed.
- Firestore rules: on the `website` branch, `cd firebase/rules-tests && npm install && npm test`
  (needs Node.js and Java). The tests run the website's own write code and a copy of the app's
  buyer writes (`buyer.js`) against the rules, so they live with the website. Keep `buyer.js`,
  `OrderRepository.java` and `Records.java` in step.

## 3. Screens

| Who | Screen | What works |
|---|---|---|
| All | Splash, Welcome, Register, Login, Forgot password | Sign-up makes **customer** accounts only (with an optional business name); everyone else is created on the website; Continue with Google; a turned-off account is signed out |
| Customer | Home, Browse | Search, categories, in-stock products with farm, pack contents, price and bulk price |
| Customer | Product | Photos, pack contents, from which farm, sell-by date, savings against the market price, bulk price at the minimum quantity, whole units only |
| Customer | Cart | Up to 8 different products, warnings for sold-out or archived items |
| Customer | Checkout | Pickup (address and hours from Settings) or delivery (only when Settings turn it on, with its fee); online (HitPay) or cash; note; **one order per cart** |
| Customer | Order details | Receipt number, items, totals, tracking history (including Ready for pickup and Out for delivery); **Pay online** (opens HitPay) and **check my payment**; cancel with a reason while pending or accepted; **View receipts** (order, payment, refund) |
| Farmer | Dashboard | Today's earnings, pending payout, this week's chart, low stock, best sellers |
| Farmer | My products, Sales, Unsold goods | Listings with pack and sell-by date; sales by day / week / month with PDF; goods returned or spoiled |
| Farmer | Payouts | Paid and pending; tap a payout statement for its lines, co-op commission, adjustments and who released it |
| Farmer | Market prices, Notifications | Read-only |
| Staff | Pickup | Orders ready for pickup, search by receipt or name, **Cash received** (issues a payment receipt) and **Collected** (completes the order and records the farmers' sales); each tap records who did it |

## 4. Where the code is

```
app/src/main/java/com/example/aniprince/
  *Activity.java   the screens listed above; Receipts.java builds receipt text
  data/model/      Firestore documents and enums
  data/domain/     Pure rules: quantities, money, order transitions, pricing, checkout, receipt numbers, sales report
  data/repo/       Repositories; Records.java builds the exact maps the rules expect
firebase/          firestore.rules, firestore.indexes.json, rules-tests/
```

## 5. Data design

Money is whole centavos (₱80.00 = `8000`). Quantities are hundredths of a unit
(`availableHundredths`, `quantityHundredths`), and listings sell whole units, so they are always
multiples of 100.

| Collection | What it holds | Who writes it |
|---|---|---|
| `users/{uid}` | role (`CUSTOMER`, `FARMER`, `STAFF`, `ADMIN`), name, phone, `active`, business name, farm and payout details | customers create their own; staff create the rest on the website |
| `settings/main` | share %, delivery on/off and fee, pickup address and hours, pending time limit | admins |
| `counters/{PREFIX-YYYYMMDD}` | daily receipt counters: `OR` order, `PR` payment, `RF` refund, `PS` payout statement | whoever issues the receipt |
| `products/{id}` | product, price, bulk price, pack contents, stock, sell-by date | staff; a customer's order only moves stock |
| `carts/{uid}/items/{productId}` | product and quantity | the customer |
| `orders/{id}` | one order per checkout, up to 8 lines with prices frozen, status history | customer at checkout and cancel; HitPay server marks online payments paid; staff for the rest |
| `transactions/{orderId}-{TYPE}` | immutable record of each order event | written with the change |
| `stockMovements/{id}` | every stock change (reserve, release, sale, receiving (`INTAKE`), return, spoil) | written with the change |
| `farmerSales/{orderId}_{productId}` | one sold line for a farmer with the co-op commission, no customer details | staff, when an order is completed |
| `payouts/{id}` | weekly payout (statement) per farmer (Monday–Sunday, Philippine time) | staff |
| `notifications/{id}`, `marketPrices/{id}` | messages and reference prices | staff |

Stock (the reservation policy):

| Event | available | reserved |
|---|---|---|
| Customer checks out | − q | + q |
| Staff accept | | − q (sold) |
| Staff decline, customer cancels a pending order, or the pending time limit passes | + q | − q |
| Customer or staff cancel after confirming | + q | |
| Staff receive stock | + q | |

## 6. Limits of a serverless setup

- **At most 8 different products per order.** Firestore rules evaluate at most 1000 expressions
  per write and every line is checked. `AppRules.MAX_LINES_PER_ORDER` and the rules must match.
- **Overdue pending orders** are cancelled when the customer opens their orders, or when staff have
  the website open. A scheduled Cloud Function would make it exact, but needs the Blaze plan.
- **Orders made before this update** have lines without `farmerId`, so customers cannot cancel them
  under the new rules. Staff handle those on the website or in the Firebase Console.

## 7. Online payment (HitPay)

Customers pay online through HitPay (GCash, QR Ph, cards) or in cash. The old GCash QR with a typed
reference was removed completely. If Firestore still has orders from that method, run
`server/scripts/remove-old-gcash.mjs` once (see the comment at its top); it turns them into cash orders.
HitPay's keys stay on a small free server on Vercel (`server/`), which marks orders paid when
HitPay confirms. Setup steps: [server/README.md](server/README.md). It starts in sandbox (test) mode.

## 8. Keys and App Check (who may talk to Firebase)

**What is secret and where it lives.** The app ships no secrets. The HitPay API key, the HitPay
webhook salt and the Firebase service account key live only in Vercel's environment variables
(see [server/README.md](server/README.md)); never put them in the app or this repo.
`app/google-services.json` (and the web config) only name the Firebase project. Google designs that
key to be public, so hiding it behind a server would not protect anything. What protects the data:

1. **Firestore and Storage rules** (`firebase/`): who may read and write what. This is the real lock.
2. **Firebase Auth**: every rule checks the signed-in user and their role.
3. **App Check** (added 2026-12): Firebase and the payment server only answer the genuine AniPrince
   app, so someone who copied the public config into their own script is refused.

**App Check in the code.** `AniPrinceApp` installs the provider from `AppCheckSetup`:
release builds use Google Play Integrity (`app/src/release`), debug builds a debug token
(`app/src/debug`). The app sends its App Check token to the payment server in `X-Firebase-AppCheck`;
the server checks it and, once `APPCHECK_ENFORCE=true` is set on Vercel, refuses calls without one.

**Turn it on (Firebase console, one time):**

1. **Project settings > General > Your apps > AniPrince (Android)**: add the **SHA-256** fingerprint of
   your release signing key (Android Studio: `./gradlew signingReport`). Add the debug key's SHA-256 too.
2. **App Check > Apps > AniPrince > Play Integrity > Register**. If Google asks, link the Google Cloud
   project in Play Console. Play Integrity works best for apps installed from Google Play (an internal
   testing track is enough); a sideloaded release APK may be refused once enforced.
3. **Debug builds:** run the app from Android Studio, find `Enter this debug secret into the allow
   list` in Logcat, and add it under **App Check > Apps > AniPrince > ⋮ > Manage debug tokens**. Once
   per emulator or phone.
4. **Watch first.** App Check > **APIs** shows how many requests are verified. Wait until nearly all
   Firestore and Storage requests are verified (old app installs are not), then press **Enforce** for
   Cloud Firestore and Cloud Storage, and set `APPCHECK_ENFORCE=true` on Vercel and redeploy.
5. **The admin website uses the same Firestore.** Before enforcing Firestore, the website needs App Check
   too (reCAPTCHA Enterprise provider, registered under App Check > Apps > web app), or staff get locked out.

**Also restrict the API key (Google Cloud console > APIs & Services > Credentials):** open the
"Android key (auto created by Firebase)" and under **Application restrictions** pick **Android apps**,
adding package `com.example.aniprince` with your SHA-1 fingerprints. Leave the browser key for the
website restricted to **Websites** with your site's address and `localhost`.
