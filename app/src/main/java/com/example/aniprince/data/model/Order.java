package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Document orders/{orderId}. One order per farmer: a checkout with three farmers' goods creates
 * three orders sharing a checkoutId. Lines are a map keyed by product id (productIds keeps their
 * order) so the security rules can look a line up directly and check its price and stock.
 */
@IgnoreExtraProperties
public class Order {

    @DocumentId
    private String id;
    private String orderNo;
    private String checkoutId;
    private String buyerId;
    private String buyerName;
    private Role buyerRole;
    private String farmerId;
    private String farmerName;
    private String farmName;
    private List<String> participants = new ArrayList<>();
    private OrderStatus status;
    private FulfillmentMethod fulfillment;
    private DeliveryAddress deliveryAddress;
    private Map<String, OrderLine> items = new LinkedHashMap<>();
    private List<String> productIds = new ArrayList<>();
    private long itemCount;
    private long subtotalCentavos;
    private long deliveryFeeCentavos;
    private long totalCentavos;
    private PaymentMethod paymentMethod;
    private PaymentStatus paymentStatus;
    private String paymentReference;
    /** Set by the HitPay server: "sandbox" or "live". */
    private String hitpayMode;
    private String buyerNote;
    private String rejectReason;
    private String cancelReason;
    private List<StatusChange> statusHistory = new ArrayList<>();
    @ServerTimestamp
    private Timestamp placedAt;
    private Timestamp acceptedAt;
    private Timestamp dispatchedAt;
    private Timestamp completedAt;
    private Timestamp closedAt;
    @ServerTimestamp
    private Timestamp updatedAt;
    private String orderReceiptNo;
    private String buyerPhone;
    private String businessName;
    private String pickupAddress;
    private long shareRateBps;
    private String paymentNote;
    private String paymentReceiptNo;
    // Courier hand-over (staff assign on the website; the courier reports progress in the app).
    // deliveryStatus is text (ASSIGNED, PICKED_UP, DELIVERED, FAILED) so a new value never breaks loading.
    private String courierId;
    private String courierName;
    private String courierPhone;
    private Timestamp courierAssignedAt;
    private String deliveryStatus;
    private String deliveryNote;
    private Timestamp deliveryUpdatedAt;
    // Staff confirmed they got the courier's cash (website), which completes the order.
    private Timestamp cashRemittedAt;
    // Which try this is (missing = 1). Goes up when the courier tries again after FAILED.
    private long deliveryAttempt;
    private Timestamp paidAt;
    private String paidByName;
    private String refundReceiptNo;
    private String refundMethod;
    private String refundReference;
    private Timestamp refundedAt;
    private String updatedBy;

    public Order() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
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

    public String getBuyerName() {
        return buyerName;
    }

    public void setBuyerName(String buyerName) {
        this.buyerName = buyerName;
    }

    public Role getBuyerRole() {
        return buyerRole;
    }

    public void setBuyerRole(Role buyerRole) {
        this.buyerRole = buyerRole;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
    }

    public String getFarmerName() {
        return farmerName;
    }

    public void setFarmerName(String farmerName) {
        this.farmerName = farmerName;
    }

    public String getFarmName() {
        return farmName;
    }

    public void setFarmName(String farmName) {
        this.farmName = farmName;
    }

    public List<String> getParticipants() {
        return participants;
    }

