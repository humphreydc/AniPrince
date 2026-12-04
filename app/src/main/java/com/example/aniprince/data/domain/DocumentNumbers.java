package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.TransactionType;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Human-readable numbers. Order numbers come from the document id; receipt numbers
 * (OR-20261204-0007) come from a counter per day and prefix that firestore.rules only let go up by
 * one, so no number is used twice.
 */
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

    /** "20261204" in Philippine time, the day part of receipt numbers and counter ids. */
    public static String dayKey(Date at) {
        SimpleDateFormat day = new SimpleDateFormat("yyyyMMdd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return day.format(at);
    }

    /** "2026-12-04" in Philippine time. */
    public static String isoDay(Date at) {
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return day.format(at);
    }

    /** Monday of the payout week (Monday to Sunday, Philippine time) that contains the moment. */
    public static String weekStart(Date at) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(AppRules.ZONE), Locale.ROOT);
        c.setTime(at);
        int back = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday 0 ... Sunday 6
        c.add(Calendar.DAY_OF_MONTH, -back);
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));
        return day.format(c.getTime());
    }

    /** Counter document id, e.g. OR-20261204. */
    public static String counterId(String prefix, Date at) {
        return prefix + "-" + dayKey(at);
    }

    /** e.g. OR-20261204-0007 for the 7th order receipt of the day. */
    public static String receiptNo(String counterId, long n) {
        return counterId + "-" + String.format(Locale.ROOT, "%04d", n);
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
            case ORDER_OUT_FOR_DELIVERY -> "OD";
            case ORDER_READY_FOR_PICKUP -> "RP";
            case ORDER_COMPLETED -> "CP";
            case PAYMENT_RECEIVED -> "PY";
            case REFUND -> "RF";
        };
        return "TXN-" + orderNo.substring("ORD-".length()) + "-" + code;
    }
}
