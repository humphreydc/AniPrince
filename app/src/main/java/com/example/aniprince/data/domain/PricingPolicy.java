package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.PriceTier;
import com.example.aniprince.data.model.Role;

/**
 * Any buyer gets the listing's bulk price once they order at least the bulk minimum; otherwise the
 * regular price. firestore.rules apply the same rule to every order line.
 */
public final class PricingPolicy {

    public record PricedLine(long unitPriceCentavos, long lineTotalCentavos, PriceTier tier) {
    }

    private PricingPolicy() {
    }

    public static PricedLine price(ProductSnapshot p, Role buyerRole, long quantityHundredths) {
        // The bulk price is for any buyer who orders at least the bulk minimum (firestore.rules agree).
        boolean bulk = p.bulkPriceCentavos() != null
                && p.bulkMinHundredths() != null
                && quantityHundredths >= p.bulkMinHundredths();
        long unitPrice = bulk ? p.bulkPriceCentavos() : p.priceCentavos();
        return new PricedLine(unitPrice, Money.lineTotal(unitPrice, quantityHundredths),
                bulk ? PriceTier.BULK : PriceTier.RETAIL);
    }
}
