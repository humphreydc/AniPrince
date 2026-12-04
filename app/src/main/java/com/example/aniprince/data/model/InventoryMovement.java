package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document inventoryMovements/{id}: append-only stock ledger used for inventory movement
 * analytics.
 */
@IgnoreExtraProperties
public class InventoryMovement {

    @DocumentId
    private String id;
    private String productId;
    private String productName;
    private String farmerId;
    private Category category;
    private Unit unit;
    private MovementType type;
    private long quantityHundredths;
    private long availableAfterHundredths;
    private long reservedAfterHundredths;
    private String orderId;
    private String harvestId;
    private String actorUid;
    private String reason;
    @ServerTimestamp
    private Timestamp createdAt;
    private String by;
    private Timestamp at;
    private String orderNo;

    public InventoryMovement() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public Unit getUnit() {
        return unit;
    }

    public void setUnit(Unit unit) {
        this.unit = unit;
    }

    public MovementType getType() {
        return type;
    }

    public void setType(MovementType type) {
        this.type = type;
    }

    public long getQuantityHundredths() {
        return quantityHundredths;
    }

    public void setQuantityHundredths(long quantityHundredths) {
        this.quantityHundredths = quantityHundredths;
    }

    public long getAvailableAfterHundredths() {
        return availableAfterHundredths;
    }

    public void setAvailableAfterHundredths(long availableAfterHundredths) {
        this.availableAfterHundredths = availableAfterHundredths;
    }

    public long getReservedAfterHundredths() {
        return reservedAfterHundredths;
    }

    public void setReservedAfterHundredths(long reservedAfterHundredths) {
        this.reservedAfterHundredths = reservedAfterHundredths;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getHarvestId() {
        return harvestId;
    }

    public void setHarvestId(String harvestId) {
        this.harvestId = harvestId;
    }

    public String getActorUid() {
        return actorUid;
    }

    public void setActorUid(String actorUid) {
        this.actorUid = actorUid;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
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

    public Timestamp getAt() {
        return at;
    }

    public void setAt(Timestamp at) {
        this.at = at;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }
}
