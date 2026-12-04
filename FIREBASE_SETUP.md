# AniPrince + Firebase

AniPrince is a co-op market. Co-op staff list the products, set prices and stock, handle orders,
record sales and release payouts. **Farmers are read-only in the app**: they see their products,
sales, earnings, payouts, market prices and notifications, and can send a harvest notice. They
never see orders, so buyers' names, addresses and phone numbers stay private.

Staff tools will live on a separate co-op website (not built yet). Until then, staff enter
products, sales lines, payouts, market prices and notifications in the Firebase Console; see
section 5.

The Android app talks to Cloud Firestore directly, with no server, so it works on the free Spark
plan. A buyer's checkout and cancel run as Firestore transactions on the phone.
`firebase/firestore.rules` checks every write, so a modified app still cannot change a price, skip
a stock update, read someone else's records or touch a product.

## 1. Connect the project (one time)

1. In the [Firebase console](https://console.firebase.google.com), create a project and add an
   Android app with package name `com.example.aniprince`.
2. Download `google-services.json` and put it in `app/`.
3. Turn on **Authentication → Sign-in method → Email/Password**.
4. Create a **Firestore** database and **Storage** bucket (choose a Southeast Asia location).
5. Deploy the rules and indexes:
   ```bash
   npm install -g firebase-tools
   firebase login
   firebase use --add            # pick your project
   firebase deploy --only firestore,storage
   ```
6. Sync Gradle in Android Studio and run the app.
7. Optional, but needed for **Continue with Google** and nice for **Forgot password**: see
   "Google sign-in and password reset" below.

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
- Anyone who already has an account with that email (including a farmer the co-op created) lands on
  that same account, so a farmer keeps the farmer role and opens the farm dashboard.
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

## 2. Test the rules (recommended before your demo)

The rules decide whether the stock and money stay correct, so run their tests in the emulator
(needs Node.js and Java):

```bash
cd firebase/rules-tests
npm install
npm test
```

They check that a correct checkout passes, and that a tampered price, a tampered total, an
oversell, a missing transaction record and a cancel that keeps the stock are refused. They also
check that nobody can sign themselves up as a farmer or business buyer, and the farmer side: farmers cannot create or edit products, accept orders or read orders and
transaction records; they read only their own sales lines, payouts and harvest notices; and
nobody can write sales, payouts, market prices or notifications from the app.

## 3. Screens

| Who | Screen | What works |
|---|---|---|
| All | Splash, Welcome, Register, Login, Forgot password | Sign-up makes **customer** accounts only; one login for everyone (farmers use the account the co-op created, see section 5); Continue with Google; password reset email; stays signed in |
| Farmer | Dashboard | Today's earnings, pending payout, products listed, this week's earnings chart, low-stock alert, best sellers this week |
| Farmer | My products | Products the co-op listed for them, with co-op price and stock; read-only |
| Farmer | My sales | Today, this week, this month or this year: earnings, sales value, quantity sold, chart by day / week / month, sales per product and category; **Download PDF report**. Totals only, no buyers or orders |
| Farmer | Payouts | Paid so far, still pending, and each payout with its period and reference |
| Farmer | Market prices | Co-op price next to the DA / PSA reference price |
| Farmer | Harvest notice | "I can deliver 50 kg tomatoes on Friday" sent to staff, plus the notices sent so far |
| Farmer | Notifications | "Your tomatoes sold out", "Payout released" (written by staff) |
| Buyer | Home | Search, the four categories, products in stock |
| Buyer | Browse | Search, category chips, in-stock filter, load more |
| Buyer | Product | Photo, price, bulk price, stock, harvest date, price estimate, add to cart |
| Buyer | Cart | Change quantity, remove, warnings for sold-out or archived items |
| Buyer | Checkout | Delivery or pickup, address (add new), cash / GCash / Maya / bank, note, exact preview per farm |
| Buyer | Orders | Filter by pending, in progress, completed, cancelled |
| Buyer | Order details | Items, totals, payment, tracking history; cancel while pending, confirm delivery, send a payment reference |
| Both | Profile | Edit profile, notifications, sign out; addresses and transaction records (buyers); sales, payouts, market prices and harvest notices (farmers) |

The bottom bar switches between Dashboard / Products / Sales / Profile for farmers and
Home / Orders / Cart / Profile for buyers.

## 4. Where the code is

```
app/src/main/java/com/example/aniprince/
  *Activity.java   the screens listed above
  Ui, Rows, BottomNav, Session, Navigation, ReportPdf   shared screen helpers
  data/model/      Firestore documents and enums
  data/domain/     Pure rules: quantities, money, stock, order transitions, pricing, checkout, sales report
  data/repo/       Auth, Product, Cart, Order, Notification, Report and Farmer repositories
app/src/test/.../DomainRulesTest.java, SalesReportTest.java   ./gradlew test (no Firebase needed)
firebase/          firestore.rules, storage.rules, firestore.indexes.json, rules-tests/
```

Using a repository from a screen:

```java
new FarmerRepository().payouts(user).addOnCompleteListener(this, t -> {
    if (t.isSuccessful()) {
        // show t.getResult()
    } else {
        Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
    }
});
```

## 5. Data design

| Collection | What it holds | Who writes it |
|---|---|---|
| `users/{uid}` | role, name, phone, farm or business details | customers create their own at sign-up (rules allow only `CUSTOMER`); staff create farmer and business buyer profiles; role can't change |
| `users/{uid}/addresses` | delivery addresses | the person |
| `products/{id}` | listing, price, `availableHundredths`, `reservedHundredths`, harvest date, `farmerId` | co-op staff; buyers only move stock with an order |
| `carts/{uid}/items/{productId}` | product and quantity only (no price) | the buyer |
| `orders/{id}` | one order per farm; lines in `items` keyed by product id; buyer's name and address | buyer at checkout and cancel; staff for the rest. Only the buyer can read it |
| `transactions/{orderId}-{TYPE}` | immutable record per order event | written with the change it records; buyer and staff read |
| `inventoryMovements/{id}` | every stock change | written with the change; staff read |
| `sales/{orderId}-{productId}` | one sold product line for a farmer, no buyer details | staff, when an order completes |
| `payouts/{id}` | money the co-op pays a farmer, `PENDING` or `RELEASED` | staff |
| `marketPrices/{id}` | co-op price next to a DA / PSA reference price | staff |
| `harvestNotices/{id}` | what a farmer can deliver, and when | the farmer; staff read |
| `notifications/{id}` | "Your tomatoes sold out", "Payout released", order updates | staff |

### Creating a farmer account

People can only sign up as customers in the app. Co-op staff create each farmer's account, with
the farmer role already set, and give the farmer the email and password. When the farmer logs in,
the app reads the role and opens the farm dashboard straight away; there is no separate
farmer sign-up.

1. **Authentication → Users → Add user.** Enter the farmer's email and a starting password (at
   least 8 characters). Copy the new user's **User UID**.
