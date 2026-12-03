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
}
