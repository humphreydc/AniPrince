package com.example.aniprince.data.repo;

import com.example.aniprince.data.AuthUser;
import com.example.aniprince.data.Commands;
import com.example.aniprince.data.Fs;
import com.example.aniprince.data.domain.AppRules;
import com.example.aniprince.data.domain.CartLine;
import com.example.aniprince.data.domain.CheckoutPlanner;
import com.example.aniprince.data.domain.CheckoutPlanner.DraftLine;
import com.example.aniprince.data.domain.CheckoutPlanner.OrderDraft;
import com.example.aniprince.data.domain.DocumentNumbers;
import com.example.aniprince.data.domain.OrderTransitions;
import com.example.aniprince.data.domain.OrderTransitions.StockEffect;
import com.example.aniprince.data.domain.ProductSnapshot;
import com.example.aniprince.data.domain.StockLevel;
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
import com.example.aniprince.data.model.PaymentStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.StatusChange;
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
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.Transaction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.LongSupplier;

/**
 * Checkout, stock reservation and every order status change, run on the phone as Firestore
 * transactions. Each transaction reads the order and its products, applies the rules in the
 * domain package, then writes the order, the product stock, the inventory log and the
 * transaction record together, or writes nothing. firestore.rules re-checks every one of those
 * writes, so a modified app still cannot change a price, skip a stock update or move an order it
 * does not own.
 *
 * Only buyers use this in the app: they check out, cancel a pending order, confirm a delivery and
 * send e-wallet references. Co-op staff accept, dispatch, complete and confirm payments from the
 * co-op website, and send the notifications. Farmers never read orders.
 */
public class OrderRepository {

    private static final int MAX_LIST = 100;

    /** The transaction record a payment action writes, or null for none. */
    private record PaymentOutcome(TransactionType txnType) {
    }

    private final FirebaseFirestore db;
    private final LongSupplier clock;

    public OrderRepository() {
        this(FirebaseFirestore.getInstance(), System::currentTimeMillis);
    }

