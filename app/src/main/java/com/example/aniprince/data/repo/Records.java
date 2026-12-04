package com.example.aniprince.data.repo;

import com.example.aniprince.data.domain.CheckoutPlanner.DraftLine;
import com.example.aniprince.data.domain.DocumentNumbers;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.TransactionType;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.Map;

/**
 * Builders for the documents written with every stock or order change. They are plain maps with
 * exactly the fields firestore.rules expect (the rules compare some field lists exactly), and the
 * times the rules compare to request.time are server timestamps.
 * Keep in step with firebase/rules-tests/buyer.js and web/src/api/api.js.
 */
final class Records {

    private Records() {
    }

    /** Stock fields for a product update; lastOrderId tells the rules which order justifies it. */
    static Map<String, Object> stockFields(long available, long reserved, boolean inStock, String orderId, String uid) {
        Map<String, Object> m = new HashMap<>();
        m.put("availableHundredths", available);
        m.put("reservedHundredths", reserved);
        m.put("inStock", inStock);
        m.put("lastOrderId", orderId);
        m.put("updatedBy", uid);
        m.put("updatedAt", FieldValue.serverTimestamp());
        return m;
    }

    /** One order line: the 12 fields the rules allow, prices frozen at checkout. */
    static Map<String, Object> orderLine(DraftLine line) {
        Map<String, Object> m = new HashMap<>();
        m.put("productId", line.product().id());
        m.put("farmerId", line.product().farmerId());
        m.put("farmName", line.product().farmName());
        m.put("productName", line.product().name());
        m.put("category", line.product().category() == null ? null : line.product().category().name());
        m.put("unit", line.product().unit().name());
        m.put("packContents", line.product().packContents());
        m.put("quantityHundredths", line.quantityHundredths());
        m.put("unitPriceCentavos", line.unitPriceCentavos());
        m.put("lineTotalCentavos", line.lineTotalCentavos());
        m.put("priceTier", line.tier().name());
        m.put("payoutId", null);
        return m;
    }

    static Map<String, Object> movement(String productId, String productName, String farmerId, MovementType type,
                                        long qty, String orderId, String orderNo, String reason, String uid) {
        Map<String, Object> m = new HashMap<>();
        m.put("productId", productId);
        m.put("productName", productName);
        m.put("farmerId", farmerId);
        m.put("type", type.name());
        m.put("quantityHundredths", qty);
        m.put("orderId", orderId);
        m.put("orderNo", orderNo);
        m.put("reason", reason);
        m.put("by", uid);
        m.put("at", FieldValue.serverTimestamp());
        return m;
    }

    /**
     * The immutable record of an order event, id {orderId}-{TYPE}. The status and payment status
     * are the order's values after this change.
     */
    static Map<String, Object> transaction(String orderId, String orderNo, String buyerId, long amountCentavos,
                                           String paymentMethod, String statusAfter, String paymentStatusAfter,
                                           TransactionType type, String uid, String byName, String role, String note) {
        Map<String, Object> t = new HashMap<>();
        t.put("txnNo", DocumentNumbers.transactionNo(orderNo, type));
        t.put("type", type.name());
        t.put("orderId", orderId);
        t.put("orderNo", orderNo);
        t.put("buyerId", buyerId);
        t.put("amountCentavos", amountCentavos);
        t.put("paymentMethod", paymentMethod);
        t.put("orderStatusAfter", statusAfter);
        t.put("paymentStatusAfter", paymentStatusAfter);
        t.put("by", uid);
        t.put("byName", byName);
        t.put("role", role);
        t.put("note", note);
        t.put("createdAt", FieldValue.serverTimestamp());
        return t;
    }

    /** History entries live in an array, where server timestamps are not allowed, so "at" is device time. */
    static Map<String, Object> historyEntry(String from, String to, String uid, String byName, String role, String reason) {
        Map<String, Object> m = new HashMap<>();
        m.put("from", from);
        m.put("to", to);
        m.put("at", Timestamp.now());
        m.put("by", uid);
        m.put("byName", byName);
        m.put("role", role);
        m.put("reason", reason);
        return m;
    }

    /** farmerSales/{orderId}_{productId}: one sold line for the farmer, no buyer details. */
    static Map<String, Object> saleRow(String orderId, String orderNo, OrderLine l, long shareRateBps,
                                       String completedDay, String weekStart) {
        long share = (l.getLineTotalCentavos() * shareRateBps + 5000) / 10000;
        Map<String, Object> s = new HashMap<>();
        s.put("orderId", orderId);
        s.put("orderNo", orderNo);
        s.put("productId", l.getProductId());
        s.put("farmerId", l.getFarmerId());
        s.put("farmName", l.getFarmName());
        s.put("productName", l.getProductName());
        s.put("category", l.getCategory() == null ? null : l.getCategory().name());
        s.put("unit", l.getUnit() == null ? null : l.getUnit().name());
        s.put("packContents", l.getPackContents());
        s.put("quantityHundredths", l.getQuantityHundredths());
        s.put("unitPriceCentavos", l.getUnitPriceCentavos());
        s.put("lineTotalCentavos", l.getLineTotalCentavos());
        s.put("saleCentavos", l.getLineTotalCentavos());
        s.put("shareRateBps", shareRateBps);
        s.put("shareCentavos", share);
        s.put("earningCentavos", l.getLineTotalCentavos() - share);
        s.put("completedDay", completedDay);
        s.put("weekStart", weekStart);
        s.put("completedAt", FieldValue.serverTimestamp());
        s.put("soldAt", FieldValue.serverTimestamp());
        s.put("payoutId", null);
        return s;
    }

    static Map<String, Object> notification(String userId, String senderId, String type, String title, String message,
                                            String orderId) {
        Map<String, Object> n = new HashMap<>();
        n.put("userId", userId);
        n.put("recipientId", userId);
        n.put("senderId", senderId);
        n.put("type", type);
        n.put("title", title);
        n.put("message", message);
        n.put("body", message);
        n.put("orderId", orderId);
        n.put("read", false);
        n.put("createdAt", FieldValue.serverTimestamp());
        return n;
    }
}
