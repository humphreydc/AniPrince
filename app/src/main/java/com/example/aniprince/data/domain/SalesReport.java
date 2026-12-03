package com.example.aniprince.data.domain;

import com.example.aniprince.data.model.Category;
import com.example.aniprince.data.model.InventoryMovement;
import com.example.aniprince.data.model.MovementType;
import com.example.aniprince.data.model.Order;
import com.example.aniprince.data.model.OrderLine;
import com.example.aniprince.data.model.OrderStatus;
import com.example.aniprince.data.model.Product;
import com.example.aniprince.data.model.ProductStatus;
import com.example.aniprince.data.model.Unit;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * A farmer's sales analytics for one period, computed from the orders, products and inventory log
 * read for that period. Nothing here is stored; the report screen and the PDF both read this.
 * Quantities stay per unit (kilograms and sacks are never added together).
 */
public final class SalesReport {

    /** A product counts as low on stock below 5 units. */
    public static final long LOW_STOCK_HUNDREDTHS = 500;

    public record ProductSales(String productId, String name, Category category, Unit unit,
                               long quantityHundredths, long revenueCentavos, int orders) {
    }

    public record CategorySales(Category category, long revenueCentavos, Map<Unit, Long> quantity, int orderLines) {
    }

    public record DaySales(String day, long revenueCentavos, int orders) {
    }

    public record StockLine(String name, Unit unit, long availableHundredths, long reservedHundredths,
                            ProductStatus status) {
        public boolean low() {
            return status == ProductStatus.ACTIVE && availableHundredths < LOW_STOCK_HUNDREDTHS;
        }
    }

    public record MovementLine(MovementType type, int count, Map<Unit, Long> quantity) {
    }

    public final Date from;
    public final Date to;
    public final Date generatedAt;
    public final long revenueCentavos;
    public final int completedOrders;
    public final long averageOrderCentavos;
    public final Map<Unit, Long> quantitySold;
    public final List<CategorySales> byCategory;
    public final List<ProductSales> bestSellers;
    public final List<ProductSales> leastSellers;
    public final List<ProductSales> mostOrdered;
    public final Map<OrderStatus, Integer> ordersByStatus;
    public final int acceptancePercent;
    public final List<DaySales> daily;
    public final List<StockLine> inventory;
    public final List<MovementLine> movements;

    private SalesReport(Date from, Date to, Date generatedAt, long revenueCentavos, int completedOrders,
                        Map<Unit, Long> quantitySold, List<CategorySales> byCategory, List<ProductSales> bestSellers,
                        List<ProductSales> leastSellers, List<ProductSales> mostOrdered,
                        Map<OrderStatus, Integer> ordersByStatus, int acceptancePercent, List<DaySales> daily,
                        List<StockLine> inventory, List<MovementLine> movements) {
        this.from = from;
        this.to = to;
        this.generatedAt = generatedAt;
        this.revenueCentavos = revenueCentavos;
        this.completedOrders = completedOrders;
        this.averageOrderCentavos = completedOrders == 0 ? 0 : revenueCentavos / completedOrders;
        this.quantitySold = quantitySold;
        this.byCategory = byCategory;
        this.bestSellers = bestSellers;
        this.leastSellers = leastSellers;
        this.mostOrdered = mostOrdered;
        this.ordersByStatus = ordersByStatus;
        this.acceptancePercent = acceptancePercent;
        this.daily = daily;
        this.inventory = inventory;
        this.movements = movements;
    }

