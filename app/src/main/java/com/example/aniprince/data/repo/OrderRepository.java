package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.CartLine;
import com.example.aniprince.data.domain.CheckoutPlanner;
import com.example.aniprince.data.domain.CheckoutPlanner.DraftLine;
import com.example.aniprince.data.domain.CheckoutPlanner.OrderDraft;
import com.example.aniprince.data.domain.DocumentNumbers;
import com.example.aniprince.data.domain.OrderTransitions;
import com.example.aniprince.data.domain.ProductSnapshot;
import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Actor;
import com.example.aniprince.data.model.Address;
import com.example.aniprince.data.model.CartItem;
import com.example.aniprince.data.model.DeliveryAddress;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Settings;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.model.TransactionType;
import com.example.aniprince.data.model.UserProfile;
import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Transaction;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;

/**
 * Checkout, cancel and the staff Pickup screen, run on the phone as Firestore
 * transactions. Each transaction reads what it needs, then writes the order, the product stock,
 * the stock log, the receipt counter and the transaction record together, or nothing.
 * firestore.rules re-check every one of those writes, so a modified app still cannot change a
 * price, skip a stock update, reuse a receipt number or move an order it does not own.
 *
 * <p>Buyers check out, and cancel while the order is pending or accepted; online
 * (HitPay) payments are recorded by the HitPay server. Association staff accept, prepare and
 * dispatch on the website; in
 * the app they only mark cash received and collected at pickup.
 *
 * <p>Keep in step with firebase/rules-tests/buyer.js and web/src/api/api.js.
 */
public class OrderRepository {

    private static final int MAX_LIST = 100;
    /** Transaction records are searched on the phone, so the screen reads more of them. */
    public static final int MAX_TRANSACTIONS = 500;

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public OrderRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public OrderRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------- settings

    /** settings/main: delivery, fee, pickup address and hours. */
    public Task<Settings> settings() {
        return Fs.background(() -> Settings.from(Fs.await(settingsRef().get())));
    }

    // ------------------------------------------------------------------------------- checkout

    /**
     * Places one order for the whole cart (or the selected products in it), at most
     * {@link com.example.aniprince.data.domain.AppRules#MAX_LINES_PER_ORDER} products.
     */
    public Task<Commands.PlacedOrder> checkout(AuthUser user, Commands.Checkout cmd) {
        return Fs.background(() -> checkoutNow(user, cmd));
    }

