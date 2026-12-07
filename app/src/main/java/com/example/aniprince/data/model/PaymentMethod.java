package com.example.aniprince.data.model;

/**
 * How the buyer pays: HITPAY (online on HitPay's checkout page: GCash, QR Ph, cards and more; the
 * server marks the order paid) or CASH (at pickup, or to the delivery person). GCASH (the
 * association's QR plus a typed reference) is no longer offered; it and the other constants are kept
 * so older orders still load.
 */
public enum PaymentMethod {
    HITPAY,
    GCASH,
    CASH,
    CASH_ON_DELIVERY,
    CASH_ON_PICKUP,
    MAYA,
    BANK_TRANSFER;

    public boolean isCash() {
        return this == CASH || this == CASH_ON_DELIVERY || this == CASH_ON_PICKUP;
    }

    /** The two methods offered at checkout. */
    public boolean isOffered() {
        return this == HITPAY || this == CASH;
    }

    public String label() {
        return switch (this) {
            case HITPAY -> "Online (HitPay)";
            case GCASH -> "GCash";
            case CASH -> "Cash";
            case CASH_ON_DELIVERY -> "Cash on delivery";
            case CASH_ON_PICKUP -> "Cash on pickup";
            case MAYA -> "Maya";
            case BANK_TRANSFER -> "Bank transfer";
        };
    }
}
