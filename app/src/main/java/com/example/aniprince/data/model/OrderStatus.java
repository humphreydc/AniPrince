package com.example.aniprince.data.model;

/** Life cycle of one order (one farmer per order). */
public enum OrderStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    CANCELLED,
    OUT_FOR_DELIVERY,
    READY_FOR_PICKUP,
    COMPLETED;

    public boolean isFinal() {
        return this == REJECTED || this == CANCELLED || this == COMPLETED;
    }
}
