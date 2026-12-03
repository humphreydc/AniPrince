package com.example.aniprince.data.model;

/** One immutable transaction record per type per order. */
public enum TransactionType {
    ORDER_PLACED,
    ORDER_ACCEPTED,
    ORDER_REJECTED,
    ORDER_CANCELLED,
    ORDER_COMPLETED,
    PAYMENT_RECEIVED,
    REFUND;
}
