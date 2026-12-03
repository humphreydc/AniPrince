package com.example.aniprince.data.domain;

/** Numbers that firestore.rules repeats. Change both together. */
public final class AppRules {

    /** Flat delivery fee per delivered order (one order per farmer): ₱50.00. */
    public static final long DELIVERY_FEE_CENTAVOS = 5000;

    /** Most different products in one order. Keeps the security rules' document reads under Firestore's limit. */
    public static final int MAX_LINES_PER_ORDER = 5;

    /** Most products in one checkout. */
    public static final int MAX_CHECKOUT_LINES = 30;

    /** A farmer has this long to accept or reject before either side may cancel the order. */
    public static final long PENDING_EXPIRY_MILLIS = 24L * 60 * 60 * 1000;

    public static final String ZONE = "Asia/Manila";

    private AppRules() {
    }
}
