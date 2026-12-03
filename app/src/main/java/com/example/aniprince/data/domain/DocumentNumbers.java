package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.TransactionType;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Human-readable numbers derived from Firestore document ids, so no shared counter document is needed. */
public final class DocumentNumbers {

    private DocumentNumbers() {
    }

    /** e.g. ORD-20261203-K3F9QZ, dated in Philippine time. */
    public static String orderNo(String orderId, Date placedAt) {
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return "ORD-" + day.format(placedAt) + "-"
                + orderId.substring(0, Math.min(6, orderId.length())).toUpperCase(Locale.ROOT);
    }

    /** Document id of a transaction record: one per order per type. firestore.rules checks this shape. */
    public static String transactionId(String orderId, TransactionType type) {
        return orderId + "-" + type.name();
    }

    /** e.g. TXN-20261203-K3F9QZ-PL */
    public static String transactionNo(String orderNo, TransactionType type) {
        String code = switch (type) {
            case ORDER_PLACED -> "PL";
            case ORDER_ACCEPTED -> "AC";
            case ORDER_REJECTED -> "RJ";
            case ORDER_CANCELLED -> "CN";
            case ORDER_COMPLETED -> "CP";
            case PAYMENT_RECEIVED -> "PY";
            case REFUND -> "RF";
        };
        return "TXN-" + orderNo.substring("ORD-".length()) + "-" + code;
    }
}
