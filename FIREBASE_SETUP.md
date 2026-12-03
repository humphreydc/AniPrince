# AniPrince + Firebase

The Android app talks to Cloud Firestore directly, with no server, so it works on the free Spark plan.
Checkout, accept, reject, cancel and complete run as Firestore transactions on the phone.
`firebase/firestore.rules` checks every write, so a modified app still cannot change a price, skip
a stock update or move someone else's order.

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

## 2. Test the rules (recommended before your demo)

The rules decide whether the stock and money stay correct, so run their tests in the emulator
(needs Node.js and Java):

```bash
cd firebase/rules-tests
npm install
npm test
```

They check that a correct checkout passes, and that a tampered price, a tampered total, an
oversell, a missing transaction record, a buyer accepting their own order, and a cancel that
keeps the stock are all refused.

## 3. Screens

| Who | Screen | What works |
|---|---|---|
| All | Splash, Welcome, Register, Login | Sign-up as customer, farmer or business buyer; sign-in; stays signed in |
| Farmer | Dashboard | Today's sales, new orders, product count, this week's sales chart, low-stock alert, recent orders |
| Farmer | Products | List with stock and reserved amounts; add harvest, adjust stock, edit, archive |
| Farmer | Add / edit product | Photo upload, category (only those you grow), unit, price, bulk price, minimum order, harvest date |
| Farmer | Sales report | 7 days, 30 days, month or year: revenue, orders, quantity sold, daily chart, categories, best and least sellers, demand, order status, inventory, stock movement; **Download PDF report** |
| Farmer | Inventory log | Every stock change |
| Buyer | Home | Search, the four categories, products in stock |
| Buyer | Browse | Search, category chips, in-stock filter, load more |
| Buyer | Product | Photo, price, bulk price, stock, harvest date, price estimate, add to cart |
| Buyer | Cart | Change quantity, remove, warnings for sold-out or archived items |
| Buyer | Checkout | Delivery or pickup, address (add new), cash / GCash / Maya / bank, note, exact preview per farm |
| Both | Orders | Filter by pending, in progress, completed, cancelled |
| Both | Order details | Items, totals, payment, tracking history, and the next actions (accept, reject, dispatch, delivered, cancel, send or confirm payment, confirm refund) |
| Both | Profile | Edit profile, addresses, transaction records, notifications, sales report and inventory log (farmers), sign out |

The bottom bar switches between Dashboard / Products / Orders / Profile for farmers and
Home / Orders / Cart / Profile for buyers.

## 4. Where the code is

```
app/src/main/java/com/example/aniprince/
  *Activity.java   the screens listed above
  Ui, Rows, BottomNav, Session, Navigation, ReportPdf   shared screen helpers
  data/model/      Firestore documents and enums
  data/domain/     Pure rules: quantities, money, stock, order transitions, pricing, checkout, sales report
  data/repo/       Auth, Product, Cart, Order, Notification, Report and Storage repositories
app/src/test/.../DomainRulesTest.java   ./gradlew test (no Firebase needed)
firebase/          firestore.rules, storage.rules, firestore.indexes.json, rules-tests/
```

Using a repository from a screen:

```java
new OrderRepository().accept(user, orderId).addOnCompleteListener(this, t -> {
    if (t.isSuccessful()) {
        // refresh the order card
    } else {
        Toast.makeText(this, Fs.message(t.getException()), Toast.LENGTH_LONG).show();
    }
});
```

## 5. Data design

| Collection | What it holds | Who writes it |
|---|---|---|
| `users/{uid}` | role, name, phone, farm or business details | the person, once; role can't change |
| `users/{uid}/addresses` | delivery addresses | the person |
| `products/{id}` | listing, price, `availableHundredths`, `reservedHundredths`, harvest date | the farmer; buyers only move stock with an order |
| `products/{id}/harvests` | each harvest posted | the farmer |
| `carts/{uid}/items/{productId}` | product and quantity only (no price) | the buyer |
| `orders/{id}` | one order per farmer; lines in `items` keyed by product id | buyer at checkout, then buyer/farmer status changes |
| `transactions/{orderId}-{TYPE}` | immutable record per order event | written with the change it records |
| `inventoryMovements/{id}` | every stock change | written with the change |
| `notifications/{id}` | order updates for the other side | written with the change |

Quantities are whole hundredths of a unit (`250` = 2.50 kg) and money is whole centavos, so the
app and the rules do exact integer math. Only kilograms allow fractions.

Stock (the reservation policy):

| Event | available | reserved |
|---|---|---|
| Buyer checks out | − q | + q |
| Farmer accepts | | − q (sold) |
| Farmer rejects, buyer cancels, or 24 h pass unanswered | + q | − q |
| Farmer cancels after accepting (failed delivery, no-show) | + q | |
| Farmer posts a harvest | + q | |

## 6. Limits of a serverless setup

- **Auto-cancel after 24 hours** happens when the buyer or the farmer next opens the app (the
  home screens call `cancelOverdueOrders`). The rules only allow it once 24 hours have passed.
  A scheduled Cloud Function would make it exact, but needs the paid Blaze plan.
- **At most 5 different products per farmer per order.** Firestore rules can't loop, so each
  line is checked by position; a bigger cart from one farm is checked out in parts.
- **Separate orders per farmer.** A checkout with three farms creates three orders, each atomic.
  If one farm's stock ran out a moment earlier, the others still go through and the result lists
  what failed.
- **No admin**, so "farmers only, no resellers" rests on the farmer's declared categories and the
  "I grow what I sell" confirmation. Products can only be listed in declared categories.
- The delivery fee (₱50) and the 5-line limit are written in both `AppRules.java` and
  `firestore.rules`. Change both together.
