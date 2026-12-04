package com.example.aniprince.data.model;

import com.google.firebase.firestore.DocumentSnapshot;

/**
 * settings/main: association-wide values an admin sets on the website. Checkout reads them, and
 * firestore.rules check the order against the same document, so the app never decides the fee or
 * the share itself. settings/gcashQr holds the GCash QR image as a data URL.
 */
public record Settings(
        boolean saved,
        long shareRateBps,
        boolean deliveryEnabled,
        long deliveryFeeCentavos,
        String deliveryArea,
        String pickupAddress,
        String pickupHours,
        String gcashAccountName,
        String gcashNumber,
        long pendingLimitHours) {

    /** Reads settings/main; an unsaved document means the association has not set up checkout yet. */
    public static Settings from(DocumentSnapshot d) {
        if (d == null || !d.exists()) {
            return new Settings(false, 0, false, 0, null, null, null, null, null, 24);
        }
        return new Settings(true,
                number(d.getLong("shareRateBps"), 0),
                Boolean.TRUE.equals(d.getBoolean("deliveryEnabled")),
                number(d.getLong("deliveryFeeCentavos"), 0),
                d.getString("deliveryArea"),
                d.getString("pickupAddress"),
                d.getString("pickupHours"),
                d.getString("gcashAccountName"),
                d.getString("gcashNumber"),
                number(d.getLong("pendingLimitHours"), 24));
    }

    public long pendingLimitMillis() {
        return Math.max(1, pendingLimitHours) * 60L * 60 * 1000;
    }

    private static long number(Long v, long fallback) {
        return v == null ? fallback : v;
    }
}
