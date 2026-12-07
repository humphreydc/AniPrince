package com.example.aniprince.data.model;

/**
 * How the buyer pays: HITPAY (online on HitPay's checkout page; the server marks the order paid)
 * or CASH (at pickup, or to the delivery person). The other constants are never offered; they are
 * kept so older orders and transaction records still load. Firestore cannot read a document whose
 * enum value is missing here, so removing GCASH made every list holding an old GCash order fail.
 */
public enum PaymentMethod {
    HITPAY,
    CASH,
    /** The old manual GCash QR checkout (removed). Only on orders placed before HitPay. */
    GCASH,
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
            case CASH -> "Cash";
            case GCASH -> "GCash (old checkout)";
            case CASH_ON_DELIVERY -> "Cash on delivery";
            case CASH_ON_PICKUP -> "Cash on pickup";
            case MAYA -> "Maya";
            case BANK_TRANSFER -> "Bank transfer";
        };
    }
}
