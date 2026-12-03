package com.example.aniprince.data.repo;

import com.example.aniprince.data.domain.DocumentNumbers;
import com.example.aniprince.data.domain.StockLevel;
import com.example.aniprince.data.model.Actor;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Notification;
import com.example.aniprince.data.model.NotificationType;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.StatusChange;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.model.TransactionType;
import com.google.firebase.firestore.FieldValue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builders for the documents written alongside every stock or order change. Timestamps the rules
 * compare to request.time are left null so Firestore fills them with the server time.
 */
final class Records {

    private Records() {
    }

    /**
     * Stock fields for a product update. lastOrderId tells the rules which order justifies it.
     * Archived products are never "in stock", even when stock comes back to them.
     */
    static Map<String, Object> stockFields(StockLevel s, String lastOrderId, boolean active) {
        Map<String, Object> m = new HashMap<>();
        m.put("availableHundredths", s.available());
        m.put("reservedHundredths", s.reserved());
        m.put("inStock", active && s.inStock());
        m.put("lastOrderId", lastOrderId);
        m.put("updatedAt", FieldValue.serverTimestamp());
        return m;
    }

    static InventoryMovement movement(Product p, MovementType type, long qty, StockLevel after, String orderId,
                                      String harvestId, String actorUid, String reason) {
        InventoryMovement m = new InventoryMovement();
        m.setProductId(p.getId());
        m.setProductName(p.getName());
        m.setFarmerId(p.getFarmerId());
        m.setCategory(p.getCategory());
        m.setUnit(p.getUnit());
        m.setType(type);
        m.setQuantityHundredths(qty);
        m.setAvailableAfterHundredths(after.available());
        m.setReservedAfterHundredths(after.reserved());
        m.setOrderId(orderId);
        m.setHarvestId(harvestId);
        m.setActorUid(actorUid);
        m.setReason(reason);
        return m;
    }

    static TransactionRecord transaction(Order o, TransactionType type, String actorUid, Actor actor, String note) {
        TransactionRecord t = new TransactionRecord();
        t.setTxnNo(DocumentNumbers.transactionNo(o.getOrderNo(), type));
        t.setType(type);
        t.setOrderId(o.getId());
        t.setOrderNo(o.getOrderNo());
        t.setCheckoutId(o.getCheckoutId());
        t.setBuyerId(o.getBuyerId());
        t.setFarmerId(o.getFarmerId());
        t.setParticipants(List.of(o.getBuyerId(), o.getFarmerId()));
        t.setAmountCentavos(o.getTotalCentavos());
        t.setPaymentMethod(o.getPaymentMethod());
        t.setPaymentStatusAfter(o.getPaymentStatus());
        t.setOrderStatusAfter(o.getStatus());
        t.setActorUid(actorUid);
        t.setActor(actor);
        t.setNote(note);
        return t;
    }

    static Notification notification(String userId, String senderId, NotificationType type, String title,
                                     String message, String orderId) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setSenderId(senderId);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setOrderId(orderId);
        n.setRead(false);
        return n;
    }

    /** History entries live in an array, where server timestamps are not allowed, so "at" is device time. */
    static Map<String, Object> historyEntry(StatusChange c) {
        Map<String, Object> m = new HashMap<>();
        m.put("from", c.getFrom() == null ? null : c.getFrom().name());
        m.put("to", c.getTo().name());
        m.put("at", c.getAt());
        m.put("actorUid", c.getActorUid());
        m.put("actor", c.getActor().name());
        m.put("note", c.getNote());
        return m;
    }
}
