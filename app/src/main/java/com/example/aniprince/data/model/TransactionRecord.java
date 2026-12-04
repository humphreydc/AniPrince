package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Document transactions/{orderId}-{type}. Immutable: the rules allow creating it only in the same
 * write as the order change it records, and never allow updates or deletes. The id makes a second
 * record of the same type for the same order impossible.
 */
@IgnoreExtraProperties
public class TransactionRecord {

    @DocumentId
    private String id;
    private String txnNo;
    private TransactionType type;
    private String orderId;
    private String orderNo;
    private String checkoutId;
    private String buyerId;
    private String farmerId;
    private List<String> participants = new ArrayList<>();
    private long amountCentavos;
    private PaymentMethod paymentMethod;
    private PaymentStatus paymentStatusAfter;
    private OrderStatus orderStatusAfter;
    private String actorUid;
    private Actor actor;
    private String note;
    @ServerTimestamp
    private Timestamp createdAt;
    private String by;
    private String byName;
    private String role;

    public TransactionRecord() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTxnNo() {
        return txnNo;
    }

    public void setTxnNo(String txnNo) {
        this.txnNo = txnNo;
    }

    public TransactionType getType() {
        return type;
    }

    public void setType(TransactionType type) {
        this.type = type;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public String getCheckoutId() {
        return checkoutId;
    }

    public void setCheckoutId(String checkoutId) {
        this.checkoutId = checkoutId;
    }

    public String getBuyerId() {
        return buyerId;
    }

    public void setBuyerId(String buyerId) {
        this.buyerId = buyerId;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
    }

    public List<String> getParticipants() {
        return participants;
    }

    public void setParticipants(List<String> participants) {
        this.participants = participants;
    }

    public long getAmountCentavos() {
        return amountCentavos;
    }

    public void setAmountCentavos(long amountCentavos) {
        this.amountCentavos = amountCentavos;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public PaymentStatus getPaymentStatusAfter() {
        return paymentStatusAfter;
    }

    public void setPaymentStatusAfter(PaymentStatus paymentStatusAfter) {
        this.paymentStatusAfter = paymentStatusAfter;
    }

    public OrderStatus getOrderStatusAfter() {
        return orderStatusAfter;
    }

    public void setOrderStatusAfter(OrderStatus orderStatusAfter) {
        this.orderStatusAfter = orderStatusAfter;
    }

    public String getActorUid() {
        return actorUid;
    }

    public void setActorUid(String actorUid) {
        this.actorUid = actorUid;
    }

    public Actor getActor() {
        return actor;
    }

    public void setActor(Actor actor) {
        this.actor = actor;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public String getBy() {
        return by;
    }

    public void setBy(String by) {
        this.by = by;
    }

    public String getByName() {
        return byName;
    }

    public void setByName(String byName) {
        this.byName = byName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}
