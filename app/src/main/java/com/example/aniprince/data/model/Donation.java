package com.example.aniprince.data.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentId;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * Document donations/{id}: a customer's gift to AniPrince farmers, paid on HitPay. Only the
 * payment server writes it; the donor reads their own. Status is kept as text (PENDING, PAID) so a
 * value added later on the server never stops the list from loading.
 */
@IgnoreExtraProperties
public class Donation {

    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";

    @DocumentId
    private String id;
    private String donorId;
    private String donorName;
    private long amountCentavos;
    private String message;
    private String status;
    private String receiptNo;
    private String hitpayMode;
    private Timestamp createdAt;
    private Timestamp paidAt;

    public Donation() {
        // Required by the Firestore object mapper.
    }

    public boolean isPaid() {
        return PAID.equals(status);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDonorId() {
        return donorId;
    }

    public void setDonorId(String donorId) {
        this.donorId = donorId;
    }

    public String getDonorName() {
        return donorName;
    }

    public void setDonorName(String donorName) {
        this.donorName = donorName;
    }

    public long getAmountCentavos() {
        return amountCentavos;
    }

    public void setAmountCentavos(long amountCentavos) {
        this.amountCentavos = amountCentavos;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getReceiptNo() {
        return receiptNo;
    }

    public void setReceiptNo(String receiptNo) {
        this.receiptNo = receiptNo;
    }

    public String getHitpayMode() {
        return hitpayMode;
    }

    public void setHitpayMode(String hitpayMode) {
        this.hitpayMode = hitpayMode;
    }

    public Timestamp getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Timestamp createdAt) {
        this.createdAt = createdAt;
    }

    public Timestamp getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(Timestamp paidAt) {
        this.paidAt = paidAt;
    }
}
