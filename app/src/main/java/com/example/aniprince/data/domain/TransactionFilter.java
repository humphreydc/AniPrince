package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.model.TransactionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search and filter for a buyer's transaction records. Works on the list already on the phone:
 * the search box matches the record number, order number, event name, note and amount, and the
 * chips narrow the list to one kind of event.
 */
public final class TransactionFilter {

    /** The filter chips, in the order they are shown. */
    public enum Kind {
        ALL,
        PAYMENTS,
        PLACED,
        IN_PROGRESS,
        COMPLETED,
        CANCELLED,
        REFUNDS;

        public boolean matches(TransactionType t) {
            if (this == ALL) {
                return true;
            }
            if (t == null) {
                return false;
            }
            return switch (this) {
                case PAYMENTS -> t == TransactionType.PAYMENT_RECEIVED;
                case PLACED -> t == TransactionType.ORDER_PLACED;
                case IN_PROGRESS -> t == TransactionType.ORDER_ACCEPTED || t == TransactionType.ORDER_OUT_FOR_DELIVERY
                        || t == TransactionType.ORDER_READY_FOR_PICKUP;
                case COMPLETED -> t == TransactionType.ORDER_COMPLETED;
                case CANCELLED -> t == TransactionType.ORDER_CANCELLED || t == TransactionType.ORDER_REJECTED;
                case REFUNDS -> t == TransactionType.REFUND;
                default -> true;
            };
        }
    }

    private TransactionFilter() {
    }

    /** Plain-language name of a record's event, e.g. "Payment received". */
    public static String label(TransactionType t) {
        if (t == null) {
            return "Record";
        }
        return switch (t) {
            case ORDER_PLACED -> "Order placed";
            case ORDER_ACCEPTED -> "Order confirmed";
            case ORDER_REJECTED -> "Order declined";
            case ORDER_CANCELLED -> "Order cancelled";
            case ORDER_OUT_FOR_DELIVERY -> "Out for delivery";
            case ORDER_READY_FOR_PICKUP -> "Ready for pickup";
            case ORDER_COMPLETED -> "Order completed";
            case PAYMENT_RECEIVED -> "Payment received";
            case REFUND -> "Refund";
        };
    }

    /** Records of {@code kind} that match {@code query} (blank matches all), keeping their order. */
    public static List<TransactionRecord> apply(List<TransactionRecord> records, Kind kind, String query) {
        return apply(records, kind, query, null);
    }

    /** As above; extraText adds searchable text per record, such as the product names of its order. */
    public static List<TransactionRecord> apply(List<TransactionRecord> records, Kind kind, String query,
                                                java.util.function.Function<TransactionRecord, String> extraText) {
        Kind k = kind == null ? Kind.ALL : kind;
        String[] words = words(query);
        List<TransactionRecord> out = new ArrayList<>();
        for (TransactionRecord r : records) {
            if (k.matches(r.getType()) && matchesAll(r, words, extraText == null ? null : extraText.apply(r))) {
                out.add(r);
            }
        }
        return out;
    }

    private static String[] words(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return q.isEmpty() ? new String[0] : q.split("\\s+");
    }

    /** Every word typed must appear somewhere in the record. */
    private static boolean matchesAll(TransactionRecord r, String[] words, String extra) {
        if (words.length == 0) {
            return true;
        }
        String text = haystack(r) + (extra == null ? "" : " " + extra.toLowerCase(Locale.ROOT));
        for (String w : words) {
            if (!text.contains(normalizeAmount(w))) {
                return false;
            }
        }
        return true;
    }

    private static String haystack(TransactionRecord r) {
        StringBuilder sb = new StringBuilder();
        append(sb, r.getTxnNo());
        append(sb, r.getOrderNo());
        append(sb, label(r.getType()));
        append(sb, r.getNote());
        append(sb, r.getPaymentMethod() == null ? null : r.getPaymentMethod().name().replace('_', ' '));
        long c = r.getAmountCentavos();
        // Both "250" and "250.00" find a ₱250.00 record.
        append(sb, (c / 100) + "." + String.format(Locale.ROOT, "%02d", Math.abs(c % 100)));
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static void append(StringBuilder sb, String s) {
        if (s != null && !s.isEmpty()) {
            sb.append(s).append(' ');
        }
    }

    /** Drops a peso sign and thousands commas so "₱1,250" finds 1250.00. */
    private static String normalizeAmount(String word) {
        String w = word.replace("₱", "").replace("php", "");
        if (w.matches("[0-9,]+(\\.[0-9]*)?")) {
            return w.replace(",", "");
        }
        return word;
    }
}
