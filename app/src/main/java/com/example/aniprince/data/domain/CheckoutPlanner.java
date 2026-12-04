package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.PriceTier;
import com.example.aniprince.data.model.Role;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns the cart into one order: the association sells everything, so a checkout is a single order
 * whatever farms the products come from. Prices come from the product documents (bulk price at the
 * bulk minimum), the delivery fee from settings/main. firestore.rules repeat every check.
 */
public final class CheckoutPlanner {

    public record DraftLine(ProductSnapshot product, long quantityHundredths, long unitPriceCentavos,
                            long lineTotalCentavos, PriceTier tier) {
    }

    public record OrderDraft(List<DraftLine> lines, long subtotalCentavos, long deliveryFeeCentavos,
                             long totalCentavos) {
    }

    private CheckoutPlanner() {
    }

    public static OrderDraft plan(String buyerId, Role buyerRole, List<CartLine> lines,
                                  Map<String, ProductSnapshot> products, FulfillmentMethod fulfillment,
                                  long deliveryFeeCentavos) {
        if (buyerRole == null || !buyerRole.isBuyer()) {
            throw AppException.forbidden("Only customers can check out");
        }
        if (lines == null || lines.isEmpty()) {
            throw new AppException(ErrorCode.EMPTY_CART, "Your cart is empty");
        }
        if (lines.size() > AppRules.MAX_LINES_PER_ORDER) {
            throw AppException.invalid("One order can have up to " + AppRules.MAX_LINES_PER_ORDER
                    + " different products. Remove some from your cart and order them next.");
        }
        if (deliveryFeeCentavos < 0) {
            throw AppException.invalid("The delivery fee is not set up yet");
        }

        List<DraftLine> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        long subtotal = 0;
        for (CartLine line : lines) {
            if (!seen.add(line.productId())) {
                throw AppException.invalid("A product appears twice in the cart");
            }
            ProductSnapshot p = products.get(line.productId());
            if (p == null) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, "A product in your cart is no longer for sale");
            }
            if (!p.active()) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, p.name() + " is no longer for sale");
            }
            if (p.farmerId().equals(buyerId)) {
                throw AppException.forbidden("You cannot order your own product");
            }
            long qty = Qty.requireValid(line.quantityHundredths(), p.unit(), "Quantity of " + p.name());
            if (qty < p.minOrderHundredths()) {
                throw new AppException(ErrorCode.INVALID_QUANTITY, "The minimum order for " + p.name() + " is "
                        + Qty.format(p.minOrderHundredths()) + " " + p.unit().symbol());
            }
            if (qty > p.stock().available()) {
                throw new AppException(ErrorCode.INSUFFICIENT_STOCK, "Only " + Qty.format(p.stock().available())
                        + " " + p.unit().symbol() + " of " + p.name() + " is available");
            }
            PricingPolicy.PricedLine priced = PricingPolicy.price(p, buyerRole, qty);
            out.add(new DraftLine(p, qty, priced.unitPriceCentavos(), priced.lineTotalCentavos(), priced.tier()));
            subtotal = Math.addExact(subtotal, priced.lineTotalCentavos());
        }
        long fee = fulfillment == FulfillmentMethod.DELIVERY ? deliveryFeeCentavos : 0L;
        return new OrderDraft(List.copyOf(out), subtotal, fee, Math.addExact(subtotal, fee));
    }
}