2. **Firestore → `users` → Add document.** For **Document ID**, paste that exact User UID (not
   Auto-ID). If the ID does not match, the app treats the person as a new customer.
3. Add these fields (type in brackets):

   | Field | Type | Example |
   |---|---|---|
   | `role` | string | `FARMER` (all capitals) |
   | `fullName` | string | `Ador Cruz` |
   | `email` | string | the same email as in Authentication |
   | `phone` | string | `09171234567` (or `+639171234567`) |
   | `photoUrl` | null | |
   | `businessProfile` | null | |
   | `farmProfile` | map | the fields below |
   | `createdAt` | timestamp | now |
   | `updatedAt` | timestamp | now |

   Inside `farmProfile`:

   | Field | Type | Example |
   |---|---|---|
   | `farmName` | string | `Mang Ador's Farm` |
   | `barangay` | string | `San Jose` (or null) |
   | `municipality` | string | `Antipolo` |
   | `province` | string | `Rizal` |
   | `rsbsaNumber` | string | RSBSA number, or null |
   | `farmSizeHectares` | number | `1.5`, or null |
   | `producedCategories` | array of strings | `VEGETABLES`, `FRUITS`, `GRAINS`, `ROOT_CROPS` (at least one) |
   | `producerAttestation` | boolean | `true` |
   | `attestedAt` | timestamp | now |

4. Give the farmer the email and password. They tap **Log in** (not **Create an account**).
   They can change their name, phone and farm details later in Profile; the role stays fixed.
5. Use the same User UID as `farmerId` on their products, sales lines and payouts.

The fields must be complete: the app's profile screen saves the whole document back, and the
rules check that a farmer profile has a farm name, municipality, province, at least one category
and `producerAttestation: true`.

If a farmer logs in before step 2 is done, the app sees an account with no profile and asks them
to finish setting up, which would make them a **customer**. The screen tells co-op farmers to stop
and contact the co-op. If it happens anyway, open their `users/{uid}` document in the Console and
change `role` to `FARMER` and add `farmProfile` (the Console can change it; the app cannot).

**Why the app can't make farmers:** `firestore.rules` only let a person create their own
`users/{uid}` with `role: 'CUSTOMER'`, and never let anyone change `role` afterwards. A modified
app still can't sign itself up as a farmer. The Console and the Admin SDK skip the rules, which is
how staff set the role.