    public OrderRepository(FirebaseFirestore db, LongSupplier clock) {
        this.db = db;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------- checkout

    /**
     * Places one order per farmer from the cart (or the selected products in it). Each order is
     * its own transaction: if one farmer's stock ran out a moment ago, the other farmers' orders
     * still go through and the result lists what failed.
     */
    public Task<Commands.CheckoutResult> checkout(AuthUser user, Commands.Checkout cmd) {
        return Fs.background(() -> checkoutNow(user, cmd));
    }

    Commands.CheckoutResult checkoutNow(AuthUser user, Commands.Checkout cmd) {
        AuthUser buyer = user.requireBuyer();
        if (cmd == null || cmd.fulfillment() == null) {
            throw AppException.invalid("Choose delivery or pickup");
        }
        if (cmd.paymentMethod() == null) {
            throw AppException.invalid("Choose a payment method");
        }
        if (!cmd.paymentMethod().fits(cmd.fulfillment())) {
            throw AppException.invalid(cmd.paymentMethod() + " cannot be used with " + cmd.fulfillment());
        }
        String note = Fs.clean(cmd.note(), 300);
        Set<String> selected = cmd.productIds() == null || cmd.productIds().isEmpty()
                ? null : Set.copyOf(cmd.productIds());

        DocumentReference userRef = db.collection(Fs.USERS).document(buyer.uid());
        UserProfile profile = Fs.await(userRef.get()).toObject(UserProfile.class);
        if (profile == null) {
            throw AppException.forbidden("Finish registration first");
        }
        if (profile.getRole() != buyer.role()) {
            throw AppException.forbidden("Your account role changed; sign in again");
        }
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
        // Prices and stock are read again inside each transaction.
        List<CartLine> lines = new ArrayList<>();
        for (QueryDocumentSnapshot d : Fs.await(cartItems(buyer.uid()).get())) {
            if (selected == null || selected.contains(d.getId())) {
                CartItem item = d.toObject(CartItem.class);
                lines.add(new CartLine(d.getId(), item.getQuantityHundredths()));
            }
        }
        Map<String, ProductSnapshot> preview = new HashMap<>();
        for (CartLine line : lines) {
            try {
                Product p = Fs.await(product(line.productId()).get()).toObject(Product.class);
                if (p != null) {
                    preview.put(line.productId(), ProductSnapshot.of(p));
                }
            } catch (RuntimeException unreadable) {
                // Archived products cannot be read by buyers; the planner reports them as unavailable.
            }
        }
        List<OrderDraft> plan = CheckoutPlanner.plan(buyer.uid(), buyer.role(), lines, preview, cmd.fulfillment());

        String checkoutId = db.collection(Fs.ORDERS).document().getId();
        String buyerName = displayName(profile);
        List<Commands.PlacedOrder> placed = new ArrayList<>();
        List<String> failures = new ArrayList<>();
        long grandTotal = 0;
        for (OrderDraft group : plan) {
            List<CartLine> groupLines = new ArrayList<>();
            for (DraftLine l : group.lines()) {
                groupLines.add(new CartLine(l.product().id(), l.quantityHundredths()));
            }
            try {
                Commands.PlacedOrder po = Fs.await(placeOrder(buyer, groupLines, cmd, address, note, buyerName, checkoutId));
                placed.add(po);
                grandTotal = Math.addExact(grandTotal, po.totalCentavos());
            } catch (AppException e) {
                failures.add(group.farmName() + ": " + e.getMessage());
            }
        }
        if (placed.isEmpty()) {
            throw new AppException(ErrorCode.INSUFFICIENT_STOCK, String.join("\n", failures));
        }
        return new Commands.CheckoutResult(checkoutId, placed, grandTotal, failures);
    }

    private Task<Commands.PlacedOrder> placeOrder(AuthUser buyer, List<CartLine> lines, Commands.Checkout cmd,
                                                  DeliveryAddress address, String note, String buyerName,
                                                  String checkoutId) {
        return db.runTransaction((Transaction.Function<Commands.PlacedOrder>) tx -> {
            // Reads.
            Map<String, Product> products = new HashMap<>();
            Map<String, ProductSnapshot> snapshots = new HashMap<>();
            for (CartLine line : lines) {
                DocumentSnapshot s = tx.get(product(line.productId()));
                Product p = s.toObject(Product.class);
                if (p != null) {
                    products.put(s.getId(), p);
                    snapshots.put(s.getId(), ProductSnapshot.of(p));
                }
            }
            OrderDraft draft = CheckoutPlanner.plan(buyer.uid(), buyer.role(), lines, snapshots, cmd.fulfillment()).get(0);

            // Writes.
            DocumentReference orderRef = db.collection(Fs.ORDERS).document();
            Order order = new Order();
            order.setId(orderRef.getId());
            order.setOrderNo(DocumentNumbers.orderNo(orderRef.getId(), new Date(clock.getAsLong())));
            order.setCheckoutId(checkoutId);
            order.setBuyerId(buyer.uid());
            order.setBuyerName(buyerName);
            order.setBuyerRole(buyer.role());
            order.setFarmerId(draft.farmerId());
            order.setFarmerName(draft.farmerName());
            order.setFarmName(draft.farmName());
            order.setParticipants(List.of(buyer.uid(), draft.farmerId()));
            order.setStatus(OrderStatus.PENDING);
            order.setFulfillment(cmd.fulfillment());
            order.setDeliveryAddress(address);
            order.setSubtotalCentavos(draft.subtotalCentavos());
            order.setDeliveryFeeCentavos(draft.deliveryFeeCentavos());
            order.setTotalCentavos(draft.totalCentavos());
            order.setPaymentMethod(cmd.paymentMethod());
            order.setPaymentStatus(PaymentStatus.UNPAID);
            order.setBuyerNote(note);
            order.getStatusHistory().add(change(null, OrderStatus.PENDING, buyer.uid(), Actor.BUYER, null));

            for (DraftLine line : draft.lines()) {
                Product p = products.get(line.product().id());
                StockLevel after = line.product().stock().reserve(line.quantityHundredths(), p.getName());
                tx.update(product(p.getId()), Records.stockFields(after, order.getId(), true));
                tx.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(p, MovementType.RESERVE,
                        line.quantityHundredths(), after, order.getId(), null, buyer.uid(), null));
                order.getItems().put(p.getId(), toOrderLine(line));
                order.getProductIds().add(p.getId());
                tx.delete(cartItems(buyer.uid()).document(p.getId()));
            }
            order.setItemCount(order.getProductIds().size());

            tx.set(orderRef, order);
            tx.set(transactionRef(order, TransactionType.ORDER_PLACED),
                    Records.transaction(order, TransactionType.ORDER_PLACED, buyer.uid(), Actor.BUYER, null));
            return new Commands.PlacedOrder(order.getId(), order.getOrderNo(), order.getFarmName(),
                    order.getTotalCentavos());
        });
    }

