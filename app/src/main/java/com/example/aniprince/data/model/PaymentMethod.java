package com.example.aniprince.data.model;

/** How the buyer pays. Cash methods are settled when the order completes. */
public enum PaymentMethod {
    CASH_ON_DELIVERY,
    CASH_ON_PICKUP,
    GCASH,
    MAYA,
    BANK_TRANSFER;

    public boolean isCash() {
        return this == CASH_ON_DELIVERY || this == CASH_ON_PICKUP;
    }

    /** Cash on delivery only makes sense for delivery, cash on pickup only for pickup. */
    public boolean fits(FulfillmentMethod fulfillment) {
        return switch (this) {
            case CASH_ON_DELIVERY -> fulfillment == FulfillmentMethod.DELIVERY;
            case CASH_ON_PICKUP -> fulfillment == FulfillmentMethod.PICKUP;
            default -> true;
        };
    }
}
