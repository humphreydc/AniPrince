package com.example.aniprince.data.domain;

import com.example.aniprince.data.error.AppException;
import com.example.aniprince.data.error.ErrorCode;
import com.example.aniprince.data.model.Actor;
import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.FulfillmentMethod;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.PriceTier;
import com.example.aniprince.data.model.Role;
import com.example.aniprince.data.model.Unit;

import org.junit.Test;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** Plain JVM tests for the rules the repositories rely on. Run with ./gradlew test; no Firebase needed. */
public class DomainRulesTest {

    private static ProductSnapshot product(String id, String farmer, Unit unit, long price, Long bulkPrice,
                                           Long bulkMin, long available) {
        return new ProductSnapshot(id, farmer, "Farmer " + farmer, "Farm " + farmer, "Product " + id,
                Category.VEGETABLES, unit, price, bulkPrice, bulkMin, 100, new StockLevel(available, 0), true);
    }

    private static ErrorCode code(Runnable r) {
        return assertThrows(AppException.class, r::run).code();
    }

    @Test
    public void reservationPolicyRoundTrip() {
        StockLevel s = new StockLevel(1000, 0);
        StockLevel reserved = s.reserve(400, "Tomato");
        assertEquals(new StockLevel(600, 400), reserved);
        assertEquals(new StockLevel(600, 0), reserved.commitSale(400));
        assertEquals(s, reserved.release(400));
        assertEquals(new StockLevel(1000, 0), reserved.commitSale(400).restock(400));
    }

    @Test
    public void cannotReserveMoreThanAvailable() {
        assertEquals(ErrorCode.INSUFFICIENT_STOCK, code(() -> new StockLevel(200, 0).reserve(201, "Rice")));
    }

    @Test
    public void cannotReleaseMoreThanReserved() {
        assertEquals(ErrorCode.STOCK_INCONSISTENT, code(() -> new StockLevel(500, 100).release(200)));
    }

    @Test
    public void quantitiesAreHundredths() {
        assertEquals(250, Qty.require(new BigDecimal("2.5"), Unit.KILOGRAM, "Quantity"));
        assertEquals(300, Qty.require(new BigDecimal("3.000"), Unit.SACK, "Quantity"));
        assertEquals(ErrorCode.INVALID_QUANTITY, code(() -> Qty.require(new BigDecimal("2.5"), Unit.SACK, "Quantity")));
        assertEquals(ErrorCode.INVALID_QUANTITY, code(() -> Qty.require(new BigDecimal("1.234"), Unit.KILOGRAM, "Quantity")));
        assertEquals(ErrorCode.INVALID_QUANTITY, code(() -> Qty.require(BigDecimal.ZERO, Unit.KILOGRAM, "Quantity")));
        assertEquals("2.5", Qty.format(250));
        assertEquals("3", Qty.format(300));
        assertEquals("0", Qty.format(0));
    }

    @Test
    public void lineTotalsRoundHalfUpInIntegers() {
        assertEquals(20000, Money.lineTotal(8000, 250));   // 2.5 kg × ₱80
        assertEquals(17, Money.lineTotal(33, 50));         // 0.5 × ₱0.33 = 16.5 → 17
        assertEquals(16, Money.lineTotal(33, 49));
        assertEquals(4550, Money.toCentavos(new BigDecimal("45.50"), "Price"));
        assertEquals(ErrorCode.VALIDATION, code(() -> Money.toCentavos(new BigDecimal("45.505"), "Price")));
        assertEquals("₱1,234.50", Money.format(123450));
    }