    // ------------------------------------------------------------------------- status changes

    /** Buyer cancels while PENDING; the reserved stock goes back on sale. */
    public Task<Order> cancel(AuthUser user, String orderId, String reason) {
        return Fs.background(() -> Fs.await(transition(orderId, user.requireBuyer(), o -> OrderStatus.CANCELLED,
                Fs.clean(reason, 300), false)));
    }

    /** Buyer confirms a delivery arrived. Cash payments are recorded as received now. */
    public Task<Order> complete(AuthUser user, String orderId) {
        return Fs.background(() -> Fs.await(transition(orderId, user.requireBuyer(), o -> OrderStatus.COMPLETED, null, false)));
    }

    /**
     * There is no server, so the app does the 24-hour auto-cancel: call this when a buyer opens
     * their orders. It cancels their PENDING orders older than 24 hours, which releases the
     * reserved stock.
     */
    public Task<Integer> cancelOverdueOrders(AuthUser user) {
        return Fs.background(() -> {
            AuthUser u = user.requireBuyer();
            long cutoff = clock.getAsLong() - AppRules.PENDING_EXPIRY_MILLIS;
            List<DocumentSnapshot> pending = Fs.await(db.collection(Fs.ORDERS)
                    .whereEqualTo("buyerId", u.uid())
                    .whereEqualTo("status", OrderStatus.PENDING.name())
                    .get()).getDocuments();
            int cancelled = 0;
            for (DocumentSnapshot d : pending) {
                Timestamp placedAt = d.getTimestamp("placedAt");
                if (placedAt == null || placedAt.toDate().getTime() > cutoff) {
                    continue;
                }
                try {
                    Fs.await(transition(d.getId(), u, o -> OrderStatus.CANCELLED,
                            "The co-op did not confirm it within 24 hours", true));
                    cancelled++;
                } catch (AppException e) {
                    if (e.code() != ErrorCode.INVALID_TRANSITION) {
                        throw e;
                    }
                }
            }
            return cancelled;
        });
    }

