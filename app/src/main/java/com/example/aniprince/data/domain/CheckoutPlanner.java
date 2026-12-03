package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.PriceTier;
import com.example.aniprince.data.model.Role;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns cart lines plus freshly read products into one priced order draft per farmer. Pure logic:
 * the order repository calls it inside a Firestore transaction with products it just read.
 */
public final class CheckoutPlanner {

    public record DraftLine(ProductSnapshot product, long quantityHundredths, long unitPriceCentavos,
                            long lineTotalCentavos, PriceTier tier) {
    }

    public record OrderDraft(String farmerId, String farmerName, String farmName, List<DraftLine> lines,
                             long subtotalCentavos, long deliveryFeeCentavos, long totalCentavos) {
    }

    private CheckoutPlanner() {
    }

    public static List<OrderDraft> plan(String buyerId, Role buyerRole, List<CartLine> lines,
                                        Map<String, ProductSnapshot> products, FulfillmentMethod fulfillment) {
        if (buyerRole == null || !buyerRole.isBuyer()) {
            throw AppException.forbidden("Only customers and business buyers can check out");
        }
        if (lines == null || lines.isEmpty()) {
            throw new AppException(ErrorCode.EMPTY_CART, "Your cart is empty");
        }
        if (lines.size() > AppRules.MAX_CHECKOUT_LINES) {
            throw AppException.invalid("Check out at most " + AppRules.MAX_CHECKOUT_LINES + " products at a time");
        }

        Map<String, List<DraftLine>> byFarmer = new LinkedHashMap<>();
        Map<String, ProductSnapshot> farmerInfo = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (CartLine line : lines) {
            if (!seen.add(line.productId())) {
                throw AppException.invalid("A product appears twice in the cart");
            }
            ProductSnapshot p = products.get(line.productId());
            if (p == null) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, "A product in your cart no longer exists");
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
            List<DraftLine> group = byFarmer.computeIfAbsent(p.farmerId(), k -> new ArrayList<>());
            group.add(new DraftLine(p, qty, priced.unitPriceCentavos(), priced.lineTotalCentavos(), priced.tier()));
            if (group.size() > AppRules.MAX_LINES_PER_ORDER) {
                throw AppException.invalid("Order at most " + AppRules.MAX_LINES_PER_ORDER
                        + " different products from " + p.farmName() + " at a time");
            }
            farmerInfo.putIfAbsent(p.farmerId(), p);
        }

        long fee = fulfillment == FulfillmentMethod.DELIVERY ? AppRules.DELIVERY_FEE_CENTAVOS : 0L;
        List<OrderDraft> drafts = new ArrayList<>();
        for (Map.Entry<String, List<DraftLine>> e : byFarmer.entrySet()) {
            long subtotal = 0;
            for (DraftLine d : e.getValue()) {
                subtotal = Math.addExact(subtotal, d.lineTotalCentavos());
            }
            ProductSnapshot info = farmerInfo.get(e.getKey());
            drafts.add(new OrderDraft(e.getKey(), info.farmerName(), info.farmName(), List.copyOf(e.getValue()),
                    subtotal, fee, Math.addExact(subtotal, fee)));
        }
        return drafts;
    }
}