    @Test
    public void transitions() {
        OrderTransitions.check(OrderStatus.PENDING, OrderStatus.ACCEPTED, Actor.FARMER, FulfillmentMethod.DELIVERY);
        OrderTransitions.check(OrderStatus.PENDING, OrderStatus.CANCELLED, Actor.BUYER, FulfillmentMethod.PICKUP);
        OrderTransitions.check(OrderStatus.ACCEPTED, OrderStatus.CANCELLED, Actor.FARMER, FulfillmentMethod.PICKUP);
        assertEquals(ErrorCode.INVALID_TRANSITION, code(() -> OrderTransitions.check(
                OrderStatus.PENDING, OrderStatus.ACCEPTED, Actor.BUYER, FulfillmentMethod.DELIVERY)));
        assertEquals(ErrorCode.INVALID_TRANSITION, code(() -> OrderTransitions.check(
                OrderStatus.ACCEPTED, OrderStatus.CANCELLED, Actor.BUYER, FulfillmentMethod.PICKUP)));
        assertEquals(ErrorCode.INVALID_TRANSITION, code(() -> OrderTransitions.check(
                OrderStatus.ACCEPTED, OrderStatus.OUT_FOR_DELIVERY, Actor.FARMER, FulfillmentMethod.PICKUP)));
        for (OrderStatus to : OrderStatus.values()) {
            for (Actor a : Actor.values()) {
                assertThrows(AppException.class, () -> OrderTransitions.check(
                        OrderStatus.COMPLETED, to, a, FulfillmentMethod.DELIVERY));
            }
        }
        assertEquals(OrderTransitions.StockEffect.RETURN_TO_STOCK,
                OrderTransitions.stockEffect(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
        assertEquals(OrderTransitions.StockEffect.RELEASE,
                OrderTransitions.stockEffect(OrderStatus.PENDING, OrderStatus.REJECTED));
    }

    @Test
    public void checkoutSplitsByFarmerWithServerSidePrices() {
        Map<String, ProductSnapshot> products = Map.of(
                "p1", product("p1", "f1", Unit.KILOGRAM, 8000, null, null, 5000),
                "p2", product("p2", "f2", Unit.BUNDLE, 2500, null, null, 3000),
                "p3", product("p3", "f1", Unit.SACK, 250000, null, null, 1000));
        List<CheckoutPlanner.OrderDraft> drafts = CheckoutPlanner.plan("buyer", Role.CUSTOMER,
                List.of(new CartLine("p1", 250), new CartLine("p2", 400), new CartLine("p3", 100)),
                products, FulfillmentMethod.DELIVERY);
        assertEquals(2, drafts.size());
        assertEquals(270000 + AppRules.DELIVERY_FEE_CENTAVOS, drafts.get(0).totalCentavos());
        assertEquals(10000 + AppRules.DELIVERY_FEE_CENTAVOS, drafts.get(1).totalCentavos());
    }

    @Test
    public void bulkPriceOnlyForBusinessBuyersAtTheMinimum() {
        Map<String, ProductSnapshot> products = Map.of("p1", product("p1", "f1", Unit.SACK, 250000, 220000L, 1000L, 4000));
        CheckoutPlanner.DraftLine biz = CheckoutPlanner.plan("b", Role.BUSINESS_BUYER, List.of(new CartLine("p1", 1000)),
                products, FulfillmentMethod.PICKUP).get(0).lines().get(0);
        assertEquals(PriceTier.BULK, biz.tier());
        assertEquals(2200000, biz.lineTotalCentavos());
        assertEquals(PriceTier.RETAIL, CheckoutPlanner.plan("c", Role.CUSTOMER, List.of(new CartLine("p1", 1000)),
                products, FulfillmentMethod.PICKUP).get(0).lines().get(0).tier());
    }

    @Test
    public void checkoutRejectsBadCarts() {
        Map<String, ProductSnapshot> products = Map.of("p1", product("p1", "f1", Unit.KILOGRAM, 8000, null, null, 300));
        assertEquals(ErrorCode.INSUFFICIENT_STOCK, code(() -> CheckoutPlanner.plan("b", Role.CUSTOMER,
                List.of(new CartLine("p1", 350)), products, FulfillmentMethod.PICKUP)));
        assertEquals(ErrorCode.FORBIDDEN, code(() -> CheckoutPlanner.plan("f1", Role.CUSTOMER,
                List.of(new CartLine("p1", 100)), products, FulfillmentMethod.PICKUP)));
        assertEquals(ErrorCode.FORBIDDEN, code(() -> CheckoutPlanner.plan("x", Role.FARMER,
                List.of(new CartLine("p1", 100)), products, FulfillmentMethod.PICKUP)));
        assertEquals(ErrorCode.EMPTY_CART, code(() -> CheckoutPlanner.plan("b", Role.CUSTOMER,
                List.of(), products, FulfillmentMethod.PICKUP)));
        assertEquals(ErrorCode.INVALID_QUANTITY, code(() -> CheckoutPlanner.plan("b", Role.CUSTOMER,
                List.of(new CartLine("p1", 50)), products, FulfillmentMethod.PICKUP)));
    }

    @Test
    public void atMostFiveLinesPerFarmer() {
        java.util.HashMap<String, ProductSnapshot> products = new java.util.HashMap<>();
        java.util.ArrayList<CartLine> lines = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            products.put("p" + i, product("p" + i, "f1", Unit.KILOGRAM, 1000, null, null, 1000));
            lines.add(new CartLine("p" + i, 100));
        }
        assertEquals(ErrorCode.VALIDATION, code(() -> CheckoutPlanner.plan("b", Role.CUSTOMER, lines, products,
                FulfillmentMethod.PICKUP)));
    }

    @Test
    public void searchAndNumbers() {
        assertTrue(KeywordIndexer.keywords("Kamatis Diamante", Category.ROOT_CROPS)
                .containsAll(List.of("k", "kam", "kamatis", "diamante", "root", "crops")));
        assertEquals("pina", KeywordIndexer.searchToken("Piña"));
        // 2026-12-03 00:30 in Manila is still 2026-12-02 in UTC
        assertEquals("ORD-20261203-ABC123", DocumentNumbers.orderNo("abc123xyz", new Date(1796229000000L)));
    }
}