    /** The one place an order changes status. */
    private Task<Order> transition(String orderId, AuthUser user, Function<Order, OrderStatus> targetOf, String reason,
                                   boolean overdueCancel) {
        return db.runTransaction((Transaction.Function<Order>) tx -> {
            DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
            DocumentSnapshot snap = tx.get(ref);
            Order order = snap.toObject(Order.class);
            if (order == null) {
                throw AppException.notFound("Order");
            }
            Actor actor;
            if (overdueCancel) {
                participantOf(order, user);
                if (order.getPlacedAt() == null
                        || clock.getAsLong() - order.getPlacedAt().toDate().getTime() <= AppRules.PENDING_EXPIRY_MILLIS) {
                    throw new AppException(ErrorCode.INVALID_TRANSITION, "This order is not overdue yet");
                }
                actor = Actor.SYSTEM;
            } else {
                actor = participantOf(order, user);
            }
            OrderStatus from = order.getStatus();
            OrderStatus to = targetOf.apply(order);

            OrderTransitions.check(from, to, actor, order.getFulfillment());
            if (OrderTransitions.needsReason(to) && reason == null) {
                throw AppException.invalid("Give a reason");
            }
            if (to == OrderStatus.COMPLETED && !order.getPaymentMethod().isCash()
                    && order.getPaymentStatus() != PaymentStatus.PAID) {
                throw new AppException(ErrorCode.PAYMENT_STATE,
                        "Confirm the " + order.getPaymentMethod() + " payment before completing the order");
            }
            StockEffect effect = OrderTransitions.stockEffect(from, to);
            Map<String, Product> products = effect == StockEffect.NONE ? Map.of() : readProducts(tx, order);

            // Writes.
            if (effect != StockEffect.NONE) {
                for (String productId : order.getProductIds()) {
                    Product p = products.get(productId);
                    if (p == null) {
                        throw new AppException(ErrorCode.STOCK_INCONSISTENT, "A product in this order is missing");
                    }
                    long qty = order.getItems().get(productId).getQuantityHundredths();
                    StockLevel before = new StockLevel(p.getAvailableHundredths(), p.getReservedHundredths());
                    StockLevel after = switch (effect) {
                        case COMMIT_SALE -> before.commitSale(qty);
                        case RELEASE -> before.release(qty);
                        case RETURN_TO_STOCK -> before.restock(qty);
                        case NONE -> before;
                    };
                    MovementType type = switch (effect) {
                        case COMMIT_SALE -> MovementType.SALE;
                        case RELEASE -> MovementType.RELEASE;
                        default -> MovementType.RETURN_IN;
                    };
                    tx.update(product(productId), Records.stockFields(after, order.getId(),
                            p.getStatus() == ProductStatus.ACTIVE));
                    tx.set(db.collection(Fs.MOVEMENTS).document(), Records.movement(p, type, qty, after, order.getId(),
                            null, user.uid(), reason));
                }
            }

            Timestamp now = new Timestamp(new Date(clock.getAsLong()));
            Map<String, Object> fields = new HashMap<>();
            boolean cashReceived = false;
            order.setStatus(to);
            fields.put("status", to.name());
            switch (to) {
                case ACCEPTED -> fields.put("acceptedAt", now);
                case OUT_FOR_DELIVERY, READY_FOR_PICKUP -> fields.put("dispatchedAt", now);
                case REJECTED -> {
                    fields.put("rejectReason", reason);
                    fields.put("closedAt", now);
                }
                case CANCELLED -> {
                    fields.put("cancelReason", reason);
                    fields.put("closedAt", now);
                }
                case COMPLETED -> {
                    fields.put("completedAt", now);
                    fields.put("closedAt", now);
                    if (order.getPaymentMethod().isCash() && order.getPaymentStatus() == PaymentStatus.UNPAID) {
                        order.setPaymentStatus(PaymentStatus.PAID);
                        fields.put("paymentStatus", PaymentStatus.PAID.name());
                        cashReceived = true;
                    }
                }
                default -> {
                    // PENDING is never a target.
                }
            }
            if ((to == OrderStatus.REJECTED || to == OrderStatus.CANCELLED)
                    && (order.getPaymentStatus() == PaymentStatus.PAID
                    || order.getPaymentStatus() == PaymentStatus.FOR_VERIFICATION)) {
                order.setPaymentStatus(PaymentStatus.REFUND_PENDING);
                fields.put("paymentStatus", PaymentStatus.REFUND_PENDING.name());
            }
            StatusChange entry = change(from, to, user.uid(), actor, reason);
            order.getStatusHistory().add(entry);
            fields.put("statusHistory", FieldValue.arrayUnion(Records.historyEntry(entry)));
            fields.put("updatedAt", FieldValue.serverTimestamp());
            tx.update(ref, fields);

            TransactionType record = OrderTransitions.recordFor(to);
            if (record != null) {
                tx.set(transactionRef(order, record), Records.transaction(order, record, user.uid(), actor, reason));
            }
            if (cashReceived) {
                tx.set(transactionRef(order, TransactionType.PAYMENT_RECEIVED), Records.transaction(order,
                        TransactionType.PAYMENT_RECEIVED, user.uid(), actor, "Cash collected"));
            }
            return order;
        });
    }

    // -------------------------------------------------------------------------------- payments