    Commands.PlacedOrder checkoutNow(AuthUser user, Commands.Checkout cmd) {
        AuthUser buyer = user.requireBuyer();
        if (cmd == null || cmd.fulfillment() == null) {
            throw AppException.invalid("Choose delivery or pickup");
        }
        if (cmd.paymentMethod() == null || !cmd.paymentMethod().isOffered()) {
            throw AppException.invalid("Choose online payment or cash");
        }
        String note = Fs.clean(cmd.note(), 300);
        Set<String> selected = cmd.productIds() == null || cmd.productIds().isEmpty()
                ? null : Set.copyOf(cmd.productIds());

        DocumentReference userRef = db.collection(Fs.USERS).document(buyer.uid());
        DeliveryAddress address = null;
        if (cmd.fulfillment() == FulfillmentMethod.DELIVERY) {
            if (cmd.addressId() == null || cmd.addressId().isEmpty()) {
                throw AppException.invalid("Choose a delivery address");
            }
            Address a = Fs.await(userRef.collection(Fs.ADDRESSES).document(cmd.addressId()).get()).toObject(Address.class);
            if (a == null) {
                throw AppException.notFound("Delivery address");
            }
            address = DeliveryAddress.copyOf(a);
        }

        // Firestore transactions on Android cannot run queries, so the cart is read first.
        // Prices, stock and settings are read again inside the transaction.
        List<CartLine> lines = new ArrayList<>();
        for (QueryDocumentSnapshot d : Fs.await(cartItems(buyer.uid()).get())) {
            if (selected == null || selected.contains(d.getId())) {
                CartItem item = d.toObject(CartItem.class);
                lines.add(new CartLine(d.getId(), item.getQuantityHundredths()));
            }
        }
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.EMPTY_CART, "Your cart is empty");
        }
        // Archived products cannot be read by buyers, and a failed read would end the transaction,
        // so unavailable products are found here first, with a message that names them.
        for (CartLine line : lines) {
            Product p;
            try {
                p = Fs.await(product(line.productId()).get()).toObject(Product.class);
            } catch (RuntimeException unreadable) {
                p = null;
            }
            if (p == null || p.getStatus() != ProductStatus.ACTIVE) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, (p == null ? "A product in your cart"
                        : p.getName()) + " is no longer for sale. Remove it from your cart and try again.");
            }
        }
        Commands.PlacedOrder placed = Fs.await(placeOrder(buyer, lines, cmd, address, note));

        // The cart is emptied after the order, in its own batch: the checkout commit has to stay under
        // Firestore's limit of 1000 rule checks per request. A failure here only leaves the cart full.
        try {
            WriteBatch batch = db.batch();
            for (CartLine l : lines) {
                batch.delete(cartItems(buyer.uid()).document(l.productId()));
            }
            Fs.await(batch.commit());
        } catch (RuntimeException ignored) {
            // The order is placed; the buyer can clear the cart by hand.
        }
        return placed;
    }

    private Task<Commands.PlacedOrder> placeOrder(AuthUser buyer, List<CartLine> lines, Commands.Checkout cmd,
                                                  DeliveryAddress address, String note) {
        Date now = new Date(clock.getAsLong());
        return db.runTransaction((Transaction.Function<Commands.PlacedOrder>) tx -> {
            // Reads (all before any write).
            UserProfile profile = tx.get(db.collection(Fs.USERS).document(buyer.uid())).toObject(UserProfile.class);
            if (profile == null) {
                throw AppException.forbidden("Finish registration first");
            }
            if (profile.getRole() != buyer.role()) {
                throw AppException.forbidden("Your account changed; sign in again");
            }
            if (Boolean.FALSE.equals(profile.getActive())) {
                throw AppException.forbidden("This account is turned off. Contact the association.");
            }
            Settings settings = Settings.from(tx.get(settingsRef()));
            if (!settings.saved()) {
                throw AppException.invalid("Ordering opens once the association finishes its setup. Try again later.");
            }
            if (cmd.fulfillment() == FulfillmentMethod.DELIVERY && !settings.deliveryEnabled()) {
                throw AppException.invalid("Delivery is not offered right now. Choose pickup.");
            }
            Map<String, ProductSnapshot> snapshots = new HashMap<>();
            Map<String, Product> products = new HashMap<>();
            for (CartLine line : lines) {
                DocumentSnapshot s = tx.get(product(line.productId()));
                Product p = s.toObject(Product.class);
                if (p != null) {
                    products.put(s.getId(), p);
                    snapshots.put(s.getId(), ProductSnapshot.of(p));
                }
            }
            DocumentReference counterRef = db.collection(Fs.COUNTERS).document(DocumentNumbers.counterId("OR", now));
            DocumentSnapshot counter = tx.get(counterRef);
            long n = counter.exists() && counter.getLong("next") != null ? counter.getLong("next") : 1;

            OrderDraft draft = CheckoutPlanner.plan(buyer.uid(), buyer.role(), lines, snapshots, cmd.fulfillment(),
                    settings.deliveryFeeCentavos());

            // Writes.
            DocumentReference orderRef = db.collection(Fs.ORDERS).document();
            String orderId = orderRef.getId();
            String orderNo = DocumentNumbers.orderNo(orderId, now);
            String receiptNo = DocumentNumbers.receiptNo(counterRef.getId(), n);
            String buyerName = profile.getFullName();

            Map<String, Object> items = new LinkedHashMap<>();
            List<String> productIds = new ArrayList<>();
            for (DraftLine line : draft.lines()) {
                items.put(line.product().id(), Records.orderLine(line));
                productIds.add(line.product().id());
            }

            Map<String, Object> o = new HashMap<>();
            o.put("orderNo", orderNo);
            o.put("orderReceiptNo", receiptNo);
            o.put("buyerId", buyer.uid());
            o.put("buyerName", buyerName);
            o.put("buyerPhone", profile.getPhone());
            o.put("buyerRole", profile.getRole().name());
            boolean business = Boolean.TRUE.equals(profile.getIsBusiness()) || profile.getRole() == Role.BUSINESS_BUYER;
            o.put("isBusiness", business);
            o.put("businessName", business ? businessName(profile) : null);
            o.put("status", OrderStatus.PENDING.name());
            o.put("fulfillment", cmd.fulfillment().name());
            o.put("deliveryAddress", address);
            o.put("pickupAddress", settings.pickupAddress());
            o.put("items", items);
            o.put("productIds", productIds);
            o.put("itemCount", (long) productIds.size());
            o.put("subtotalCentavos", draft.subtotalCentavos());
            o.put("deliveryFeeCentavos", draft.deliveryFeeCentavos());
            o.put("totalCentavos", draft.totalCentavos());
            o.put("shareRateBps", settings.shareRateBps());
            o.put("paymentMethod", cmd.paymentMethod().name());
            o.put("paymentStatus", PaymentStatus.UNPAID.name());
            o.put("buyerNote", note);
            List<Object> history = new ArrayList<>();
            history.add(Records.historyEntry(null, OrderStatus.PENDING.name(), buyer.uid(), buyerName, "BUYER", null));
            o.put("statusHistory", history);
            o.put("placedAt", FieldValue.serverTimestamp());
            o.put("updatedAt", FieldValue.serverTimestamp());
            o.put("updatedBy", buyer.uid());

            Map<String, Object> next = new HashMap<>();
            next.put("next", n + 1);
            next.put("updatedAt", FieldValue.serverTimestamp());
            tx.set(counterRef, next);
            for (DraftLine line : draft.lines()) {
                Product p = products.get(line.product().id());
                long q = line.quantityHundredths();
                long available = p.getAvailableHundredths() - q;
                tx.update(product(p.getId()), Records.stockFields(available, p.getReservedHundredths() + q,
                        available > 0, orderId, buyer.uid()));
            }
            tx.set(orderRef, o);
            tx.set(transactionRef(orderId, TransactionType.ORDER_PLACED), Records.transaction(orderId, orderNo,
                    buyer.uid(), draft.totalCentavos(), cmd.paymentMethod().name(), OrderStatus.PENDING.name(),
                    PaymentStatus.UNPAID.name(), TransactionType.ORDER_PLACED, buyer.uid(), buyerName, "BUYER", null));
            return new Commands.PlacedOrder(orderId, orderNo, receiptNo, draft.totalCentavos(), cmd.paymentMethod());
        });
    }

    // ------------------------------------------------------------------------------- buyer

    /** The buyer cancels while the order is pending or accepted; the stock goes back on sale. */
    public Task<Order> cancel(AuthUser user, String orderId, String reason) {
        return Fs.background(() -> {
            AuthUser buyer = user.requireBuyer();
            String why = Fs.required(reason, 300, "Reason");
            return Fs.await(buyerCancel(buyer, orderId, why, null));
        });
    }

    /**
     * There is no server, so the app also runs the pending time limit: when a buyer opens their
     * orders, their own PENDING orders older than the limit in Settings are cancelled, which puts
     * the reserved stock back on sale. The website does the same for everyone while staff have it open.
     */
    public Task<Integer> cancelOverdueOrders(AuthUser user) {
        return Fs.background(() -> {
            AuthUser u = user.requireBuyer();
            Settings settings = Settings.from(Fs.await(settingsRef().get()));
            long limit = settings.pendingLimitMillis();
            List<DocumentSnapshot> pending = Fs.await(db.collection(Fs.ORDERS)
                    .whereEqualTo("buyerId", u.uid())
                    .whereEqualTo("status", OrderStatus.PENDING.name())
                    .get()).getDocuments();
            int cancelled = 0;
            for (DocumentSnapshot d : pending) {
                Timestamp placedAt = d.getTimestamp("placedAt");
                if (placedAt == null || clock.getAsLong() - placedAt.toDate().getTime() <= limit) {
                    continue;
                }
                try {
                    Fs.await(buyerCancel(u, d.getId(), "Not accepted within " + settings.pendingLimitHours() + " hours",
                            limit));
                    cancelled++;
                } catch (AppException e) {
                    if (e.code() != ErrorCode.INVALID_TRANSITION) {
                        throw e;
                    }
                } catch (RuntimeException e) {
                    // An older order the rules no longer accept; the association's website cancels it.
                }
            }
            return cancelled;
        });
    }

    /** overdueLimit is non-null for the automatic cancel: it only applies to a PENDING order past it. */
    private Task<Order> buyerCancel(AuthUser buyer, String orderId, String reason, Long overdueLimit) {
        return db.runTransaction((Transaction.Function<Order>) tx -> {
            DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
            Order order = tx.get(ref).toObject(Order.class);
            if (order == null) {
                throw AppException.notFound("Order");
            }
            if (!buyer.uid().equals(order.getBuyerId())) {
                throw AppException.forbidden("This order belongs to someone else");
            }
            OrderStatus from = order.getStatus();
            if (overdueLimit != null && (from != OrderStatus.PENDING || order.getPlacedAt() == null
                    || clock.getAsLong() - order.getPlacedAt().toDate().getTime() <= overdueLimit)) {
                throw new AppException(ErrorCode.INVALID_TRANSITION, "This order is not overdue");
            }
            if (!OrderTransitions.buyerCanCancel(from)) {
                throw new AppException(ErrorCode.INVALID_TRANSITION, from == OrderStatus.OUT_FOR_DELIVERY
                        || from == OrderStatus.READY_FOR_PICKUP
                        ? "This order is already on its way or ready for pickup. Contact the association to cancel it."
                        : "This order is already closed");
            }
            OrderTransitions.check(from, OrderStatus.CANCELLED, overdueLimit == null ? Actor.BUYER : Actor.SYSTEM,
                    order.getFulfillment());
            OrderTransitions.StockEffect effect = OrderTransitions.stockEffect(from, OrderStatus.CANCELLED);
            Map<String, Product> products = new LinkedHashMap<>();
            for (String productId : order.getProductIds()) {
                Product p = tx.get(product(productId)).toObject(Product.class);
                if (p == null) {
                    throw new AppException(ErrorCode.STOCK_INCONSISTENT, "A product in this order is missing");
                }
                products.put(productId, p);
            }

            // Writes.
            for (String productId : order.getProductIds()) {
                Product p = products.get(productId);
                OrderLine line = order.getItems().get(productId);
                long q = line.getQuantityHundredths();
                long available = p.getAvailableHundredths() + q;
                long reserved = effect == OrderTransitions.StockEffect.RELEASE ? p.getReservedHundredths() - q
                        : p.getReservedHundredths();
                if (reserved < 0) {
                    throw new AppException(ErrorCode.STOCK_INCONSISTENT, "The stock of " + p.getName()
                            + " doesn't match this order. Contact the association.");
                }
                tx.update(product(productId), Records.stockFields(available, reserved,
                        p.getStatus() == ProductStatus.ACTIVE && available > 0, orderId, buyer.uid()));
                MovementType type = effect == OrderTransitions.StockEffect.RELEASE
                        ? MovementType.RELEASE : MovementType.RETURN_TO_STOCK;
                tx.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(productId, p.getName(),
                        line.getFarmerId() != null ? line.getFarmerId() : p.getFarmerId(), type, q, orderId,
                        order.getOrderNo(), reason, buyer.uid()));
            }
            PaymentStatus pay = order.getPaymentStatus();
            if (pay == PaymentStatus.PAID) {
                pay = PaymentStatus.REFUND_PENDING;
            }
            String role = overdueLimit == null ? "BUYER" : "SYSTEM";
            Map<String, Object> fields = new HashMap<>();
            fields.put("status", OrderStatus.CANCELLED.name());
            fields.put("cancelReason", reason);
            fields.put("closedAt", FieldValue.serverTimestamp());
            fields.put("paymentStatus", pay.name());
            fields.put("statusHistory", FieldValue.arrayUnion(Records.historyEntry(from.name(),
                    OrderStatus.CANCELLED.name(), buyer.uid(), order.getBuyerName(), role, reason)));
            fields.put("updatedBy", buyer.uid());
            fields.put("updatedAt", FieldValue.serverTimestamp());
            tx.update(ref, fields);
            tx.set(transactionRef(orderId, TransactionType.ORDER_CANCELLED), Records.transaction(orderId,
                    order.getOrderNo(), order.getBuyerId(), order.getTotalCentavos(), order.getPaymentMethod().name(),
                    OrderStatus.CANCELLED.name(), pay.name(), TransactionType.ORDER_CANCELLED, buyer.uid(),
                    order.getBuyerName(), role, reason));
            order.setStatus(OrderStatus.CANCELLED);
            order.setCancelReason(reason);
            order.setPaymentStatus(pay);
            return order;
        });
    }

    // ------------------------------------------------------------------------------- staff pickup

    /** Orders waiting at the association for the buyer to collect, oldest first. */
    public Task<List<Order>> readyForPickup(AuthUser user) {
        return Fs.background(() -> {
            user.requireStaff();
            List<Order> list = Fs.await(db.collection(Fs.ORDERS)
                    .whereEqualTo("status", OrderStatus.READY_FOR_PICKUP.name())
                    .get()).toObjects(Order.class);
            list.sort((a, b) -> Objects.compare(a.getPlacedAt(), b.getPlacedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            return list;
        });
    }

    // ------------------------------------------------------------------------------- couriers

    public static final String DELIVERY_ASSIGNED = "ASSIGNED";
    public static final String DELIVERY_PICKED_UP = "PICKED_UP";
    public static final String DELIVERY_DELIVERED = "DELIVERED";
    public static final String DELIVERY_FAILED = "FAILED";

    /** The orders handed to this courier, open ones first, then newest. */
    public Task<List<Order>> courierDeliveries(AuthUser user) {
        return Fs.background(() -> {
            AuthUser c = user.requireCourier();
            List<Order> list = Fs.await(db.collection(Fs.ORDERS).whereEqualTo("courierId", c.uid()).get())
                    .toObjects(Order.class);
            list.sort(Comparator.<Order, Boolean>comparing(o -> o.getStatus() != null && o.getStatus().isFinal())
                    .thenComparing(Order::getCourierAssignedAt, Comparator.nullsLast(Comparator.reverseOrder())));
            return list;
        });
    }

    /** The courier reports PICKED_UP, DELIVERED or FAILED (a reason is needed for FAILED). */
    public Task<Void> courierUpdate(AuthUser user, String orderId, String deliveryStatus, String note) {
        return Fs.background(() -> {
            AuthUser c = user.requireCourier();
            String text = Fs.clean(note, 300);
            if (DELIVERY_FAILED.equals(deliveryStatus) && text == null) {
                throw AppException.invalid("Say why it couldn't be delivered");
            }
            if (!DELIVERY_PICKED_UP.equals(deliveryStatus) && !DELIVERY_DELIVERED.equals(deliveryStatus)
                    && !DELIVERY_FAILED.equals(deliveryStatus)) {
                throw AppException.invalid("Unknown delivery step");
            }
            Map<String, Object> changes = new HashMap<>();
            changes.put("deliveryStatus", deliveryStatus);
            changes.put("deliveryNote", text);
            changes.put("deliveryUpdatedAt", FieldValue.serverTimestamp());
            changes.put("updatedAt", FieldValue.serverTimestamp());
            changes.put("updatedBy", c.uid());
            Fs.await(db.collection(Fs.ORDERS).document(orderId).update(changes));
            return null;
        });
    }

    /**
     * The courier picked up the order at the co-op. An accepted order moves to out for delivery in
     * the same save (status history, ORDER_OUT_FOR_DELIVERY record, and a note to the buyer that it is
     * on its way); staff see it live on the website. Otherwise only the delivery step changes.
     */
    public Task<Void> courierPickUp(AuthUser user, String orderId) {
        return Fs.background(() -> {
            AuthUser c = user.requireCourier();
            String name = c.displayName() == null || c.displayName().trim().isEmpty() ? "Courier" : c.displayName().trim();
            DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
            Fs.await(db.runTransaction((Transaction.Function<Void>) tx -> {
                Order order = tx.get(ref).toObject(Order.class);
                if (order == null) {
                    throw AppException.notFound("Order");
                }
                if (!c.uid().equals(order.getCourierId())) {
                    throw AppException.forbidden("This delivery is no longer assigned to you");
                }
                if (order.getStatus() != OrderStatus.ACCEPTED && order.getStatus() != OrderStatus.OUT_FOR_DELIVERY) {
                    throw new AppException(ErrorCode.INVALID_TRANSITION, "This order is not ready for delivery");
                }
                Map<String, Object> changes = new HashMap<>();
                changes.put("deliveryStatus", DELIVERY_PICKED_UP);
                changes.put("deliveryNote", null);
                changes.put("deliveryUpdatedAt", FieldValue.serverTimestamp());
                changes.put("updatedAt", FieldValue.serverTimestamp());
                changes.put("updatedBy", c.uid());
                if (order.getStatus() == OrderStatus.ACCEPTED) {
                    String to = OrderStatus.OUT_FOR_DELIVERY.name();
                    changes.put("status", to);
                    changes.put("dispatchedAt", FieldValue.serverTimestamp());
                    changes.put("statusHistory", FieldValue.arrayUnion(Records.historyEntry(OrderStatus.ACCEPTED.name(),
                            to, c.uid(), name, "COURIER", null)));
                    tx.set(transactionRef(orderId, TransactionType.ORDER_OUT_FOR_DELIVERY), Records.transaction(orderId,
                            order.getOrderNo(), order.getBuyerId(), order.getTotalCentavos(), order.getPaymentMethod().name(),
                            to, order.getPaymentStatus().name(), TransactionType.ORDER_OUT_FOR_DELIVERY,
                            c.uid(), name, "COURIER", null));
                    tx.set(db.collection(Fs.NOTIFICATIONS).document(), Records.notification(order.getBuyerId(), c.uid(),
                            "ORDER_STATUS", "Order " + order.getOrderNo() + ": Out for delivery",
                            "Your order is on its way. " + name + " is delivering it.", orderId));
                }
                tx.update(ref, changes);
                return null;
            }));
            return null;
        });
    }

    /**
     * After "Couldn't deliver", the courier sets out again: back to on the way, attempt number up by
     * one. The last reason stays as the note so the courier and staff can see what happened.
     */
    public Task<Void> courierRetry(AuthUser user, String orderId) {
        return Fs.background(() -> {
            AuthUser c = user.requireCourier();
            DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
            Fs.await(db.runTransaction((Transaction.Function<Void>) tx -> {
                Order order = tx.get(ref).toObject(Order.class);
                if (order == null) {
                    throw AppException.notFound("Order");
                }
                if (!DELIVERY_FAILED.equals(order.getDeliveryStatus())) {
                    throw AppException.invalid("This delivery is not marked as failed");
                }
                Map<String, Object> changes = new HashMap<>();
                changes.put("deliveryStatus", DELIVERY_PICKED_UP);
                changes.put("deliveryAttempt", order.getDeliveryAttempt() + 1);
                changes.put("deliveryUpdatedAt", FieldValue.serverTimestamp());
                changes.put("updatedAt", FieldValue.serverTimestamp());
                changes.put("updatedBy", c.uid());
                tx.update(ref, changes);
                return null;
            }));
            return null;
        });
    }

    /**
     * The courier handed over a cash order and took the money: delivered and paid in one step, with
     * a payment receipt number (PR-…), a PAYMENT_RECEIVED record and a note to the buyer. Also used
     * when the order was marked delivered earlier and the cash is recorded afterwards.
     */
    public Task<Order> courierCashReceived(AuthUser user, String orderId) {
        return Fs.background(() -> {
            AuthUser c = user.requireCourier();
            String name = c.displayName() == null || c.displayName().trim().isEmpty() ? "Courier" : c.displayName().trim();
            Date now = new Date(clock.getAsLong());
            return Fs.await(db.runTransaction((Transaction.Function<Order>) tx -> {
                DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
                Order order = tx.get(ref).toObject(Order.class);
                if (order == null) {
                    throw AppException.notFound("Order");
                }
                if (!c.uid().equals(order.getCourierId())) {
                    throw AppException.forbidden("This delivery is no longer assigned to you");
                }
                if (order.getPaymentMethod() != PaymentMethod.CASH) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is paid online, not in cash.");
                }
                if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already paid");
                }
                if (order.getStatus().isFinal()) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already closed");
                }
                DocumentReference counterRef = db.collection(Fs.COUNTERS).document(DocumentNumbers.counterId("PR", now));
                DocumentSnapshot counter = tx.get(counterRef);
                long n = counter.exists() && counter.getLong("next") != null ? counter.getLong("next") : 1;
                String receiptNo = DocumentNumbers.receiptNo(counterRef.getId(), n);

                Map<String, Object> next = new HashMap<>();
                next.put("next", n + 1);
                next.put("updatedAt", FieldValue.serverTimestamp());
                tx.set(counterRef, next);
                Map<String, Object> fields = new HashMap<>();
                fields.put("deliveryStatus", DELIVERY_DELIVERED);
                fields.put("deliveryNote", null);
                fields.put("deliveryUpdatedAt", FieldValue.serverTimestamp());
                fields.put("paymentStatus", PaymentStatus.PAID.name());
                fields.put("paymentReceiptNo", receiptNo);
                fields.put("paidAt", FieldValue.serverTimestamp());
                fields.put("paidBy", c.uid());
                fields.put("paidByName", name);
                fields.put("updatedBy", c.uid());
                fields.put("updatedAt", FieldValue.serverTimestamp());
                tx.update(ref, fields);
                tx.set(transactionRef(orderId, TransactionType.PAYMENT_RECEIVED), Records.transaction(orderId,
                        order.getOrderNo(), order.getBuyerId(), order.getTotalCentavos(), order.getPaymentMethod().name(),
                        order.getStatus().name(), PaymentStatus.PAID.name(), TransactionType.PAYMENT_RECEIVED,
                        c.uid(), name, "COURIER", "Cash on delivery"));
                tx.set(db.collection(Fs.NOTIFICATIONS).document(), Records.notification(order.getBuyerId(), c.uid(),
                        "PAYMENT", "Payment received", "Our courier received your cash payment for order "
                                + order.getOrderNo() + ". Receipt " + receiptNo + ".", orderId));
                order.setPaymentStatus(PaymentStatus.PAID);
                order.setPaymentReceiptNo(receiptNo);
                order.setPaidByName(name);
                order.setDeliveryStatus(DELIVERY_DELIVERED);
                return order;
            }));
        });
    }

    /** Staff took the cash for a pickup order: paid, with a payment receipt number (PR-…). */
    public Task<Order> cashReceived(AuthUser user, String staffName, String orderId) {
        return Fs.background(() -> {
            AuthUser staff = user.requireStaff();
            Date now = new Date(clock.getAsLong());
            return Fs.await(db.runTransaction((Transaction.Function<Order>) tx -> {
                DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
                Order order = tx.get(ref).toObject(Order.class);
                if (order == null) {
                    throw AppException.notFound("Order");
                }
                if (order.getPaymentMethod() != PaymentMethod.CASH) {
                    throw new AppException(ErrorCode.PAYMENT_STATE,
                            "This order is paid online, not in cash.");
                }
                if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already paid");
                }
                if (order.getStatus().isFinal()) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already closed");
                }
                DocumentReference counterRef = db.collection(Fs.COUNTERS).document(DocumentNumbers.counterId("PR", now));
                DocumentSnapshot counter = tx.get(counterRef);
                long n = counter.exists() && counter.getLong("next") != null ? counter.getLong("next") : 1;
                String receiptNo = DocumentNumbers.receiptNo(counterRef.getId(), n);

                Map<String, Object> next = new HashMap<>();
                next.put("next", n + 1);
                next.put("updatedAt", FieldValue.serverTimestamp());
                tx.set(counterRef, next);
                Map<String, Object> fields = new HashMap<>();
                fields.put("paymentStatus", PaymentStatus.PAID.name());
                fields.put("paymentReceiptNo", receiptNo);
                fields.put("paidAt", FieldValue.serverTimestamp());
                fields.put("paidBy", staff.uid());
                fields.put("paidByName", staffName);
                fields.put("updatedBy", staff.uid());
                fields.put("updatedAt", FieldValue.serverTimestamp());
                tx.update(ref, fields);
                tx.set(transactionRef(orderId, TransactionType.PAYMENT_RECEIVED), Records.transaction(orderId,
                        order.getOrderNo(), order.getBuyerId(), order.getTotalCentavos(), order.getPaymentMethod().name(),
                        order.getStatus().name(), PaymentStatus.PAID.name(), TransactionType.PAYMENT_RECEIVED,
                        staff.uid(), staffName, staff.role().name(), "Cash"));
                tx.set(db.collection(Fs.NOTIFICATIONS).document(), Records.notification(order.getBuyerId(), staff.uid(),
                        "PAYMENT", "Payment received", "We received your cash payment for order " + order.getOrderNo()
                                + ". Receipt " + receiptNo + ".", orderId));
                order.setPaymentStatus(PaymentStatus.PAID);
                order.setPaymentReceiptNo(receiptNo);
                order.setPaidByName(staffName);
                return order;
            }));
        });
    }

    /** The buyer collected a paid order: completed, and each line becomes a farmerSales row. */
    public Task<Order> collected(AuthUser user, String staffName, String orderId) {
        return Fs.background(() -> {
            AuthUser staff = user.requireStaff();
            Date now = new Date(clock.getAsLong());
            return Fs.await(db.runTransaction((Transaction.Function<Order>) tx -> {
                DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
                Order order = tx.get(ref).toObject(Order.class);
                if (order == null) {
                    throw AppException.notFound("Order");
                }
                OrderTransitions.check(order.getStatus(), OrderStatus.COMPLETED, Actor.STAFF, order.getFulfillment());
                if (order.getPaymentStatus() != PaymentStatus.PAID) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, order.getPaymentMethod() == PaymentMethod.CASH
                            ? "Tap Cash received first"
                            : "The online payment isn't confirmed yet.");
                }
                String day = DocumentNumbers.isoDay(now);
                String week = DocumentNumbers.weekStart(now);
                for (String productId : order.getProductIds()) {
                    OrderLine l = order.getItems().get(productId);
                    tx.set(db.collection(Fs.SALES).document(orderId + "_" + productId),
                            Records.saleRow(orderId, order.getOrderNo(), l, order.getShareRateBps(), day, week));
                }
                Map<String, Object> fields = new HashMap<>();
                fields.put("status", OrderStatus.COMPLETED.name());
                fields.put("completedAt", FieldValue.serverTimestamp());
                fields.put("closedAt", FieldValue.serverTimestamp());
                fields.put("statusHistory", FieldValue.arrayUnion(Records.historyEntry(order.getStatus().name(),
                        OrderStatus.COMPLETED.name(), staff.uid(), staffName, staff.role().name(), null)));
                fields.put("updatedBy", staff.uid());
                fields.put("updatedAt", FieldValue.serverTimestamp());
                tx.update(ref, fields);
                tx.set(transactionRef(orderId, TransactionType.ORDER_COMPLETED), Records.transaction(orderId,
                        order.getOrderNo(), order.getBuyerId(), order.getTotalCentavos(), order.getPaymentMethod().name(),
                        OrderStatus.COMPLETED.name(), order.getPaymentStatus().name(), TransactionType.ORDER_COMPLETED,
                        staff.uid(), staffName, staff.role().name(), null));
                tx.set(db.collection(Fs.NOTIFICATIONS).document(), Records.notification(order.getBuyerId(), staff.uid(),
                        "ORDER_STATUS", "Order " + order.getOrderNo() + ": Completed",
                        "Your order is complete. Thank you!", orderId));
                order.setStatus(OrderStatus.COMPLETED);
                return order;
            }));
        });
    }

    // ----------------------------------------------------------------------------------- reads

    /** One order: the buyer's own, or any order for staff. */
    public Task<Order> get(AuthUser user, String orderId) {
        return Fs.background(() -> {
            AuthUser u = user.requireRegistered();
            Order order = Fs.await(db.collection(Fs.ORDERS).document(orderId).get()).toObject(Order.class);
            if (order == null) {
                throw AppException.notFound("Order");
            }
            if (!u.role().isStaff() && !u.uid().equals(order.getBuyerId())
                    && !u.uid().equals(order.getCourierId())) {
                throw AppException.forbidden("This order belongs to someone else");
            }
            return order;
        });
    }

    /** The orders a buyer placed, newest first. Farmers never see orders. */
    public Task<List<Order>> list(AuthUser user, OrderStatus status, int limit) {
        return Fs.background(() -> {
            AuthUser u = user.requireBuyer();
            Query q = db.collection(Fs.ORDERS).whereEqualTo("buyerId", u.uid());
            if (status != null) {
                q = q.whereEqualTo("status", status.name());
            }
            List<Order> list = Fs.await(q.get()).toObjects(Order.class);
            list.sort((a, b) -> Objects.compare(b.getPlacedAt(), a.getPlacedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = clamp(limit);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    /** Every order the buyer placed, by id, so transaction records can show what was bought. */
    public Task<java.util.Map<String, Order>> ordersById(AuthUser user) {
        return Fs.background(() -> {
            java.util.Map<String, Order> byId = new java.util.HashMap<>();
            for (Order o : Fs.await(db.collection(Fs.ORDERS)
                    .whereEqualTo("buyerId", user.requireBuyer().uid())
                    .get()).toObjects(Order.class)) {
                byId.put(o.getId(), o);
            }
            return byId;
        });
    }

    public Task<List<TransactionRecord>> transactions(AuthUser user, int limit) {
        return Fs.background(() -> {
            List<TransactionRecord> list = Fs.await(db.collection(Fs.TRANSACTIONS)
                    .whereEqualTo("buyerId", user.requireBuyer().uid())
                    .get()).toObjects(TransactionRecord.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = limit <= 0 ? 20 : Math.min(limit, MAX_TRANSACTIONS);
            return list.size() > max ? new ArrayList<>(list.subList(0, max)) : list;
        });
    }

    // --------------------------------------------------------------------------------- helpers

    private static String businessName(UserProfile p) {
        if (p.getBusinessName() != null) {
            return p.getBusinessName();
        }
        return p.getBusinessProfile() == null ? null : p.getBusinessProfile().getBusinessName();
    }

    private static int clamp(int limit) {
        return limit <= 0 ? 20 : Math.min(limit, MAX_LIST);
    }

    private DocumentReference settingsRef() {
        return db.collection(Fs.SETTINGS).document("main");
    }

    private DocumentReference product(String productId) {
        return db.collection(Fs.PRODUCTS).document(productId);
    }

    private CollectionReference cartItems(String uid) {
        return db.collection(Fs.CARTS).document(uid).collection(Fs.CART_ITEMS);
    }

    private DocumentReference transactionRef(String orderId, TransactionType type) {
        return db.collection(Fs.TRANSACTIONS).document(DocumentNumbers.transactionId(orderId, type));
    }
}