    public void setParticipants(List<String> participants) {
        this.participants = participants;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public FulfillmentMethod getFulfillment() {
        return fulfillment;
    }

    public void setFulfillment(FulfillmentMethod fulfillment) {
        this.fulfillment = fulfillment;
    }

    public DeliveryAddress getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(DeliveryAddress deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public Map<String, OrderLine> getItems() {
        return items;
    }

    public void setItems(Map<String, OrderLine> items) {
        this.items = items;
    }

    public List<String> getProductIds() {
        return productIds;
    }

    public void setProductIds(List<String> productIds) {
        this.productIds = productIds;
    }

    public long getItemCount() {
        return itemCount;
    }

    public void setItemCount(long itemCount) {
        this.itemCount = itemCount;
    }

    public long getSubtotalCentavos() {
        return subtotalCentavos;
    }

    public void setSubtotalCentavos(long subtotalCentavos) {
        this.subtotalCentavos = subtotalCentavos;
    }

    public long getDeliveryFeeCentavos() {
        return deliveryFeeCentavos;
    }

    public void setDeliveryFeeCentavos(long deliveryFeeCentavos) {
        this.deliveryFeeCentavos = deliveryFeeCentavos;
    }

    public long getTotalCentavos() {
        return totalCentavos;
    }

    public void setTotalCentavos(long totalCentavos) {
        this.totalCentavos = totalCentavos;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(PaymentStatus paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public void setPaymentReference(String paymentReference) {
        this.paymentReference = paymentReference;
    }

    public String getHitpayMode() {
        return hitpayMode;
    }

    public void setHitpayMode(String hitpayMode) {
        this.hitpayMode = hitpayMode;
    }

    public String getBuyerNote() {
        return buyerNote;
    }

    public void setBuyerNote(String buyerNote) {
        this.buyerNote = buyerNote;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public void setRejectReason(String rejectReason) {
        this.rejectReason = rejectReason;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public List<StatusChange> getStatusHistory() {
        return statusHistory;
    }

    public void setStatusHistory(List<StatusChange> statusHistory) {
        this.statusHistory = statusHistory;
    }

    public Timestamp getPlacedAt() {
        return placedAt;
    }

    public void setPlacedAt(Timestamp placedAt) {
        this.placedAt = placedAt;
    }

    public Timestamp getAcceptedAt() {
        return acceptedAt;
    }

    public void setAcceptedAt(Timestamp acceptedAt) {
        this.acceptedAt = acceptedAt;
    }

    public Timestamp getDispatchedAt() {
        return dispatchedAt;
    }

    public void setDispatchedAt(Timestamp dispatchedAt) {
        this.dispatchedAt = dispatchedAt;
    }

    public Timestamp getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Timestamp completedAt) {
        this.completedAt = completedAt;
    }

    public Timestamp getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(Timestamp closedAt) {
        this.closedAt = closedAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getOrderReceiptNo() {
        return orderReceiptNo;
    }

    public void setOrderReceiptNo(String orderReceiptNo) {
        this.orderReceiptNo = orderReceiptNo;
    }

    public String getBuyerPhone() {
        return buyerPhone;
    }

    public void setBuyerPhone(String buyerPhone) {
        this.buyerPhone = buyerPhone;
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public void setPickupAddress(String pickupAddress) {
        this.pickupAddress = pickupAddress;
    }

    public long getShareRateBps() {
        return shareRateBps;
    }

    public void setShareRateBps(long shareRateBps) {
        this.shareRateBps = shareRateBps;
    }

    public String getPaymentNote() {
        return paymentNote;
    }

    public void setPaymentNote(String paymentNote) {
        this.paymentNote = paymentNote;
    }

    public String getPaymentReceiptNo() {
        return paymentReceiptNo;
    }

    public void setPaymentReceiptNo(String paymentReceiptNo) {
        this.paymentReceiptNo = paymentReceiptNo;
    }

    public Timestamp getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(Timestamp paidAt) {
        this.paidAt = paidAt;
    }

    public String getPaidByName() {
        return paidByName;
    }

    public void setPaidByName(String paidByName) {
        this.paidByName = paidByName;
    }

    public String getRefundReceiptNo() {
        return refundReceiptNo;
    }

    public void setRefundReceiptNo(String refundReceiptNo) {
        this.refundReceiptNo = refundReceiptNo;
    }

    public String getRefundMethod() {
        return refundMethod;
    }

    public void setRefundMethod(String refundMethod) {
        this.refundMethod = refundMethod;
    }

    public String getRefundReference() {
        return refundReference;
    }

    public void setRefundReference(String refundReference) {
        this.refundReference = refundReference;
    }

    public Timestamp getRefundedAt() {
        return refundedAt;
    }

    public void setRefundedAt(Timestamp refundedAt) {
        this.refundedAt = refundedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public String getCourierId() {
        return courierId;
    }

    public void setCourierId(String courierId) {
        this.courierId = courierId;
    }

    public String getCourierName() {
        return courierName;
    }

    public void setCourierName(String courierName) {
        this.courierName = courierName;
    }

    public String getCourierPhone() {
        return courierPhone;
    }

    public void setCourierPhone(String courierPhone) {
        this.courierPhone = courierPhone;
    }

    public Timestamp getCourierAssignedAt() {
        return courierAssignedAt;
    }

    public void setCourierAssignedAt(Timestamp courierAssignedAt) {
        this.courierAssignedAt = courierAssignedAt;
    }

    public String getDeliveryStatus() {
        return deliveryStatus;
    }

    public void setDeliveryStatus(String deliveryStatus) {
        this.deliveryStatus = deliveryStatus;
    }

    public Timestamp getCashRemittedAt() {
        return cashRemittedAt;
    }

    public void setCashRemittedAt(Timestamp cashRemittedAt) {
        this.cashRemittedAt = cashRemittedAt;
    }

    /** The delivery try in progress, 1 for the first. */
    public long getDeliveryAttempt() {
        return Math.max(1, deliveryAttempt);
    }

    public void setDeliveryAttempt(long deliveryAttempt) {
        this.deliveryAttempt = deliveryAttempt;
    }

    public String getDeliveryNote() {
        return deliveryNote;
    }

    public void setDeliveryNote(String deliveryNote) {
        this.deliveryNote = deliveryNote;
    }

    public Timestamp getDeliveryUpdatedAt() {
        return deliveryUpdatedAt;
    }

    public void setDeliveryUpdatedAt(Timestamp deliveryUpdatedAt) {
        this.deliveryUpdatedAt = deliveryUpdatedAt;
    }
}
