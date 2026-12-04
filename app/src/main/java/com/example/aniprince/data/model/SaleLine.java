package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document sales/{orderId-productId}: one product line of a completed order, as the farmer sees it.
 * Co-op staff write it when the order completes; it carries no buyer details on purpose, so a
 * farmer sees what sold and what they earned, never who bought.
 *
 * saleCentavos is what the buyer paid for the goods at the co-op price; earningCentavos is the
 * farmer's share of it after any co-op fee (equal to saleCentavos when the co-op takes no fee).
 */
@IgnoreExtraProperties
public class SaleLine {

    @DocumentId
    private String id;
    private String farmerId;
    private String productId;
    private String productName;
    private Category category;
    private Unit unit;
    private long quantityHundredths;
    private long saleCentavos;
    private long earningCentavos;
    private Timestamp soldAt;
    private String orderNo;
    private String farmName;
    private String packContents;
    private long unitPriceCentavos;
    private long lineTotalCentavos;
    private long shareRateBps;
    private long shareCentavos;
    private String completedDay;
    private String weekStart;
    private Timestamp completedAt;
    private String payoutId;

    public SaleLine() {
        // Required by the Firestore object mapper.
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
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

    public long getQuantityHundredths() {
        return quantityHundredths;
    }

    public void setQuantityHundredths(long quantityHundredths) {
        this.quantityHundredths = quantityHundredths;
    }

    public long getSaleCentavos() {
        return saleCentavos;
    }

    public void setSaleCentavos(long saleCentavos) {
        this.saleCentavos = saleCentavos;
    }

    public long getEarningCentavos() {
        return earningCentavos;
    }

    public void setEarningCentavos(long earningCentavos) {
        this.earningCentavos = earningCentavos;
    }

    public Timestamp getSoldAt() {
        return soldAt;
    }

    public void setSoldAt(Timestamp soldAt) {
        this.soldAt = soldAt;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public String getFarmName() {
        return farmName;
    }

    public void setFarmName(String farmName) {
        this.farmName = farmName;
    }

    public String getPackContents() {
        return packContents;
    }

    public void setPackContents(String packContents) {
        this.packContents = packContents;
    }

    public long getUnitPriceCentavos() {
        return unitPriceCentavos;
    }

    public void setUnitPriceCentavos(long unitPriceCentavos) {
        this.unitPriceCentavos = unitPriceCentavos;
    }

    public long getLineTotalCentavos() {
        return lineTotalCentavos;
    }

    public void setLineTotalCentavos(long lineTotalCentavos) {
        this.lineTotalCentavos = lineTotalCentavos;
    }

    public long getShareRateBps() {
        return shareRateBps;
    }

    public void setShareRateBps(long shareRateBps) {
        this.shareRateBps = shareRateBps;
    }

    public long getShareCentavos() {
        return shareCentavos;
    }

    public void setShareCentavos(long shareCentavos) {
        this.shareCentavos = shareCentavos;
    }

    public String getCompletedDay() {
        return completedDay;
    }

    public void setCompletedDay(String completedDay) {
        this.completedDay = completedDay;
    }

    public String getWeekStart() {
        return weekStart;
    }

    public void setWeekStart(String weekStart) {
        this.weekStart = weekStart;
    }

    public Timestamp getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Timestamp completedAt) {
        this.completedAt = completedAt;
    }

    public String getPayoutId() {
        return payoutId;
    }

    public void setPayoutId(String payoutId) {
        this.payoutId = payoutId;
    }
}
