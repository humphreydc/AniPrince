package com.example.aniprince.data.model;

/** One immutable transaction record per type per order. */
public enum TransactionType {
    ORDER_PLACED,
    ORDER_ACCEPTED,
    ORDER_REJECTED,
    ORDER_CANCELLED,
    ORDER_OUT_FOR_DELIVERY,
    ORDER_READY_FOR_PICKUP,
    ORDER_COMPLETED,
    PAYMENT_RECEIVED,
    REFUND;
}
