package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Document products/{productId}. Quantities are whole hundredths of the unit (250 = 2.50 kg) so
 * the app and the security rules do exact integer math. availableHundredths is what buyers can
 * still order; reservedHundredths is held by PENDING orders. lastOrderId names the order whose
 * write last moved the stock; the rules use it to check the change. Farmer and farm fields are
 * copied here so browsing needs one read.
 */
@IgnoreExtraProperties
public class Product {

    @DocumentId
    private String id;
    private String farmerId;
    private String farmerName;
    private String farmName;
    private String farmMunicipality;
    private String farmProvince;
    private String name;
    private String nameLower;
    private List<String> searchKeywords = new ArrayList<>();
    private String description;
    private Category category;
    private Unit unit;
    private long priceCentavos;
    private Long bulkPriceCentavos;
    private Long bulkMinHundredths;
    private long minOrderHundredths;
    private long availableHundredths;
    private long reservedHundredths;
    private boolean inStock;
    private String harvestDate;
    private List<String> photoUrls = new ArrayList<>();
    private ProductStatus status;
    private String lastOrderId;
    @ServerTimestamp
    private Timestamp createdAt;
    @ServerTimestamp
    private Timestamp updatedAt;
    private String packContents;
    private Long packWeightGrams;
    private Long marketPricePerKgCentavos;
    private String sellByDate;
    private String updatedBy;

    public Product() {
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

    public String getFarmMunicipality() {
        return farmMunicipality;
    }

    public void setFarmMunicipality(String farmMunicipality) {
        this.farmMunicipality = farmMunicipality;
    }

    public String getFarmProvince() {
        return farmProvince;
    }

    public void setFarmProvince(String farmProvince) {
        this.farmProvince = farmProvince;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getNameLower() {
        return nameLower;
    }

    public void setNameLower(String nameLower) {
        this.nameLower = nameLower;
    }

    public List<String> getSearchKeywords() {
        return searchKeywords;
    }

    public void setSearchKeywords(List<String> searchKeywords) {
        this.searchKeywords = searchKeywords;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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

    public long getPriceCentavos() {
        return priceCentavos;
    }

    public void setPriceCentavos(long priceCentavos) {
        this.priceCentavos = priceCentavos;
    }

    public Long getBulkPriceCentavos() {
        return bulkPriceCentavos;
    }

    public void setBulkPriceCentavos(Long bulkPriceCentavos) {
        this.bulkPriceCentavos = bulkPriceCentavos;
    }

    public Long getBulkMinHundredths() {
        return bulkMinHundredths;
    }

    public void setBulkMinHundredths(Long bulkMinHundredths) {
        this.bulkMinHundredths = bulkMinHundredths;
    }

    public long getMinOrderHundredths() {
        return minOrderHundredths;
    }

    public void setMinOrderHundredths(long minOrderHundredths) {
        this.minOrderHundredths = minOrderHundredths;
    }

    public long getAvailableHundredths() {
        return availableHundredths;
    }

    public void setAvailableHundredths(long availableHundredths) {
        this.availableHundredths = availableHundredths;
    }

    public long getReservedHundredths() {
        return reservedHundredths;
    }

    public void setReservedHundredths(long reservedHundredths) {
        this.reservedHundredths = reservedHundredths;
    }

    public boolean isInStock() {
        return inStock;
    }

    public void setInStock(boolean inStock) {
        this.inStock = inStock;
    }

    public String getHarvestDate() {
        return harvestDate;
    }

    public void setHarvestDate(String harvestDate) {
        this.harvestDate = harvestDate;
    }

    public List<String> getPhotoUrls() {
        return photoUrls;
    }

    public void setPhotoUrls(List<String> photoUrls) {
        this.photoUrls = photoUrls;
    }

    public ProductStatus getStatus() {
        return status;
    }

    public void setStatus(ProductStatus status) {
        this.status = status;
    }

    public String getLastOrderId() {
        return lastOrderId;
    }

    public void setLastOrderId(String lastOrderId) {
        this.lastOrderId = lastOrderId;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Timestamp updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getPackContents() {
        return packContents;
    }

    public void setPackContents(String packContents) {
        this.packContents = packContents;
    }

    public Long getPackWeightGrams() {
        return packWeightGrams;
    }

    public void setPackWeightGrams(Long packWeightGrams) {
        this.packWeightGrams = packWeightGrams;
    }

    public Long getMarketPricePerKgCentavos() {
        return marketPricePerKgCentavos;
    }

    public void setMarketPricePerKgCentavos(Long marketPricePerKgCentavos) {
        this.marketPricePerKgCentavos = marketPricePerKgCentavos;
    }

    public String getSellByDate() {
        return sellByDate;
    }

    public void setSellByDate(String sellByDate) {
        this.sellByDate = sellByDate;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }
}
