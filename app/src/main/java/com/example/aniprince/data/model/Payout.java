package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document payouts/{id}: money the co-op pays a farmer for the sales of one period. Written by
 * co-op staff; the farmer only reads it. periodFrom and periodTo are ISO dates (yyyy-MM-dd).
 */
@IgnoreExtraProperties
public class Payout {

    @DocumentId
    private String id;
    private String farmerId;
    private long amountCentavos;
    private PayoutStatus status;
    private String periodFrom;
    private String periodTo;
    private String method;
    private String reference;
    private String note;
    private Timestamp createdAt;
    private Timestamp releasedAt;

    public Payout() {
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

    public long getAmountCentavos() {
        return amountCentavos;
    }

    public void setAmountCentavos(long amountCentavos) {
        this.amountCentavos = amountCentavos;
    }

    public PayoutStatus getStatus() {
        return status;
    }

    public void setStatus(PayoutStatus status) {
        this.status = status;
    }

    public String getPeriodFrom() {
        return periodFrom;
    }

    public void setPeriodFrom(String periodFrom) {
        this.periodFrom = periodFrom;
    }

    public String getPeriodTo() {
        return periodTo;
    }

    public void setPeriodTo(String periodTo) {
        this.periodTo = periodTo;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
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

    public Timestamp getReleasedAt() {
        return releasedAt;
    }

    public void setReleasedAt(Timestamp releasedAt) {
        this.releasedAt = releasedAt;
    }
}
