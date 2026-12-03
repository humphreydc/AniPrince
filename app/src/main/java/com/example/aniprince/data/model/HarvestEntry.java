package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Document products/{productId}/harvests/{harvestId}: one harvest update posted by the farmer.
 * harvestDate is an ISO date string (yyyy-MM-dd).
 */
@IgnoreExtraProperties
public class HarvestEntry {

    @DocumentId
    private String id;
    private String productId;
    private String harvestDate;
    private long quantityHundredths;
    private String note;
    private String recordedBy;
    @ServerTimestamp
    private Timestamp recordedAt;

    public HarvestEntry() {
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

    public String getHarvestDate() {
        return harvestDate;
    }

    public void setHarvestDate(String harvestDate) {
        this.harvestDate = harvestDate;
    }

    public long getQuantityHundredths() {
        return quantityHundredths;
    }

    public void setQuantityHundredths(long quantityHundredths) {
        this.quantityHundredths = quantityHundredths;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getRecordedBy() {
        return recordedBy;
    }

    public void setRecordedBy(String recordedBy) {
        this.recordedBy = recordedBy;
    }

    public Timestamp getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Timestamp recordedAt) {
        this.recordedAt = recordedAt;
    }
}