    /** Buyer reports a GCash, Maya or bank payment; co-op staff then check it and confirm. */
    public Task<Order> submitPaymentReference(AuthUser user, String orderId, String reference) {
        return Fs.background(() -> {
            String ref = Fs.required(reference, 60, "Payment reference");
            return Fs.await(changePayment(orderId, user.requireBuyer(), Actor.BUYER, order -> {
                if (order.getPaymentMethod().isCash()) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "Cash orders are paid on delivery or pickup");
                }
                if (order.getStatus().isFinal()) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already closed");
                }
                if (order.getPaymentStatus() != PaymentStatus.UNPAID
                        && order.getPaymentStatus() != PaymentStatus.FOR_VERIFICATION) {
                    throw new AppException(ErrorCode.PAYMENT_STATE, "This order is already paid");
                }
                order.setPaymentStatus(PaymentStatus.FOR_VERIFICATION);
                order.setPaymentReference(ref);
                return new PaymentOutcome(null);
            }));
        });
    }

    private Task<Order> changePayment(String orderId, AuthUser user, Actor expected,
                                      Function<Order, PaymentOutcome> change) {
        return db.runTransaction((Transaction.Function<Order>) tx -> {
            DocumentReference ref = db.collection(Fs.ORDERS).document(orderId);
            Order order = tx.get(ref).toObject(Order.class);
            if (order == null) {
                throw AppException.notFound("Order");
            }
            if (participantOf(order, user) != expected) {
                throw AppException.forbidden("Only the order's " + expected.name().toLowerCase() + " can do this");
            }
            PaymentOutcome outcome = change.apply(order);
            Map<String, Object> fields = new HashMap<>();
            fields.put("paymentStatus", order.getPaymentStatus().name());
            fields.put("paymentReference", order.getPaymentReference());
            fields.put("updatedAt", FieldValue.serverTimestamp());
            tx.update(ref, fields);
            if (outcome.txnType() != null) {
                tx.set(transactionRef(order, outcome.txnType()), Records.transaction(order, outcome.txnType(),
                        user.uid(), expected, order.getPaymentReference()));
            }
            return order;
        });
    }

    // ----------------------------------------------------------------------------------- reads

    public Task<Order> get(AuthUser user, String orderId) {
        return Fs.background(() -> {
            Order order = Fs.await(db.collection(Fs.ORDERS).document(orderId).get()).toObject(Order.class);
            if (order == null) {
                throw AppException.notFound("Order");
            }
            participantOf(order, user.requireBuyer());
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

    public Task<List<TransactionRecord>> transactions(AuthUser user, int limit) {
        return Fs.background(() -> {
            List<TransactionRecord> list = Fs.await(db.collection(Fs.TRANSACTIONS)
                    .whereEqualTo("buyerId", user.requireBuyer().uid())
                    .get()).toObjects(TransactionRecord.class);
            list.sort((a, b) -> Objects.compare(b.getCreatedAt(), a.getCreatedAt(), Comparator.nullsLast(Comparator.naturalOrder())));
            int max = clamp(limit);
            return list.size() > max ? list.subList(0, max) : list;
        });
    }

    // --------------------------------------------------------------------------------- helpers

    private Map<String, Product> readProducts(Transaction tx, Order order) throws FirebaseFirestoreException {
        Map<String, Product> out = new LinkedHashMap<>();
        for (String productId : order.getProductIds()) {
            Product p = tx.get(product(productId)).toObject(Product.class);
            if (p != null) {
                out.put(productId, p);
            }
        }
        return out;
    }

    private static Actor participantOf(Order order, AuthUser user) {
        if (user.uid().equals(order.getBuyerId()) && user.role() != null && user.role().isBuyer()) {
            return Actor.BUYER;
        }
        throw AppException.forbidden("This order belongs to someone else");
    }

    private static StatusChange change(OrderStatus from, OrderStatus to, String actorUid, Actor actor, String note) {
        StatusChange c = new StatusChange();
        c.setFrom(from);
        c.setTo(to);
        c.setActorUid(actorUid);
        c.setActor(actor);
        c.setNote(note);
        c.setAt(Timestamp.now());
        return c;
    }

    private static OrderLine toOrderLine(DraftLine line) {
        OrderLine l = new OrderLine();
        l.setProductId(line.product().id());
        l.setProductName(line.product().name());
        l.setCategory(line.product().category());
        l.setUnit(line.product().unit());
        l.setQuantityHundredths(line.quantityHundredths());
        l.setUnitPriceCentavos(line.unitPriceCentavos());
        l.setLineTotalCentavos(line.lineTotalCentavos());
        l.setPriceTier(line.tier());
        return l;
    }

    private static String displayName(UserProfile profile) {
        if (profile.getRole() == Role.BUSINESS_BUYER && profile.getBusinessProfile() != null
                && profile.getBusinessProfile().getBusinessName() != null) {
            return profile.getBusinessProfile().getBusinessName();
        }
        return profile.getFullName();
    }

    private static int clamp(int limit) {
        return limit <= 0 ? 20 : Math.min(limit, MAX_LIST);
    }

    private DocumentReference product(String productId) {
        return db.collection(Fs.PRODUCTS).document(productId);
    }

    private CollectionReference cartItems(String uid) {
        return db.collection(Fs.CARTS).document(uid).collection(Fs.CART_ITEMS);
    }

    private DocumentReference transactionRef(Order order, TransactionType type) {
        return db.collection(Fs.TRANSACTIONS).document(DocumentNumbers.transactionId(order.getId(), type));
    }
}
