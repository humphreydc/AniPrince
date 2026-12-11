package com.example.aniprince;

import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;

/**
 * The order, payment and refund receipts of an order as plain text, for the order screen. The
 * numbers (OR-…, PR-…, RF-…) come from the association's daily counters, so they never repeat.
 */
final class Receipts {

    private static final String RULE = "------------------------------";

    private Receipts() {
    }

    static String text(Order o) {
        StringBuilder b = new StringBuilder();
        b.append("ORDER RECEIPT ").append(o.getOrderReceiptNo()).append('\n')
                .append("AniPrince Cooperative\n")
                .append(o.getOrderNo()).append(" · ").append(Ui.date(o.getPlacedAt())).append('\n')
                .append(o.getBuyerName() == null ? "" : o.getBuyerName() + '\n')
                .append(RULE).append('\n');
        for (String id : o.getProductIds()) {
            OrderLine l = o.getItems().get(id);
            if (l == null) {
                continue;
            }
            b.append(l.getProductName());
            if (l.getPackContents() != null) {
                b.append(" (").append(l.getPackContents()).append(')');
            }
            b.append('\n').append("  ").append(Ui.qty(l.getQuantityHundredths(), l.getUnit())).append(" × ")
                    .append(Ui.money(l.getUnitPriceCentavos())).append(" = ").append(Ui.money(l.getLineTotalCentavos()))
                    .append('\n');
        }
        b.append(RULE).append('\n')
                .append("Subtotal: ").append(Ui.money(o.getSubtotalCentavos())).append('\n')
                .append("Delivery fee: ").append(Ui.money(o.getDeliveryFeeCentavos())).append('\n')
                .append("TOTAL: ").append(Ui.money(o.getTotalCentavos())).append('\n')
                .append("Payment: ").append((o.getPaymentMethod() == null ? "" : o.getPaymentMethod().label())).append('\n');
        if (o.getPaymentReceiptNo() != null) {
            b.append("\nPAYMENT RECEIPT ").append(o.getPaymentReceiptNo()).append('\n')
                    .append("Received ").append(Ui.money(o.getTotalCentavos())).append(" by ")
                    .append((o.getPaymentMethod() == null ? "" : o.getPaymentMethod().label()));
            String ref = o.getPaymentReference();
            if (ref != null) {
                b.append(" (ref ").append(ref).append(')');
            }
            b.append('\n').append(Ui.date(o.getPaidAt()))
                    .append(o.getPaidByName() == null ? "" : " · " + o.getPaidByName()).append('\n');
        }
        if (o.getRefundReceiptNo() != null) {
            b.append("\nREFUND RECEIPT ").append(o.getRefundReceiptNo()).append('\n')
                    .append("Refunded ").append(Ui.money(o.getTotalCentavos())).append(" by ")
                    .append("CASH".equals(o.getRefundMethod()) ? "cash"
                            : "GCASH".equals(o.getRefundMethod()) ? "GCash" : "HitPay");
            if (o.getRefundReference() != null) {
                b.append(" (").append(o.getRefundReference()).append(')');
            }
            b.append('\n').append(Ui.date(o.getRefundedAt())).append('\n');
        }
        return b.toString();
    }
}