**Business buyers** work the same way: they can no longer sign up in the app. The role,
bulk pricing and business profile are still in the code, so staff can create one like a farmer
with `role: BUSINESS_BUYER`, `farmProfile: null` and a `businessProfile` map (`businessName`,
`businessType`: `RESTAURANT`, `RETAILER`, `BULK_BUYER` or `OTHER`, `registrationNumber`,
`contactPerson`). They use the buyer screens.

### Entering co-op data before the website exists

In the Firebase Console, **Firestore → Start collection / Add document**. Use the field types
shown; money is whole centavos (₱80.00 = `8000`) and quantities are whole hundredths of a unit
(2.5 kg = `250`).

- **Product** (`products`): `farmerId` (the farmer's uid from Authentication), `farmerName`,
  `farmName`, `farmMunicipality`, `farmProvince`, `name`, `nameLower`, `searchKeywords` (array of
  lowercase prefixes of each word, e.g. `t`, `to`, `tom`…), `description`, `category`
  (`VEGETABLES`, `FRUITS`, `GRAINS`, `ROOT_CROPS`), `unit` (`KILOGRAM`, `SACK`, `BUNDLE`, `PIECE`,
  `TRAY`, `CRATE`, `DOZEN`), `priceCentavos`, `bulkPriceCentavos` and `bulkMinHundredths` (both
  null for none), `minOrderHundredths`, `availableHundredths`, `reservedHundredths` (`0`),
  `inStock` (true when ACTIVE and available > 0), `harvestDate` (`2026-12-02`), `photoUrls`
  (array), `status` (`ACTIVE` or `ARCHIVED`), `lastOrderId` (null), `createdAt`, `updatedAt`
  (timestamps).
- **Sale line** (`sales`, id `{orderId}-{productId}`): `farmerId`, `productId`, `productName`,
  `category`, `unit`, `quantityHundredths`, `saleCentavos` (what the buyer paid for these
  goods), `earningCentavos` (the farmer's share; equal to `saleCentavos` if the co-op takes no
  fee), `soldAt` (timestamp).
- **Payout** (`payouts`): `farmerId`, `amountCentavos`, `status` (`PENDING` or `RELEASED`),
  `periodFrom`, `periodTo` (`2026-11-24`), `method` (e.g. `GCash`), `reference`, `note`,
  `createdAt`, `releasedAt` (timestamps; `releasedAt` null while pending).
- **Market price** (`marketPrices`): `commodity`, `category`, `unit`, `coopPriceCentavos`,
  `referencePriceCentavos` (null if none), `referenceSource` (e.g. `DA Bantay Presyo`), `asOf`
  (`2026-12-01`).
- **Notification** (`notifications`): `userId` (the farmer's uid), `senderId` (`coop`), `type`
  (`SOLD_OUT`, `PAYOUT`, `SALE`, `HARVEST_NOTICE`, `ANNOUNCEMENT`, `ORDER_STATUS` or `PAYMENT`),
  `title`, `message`, `orderId` (null for farmers), `read` (false), `createdAt`.

The farmer's **Pending payout** is everything in their sale lines minus the payouts marked
`RELEASED`.

Quantities are whole hundredths of a unit (`250` = 2.50 kg) and money is whole centavos, so the
app and the rules do exact integer math. Only kilograms allow fractions.

Stock (the reservation policy):

| Event | available | reserved |
|---|---|---|
| Buyer checks out | − q | + q |
| Staff accept | | − q (sold) |
| Staff reject, buyer cancels, or 24 h pass unconfirmed | + q | − q |
| Staff cancel after accepting (failed delivery, no-show) | + q | |
| Staff add a harvest | + q | |

## 6. Limits of a serverless setup

- **Nobody accepts orders in the app.** Order handling moved to co-op staff, whose website is not
  built yet. Until then, staff can move orders in the Firebase Console (keep stock, transaction
  records and `sales` lines in step by hand), or orders stay pending and are cancelled after
  24 hours.
- **Auto-cancel after 24 hours** happens when the buyer next opens their orders (the screen
  calls `cancelOverdueOrders`). A scheduled Cloud Function would make it exact, but needs the
  paid Blaze plan.
- **At most 5 different products per farmer per order.** Firestore rules can't loop, so each
  line is checked by position; a bigger cart from one farm is checked out in parts.
- **Separate orders per farmer.** A checkout with three farms creates three orders, each atomic.
  If one farm's stock ran out a moment earlier, the others still go through and the result lists
  what failed.
- **No admin role in the app.** Staff work through the Console (and later the website, using the
  Admin SDK), which skips these rules, so take care with what is entered there.
- The delivery fee (₱50) and the 5-line limit are written in both `AppRules.java` and
  `firestore.rules`. Change both together.
