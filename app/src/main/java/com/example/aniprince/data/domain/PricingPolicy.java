package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.PriceTier;
import com.example.aniprince.data.model.Role;

/**
 * Business buyers get the farmer's bulk price once they order at least the bulk minimum.
 * Everyone else pays the retail price. firestore.rules applies the same rule.
 */
public final class PricingPolicy {

    public record PricedLine(long unitPriceCentavos, long lineTotalCentavos, PriceTier tier) {
    }

    private PricingPolicy() {
    }

    public static PricedLine price(ProductSnapshot p, Role buyerRole, long quantityHundredths) {
        boolean bulk = buyerRole == Role.BUSINESS_BUYER
                && p.bulkPriceCentavos() != null
                && p.bulkMinHundredths() != null
                && quantityHundredths >= p.bulkMinHundredths();
        long unitPrice = bulk ? p.bulkPriceCentavos() : p.priceCentavos();
        return new PricedLine(unitPrice, Money.lineTotal(unitPrice, quantityHundredths),
                bulk ? PriceTier.BULK : PriceTier.RETAIL);
    }
}
