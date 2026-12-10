package com.example.aniprince.data.domain;

import com.example.aniprince.data.domain.TransactionFilter.Kind;
import com.example.aniprince.data.model.PaymentMethod;
import com.example.aniprince.data.model.TransactionRecord;
import com.example.aniprince.data.model.TransactionType;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/** Search and chip filter for a buyer's transaction records. */
public class TransactionFilterTest {

    private static TransactionRecord record(String txnNo, String orderNo, TransactionType type, long centavos) {
        TransactionRecord r = new TransactionRecord();
        r.setTxnNo(txnNo);
        r.setOrderNo(orderNo);
        r.setType(type);
        r.setAmountCentavos(centavos);
        return r;
    }

    private final TransactionRecord placed = record("TXN-001", "ORD-100", TransactionType.ORDER_PLACED, 125000);
    private final TransactionRecord paid = record("TXN-002", "ORD-100", TransactionType.PAYMENT_RECEIVED, 125000);
    private final TransactionRecord accepted = record("TXN-003", "ORD-200", TransactionType.ORDER_ACCEPTED, 4550);
    private final TransactionRecord rejected = record("TXN-004", "ORD-300", TransactionType.ORDER_REJECTED, 9900);
    private final TransactionRecord refund = record("TXN-005", "ORD-300", TransactionType.REFUND, 9900);
    private final List<TransactionRecord> all = Arrays.asList(placed, paid, accepted, rejected, refund);

    private static List<String> ids(List<TransactionRecord> list) {
        List<String> out = new ArrayList<>();
        for (TransactionRecord r : list) {
            out.add(r.getTxnNo());
        }
        return out;
    }

    @Test
    public void noFilterKeepsEverythingInOrder() {
        assertEquals(ids(all), ids(TransactionFilter.apply(all, Kind.ALL, "  ")));
        assertEquals(ids(all), ids(TransactionFilter.apply(all, null, null)));
    }

    @Test
    public void chipsNarrowByKind() {
        assertEquals(List.of("TXN-002"), ids(TransactionFilter.apply(all, Kind.PAYMENTS, "")));
        assertEquals(List.of("TXN-003"), ids(TransactionFilter.apply(all, Kind.IN_PROGRESS, "")));
        assertEquals(List.of("TXN-004"), ids(TransactionFilter.apply(all, Kind.CANCELLED, "")));
        assertEquals(List.of("TXN-005"), ids(TransactionFilter.apply(all, Kind.REFUNDS, "")));
        assertEquals(List.of(), ids(TransactionFilter.apply(all, Kind.COMPLETED, "")));
    }

    @Test
    public void searchMatchesNumbersLabelsAndAmounts() {
        assertEquals(List.of("TXN-001", "TXN-002"), ids(TransactionFilter.apply(all, Kind.ALL, "ord-100")));
        assertEquals(List.of("TXN-004"), ids(TransactionFilter.apply(all, Kind.ALL, "txn-004")));
        assertEquals(List.of("TXN-002"), ids(TransactionFilter.apply(all, Kind.ALL, "payment")));
        assertEquals(List.of("TXN-001", "TXN-002"), ids(TransactionFilter.apply(all, Kind.ALL, "₱1,250")));
        assertEquals(List.of("TXN-003"), ids(TransactionFilter.apply(all, Kind.ALL, "45.50")));
    }

    @Test
    public void searchAndChipCombine() {
        assertEquals(List.of("TXN-005"), ids(TransactionFilter.apply(all, Kind.REFUNDS, "ord-300")));
        assertEquals(List.of(), ids(TransactionFilter.apply(all, Kind.PAYMENTS, "ord-300")));
    }

    @Test
    public void searchMatchesPaymentMethod() {
        paid.setPaymentMethod(PaymentMethod.CASH_ON_DELIVERY);
        assertEquals(List.of("TXN-002"), ids(TransactionFilter.apply(all, Kind.ALL, "cash on delivery")));
    }
}
