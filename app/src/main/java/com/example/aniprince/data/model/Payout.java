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
    private String slipNo;
    private String farmName;
    private String weekStart;
    private String weekEnd;
    private long salesValueCentavos;
    private Long shareRateBps;
    private long shareCentavos;
    private long adjustmentsCentavos;
    private long earningsCentavos;
    private String releasedByName;
    private java.util.List<PayoutLine> lines;
    private java.util.List<PayoutAdjustment> adjustments;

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

    public String getSlipNo() {
        return slipNo;
    }

    public void setSlipNo(String slipNo) {
        this.slipNo = slipNo;
    }

    public String getFarmName() {
        return farmName;
    }

    public void setFarmName(String farmName) {
        this.farmName = farmName;
    }

    public String getWeekStart() {
        return weekStart;
    }

    public void setWeekStart(String weekStart) {
        this.weekStart = weekStart;
    }

    public String getWeekEnd() {
        return weekEnd;
    }

    public void setWeekEnd(String weekEnd) {
        this.weekEnd = weekEnd;
    }

    public long getSalesValueCentavos() {
        return salesValueCentavos;
    }

    public void setSalesValueCentavos(long salesValueCentavos) {
        this.salesValueCentavos = salesValueCentavos;
    }

    public Long getShareRateBps() {
        return shareRateBps;
    }

    public void setShareRateBps(Long shareRateBps) {
        this.shareRateBps = shareRateBps;
    }

    public long getShareCentavos() {
        return shareCentavos;
    }

    public void setShareCentavos(long shareCentavos) {
        this.shareCentavos = shareCentavos;
    }

    public long getAdjustmentsCentavos() {
        return adjustmentsCentavos;
    }

    public void setAdjustmentsCentavos(long adjustmentsCentavos) {
        this.adjustmentsCentavos = adjustmentsCentavos;
    }

    public long getEarningsCentavos() {
        return earningsCentavos;
    }

    public void setEarningsCentavos(long earningsCentavos) {
        this.earningsCentavos = earningsCentavos;
    }

    public String getReleasedByName() {
        return releasedByName;
    }

    public void setReleasedByName(String releasedByName) {
        this.releasedByName = releasedByName;
    }

    public java.util.List<PayoutLine> getLines() {
        return lines;
    }

    public void setLines(java.util.List<PayoutLine> lines) {
        this.lines = lines;
    }

    public java.util.List<PayoutAdjustment> getAdjustments() {
        return adjustments;
    }

    public void setAdjustments(java.util.List<PayoutAdjustment> adjustments) {
        this.adjustments = adjustments;
    }
}
