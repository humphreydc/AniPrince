package com.example.aniprince.data.model;

/**
 * Kinds of notification. Co-op staff write them all. Farmers get SALE, SOLD_OUT, PAYOUT and
 * HARVEST_NOTICE ones; buyers get ORDER_STATUS and PAYMENT ones. NEW_ORDER and STOCK are kept so
 * older documents still load.
 */
public enum NotificationType {
    NEW_ORDER,
    ORDER_STATUS,
    PAYMENT,
    STOCK,
    SALE,
    SOLD_OUT,
    PAYOUT,
    HARVEST_NOTICE,
    ANNOUNCEMENT;
}
