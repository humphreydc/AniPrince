package com.example.aniprince.data.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

/** One product's total on a payout slip (payouts/{id}.lines), written by the association's website. */
@IgnoreExtraProperties
public class PayoutLine {

    private String productId;
    private String productName;
    private Unit unit;
    private long quantityHundredths;
    private long salesCentavos;
    private long shareCentavos;

    public PayoutLine() {
        // Required by the Firestore object mapper.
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

    public long getSalesCentavos() {
        return salesCentavos;
    }

    public void setSalesCentavos(long salesCentavos) {
        this.salesCentavos = salesCentavos;
    }

    public long getShareCentavos() {
        return shareCentavos;
    }

    public void setShareCentavos(long shareCentavos) {
        this.shareCentavos = shareCentavos;
    }
}
