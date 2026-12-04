package com.example.aniprince.data.domain;

/**
 * Numbers that firestore.rules repeats. Change both together. The delivery fee, the association's
 * share and the pending time limit are not here: an admin sets them on the website (settings/main).
 */
public final class AppRules {

    /**
     * Most different products in one order (one order per checkout). Firestore evaluates at most
     * 1000 rule expressions per write and every line is checked, so firestore.rules allow 8.
     */
    public static final int MAX_LINES_PER_ORDER = 8;

    /** Used when settings/main has no pending time limit yet. */
    public static final long PENDING_EXPIRY_MILLIS = 24L * 60 * 60 * 1000;

    public static final String ZONE = "Asia/Manila";

    private AppRules() {
    }
}
