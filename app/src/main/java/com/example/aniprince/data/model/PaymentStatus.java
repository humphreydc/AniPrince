package com.example.aniprince.data.model;

public enum PaymentStatus {
    UNPAID,
    /**
     * Only on orders from the old manual GCash QR checkout (removed): a reference was sent and the
     * association never confirmed it. Kept so those orders still load; nothing sets it any more.
     */
    FOR_VERIFICATION,
    PAID,
    REFUND_PENDING,
    REFUNDED;
}
