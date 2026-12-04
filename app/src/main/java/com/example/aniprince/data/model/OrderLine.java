package com.example.aniprince.data.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * One product line inside an order. Price and names are frozen at checkout.
 */
@IgnoreExtraProperties
public class OrderLine {

    private String productId;
    private String productName;
    private Category category;
    private Unit unit;
    private long quantityHundredths;
    private long unitPriceCentavos;
    private long lineTotalCentavos;
    private PriceTier priceTier;
    private String farmerId;
    private String farmName;
    private String packContents;
    private String payoutId;

    public OrderLine() {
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

    public PriceTier getPriceTier() {
        return priceTier;
    }

    public void setPriceTier(PriceTier priceTier) {
        this.priceTier = priceTier;
    }

    public String getFarmerId() {
        return farmerId;
    }

    public void setFarmerId(String farmerId) {
        this.farmerId = farmerId;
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

    public String getPayoutId() {
        return payoutId;
    }

    public void setPayoutId(String payoutId) {
        this.payoutId = payoutId;
    }
}