    /**
     * @param completed orders COMPLETED inside the period (revenue counts the goods, not delivery fees)
     * @param placed    orders placed inside the period, any status
     */
    public static SalesReport compute(Date from, Date to, Date generatedAt, List<Order> completed, List<Order> placed,
                                      List<Product> products, List<InventoryMovement> movements) {
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        day.setTimeZone(TimeZone.getTimeZone(AppRules.ZONE));

        long revenue = 0;
        Map<Unit, Long> sold = new EnumMap<>(Unit.class);
        Map<Category, long[]> catRevenue = new EnumMap<>(Category.class);
        Map<Category, Map<Unit, Long>> catQty = new EnumMap<>(Category.class);
        Map<Category, Integer> catLines = new EnumMap<>(Category.class);
        Map<String, ProductSales> perProduct = new LinkedHashMap<>();
        Map<String, long[]> perDay = new LinkedHashMap<>();
        for (Category c : Category.values()) {
            catRevenue.put(c, new long[1]);
            catQty.put(c, new EnumMap<>(Unit.class));
            catLines.put(c, 0);
        }
        for (Product p : products) {
            perProduct.put(p.getId(), new ProductSales(p.getId(), p.getName(), p.getCategory(), p.getUnit(), 0, 0, 0));
        }
        for (long t = startOfDay(from, day).getTime(); t <= to.getTime(); t += 24L * 3600 * 1000) {
            perDay.put(day.format(new Date(t)), new long[2]);
        }

        for (Order o : completed) {
            long goods = o.getSubtotalCentavos();
            revenue += goods;
            if (o.getCompletedAt() != null) {
                long[] d = perDay.computeIfAbsent(day.format(o.getCompletedAt().toDate()), k -> new long[2]);
                d[0] += goods;
                d[1] += 1;
            }
            for (OrderLine l : o.getItems().values()) {
                sold.merge(l.getUnit(), l.getQuantityHundredths(), Long::sum);
                catRevenue.get(l.getCategory())[0] += l.getLineTotalCentavos();
                catQty.get(l.getCategory()).merge(l.getUnit(), l.getQuantityHundredths(), Long::sum);
                catLines.merge(l.getCategory(), 1, Integer::sum);
                ProductSales prev = perProduct.get(l.getProductId());
                if (prev == null) {
                    prev = new ProductSales(l.getProductId(), l.getProductName(), l.getCategory(), l.getUnit(), 0, 0, 0);
                }
                perProduct.put(l.getProductId(), new ProductSales(prev.productId(), prev.name(), prev.category(),
                        prev.unit(), prev.quantityHundredths() + l.getQuantityHundredths(),
                        prev.revenueCentavos() + l.getLineTotalCentavos(), prev.orders() + 1));
            }
        }

        List<CategorySales> categories = new ArrayList<>();
        for (Category c : Category.values()) {
            categories.add(new CategorySales(c, catRevenue.get(c)[0], catQty.get(c), catLines.get(c)));
        }
        categories.sort(Comparator.comparingLong(CategorySales::revenueCentavos).reversed());

        List<ProductSales> all = new ArrayList<>(perProduct.values());
        List<ProductSales> best = new ArrayList<>(all);
        best.sort(Comparator.comparingLong(ProductSales::revenueCentavos).reversed());
        List<ProductSales> least = new ArrayList<>(all);
        least.sort(Comparator.comparingLong(ProductSales::revenueCentavos));
        List<ProductSales> demand = new ArrayList<>(all);
        demand.sort(Comparator.comparingInt(ProductSales::orders).reversed());

        Map<OrderStatus, Integer> byStatus = new EnumMap<>(OrderStatus.class);
        for (OrderStatus s : OrderStatus.values()) {
            byStatus.put(s, 0);
        }
        int accepted = 0;
        int rejected = 0;
        for (Order o : placed) {
            byStatus.merge(o.getStatus(), 1, Integer::sum);
            if (o.getStatus() == OrderStatus.REJECTED) {
                rejected++;
            } else if (o.getAcceptedAt() != null) {
                accepted++;
            }
        }
        int acceptance = accepted + rejected == 0 ? 0 : Math.round(100f * accepted / (accepted + rejected));

        List<DaySales> daily = new ArrayList<>();
        for (Map.Entry<String, long[]> e : perDay.entrySet()) {
            daily.add(new DaySales(e.getKey(), e.getValue()[0], (int) e.getValue()[1]));
        }

        List<StockLine> stock = new ArrayList<>();
        for (Product p : products) {
            stock.add(new StockLine(p.getName(), p.getUnit(), p.getAvailableHundredths(), p.getReservedHundredths(),
                    p.getStatus()));
        }

        Map<MovementType, Integer> moveCount = new EnumMap<>(MovementType.class);
        Map<MovementType, Map<Unit, Long>> moveQty = new EnumMap<>(MovementType.class);
        for (InventoryMovement m : movements) {
            moveCount.merge(m.getType(), 1, Integer::sum);
            moveQty.computeIfAbsent(m.getType(), k -> new EnumMap<>(Unit.class))
                    .merge(m.getUnit(), m.getQuantityHundredths(), Long::sum);
        }
        List<MovementLine> moves = new ArrayList<>();
        for (MovementType t : MovementType.values()) {
            if (moveCount.containsKey(t)) {
                moves.add(new MovementLine(t, moveCount.get(t), moveQty.get(t)));
            }
        }

        return new SalesReport(from, to, generatedAt, revenue, completed.size(), sold, categories,
                best.subList(0, Math.min(5, best.size())), least.subList(0, Math.min(5, least.size())),
                demand.subList(0, Math.min(5, demand.size())), byStatus, acceptance, daily, stock, moves);
    }

    /** "12.5 kg, 3 sack" */
    public static String quantities(Map<Unit, Long> byUnit) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Unit, Long> e : byUnit.entrySet()) {
            if (e.getValue() == 0) {
                continue;
            }
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(Qty.format(e.getValue())).append(' ').append(e.getKey().symbol());
        }
        return b.length() == 0 ? "0" : b.toString();
    }

    private static Date startOfDay(Date d, SimpleDateFormat day) {
        try {
            return day.parse(day.format(d));
        } catch (java.text.ParseException e) {
            return d;
        }
    }
}
