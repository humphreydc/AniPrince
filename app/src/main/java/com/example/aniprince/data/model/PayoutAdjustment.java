package com.example.aniprince.data.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

/** A correction carried on a payout slip, e.g. "-₱50.00, short count on last week's slip". */
@IgnoreExtraProperties
public class PayoutAdjustment {

    private long amountCentavos;
    private String reason;

    public PayoutAdjustment() {
        // Required by the Firestore object mapper.
    }

    public long getAmountCentavos() {
        return amountCentavos;
    }

    public void setAmountCentavos(long amountCentavos) {
        this.amountCentavos = amountCentavos;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
